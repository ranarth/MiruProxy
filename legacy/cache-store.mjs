import { readFileSync, writeFileSync, renameSync, existsSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";

export const CACHE_FILE = process.env.CACHE_FILE || join(process.env.HOME || homedir(), "gemini-cache.json");

export function loadCache(map, ttlMs, maxSize) {
  try {
    if (!existsSync(CACHE_FILE)) return 0;
    const raw = JSON.parse(readFileSync(CACHE_FILE, "utf8"));
    const now = Date.now();
    if (Array.isArray(raw)) {
      for (const it of raw) {
        if (Array.isArray(it) && it.length === 2 && it[1] && typeof it[1].at === "number" && now - it[1].at <= ttlMs) {
          map.set(it[0], it[1]);
        }
      }
    }
    while (map.size > maxSize) map.delete(map.keys().next().value);
    return map.size;
  } catch (e) {
    console.warn(`[CACHE] gagal muat: ${e.message}`);
    return 0;
  }
}

export function saveCache(map, ttlMs, maxSize) {
  try {
    const now = Date.now();
    for (const [k, v] of map) if (!v || typeof v.at !== "number" || now - v.at > ttlMs) map.delete(k);
    while (map.size > maxSize) map.delete(map.keys().next().value);
    const tmp = CACHE_FILE + ".tmp";
    writeFileSync(tmp, JSON.stringify([...map.entries()]));
    renameSync(tmp, CACHE_FILE);
  } catch (e) {
    console.warn(`[CACHE] gagal simpan: ${e.message}`);
  }
}
