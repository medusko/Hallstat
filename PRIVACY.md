# Hallstat Privacy Policy

Last Updated: December 19, 2026

The hosted Medusko Privacy Portal for Hallstat is available at:
[https://medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)

## Local-First Summary

- **Zero Ads and Zero Tracking:** Hallstat includes no advertising SDKs (no Google AdMob) and collects no analytics, telemetry profiles, or Advertising IDs.
- **Direct Local Energy Communication:** Powerwall Gateway HTTPS requests, local `pypowerwall` proxy queries, and Tesla Gen 3 Wall Connector status reads stay strictly inside your local area network (LAN).
- **Credential Protection:**
  - **Android:** Gateway credentials and session tokens are encrypted locally via Android Keystore and `EncryptedSharedPreferences` (AES-256).
  - **Web:** Gateway passwords remain strictly in volatile session memory and are never written to `localStorage`.
- **Weather and Location Feeds:** Coordinates for your selected locations are sent directly over HTTPS to your chosen free feed (`api.open-meteo.com` or `api.weather.gov`). When GPS permission is unavailable, IP geolocation fallback (`get.geojs.io`) is used only if enabled in Settings.
- **LAN Auto-Discovery:** The optional network scanner checks private RFC1918 subnet hosts on ports 443 and 80 strictly when you tap Scan Network.

## Contact

- Privacy: `privacy@medusko.com`
- Support: `support@medusko.com`
