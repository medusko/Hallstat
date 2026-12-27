#!/usr/bin/env python3
"""
Hallstat Standalone Web Server, LAN Scanner & Tesla Energy Companion Proxy

What it does:
- Serves the docs/ hallway dashboard on http://127.0.0.1:8787 (default)
- Proxies Powerwall Gateway HTTPS endpoints (/api/powerwall/status)
- Proxies Tesla Gen 3 Wall Connector vitals (/api/wallconnector/vitals)
- Provides LAN discovery (/api/powerwall/discover?subnet=192.168.0)

Usage:
    # Loopback only (recommended). Password comes from the environment:
    POWERWALL_PASSWORD='ABCDE' python3 server/hallstat_server.py \\
        --gateway-ip 192.168.0.55 --wall-connector-ip 192.168.0.42

    # Or type the password at a hidden prompt:
    python3 server/hallstat_server.py --prompt-password

    # LAN exposure (phones, tablets, Android/iOS apps on the same network).
    # An API token is mandatory; one is generated and printed when not supplied.
    HALLSTAT_TOKEN='long-random-value' python3 server/hallstat_server.py --bind 0.0.0.0

Credentials:
- The gateway customer password is read from the POWERWALL_PASSWORD environment
  variable or from a hidden prompt (--prompt-password). The old --password flag
  was removed because command-line values are visible to other local users
  through `ps`. Passing it exits with an explanatory error.
- The password and the cached gateway token are only ever used for the
  configured --gateway-ip, never for X-Powerwall-Host overrides.
- Gateway logins back off for 5 minutes after an HTTP 401 or 429 response so a
  wrong password cannot lock the gateway out through repeated retries.

API access rules (/api/*):
- Every request must carry the header `X-Hallstat: 1`. Browsers treat this as a
  non-simple header, so cross-site pages cannot issue silent GETs; they must pass
  a CORS preflight that only allowlisted origins satisfy.
- The Host header must match the server (127.0.0.1, localhost, the bind address,
  the machine hostname, or --allowed-host values, on the listening port). This
  blocks DNS rebinding. On a LAN bind, private IPv4 literals and .local names on
  the listening port are accepted as well.
- Token flow: when --bind is not a loopback address, an API token is required.
  Supply it with HALLSTAT_TOKEN (preferred, not visible in `ps`) or --api-token,
  or let the server generate one at startup. Clients send it in the header
  `X-Hallstat-Token: <token>`; it is compared in constant time. The web
  dashboard has a "Companion API Token" field (kept in sessionStorage for the
  current tab only), and the Android/iOS apps send the same header on
  /api/powerwall/status. A token supplied on a loopback bind is enforced too.
- Only one LAN discovery scan runs at a time (HTTP 429 while busy).

Browser origins:
- Loopback origins (http://127.0.0.1:*, http://localhost:*) are always allowed.
- https://medusko.github.io is allowed by default so the hosted dashboard can
  talk to a companion on 127.0.0.1. Disable it with --no-hosted-origin when you
  only use the locally served dashboard.
- Add other trusted origins with --allowed-origin (repeatable).

Upstream hardening:
- Upstream targets must be RFC 1918 IPv4 addresses or .local names that resolve
  to RFC 1918 addresses. Loopback, 0.0.0.0 and link-local targets are rejected.
  Powerwall targets may only use port 443, Wall Connector targets port 80.
- HTTP redirects are never followed and environment HTTP proxies are ignored,
  so auth headers cannot leak and the private-host checks cannot be bypassed.
- Bounded response reads (512 KB cap) and a singleton LAN TLS context.
- HTTP security headers (CSP, X-Content-Type-Options, X-Frame-Options,
  Referrer-Policy, Permissions-Policy) and no directory listings.

pypowerwall compatibility: this server does not serve /soe or /aggregates; the
dashboards fall back to those paths only when pointed at a pypowerwall proxy,
and those requests never carry the Hallstat headers.
"""

