import "./pretty-log.mjs";
import { CACHE_FILE, loadCache, saveCache } from "./cache-store.mjs";
import http from 'node:http';
import crypto from 'node:crypto';

const PORT = Number(process.env.PORT || 8787);
const HOST = '127.0.0.1';
const GEMINI_API_KEY = process.env.GEMINI_API_KEY || '';
const DEFAULT_MODEL = process.env.GEMINI_MODEL || 'gemini-3.5-flash-lite';
const FALLBACK_MODELS = (process.env.FALLBACK_MODELS || 'gemini-3.1-flash-lite')
  .split(',')
  .map((s) => s.trim())
  .filter(Boolean);
const CHUNK_MAX = Math.max(4, Number(process.env.CHUNK_MAX || 18));
const UPSTREAM_BASE = (
  process.env.UPSTREAM_BASE ||
  'https://generativelanguage.googleapis.com/v1beta/openai'
).replace(/\/+$/, '');

const RETRYABLE_STATUS = new Set([429, 500, 502, 503, 504]);
const CACHE_TTL_MS = Number(process.env.CACHE_TTL_HOURS || 24) * 3600000;
const CACHE_MAX = 500;
const ATTEMPT_TIMEOUT_MS = 9500;
const SLOW_TIMEOUT_MS = 12000;
const getAttemptTimeout = (m) => /gemini-3-flash/i.test(m) ? SLOW_TIMEOUT_MS : ATTEMPT_TIMEOUT_MS;
const JOB_DEADLINE_MS = 45000;
const MAX_PASSES = 1;

const chunkCache = new Map();
const _loadedCache = loadCache(chunkCache, CACHE_TTL_MS, CACHE_MAX);
const inFlight = new Map();
const modelCooldownUntil = new Map();
const rateLimitedUntil = new Map();

const ts = () => new Date().toISOString().slice(11, 23);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const hashKey = (obj) =>
  crypto.createHash('sha256').update(JSON.stringify(obj)).digest('hex').slice(0, 12);

if (!GEMINI_API_KEY) {
  console.error('[ERR] GEMINI_API_KEY belum diset.');
  process.exit(1);
}

function setCache(key, value) {
  if (chunkCache.has(key)) chunkCache.delete(key);
  chunkCache.set(key, { ...value, at: Date.now() });
  while (chunkCache.size > CACHE_MAX) {
    chunkCache.delete(chunkCache.keys().next().value);
  }
  saveCache(chunkCache, CACHE_TTL_MS, CACHE_MAX);
}

function getCache(key) {
  const entry = chunkCache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.at > CACHE_TTL_MS) {
    chunkCache.delete(key);
    return null;
  }
  return entry;
}

function findLastUserIndex(messages) {
  if (!Array.isArray(messages)) return -1;
  for (let i = messages.length - 1; i >= 0; i--) {
    if (messages[i]?.role === 'user') return i;
  }
  return -1;
}

function trySplitPayload(payload) {
  const lastUserIdx = findLastUserIndex(payload.messages);
  if (lastUserIdx < 0) return null;
  const content = payload.messages[lastUserIdx]?.content;
  if (typeof content !== 'string') return null;

  let arr;
  try {
    arr = JSON.parse(content);
  } catch {
    return null;
  }
  if (!Array.isArray(arr) || arr.length <= CHUNK_MAX) return null;
  if (!arr.every((x) => x && typeof x === 'object' && x.id !== undefined && x.id !== null)) {
    return null;
  }

  const parts = Math.ceil(arr.length / CHUNK_MAX);
  const base = Math.floor(arr.length / parts);
  const rem = arr.length % parts;

  const chunks = [];
  let offset = 0;
  for (let i = 0; i < parts; i++) {
    const size = base + (i < rem ? 1 : 0);
    const items = arr.slice(offset, offset + size);
    offset += size;
    const ids = items.map((x) => String(x.id));
    const messages = payload.messages.slice();
    messages[lastUserIdx] = { ...messages[lastUserIdx], content: JSON.stringify(items) };
    chunks.push({ index: i + 1, total: parts, items, ids, messages });
  }
  return chunks;
}

function getOrderedCandidates(primaryModel) {
  const all = [];
  for (const m of [primaryModel, ...FALLBACK_MODELS]) {
    if (m && !all.includes(m)) all.push(m);
  }
  const now = Date.now();
  const healthy = [];
  const cooled = [];
  for (const m of all) {
    if ((modelCooldownUntil.get(m) || 0) > now) cooled.push(m);
    else healthy.push(m);
  }
  return [...healthy, ...cooled];
}

