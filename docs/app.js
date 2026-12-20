(() => {
  const STORAGE_KEY = "hallstat_web_settings_v3";
  const COMPANION_TOKEN_KEY = "hallstat_companion_token";
  const FETCH_TIMEOUT_MS = 8000;
  const MIN_REFRESH_MS = 60000;
  const MIN_WEATHER_REFRESH_MS = 10 * 60 * 1000;
  const LOGIN_BACKOFF_MS = 5 * 60 * 1000;
  const IP_GEO_CACHE_TTL_MS = 6 * 60 * 60 * 1000;
  const MAX_LOCATIONS = 20;

  const DEFAULT_LOCATIONS = [
    { id: "current", isCurrent: true, name: "Current Location", region: "Detecting...", latitude: 37.7749, longitude: -122.4194 },
    { id: "custom_1", isCurrent: false, name: "San Francisco", region: "California, US", latitude: 37.7749, longitude: -122.4194 },
    { id: "custom_2", isCurrent: false, name: "New York", region: "New York, US", latitude: 40.7128, longitude: -74.0060 },
    { id: "custom_3", isCurrent: false, name: "Tokyo", region: "Japan", latitude: 35.6762, longitude: 139.6503 },
    { id: "custom_4", isCurrent: false, name: "Hallstatt", region: "Upper Austria, AT", latitude: 47.5622, longitude: 13.6493 }
  ];

  const defaultSettings = {
    theme: "dark",
    layout: "landscape",
    fullScreen: false,
    use24Hour: false,
    hideCurrentLocation: false,
    fontScalePercent: 100,
    unit: "F",
    feed: "open-meteo",
    refreshMs: 60000,
    idleReturnSeconds: 60,
    allowIpFallback: false,
    approximateLocationPrivacy: true,
    metrics: { sunrise: true, feels: true, wind: true, humidity: true, uv: true, sunset: true },
    locations: DEFAULT_LOCATIONS,
    powerwall: {
      mode: "demo",
      proxyUrl: "",
      gatewayHost: "192.168.0.55",
      showWallCharger: true,
      wallConnectorHost: "192.168.0.42"
    }
  };

  function normalizeLocations(raw, hideCurrent) {
    const customs = (Array.isArray(raw) ? raw : []).filter((l) => !l.isCurrent);
    if (hideCurrent) {
      return customs.length > 0 ? customs.slice(0, MAX_LOCATIONS) : structuredClone(DEFAULT_LOCATIONS.filter((l) => !l.isCurrent)).slice(0, MAX_LOCATIONS);
    }
    const cur = (Array.isArray(raw) ? raw : []).find((l) => l.isCurrent) || structuredClone(DEFAULT_LOCATIONS[0]);
    return [cur, ...customs.slice(0, MAX_LOCATIONS - 1)];
  }

  function aqiMeta(v) {
    if (v <= 50) return { label: "Good", color: "#10B981" };
    if (v <= 100) return { label: "Moderate", color: "#F59E0B" };
    if (v <= 150) return { label: "Unhealthy for Sensitive", color: "#F97316" };
    if (v <= 200) return { label: "Unhealthy", color: "#EF4444" };
    if (v <= 300) return { label: "Very Unhealthy", color: "#E11D48" };
    return { label: "Hazardous", color: "#9F1239" };
  }

  function escapeHtml(raw) {
    return String(raw ?? "")
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;")
      .replaceAll('"', "&quot;")
      .replaceAll("'", "&#39;");
  }

  function roundCoord(val, approx) {
    const num = Number(val);
    if (Number.isNaN(num)) return 0;
    return approx ? Math.round(num * 100) / 100 : Math.round(num * 10000) / 10000;
  }

  function fmtCoord(val, approx) {
    return roundCoord(val, approx).toFixed(approx ? 2 : 4);
  }

  function gridKey(lat, lon, approx) {
    return `${fmtCoord(lat, approx)},${fmtCoord(lon, approx)}`;
  }

  function normalizeLanHost(raw) {
    const stripped = String(raw || "").trim().replace(/^https?:\/\//i, "").replace(/\/+$/, "").toLowerCase();
    if (!stripped || /[@\\?#\/\s]/.test(stripped)) return "";
    return stripped;
  }

  function splitHostPort(clean) {
    if (!clean) return null;
    if (!clean.includes(":")) return { host: clean, port: null };
    const idx = clean.lastIndexOf(":");
    const portStr = clean.slice(idx + 1);
    if (!/^\d+$/.test(portStr)) return null;
    const port = Number(portStr);
    if (port < 1 || port > 65535) return null;
    return { host: clean.slice(0, idx), port };
  }

  function isMdnsHost(host) {
    return /^[a-z0-9-]+(\.[a-z0-9-]+)*\.local$/.test(host);
  }

  // RFC 1918 IPv4 literals or .local names only (no loopback, 0.0.0.0, or link-local), on allowed ports.
  function isPrivateLanHost(raw, allowedPorts) {
    const hp = splitHostPort(normalizeLanHost(raw));
    if (!hp) return false;
    if (hp.port !== null && Array.isArray(allowedPorts) && !allowedPorts.includes(hp.port)) return false;
    const host = hp.host;
    if (isMdnsHost(host)) return true;
    const parts = host.split(".");
    if (parts.length !== 4 || !parts.every((p) => /^\d+$/.test(p))) return false;
    const oct = parts.map(Number);
    if (!oct.every((n) => n >= 0 && n <= 255)) return false;
    const [a, b] = oct;
    return a === 10 || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31);
  }

  function timeoutSignal(ms) {
    if (typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function") return AbortSignal.timeout(ms);
    if (typeof AbortController === "undefined") return undefined;
    const ctrl = new AbortController();
    setTimeout(() => ctrl.abort(), ms);
    return ctrl.signal;
  }

  function fetchT(url, opts = {}, ms = FETCH_TIMEOUT_MS) {
    return fetch(url, { ...opts, signal: timeoutSignal(ms) });
  }

  function normalizeBaseUrl(raw) {
    const base = String(raw || "").trim().replace(/\/+$/, "");
    return /^https?:\/\/[^\s]+$/i.test(base) ? base : "";
  }

  function isLoopbackHostname(h) {
    return h === "127.0.0.1" || h === "localhost" || h === "[::1]";
  }

  // Browsers block http:// requests from https:// pages except to loopback hosts.
  function isMixedContentBlocked(url) {
    if (location.protocol !== "https:") return false;
    try {
      const u = new URL(url, location.href);
      return u.protocol === "http:" && !isLoopbackHostname(u.hostname);
    } catch {
      return true;
    }
  }

  // Companion server bases: configured proxy URL first, then same origin when the page is served by the companion (http).
  function companionBases(proxyUrl) {
    const bases = [];
    const proxy = normalizeBaseUrl(proxyUrl);
    if (proxy && !isMixedContentBlocked(proxy)) bases.push(proxy);
    if (location.protocol === "http:" && !bases.includes(location.origin)) bases.push("");
    return bases;
  }

  function companionHeaders(extra = {}) {
    const headers = { Accept: "application/json", "X-Hallstat": "1", ...extra };
    if (sessionCompanionToken) headers["X-Hallstat-Token"] = sessionCompanionToken;
    return headers;
  }

  function setCompanionToken(raw) {
    sessionCompanionToken = String(raw || "").trim();
    try {
      if (sessionCompanionToken) sessionStorage.setItem(COMPANION_TOKEN_KEY, sessionCompanionToken);
      else sessionStorage.removeItem(COMPANION_TOKEN_KEY);
    } catch {}
  }

  let sessionGatewayPassword = "";
  let sessionGatewayEmail = "";
  let sessionCompanionToken = "";
  try { sessionCompanionToken = sessionStorage.getItem(COMPANION_TOKEN_KEY) || ""; } catch {}
  let gatewayLoginBlockedUntil = 0;
  let cachedIpGeo = { ts: 0, loc: null };
  const weatherCache = new Map();
  let cachedGeocode = { key: "", name: "", region: "", ts: 0 };
  const GEOCODE_CACHE_TTL_MS = 6 * 60 * 60 * 1000;

  function loadSettings() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return structuredClone(defaultSettings);
      const parsed = JSON.parse(raw);
      const hideCurrent = Boolean(parsed.hideCurrentLocation);
      // Never trust stored coordinates for the current-location slot; it is resolved fresh each session.
      const locs = normalizeLocations(parsed.locations, hideCurrent).map((l) => (l.isCurrent ? structuredClone(DEFAULT_LOCATIONS[0]) : l));
      const storedPw = { ...(parsed.powerwall || {}) };
      if (storedPw.gatewayEmail) sessionGatewayEmail = String(storedPw.gatewayEmail);
      delete storedPw.gatewayEmail;
      delete storedPw.gatewayPassword;
      return {
        ...structuredClone(defaultSettings),
        ...parsed,
        refreshMs: Math.max(MIN_REFRESH_MS, Number(parsed.refreshMs) || MIN_REFRESH_MS),
        hideCurrentLocation: hideCurrent,
        allowIpFallback: parsed.allowIpFallback === true,
        approximateLocationPrivacy: parsed.approximateLocationPrivacy !== false,
        fontScalePercent: Math.max(100, Math.min(200, Math.round((Number(parsed.fontScalePercent) || 100) / 25) * 25)),
        metrics: { ...defaultSettings.metrics, ...(parsed.metrics || {}) },
        locations: locs,
        powerwall: { ...defaultSettings.powerwall, ...storedPw }
      };
    } catch {
      return structuredClone(defaultSettings);
    }
  }

  function saveSettings() {
    try {
      const toStore = structuredClone(state.settings);
      delete toStore.powerwall.gatewayPassword;
      delete toStore.powerwall.gatewayEmail;
      if (Array.isArray(toStore.locations)) {
        toStore.locations = toStore.hideCurrentLocation
          ? toStore.locations.filter((l) => !l.isCurrent)
          : toStore.locations.map((l) => (l.isCurrent ? { id: "current", isCurrent: true, name: "Current Location", region: "Detecting..." } : l));
      }
      localStorage.setItem(STORAGE_KEY, JSON.stringify(toStore));
    } catch {}
  }

  const state = {
    settings: loadSettings(),
    weatherById: {},
    selectedId: "current",
    dragSourceIdx: null,
    idleTimer: null,
    energyTimer: null,
    weatherTimer: null,
    clockTimer: null,
    cachedGatewayToken: "",
    pwStats: null,
    wcStats: { isReachable: false, vehicleConnected: false, isCharging: false, powerKw: 0, statusLabel: "Checking...", gridVoltageV: null, gridHz: null }
  };

  const SVG = {
    sun: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="var(--solar)" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4.5" fill="var(--solar)"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>`,
    partly: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="var(--solar)" stroke-width="1.8"><circle cx="9.2" cy="8.8" r="3.6" fill="var(--solar)"/><path d="M8 19h9a3.5 3.5 0 0 0 .5-6.95A4.8 4.8 0 0 0 8.5 13 3 3 0 0 0 8 19z" fill="var(--cloud)" stroke="var(--cloud)"/></svg>`,
    cloud: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="var(--cloud)"><path d="M7 18h10a4 4 0 0 0 .6-7.95A5.5 5.5 0 0 0 7.1 10.6 3.7 3.7 0 0 0 7 18z"/></svg>`,
    fog: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M5 17.2h14M7 20.2h10" stroke="var(--text-muted)" stroke-width="2" stroke-linecap="round"/></svg>`,
    drizzle: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M9 17.2l-.6 1.8M12.5 17.2l-.6 1.8M16 17.2l-.6 1.8" stroke="var(--accent)" stroke-width="2" stroke-linecap="round"/></svg>`,
    rain: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M8.5 16.8l-1.1 3.4M12.5 16.8l-1.1 3.4M16.5 16.8l-1.1 3.4" stroke="var(--accent)" stroke-width="2.1" stroke-linecap="round"/></svg>`,
    snow: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><circle cx="8.8" cy="18" r="1.45" fill="var(--snow)"/><circle cx="12.8" cy="19.6" r="1.45" fill="var(--snow)"/><circle cx="16.6" cy="18" r="1.45" fill="var(--snow)"/></svg>`,
    storm: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 13h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 6.8 3.2 3.2 0 0 0 7 13z" fill="var(--cloud)"/><path d="M8.2 16.5l-.9 2.6M16.6 16.5l-.9 2.6" stroke="var(--accent)" stroke-width="1.9" stroke-linecap="round"/><path d="M13.2 13l-2.6 4.2h2.1l-1.1 4.1 3.7-5.2h-2.1l1.5-3.1z" fill="var(--solar)"/></svg>`,
    moon: `<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.79A9 9 0 1 1 11.21 3a7 7 0 0 0 9.79 9.79z"/></svg>`,
    oledBlack: `<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor" stroke="currentColor" stroke-width="1.5"><circle cx="12" cy="12" r="8"/></svg>`,
    themeSun: `<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>`,
    grip: `<svg viewBox="0 0 16 16" width="13" height="13" fill="currentColor"><circle cx="5" cy="4" r="1.3"/><circle cx="11" cy="4" r="1.3"/><circle cx="5" cy="8" r="1.3"/><circle cx="11" cy="8" r="1.3"/><circle cx="5" cy="12" r="1.3"/><circle cx="11" cy="12" r="1.3"/></svg>`,
    bolt: `<svg viewBox="0 0 24 24" width="13" height="13" fill="currentColor"><path d="M13 2L4 14h6l-1 8 9-12h-6l1-8z"/></svg>`,
    home: `<svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/></svg>`,
    grid: `<svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round"><path d="M12 2v20M7 7h10M5 13h14M8 22l4-20 4 20"/></svg>`,
    ev: `<svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="3" width="10" height="18" rx="2"/><path d="M14 8h2a2 2 0 0 1 2 2v6a2 2 0 0 0 2 2"/><path d="M8.5 9L7 12h3l-1.5 3"/></svg>`,
    shield: `<svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2l8 4v6c0 5-3.5 9-8 10-4.5-1-8-5-8-10V6l8-4z"/></svg>`
  };

  function hydrateStaticIcons() {
    const map = { sun: SVG.sun(13), bolt: SVG.bolt, home: SVG.home, grid: SVG.grid, ev: SVG.ev, shield: SVG.shield };
    document.querySelectorAll(".tile-ico").forEach((el) => {
      if (map[el.dataset.ico]) el.innerHTML = map[el.dataset.ico];
    });
  }

  function wmoLabel(code) {
    const map = {
      0: "Clear Sky", 1: "Mostly Clear", 2: "Partly Cloudy", 3: "Overcast",
      45: "Foggy", 48: "Foggy", 51: "Drizzle", 53: "Drizzle", 55: "Drizzle",
      56: "Freezing Drizzle", 57: "Freezing Drizzle",
      61: "Light Rain", 63: "Rain", 65: "Heavy Rain",
      66: "Freezing Rain", 67: "Freezing Rain",
      71: "Light Snow", 73: "Snow", 75: "Heavy Snow", 77: "Snow Grains",
      80: "Rain Showers", 81: "Rain Showers", 82: "Heavy Showers",
      85: "Snow Showers", 86: "Snow Showers",
      95: "Thunderstorm", 96: "Storm & Hail", 99: "Storm & Hail"
    };
    return map[code] || "Partly Cloudy";
  }

  function wmoShortLabel(code) {
    if (code === 0) return "Clear";
    if (code === 1) return "Fair";
    if (code === 2) return "Cloudy";
    if (code === 3) return "Overcast";
    if (code === 45 || code === 48) return "Fog";
    if (code >= 51 && code <= 57) return "Drizzle";
    if (code >= 61 && code <= 67) return "Rain";
    if (code >= 71 && code <= 77) return "Snow";
    if (code >= 80 && code <= 82) return "Showers";
    if (code >= 85 && code <= 86) return "Flurries";
    if (code >= 95) return "Storm";
    return "Cloudy";
  }

  function currentScale() {
    return Math.max(100, Math.min(200, Number(state.settings.fontScalePercent) || 100)) / 100;
  }

  function wmoIcon(code, size = 18) {
    const s = Math.round(size * Math.min(currentScale(), 1.9));
    if (code === 0 || code === 1) return SVG.sun(s);
    if (code === 2) return SVG.partly(s);
    if (code === 3) return SVG.cloud(s);
    if (code === 45 || code === 48) return SVG.fog(s);
    if (code >= 51 && code <= 57) return SVG.drizzle(s);
    if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return SVG.rain(s);
    if ((code >= 71 && code <= 77) || (code >= 85 && code <= 86)) return SVG.snow(s);
    if (code >= 95) return SVG.storm(s);
    return SVG.partly(s);
  }

  function cardinal(deg) {
    const dirs = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"];
    return dirs[Math.round((((deg % 360) + 360) % 360) / 45) % 8];
  }

  function fmtTemp(tempF) {
    const v = state.settings.unit === "F" ? tempF : (tempF - 32) * 5 / 9;
    return `${Math.round(v)}°`;
  }

  function fmtWind(mph) {
    return state.settings.unit === "F" ? `${Math.round(mph)} mph` : `${Math.round(mph * 1.60934)} km/h`;
  }

  function fmtHour(iso) {
    const part = (iso || "").split("T")[1] || "";
    const h = parseInt(part.slice(0, 2), 10);
    if (Number.isNaN(h)) return part.slice(0, 5);
    if (state.settings.use24Hour) return `${String(h).padStart(2, "0")}:00`;
    return `${h % 12 === 0 ? 12 : h % 12} ${h >= 12 ? "PM" : "AM"}`;
  }

  function fmtClockTime(iso) {
    const part = (iso || "").split("T")[1] || "";
    const h = parseInt(part.slice(0, 2), 10);
    const m = part.slice(3, 5) || "00";
    if (Number.isNaN(h)) return part.slice(0, 5);
    if (state.settings.use24Hour) return `${String(h).padStart(2, "0")}:${m}`;
    return `${h % 12 === 0 ? 12 : h % 12}:${m} ${h >= 12 ? "PM" : "AM"}`;
  }

  function fmtDayName(dateStr) {
    return new Date(`${dateStr}T12:00:00`).toLocaleDateString("en-US", { weekday: "short" });
  }

  function formatUtcOffset(totalSecs) {
    if (!totalSecs) return "UTC+0";
    const sign = totalSecs >= 0 ? "+" : "-";
    const absSec = Math.abs(Math.round(totalSecs));
    const hrs = Math.floor(absSec / 3600);
    const mins = Math.floor((absSec % 3600) / 60);
    return mins === 0 ? `UTC${sign}${hrs}` : `UTC${sign}${hrs}:${String(mins).padStart(2, "0")}`;
  }

  function formatRemoteCityTime(w, now = new Date()) {
    let timeStr = "";
    if (w.timezoneId) {
      try {
        timeStr = now.toLocaleTimeString("en-US", {
          timeZone: w.timezoneId,
          hour: state.settings.use24Hour ? "2-digit" : "numeric",
          minute: "2-digit",
          hour12: !state.settings.use24Hour
        });
      } catch {}
    }
    if (!timeStr) {
      const offsetMs = (typeof w.utcOffsetSeconds === "number" ? w.utcOffsetSeconds : 0) * 1000;
      const shifted = new Date(now.getTime() + offsetMs);
      const h = shifted.getUTCHours();
      const m = String(shifted.getUTCMinutes()).padStart(2, "0");
      timeStr = state.settings.use24Hour
        ? `${String(h).padStart(2, "0")}:${m}`
        : `${h % 12 === 0 ? 12 : h % 12}:${m} ${h >= 12 ? "PM" : "AM"}`;
    }
    const offsetSecs = typeof w.utcOffsetSeconds === "number"
      ? w.utcOffsetSeconds
      : (-now.getTimezoneOffset() * 60);
    return `Current time: ${timeStr} (${formatUtcOffset(offsetSecs)})`;
  }

  function isSameTimeZone(cityW, refW, now = new Date()) {
    if (!cityW) return true;
    const localOffsetSecs = -now.getTimezoneOffset() * 60;
    const cityOffset = typeof cityW.utcOffsetSeconds === "number" ? cityW.utcOffsetSeconds : localOffsetSecs;
    if (refW) {
      if (cityW.timezoneId && refW.timezoneId && cityW.timezoneId.toLowerCase() === refW.timezoneId.toLowerCase()) {
        return true;
      }
      const refOffset = typeof refW.utcOffsetSeconds === "number" ? refW.utcOffsetSeconds : localOffsetSecs;
      return cityOffset === refOffset;
    }
    const browserTz = Intl.DateTimeFormat().resolvedOptions().timeZone || "";
    if (cityW.timezoneId && browserTz && cityW.timezoneId.toLowerCase() === browserTz.toLowerCase()) {
      return true;
    }
    return cityOffset === localOffsetSecs;
  }

  function formatLastRefreshed(updatedMs, now = new Date()) {
    const dt = new Date(updatedMs || now.getTime());
    const timePart = dt.toLocaleTimeString("en-US", {
      hour: state.settings.use24Hour ? "2-digit" : "numeric",
      minute: "2-digit",
      hour12: !state.settings.use24Hour
    });
    const datePart = dt.toLocaleDateString("en-US", {
      month: "long",
      day: "numeric",
      year: "numeric"
    });
    const mins = Math.max(0, Math.floor((now.getTime() - dt.getTime()) / 60000));
    const agoLabel = mins === 0 ? "(<1 min ago)" : `(${mins} min ago)`;
    return `Last refreshed at ${timePart} on ${datePart} ${agoLabel}`;
  }

  function updateLiveWeatherTimeNotes() {
    const slot = state.settings.locations.find((l) => l.id === state.selectedId) || state.settings.locations[0];
    const w = slot ? (state.weatherById[slot.id] || state.weatherById.current) : null;
    const refW = state.weatherById.current || null;
    const remoteEl = document.getElementById("heroRemoteTime");
    const refreshedEl = document.getElementById("weatherRefreshedNote");
    const now = new Date();
    if (remoteEl) {
      if (slot && !slot.isCurrent && w && !isSameTimeZone(w, refW, now)) {
        remoteEl.classList.remove("hidden");
        remoteEl.textContent = formatRemoteCityTime(w, now);
      } else {
        remoteEl.classList.add("hidden");
      }
    }
    if (refreshedEl) {
      if (w && w.updatedMs) {
        const isStale = (now.getTime() - w.updatedMs) > 3600000;
        refreshedEl.textContent = formatLastRefreshed(w.updatedMs, now);
        refreshedEl.classList.toggle("stale", isStale);
      } else {
        refreshedEl.textContent = "";
        refreshedEl.classList.remove("stale");
      }
    }
  }

  function moveLocation(fromIdx, toIdx) {
    const arr = state.settings.locations;
    if (fromIdx === toIdx || fromIdx < 0 || toIdx < 0 || fromIdx >= arr.length || toIdx >= arr.length) return;
    if (arr[fromIdx].isCurrent) return;
    const minIdx = arr[0] && arr[0].isCurrent ? 1 : 0;
    const clampedTo = Math.max(minIdx, Math.min(arr.length - 1, toIdx));
    if (clampedTo === fromIdx) return;
    const [moved] = arr.splice(fromIdx, 1);
    arr.splice(clampedTo, 0, moved);
    saveSettings();
    renderLocations();
    renderSettingsLocations();
  }

  function removeLocation(locId) {
    const idx = state.settings.locations.findIndex((l) => l.id === locId);
    if (idx < 0 || state.settings.locations[idx].isCurrent) return;
    state.settings.locations.splice(idx, 1);
    delete state.weatherById[locId];
    if (state.selectedId === locId) state.selectedId = "current";
    saveSettings();
    renderLocations();
    renderSettingsLocations();
    renderCenterWeather();
  }

  async function resolveCurrentLocation(previous) {
    const approx = Boolean(state.settings.approximateLocationPrivacy);
    if (navigator.geolocation) {
      try {
        const pos = await new Promise((resolve, reject) => {
          navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 3500, maximumAge: 300000 });
        });
        const lat = roundCoord(pos.coords.latitude, approx);
        const lon = roundCoord(pos.coords.longitude, approx);
        const gKey = gridKey(lat, lon, approx);
        const now = Date.now();
        if (cachedGeocode.key === gKey && (now - cachedGeocode.ts) < GEOCODE_CACHE_TTL_MS) {
          return { id: "current", isCurrent: true, name: cachedGeocode.name, region: cachedGeocode.region, latitude: lat, longitude: lon };
        }
        const latStr = fmtCoord(lat, approx);
        const lonStr = fmtCoord(lon, approx);
        const rev = await (await fetchT(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${latStr}&longitude=${lonStr}&localityLanguage=en`)).json();
        const name = rev.city || rev.locality || "Current Location";
        const region = [rev.principalSubdivision, rev.countryCode].filter(Boolean).join(", ");
        cachedGeocode = { key: gKey, name, region, ts: now };
        return { id: "current", isCurrent: true, name, region, latitude: lat, longitude: lon };
      } catch {}
    }
    if (state.settings.allowIpFallback) {
      if (cachedIpGeo.loc && (Date.now() - cachedIpGeo.ts) < IP_GEO_CACHE_TTL_MS) return { ...cachedIpGeo.loc };
      try {
        const geo = await (await fetchT("https://get.geojs.io/v1/ip/geo.json")).json();
        const rawLat = parseFloat(geo.latitude);
        const rawLon = parseFloat(geo.longitude);
        if (!Number.isNaN(rawLat) && !Number.isNaN(rawLon)) {
          const loc = {
            id: "current",
            isCurrent: true,
            name: geo.city || "Current Location",
            region: [geo.region, geo.country_code].filter(Boolean).join(", ") || "IP Location",
            latitude: roundCoord(rawLat, approx),
            longitude: roundCoord(rawLon, approx)
          };
          cachedIpGeo = { ts: Date.now(), loc };
          return { ...loc };
        }
      } catch {}
    }
    return previous || DEFAULT_LOCATIONS[0];
  }

  async function fetchWeatherAndHazardsForSlot(slot) {
    const approx = Boolean(state.settings.approximateLocationPrivacy);
    const latStr = fmtCoord(slot.latitude, approx);
    const lonStr = fmtCoord(slot.longitude, approx);
    const safeLat = roundCoord(slot.latitude, approx);
    const safeLon = roundCoord(slot.longitude, approx);
    const inUs = safeLat >= 18 && safeLat <= 72 && safeLon >= -172 && safeLon <= -64;

    const forecastPromise = fetchT(`https://api.open-meteo.com/v1/forecast?latitude=${latStr}&longitude=${lonStr}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=8`).then((r) => r.json());
    // NWS alerts are US-only and need no API key. The /points endpoint is not used by the web dashboard.
    const alertsPromise = inUs
      ? fetchT(`https://api.weather.gov/alerts/active?point=${latStr},${lonStr}`).then((r) => (r.ok ? r.json() : null))
      : Promise.resolve(null);
    const aqiPromise = fetchT(`https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${latStr}&longitude=${lonStr}&current=us_aqi,pm2_5,pm10`).then((r) => (r.ok ? r.json() : null));

    const [forecastRes, alertRes, aqiRes] = await Promise.allSettled([forecastPromise, alertsPromise, aqiPromise]);
    if (forecastRes.status !== "fulfilled" || !forecastRes.value || !forecastRes.value.current) {
      throw new Error("Forecast unavailable");
    }

    const data = forecastRes.value;
    const cur = data.current;
    const hr = data.hourly;
    const dy = data.daily;
    const hourPrefix = (cur.time || "").slice(0, 13);
    let startIdx = hr.time.findIndex((t) => t.startsWith(hourPrefix));
    if (startIdx < 0) startIdx = 0;

    const hourly = [];
    for (let i = startIdx; i < Math.min(startIdx + 18, hr.time.length); i++) {
      hourly.push({
        iso: hr.time[i],
        timeLabel: i === startIdx ? "Now" : fmtHour(hr.time[i]),
        tempF: hr.temperature_2m[i],
        weatherCode: hr.weather_code[i],
        condition: wmoShortLabel(hr.weather_code[i]),
        precipProb: hr.precipitation_probability[i] || 0,
        isNow: i === startIdx
      });
    }

    const daily = [];
    for (let i = 1; i < Math.min(7, dy.time.length); i++) {
      daily.push({
        dayLabel: fmtDayName(dy.time[i]),
        weatherCode: dy.weather_code[i],
        lowF: dy.temperature_2m_min[i],
        highF: dy.temperature_2m_max[i],
        precipProb: dy.precipitation_probability_max[i] || 0
      });
    }

    const hazards = [];
    if (alertRes.status === "fulfilled" && alertRes.value) {
      (alertRes.value.features || []).forEach((f) => {
        const p = f.properties || {};
        const sevRaw = String(p.severity || "Advisory").toLowerCase();
        hazards.push({
          event: p.event || "Weather Alert",
          severity: sevRaw.includes("extreme") || sevRaw.includes("severe") ? "severe" : "advisory",
          severityLabel: p.severity || "Advisory",
          headline: p.headline || p.event || "Active alert",
          description: (p.description || "").slice(0, 2400),
          instruction: (p.instruction || "").slice(0, 1200),
          source: "NOAA / NWS"
        });
      });
    }

    let airQuality = null;
    if (aqiRes.status === "fulfilled" && aqiRes.value && aqiRes.value.current && aqiRes.value.current.us_aqi != null) {
      const aqiCur = aqiRes.value.current;
      const v = Number(aqiCur.us_aqi);
      const meta = aqiMeta(v);
      const category = meta.label;
      airQuality = { usAqi: Math.round(v), pm25: Number(aqiCur.pm2_5 || 0), pm10: Number(aqiCur.pm10 || 0), category, color: meta.color };
      if (v > 100) {
        hazards.push({
          event: "Air Quality Advisory",
          severity: v >= 151 ? "severe" : "advisory",
          severityLabel: v >= 151 ? "Severe" : "Advisory",
          headline: `US AQI ${Math.round(v)} (${category})`,
          description: `Fine particulate reading (PM2.5) is ${Number(aqiCur.pm2_5 || 0).toFixed(1)} ug/m3.`,
          instruction: "Limit prolonged outdoor exertion if sensitive to air quality.",
          source: "Air Quality Feed"
        });
      }
    }

    const tempF = cur.temperature_2m;
    const windMph = cur.wind_speed_10m;
    if (cur.weather_code >= 95) {
      hazards.push({ event: "Thunderstorm Risk", severity: "severe", severityLabel: "Severe", headline: "Active thunderstorm conditions", description: "Forecast indicates storm or hail activity.", instruction: "Stay indoors until storms pass.", source: "Forecast Telemetry" });
    } else if ([66, 67, 75, 85, 86].includes(cur.weather_code)) {
      hazards.push({ event: "Winter Weather Risk", severity: "advisory", severityLabel: "Moderate", headline: wmoLabel(cur.weather_code), description: "Snow or freezing rain may cause slick roads.", instruction: "Use caution while traveling.", source: "Forecast Telemetry" });
    }
    if (windMph >= 25) {
      hazards.push({ event: "High Wind Advisory", severity: "advisory", severityLabel: "Advisory", headline: `Sustained winds at ${Math.round(windMph)} mph`, description: "Strong winds may affect travel and loose outdoor items.", instruction: "Secure loose items outdoors.", source: "Forecast Telemetry" });
    }
    if (tempF <= 28) {
      hazards.push({ event: "Freeze Notice", severity: "advisory", severityLabel: "Advisory", headline: `Sub-freezing temperature (${Math.round(tempF)}°F)`, description: "Icy spots and frost damage are possible.", instruction: "Protect exposed pipes and watch for black ice.", source: "Forecast Telemetry" });
    } else if (tempF >= 98) {
      hazards.push({ event: "Heat Advisory", severity: "advisory", severityLabel: "Moderate", headline: `Elevated temperature (${Math.round(tempF)}°F)`, description: "Heat increases dehydration risk.", instruction: "Stay hydrated and seek shade.", source: "Forecast Telemetry" });
    }

    return {
      tempF,
      feelsLikeF: cur.apparent_temperature,
      humidity: cur.relative_humidity_2m,
      windMph,
      windCard: cardinal(cur.wind_direction_10m || 0),
      uvIndex: dy.uv_index_max ? dy.uv_index_max[0] : 0,
      highF: dy.temperature_2m_max[0],
      lowF: dy.temperature_2m_min[0],
      sunriseIso: dy.sunrise ? dy.sunrise[0] : "",
      sunsetIso: dy.sunset ? dy.sunset[0] : "",
      sunrise: dy.sunrise ? fmtClockTime(dy.sunrise[0]) : "--",
      sunset: dy.sunset ? fmtClockTime(dy.sunset[0]) : "--",
      weatherCode: cur.weather_code,
      conditionLabel: wmoLabel(cur.weather_code),
      timezoneId: data.timezone || "",
      utcOffsetSeconds: typeof data.utc_offset_seconds === "number" ? data.utc_offset_seconds : null,
      updatedMs: Date.now(),
      hourly,
      daily,
      hazards,
      airQuality
    };
  }

  function weatherIntervalMs() {
    return Math.max(MIN_WEATHER_REFRESH_MS, energyIntervalMs());
  }

  function energyIntervalMs() {
    return Math.max(MIN_REFRESH_MS, Number(state.settings.refreshMs) || MIN_REFRESH_MS);
  }

  async function doRefreshAllWeather(force) {
    if (!state.settings.hideCurrentLocation) {
      const curIdx = state.settings.locations.findIndex((l) => l.isCurrent);
      if (curIdx >= 0) {
        state.settings.locations[curIdx] = await resolveCurrentLocation(state.settings.locations[curIdx]);
      }
    }
    const approx = Boolean(state.settings.approximateLocationPrivacy);
    const groups = new Map();
    for (const slot of state.settings.locations) {
      const key = gridKey(slot.latitude, slot.longitude, approx);
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(slot);
    }
    // Allow a small slack so a timer firing on schedule still refetches.
    const maxAge = weatherIntervalMs() - 30000;
    const now = Date.now();
    for (const key of Array.from(weatherCache.keys())) {
      if (!groups.has(key)) weatherCache.delete(key);
    }
    await Promise.all(
      Array.from(groups.entries()).map(async ([key, slots]) => {
        let weather = null;
        const cached = weatherCache.get(key);
        if (!force && cached && (now - cached.ts) < maxAge) {
          weather = cached.data;
        } else {
          try {
            weather = await fetchWeatherAndHazardsForSlot(slots[0]);
            weatherCache.set(key, { ts: Date.now(), data: weather });
          } catch {
            weather = cached ? cached.data : null;
          }
        }
        if (weather) {
          for (const slot of slots) {
            state.weatherById[slot.id] = weather;
          }
        }
      })
    );
    renderLocations();
    renderCenterWeather();
  }

  let weatherInFlight = null;
  function refreshAllWeather(force = false) {
    if (weatherInFlight) return weatherInFlight;
    weatherInFlight = doRefreshAllWeather(Boolean(force)).finally(() => { weatherInFlight = null; });
    return weatherInFlight;
  }

  function derivePowerwallStats(soeObj, aggObj, gridObj, opObj, mode, sourceLabel) {
    const pct = Math.max(0, Math.min(100, Number(soeObj.percentage ?? 0)));
    const reserve = opObj && opObj.backup_reserve_percent != null ? Math.max(0, Math.min(100, Number(opObj.backup_reserve_percent))) : 20;
    const gridKw = Number(aggObj.site?.instant_power ?? 0) / 1000;
    const batteryKw = Number(aggObj.battery?.instant_power ?? 0) / 1000;
    const houseKw = Math.max(0, Number(aggObj.load?.instant_power ?? 0) / 1000);
    const solarKw = Math.max(0, Number(aggObj.solar?.instant_power ?? 0) / 1000);
    const gridConnected = gridObj && gridObj.grid_status ? !String(gridObj.grid_status).toLowerCase().includes("island") : true;

    let activity = "Holding reserve on standby";
    let accent = "var(--accent)";
    if (!gridConnected) { activity = "Running on off-grid backup"; accent = "var(--danger)"; }
    else if (batteryKw < -0.1 && solarKw > 0.2) { activity = `Charging from solar (+${Math.abs(batteryKw).toFixed(2)} kW)`; accent = "var(--solar)"; }
    else if (batteryKw < -0.1) { activity = `Charging from grid (+${Math.abs(batteryKw).toFixed(2)} kW)`; accent = "var(--grid)"; }
    else if (batteryKw > 0.1) { activity = `Discharging to home (${batteryKw.toFixed(2)} kW)`; accent = "var(--battery)"; }
    else if (gridKw < -0.1) { activity = `Exporting excess solar (${Math.abs(gridKw).toFixed(2)} kW)`; accent = "var(--solar)"; }

    const selfPowered = houseKw > 0.05 ? Math.max(0, Math.min(100, Math.round((1 - Math.max(0, gridKw) / houseKw) * 100))) : 100;
    return { batteryPercent: pct, reservePercent: reserve, houseKw, solarKw, batteryKw, gridKw, gridConnected, voltageV: aggObj.site?.instant_average_voltage || null, frequencyHz: aggObj.site?.frequency || null, selfPowered, activity, accent, mode, sourceLabel, error: null };
  }

  function buildDemoPowerwall() {
    const now = new Date();
    const hour = now.getHours() + now.getMinutes() / 60;
    const ripple = Math.sin(Date.now() / 6000) * 0.14;
    const solarRaw = (hour >= 6.5 && hour <= 18.5) ? Math.sin(((hour - 6.5) / 12) * Math.PI) * 5.6 : 0;
    const solarKw = Math.max(0, solarRaw + ripple * 0.5);
    const houseKw = Math.max(0.65, 1.85 + Math.sin(hour * 0.55) * 0.65 + ripple);
    const balance = solarKw - houseKw;
    let batteryKw = 0; let gridKw = 0; let pct = 64;
    if (balance >= 0) {
      const cap = Math.min(3.6, balance * 0.72);
      batteryKw = -cap; gridKw = -(balance - cap);
      pct = Math.max(30, Math.min(96, 58 + Math.max(0, hour - 6.5) * 3.8));
    } else {
      const deficit = -balance;
      batteryKw = Math.min(3.2, deficit * 0.92); gridKw = Math.max(0, deficit - batteryKw);
      pct = hour >= 18 ? Math.max(28, Math.min(88, 86 - (hour - 18) * 4.5)) : Math.max(26, Math.min(58, 52 - Math.max(0, 6.5 - hour) * 2.5));
    }
    return derivePowerwallStats(
      { percentage: pct },
      { site: { instant_power: gridKw * 1000, instant_average_voltage: 241.2 + ripple, frequency: 60.0 }, battery: { instant_power: batteryKw * 1000 }, load: { instant_power: houseKw * 1000 }, solar: { instant_power: solarKw * 1000 } },
      { grid_status: "SystemGridConnected" },
      { backup_reserve_percent: 20 },
      "demo",
      "Simulated"
    );
  }

  async function fetchWallConnector(pwCfg = state.settings.powerwall) {
    if (!pwCfg.showWallCharger) return { isReachable: false, vehicleConnected: false, isCharging: false, powerKw: 0, statusLabel: "Disabled", gridVoltageV: null, gridHz: null };
    const host = normalizeLanHost(pwCfg.wallConnectorHost || "");
    if (!host || !isPrivateLanHost(host, [80])) return { isReachable: false, vehicleConnected: false, isCharging: false, powerKw: 0, statusLabel: host ? "LAN Only" : "Not configured", gridVoltageV: null, gridHz: null };
    const attempts = companionBases(pwCfg.proxyUrl).map((b) => ({ url: `${b}/api/wallconnector/vitals`, companion: true }));
    const direct = `http://${host}/api/1/vitals`;
    if (!isMixedContentBlocked(direct)) attempts.push({ url: direct, companion: false });
    for (const { url, companion } of attempts) {
      try {
        const res = await fetchT(url, companion ? { headers: companionHeaders({ "X-WallConnector-Host": host }) } : {});
        if (!res.ok) continue;
        const j = await res.json();
        const connected = Boolean(j.vehicle_connected);
        const closed = Boolean(j.contactor_closed);
        const amps = Math.max(0, Number(j.vehicle_current_a ?? 0));
        const gridV = Number(j.grid_v ?? 0) || null;
        const gridHz = Number(j.grid_hz ?? 0) || null;
        const powerKw = (connected && (closed || amps > 0.1) && gridV) ? (amps * gridV) / 1000 : 0;
        const charging = connected && (closed || powerKw > 0.05);
        return { isReachable: true, vehicleConnected: connected, isCharging: charging, powerKw, statusLabel: charging ? `Charging (${Math.round(amps)}A)` : (connected ? "Plugged In" : "Unplugged"), gridVoltageV: gridV, gridHz };
      } catch {}
    }
    return { isReachable: false, vehicleConnected: false, isCharging: false, powerKw: 0, statusLabel: "Offline", gridVoltageV: null, gridHz: null };
  }

  async function fetchPowerwallStats(pwCfg = state.settings.powerwall) {
    if (pwCfg.mode === "demo") return buildDemoPowerwall();
    if (pwCfg.mode === "proxy") {
      const base = normalizeBaseUrl(pwCfg.proxyUrl);
      if (!base) return { error: "Set Proxy Base URL (http:// or https://) in Settings.", sourceLabel: "Not configured", mode: "proxy" };
      if (isMixedContentBlocked(base)) {
        return { error: "This https page cannot reach an http:// LAN proxy. Open the dashboard from the companion server or use http://127.0.0.1.", sourceLabel: base, mode: "proxy" };
      }
      let companionStatus = 0;
      try {
        const u = await fetchT(`${base}/api/powerwall/status`, { headers: companionHeaders() }, 15000);
        companionStatus = u.status;
        if (u.ok) {
          const j = await u.json();
          if (j.soe && j.aggregates) return derivePowerwallStats(j.soe, j.aggregates, j.grid_status, j.operation, "proxy", "Proxy");
        }
      } catch {}
      if (companionStatus === 401) return { error: "Companion server rejected the API token. Enter it under Companion API Token.", sourceLabel: base, mode: "proxy" };
      // pypowerwall fallback: plain GETs without Hallstat headers so no CORS preflight is needed.
      try {
        const [s, a] = await Promise.all([fetchT(`${base}/soe`), fetchT(`${base}/aggregates`)]);
        if (s.ok && a.ok) return derivePowerwallStats(await s.json(), await a.json(), null, null, "proxy", "pypowerwall");
      } catch {}
      return { error: `Unable to reach proxy at ${base}.`, sourceLabel: base, mode: "proxy" };
    }
    const host = normalizeLanHost(pwCfg.gatewayHost || "");
    if (!host) return { error: "Enter Gateway IP in Settings.", sourceLabel: "Not configured", mode: "gateway" };
    if (!isPrivateLanHost(host, [443])) return { error: "Direct Gateway mode only allows private LAN IPv4 or .local hostnames on port 443.", sourceLabel: "Blocked", mode: "gateway" };
    if (!isMdnsHost(splitHostPort(host).host)) {
      // The page CSP only permits https://*.local for LAN HTTPS, and gateways send no CORS headers anyway.
      return { error: `Browsers cannot call the gateway at ${host} directly (self-signed TLS, no CORS). Run server/hallstat_server.py and use Companion Proxy mode.`, sourceLabel: host, mode: "gateway" };
    }
    try {
      const headers = { Accept: "application/json" };
      if (!state.cachedGatewayToken && sessionGatewayPassword && Date.now() >= gatewayLoginBlockedUntil) {
        try {
          const lr = await fetchT(`https://${host}/api/login/Basic`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ username: "customer", password: sessionGatewayPassword, email: pwCfg.gatewayEmail || sessionGatewayEmail || "owner@local.lan", force_sm_off: false }) });
          const token = lr.ok ? ((await lr.json()).token || "") : "";
          if (token) state.cachedGatewayToken = token;
          else gatewayLoginBlockedUntil = Date.now() + LOGIN_BACKOFF_MS;
        } catch {
          gatewayLoginBlockedUntil = Date.now() + LOGIN_BACKOFF_MS;
        }
      }
      if (state.cachedGatewayToken) headers.Authorization = `Bearer ${state.cachedGatewayToken}`;
      const [sr, ar] = await Promise.all([fetchT(`https://${host}/api/system_status/soe`, { headers }), fetchT(`https://${host}/api/meters/aggregates`, { headers })]);
      if (sr.status === 401 || sr.status === 403) state.cachedGatewayToken = "";
      if (!sr.ok || !ar.ok) throw new Error("HTTP error");
      return derivePowerwallStats(await sr.json(), await ar.json(), null, null, "gateway", host);
    } catch {
      const paused = Date.now() < gatewayLoginBlockedUntil ? " Login paused for 5 minutes after a failed attempt." : "";
      return { error: `Blocked by browser CORS/TLS or unreachable at ${host}. Run server/hallstat_server.py as a local proxy.${paused}`, sourceLabel: host, mode: "gateway" };
    }
  }

  async function doRefreshEnergy() {
    const [pw, wc] = await Promise.all([fetchPowerwallStats(), fetchWallConnector()]);
    state.pwStats = pw;
    state.wcStats = wc;
    renderPowerwall();
  }

  let energyInFlight = null;
  function refreshEnergy() {
    if (energyInFlight) return energyInFlight;
    energyInFlight = doRefreshEnergy().finally(() => { energyInFlight = null; });
    return energyInFlight;
  }

  let refreshAllInFlight = null;
  function setRefreshingUi(active) {
    const b1 = document.getElementById("btnRefresh");
    const b2 = document.getElementById("fsRefreshBtn");
    const drw = document.getElementById("drwRefresh");
    if (b1) b1.classList.toggle("is-spinning", active);
    if (b2) b2.classList.toggle("is-spinning", active);
    if (drw) drw.textContent = active ? "Refreshing..." : "Refresh Now";
  }

  function refreshAll(force = false) {
    if (refreshAllInFlight) return refreshAllInFlight;
    setRefreshingUi(true);
    refreshAllInFlight = Promise.all([refreshAllWeather(force === true), refreshEnergy()]).finally(() => {
      refreshAllInFlight = null;
      setRefreshingUi(false);
    });
    return refreshAllInFlight;
  }

  function stopPolling() {
    if (state.energyTimer) { clearInterval(state.energyTimer); state.energyTimer = null; }
    if (state.weatherTimer) { clearInterval(state.weatherTimer); state.weatherTimer = null; }
  }

  function restartPolling() {
    stopPolling();
    if (document.hidden) return;
    state.energyTimer = setInterval(() => { refreshEnergy(); }, energyIntervalMs());
    state.weatherTimer = setInterval(() => { refreshAllWeather(false); }, weatherIntervalMs());
  }

  function scheduleNextClockTick() {
    if (state.clockTimer) clearTimeout(state.clockTimer);
    renderClock();
    if (document.hidden) return;
    const rem = 60000 - (Date.now() % 60000) + 50;
    state.clockTimer = setTimeout(scheduleNextClockTick, Math.max(500, rem));
  }

  function onLocationTapped(locId) {
    if (locId === state.selectedId) {
      openHazardsModal();
      return;
    }
    state.selectedId = locId;
    renderLocations();
    renderCenterWeather();
    if (locId === "current") {
      if (state.idleTimer) clearTimeout(state.idleTimer);
    } else {
      resetIdleTimer();
    }
  }

  function resetIdleTimer() {
    if (state.idleTimer) clearTimeout(state.idleTimer);
    const ms = Number(state.settings.idleReturnSeconds || 0) * 1000;
    if (ms <= 0 || state.selectedId === "current") return;
    state.idleTimer = setTimeout(() => {
      state.selectedId = "current";
      renderLocations();
      renderCenterWeather();
    }, ms);
  }

  function renderClock() {
    const now = new Date();
    const t = now.toLocaleTimeString("en-US", {
      hour: state.settings.use24Hour ? "2-digit" : "numeric",
      minute: "2-digit",
      hour12: !state.settings.use24Hour
    });
    const d = now.toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" });
    document.getElementById("clockTime").textContent = t;
    document.getElementById("clockDate").textContent = d;
    document.getElementById("fsClockTime").textContent = t;
    document.getElementById("fsClockDate").textContent = d;
    updateLiveWeatherTimeNotes();
  }

  const systemDarkQuery = typeof window.matchMedia === "function"
    ? window.matchMedia("(prefers-color-scheme: dark)")
    : null;

  function effectiveTheme(mode) {
    if (mode === "system") {
      return (systemDarkQuery && !systemDarkQuery.matches) ? "light" : "dark";
    }
    return (mode === "black" || mode === "light" || mode === "dark") ? mode : "dark";
  }

  function applyDisplayState() {
    const effTheme = effectiveTheme(state.settings.theme);
    document.documentElement.setAttribute("data-theme", effTheme);
    document.documentElement.setAttribute("data-layout", state.settings.layout);
    document.documentElement.setAttribute("data-fullscreen", String(Boolean(state.settings.fullScreen)));
    const scale = currentScale();
    document.documentElement.style.setProperty("--fs", String(scale));
    document.getElementById("btnTheme").innerHTML = effTheme === "dark"
      ? SVG.oledBlack
      : (effTheme === "black" ? SVG.themeSun : SVG.moon);
    const drwThemeEl = document.getElementById("drwTheme");
    if (drwThemeEl) {
      drwThemeEl.textContent = effTheme === "dark"
        ? "Black Theme (OLED)"
        : (effTheme === "black" ? "Light Theme" : "Dark Theme");
    }
    document.getElementById("btnUnit").textContent = `°${state.settings.unit}`;
    document.getElementById("drawerTrigger").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("fsRefreshBtn").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("embeddedClockRow").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("btnEditLocations").classList.toggle("hidden", Boolean(state.settings.fullScreen));
    document.getElementById("btnPowerwallSetup").classList.toggle("hidden", Boolean(state.settings.fullScreen));
    if (!state.settings.fullScreen) setDrawerOpen(false);
    renderClock();
  }

  if (systemDarkQuery && typeof systemDarkQuery.addEventListener === "function") {
    systemDarkQuery.addEventListener("change", () => {
      if (state.settings.theme === "system") applyDisplayState();
    });
  }

  function setDrawerOpen(open) {
    document.getElementById("drawerBackdrop").classList.toggle("hidden", !open);
    document.getElementById("controlDrawer").classList.toggle("hidden", !open);
    if (state.settings.fullScreen) {
      document.getElementById("drawerTrigger").classList.toggle("hidden", open);
      document.getElementById("fsRefreshBtn").classList.toggle("hidden", open);
    }
  }

  function renderLocations() {
    const list = document.getElementById("locationsList");
    list.innerHTML = "";
    list.classList.toggle("is-scrollable", state.settings.locations.length > 5);
    state.settings.locations.forEach((slot, idx) => {
      const w = state.weatherById[slot.id];
      const hasHaz = w && Array.isArray(w.hazards) && w.hazards.length > 0;
      const isSev = hasHaz && w.hazards.some((h) => h.severity === "severe");
      const card = document.createElement("div");
      card.className = `location-card${slot.id === state.selectedId ? " selected" : ""}${slot.isCurrent ? " is-current" : ""}`;
      card.draggable = !slot.isCurrent;
      const tag = slot.isCurrent ? "CURRENT" : (slot.region || "").split(",")[0].trim().toUpperCase();
      card.innerHTML = `
        ${slot.isCurrent ? "" : `<span class="drag-grip" title="Drag to reorder">${SVG.grip}</span>`}
        <div class="loc-left">
          <span class="loc-tag-row"><span class="loc-tag">${escapeHtml(tag || "SAVED")}</span>${hasHaz ? `<span class="hazard-dot${isSev ? " severe" : ""}"></span>` : ""}</span>
          <span class="loc-name">${escapeHtml(slot.name)}</span>
        </div>
        <div class="loc-right">
          <div class="loc-temp-row">
            <span class="loc-icon">${w ? wmoIcon(w.weatherCode, 15) : ""}</span>
            <span class="loc-temp">${w ? fmtTemp(w.tempF) : "--"}</span>
          </div>
          <span class="loc-hl">${w ? `H:${fmtTemp(w.highF)} L:${fmtTemp(w.lowF)}` : "--"}</span>
        </div>
      `;
      card.addEventListener("click", () => onLocationTapped(slot.id));
      card.addEventListener("dragstart", () => { state.dragSourceIdx = idx; card.classList.add("dragging"); });
      card.addEventListener("dragend", () => { state.dragSourceIdx = null; card.classList.remove("dragging"); });
      card.addEventListener("dragover", (e) => e.preventDefault());
      card.addEventListener("drop", (e) => {
        e.preventDefault();
        if (state.dragSourceIdx !== null && state.dragSourceIdx !== idx) moveLocation(state.dragSourceIdx, idx);
      });
      list.appendChild(card);
    });
  }

  function renderCenterWeather() {
    const slot = state.settings.locations.find((l) => l.id === state.selectedId) || state.settings.locations[0];
    const w = state.weatherById[slot.id] || state.weatherById.current;
    document.getElementById("heroCity").textContent = slot.name;
    if (!w) return;

    const hazBadge = document.getElementById("heroHazardBadge");
    if (w.hazards && w.hazards.length > 0) {
      hazBadge.classList.remove("hidden");
      hazBadge.classList.toggle("severe", w.hazards.some((h) => h.severity === "severe"));
      hazBadge.textContent = `${w.hazards.length} ${w.hazards.length === 1 ? "Hazard" : "Hazards"}`;
    } else {
      hazBadge.classList.add("hidden");
    }

    document.getElementById("heroSubtitle").textContent = `${slot.isCurrent ? "Current Location" : slot.region} | H:${fmtTemp(w.highF)} L:${fmtTemp(w.lowF)}`;
    const aqiBadge = document.getElementById("heroAqiBadge");
    if (w.airQuality) {
      const meta = aqiMeta(w.airQuality.usAqi);
      aqiBadge.classList.remove("hidden");
      aqiBadge.textContent = `AQI ${w.airQuality.usAqi}`;
      aqiBadge.style.color = meta.color;
      aqiBadge.style.borderColor = `${meta.color}88`;
      aqiBadge.style.background = `${meta.color}22`;
    } else {
      aqiBadge.classList.add("hidden");
    }
    document.getElementById("heroIcon").innerHTML = wmoIcon(w.weatherCode, 38);
    document.getElementById("heroTemp").textContent = fmtTemp(w.tempF);
    document.getElementById("heroCondition").textContent = w.conditionLabel;

    const m = state.settings.metrics;
    const srVal = w.sunriseIso ? fmtClockTime(w.sunriseIso) : w.sunrise;
    const ssVal = w.sunsetIso ? fmtClockTime(w.sunsetIso) : w.sunset;
    const strip = document.getElementById("metricsStrip");
    if (state.settings.layout === "portrait") {
      const cols = [];
      const c1 = [];
      if (m.sunrise) c1.push(["Sunrise", srVal]);
      if (m.sunset) c1.push(["Sunset", ssVal]);
      if (c1.length) cols.push(c1);
      const c2 = [];
      if (m.feels) c2.push(["Feels", fmtTemp(w.feelsLikeF)]);
      if (m.humidity) c2.push(["Humid", `${Math.round(w.humidity)}%`]);
      if (c2.length) cols.push(c2);
      const c3 = [];
      if (m.wind) c3.push(["Wind", `${fmtWind(w.windMph)} ${w.windCard}`]);
      if (m.uv) c3.push(["UV", String(Math.round(w.uvIndex))]);
      if (c3.length) cols.push(c3);
      strip.classList.toggle("hidden", cols.length === 0);
      strip.innerHTML = cols.map((col) => `<div class="metric-col">${col.map(([label, val]) => `<div class="metric-item"><span class="m-label">${escapeHtml(label)}</span><span class="m-val">${escapeHtml(val)}</span></div>`).join("")}</div>`).join("");
    } else {
      const metricItems = [];
      if (m.sunrise) metricItems.push(["Sunrise", srVal]);
      if (m.feels) metricItems.push(["Feels", fmtTemp(w.feelsLikeF)]);
      if (m.wind) metricItems.push(["Wind", `${fmtWind(w.windMph)} ${w.windCard}`]);
      if (m.humidity) metricItems.push(["Humid", `${Math.round(w.humidity)}%`]);
      if (m.uv) metricItems.push(["UV", String(Math.round(w.uvIndex))]);
      if (m.sunset) metricItems.push(["Sunset", ssVal]);
      strip.classList.toggle("hidden", metricItems.length === 0);
      strip.innerHTML = metricItems.map(([label, val]) => `<div class="metric-item"><span class="m-label">${escapeHtml(label)}</span><span class="m-val">${escapeHtml(val)}</span></div>`).join("");
    }

    document.getElementById("hourlyRow").innerHTML = w.hourly.map((h) => `
      <div class="hourly-tile${h.isNow ? " now" : ""}">
        <span class="hr-time">${escapeHtml(h.isNow ? "Now" : (h.iso ? fmtHour(h.iso) : h.timeLabel))}</span>
        <span>${wmoIcon(h.weatherCode, 17)}</span>
        <span class="hr-temp">${escapeHtml(fmtTemp(h.tempF))}</span>
        <span class="hr-sub${h.precipProb >= 25 ? " rain" : ""}">${escapeHtml(h.precipProb > 0 ? `${h.precipProb}%` : h.condition)}</span>
      </div>
    `).join("");

    const minAll = Math.min(...w.daily.map((d) => d.lowF));
    const maxAll = Math.max(...w.daily.map((d) => d.highF));
    const span = Math.max(1, maxAll - minAll);
    document.getElementById("dailyList").innerHTML = w.daily.map((d) => {
      const leftPct = Math.max(0, Math.min(90, ((d.lowF - minAll) / span) * 100));
      const widthPct = Math.max(8, Math.min(100 - leftPct, ((d.highF - d.lowF) / span) * 100));
      return `
        <div class="daily-row">
          <span class="day-name">${escapeHtml(d.dayLabel)}</span>
          <span class="day-icon-wrap">${wmoIcon(d.weatherCode, 15)} ${escapeHtml(d.precipProb > 0 ? `${d.precipProb}%` : "")}</span>
          <span class="day-low">${escapeHtml(fmtTemp(d.lowF))}</span>
          <div class="temp-bar-track"><div class="temp-bar-fill" style="left:${leftPct}%;width:${widthPct}%"></div></div>
          <span class="day-high">${escapeHtml(fmtTemp(d.highF))}</span>
        </div>
      `;
    }).join("");
    updateLiveWeatherTimeNotes();
  }

  function buildDetailedFlowExplanation(s, wc, showWallCharger) {
    if (s.error) return s.error;
    const fmt = (v) => Math.abs(Number(v || 0)).toFixed(2);
    const solarActive = s.solarKw > 0.05;
    const houseActive = s.houseKw > 0.05;
    const pwCharging = s.batteryKw < -0.05;
    const pwDischarging = s.batteryKw > 0.05;
    const gridPulling = s.gridKw > 0.05;
    const gridExporting = s.gridKw < -0.05;
    const evCharging = Boolean(showWallCharger && wc && wc.isCharging);

    const parts = [];
    if (!s.gridConnected) {
      parts.push("Off-grid backup");
      if (solarActive) parts.push(`Solar generating ${fmt(s.solarKw)} kW`);
      if (pwDischarging) parts.push(`Powerwall powering home (${fmt(s.batteryKw)} kW)`);
      else if (pwCharging) parts.push(`Charging Powerwall from solar (+${fmt(s.batteryKw)} kW)`);
    } else if (solarActive) {
      if (pwDischarging && gridPulling) parts.push(`Solar (${fmt(s.solarKw)} kW), Powerwall & Grid powering home`);
      else if (pwDischarging) parts.push(`Solar (${fmt(s.solarKw)} kW) & Powerwall (${fmt(s.batteryKw)} kW) powering home`);
      else if (gridPulling) parts.push(`Solar (${fmt(s.solarKw)} kW) & Grid (${fmt(s.gridKw)} kW) powering home`);
      else if (houseActive) parts.push(`Solar powering home (${fmt(s.houseKw)} kW)`);
      else parts.push(`Solar generating ${fmt(s.solarKw)} kW`);
      if (pwCharging) parts.push(`Charging Powerwall (+${fmt(s.batteryKw)} kW)`);
      if (gridExporting) parts.push(`Exporting to grid (${fmt(s.gridKw)} kW)`);
    } else {
      if (pwDischarging && gridPulling) parts.push(`Powerwall (${fmt(s.batteryKw)} kW) & Grid (${fmt(s.gridKw)} kW) powering home`);
      else if (pwDischarging) parts.push(`Powerwall powering home (${fmt(s.batteryKw)} kW)`);
      else if (pwCharging) {
        parts.push(`Charging Powerwall from grid (+${fmt(s.batteryKw)} kW)`);
        if (houseActive) parts.push(`Grid powering home (${fmt(s.houseKw)} kW)`);
      } else if (gridPulling) parts.push(`Powering home from grid (${fmt(s.gridKw)} kW)`);
      else parts.push(`Standby (holding ${Math.round(s.reservePercent)}% reserve)`);
      if (gridExporting) parts.push(`Exporting to grid (${fmt(s.gridKw)} kW)`);
    }
    if (evCharging) parts.push(`Charging EV (${fmt(wc.powerKw)} kW)`);
    return parts.join(" \u2022 ");
  }

  function buildEnergyFlowSvg(s, wc, showWallCharger) {
    const solarActive = !s.error && s.solarKw > 0.05;
    const houseActive = !s.error && s.houseKw > 0.05;
    const pwCharging = !s.error && s.batteryKw < -0.05;
    const pwDischarging = !s.error && s.batteryKw > 0.05;
    const gridPulling = !s.error && s.gridKw > 0.05;
    const gridExporting = !s.error && s.gridKw < -0.05;
    const evCharging = Boolean(showWallCharger && wc && wc.isCharging);
    const evPlugged = Boolean(showWallCharger && wc && wc.vehicleConnected);
    const isLight = effectiveTheme(state.settings.theme) === "light";
    const houseFill = isLight ? "#E6DFD2" : "#1A2130";
    const roofIdle = isLight ? "#D7CEBE" : "#242D40";
    const pwBody = isLight ? "#FFFFFF" : "#263042";
    const hubDot = isLight ? "#1E1A16" : "#F1F3F8";
    const socPct = s.error ? 8 : Math.max(8, Math.min(100, Number(s.batteryPercent || 0)));
    const ledH = Math.round(24 * (socPct / 100));
    const ledY = 81 - ledH;

    const animPipe = (d, active, col) => active
      ? `<path d="${d}" fill="none" stroke="${col}" stroke-opacity="0.30" stroke-width="5.2" stroke-linecap="round" stroke-linejoin="round"/>
         <path d="${d}" fill="none" stroke="${col}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
         <circle r="4.2" fill="${col}" fill-opacity="0.38"><animateMotion dur="1.6s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="2.2" fill="#FFFFFF" fill-opacity="0.95"><animateMotion dur="1.6s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="4.2" fill="${col}" fill-opacity="0.38"><animateMotion dur="1.6s" begin="-0.8s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="2.2" fill="#FFFFFF" fill-opacity="0.95"><animateMotion dur="1.6s" begin="-0.8s" repeatCount="indefinite" path="${d}"/></circle>`
      : `<path d="${d}" fill="none" stroke="var(--border)" stroke-opacity="0.7" stroke-width="1.2" stroke-dasharray="3 3" stroke-linecap="round"/>`;

    const gridCol = (!s.error && !s.gridConnected) ? "var(--danger)" : ((gridPulling || gridExporting) ? "var(--grid)" : "var(--text-muted)");
    const gridPipeCol = gridExporting ? "var(--battery)" : "var(--grid)";
    const carCol = evCharging ? "var(--ev)" : (evPlugged ? "var(--solar)" : "var(--text-muted)");

    const solarPath = "M 106 31 L 112 31 L 112 63";
    const homePath = "M 112 63 L 90 61";
    const pwPath = pwDischarging ? "M 131 68 L 112 63" : "M 112 63 L 131 68";
    const evPath = "M 112 63 L 64 63 L 44 76";
    const gridPath = gridPulling ? "M 196 76 L 152 76 L 112 63" : "M 112 63 L 152 76 L 196 76";

    return `<svg viewBox="0 0 220 100" preserveAspectRatio="xMidYMid meet">
      <defs>
        <radialGradient id="pwSunGlow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stop-color="var(--solar)" stop-opacity="0.6"/>
          <stop offset="100%" stop-color="var(--solar)" stop-opacity="0"/>
        </radialGradient>
      </defs>
      ${solarActive ? `<circle cx="148" cy="17" r="17" fill="url(#pwSunGlow)"><animate attributeName="r" values="15;21;15" dur="2.2s" repeatCount="indefinite"/></circle><circle cx="148" cy="17" r="5" fill="var(--solar)"/>` : ""}
      <line x1="10" y1="85" x2="210" y2="85" stroke="var(--border)" stroke-opacity="0.5" stroke-width="1"/>
      <rect x="24" y="52" width="43" height="33" fill="${houseFill}" stroke="var(--border)" stroke-width="1.15"/>
      <polygon points="21,52 67,40 67,52" fill="${roofIdle}" stroke="var(--border)" stroke-width="1.15"/>
      ${showWallCharger ? `<rect x="29" y="71" width="31" height="10" rx="3" fill="${carCol}" fill-opacity="${evCharging ? "0.38" : "0.18"}" stroke="${carCol}" stroke-width="1.2"/>` : ""}
      <rect x="65" y="44" width="82" height="41" fill="${houseFill}" stroke="var(--border)" stroke-width="1.2"/>
      <rect x="80" y="54" width="20" height="15" rx="2.5" fill="${houseActive ? "var(--house)" : "var(--text-muted)"}" fill-opacity="${houseActive ? "0.32" : "0.12"}" stroke="${houseActive ? "var(--house)" : "var(--text-muted)"}" stroke-width="1.2"/>
      <polygon points="59,44 106,17 153,44" fill="${solarActive ? "var(--solar)" : roofIdle}" fill-opacity="${solarActive ? "0.24" : "1"}" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-width="${solarActive ? "1.6" : "1.2"}" stroke-linejoin="round"/>
      <line x1="83" y1="31" x2="129" y2="31" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-opacity="0.78" stroke-width="1"/>
      <line x1="106" y1="19" x2="106" y2="44" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-opacity="0.78" stroke-width="1"/>
      <rect x="131" y="55" width="11" height="28" rx="2.5" fill="${pwBody}" stroke="var(--battery)" stroke-width="1.2"/>
      <rect x="138" y="${ledY}" width="2.2" height="${ledH}" rx="1.1" fill="var(--battery)">${(pwCharging || pwDischarging) ? `<animate attributeName="opacity" values="0.5;1;0.5" dur="1.4s" repeatCount="indefinite"/>` : ""}</rect>
      <line x1="196" y1="85" x2="196" y2="33" stroke="${gridCol}" stroke-width="1.5"/>
      <line x1="188" y1="39" x2="204" y2="39" stroke="${gridCol}" stroke-width="1.5"/>
      <line x1="190" y1="46" x2="202" y2="46" stroke="${gridCol}" stroke-width="1.5"/>
      ${animPipe(solarPath, solarActive, "var(--solar)")}
      ${animPipe(homePath, houseActive, "var(--house)")}
      ${animPipe(pwPath, pwCharging || pwDischarging, "var(--battery)")}
      ${showWallCharger ? (evCharging ? animPipe(evPath, true, "var(--ev)") : (evPlugged ? `<path d="${evPath}" fill="none" stroke="var(--solar)" stroke-opacity="0.6" stroke-width="1.4" stroke-linecap="round"/>` : animPipe(evPath, false, "var(--ev)"))) : ""}
      ${animPipe(gridPath, !s.error && s.gridConnected && (gridPulling || gridExporting), gridPipeCol)}
      <circle cx="112" cy="63" r="3.2" fill="${hubDot}"/>
    </svg>`;
  }

  function renderPowerwall() {
    const s = state.pwStats;
    if (!s) return;
    const badge = document.getElementById("modeBadge");
    const badgeText = document.getElementById("modeBadgeText");
    badge.className = "status-pill";
    if (s.error) { badge.classList.add("error"); badgeText.textContent = "OFFLINE"; }
    else if (s.mode === "demo") { badgeText.textContent = "DEMO"; }
    else { badge.classList.add("live"); badgeText.textContent = s.mode === "proxy" ? "PROXY" : "LAN LIVE"; }

    const carTile = document.getElementById("pwCarTile");
    const selfTile = document.getElementById("pwSelfTile");
    if (state.settings.powerwall.showWallCharger) {
      carTile.classList.remove("hidden");
      selfTile.classList.remove("span-2");
      const wc = state.wcStats;
      document.getElementById("pwCarVal").textContent = wc.powerKw.toFixed(2);
      document.getElementById("pwCarSub").textContent = wc.statusLabel;
      const cls = wc.isCharging ? "label-ev" : (wc.vehicleConnected ? "label-solar" : "label-muted");
      document.getElementById("pwCarLabel").className = cls;
      document.getElementById("pwCarIcon").className = `tile-ico ${cls}`;
    } else {
      carTile.classList.add("hidden");
      selfTile.classList.add("span-2");
    }

    const gridBadge = document.getElementById("pwGridBadge");
    const graphicEl = document.getElementById("pwEnergyGraphic");
    if (graphicEl) {
      graphicEl.innerHTML = buildEnergyFlowSvg(s, state.wcStats, state.settings.powerwall.showWallCharger);
    }
    const boltPath = document.getElementById("pwHeroBoltPath");
    if (boltPath) {
      boltPath.style.display = (!s.error && s.batteryKw < -0.05) ? "" : "none";
    }
    if (s.error) {
      document.getElementById("pwPercent").textContent = "--%";
      document.getElementById("pwBarFill").style.width = "0%";
      document.getElementById("pwActivityText").textContent = s.error;
      document.getElementById("pwActivityDot").style.background = "var(--danger)";
      gridBadge.textContent = "Offline";
      gridBadge.classList.add("offline");
      return;
    }

    document.getElementById("pwPercent").textContent = `${Math.round(s.batteryPercent)}%`;
    document.getElementById("pwReserve").textContent = `Res ${Math.round(s.reservePercent)}%`;
    document.getElementById("pwBarFill").style.width = `${s.batteryPercent}%`;
    document.getElementById("pwReserveMark").style.left = `${s.reservePercent}%`;
    document.getElementById("pwActivityText").textContent = buildDetailedFlowExplanation(s, state.wcStats, state.settings.powerwall.showWallCharger);
    document.getElementById("pwActivityDot").style.background = s.accent;
    gridBadge.textContent = s.gridConnected ? "Grid Connected" : "Off-Grid Islanded";
    gridBadge.classList.toggle("offline", !s.gridConnected);

    document.getElementById("pwSolarVal").textContent = s.solarKw.toFixed(2);
    document.getElementById("pwSolarSub").textContent = s.solarKw > 0.05 ? "Gen" : "Idle";
    document.getElementById("pwBatteryVal").textContent = Math.abs(s.batteryKw).toFixed(2);
    document.getElementById("pwBatterySub").textContent = s.batteryKw < -0.05 ? "Charging" : (s.batteryKw > 0.05 ? "Discharging" : "Standby");
    document.getElementById("pwHouseVal").textContent = s.houseKw.toFixed(2);
    document.getElementById("pwGridVal").textContent = Math.abs(s.gridKw).toFixed(2);
    document.getElementById("pwGridSub").textContent = s.gridKw > 0.05 ? "Pulling" : (s.gridKw < -0.05 ? "Exporting" : "Balanced");

    document.getElementById("pwSelfPowered").textContent = `${s.selfPowered}%`;
    document.getElementById("pwSelfBar").style.width = `${s.selfPowered}%`;
    const effV = s.voltageV || state.wcStats.gridVoltageV;
    const effHz = s.frequencyHz || state.wcStats.gridHz;
    document.getElementById("pwElecMeta").textContent = (effV && effHz) ? `${Math.round(effV)}V ${Math.round(effHz)}Hz` : s.sourceLabel;
  }

  function openHazardsModal() {
    const slot = state.settings.locations.find((l) => l.id === state.selectedId) || state.settings.locations[0];
    const w = state.weatherById[slot.id];
    document.getElementById("hazardsTitle").textContent = `${slot.name} Hazards`;
    document.getElementById("hazardsSubtitle").textContent = slot.isCurrent ? "Current Location alerts and air quality" : `${slot.region} alerts and air quality`;
    const body = document.getElementById("hazardsBody");
    const parts = [];
    if (w && w.airQuality) {
      const a = w.airQuality;
      const meta = aqiMeta(a.usAqi);
      parts.push(`<div class="hazard-aqi-card" style="border-color:${meta.color}88;background:${meta.color}1A;"><div class="hazard-aqi-meta"><span class="hazard-aqi-label">AIR QUALITY</span><span class="hazard-aqi-cat">${escapeHtml(meta.label)}</span><span class="hazard-aqi-pm">PM2.5: ${escapeHtml(a.pm25.toFixed(1))} ug/m3 | PM10: ${escapeHtml(a.pm10.toFixed(1))} ug/m3</span></div><span class="hazard-aqi-val" style="color:${meta.color}">AQI ${escapeHtml(a.usAqi)}</span></div>`);
    }
    const hazards = (w && w.hazards) ? w.hazards : [];
    if (hazards.length === 0) {
      parts.push(`<div class="hazard-card clear"><div class="hazard-head"><span>No Active Weather Hazards</span><span class="hazard-sev">Clear</span></div><p class="helper-text">No active advisories, watches, warnings, or severe local weather conditions reported for ${escapeHtml(slot.name)}.</p></div>`);
    } else {
      hazards.forEach((h) => {
        parts.push(`<div class="hazard-card${h.severity === "severe" ? " severe" : ""}"><div class="hazard-head"><span>${escapeHtml(h.event)}</span><span class="hazard-sev">${escapeHtml(h.severityLabel)}</span></div><strong>${escapeHtml(h.headline)}</strong>${h.description ? `<p class="helper-text">${escapeHtml(h.description)}</p>` : ""}${h.instruction ? `<p class="helper-text"><strong>Guidance:</strong> ${escapeHtml(h.instruction)}</p>` : ""}<span class="hazard-source">${escapeHtml(h.source)}</span></div>`);
      });
    }
    body.innerHTML = parts.join("");
    document.getElementById("hazardsModal").classList.remove("hidden");
  }

  // Settings Modal
  const settingsModal = document.getElementById("settingsModal");
  const aboutModal = document.getElementById("aboutModal");
  const powerwallInfoModal = document.getElementById("powerwallInfoModal");

  function switchTab(tabName) {
    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tabName));
    document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${tabName}`));
  }

  function updatePowerwallFieldVisibility() {
    const mode = document.getElementById("pwModeSelect").value;
    document.getElementById("pwProxyFields").classList.toggle("hidden", mode !== "proxy");
    document.getElementById("pwGatewayFields").classList.toggle("hidden", mode !== "gateway");
    document.getElementById("wallConnectorHostWrap").classList.toggle("hidden", !document.getElementById("showWallChargerToggle").checked);
  }

  function renderSettingsLocations() {
    const wrap = document.getElementById("settingsLocationsList");
    wrap.innerHTML = "";
    const labelEl = document.getElementById("citySearchLabel");
    if (labelEl) {
      labelEl.textContent = `Add a City (${state.settings.locations.length}/${MAX_LOCATIONS} slots used)`;
    }
    const inputEl = document.getElementById("citySearchInput");
    if (inputEl) {
      inputEl.disabled = state.settings.locations.length >= MAX_LOCATIONS;
    }
    state.settings.locations.forEach((slot, idx) => {
      const row = document.createElement("div");
      row.className = "settings-loc-row";
      row.draggable = !slot.isCurrent;
      row.innerHTML = `
        ${slot.isCurrent ? "" : `<span class="drag-grip">${SVG.grip}</span>`}
        <div class="settings-loc-info">
          <strong>${escapeHtml(slot.isCurrent ? `${slot.name} (Current)` : slot.name)}</strong>
          <small>${escapeHtml(slot.isCurrent ? "Pinned on top (automatic GPS / IP location)" : slot.region)}</small>
        </div>
        ${slot.isCurrent ? "" : `<button type="button" class="del-city-btn" title="Delete ${escapeHtml(slot.name)}">X</button>`}
      `;
      const delBtn = row.querySelector(".del-city-btn");
      if (delBtn) delBtn.addEventListener("click", (e) => { e.stopPropagation(); removeLocation(slot.id); });
      row.addEventListener("dragstart", () => { state.dragSourceIdx = idx; row.classList.add("dragging"); });
      row.addEventListener("dragend", () => { state.dragSourceIdx = null; row.classList.remove("dragging"); });
      row.addEventListener("dragover", (e) => e.preventDefault());
      row.addEventListener("drop", (e) => {
        e.preventDefault();
        if (state.dragSourceIdx !== null && state.dragSourceIdx !== idx) moveLocation(state.dragSourceIdx, idx);
      });
      wrap.appendChild(row);
    });
  }

  function openSettings(tab = "locations") {
    switchTab(tab);
    renderSettingsLocations();
    document.getElementById("pwModeSelect").value = state.settings.powerwall.mode;
    document.getElementById("pwProxyUrl").value = state.settings.powerwall.proxyUrl || "";
    document.getElementById("pwGatewayHost").value = state.settings.powerwall.gatewayHost || "192.168.0.55";
    document.getElementById("pwGatewayEmail").value = sessionGatewayEmail;
    document.getElementById("pwGatewayPassword").value = sessionGatewayPassword;
    document.getElementById("companionTokenInput").value = sessionCompanionToken;
    document.getElementById("showWallChargerToggle").checked = Boolean(state.settings.powerwall.showWallCharger);
    document.getElementById("wallConnectorHostInput").value = state.settings.powerwall.wallConnectorHost || "192.168.0.42";
    document.getElementById("pwTestMsg").textContent = "";
    updatePowerwallFieldVisibility();

    document.getElementById("refreshSelect").value = String(state.settings.refreshMs);
    document.getElementById("feedSelect").value = state.settings.feed;
    document.getElementById("layoutSelect").value = state.settings.layout;
    document.getElementById("unitSelect").value = state.settings.unit;
    document.getElementById("themeSelect").value = state.settings.theme;
    document.getElementById("hideCurrentToggle").checked = Boolean(state.settings.hideCurrentLocation);
    document.getElementById("use24HourToggle").checked = Boolean(state.settings.use24Hour);
    document.getElementById("fontScaleRange").value = String(state.settings.fontScalePercent || 100);
    document.getElementById("fontScaleVal").textContent = `${state.settings.fontScalePercent || 100}%`;
    document.getElementById("fullScreenToggle").checked = Boolean(state.settings.fullScreen);
    document.getElementById("idleSelect").value = String(state.settings.idleReturnSeconds);
    document.getElementById("approxPrivacyToggle").checked = state.settings.approximateLocationPrivacy !== false;
    document.getElementById("allowIpFallbackToggle").checked = Boolean(state.settings.allowIpFallback);

    document.getElementById("chkSunrise").checked = Boolean(state.settings.metrics.sunrise);
    document.getElementById("chkFeels").checked = Boolean(state.settings.metrics.feels);
    document.getElementById("chkWind").checked = Boolean(state.settings.metrics.wind);
    document.getElementById("chkHumidity").checked = Boolean(state.settings.metrics.humidity);
    document.getElementById("chkUv").checked = Boolean(state.settings.metrics.uv);
    document.getElementById("chkSunset").checked = Boolean(state.settings.metrics.sunset);

    settingsModal.classList.remove("hidden");
  }

  let searchTimeout = null;
  document.getElementById("citySearchInput").addEventListener("input", (e) => {
    const q = e.target.value.trim();
    clearTimeout(searchTimeout);
    const resultsEl = document.getElementById("citySearchResults");
    if (q.length < 2) { resultsEl.innerHTML = ""; return; }
    searchTimeout = setTimeout(async () => {
      try {
        const json = await (await fetchT(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=6&language=en&format=json`)).json();
        resultsEl.innerHTML = "";
        (json.results || []).forEach((city) => {
          const region = [city.admin1, city.country_code || city.country].filter(Boolean).join(", ");
          const row = document.createElement("button");
          row.type = "button";
          row.className = "search-result-item";
          row.innerHTML = `<div><strong>${escapeHtml(city.name)}</strong><br><small style="color:var(--text-muted)">${escapeHtml(region)}</small></div><span style="color:var(--accent);font-weight:800;font-size:11px">+ Add</span>`;
          row.addEventListener("click", async () => {
            if (state.settings.locations.length >= MAX_LOCATIONS) return;
            const newId = `custom_${Date.now()}`;
            const newSlot = { id: newId, isCurrent: false, name: city.name, region, latitude: city.latitude, longitude: city.longitude };
            state.settings.locations.push(newSlot);
            saveSettings();
            renderSettingsLocations();
            renderLocations();
            resultsEl.innerHTML = "";
            document.getElementById("citySearchInput").value = "";
            try {
              const w = await fetchWeatherAndHazardsForSlot(newSlot);
              state.weatherById[newId] = w;
              weatherCache.set(gridKey(newSlot.latitude, newSlot.longitude, Boolean(state.settings.approximateLocationPrivacy)), { ts: Date.now(), data: w });
            } catch {}
            renderLocations();
            renderCenterWeather();
          });
          resultsEl.appendChild(row);
        });
      } catch {
        resultsEl.innerHTML = `<div class="helper-text">Geocoding search failed.</div>`;
      }
    }, 280);
  });

  document.getElementById("btnScanLan").addEventListener("click", async () => {
    const subnet = document.getElementById("lanSubnetInput").value.trim() || "192.168.0";
    const msgEl = document.getElementById("lanScanMsg");
    const listEl = document.getElementById("lanDevicesList");
    msgEl.textContent = `Scanning ${subnet}.0/24...`;
    listEl.innerHTML = "";
    const bases = companionBases(document.getElementById("pwProxyUrl").value);
    if (bases.length === 0) {
      msgEl.textContent = "Run python3 server/hallstat_server.py and open the dashboard from it (or set a Proxy Base URL) to enable LAN auto-discovery.";
      return;
    }
    try {
      const res = await fetchT(`${bases[0]}/api/powerwall/discover?subnet=${encodeURIComponent(subnet)}`, { headers: companionHeaders() }, 45000);
      if (res.status === 429) { msgEl.textContent = "A LAN scan is already running. Try again in a few seconds."; return; }
      if (res.status === 401) { msgEl.textContent = "Companion server rejected the API token. Enter it under Companion API Token."; return; }
      if (!res.ok) throw new Error("unavailable");
      const devices = (await res.json()).devices || [];
      msgEl.textContent = devices.length ? `Found ${devices.length} Tesla device(s). Tap to apply IP.` : `No Tesla devices responded on ${subnet}.0/24.`;
      devices.forEach((dev) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "search-result-item";
        btn.innerHTML = `<div><strong>${escapeHtml(dev.title)}</strong><br><small style="color:var(--text-muted)">${escapeHtml(dev.detail)}</small></div><span style="color:var(--accent);font-weight:800;font-size:11px">Use IP</span>`;
        btn.addEventListener("click", () => {
          if (dev.kind === "powerwall") { document.getElementById("pwGatewayHost").value = dev.ip; document.getElementById("pwModeSelect").value = "gateway"; }
          else { document.getElementById("wallConnectorHostInput").value = dev.ip; document.getElementById("showWallChargerToggle").checked = true; }
          updatePowerwallFieldVisibility();
        });
        listEl.appendChild(btn);
      });
    } catch {
      msgEl.textContent = "Run python3 server/hallstat_server.py to enable browser LAN auto-discovery.";
    }
  });

  // Event listeners
  document.getElementById("pwModeSelect").addEventListener("change", updatePowerwallFieldVisibility);
  document.getElementById("showWallChargerToggle").addEventListener("change", updatePowerwallFieldVisibility);
  document.querySelectorAll(".tab-btn").forEach((btn) => btn.addEventListener("click", () => switchTab(btn.dataset.tab)));

  document.getElementById("btnSettings").addEventListener("click", () => openSettings("display"));
  document.getElementById("btnEditLocations").addEventListener("click", () => openSettings("locations"));
  document.getElementById("btnPowerwallSetup").addEventListener("click", () => openSettings("powerwall"));
  document.getElementById("modeBadge").addEventListener("click", () => openSettings("powerwall"));
  document.getElementById("btnCloseSettings").addEventListener("click", () => settingsModal.classList.add("hidden"));
  document.getElementById("btnAbout").addEventListener("click", () => aboutModal.classList.remove("hidden"));
  document.getElementById("btnCloseAbout").addEventListener("click", () => aboutModal.classList.add("hidden"));
  document.getElementById("btnPowerwallInfo").addEventListener("click", () => powerwallInfoModal.classList.remove("hidden"));
  document.getElementById("btnClosePowerwallInfo").addEventListener("click", () => powerwallInfoModal.classList.add("hidden"));
  document.getElementById("heroHazardTrigger").addEventListener("click", openHazardsModal);
  document.getElementById("btnCloseHazards").addEventListener("click", () => document.getElementById("hazardsModal").classList.add("hidden"));

  const toggleUnit = () => { state.settings.unit = state.settings.unit === "F" ? "C" : "F"; saveSettings(); applyDisplayState(); renderLocations(); renderCenterWeather(); };
  const toggleLayout = () => { state.settings.layout = state.settings.layout === "landscape" ? "portrait" : "landscape"; saveSettings(); applyDisplayState(); };
  const toggleTheme = () => {
    const cur = effectiveTheme(state.settings.theme);
    state.settings.theme = cur === "dark"
      ? "black"
      : (cur === "black" ? "light" : "dark");
    saveSettings();
    applyDisplayState();
    if (state.pwStats) renderPowerwall();
  };
  let wasNativeFullscreen = false;
  const currentFullscreenEl = () => document.fullscreenElement || document.webkitFullscreenElement || null;
  const syncBrowserFullscreen = (wantFull) => {
    try {
      const root = document.documentElement;
      const req = root.requestFullscreen || root.webkitRequestFullscreen;
      const exit = document.exitFullscreen || document.webkitExitFullscreen;
      if (wantFull && !currentFullscreenEl() && req) {
        Promise.resolve(req.call(root)).catch(() => {});
      } else if (!wantFull && currentFullscreenEl() && exit) {
        Promise.resolve(exit.call(document)).catch(() => {});
      }
    } catch {}
  };
  const onNativeFullscreenChange = () => {
    const isNative = Boolean(currentFullscreenEl());
    if (wasNativeFullscreen && !isNative && state.settings.fullScreen) {
      state.settings.fullScreen = false;
      saveSettings();
      applyDisplayState();
    }
    wasNativeFullscreen = isNative;
  };
  document.addEventListener("fullscreenchange", onNativeFullscreenChange);
  document.addEventListener("webkitfullscreenchange", onNativeFullscreenChange);
  const toggleFull = () => {
    state.settings.fullScreen = !state.settings.fullScreen;
    saveSettings();
    applyDisplayState();
    syncBrowserFullscreen(state.settings.fullScreen);
  };

  document.getElementById("btnUnit").addEventListener("click", toggleUnit);
  document.getElementById("btnFlip").addEventListener("click", toggleLayout);
  document.getElementById("btnTheme").addEventListener("click", toggleTheme);
  document.getElementById("btnRefresh").addEventListener("click", () => refreshAll(true));
  document.getElementById("fsRefreshBtn").addEventListener("click", () => refreshAll(true));
  document.getElementById("btnFullScreen").addEventListener("click", toggleFull);

  document.getElementById("drawerTrigger").addEventListener("click", () => setDrawerOpen(true));
  document.getElementById("drawerBackdrop").addEventListener("click", () => setDrawerOpen(false));
  document.getElementById("btnCloseDrawer").addEventListener("click", () => setDrawerOpen(false));
  document.getElementById("drwExitFull").addEventListener("click", () => { setDrawerOpen(false); toggleFull(); });
  document.getElementById("drwUnit").addEventListener("click", toggleUnit);
  document.getElementById("drwRefresh").addEventListener("click", () => { refreshAll(true); setDrawerOpen(false); });
  document.getElementById("drwFlip").addEventListener("click", () => { toggleLayout(); setDrawerOpen(false); });
  document.getElementById("drwTheme").addEventListener("click", toggleTheme);
  document.getElementById("drwAbout").addEventListener("click", () => { setDrawerOpen(false); aboutModal.classList.remove("hidden"); });
  document.getElementById("drwLocations").addEventListener("click", () => { setDrawerOpen(false); openSettings("locations"); });
  document.getElementById("drwSettings").addEventListener("click", () => { setDrawerOpen(false); openSettings("display"); });
  document.getElementById("drwPowerwall").addEventListener("click", () => { setDrawerOpen(false); openSettings("powerwall"); });

  document.getElementById("btnSavePowerwall").addEventListener("click", () => {
    state.cachedGatewayToken = "";
    gatewayLoginBlockedUntil = 0;
    sessionGatewayPassword = document.getElementById("pwGatewayPassword").value;
    sessionGatewayEmail = document.getElementById("pwGatewayEmail").value.trim();
    setCompanionToken(document.getElementById("companionTokenInput").value);
    state.settings.powerwall = {
      mode: document.getElementById("pwModeSelect").value,
      proxyUrl: document.getElementById("pwProxyUrl").value.trim(),
      gatewayHost: document.getElementById("pwGatewayHost").value.trim(),
      showWallCharger: document.getElementById("showWallChargerToggle").checked,
      wallConnectorHost: document.getElementById("wallConnectorHostInput").value.trim()
    };
    saveSettings();
    refreshEnergy();
    const msg = document.getElementById("pwTestMsg");
    msg.style.color = "var(--battery)";
    msg.textContent = "Saved (password, email, and API token kept in session memory only).";
  });

  document.getElementById("btnTestPowerwall").addEventListener("click", async () => {
    const msgEl = document.getElementById("pwTestMsg");
    msgEl.style.color = "var(--text-muted)";
    msgEl.textContent = "Testing connection...";
    state.cachedGatewayToken = "";
    gatewayLoginBlockedUntil = 0;
    sessionGatewayPassword = document.getElementById("pwGatewayPassword").value;
    setCompanionToken(document.getElementById("companionTokenInput").value);
    const cfg = {
      mode: document.getElementById("pwModeSelect").value,
      proxyUrl: document.getElementById("pwProxyUrl").value.trim(),
      gatewayHost: document.getElementById("pwGatewayHost").value.trim(),
      gatewayEmail: document.getElementById("pwGatewayEmail").value.trim(),
      showWallCharger: document.getElementById("showWallChargerToggle").checked,
      wallConnectorHost: document.getElementById("wallConnectorHostInput").value.trim()
    };
    const [pw, wc] = await Promise.all([fetchPowerwallStats(cfg), fetchWallConnector(cfg)]);
    msgEl.style.color = pw.error ? "var(--danger)" : "var(--battery)";
    msgEl.textContent = `${pw.error ? `Powerwall failed: ${pw.error}` : `Powerwall OK (${Math.round(pw.batteryPercent)}% SoC)`} | ${!cfg.showWallCharger ? "Wall Connector hidden" : (wc.isReachable ? `Wall Connector OK (${wc.statusLabel})` : "Wall Connector unreachable")}`;
  });

  document.getElementById("btnClearPowerwall").addEventListener("click", () => {
    sessionGatewayPassword = "";
    sessionGatewayEmail = "";
    setCompanionToken("");
    state.cachedGatewayToken = "";
    gatewayLoginBlockedUntil = 0;
    state.settings.powerwall.mode = "demo";
    document.getElementById("pwGatewayPassword").value = "";
    document.getElementById("pwGatewayEmail").value = "";
    document.getElementById("companionTokenInput").value = "";
    document.getElementById("pwModeSelect").value = "demo";
    updatePowerwallFieldVisibility();
    saveSettings();
    refreshEnergy();
    const msgEl = document.getElementById("pwTestMsg");
    msgEl.style.color = "var(--battery)";
    msgEl.textContent = "Cleared session password, email, API token, cached gateway token, and switched to Demo mode.";
  });

  document.getElementById("refreshSelect").addEventListener("change", (e) => { state.settings.refreshMs = Math.max(MIN_REFRESH_MS, Number(e.target.value) || MIN_REFRESH_MS); saveSettings(); restartPolling(); });
  document.getElementById("feedSelect").addEventListener("change", (e) => { state.settings.feed = e.target.value; saveSettings(); refreshAllWeather(true); });
  document.getElementById("layoutSelect").addEventListener("change", (e) => { state.settings.layout = e.target.value; saveSettings(); applyDisplayState(); });
  document.getElementById("unitSelect").addEventListener("change", (e) => { state.settings.unit = e.target.value; saveSettings(); applyDisplayState(); renderLocations(); renderCenterWeather(); });
  document.getElementById("themeSelect").addEventListener("change", (e) => { state.settings.theme = e.target.value; saveSettings(); applyDisplayState(); });
  document.getElementById("fullScreenToggle").addEventListener("change", (e) => {
    state.settings.fullScreen = e.target.checked;
    saveSettings();
    applyDisplayState();
    syncBrowserFullscreen(state.settings.fullScreen);
  });
  document.getElementById("use24HourToggle").addEventListener("change", (e) => { state.settings.use24Hour = e.target.checked; saveSettings(); renderClock(); renderCenterWeather(); });
  document.getElementById("fontScaleRange").addEventListener("input", (e) => {
    const val = Math.max(100, Math.min(200, Math.round(Number(e.target.value) / 25) * 25));
    state.settings.fontScalePercent = val;
    document.getElementById("fontScaleVal").textContent = `${val}%`;
    saveSettings();
    applyDisplayState();
    renderLocations();
    renderCenterWeather();
  });
  document.getElementById("hideCurrentToggle").addEventListener("change", (e) => {
    state.settings.hideCurrentLocation = e.target.checked;
    state.settings.locations = normalizeLocations(state.settings.locations, e.target.checked);
    if (!state.settings.locations.some((l) => l.id === state.selectedId)) {
      state.selectedId = state.settings.locations[0].id;
    }
    saveSettings();
    renderSettingsLocations();
    renderLocations();
    refreshAllWeather();
  });
  document.getElementById("idleSelect").addEventListener("change", (e) => { state.settings.idleReturnSeconds = Number(e.target.value); saveSettings(); });
  document.getElementById("approxPrivacyToggle").addEventListener("change", (e) => { state.settings.approximateLocationPrivacy = e.target.checked; cachedGeocode = { key: "", name: "", region: "", ts: 0 }; cachedIpGeo = { ts: 0, loc: null }; weatherCache.clear(); saveSettings(); refreshAllWeather(true); });
  document.getElementById("allowIpFallbackToggle").addEventListener("change", (e) => { state.settings.allowIpFallback = e.target.checked; if (!e.target.checked) cachedIpGeo = { ts: 0, loc: null }; saveSettings(); refreshAllWeather(); });

  const metricMap = { chkSunrise: "sunrise", chkFeels: "feels", chkWind: "wind", chkHumidity: "humidity", chkUv: "uv", chkSunset: "sunset" };
  Object.entries(metricMap).forEach(([id, key]) => {
    document.getElementById(id).addEventListener("change", (e) => {
      state.settings.metrics[key] = e.target.checked;
      saveSettings();
      renderCenterWeather();
    });
  });

  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      stopPolling();
      if (state.clockTimer) { clearTimeout(state.clockTimer); state.clockTimer = null; }
    } else {
      scheduleNextClockTick();
      refreshAll(false);
      restartPolling();
    }
  });

  hydrateStaticIcons();
  applyDisplayState();
  scheduleNextClockTick();
  renderLocations();
  saveSettings(); // purges legacy fields (email, current-location coordinates) from localStorage
  refreshAll(true);
  restartPolling();
})();
