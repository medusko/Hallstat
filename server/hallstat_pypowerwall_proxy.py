#!/usr/bin/env python3
"""
Local pypowerwall HTTP + HTTPS Proxy for Hallstat (HTTP 8675, optional HTTPS 8676).
- Restricted strictly to private RFC 1918 / loopback client IPs.
- Automatically uses v1r LAN TEDAPI if PW_GW_PWD / PW_PASSWORD is set, otherwise uses pypowerwall Cloud Mode (~/.hallstat_powerwall).
- Supports optional concurrent HTTPS listener (--tls-port / --tls-cert / --tls-key) with Chrome Private Network Access (Access-Control-Allow-Private-Network) so hosted HTTPS pages (such as https://medusko.github.io/Hallstat/) can query https://<host>.local:8676 when a local Root CA is trusted by the client OS.
- Serves /health, /api/powerwall/health, /soe, /aggregates, /api/system_status/soe,
  /api/meters/aggregates, /api/system_status/grid_status, /api/operation,
  /api/powerwall/status, /api/wallconnector/vitals, and /api/powerwall/discover.
"""

import argparse
import concurrent.futures
import http.server
import ipaddress
import json
import os
import re
import socket
import ssl
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

import pypowerwall
from pypowerwall import tesla_auth
import pypowerwall.cloud.teslapy as teslapy

AUTH_DIR = os.path.expanduser("~/.hallstat_powerwall")
AUTH_REFRESH_COOLDOWN_SECONDS = 300


def _tls12_httpx_verify(verify=True):
    """
    Cap Tesla OAuth and owner-api httpx connections to TLS 1.2 across all OSes.
    pypowerwall 0.28.4 only caps TLS 1.2 on macOS/Windows, whereas standalone
    Python builds on Linux (such as uv / python-build-standalone with OpenSSL 3.5+)
    produce the same TLS 1.3 ClientHello fingerprint that causes Tesla's WAF to
    issue tainted tokens on 8-hour refreshes (returning HTTP 403 on owner-api).
    """
    if verify is False:
        return False
    if isinstance(verify, (str, bytes, ssl.SSLContext)):
        return verify
    if hasattr(ssl, "TLSVersion") and hasattr(ssl.TLSVersion, "TLSv1_2"):
        ctx = ssl.create_default_context()
        ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ctx.maximum_version = ssl.TLSVersion.TLSv1_2
        return ctx
    return verify


teslapy.Tesla._httpx_auth_verify = staticmethod(_tls12_httpx_verify)
tesla_auth._httpx_auth_verify = _tls12_httpx_verify
MDNS_LOCAL_RE = re.compile(r"^[a-z0-9-]+(\.[a-z0-9-]+)*\.local$")
ALLOWED_CORS_HEADERS = (
    "Content-Type, Accept, X-Hallstat, X-Hallstat-Token, X-Powerwall-Host, X-WallConnector-Host"
)
RFC1918_NETWORKS = (
    ipaddress.ip_network("10.0.0.0/8"),
    ipaddress.ip_network("172.16.0.0/12"),
    ipaddress.ip_network("192.168.0.0/16"),
)
discovery_lock = threading.Lock()


class NoRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def make_lan_ssl_context() -> ssl.SSLContext:
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    return ctx


LAN_SSL_CONTEXT = make_lan_ssl_context()
LAN_OPENER = urllib.request.build_opener(
    urllib.request.ProxyHandler({}),
    NoRedirectHandler(),
    urllib.request.HTTPSHandler(context=LAN_SSL_CONTEXT),
)


def is_rfc1918_ipv4(ip) -> bool:
    return isinstance(ip, ipaddress.IPv4Address) and any(ip in net for net in RFC1918_NETWORKS)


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
    norm = origin.strip().rstrip("/").lower()
    if norm == "https://medusko.github.io":
        return True
    try:
        parsed = urllib.parse.urlparse(norm)
    except ValueError:
        return False
    if parsed.scheme not in ("http", "https") or not parsed.hostname:
        return False
    host = parsed.hostname.lower()
    if host in ("127.0.0.1", "localhost", "::1"):
        return True
    if MDNS_LOCAL_RE.match(host):
        return True
    return is_private_client(host)


def normalize_lan_host(raw: str) -> str:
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


def resolves_to_private_lan(host: str) -> bool:
    try:
        infos = socket.getaddrinfo(host, None, family=socket.AF_INET, type=socket.SOCK_STREAM)
    except OSError:
        return False
    addrs = {info[4][0] for info in infos}
    try:
        return bool(addrs) and all(is_rfc1918_ipv4(ipaddress.ip_address(a)) for a in addrs)
    except ValueError:
        return False


