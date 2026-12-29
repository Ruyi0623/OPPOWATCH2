#!/usr/bin/env python3
"""Tiny fake captive portal used only to test the watch's sign-in flow.

GET  /generate_204 -> 204 once logged in, otherwise 302 to /login
GET  /login        -> login form
POST /auth         -> password 1234 marks the client as authenticated
GET  /test         -> "ok"
"""
import http.server
import socketserver
import urllib.parse

PORT = 8080
AUTHED = False


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)

    def _send(self, code, body=b"", ctype="text/html; charset=utf-8", extra=None):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        if extra:
            for k, v in extra.items():
                self.send_header(k, v)
        self.end_headers()
        if body:
            self.wfile.write(body)

    def do_GET(self):
        global AUTHED
        path = urllib.parse.urlparse(self.path).path
        print("REQ %s host=%s ua=%s" % (
            self.path,
            self.headers.get("Host"),
            self.headers.get("User-Agent")), flush=True)
        if path == "/test":
            self._send(200, b"ok", "text/plain")
        elif path == "/generate_204":
            if AUTHED:
                self._send(204)
            else:
                self._send(302, extra={"Location": "/login?orig=watch"})
        elif path == "/login":
            self._send(200, LOGIN_PAGE.encode())
        elif path == "/success":
            self._send(200, SUCCESS_PAGE.encode())
        else:
            self._send(404, b"not found", "text/plain")

    def do_POST(self):
        global AUTHED
        path = urllib.parse.urlparse(self.path).path
        length = int(self.headers.get("Content-Length", "0"))
        body = self.rfile.read(length).decode("utf-8", "replace")
        form = urllib.parse.parse_qs(body)
        if path == "/auth":
            AUTHED = True
            self._send(302, extra={"Location": "/success"})
        else:
            self._send(404, b"not found", "text/plain")


LOGIN_PAGE = """<!doctype html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
 body{margin:0;background:#0b0e14;color:#e8eef7;font-family:sans-serif;
      display:flex;align-items:center;justify-content:center;height:100vh;text-align:center}
 .box{padding:12px 20px}
 h1{font-size:20px;margin:0 0 6px}
 p{font-size:13px;color:#9fb0c5;margin:4px 0 10px}
 input{width:150px;padding:10px;font-size:16px;border-radius:10px;border:1px solid #33415a;
       background:#141a24;color:#fff;text-align:center}
 button{margin-top:10px;width:120px;padding:10px;font-size:15px;border-radius:10px;border:0;
        background:#2f81f7;color:#fff}
</style></head><body><div class="box">
<h1>WiFi 登录</h1>
<p>模拟认证页 (密码 1234)</p>
<!--ERR-->
<form method="post" action="/auth">
 <input name="pw" type="password" placeholder="密码" autofocus>
 <br><button type="submit">连接</button>
</form>
</div></body></html>
"""

SUCCESS_PAGE = """<!doctype html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{margin:0;background:#0b0e14;color:#7ee787;font-family:sans-serif;
 display:flex;align-items:center;justify-content:center;height:100vh;font-size:22px}</style>
</head><body>登录成功</body></html>
"""


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True


if __name__ == "__main__":
    with Server(("0.0.0.0", PORT), Handler) as httpd:
        print("fake portal on 0.0.0.0:%d" % PORT, flush=True)
        httpd.serve_forever()
