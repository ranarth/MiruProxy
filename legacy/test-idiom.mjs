const items = [
  { id: "0", text: "Stop beating around the bush and just tell me who spiked the tea." },
  { id: "1", text: "You're pulling my leg, aren't you? There's no way the chancellor actually said that." },
  { id: "2", text: "He kept a straight face, though everyone knew he had skeletons in his closet." },
  { id: "3", text: "I hate to rain on your parade, but the report is full of red herrings." },
  { id: "4", text: "Take her confession with a grain of salt—she's been known to twist the truth when cornered." },
  { id: "5", text: "After hours of arguing, she finally bit the bullet and apologized first." },
  { id: "6", text: "If you don't read between the lines, his polite letter sounds like a harmless greeting." },
  { id: "7", text: "He tried to sweep the scandal under the rug before word reached the palace." },
  { id: "8", text: "Looks like you got cold feet right before the investigation started." },
  { id: "9", text: "Whatever you do, don't let the cat out of the bag about the antidote." }
];

const payload = {
  model: "gemini-3.5-flash-lite",
  max_tokens: 2048,
  stream: false,
  response_format: { type: "json_object" },
  messages: [
    {
      role: "system",
      content: "You are a literary translator translating English light novel text into natural, idiomatic Indonesian. Never translate idioms literally—convey the intended meaning and tone naturally. Return strictly valid JSON in the shape {\"translations\":[{\"id\":\"0\",\"text\":\"...\"}]} preserving all IDs."
    },
    {
      role: "user",
      content: JSON.stringify(items)
    }
  ]
};

const start = Date.now();
try {
  const res = await fetch("http://127.0.0.1:8787/v1/chat/completions", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });
  const elapsed = Date.now() - start;
  const text = await res.text();
  if (!res.ok) {
    console.error(`HTTP ${res.status} (${elapsed}ms):\n${text}`);
    process.exit(1);
  }
  const data = JSON.parse(text);
  const raw = data?.choices?.[0]?.message?.content ?? "";
  console.log(`Status: ${res.status} | Waktu: ${elapsed}ms | Model: ${data.model}\n`);

  const parsed = JSON.parse(raw);
  const list = Array.isArray(parsed?.translations)
    ? parsed.translations
    : Object.entries(parsed).map(([id, t]) => ({
        id,
        text: typeof t === "string" ? t : JSON.stringify(t)
      }));

  for (const orig of items) {
    const match = list.find((x) => String(x?.id) === orig.id);
    console.log(`[${orig.id}] EN: ${orig.text}`);
    console.log(`    ID: ${match ? match.text : "(TIDAK DITEMUKAN)"}\n`);
  }
} catch (err) {
  console.error(`Error (${Date.now() - start}ms):`, err.message);
}
