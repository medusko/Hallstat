# Security Policy

## Local Network Security Model

- All WAN weather, geocoding, air quality, and location requests require HTTPS (`network_security_config.xml`).
- Direct Tesla Powerwall Gateway and Gen 3 Wall Connector calls enforce strict RFC 1918 IPv4 (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`), loopback (`127.0.0.0/8`), `localhost`, or strict `.local` mDNS host validation, blocking non-LAN domains and URL injection patterns.
- LAN subnet discovery restricts scanning exclusively to private RFC 1918 `/24` prefixes.
- Direct local Powerwall Gateway HTTPS connections enforce Trust-On-First-Use (TOFU) SHA-256 leaf certificate fingerprint pinning stored inside Android Keystore-backed `EncryptedSharedPreferences` or Apple Keychain (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`). If a Gateway certificate unexpectedly changes, Hallstat aborts the TLS handshake before sending credentials until the user explicitly clears credentials in Settings.
- Android removes any legacy plaintext credential fallback and keeps credentials strictly in volatile memory if hardware Keystore is unavailable. Android 12+ cloud backup and device-to-device transfer rules (`data_extraction_rules.xml`, `backup_rules.xml`) exclude all preferences, files, and databases.
- Location privacy defaults to coarse neighborhood-level access (`ACCESS_COARSE_LOCATION` only on Android) and **Approximate Location Privacy (~1 km)** coordinate rounding (`2` decimal places) on outgoing Open-Meteo, Air Quality, NOAA/NWS, and reverse-geocoding requests.
- TLS pins are stored per host (Gateway by host, HTTPS LAN proxies by host:port). Testing or probing another host can never replace the saved Gateway pin, and HTTPS LAN proxies are pinned too instead of being trusted blindly.
- Gateway session tokens and cookies are bound to the host that issued them, so a token from a draft or test host is never replayed to another host. After a rejected password (HTTP 401/429), login attempts pause for 5 minutes to avoid Tesla Gateway lockouts.
- LAN requests never follow HTTP redirects, so auth headers and cookies cannot be bounced to another host.
- Proxy URLs are validated (http/https only, no credentials, query strings, or fragments). Cleartext `http://` is allowed only for private LAN proxies; remote proxies must use `https://` with system CA trust.
- Never commit `keystore.properties`, `.keystore`, `.jks`, passwords, or gateway tokens to git.
- In the standalone web dashboard, Powerwall passwords stay strictly in volatile memory for the active browser session, remote API data is HTML-escaped to prevent DOM XSS, and strict Content Security Policy and `no-referrer` headers are enforced.
- The Python companion proxy (`server/hallstat_server.py`) replaces wildcard CORS with an explicit origin allowlist (`--allowed-origin` for custom origins), enforces bounded upstream reads (`512 KB`), emits hardened HTTP security headers, and isolates CLI credentials so they are never forwarded to overridden `X-Powerwall-Host` headers.
- The companion validates the `Host` header (DNS rebinding defense), requires an `X-Hallstat: 1` header on `/api/*` (forces a CORS preflight), requires an `X-Hallstat-Token` API token when bound to a non-loopback address, refuses upstream redirects and environment proxies, restricts upstream targets to RFC 1918 or `.local` hosts on ports 443/80, allows one LAN scan at a time, and reads the Gateway password from `POWERWALL_PASSWORD` or a hidden prompt instead of the command line.

## Reporting a Vulnerability

Please report security issues privately to `privacy@medusko.com` or `support@medusko.com`.