import argparse
import concurrent.futures
import functools
import getpass
import hmac
import http.server
import ipaddress
import json
import os
import re
import secrets
import socket
import ssl
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_DIR = os.path.dirname(BASE_DIR)
DOCS_DIR = os.path.join(PROJECT_DIR, "docs")
MAX_RESPONSE_BYTES = 512 * 1024
MDNS_LOCAL_RE = re.compile(r"^[a-z0-9-]+(\.[a-z0-9-]+)*\.local$")
LOOPBACK_ORIGIN_RE = re.compile(r"^https?://(127\.0\.0\.1|localhost|\[::1\])(:\d{1,5})?$")
HOSTED_ORIGIN = "https://medusko.github.io"
POWERWALL_PORTS = frozenset({443})
WALL_CONNECTOR_PORTS = frozenset({80})
LOGIN_BACKOFF_SECONDS = 300
OPERATION_CACHE_SECONDS = 300
# Several wall tablets and phones often poll at the same moment; serve them one gateway read.
SNAPSHOT_CACHE_SECONDS = 2.0
SNAPSHOT_CACHE_MAX_ENTRIES = 8
CLIENT_SOCKET_TIMEOUT_SECONDS = 30
API_FLAG_HEADER = "X-Hallstat"
API_TOKEN_HEADER = "X-Hallstat-Token"
RFC1918_NETWORKS = (
    ipaddress.ip_network("10.0.0.0/8"),
    ipaddress.ip_network("172.16.0.0/12"),
    ipaddress.ip_network("192.168.0.0/16"),
)
# Keep in sync with the CSP meta tag in docs/index.html.
CSP_HEADER = (
    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; "
    "img-src 'self' data: https://services.arcgisonline.com https://tile.openstreetmap.org https://tilecache.rainviewer.com; "
    "connect-src 'self' https://api.open-meteo.com https://air-quality-api.open-meteo.com "
    "https://geocoding-api.open-meteo.com https://api.met.no https://api.weather.gov https://api.rainviewer.com "
    "https://services.arcgisonline.com https://tile.openstreetmap.org https://tilecache.rainviewer.com https://api.bigdatacloud.net "
    "https://get.geojs.io https://*.local https://*.local:* http:; "
    "object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'none'"
)

token_lock = threading.Lock()
cached_token = ""
login_blocked_until = 0.0

operation_lock = threading.Lock()
operation_cache = {}  # host -> (monotonic timestamp, payload)

snapshot_lock = threading.Lock()
snapshot_cache = {}  # (host, allow_cached_token) -> (monotonic timestamp, payload)

discovery_lock = threading.Lock()
UPSTREAM_POOL = concurrent.futures.ThreadPoolExecutor(max_workers=8, thread_name_prefix="hallstat-upstream")


def normalize_host(raw: str) -> str:
    stripped = (raw or "").strip()
    lowered = stripped.lower()
    for prefix in ("https://", "http://"):
        if lowered.startswith(prefix):
            stripped = stripped[len(prefix):]
            break
    stripped = stripped.rstrip("/")
    if not stripped:
        return ""
    if any(ch in stripped for ch in ("@", "\\", "?", "#", "/")) or any(ch.isspace() for ch in stripped):
        return ""
    return stripped.lower()


def split_host_port(clean: str):
    """Return (host, port or None) for a normalized host string, or None if malformed."""
    if not clean:
        return None
    if ":" in clean:
        host, port_str = clean.rsplit(":", 1)
        if not port_str.isdigit():
            return None
        port = int(port_str)
        if port < 1 or port > 65535:
            return None
        return host, port
    return clean, None


def is_rfc1918(ip) -> bool:
    return isinstance(ip, ipaddress.IPv4Address) and any(ip in net for net in RFC1918_NETWORKS)


def is_private_lan_host(raw: str, allowed_ports=None) -> bool:
    """True for RFC 1918 IPv4 literals or .local names, optionally restricted to allowed ports."""
    parsed = split_host_port(normalize_host(raw))
    if not parsed:
        return False
    host, port = parsed
    if port is not None and allowed_ports is not None and port not in allowed_ports:
        return False
    if MDNS_LOCAL_RE.match(host):
        return True
    try:
        return is_rfc1918(ipaddress.ip_address(host))
    except ValueError:
        return False


