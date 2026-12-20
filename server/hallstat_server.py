#!/usr/bin/env python3
"""
Hallstat Standalone Web Server, LAN Scanner & Tesla Energy Companion Proxy
- Serves docs/ static hallway dashboard on http://127.0.0.1:8787 (default)
- Proxies Powerwall Gateway HTTPS endpoints (/api/powerwall/status)
- Proxies Tesla Gen 3 Wall Connector vitals (/api/wallconnector/vitals)
- Provides LAN discovery (/api/powerwall/discover?subnet=192.168.0)
"""

import argparse
import concurrent.futures
import functools
import http.server
import json
import os
import re
import socket
import ssl
import threading
import urllib.error
import urllib.parse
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

    def do_login(pw_value: str) -> str:
        trimmed = pw_value.strip()
        candidates = [trimmed, trimmed[-5:]] if len(trimmed) > 5 else [trimmed]
        last_err = None
        for cand in candidates:
            try:
                login_resp = gateway_request(
                    host,
                    "/api/login/Basic",
                    method="POST",
                    payload={
                        "username": "customer",
                        "password": cand,
                        "email": email or "owner@local.lan",
                        "force_sm_off": False,
                    },
                )
                return login_resp.get("token", "")
            except urllib.error.HTTPError as e:
                last_err = e
                if e.code != 401:
                    raise
        if last_err:
            raise last_err
        return ""

    with token_lock:
        token = cached_token
        if not token and password:
            token = do_login(password)
            cached_token = token

    try:
        soe = gateway_request(host, "/api/system_status/soe", token=token)
        agg = gateway_request(host, "/api/meters/aggregates", token=token)
    except urllib.error.HTTPError as err:
        if err.code in (401, 403) and password:
            with token_lock:
                token = do_login(password)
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

    return {"soe": soe, "aggregates": agg, "grid_status": grid_status, "operation": operation}


def fetch_wall_connector_vitals(host: str):
    if not host:
        raise ValueError("WALL_CONNECTOR_HOST is not configured.")
    req = urllib.request.Request(f"http://{host}/api/1/vitals", headers={"Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=4) as resp:
        return json.loads(resp.read().decode("utf-8"))


def probe_ip(ip: str):
    # 1. Check TCP 443 for Tesla Energy Products TLS certificate
    try:
        with socket.create_connection((ip, 443), timeout=0.3) as sock:
            ctx = ssl.create_default_context()
            ctx.check_hostname = False
            ctx.verify_mode = ssl.CERT_NONE
            with ctx.wrap_socket(sock, server_hostname=ip) as ssock:
                der = ssock.getpeercert(binary_form=True)
                if der:
                    pem_bytes = ssl.DER_cert_to_PEM_cert(der)
                    # Decode simple ASCII marker check or use openssl fallback via subject
                    if b"Tesla" in der or b"powerwall" in der.lower() or b"teg" in der.lower():
                        return {
                            "ip": ip,
                            "kind": "powerwall",
                            "title": f"Tesla Powerwall ({ip})",
                            "detail": "Tesla Energy Products TLS certificate detected",
                        }
    except Exception:
        pass

    # 2. Check TCP 80 for Tesla Gen 3 Wall Connector REST API
    try:
        with socket.create_connection((ip, 80), timeout=0.3):
            req = urllib.request.Request(f"http://{ip}/api/1/version", headers={"Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=0.6) as resp:
                if resp.status == 200:
                    data = json.loads(resp.read().decode("utf-8"))
                    serial = data.get("serial_number", "")
                    fw = data.get("firmware_version", "").split("+")[0]
                    if serial or fw:
                        return {
                            "ip": ip,
                            "kind": "wall_connector",
                            "title": f"Tesla Wall Connector ({ip})",
                            "detail": f"SN {serial} | FW {fw}".strip(" |"),
                        }
    except Exception:
        pass
    return None


def discover_subnet(raw_prefix: str):
    cleaned = raw_prefix.strip().rstrip(".").removesuffix("/24")
    parts = cleaned.split(".")
    if len(parts) == 4:
        cleaned = ".".join(parts[:3])
    if not re.match(r"^\d{1,3}\.\d{1,3}\.\d{1,3}$", cleaned):
        return []
    ips = [f"{cleaned}.{i}" for i in range(1, 255)]
    found = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=48) as pool:
        for res in pool.map(probe_ip, ips):
            if res:
                found.append(res)
    found.sort(key=lambda d: (0 if d["kind"] == "powerwall" else 1, int(d["ip"].split(".")[-1])))
    return found


class HallstatHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, pw_host="", pw_email="", pw_password="", wc_host="", **kwargs):
        self.pw_host = pw_host
        self.pw_email = pw_email
        self.pw_password = pw_password
        self.wc_host = wc_host
        super().__init__(*args, directory=DOCS_DIR, **kwargs)

    def end_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header(
            "Access-Control-Allow-Headers",
            "Content-Type, Authorization, X-Powerwall-Host, X-WallConnector-Host",
        )
        self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
        super().end_headers()

    def do_OPTIONS(self):
        self.send_response(204)
        self.end_headers()

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path == "/api/powerwall/health":
            self._send_json(
                200,
                {
                    "status": "ok",
                    "gateway_configured": bool(self.pw_host),
                    "wall_connector_configured": bool(self.wc_host),
                },
            )
            return

        if parsed.path == "/api/powerwall/discover":
            qs = urllib.parse.parse_qs(parsed.query)
            subnet = qs.get("subnet", ["192.168.0"])[0]
            self._send_json(200, {"devices": discover_subnet(subnet)})
            return

        if parsed.path == "/api/wallconnector/vitals":
            host = normalize_host(self.headers.get("X-WallConnector-Host", "") or self.wc_host)
            try:
                self._send_json(200, fetch_wall_connector_vitals(host))
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            except Exception as err:
                self._send_json(502, {"error": f"Wall Connector unreachable: {err}"})
            return

        if parsed.path == "/api/powerwall/status":
            host = normalize_host(self.headers.get("X-Powerwall-Host", "") or self.pw_host)
            try:
                self._send_json(200, fetch_powerwall_snapshot(host, self.pw_email, self.pw_password))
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
    parser = argparse.ArgumentParser(description="Hallstat web dashboard and Tesla Energy companion proxy")
    parser.add_argument("--bind", default="127.0.0.1", help="Bind address (default: 127.0.0.1)")
    parser.add_argument("--port", type=int, default=8787, help="Port to listen on (default: 8787)")
    parser.add_argument("--gateway-ip", default=os.environ.get("POWERWALL_HOST", "192.168.0.55"), help="Local Powerwall Gateway IP")
    parser.add_argument("--wall-connector-ip", default=os.environ.get("WALL_CONNECTOR_HOST", "192.168.0.42"), help="Local Gen 3 Wall Connector IP")
    parser.add_argument("--email", default=os.environ.get("POWERWALL_EMAIL", ""), help="Tesla account email (optional)")
    parser.add_argument("--password", default=os.environ.get("POWERWALL_PASSWORD", ""), help="Gateway customer password")
    args = parser.parse_args()

    handler = functools.partial(
        HallstatHandler,
        pw_host=normalize_host(args.gateway_ip),
        pw_email=args.email,
        pw_password=args.password,
        wc_host=normalize_host(args.wall_connector_ip),
    )
    server = http.server.ThreadingHTTPServer((args.bind, args.port), handler)
    print(f"Hallstat serving docs/ at http://{args.bind}:{args.port}")
    print(f"Powerwall target: https://{normalize_host(args.gateway_ip)} | Wall Connector target: http://{normalize_host(args.wall_connector_ip)}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