def validate_wall_connector_host(raw_host: str) -> str:
    clean = normalize_lan_host(raw_host)
    if not clean:
        raise ValueError("Wall Connector host is not configured.")
    parsed = split_host_port(clean)
    if not parsed:
        raise ValueError("Malformed Wall Connector host.")
    host, port = parsed
    if port is not None and port != 80:
        raise PermissionError("Wall Connector target must use port 80.")
    if MDNS_LOCAL_RE.match(host):
        if not resolves_to_private_lan(host):
            raise PermissionError("Wall Connector .local hostname must resolve to a private RFC 1918 address.")
        return clean
    try:
        ip = ipaddress.ip_address(host)
    except ValueError as exc:
        raise PermissionError("Wall Connector target must be a private RFC 1918 IPv4 address or .local hostname.") from exc
    if not is_rfc1918_ipv4(ip):
        raise PermissionError("Wall Connector target must be a private RFC 1918 IPv4 address.")
    return clean


def read_json_bounded(resp, max_bytes: int = 64 * 1024):
    data = resp.read(max_bytes + 1)
    if len(data) > max_bytes:
        raise ValueError("Upstream response exceeded size limit.")
    return json.loads(data.decode("utf-8"))


def fetch_wall_connector_vitals(raw_host: str) -> dict:
    clean = validate_wall_connector_host(raw_host)
    req = urllib.request.Request(f"http://{clean}/api/1/vitals", headers={"Accept": "application/json"})
    with LAN_OPENER.open(req, timeout=4) as resp:
        return read_json_bounded(resp)


def parse_private_subnet_prefix(raw: str):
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


def probe_lan_ip(ip: str):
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
    try:
        req = urllib.request.Request(f"http://{ip}/api/1/version", headers={"Accept": "application/json"})
        with LAN_OPENER.open(req, timeout=0.5) as resp:
            if resp.status == 200:
                data = read_json_bounded(resp)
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
    prefix = parse_private_subnet_prefix(raw_prefix)
    if not prefix:
        raise ValueError("Subnet prefix must be a private RFC 1918 /24 range (10.x.x, 172.16-31.x, or 192.168.x).")
    ips = [f"{prefix}.{i}" for i in range(1, 255)]
    found = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=48) as pool:
        for res in pool.map(probe_lan_ip, ips):
            if res:
                found.append(res)
    found.sort(key=lambda d: (0 if d["kind"] == "powerwall" else 1, int(d["ip"].split(".")[-1])))
    return found


def load_email() -> str:
    auth_file = os.path.join(AUTH_DIR, ".pypowerwall.auth")
    try:
        with open(auth_file, "r", encoding="utf-8") as f:
            data = json.load(f)
        return list(data.keys())[0]
    except Exception:
        return ""


