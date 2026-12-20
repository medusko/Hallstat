#!/usr/bin/env python3
"""
Local pypowerwall HTTP Proxy for Hallstat (Port 8675 by default).
- Restricted strictly to private RFC 1918 / loopback client IPs.
- Automatically uses v1r LAN TEDAPI if PW_GW_PWD / PW_PASSWORD is set, otherwise uses pypowerwall Cloud Mode (~/.hallstat_powerwall).
- Serves /soe, /aggregates, /api/system_status/soe, /api/meters/aggregates,
  /api/system_status/grid_status, /api/operation, and /api/powerwall/status.
"""

import argparse
import http.server
import ipaddress
import json
import os
import threading
import time

import pypowerwall

AUTH_DIR = os.path.expanduser("~/.hallstat_powerwall")


def is_private_client(ip_str: str) -> bool:
    try:
        ip = ipaddress.ip_address(ip_str)
        if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped:
            ip = ip.ipv4_mapped
        return ip.is_private or ip.is_loopback
    except ValueError:
        return False


def is_allowed_cors_origin(origin: str) -> bool:
    if not origin:
        return False
    if origin == "https://medusko.github.io":
        return True
    if origin.startswith("http://127.0.0.1") or origin.startswith("http://localhost"):
        return True
    if origin.startswith("http://"):
        host = origin[len("http://"):].split("/", 1)[0].split(":", 1)[0]
        return is_private_client(host)
    return False


def load_email() -> str:
    auth_file = os.path.join(AUTH_DIR, ".pypowerwall.auth")
    try:
        with open(auth_file, "r", encoding="utf-8") as f:
            data = json.load(f)
        return list(data.keys())[0]
    except Exception:
        return ""


class PowerwallBridge:
    def __init__(self, host: str = "", gw_pwd: str = "", password: str = "", cache_ttl: float = 10.0):
        self.lock = threading.Lock()
        self.cache_ttl = cache_ttl
        self.last_ts = 0.0
        self.last_snapshot = None
        rsa_key = os.path.join(AUTH_DIR, "tedapi_rsa_private.pem")
        if host and (gw_pwd or password) and os.path.isfile(rsa_key):
            print(f"Starting pypowerwall bridge in v1r LAN TEDAPI mode -> {host}", flush=True)
            self.pw = pypowerwall.Powerwall(
                host=host,
                gw_pwd=gw_pwd or None,
                password=password or "",
                rsa_key_path=rsa_key,
                authpath=AUTH_DIR,
                pwcacheexpire=int(cache_ttl),
            )
        else:
            email = load_email()
            print(f"Starting pypowerwall bridge in Cloud Mode (authpath={AUTH_DIR})", flush=True)
            self.pw = pypowerwall.Powerwall(
                cloudmode=True,
                fleetapi=False,
                authpath=AUTH_DIR,
                email=email,
                pwcacheexpire=int(cache_ttl),
            )

    def _poll_dict(self, path: str):
        raw = self.pw.poll(path, jsonformat=True)
        if isinstance(raw, dict):
            return raw
        if isinstance(raw, str) and raw.strip():
            return json.loads(raw)
        return None

    def snapshot(self) -> dict:
        with self.lock:
            now = time.monotonic()
            if self.last_snapshot is not None and (now - self.last_ts) < self.cache_ttl:
                return self.last_snapshot
            soe = self._poll_dict("/api/system_status/soe")
            agg = self._poll_dict("/api/meters/aggregates")
            if not soe or not agg:
                raise RuntimeError("pypowerwall returned empty telemetry")
            grid = self._poll_dict("/api/system_status/grid_status") or {"grid_status": "SystemGridConnected"}
            op = self._poll_dict("/api/operation") or {"backup_reserve_percent": 20.0}
            self.last_snapshot = {
                "soe": soe,
                "aggregates": agg,
                "grid_status": grid,
                "operation": op,
            }
            self.last_ts = now
            return self.last_snapshot


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--bind", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=8675)
    parser.add_argument("--host", default=os.environ.get("PW_HOST", ""))
    parser.add_argument("--gw-pwd", default=os.environ.get("PW_GW_PWD", ""))
    parser.add_argument("--password", default=os.environ.get("PW_PASSWORD", ""))
    args = parser.parse_args()

    bridge = PowerwallBridge(host=args.host, gw_pwd=args.gw_pwd, password=args.password)

    class Handler(http.server.BaseHTTPRequestHandler):
        def log_message(self, fmt, *a):
            return

        def _send(self, code: int, obj: dict):
            body = json.dumps(obj).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            origin = self.headers.get("Origin", "")
            if is_allowed_cors_origin(origin):
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", "X-Hallstat, X-Hallstat-Token, Accept")
            self.end_headers()
            self.wfile.write(body)

        def do_OPTIONS(self):
            if not is_private_client(self.client_address[0]):
                self._send(403, {"error": "LAN only"})
                return
            self.send_response(204)
            origin = self.headers.get("Origin", "")
            if is_allowed_cors_origin(origin):
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", "X-Hallstat, X-Hallstat-Token, Accept")
            self.end_headers()

        def do_GET(self):
            if not is_private_client(self.client_address[0]):
                self._send(403, {"error": "LAN only"})
                return
            path = self.path.split("?", 1)[0]
            if path == "/health":
                self._send(200, {"status": "ok", "mode": bridge.pw.mode})
                return
            try:
                snap = bridge.snapshot()
            except Exception as exc:
                self._send(502, {"error": f"Upstream telemetry unavailable: {exc}"})
                return
            if path in ("/soe", "/api/system_status/soe"):
                self._send(200, snap["soe"])
            elif path in ("/aggregates", "/api/meters/aggregates"):
                self._send(200, snap["aggregates"])
            elif path == "/api/system_status/grid_status":
                self._send(200, snap["grid_status"])
            elif path == "/api/operation":
                self._send(200, snap["operation"])
            elif path == "/api/powerwall/status":
                self._send(200, snap)
            else:
                self._send(404, {"error": "Not found"})

    srv = http.server.ThreadingHTTPServer((args.bind, args.port), Handler)
    print(f"Hallstat pypowerwall proxy listening on http://{args.bind}:{args.port}", flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
