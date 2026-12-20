#!/usr/bin/env python3
"""
Hallstat Standalone Web Server, LAN Scanner & Tesla Energy Companion Proxy
- Serves docs/ static hallway dashboard on http://127.0.0.1:8787 (default)
- Proxies Powerwall Gateway HTTPS endpoints (/api/powerwall/status)
- Proxies Tesla Gen 3 Wall Connector vitals (/api/wallconnector/vitals)
- Provides LAN discovery (/api/powerwall/discover?subnet=192.168.0)

Security hardening:
- Strict RFC 1918 / loopback / .local host and subnet validation (SSRF protection)
- Origin allowlist instead of wildcard CORS (prevents cross-origin credential reads)
- Pre-configured CLI password is never forwarded to arbitrary X-Powerwall-Host overrides
- Bounded response reads (512 KB cap) and singleton LAN TLS context reuse
- HTTP security headers (CSP, X-Content-Type-Options, X-Frame-Options, Referrer-Policy)
"""

import argparse
import concurrent.futures
import functools
import http.server
import ipaddress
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
MAX_RESPONSE_BYTES = 512 * 1024
MDNS_LOCAL_RE = re.compile(r"^[a-z0-9-]+(\.[a-z0-9-]+)*\.local$")
LOOPBACK_ORIGIN_RE = re.compile(r"^https?://(127\.0\.0\.1|localhost)(:\d{1,5})?$")
DEFAULT_ALLOWED_ORIGINS = {"https://medusko.github.io"}
CSP_HEADER = (
    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
    "img-src 'self' data:; connect-src 'self' https: http:; object-src 'none'; "
    "base-uri 'self'; frame-ancestors 'none'; form-action 'none'"
)

token_lock = threading.Lock()
cached_token = ""


def normalize_host(raw: str) -> str:
    stripped = raw.strip().removeprefix("https://").removeprefix("http://").rstrip("/")
    if any(ch in stripped for ch in ("@", "\\", "?", "#")) or any(ch.isspace() for ch in stripped):
        return ""
    return stripped


def is_private_lan_host(raw: str) -> bool:
    clean = normalize_host(raw)
    if not clean:
        return False
    host_port = clean.split("/", 1)[0].lower()
    if ":" in host_port:
        host, port_str = host_port.rsplit(":", 1)
        if not port_str.isdigit():
            return False
        port = int(port_str)
        if port < 1 or port > 65535:
            return False
    else:
        host = host_port
    if host == "localhost" or MDNS_LOCAL_RE.match(host):
        return True
    try:
        ip = ipaddress.ip_address(host)
        return isinstance(ip, ipaddress.IPv4Address) and (ip.is_private or ip.is_loopback)
    except ValueError:
        return False


def is_private_subnet_prefix(raw: str):
    cleaned = raw.strip().rstrip(".").removesuffix("/24")
    parts = cleaned.split(".")
    if len(parts) == 4:
        octets_str = parts[:3]
    elif len(parts) == 3:
        octets_str = parts
    else:
        return None
    if not all(p.isdigit() for p in octets_str):
        return None
    octets = [int(p) for p in octets_str]
    if not all(0 <= n <= 255 for n in octets):
        return None
    a, b, _ = octets
    if a == 10 or (a == 192 and b == 168) or (a == 172 and 16 <= b <= 31):
        return f"{octets[0]}.{octets[1]}.{octets[2]}"
    return None


def is_allowed_origin(origin: str, extra_origins=None) -> bool:
    if not origin:
        return True
    norm = origin.rstrip("/").lower()
    if LOOPBACK_ORIGIN_RE.match(norm):
        return True
    if norm in DEFAULT_ALLOWED_ORIGINS:
        return True
    if extra_origins:
        return norm in extra_origins
    return False


def make_lan_ssl_context() -> ssl.SSLContext:
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    return ctx


LAN_SSL_CONTEXT = make_lan_ssl_context()


def read_json_bounded(resp, max_bytes: int = MAX_RESPONSE_BYTES):
    data = resp.read(max_bytes + 1)
    if len(data) > max_bytes:
        raise ValueError("Upstream response exceeded size limit.")
    return json.loads(data.decode("utf-8"))


def gateway_request(host: str, path: str, method: str = "GET", payload=None, token: str = ""):
    if not is_private_lan_host(host):
        raise ValueError("Gateway host must be a private LAN IPv4 address or .local hostname.")
    url = f"https://{host}{path}"
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["Cookie"] = f"AuthCookie={token}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, context=LAN_SSL_CONTEXT, timeout=5) as resp:
        return read_json_bounded(resp)