def resolves_to_private_lan(host: str) -> bool:
    try:
        infos = socket.getaddrinfo(host, None, family=socket.AF_INET, type=socket.SOCK_STREAM)
    except OSError:
        return False
    addrs = {info[4][0] for info in infos}
    try:
        return bool(addrs) and all(is_rfc1918(ipaddress.ip_address(a)) for a in addrs)
    except ValueError:
        return False


def validate_upstream(host: str, allowed_ports, label: str) -> None:
    if not host:
        raise ValueError(f"{label} host is not configured.")
    if not is_private_lan_host(host, allowed_ports):
        ports = ", ".join(str(p) for p in sorted(allowed_ports))
        raise PermissionError(
            f"{label} target must be a private RFC 1918 IPv4 address or .local hostname (port {ports})."
        )
    bare = split_host_port(host)[0]
    if MDNS_LOCAL_RE.match(bare) and not resolves_to_private_lan(bare):
        raise PermissionError(f"{label} .local hostname must resolve to a private RFC 1918 address.")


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


def is_allowed_origin(origin: str, extra_origins=None, allow_hosted: bool = True) -> bool:
    if not origin:
        return True
    norm = origin.rstrip("/").lower()
    if LOOPBACK_ORIGIN_RE.match(norm):
        return True
    if allow_hosted and norm == HOSTED_ORIGIN:
        return True
    return bool(extra_origins) and norm in extra_origins


def make_lan_ssl_context() -> ssl.SSLContext:
    # Tesla gateways use self-signed certificates; targets are restricted to RFC 1918 hosts.
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    return ctx