function inspectResponse(text, originalModel, expectedIds, wantsJson) {
  let isUsable = false;
  let outText = text;
  let orderedItems = null;
  let usage = null;
  let checkInfo = '';

  try {
    const data = JSON.parse(text);
    if (originalModel) data.model = originalModel;
    if (Array.isArray(data?.choices)) {
      for (const ch of data.choices) {
        if (ch?.message && 'extra_content' in ch.message) delete ch.message.extra_content;
      }
    }
    usage = data?.usage || null;
    const choice = data?.choices?.[0];
    const content = choice?.message?.content;
    const finish = String(choice?.finish_reason ?? '');

    if (typeof content === 'string' && content.trim()) {
      if (wantsJson) {
        try {
          const parsed = JSON.parse(content);
          if (Array.isArray(parsed?.translations)) {
            const byId = new Map();
            for (const item of parsed.translations) {
              const id = String(item?.id ?? '');
              if (!byId.has(id)) byId.set(id, item);
            }
            if (expectedIds && expectedIds.length > 0) {
              orderedItems = [];
              let missing = 0;
              let empty = 0;
              for (const id of expectedIds) {
                const found = byId.get(id);
                if (!found) {
                  missing++;
                } else {
                  if (typeof found.text !== 'string' || !found.text.trim()) empty++;
                  orderedItems.push(found);
                }
              }
              isUsable = finish === 'stop' && missing === 0 && empty === 0;
              checkInfo = `in=${expectedIds.length} out=${parsed.translations.length} missing=${missing} empty=${empty} finish=${finish}`;
            } else {
              orderedItems = parsed.translations;
              const empty = orderedItems.filter(
                (x) => typeof x?.text !== 'string' || !x.text.trim()
              ).length;
              isUsable = finish === 'stop' && empty === 0;
              checkInfo = `out=${orderedItems.length} empty=${empty} finish=${finish}`;
            }
          } else {
            isUsable = finish === 'stop';
            checkInfo = `json-valid keys=${Object.keys(parsed ?? {}).join(",")} finish=${finish}`;
          }
        } catch (e) {
          checkInfo = `BAD-JSON (finish=${finish}): ${e.message}`;
        }
      } else {
        isUsable = finish === 'stop';
        checkInfo = `finish=${finish}`;
      }
    } else {
      checkInfo = `EMPTY-CONTENT (finish=${finish})`;
    }

    outText = JSON.stringify(data);
  } catch (e) {
    checkInfo = `BAD-ENVELOPE: ${e.message}`;
  }

  return { isUsable, outText, orderedItems, usage, checkInfo };
}