def refresh_cloud_auth_file() -> str:
    auth_file = os.path.join(AUTH_DIR, ".pypowerwall.auth")
    with open(auth_file, "r", encoding="utf-8") as f:
        data = json.load(f)
    email = list(data.keys())[0]
    sso = data[email].get("sso") or {}
    rt = sso.get("refresh_token", "")
    if not rt:
        raise RuntimeError("No refresh_token present in .pypowerwall.auth")
    new_tok = tesla_auth._refresh_access_token(rt)
    new_tok.setdefault("refresh_token", rt)
    new_tok["expires_at"] = time.time() + int(new_tok.get("expires_in", 28800))
    sso.update(new_tok)
    data[email]["sso"] = sso
    fd = os.open(auth_file, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        json.dump(data, f)
    os.chmod(auth_file, 0o600)
    return email


class PowerwallBridge:
    def __init__(self, host: str = "", gw_pwd: str = "", password: str = "", cache_ttl: float = 10.0):
        self.lock = threading.Lock()
        self.cache_ttl = cache_ttl
        self.last_ts = 0.0
        self.last_refresh_attempt = 0.0
        self.last_snapshot = None
        self.use_cloud = True
        rsa_key = os.path.join(AUTH_DIR, "tedapi_rsa_private.pem")
        if host and (gw_pwd or password) and os.path.isfile(rsa_key):
            self.use_cloud = False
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
            self.pw = self._new_cloud_client(email)
            if getattr(self.pw, "mode", "") != "cloud":
                self._recover_cloud_session()

    def _new_cloud_client(self, email: str):
        return pypowerwall.Powerwall(
            cloudmode=True,
            fleetapi=False,
            authpath=AUTH_DIR,
            email=email,
            pwcacheexpire=int(self.cache_ttl),
        )

    def _recover_cloud_session(self) -> bool:
        now = time.monotonic()
        if not self.use_cloud or (now - self.last_refresh_attempt) < AUTH_REFRESH_COOLDOWN_SECONDS:
            return False
        self.last_refresh_attempt = now
        try:
            print("Refreshing Tesla OAuth token over TLS 1.2...", flush=True)
            email = refresh_cloud_auth_file()
            self.pw = self._new_cloud_client(email)
            return getattr(self.pw, "mode", "") == "cloud"
        except Exception as exc:
            print(f"Tesla OAuth TLS 1.2 refresh failed: {exc}", flush=True)
            return False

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
            if (not soe or not agg) and self._recover_cloud_session():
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


def make_handler(bridge: PowerwallBridge, default_wc_host: str, tls_enabled: bool):
    class Handler(http.server.BaseHTTPRequestHandler):
        # Drop idle or stalled client sockets instead of pinning a handler thread forever.
        timeout = 30

        def log_message(self, fmt, *a):
            return

        def _write_cors_headers(self):
            origin = self.headers.get("Origin", "")
            if is_allowed_cors_origin(origin):
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", ALLOWED_CORS_HEADERS)
                self.send_header("Access-Control-Max-Age", "600")
                if self.headers.get("Access-Control-Request-Private-Network", "").lower() == "true":
                    self.send_header("Access-Control-Allow-Private-Network", "true")
            self.send_header("Vary", "Origin")
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")

        def _send(self, code: int, obj: dict):
            body = json.dumps(obj).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self._write_cors_headers()
            self.end_headers()
            self.wfile.write(body)

        def do_OPTIONS(self):
            if not is_private_client(self.client_address[0]):
                self._send(403, {"error": "LAN only"})
                return
            self.send_response(204)
            self.send_header("Content-Length", "0")
            self._write_cors_headers()
            self.end_headers()

        def do_GET(self):
            if not is_private_client(self.client_address[0]):
                self._send(403, {"error": "LAN only"})
                return
            parsed = urllib.parse.urlparse(self.path)
            path = parsed.path

            if path in ("/health", "/api/powerwall/health"):
                self._send(200, {"status": "ok", "mode": bridge.pw.mode, "tls": tls_enabled})
                return

            if path == "/api/wallconnector/vitals":
                header_host = self.headers.get("X-WallConnector-Host", "")
                target_host = header_host if header_host.strip() else default_wc_host
                try:
                    self._send(200, fetch_wall_connector_vitals(target_host))
                except PermissionError as exc:
                    self._send(403, {"error": str(exc)})
                except ValueError as exc:
                    self._send(400, {"error": str(exc)})
                except urllib.error.HTTPError as exc:
                    self._send(502, {"error": f"Wall Connector returned HTTP {exc.code}."})
                except Exception:
                    self._send(502, {"error": "Wall Connector unreachable on LAN."})
                return

            if path == "/api/powerwall/discover":
                qs = urllib.parse.parse_qs(parsed.query)
                subnet = qs.get("subnet", ["192.168.0"])[0]
                if not discovery_lock.acquire(blocking=False):
                    self._send(429, {"error": "A LAN discovery scan is already running."})
                    return
                try:
                    self._send(200, {"devices": discover_subnet(subnet)})
                except ValueError as exc:
                    self._send(400, {"error": str(exc)})
                finally:
                    discovery_lock.release()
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

    return Handler


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--bind", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=int(os.environ.get("HALLSTAT_HTTP_PORT", "8675")))
    parser.add_argument("--tls-port", type=int, default=int(os.environ.get("HALLSTAT_TLS_PORT", "0")))
    parser.add_argument("--tls-cert", default=os.environ.get("HALLSTAT_TLS_CERT", ""))
    parser.add_argument("--tls-key", default=os.environ.get("HALLSTAT_TLS_KEY", ""))
    parser.add_argument("--host", default=os.environ.get("PW_HOST", ""))
    parser.add_argument("--gw-pwd", default=os.environ.get("PW_GW_PWD", ""))
    parser.add_argument("--password", default=os.environ.get("PW_PASSWORD", ""))
    parser.add_argument("--wall-connector-ip", default=os.environ.get("WALL_CONNECTOR_HOST", ""))
    args = parser.parse_args()

    bridge = PowerwallBridge(host=args.host, gw_pwd=args.gw_pwd, password=args.password)

    if args.tls_port > 0:
        if not args.tls_cert or not args.tls_key:
            parser.error("--tls-cert and --tls-key are required when --tls-port is enabled.")
        tls_ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        tls_ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        tls_ctx.load_cert_chain(certfile=args.tls_cert, keyfile=args.tls_key)
        tls_srv = http.server.ThreadingHTTPServer(
            (args.bind, args.tls_port),
            make_handler(bridge, args.wall_connector_ip, tls_enabled=True),
        )
        tls_srv.socket = tls_ctx.wrap_socket(tls_srv.socket, server_side=True)
        threading.Thread(target=tls_srv.serve_forever, name="hallstat-https", daemon=True).start()
        print(f"Hallstat pypowerwall HTTPS proxy listening on https://{args.bind}:{args.tls_port}", flush=True)

    http_srv = http.server.ThreadingHTTPServer(
        (args.bind, args.port),
        make_handler(bridge, args.wall_connector_ip, tls_enabled=False),
    )
    print(f"Hallstat pypowerwall HTTP proxy listening on http://{args.bind}:{args.port}", flush=True)
    http_srv.serve_forever()


if __name__ == "__main__":
    main()
