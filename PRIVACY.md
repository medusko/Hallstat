# Hallstat Privacy Policy

Last Updated: December 19, 2026 (revised for v1.0.0-beta.4 hardening)

The hosted Medusko Privacy Portal for Hallstat is available at:
[https://medusko.github.io/privacy/#hallstat](https://medusko.github.io/privacy/#hallstat)

## Local-First Summary

- **Zero Ads and Zero Tracking:** Hallstat includes no advertising SDKs (no Google AdMob) and collects no analytics, telemetry profiles, or Advertising IDs.
- **Direct Local Energy Communication:** Powerwall Gateway HTTPS requests, local `pypowerwall` proxy queries, and Tesla Gen 3 Wall Connector status reads stay strictly inside your local area network (LAN).
- **Credential Protection:**
  - **Android:** Gateway credentials and session tokens are encrypted locally via Android Keystore and `EncryptedSharedPreferences` (AES-256).
  - **Web:** Gateway passwords remain strictly in volatile session memory and are never written to `localStorage`.
- **Weather and Location Feeds:** Coordinates for your selected locations are sent directly over HTTPS to your chosen free feed (`api.open-meteo.com` or `api.weather.gov`, with automatic failover to `api.met.no` if the primary feed is unavailable or rate-limited), rounded to about 1 km by default. When precipitation is expected for the active location, Hallstat also fetches keyless basemap tiles from `services.arcgisonline.com` and `tile.openstreetmap.org` and weather radar tiles from `api.rainviewer.com` / `tilecache.rainviewer.com` using the same rounded coordinates. Weather, radar, air quality, pollen, and alerts refresh at most every 10 minutes, even when energy data refreshes every minute, which keeps location requests to third parties to a minimum.
- **IP Geolocation Is Opt-In:** IP-based current location (`get.geojs.io`) is off by default on Android, iOS, and Web. When you turn it on, your public IP is shared at most once per hour (6 hours on Web) and the result is cached in memory only.
- **No Location History on Disk (Web):** The web dashboard no longer stores current-location coordinates or your Tesla email in `localStorage`. The iOS app uses ephemeral network sessions with no on-disk response cache or cookies, and ships an Apple privacy manifest declaring no tracking.
- **LAN Auto-Discovery:** The optional network scanner checks private RFC1918 subnet hosts on ports 443 and 80 strictly when you tap Scan Network.

## Contact

- Privacy: `privacy@medusko.com`
- Support: `support@medusko.com`
