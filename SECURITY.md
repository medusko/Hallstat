# Security Policy

## Local Network Security Model

- All WAN weather, geocoding, air quality, and location requests require HTTPS (`network_security_config.xml`).
- Direct Tesla Powerwall Gateway and Gen 3 Wall Connector calls enforce strict RFC 1918 IPv4 (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`), loopback (`127.0.0.0/8`), `localhost`, or strict `.local` mDNS host validation, blocking non-LAN domains and URL injection patterns.
- LAN subnet discovery restricts scanning exclusively to private RFC 1918 `/24` prefixes.
- Direct local Powerwall Gateway HTTPS connections enforce Trust-On-First-Use (TOFU) SHA-256 leaf certificate fingerprint pinning stored inside Android Keystore-backed `EncryptedSharedPreferences` or Apple Keychain (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`). If a Gateway certificate unexpectedly changes, Hallstat aborts the TLS handshake before sending credentials until the user explicitly clears credentials in Settings.
- Android removes any legacy plaintext credential fallback and keeps credentials strictly in volatile memory if hardware Keystore is unavailable. Android 12+ cloud backup and device-to-device transfer rules (`data_extraction_rules.xml`, `backup_rules.xml`) exclude all preferences, files, and databases.
- Location privacy defaults to coarse neighborhood-level access (`ACCESS_COARSE_LOCATION` only on Android) and **Approximate Location Privacy (~1 km)** coordinate rounding (`2` decimal places) on outgoing Open-Meteo, Air Quality, NOAA/NWS, and reverse-geocoding requests.
- Never commit `keystore.properties`, `.keystore`, `.jks`, passwords, or gateway tokens to git.
- In the standalone web dashboard, Powerwall passwords stay strictly in volatile memory for the active browser session, remote API data is HTML-escaped to prevent DOM XSS, and strict Content Security Policy and `no-referrer` headers are enforced.
- The Python companion proxy (`server/hallstat_server.py`) replaces wildcard CORS with an explicit origin allowlist (`--allowed-origin` for custom origins), enforces bounded upstream reads (`512 KB`), emits hardened HTTP security headers, and isolates CLI credentials so they are never forwarded to overridden `X-Powerwall-Host` headers.

## Reporting a Vulnerability

Please report security issues privately to `privacy@medusko.com` or `support@medusko.com`.