class NoRedirectHandler(urllib.request.HTTPRedirectHandler):
    """Refuse every redirect so auth headers are never forwarded to another host."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


LAN_SSL_CONTEXT = make_lan_ssl_context()
LAN_OPENER = urllib.request.build_opener(
    urllib.request.ProxyHandler({}),
    NoRedirectHandler(),
    urllib.request.HTTPSHandler(context=LAN_SSL_CONTEXT),
)


def read_json_bounded(resp, max_bytes: int = MAX_RESPONSE_BYTES):
    data = resp.read(max_bytes + 1)
    if len(data) > max_bytes:
        raise ValueError("Upstream response exceeded size limit.")
    return json.loads(data.decode("utf-8"))


def gateway_request(host: str, path: str, method: str = "GET", payload=None, token: str = ""):
    validate_upstream(host, POWERWALL_PORTS, "Gateway")
    url = f"https://{host}{path}"
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["Cookie"] = f"AuthCookie={token}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with LAN_OPENER.open(req, timeout=5) as resp:
        return read_json_bounded(resp)


def _login_locked(host: str, email: str, password: str) -> str:
    """Log in to the gateway. Caller must hold token_lock. Returns "" while backing off."""
    global login_blocked_until
    trimmed = (password or "").strip()
    if not trimmed or time.monotonic() < login_blocked_until:
        return ""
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
        except urllib.error.HTTPError as err:
            if err.code == 429:
                login_blocked_until = time.monotonic() + LOGIN_BACKOFF_SECONDS
                raise
            if err.code == 401:
                last_err = err
                continue
            raise
        token = login_resp.get("token", "") if isinstance(login_resp, dict) else ""
        return token if isinstance(token, str) else ""
    login_blocked_until = time.monotonic() + LOGIN_BACKOFF_SECONDS
    if last_err:
        raise last_err
    return ""


def _refresh_token(host: str, email: str, password: str) -> str:
    global cached_token
    with token_lock:
        cached_token = ""
        token = _login_locked(host, email, password)
        if token:
            cached_token = token
        return token


def _get_operation(host: str, token: str):
    """Backup reserve and mode change rarely; cache them for OPERATION_CACHE_SECONDS."""
    now = time.monotonic()
    with operation_lock:
        entry = operation_cache.get(host)
    if entry and now - entry[0] < OPERATION_CACHE_SECONDS:
        return entry[1]
    try:
        operation = gateway_request(host, "/api/operation", token=token)
    except Exception:
        return entry[1] if entry else None
    with operation_lock:
        operation_cache.pop(host, None)
        operation_cache[host] = (now, operation)
        while len(operation_cache) > 16:
            operation_cache.pop(next(iter(operation_cache)))
    return operation


def _safe_result(future):
    try:
        return future.result()
    except Exception:
        return None


def fetch_powerwall_snapshot(host: str, email: str, password: str, allow_cached_token: bool = True):
    """Return a gateway snapshot, reusing one fetched within SNAPSHOT_CACHE_SECONDS."""
    validate_upstream(host, POWERWALL_PORTS, "Powerwall")
    key = (host, bool(allow_cached_token))
    now = time.monotonic()
    with snapshot_lock:
        entry = snapshot_cache.get(key)
    if entry and now - entry[0] < SNAPSHOT_CACHE_SECONDS:
        return entry[1]
    snapshot = _fetch_powerwall_snapshot_uncached(host, email, password, allow_cached_token)
    with snapshot_lock:
        snapshot_cache.pop(key, None)
        snapshot_cache[key] = (time.monotonic(), snapshot)
        while len(snapshot_cache) > SNAPSHOT_CACHE_MAX_ENTRIES:
            snapshot_cache.pop(next(iter(snapshot_cache)))
    return snapshot


def _fetch_powerwall_snapshot_uncached(host: str, email: str, password: str, allow_cached_token: bool):
    global cached_token

    token = ""
    if allow_cached_token:
        with token_lock:
            token = cached_token
            if not token:
                token = _login_locked(host, email, password)
                if token:
                    cached_token = token

    def fetch_all(tok: str):
        soe_f = UPSTREAM_POOL.submit(gateway_request, host, "/api/system_status/soe", token=tok)
        agg_f = UPSTREAM_POOL.submit(gateway_request, host, "/api/meters/aggregates", token=tok)
        grid_f = UPSTREAM_POOL.submit(gateway_request, host, "/api/system_status/grid_status", token=tok)
        op_f = UPSTREAM_POOL.submit(_get_operation, host, tok)
        return soe_f.result(), agg_f.result(), grid_f, op_f

    try:
        soe, agg, grid_f, op_f = fetch_all(token)
    except urllib.error.HTTPError as err:
        if err.code not in (401, 403) or not (password and allow_cached_token):
            raise
        token = _refresh_token(host, email, password)
        if not token:
            raise
        soe, agg, grid_f, op_f = fetch_all(token)

    return {
        "soe": soe,
        "aggregates": agg,
        "grid_status": _safe_result(grid_f),
        "operation": _safe_result(op_f),
    }


def fetch_wall_connector_vitals(host: str):
    validate_upstream(host, WALL_CONNECTOR_PORTS, "Wall Connector")
    req = urllib.request.Request(f"http://{host}/api/1/vitals", headers={"Accept": "application/json"})
    with LAN_OPENER.open(req, timeout=4) as resp:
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
        req = urllib.request.Request(f"http://{ip}/api/1/version", headers={"Accept": "application/json"})
        with LAN_OPENER.open(req, timeout=0.5) as resp:
            if resp.status == 200:
                data = read_json_bounded(resp, max_bytes=64 * 1024)
                serial = str(data.get("serial_number", ""))
                fw = str(data.get("firmware_version", "")).split("+")[0]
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


class ServerConfig:
    def __init__(
        self,
        *,
        port: int,
        loopback_bind: bool,
        pw_host: str = "",
        pw_email: str = "",
        pw_password: str = "",
        wc_host: str = "",
        allowed_origins=None,
        allow_hosted_origin: bool = True,
        allowed_hosts=None,
        api_token: str = "",
    ):
        self.port = port
        self.loopback_bind = loopback_bind
        self.pw_host = pw_host
        self.pw_email = pw_email
        self.pw_password = pw_password
        self.wc_host = wc_host
        self.allowed_origins = allowed_origins or set()
        self.allow_hosted_origin = allow_hosted_origin
        self.allowed_hosts = allowed_hosts or set()
        self.api_token = api_token


class HallstatHandler(http.server.SimpleHTTPRequestHandler):
    server_version = "Hallstat"
    sys_version = ""
    # Drop idle or stalled client sockets (e.g. a tablet that slept mid-request) instead of
    # pinning a handler thread forever.
    timeout = CLIENT_SOCKET_TIMEOUT_SECONDS

    def __init__(self, *args, config: ServerConfig, **kwargs):
        self.cfg = config
        super().__init__(*args, directory=DOCS_DIR, **kwargs)

    # ---- request guards -------------------------------------------------

    def _origin_ok(self) -> bool:
        origin = self.headers.get("Origin", "")
        return is_allowed_origin(origin, self.cfg.allowed_origins, self.cfg.allow_hosted_origin)

    def _host_ok(self) -> bool:
        parsed = split_host_port(self.headers.get("Host", "").strip().lower())
        if not parsed:
            return False
        host, port = parsed
        if (port if port is not None else 80) != self.cfg.port:
            return False
        if host in self.cfg.allowed_hosts:
            return True
        if self.cfg.loopback_bind:
            return False
        # LAN bind: IP literals and .local names cannot be DNS-rebinding attacker domains.
        if MDNS_LOCAL_RE.match(host):
            return True
        try:
            ip = ipaddress.ip_address(host)
        except ValueError:
            return False
        return is_rfc1918(ip) or ip.is_loopback

    def _reject_bad_host(self) -> bool:
        if not self._host_ok():
            self._send_json(403, {"error": "Host header not permitted."})
            return True
        return False

    def _reject_api_request(self) -> bool:
        if not self._origin_ok():
            self._send_json(403, {"error": "Origin not permitted."})
            return True
        if self.headers.get(API_FLAG_HEADER, "") != "1":
            self._send_json(403, {"error": f"Missing {API_FLAG_HEADER}: 1 header."})
            return True
        if self.cfg.api_token:
            provided = self.headers.get(API_TOKEN_HEADER, "")
            if not hmac.compare_digest(provided.encode("utf-8"), self.cfg.api_token.encode("utf-8")):
                self._send_json(401, {"error": f"Missing or invalid {API_TOKEN_HEADER} header."})
                return True
        return False

    # ---- response headers -------------------------------------------------

    def end_headers(self):
        origin = self.headers.get("Origin", "")
        if origin and self._origin_ok():
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header(
                "Access-Control-Allow-Headers",
                f"Content-Type, {API_FLAG_HEADER}, {API_TOKEN_HEADER}, X-Powerwall-Host, X-WallConnector-Host",
            )
            self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
            self.send_header("Access-Control-Max-Age", "600")
            if self.headers.get("Access-Control-Request-Private-Network", "").lower() == "true":
                self.send_header("Access-Control-Allow-Private-Network", "true")
        self.send_header("Vary", "Origin")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Permissions-Policy", "geolocation=(self), camera=(), microphone=()")
        self.send_header("Content-Security-Policy", CSP_HEADER)
        super().end_headers()

    def list_directory(self, path):
        self.send_error(404, "Not found")
        return None

    # ---- verbs -------------------------------------------------------------

    def do_OPTIONS(self):
        if self._reject_bad_host():
            return
        if not self._origin_ok():
            self._send_json(403, {"error": "Origin not permitted."})
            return
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_HEAD(self):
        if self._reject_bad_host():
            return
        if urllib.parse.urlparse(self.path).path.startswith("/api/"):
            self._send_json(405, {"error": "Method not allowed."})
            return
        super().do_HEAD()

    def do_GET(self):
        if self._reject_bad_host():
            return
        parsed = urllib.parse.urlparse(self.path)
        if not parsed.path.startswith("/api/"):
            super().do_GET()
            return
        if self._reject_api_request():
            return

        if parsed.path == "/api/powerwall/health":
            self._send_json(
                200,
                {
                    "status": "ok",
                    "gateway_configured": bool(self.cfg.pw_host),
                    "wall_connector_configured": bool(self.cfg.wc_host),
                },
            )
            return

        if parsed.path == "/api/powerwall/discover":
            qs = urllib.parse.parse_qs(parsed.query)
            subnet = qs.get("subnet", ["192.168.0"])[0]
            if not discovery_lock.acquire(blocking=False):
                self._send_json(429, {"error": "A LAN discovery scan is already running."})
                return
            try:
                self._send_json(200, {"devices": discover_subnet(subnet)})
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            finally:
                discovery_lock.release()
            return

        if parsed.path == "/api/wallconnector/vitals":
            header_host = self.headers.get("X-WallConnector-Host", "")
            host = normalize_host(header_host) if header_host else self.cfg.wc_host
            if header_host and not host:
                self._send_json(400, {"error": "Invalid X-WallConnector-Host header."})
                return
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
            host = normalize_host(header_host) if header_host else self.cfg.pw_host
            if header_host and not host:
                self._send_json(400, {"error": "Invalid X-Powerwall-Host header."})
                return
            # Only forward configured credentials and the cached token to the configured gateway host
            is_configured_host = bool(self.cfg.pw_host) and host == self.cfg.pw_host
            try:
                snapshot = fetch_powerwall_snapshot(
                    host,
                    self.cfg.pw_email if is_configured_host else "",
                    self.cfg.pw_password if is_configured_host else "",
                    allow_cached_token=is_configured_host,
                )
                self._send_json(200, snapshot)
            except PermissionError as err:
                self._send_json(403, {"error": str(err)})
            except ValueError as err:
                self._send_json(400, {"error": str(err)})
            except urllib.error.HTTPError as err:
                hint = ""
                if err.code in (401, 403, 429) and time.monotonic() < login_blocked_until:
                    hint = " Login is paused for up to 5 minutes after a rejected password."
                self._send_json(502, {"error": f"Gateway returned HTTP {err.code}.{hint}"})
            except Exception:
                self._send_json(502, {"error": "Gateway unreachable on LAN."})
            return

        self._send_json(404, {"error": "Unknown API route."})

    def _send_json(self, code: int, payload: dict):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)


def is_loopback_bind(bind: str) -> bool:
    if bind.strip().lower() == "localhost":
        return True
    try:
        return ipaddress.ip_address(bind.strip()).is_loopback
    except ValueError:
        return False


def configured_lan_host(raw: str, ports, label: str) -> str:
    host = normalize_host(raw)
    if host and not is_private_lan_host(host, ports):
        print(f"WARNING: ignoring {label} '{raw}': not a private RFC 1918 IPv4 or .local host on an allowed port.")
        return ""
    return host


def main():
    try:
        sys.stdout.reconfigure(line_buffering=True)  # show startup notes promptly under service managers
    except (AttributeError, ValueError):
        pass
    parser = argparse.ArgumentParser(
        description="Hallstat web dashboard and Tesla Energy companion proxy",
        epilog="Set POWERWALL_PASSWORD (or use --prompt-password) for gateway login. See the module docstring for the API token flow.",
    )
    parser.add_argument("--bind", default="127.0.0.1", help="Bind address (default: 127.0.0.1). Non-loopback binds require an API token.")
    parser.add_argument("--port", type=int, default=8787, help="Port to listen on (default: 8787)")
    parser.add_argument("--gateway-ip", default=os.environ.get("POWERWALL_HOST", "192.168.0.55"), help="Local Powerwall Gateway IP (env POWERWALL_HOST)")
    parser.add_argument("--wall-connector-ip", default=os.environ.get("WALL_CONNECTOR_HOST", "192.168.0.42"), help="Local Gen 3 Wall Connector IP (env WALL_CONNECTOR_HOST)")
    parser.add_argument("--email", default=os.environ.get("POWERWALL_EMAIL", ""), help="Tesla account email (optional, env POWERWALL_EMAIL)")
    parser.add_argument(
        "--prompt-password",
        action="store_true",
        help="Prompt for the gateway customer password with hidden input instead of reading POWERWALL_PASSWORD",
    )
    parser.add_argument("--password", help=argparse.SUPPRESS)
    parser.add_argument(
        "--api-token",
        default=os.environ.get("HALLSTAT_TOKEN", ""),
        help="Token clients must send as X-Hallstat-Token (prefer env HALLSTAT_TOKEN, CLI values are visible in ps)",
    )
    parser.add_argument(
        "--allowed-origin",
        action="append",
        default=[],
        help="Additional trusted browser Origin allowed to call /api/* (repeatable)",
    )
    parser.add_argument(
        "--allowed-host",
        action="append",
        default=[],
        help="Additional Host header name accepted by the server, e.g. a DNS name for this machine (repeatable)",
    )
    parser.add_argument(
        "--no-hosted-origin",
        action="store_true",
        help=f"Do not trust {HOSTED_ORIGIN} (the hosted dashboard) as a browser origin",
    )
    args = parser.parse_args()

    if args.password is not None:
        parser.error(
            "--password was removed because command-line values are visible to other local users via ps. "
            "Set the POWERWALL_PASSWORD environment variable or use --prompt-password instead."
        )

    password = os.environ.get("POWERWALL_PASSWORD", "")
    if args.prompt_password:
        try:
            password = getpass.getpass("Gateway customer password: ")
        except (EOFError, KeyboardInterrupt):
            print()
            sys.exit(1)

    extra_origins = {
        o.strip().rstrip("/").lower()
        for raw in args.allowed_origin
        for o in raw.split(",")
        if o.strip()
    }

    loopback_bind = is_loopback_bind(args.bind)
    api_token = (args.api_token or "").strip()
    generated_token = False
    if not loopback_bind and not api_token:
        api_token = secrets.token_urlsafe(24)
        generated_token = True

    allowed_hosts = {"127.0.0.1", "localhost", "[::1]"}
    bind_norm = args.bind.strip().lower()
    if bind_norm and bind_norm not in ("0.0.0.0", "::", ""):
        allowed_hosts.add(f"[{bind_norm}]" if ":" in bind_norm else bind_norm)
    if not loopback_bind:
        try:
            hostname = socket.gethostname().strip().lower()
            if hostname:
                allowed_hosts.add(hostname)
        except OSError:
            pass
    for raw in args.allowed_host:
        for h in raw.split(","):
            if h.strip():
                allowed_hosts.add(h.strip().lower())

    pw_host = configured_lan_host(args.gateway_ip, POWERWALL_PORTS, "--gateway-ip")
    wc_host = configured_lan_host(args.wall_connector_ip, WALL_CONNECTOR_PORTS, "--wall-connector-ip")

    config = ServerConfig(
        port=args.port,
        loopback_bind=loopback_bind,
        pw_host=pw_host,
        pw_email=args.email,
        pw_password=password,
        wc_host=wc_host,
        allowed_origins=extra_origins,
        allow_hosted_origin=not args.no_hosted_origin,
        allowed_hosts=allowed_hosts,
        api_token=api_token,
    )
    handler = functools.partial(HallstatHandler, config=config)
    server = http.server.ThreadingHTTPServer((args.bind, args.port), handler)
    print(f"Hallstat serving docs/ at http://{args.bind}:{args.port}")
    print(f"Powerwall target: https://{pw_host or '(not set)'} | Wall Connector target: http://{wc_host or '(not set)'}")
    if not loopback_bind:
        print(
            f"WARNING: --bind {args.bind} exposes the companion API to your network. "
            f"Every /api/* request must send {API_TOKEN_HEADER}."
        )
        if generated_token:
            print(f"Generated API token for this session (set HALLSTAT_TOKEN to keep it stable): {api_token}")
    elif api_token:
        print(f"API token enforced on /api/* via {API_TOKEN_HEADER}.")
    if config.allow_hosted_origin:
        print(f"Trusted browser origin: {HOSTED_ORIGIN} (disable with --no-hosted-origin)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
        UPSTREAM_POOL.shutdown(wait=False, cancel_futures=True)


if __name__ == "__main__":
    main()
