"""Demo addon: python3 server.py  ->  http://127.0.0.1:7000/manifest.json"""
import json
import unicodedata
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

TRACKS = [{"id": "1", "title": "Cântec Demo", "artist": "Trupa Test", "duration": 180}]
STREAMS = {"1": [{"url": "https://example.com/demo.mp3", "quality": 192, "label": "MP3"}]}


def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if not unicodedata.combining(c))


class Addon(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlparse(self.path)
        args = parse_qs(url.query)
        if url.path == "/manifest.json":
            body = {"id": "demo", "name": "Demo addon", "version": "0.1.0"}
        elif url.path == "/search":
            q = fold(args.get("q", [""])[0])
            body = {"tracks": [t for t in TRACKS if q in fold(f'{t["artist"]} {t["title"]}')]}
        elif url.path == "/stream":
            body = {"streams": STREAMS.get(args.get("id", [""])[0], [])}
        else:
            return self.send_error(404)
        data = json.dumps(body).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


ThreadingHTTPServer(("127.0.0.1", 7000), Addon).serve_forever()
