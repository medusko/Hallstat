# Security Policy

## Local Network Security Model

- All WAN weather, geocoding, and location requests require HTTPS (`network_security_config.xml`).
- Self-signed TLS relaxation is strictly limited to validated private RFC1918 / `.local` / loopback LAN hosts when communicating directly with a local Tesla Powerwall Gateway.
- Sensitive credentials on Android are stored inside hardware-backed `EncryptedSharedPreferences` (`AES256_SIV` keys and `AES256_GCM` values).
- Never commit `keystore.properties`, `.keystore`, `.jks`, passwords, or gateway tokens to git.
- In the standalone web dashboard, Powerwall passwords are held strictly in volatile memory for the active browser session.

## Reporting a Vulnerability

Please report security issues privately to `privacy@medusko.com` or `support@medusko.com`.
