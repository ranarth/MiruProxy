const BASE = (process.env.UPSTREAM_BASE || "https://generativelanguage.googleapis.com/v1beta/openai").replace(/\/+$/, "");
const KEY = process.env.GEMINI_API_KEY || "";
if (!KEY) { console.log("GEMINI_API_KEY kosong."); process.exit(1); }
const MODELS = (process.env.MODELS || "gemini-3.1-flash-lite,gemini-2.5-flash-lite,gemini-3.8-flash,gemma-4-26b-a4b-it")
  .split(",").map((s) => s.trim()).filter(Boolean);
const TIMEOUT_MS = Number(process.env.TIMEOUT_MS || 12000);
const MESSAGES = [
  { role: "system", content: "Translate English to natural Indonesian. Output ONLY a valid raw JSON object mapping each id string to its translation, no markdown fences." },
  { role: "user", content: JSON.stringify({
    "0": "He sighed softly. \"Don't worry, I'll handle it,\" he whispered.",
    "1": "She stepped back, holding the wooden sword tightly.",
    "2": "\"Are you sure?\" she asked. \"Because once we leave, there's no turning back.\""
  }) }
];
const testOne = async (model) => {
  const ac = new AbortController();
  const timer = setTimeout(() => ac.abort(), TIMEOUT_MS);
  const t0 = Date.now();
  try {
    const res = await fetch(`${BASE}/chat/completions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${KEY}` },
      body: JSON.stringify({ model, messages: MESSAGES, temperature: 0.2 }),
      signal: ac.signal,
    });
    const ms = Date.now() - t0;
    const raw = await res.text();
    if (!res.ok) {
      let msg = raw.replace(/\s+/g, " ").slice(0, 90);
      try { const j = JSON.parse(raw); const e = Array.isArray(j) ? j[0]?.error : j.error; if (e?.message) msg = e.message.slice(0, 90); } catch {}
      return console.log(`${model}\n  HTTP ${res.status} | ${(ms / 1000).toFixed(1)}s | ERR: ${msg}`);
    }
    const ch = JSON.parse(raw).choices?.[0];
    const txt = (typeof ch?.message?.content === "string" ? ch.message.content : "").trim();
    const strip = txt.replace(/^```(?:json)?\s*|\s*```$/gi, "").trim();
    let jSt = "INVALID", parsed = null;
    try { parsed = JSON.parse(txt); jSt = "VALID(raw)"; }
    catch { try { parsed = JSON.parse(strip); jSt = "VALID(fence)"; } catch {} }
    const okObj = parsed && typeof parsed === "object" && !Array.isArray(parsed);
    const keys = okObj ? Object.keys(parsed) : [];
    const okKeys = keys.length === 3 && ["0", "1", "2"].every((k) => typeof parsed[k] === "string" && parsed[k].trim());
    const flag = ms >= 9500 ? " [>9.5s!]" : "";
    const detail = okObj ? `keys=${keys.length}${okKeys ? " OK" : " kurang"}` : `cuplikan=${txt.replace(/\s+/g, " ").slice(0, 50)}`;
    console.log(`${model}\n  HTTP ${res.status} | ${(ms / 1000).toFixed(1)}s${flag} | ${jSt} (${detail}) | fin=${ch?.finish_reason || "?"}`);
    if (okKeys) console.log(`  contoh[0]: ${parsed["0"].slice(0, 75)}`);
  } catch (e) {
    const ms = Date.now() - t0;
    console.log(`${model}\n  ERR | ${(ms / 1000).toFixed(1)}s | ${e.name === "AbortError" ? `TIMEOUT >${TIMEOUT_MS / 1000}s` : e.message}`);
  } finally { clearTimeout(timer); }
};
(async () => {
  console.log(`Tes ${MODELS.length} model (timeout ${TIMEOUT_MS / 1000}s)\n`);
  for (const m of MODELS) { await testOne(m); await new Promise((r) => setTimeout(r, 800)); }
})();
