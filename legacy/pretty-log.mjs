const orig = console.log.bind(console);
const origW = console.warn.bind(console), origE = console.error.bind(console);
const R = "\x1b[0m", G = "\x1b[32m", Y = "\x1b[33m";
const E = "\x1b[31m", C = "\x1b[36m", D = "\x1b[2m";
const TTL = Number(process.env.CACHE_TTL_HOURS || 24) * 3600000;
const IDLE_MS = 4500, MAX_IDLE_MS = 13000;
const labels = new Map(), okMap = new Map(), tries = new Map();
const reqInfo = new Map(), done = new Set(), joined = new Set();
const pending = new Map(), inFlight = new Set(), sess = new Map();
let seq = 0, sessActive = false, sessStartMs = 0, lastEvMs = 0;
let idleTimer = null, mainModel = "";

const nowT = () => new Date().toTimeString().slice(0, 8);
const sec = (ms) => (Number(ms) / 1000).toFixed(1) + "s";
const shortM = (m) => !m ? "" : m
  .replace(/^models\//, "").replace(/^gemini-/, "g").replace(/^gemma-/, "gm")
  .replace(/-flash-lite/, "-fl").replace(/-flash/, "-f").replace(/-preview/, "").replace(/-it$/, "");
const mTag = (m) => (m && mainModel && m !== mainModel) ? ` ${C}[${shortM(m)}]${R}` : "";
const tag = (sk) => {
  if (!sk || sk === "?") return `${C}#?${R}`;
  const b = String(sk).split("#")[0];
  if (!labels.has(sk)) labels.set(sk, ++seq);
  return `${C}#${labels.get(sk)}(${b})${R}`;
};
const cnt = () => {
  const now = Date.now();
  for (const [k, v] of okMap) if (now - v > TTL) okMap.delete(k);
  return `${D}[ok:${okMap.size}]${R}`;
};
const out = (line) => orig(`${D}${nowT()}${R} ${line}`);
const clearP = (id) => {
  if (pending.has(id)) { clearTimeout(pending.get(id)); pending.delete(id); }
};
const allocSlot = (b) => {
  let n = 1, sk = b;
  while (sess.has(sk)) { n++; sk = `${b}#${n}`; }
  sess.set(sk, {
    sk, bytes: b, state: "pending", dur: "", out: "", warn: "", model: "",
    fails: 0, reasons: new Map(), closed: false, clientGotOk: false,
    liveReqs: new Set(), bgReqs: new Set(),
  });
  return sk;
};
const bindSlot = (id, mode) => {
  const info = reqInfo.get(id);
  if (!info) return "";
  if (info.sk) return info.sk;
  const b = info.b;
  const cands = [...sess.values()].filter((e) => e.bytes === b);
  let pick = null;
  if (mode === "join") {
    pick = cands.find((e) => e.bgReqs.size > 0 && e.closed && !e.clientGotOk)
      || cands.find((e) => e.bgReqs.size > 0)
      || cands.find((e) => e.closed && !e.clientGotOk)
      || cands.find((e) => !e.clientGotOk);
  } else if (mode === "cache") {
    pick = cands.find((e) => (e.state === "ok" || e.state === "warn") && e.closed && !e.clientGotOk && e.liveReqs.size === 0);
  } else {
    pick = cands.find((e) => !e.clientGotOk && e.liveReqs.size === 0 && (e.state === "fail" || e.state === "pending"));
  }
  const sk = pick ? pick.sk : allocSlot(b);
  const e = sess.get(sk);
  info.sk = sk;
  e.liveReqs.add(id);
  if (mode === "send") e.bgReqs.add(id);
  return sk;
};
const fmtReasons = (m) => {
  if (!m.size) return "Error";
  if (m.size === 1) { const [[r, c]] = [...m]; return `${r} (${c}x)`; }
  return [...m].map(([r, c]) => `${r}×${c}`).join(", ");
};
const recordFail = (sk, reason) => {
  if (!sk) return;
  const e = sess.get(sk);
  if (!e) return;
  e.fails++;
  e.reasons.set(reason, (e.reasons.get(reason) || 0) + 1);
  if (e.state === "pending") e.state = "fail";
};
const startSess = () => {
  if (sessActive) return;
  sessActive = true; sessStartMs = Date.now(); lastEvMs = sessStartMs;
  sess.clear(); tries.clear(); inFlight.clear(); reqInfo.clear();
  orig(`\n${C}===== [START: ${nowT()}] =====${R}`);
};
const flushStatus = () => {
  idleTimer = null;
  if (!sessActive || !sess.size) return;
  sessActive = false; inFlight.clear();
  let okN = 0, cacheN = 0, warnN = 0, failN = 0, pendN = 0;
  const durS = Math.max(0, Math.round((lastEvMs - sessStartMs) / 1000));
  orig(`${C}===== [STATUS] =====${R}`);
  for (const [sk, e] of sess) {
    const t = tag(sk);
    const mt = e.model && mainModel && e.model !== mainModel ? shortM(e.model) : "";
    if (e.state === "ok") {
      okN++;
      const d = [e.dur, mt, e.out ? `out=${e.out}` : "", e.fails ? `retry ${e.fails}x` : ""].filter(Boolean).join(", ");
      orig(`${t} ${G}Success${R}${d ? ` (${d})` : ""}`);
    } else if (e.state === "cache") {
      cacheN++;
      orig(`${t} ${G}Cache${R}`);
    } else if (e.state === "warn") {
      warnN++;
      const d = [e.dur, mt, e.warn, e.fails ? `retry ${e.fails}x` : ""].filter(Boolean).join(", ");
      orig(`${t} ${Y}OK?${R}${d ? ` (${d})` : ""}`);
    } else if (e.state === "fail") {
      failN++;
      orig(`${t} ${E}Failed${R}: ${fmtReasons(e.reasons)}`);
    } else {
      pendN++;
      orig(`${t} ${Y}${e.closed ? "Aborted (client close)" : "Pending/Timeout"}${R}`);
    }
  }
  const good = okN + cacheN + warnN;
  const col = failN > 0 ? E : (warnN > 0 || pendN > 0) ? Y : G;
  const extra = [cacheN ? `${cacheN} cache` : "", warnN ? `${warnN} cek` : "", failN ? `${failN} Failed` : "", pendN ? `${pendN} pending` : ""].filter(Boolean);
  orig(`${col}Total: ${good}/${sess.size} OK${R}${extra.length ? ` | ${extra.join(" | ")}` : ""} | ${durS}s\n`);
};
const touch = () => {
  lastEvMs = Date.now();
  if (idleTimer) clearTimeout(idleTimer);
  idleTimer = setTimeout(flushStatus, inFlight.size === 0 ? IDLE_MS : MAX_IDLE_MS);
};
const handle = (fb, args) => {
  if (!args.length || !args.every((a) => typeof a === "string")) return fb(...args);
  const s = args.join(" ").trim();
  if (!s) return;
  const pm = s.match(/^Model utama:\s*(\S+)/);
  if (pm) { mainModel = pm[1]; return fb(...args); }
  const m = s.match(/^\[\d{2}:\d{2}:\d{2}\.\d+\]\s+\[([^\]]+)\]\s+([\s\S]*)$/);
  if (!m) return fb(...args);
  const [, id, rest] = m;
  const hm = id.match(/^([^#]+)(#\d+\/\d+)$/);
  const baseId = hm ? hm[1] : id, sub = hm ? hm[2] : "";
  let x;
  if ((x = rest.match(/^\[SINGLE\]\s+bytes=(\d+)/))) {
    const b = x[1];
    startSess(); reqInfo.set(id, { b, sk: null }); inFlight.add(id); touch();
    clearP(id);
    pending.set(id, setTimeout(() => {
      pending.delete(id);
      out(`${tag(bindSlot(id, "send"))} ${D}kirim...${R}`);
    }, 25));
    return;
  }
  if ((x = rest.match(/^\[SPLIT x(\d+)\]\s+bytes=(\d+)(?:\s*\|\s*chunks=([^\s]+))?/))) {
    const b = x[2];
    startSess(); reqInfo.set(id, { b, sk: null }); inFlight.add(id); touch();
    const sk = bindSlot(id, "send");
    return out(`${tag(sk)} ${C}SPLIT x${x[1]}${R}${x[3] ? ` ${D}(${x[3]})${R}` : ""}`);
  }
  const parentSk = reqInfo.get(baseId)?.sk || "";
  if (rest.startsWith("[CACHE HIT]")) {
    clearP(id); done.add(id); if (!sub) inFlight.delete(id);
    const sk = sub ? parentSk : bindSlot(id, "cache");
    if (!sub && sk) {
      const e = sess.get(sk);
      e.liveReqs.delete(id); e.clientGotOk = true;
      okMap.set(sk, Date.now());
      if (e.state === "pending") e.state = "cache";
    }
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    touch(); return out(`${lb} ${G}CACHE${R}${sub ? "" : ` ${cnt()}`}`);
  }
  if (rest.startsWith("[DEDUP JOIN]")) {
    clearP(id); joined.add(id); touch();
    const sk = sub ? parentSk : bindSlot(id, "join");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    return out(`${lb} ${C}JOIN${R} ${D}(nunggu)${R}`);
  }
  if ((x = rest.match(/^<--\s+200\b(?:\s+model=([^\s|]+))?.*?(\d+)ms(?:\s+\(total\s+\d+ms\))?\s*\|\s*(.*)$/))) {
    clearP(id); done.add(id); if (!sub) inFlight.delete(id);
    const mdl = x[1] || "", tail = x[3], o = tail.match(/out=(\d+)\s+empty=(\d+)\s+finish=(\S+)/);
    const jk = tail.match(/json-valid\s+keys=([^\s|]+)/);
    const sk = sub ? parentSk : bindSlot(id, "send");
    const e = (!sub && sk) ? sess.get(sk) : null;
    if (!sub && sk) {
      const alive = e.liveReqs.has(id);
      e.liveReqs.delete(id); e.bgReqs.delete(id);
      if (alive) e.clientGotOk = true;
      okMap.set(sk, Date.now()); tries.delete(sk);
    }
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    touch();
    if (o && o[2] === "0" && o[3] === "stop") {
      if (e) { e.state = "ok"; e.dur = sec(x[2]); e.out = o[1]; e.model = mdl; }
      return out(`${lb} ${G}OK${R} ${sec(x[2])}${mTag(mdl)} out=${o[1]}${sub ? "" : ` ${cnt()}`}`);
    }
    if (jk) {
      const kn = jk[1].split(",").filter((k) => k && !k.includes(".")).length;
      const plus = jk[1].includes(".") ? "+" : "";
      if (e) { e.state = "ok"; e.dur = sec(x[2]); e.out = `${kn}${plus}(obj)`; e.model = mdl; }
      return out(`${lb} ${G}OK${R} ${sec(x[2])}${mTag(mdl)} out=${kn}${plus}(obj)${sub ? "" : ` ${cnt()}`}`);
    }
    if (e) { e.state = "warn"; e.dur = sec(x[2]); e.warn = tail.slice(0, 40); e.model = mdl; }
    return out(`${lb} ${Y}OK?${R} ${sec(x[2])}${mTag(mdl)} ${tail.slice(0, 40)}${sub ? "" : ` ${cnt()}`}`);
  }
  if ((x = rest.match(/^\[MERGED 200\]\s+items=(\d+)\s+waited=(\d+)ms/))) {
    clearP(id); done.add(id); inFlight.delete(id);
    const sk = bindSlot(id, "send"), e = sk ? sess.get(sk) : null;
    reqInfo.delete(id); touch();
    if (e) { e.liveReqs.delete(id); e.bgReqs.delete(id); }
    if (x[1] === "0") {
      if (e) { e.state = "warn"; e.dur = sec(x[2]); e.warn = "merged items=0"; }
      return out(`${tag(sk)} ${Y}MERGED?${R} items=0 ${sec(x[2])}`);
    }
    if (sk) { okMap.set(sk, Date.now()); tries.delete(sk); }
    if (e) { e.clientGotOk = true; e.state = "ok"; e.dur = sec(x[2]); e.out = `${x[1]}(split)`; }
    return out(`${tag(sk)} ${G}MERGED OK${R} ${sec(x[2])} out=${x[1]} ${cnt()}`);
  }
  if ((x = rest.match(/^\[PARTIAL FAIL\]\s+ok=(\S+)\s+status=(\d+)\s+waited=(\d+)ms/))) {
    clearP(id); done.add(id); inFlight.delete(id);
    const sk = bindSlot(id, "send"), e = sk ? sess.get(sk) : null;
    reqInfo.delete(id); touch();
    if (e) { e.liveReqs.delete(id); e.bgReqs.delete(id); }
    const n = sk ? (tries.get(sk) || 0) + 1 : 1;
    if (sk) { tries.set(sk, n); recordFail(sk, `SPLIT ${x[2]}`); }
    return out(`${tag(sk)} ${x[2] === "429" ? E : Y}SPLIT ${x[2]}${R} ok=${x[1]} ${sec(x[3])} (gagal ${n}x)`);
  }
  if ((x = rest.match(/^\[FALLBACK[^\]]*\]\s+(\d+)\s+model=(\S+)\s+\((\d+)ms\)/))) {
    clearP(id); done.add(id);
    const sk = sub ? parentSk : bindSlot(id, "send");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    const n = !sub && sk ? (tries.get(sk) || 0) + 1 : 0;
    if (n) { tries.set(sk, n); recordFail(sk, x[1]); }
    touch(); return out(`${lb} ${x[1] === "429" ? E : Y}${x[1]}${R} ${sec(x[3])}${mTag(x[2])}${n ? ` (gagal ${n}x)` : ""}`);
  }
  if ((x = rest.match(/^\[FETCH ERR[^\]]*\].*?\((\d+)ms\):\s*(.*)$/))) {
    clearP(id); done.add(id);
    const sk = sub ? parentSk : bindSlot(id, "send");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    const isTo = /timeout/i.test(x[2]), n = !sub && sk ? (tries.get(sk) || 0) + 1 : 0;
    if (n) { tries.set(sk, n); recordFail(sk, isTo ? "TO" : "ERR"); }
    touch(); return out(`${lb} ${isTo ? `${Y}TO${R}` : `${E}ERR${R}`} ${sec(x[1])}${n ? ` (gagal ${n}x)` : ""}`);
  }
  if ((x = rest.match(/^\[BAD OUTPUT\](?:.*?model=(\S+))?.*?\((\d+)ms\):\s*(\S+)/))) {
    clearP(id); done.add(id);
    const sk = sub ? parentSk : bindSlot(id, "send");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    const rsn = x[3].replace(/:$/, ""), n = !sub && sk ? (tries.get(sk) || 0) + 1 : 0;
    if (n) { tries.set(sk, n); recordFail(sk, rsn); }
    touch(); return out(`${lb} ${Y}${rsn}${R} ${sec(x[2])}${mTag(x[1])}${n ? ` (gagal ${n}x)` : ""}`);
  }
  if ((x = rest.match(/^\[RATE LIMIT 429\].*?(\d+s)/))) {
    touch(); return out(`${E}COOLDOWN ${x[1]} — tunggu${R}`);
  }
  if ((x = rest.match(/^\[CLIENT CLOSED\]\s+(\d+)ms/))) {
    clearP(id);
    const sk = sub ? parentSk : bindSlot(id, "send");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    if (!sub && sk) { const e = sess.get(sk); e.closed = true; e.liveReqs.delete(id); }
    touch(); return out(`${lb} ${D}PUTUS ${sec(x[1])} (lanjut)${R}`);
  }
  if ((x = rest.match(/^\[SEND\]\s+status=(\d+)\s+waited=(\d+)ms/))) {
    clearP(id); if (!sub) inFlight.delete(id);
    const wasJoin = joined.delete(id), wasDone = done.delete(id);
    const sk = sub ? parentSk : bindSlot(id, wasJoin ? "join" : "send");
    const lb = sub ? `${tag(sk)} ${D}${sub}${R}` : tag(sk);
    if (!sub && sk) {
      const e = sess.get(sk); e.liveReqs.delete(id); e.bgReqs.delete(id);
      if (wasJoin) e.bgReqs.clear();
      if (x[1] === "200") e.clientGotOk = true;
    }
    reqInfo.delete(id); touch();
    if (wasDone && !wasJoin) return;
    if (x[1] === "200" && !sub && sk) {
      okMap.set(sk, Date.now()); tries.delete(sk);
      const e = sess.get(sk); if (e.state === "pending" || e.state === "fail") { e.state = "ok"; if (!e.dur) e.dur = sec(x[2]); }
    } else if (x[1] !== "200" && !sub && sk && !wasJoin) recordFail(sk, x[1]);
    const ft = x[1] !== "200" && !sub && sk && !wasJoin ? ` (gagal ${(tries.set(sk, (tries.get(sk) || 0) + 1), tries.get(sk))}x)` : "";
    return out(`${lb} ${x[1] === "200" ? G : x[1] === "429" ? E : Y}${x[1]}${wasJoin ? "(join)" : ""}${R} ${sec(x[2])} ${x[1] === "200" && !sub ? cnt() : ft.trim()}`);
  }
  if (rest.startsWith("[PASS ")) return;
  fb(...args);
};
console.log = (...a) => handle(orig, a);
console.warn = (...a) => handle(origW, a);
console.error = (...a) => handle(origE, a);