async function runChunkUpstream(key, subPayload, originalModel, primaryModel, expectedIds, tag) {
  const start = Date.now();
  const wantsJson = subPayload.response_format?.type === 'json_object';
  const deadline = start + JOB_DEADLINE_MS;
  const skipModels = new Set();

  let lastStatus = 502;
  let lastBody = JSON.stringify({ error: { message: 'All attempts failed' } });

  outer: for (let pass = 1; pass <= MAX_PASSES; pass++) {
    const candidates = getOrderedCandidates(primaryModel).filter((m) => !skipModels.has(m));
    if (candidates.length === 0) break;

    if (pass > 1) {
      if (deadline - Date.now() <= 2500) break;
      console.log(`[${ts()}] [${tag}] [PASS ${pass}] ulangi: ${candidates.join(', ')}`);
      await sleep(250);
    }

    for (let i = 0; i < candidates.length; i++) {
      const model = candidates[i];
      if (skipModels.has(model)) continue;
      if ((rateLimitedUntil.get(model) || 0) > Date.now()) { lastStatus = 429; lastBody = JSON.stringify({ error: { code: 429, message: "Local 429 cooldown active" } }); continue; }

      const remaining = deadline - Date.now();
      if (remaining <= 1500) break outer;

      if (i > 0) await sleep(Math.min(120, remaining - 1200));

      const timeoutMs = Math.min(getAttemptTimeout(model), deadline - Date.now());
      const attemptStart = Date.now();
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), timeoutMs);

      try {
        const up = await fetch(`${UPSTREAM_BASE}/chat/completions`, {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${GEMINI_API_KEY}`,
            'Content-Type': 'application/json',
          },
          body: JSON.stringify({ ...subPayload, model }),
          signal: controller.signal,
        });

        const elapsed = Date.now() - attemptStart;
        const text = await up.text();

        if (up.ok) {
          const check = inspectResponse(text, originalModel, expectedIds, wantsJson);
          if (check.isUsable) {
            console.log(
              `[${ts()}] [${tag}] <-- 200 model=${model} | p${pass} ${elapsed}ms (total ${Date.now() - start}ms) | ${check.checkInfo}`
            );
            const result = {
              ok: true,
              status: 200,
              body: check.outText,
              items: check.orderedItems,
              usage: check.usage,
            };
            setCache(key, result);
            return result;
          }

          modelCooldownUntil.set(model, Date.now() + 3000);
          console.error(
            `[${ts()}] [${tag}] [BAD OUTPUT] p${pass} model=${model} (${elapsed}ms): ${check.checkInfo}`
          );
          lastStatus = 502;
          lastBody = JSON.stringify({ error: { message: check.checkInfo } });
          continue;
        }

        lastStatus = up.status;
        lastBody = text;
        console.error(
          `[${ts()}] [${tag}] [FALLBACK p${pass}] ${up.status} model=${model} (${elapsed}ms): ${text.slice(0, 140).replace(/\s+/g, ' ')}`
        );

        if (up.status === 401 || up.status === 403) break outer;
        if (up.status === 404 || up.status === 400) {
          skipModels.add(model);
          continue;
        }
        if (up.status === 429) {
          console.warn(`[${ts()}] [${tag}] [RATE LIMIT 429] cooldown ${model} 25s`);
          modelCooldownUntil.set(model, Date.now() + 25000);
          rateLimitedUntil.set(model, Date.now() + 25000);
          skipModels.add(model);
          continue;
        }
        if (RETRYABLE_STATUS.has(up.status)) {
          modelCooldownUntil.set(model, Date.now() + 3000);
          continue;
        }
        break outer;
      } catch (err) {
        const elapsed = Date.now() - attemptStart;
        const msg =
          err.name === 'AbortError'
            ? `Upstream timeout (${Math.round(timeoutMs / 1000)}s)`
            : err.message;
        modelCooldownUntil.set(model, Date.now() + 3000);
        lastStatus = 502;
        lastBody = JSON.stringify({ error: { message: msg } });
        console.error(
          `[${ts()}] [${tag}] [FETCH ERR p${pass}] model=${model} (${elapsed}ms): ${msg}`
        );
      } finally {
        clearTimeout(timer);
      }
    }
  }

  return { ok: false, status: lastStatus, body: lastBody };
}

function runOrJoinChunk(subPayload, originalModel, primaryModel, expectedIds, tag) {
  const key = hashKey({
    m: primaryModel,
    msgs: subPayload.messages,
    rf: subPayload.response_format ?? null,
  });

  const cached = getCache(key);
  if (cached) {
    console.log(`[${ts()}] [${tag}] [CACHE HIT] (${expectedIds.length} ids)`);
    return Promise.resolve(cached);
  }

  const existing = inFlight.get(key);
  if (existing) {
    console.log(`[${ts()}] [${tag}] [DEDUP JOIN] (${expectedIds.length} ids)`);
    return existing;
  }

  const p = runChunkUpstream(key, subPayload, originalModel, primaryModel, expectedIds, tag).finally(
    () => inFlight.delete(key)
  );
  inFlight.set(key, p);
  return p;
}

const server = http.createServer(async (req, res) => {
  const start = Date.now();
  const reqId = Math.random().toString(36).slice(2, 7);
  const cleanPath =
    (req.url || '/').split('?')[0].replace(/\/+/g, '/').replace(/\/+$/, '') || '/';

  res.on('error', () => {});
  let clientClosed = false;
  res.on('close', () => {
    if (!res.writableEnded) {
      clientClosed = true;
      console.warn(`[${ts()}] [${reqId}] [CLIENT CLOSED] ${Date.now() - start}ms (job tetap lanjut)`);
    }
  });

  const sendJson = (status, body) => {
    if (clientClosed || res.writableEnded || res.destroyed) return;
    const outBuf = Buffer.from(body, 'utf8');
    res.writeHead(status, {
      'Content-Type': 'application/json; charset=utf-8',
      'Content-Length': outBuf.length,
    });
    res.end(outBuf);
  };

  if (req.method === 'OPTIONS') {
    res.writeHead(204, {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Headers': '*',
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    });
    return res.end();
  }

  if (req.method === 'GET' && (cleanPath === '/' || cleanPath === '/health')) {
    return sendJson(
      200,
      JSON.stringify({
        ok: true,
        defaultModel: DEFAULT_MODEL,
        fallbacks: FALLBACK_MODELS,
        chunkMax: CHUNK_MAX,
        cacheSize: chunkCache.size,
        inFlight: inFlight.size,
      })
    );
  }

  if (req.method === 'GET' && (cleanPath === '/v1/models' || cleanPath === '/models')) {
    try {
      const up = await fetch(`${UPSTREAM_BASE}/models`, {
        headers: { Authorization: `Bearer ${GEMINI_API_KEY}` },
      });
      return sendJson(up.status, await up.text());
    } catch (err) {
      return sendJson(502, JSON.stringify({ error: { message: err.message } }));
    }
  }

  if (
    req.method === 'POST' &&
    (cleanPath === '/v1/chat/completions' || cleanPath === '/chat/completions')
  ) {
    const chunks = [];
    try {
      for await (const chunk of req) chunks.push(chunk);
    } catch {
      return;
    }
    const buf = Buffer.concat(chunks);

    let payload;
    try {
      payload = JSON.parse(buf.toString('utf8') || '{}');
    } catch {
      return sendJson(400, JSON.stringify({ error: { message: 'Invalid JSON body' } }));
    }

    const originalModel = payload.model;
    const primaryModel = DEFAULT_MODEL || payload.model;

    delete payload.frequency_penalty;
    delete payload.presence_penalty;
    delete payload.logit_bias;
    delete payload.user;
    delete payload.n;

    const splits = trySplitPayload(payload);
    if (!splits) {
      console.log(`\n[${ts()}] [${reqId}] [SINGLE] bytes=${buf.length} -> ${primaryModel}`);
      const resSingle = await runOrJoinChunk(
        payload,
        originalModel,
        primaryModel,
        [],
        reqId
      );
      if (!clientClosed) {
        console.log(`[${ts()}] [${reqId}] [SEND] status=${resSingle.status} waited=${Date.now() - start}ms`);
      }
      return sendJson(resSingle.status, resSingle.body);
    }

    console.log(
      `\n[${ts()}] [${reqId}] [SPLIT x${splits.length}] bytes=${buf.length} | chunks=${splits.map((s) => s.ids.length).join('+')} -> ${primaryModel}`
    );

    const results = await Promise.all(
      splits.map((s) =>
        runOrJoinChunk(
          { ...payload, messages: s.messages },
          originalModel,
          primaryModel,
          s.ids,
          `${reqId}#${s.index}/${s.total}`
        )
      )
    );

    const failed = results.find((r) => !r.ok);
    if (failed) {
      if (!clientClosed) {
        console.log(
          `[${ts()}] [${reqId}] [PARTIAL FAIL] ok=${results.filter((r) => r.ok).length}/${results.length} status=${failed.status} waited=${Date.now() - start}ms`
        );
      }
      return sendJson(failed.status, failed.body);
    }

    const mergedItems = results.flatMap((r) => r.items || []);
    let pt = 0;
    let ct = 0;
    for (const r of results) {
      pt += r.usage?.prompt_tokens || 0;
      ct += r.usage?.completion_tokens || 0;
    }

    const envelope = JSON.stringify({
      id: `chatcmpl-${reqId}`,
      object: 'chat.completion',
      created: Math.floor(Date.now() / 1000),
      model: originalModel || primaryModel,
      choices: [
        {
          index: 0,
          message: {
            role: 'assistant',
            content: JSON.stringify({ translations: mergedItems }),
          },
          finish_reason: 'stop',
        },
      ],
      usage: { prompt_tokens: pt, completion_tokens: ct, total_tokens: pt + ct },
    });

    if (!clientClosed) {
      console.log(
        `[${ts()}] [${reqId}] [MERGED 200] items=${mergedItems.length} waited=${Date.now() - start}ms`
      );
    }
    return sendJson(200, envelope);
  }

  return sendJson(404, JSON.stringify({ error: { message: `Unknown path: ${req.method} ${cleanPath}` } }));
});

server.on('error', (err) => {
  console.error(`[SERVER ERR] ${err.message}`);
  process.exit(1);
});

server.listen(PORT, HOST, () => {
  console.log(`Gemini proxy (split+cache) aktif di http://${HOST}:${PORT}/v1`);
  console.log(`Model utama: ${DEFAULT_MODEL} | Fallback: ${FALLBACK_MODELS.join(' -> ')}`);
  console.log(`Chunk max: ${CHUNK_MAX} ids | Timeout/attempt: ${ATTEMPT_TIMEOUT_MS}ms (3-flash: ${SLOW_TIMEOUT_MS}ms)`);
  console.log(`Cache file: ${CACHE_FILE} (${_loadedCache} dimuat, TTL ${CACHE_TTL_MS / 3600000}j)`);
});
