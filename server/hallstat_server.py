#!/usr/bin/env python3
"""
Hallstat Standalone Web Server & Local Tesla Powerwall Companion Proxy
- Serves docs/ static hallway dashboard on http://127.0.0.1:8787 (default)
- Proxies Powerwall 2 / Powerwall+ local Gateway HTTPS endpoints (/api/login/Basic,
  /api/system_status/soe, /api/meters/aggregates, /api/system_status/grid_status,
  /api/operation) with in-memory token caching to avoid browser CORS & self-signed TLS blocks.
"""

import argparse
import functools
import http.server
import json
import os
import ssl
import threading
import urllib.error
import urllib.request

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_DIR = os.path.dirname(BASE_DIR)
DOCS_DIR = os.path.join(PROJECT_DIR, "docs")

token_lock = threading.Lock()
cached_token = ""


def normalize_host(raw: str) -> str:
    return raw.strip().removeprefix("https://").removeprefix("http://").rstrip("/")


def make_lan_ssl_context() -> ssl.SSLContext:
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    return ctx


def gateway_request(host: str, path: str, method: str = "GET", payload=None, token: str = ""):
    url = f"https://{host}{path}"
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["Cookie"] = f"AuthCookie={token}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, context=make_lan_ssl_context(), timeout=5) as resp:
        return json.loads(resp.read().decode("utf-8"))


def fetch_powerwall_snapshot(host: str, email: str, password: str):
    global cached_token
    if not host:
        raise ValueError("POWERWALL_HOST is not configured.")

    with token_lock:
        token = cached_token
        if not token and password:
            login_resp = gateway_request(
                host,
                "/api/login/Basic",
                method="POST",
                payload={
                    "username": "customer",
                    "password": password,
                    "email": email or "owner@local.lan",
                    "force_sm_off": False,
                },
            )
            token = login_resp.get("token", "")
            cached_token = token

    try:
        soe = gateway_request(host, "/api/system_status/soe", token=token)
        agg = gateway_request(host, "/api/meters/aggregates", token=token)
    except urllib.error.HTTPError as err:
        if err.code in (401, 403) and password:
            with token_lock:
                login_resp = gateway_request(
                    host,
                    "/api/login/Basic",
                    method="POST",
                    payload={
                        "username": "customer",
                        "password": password,
                        "email": email or "owner@local.lan",
                        "force_sm_off": False,
                    },
                )
                token = login_resp.get("token", "")
                cached_token = token
            soe = gateway_request(host, "/api/system_status/soe", token=token)
            agg = gateway_request(host, "/api/meters/aggregates", token=token)
        else:
            raise

    grid_status = None
    operation = None
    try:
        grid_status = gateway_request(host, "/api/system_status/grid_status", token=token)
    except Exception:
        pass
    try:
        operation = gateway_request(host, "/api/operation", token=token)
    except Exception:
        pass

    return {
        "soe": soe,
        "aggregates": agg,
        "grid_status": grid_status,
        "operation": operation,
    }


class HallstatHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, pw_host="", pw_email="", pw_password="", **kwargs):
        self.pw_host = pw_host
        self.pw_email = pw_email
        self.pw_password = pw_password
        super().__init__(*args, directory=DOCS_DIR, **kwargs)

    def end_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Powerwall-Host")
        self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
        super().end_headers()

    def do_OPTIONS(self):
        self.send_response(204)
        self.end_headers()

    def do_GET(self):
        if self.path.startswith("/api/powerwall/health"):
            self._send_json(200, {"status": "ok", "gateway_configured": bool(self.pw_host)})
            return

        if self.path.startswith("/api/powerwall/status"):
            host = normalize_host(self.headers.get("X-Powerwall-Host", "") or self.pw_host)
            try:
                snapshot = fetch_powerwall_snapshot(host, self.pw_email, self.pw_password)
                self._send_json(200, snapshot)
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            except Exception as err:
                self._send_json(502, {"error": f"Gateway unreachable: {err}"})
            return

        super().do_GET()

    def _send_json(self, code: int, payload: dict):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def main():
    parser = argparse.ArgumentParser(description="Hallstat web dashboard and Powerwall companion proxy")
    parser.add_argument("--bind", default="127.0.0.1", help="Bind address (default: 127.0.0.1)")
    parser.add_argument("--port", type=int, default=8787, help="Port to listen on (default: 8787)")
    parser.add_argument("--gateway-ip", default=os.environ.get("POWERWALL_HOST", ""), help="Local Powerwall Gateway IP")
    parser.add_argument("--email", default=os.environ.get("POWERWALL_EMAIL", ""), help="Tesla account email (optional)")
    parser.add_argument("--password", default=os.environ.get("POWERWALL_PASSWORD", ""), help="Gateway customer password")
    args = parser.parse_args()

    handler = functools.partial(
        HallstatHandler,
        pw_host=normalize_host(args.gateway_ip),
        pw_email=args.email,
        pw_password=args.password,
    )
    server = http.server.ThreadingHTTPServer((args.bind, args.port), handler)
    print(f"Hallstat serving docs/ at http://{args.bind}:{args.port}")
    if args.gateway_ip:
        print(f"Powerwall proxy targeting Gateway: https://{normalize_host(args.gateway_ip)}")
    else:
        print("Powerwall proxy running in unconfigured mode (set --gateway-ip or POWERWALL_HOST)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
