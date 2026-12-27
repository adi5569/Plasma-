# Protocolul addonurilor Plasm (v0.1)

Un addon e un server HTTP care răspunde cu JSON.

| Endpoint | Răspuns |
|---|---|
| `GET /manifest.json` | `{"id", "name", "version"}` |
| `GET /search?q=...` | `{"tracks": [{"id", "title", "artist", "duration"}]}` (`duration` în secunde, opțional) |
| `GET /stream?id=...` | `{"streams": [{"url", "quality", "label"}]}` (doar http/https) |