def fetch_powerwall_snapshot(host: str, email: str, password: str, allow_cached_token: bool = True):
    global cached_token
    if not host:
        raise ValueError("POWERWALL_HOST is not configured.")
    if not is_private_lan_host(host):
        raise PermissionError("Powerwall target must be a private LAN IPv4 address or .local hostname.")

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

    token = ""
    if allow_cached_token:
        with token_lock:
            token = cached_token
            if not token and password:
                token = do_login(password)
                cached_token = token

    try:
        soe = gateway_request(host, "/api/system_status/soe", token=token)
        agg = gateway_request(host, "/api/meters/aggregates", token=token)
    except urllib.error.HTTPError as err:
        if err.code in (401, 403) and password and allow_cached_token:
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
    if not is_private_lan_host(host):
        raise PermissionError("Wall Connector target must be a private LAN IPv4 address or .local hostname.")
    req = urllib.request.Request(f"http://{host}/api/1/vitals", headers={"Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=4) as resp:
        return read_json_bounded(resp, max_bytes=64 * 1024)


def probe_ip(ip: str):
    # 1. Check TCP 443 for Tesla Energy Products TLS certificate
    try:
        with socket.create_connection((ip, 443), timeout=0.3) as sock:
            with LAN_SSL_CONTEXT.wrap_socket(sock, server_hostname=ip) as ssock:
                der = ssock.getpeercert(binary_form=True)
                if der and (b"Tesla" in der or b"powerwall" in der.lower() or b"teg" in der.lower()):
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
                    data = read_json_bounded(resp, max_bytes=64 * 1024)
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
    prefix = is_private_subnet_prefix(raw_prefix)
    if not prefix:
        raise ValueError("Subnet prefix must be a private RFC 1918 /24 range (10.x.x, 172.16-31.x, or 192.168.x).")
    ips = [f"{prefix}.{i}" for i in range(1, 255)]
    found = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=48) as pool:
        for res in pool.map(probe_ip, ips):
            if res:
                found.append(res)
    found.sort(key=lambda d: (0 if d["kind"] == "powerwall" else 1, int(d["ip"].split(".")[-1])))
    return found


class HallstatHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(
        self,
        *args,
        pw_host="",
        pw_email="",
        pw_password="",
        wc_host="",
        allowed_origins=None,
        **kwargs,
    ):
        self.pw_host = pw_host
        self.pw_email = pw_email
        self.pw_password = pw_password
        self.wc_host = wc_host
        self.allowed_origins = allowed_origins or set()
        super().__init__(*args, directory=DOCS_DIR, **kwargs)

    def end_headers(self):
        origin = self.headers.get("Origin", "")
        if origin and is_allowed_origin(origin, self.allowed_origins):
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header(
                "Access-Control-Allow-Headers",
                "Content-Type, Authorization, X-Powerwall-Host, X-WallConnector-Host",
            )
            self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
        self.send_header("Vary", "Origin")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Permissions-Policy", "geolocation=(self), camera=(), microphone=()")
        self.send_header("Content-Security-Policy", CSP_HEADER)
        super().end_headers()

    def _reject_disallowed_origin(self) -> bool:
        origin = self.headers.get("Origin", "")
        if origin and not is_allowed_origin(origin, self.allowed_origins):
            self._send_json(403, {"error": "Origin not permitted."})
            return True
        return False

    def do_OPTIONS(self):
        if self._reject_disallowed_origin():
            return
        self.send_response(204)
        self.end_headers()

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path.startswith("/api/") and self._reject_disallowed_origin():
            return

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
            try:
                self._send_json(200, {"devices": discover_subnet(subnet)})
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            return

        if parsed.path == "/api/wallconnector/vitals":
            header_host = self.headers.get("X-WallConnector-Host", "")
            host = normalize_host(header_host or self.wc_host)
            try:
                self._send_json(200, fetch_wall_connector_vitals(host))
            except PermissionError as err:
                self._send_json(403, {"error": str(err)})
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            except urllib.error.HTTPError as err:
                self._send_json(502, {"error": f"Wall Connector returned HTTP {err.code}."})
            except Exception:
                self._send_json(502, {"error": "Wall Connector unreachable on LAN."})
            return

        if parsed.path == "/api/powerwall/status":
            header_host = self.headers.get("X-Powerwall-Host", "")
            host = normalize_host(header_host or self.pw_host)
            # Only forward CLI credentials and cached token to the configured gateway host
            is_configured_host = bool(self.pw_host) and (host.lower() == self.pw_host.lower())
            pw_to_use = self.pw_password if is_configured_host else ""
            email_to_use = self.pw_email if is_configured_host else ""
            try:
                snapshot = fetch_powerwall_snapshot(
                    host,
                    email_to_use,
                    pw_to_use,
                    allow_cached_token=is_configured_host,
                )
                self._send_json(200, snapshot)
            except PermissionError as err:
                self._send_json(403, {"error": str(err)})
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            except urllib.error.HTTPError as err:
                self._send_json(502, {"error": f"Gateway returned HTTP {err.code}."})
            except Exception:
                self._send_json(502, {"error": "Gateway unreachable on LAN."})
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
    parser.add_argument(
        "--allowed-origin",
        action="append",
        default=[],
        help="Additional trusted browser Origin allowed to call /api/* (repeatable)",
    )
    args = parser.parse_args()

    extra_origins = {
        o.strip().rstrip("/").lower()
        for raw in args.allowed_origin
        for o in raw.split(",")
        if o.strip()
    }
    handler = functools.partial(
        HallstatHandler,
        pw_host=normalize_host(args.gateway_ip),
        pw_email=args.email,
        pw_password=args.password,
        wc_host=normalize_host(args.wall_connector_ip),
        allowed_origins=extra_origins,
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
