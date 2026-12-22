# Phase 1: Analisis source lama

## Arsitektur
`gemini-proxy.mjs` adalah server HTTP Node di `127.0.0.1:8787` yang meneruskan request ke endpoint
OpenAI-compatible milik Gemini. Endpoint: `/health`, `/v1/models`, `/v1/chat/completions`.
`cache-store.mjs` menyimpan cache, `pretty-log.mjs` membajak `console.*` untuk merapikan output.

## Perbandingan dengan backup (tertua ke terbaru)
| File | Perbedaan |
|---|---|
| `.bak` | Belum ada pretty-log; cache hanya di memori (TTL 20 menit, 200 entri); timeout 9,5 dtk |
| `.pre-cache.bak` | Menambah import pretty-log |
| `.pre-timeout.bak` | Menambah cache persisten (24 jam, 500 entri) |
| `gemini-proxy.mjs` | Menambah timeout 12 dtk untuk model `gemini-3-flash` |

Kesimpulan: `gemini-proxy.mjs` memang implementasi utama.

## Perilaku
- **Cache**: kunci SHA-256 (12 hex) dari model utama, messages, response_format. Hanya hasil yang lolos validasi yang disimpan. Kedaluwarsa lewat TTL, tanpa invalidasi manual.
- **Dedup**: request identik yang sedang berjalan digabung (JOIN).
- **Timeout**: 9,5 dtk per percobaan (12 dtk model lambat), batas job 45 dtk.
- **Fallback**: 401/403 berhenti; 400/404 lewati model; 429 cooldown 25 dtk; 500/502/503/504 cooldown 3 dtk; output rusak/kosong/tidak lengkap dicoba ke model berikutnya.
- **Split**: array JSON ber-`id` lebih dari 18 item dipecah, dijalankan paralel, lalu digabung.
- **Klien putus**: job tetap berjalan sehingga retry kena cache.
- **Format log**: `OK`, `CACHE`, `JOIN`, `SPLIT xN`, `MERGED OK`, `TO`, `ERR`, `BAD-JSON`, `PUTUS`, `COOLDOWN`, `gagal Nx`, ringkasan sesi `Total: n/m OK`. Log lama tidak memuat provider atau token usage.
- **Model testing**: `test-models.mjs` mengukur latensi dan validitas JSON; `test-idiom.mjs` menguji 10 idiom lewat proxy.

## Temuan yang perlu diperbaiki
1. Kunci cache tidak memuat temperature, max_tokens, atau konfigurasi fallback.
2. `MAX_PASSES = 1`, sehingga kode `[PASS n]` tidak pernah jalan.
3. Field `model` respons ditimpa nama model dari klien, jadi model asli tidak terlihat oleh klien.
4. `pretty-log.mjs` mem-parse teks log dengan regex; rapuh bila format berubah.

## Adaptasi
| Lama | Baru |
|---|---|
| fetch langsung ke Gemini | `ProviderAdapter` (OpenAI-compatible, Anthropic) |
| `runChunkUpstream` | `RequestEngine.runChain` |
| 401/403 menghentikan semua | Hanya key yang ditolak yang dilewati, karena fallback bisa beda provider |
| `cache-store.mjs` | `CacheManager`, kunci memuat rute + seluruh parameter |
| `pretty-log.mjs` | `LogEntry` terstruktur dengan istilah outcome yang sama |
| `trySplitPayload`, dedup, cooldown | Dipertahankan |

Cache lama tidak diimpor karena format kuncinya berbeda.
