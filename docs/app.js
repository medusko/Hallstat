(() => {
  const STORAGE_KEY = "hallstat_web_settings_v3";
  const COMPANION_TOKEN_KEY = "hallstat_companion_token";
  const FETCH_TIMEOUT_MS = 8000;
  const MIN_REFRESH_MS = 60000;
  const MIN_WEATHER_REFRESH_MS = 10 * 60 * 1000;
  const OPEN_METEO_COOLDOWN_MS = 15 * 60 * 1000;
  const LOGIN_BACKOFF_MS = 5 * 60 * 1000;
  const IP_GEO_CACHE_TTL_MS = 6 * 60 * 60 * 1000;
  const MAX_LOCATIONS = 20;
  const DEFAULT_MAP_ZOOM = 7.9;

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
    fontFamily: "sans",
    unit: "F",
    feed: "open-meteo",
    refreshMs: 60000,
    idleReturnSeconds: 60,
    allowIpFallback: false,
    approximateLocationPrivacy: true,
    showPrecipitationMap: true,
    showMapClouds: true,
    showMapWind: false,
    showRadarLoop: true,
    leaveMapZoomedIn: true,
    savedMapZoom: DEFAULT_MAP_ZOOM,
    metrics: {
      sunrise: true,
      feels: true,
      wind: true,
      gusts: true,
      humidity: true,
      visibility: true,
      uv: true,
      sunset: true,
      moonPhase: true,
      pollen: true,
      solarOutlook: true,
      sunMoon: true
    },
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

  function aqiMeta(v, isLight = false) {
    if (v <= 50) return { label: "Good", color: isLight ? "#047857" : "#10B981" };
    if (v <= 100) return { label: "Moderate", color: isLight ? "#B45309" : "#F59E0B" };
    if (v <= 150) return { label: "Unhealthy for Sensitive", color: isLight ? "#C2410C" : "#F97316" };
    if (v <= 200) return { label: "Unhealthy", color: isLight ? "#B91C1C" : "#EF4444" };
    if (v <= 300) return { label: "Very Unhealthy", color: isLight ? "#9F1239" : "#E11D48" };
    return { label: "Hazardous", color: "#7F1D1D" };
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
  let openMeteoCooldownUntilMs = 0;
  let cachedIpGeo = { ts: 0, loc: null };
  const weatherCache = new Map();
  const mapSnapshotCache = new Map();
  const tileImageCache = new Map();
  // One map view needs about 90 tiles (9 base, 9 label, 8 radar frames x 9). Keep roughly two views
  // of decoded tiles so long-running wall tablets stay within a fixed memory budget.
  const TILE_IMAGE_CACHE_MAX = 200;
  const TILE_FAILURE_RETRY_MS = 5 * 60 * 1000;
  const MAP_SNAPSHOT_CACHE_MAX = 4;
  // Offscreen copy of the static map layers (base, clouds, radar, labels) so the wind animation
  // only blits one bitmap per frame instead of re-drawing every tile.
  let mapStaticLayer = { canvas: null, key: "", mapState: null, w: null };
  let lastEnergySvgMarkup = "";
  let radarTimelineCache = { ts: 0, frames: [] };
  let activeMapRenderToken = 0;
  let lastRenderedMapArgs = null;
  let lastResolvedMapState = null;
  let windAnimRaf = 0;
  let radarLoopTimer = 0;
  let isRadarLoopPlaying = false;
  let activeRadarFrameIdx = 0;
  let mapViewport = { locationId: "", lat: null, lon: null, zoom: DEFAULT_MAP_ZOOM };
  let mapViewportDebounce = 0;
  let mapZoomIdleTimer = 0;
  let cachedGeocode = { key: "", name: "", region: "", ts: 0 };
  const GEOCODE_CACHE_TTL_MS = 6 * 60 * 60 * 1000;

  const VALID_FONTS = ["sans", "poppins", "courier", "mono", "serif"];
  function snapFontScale(raw) {
    const n = Number(raw);
    if (!Number.isFinite(n)) return 100;
    return Math.max(100, Math.min(200, Math.round(n / 5) * 5));
  }
  function normalizeFontFamily(raw) {
    const s = String(raw || "sans").trim().toLowerCase();
    return VALID_FONTS.includes(s) ? s : "sans";
  }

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
        showPrecipitationMap: parsed.showPrecipitationMap !== false,
        showMapClouds: parsed.showMapClouds !== false,
        showMapWind: parsed.showMapWind === true,
        showRadarLoop: parsed.showRadarLoop !== false,
        leaveMapZoomedIn: parsed.leaveMapZoomedIn !== false,
        savedMapZoom: Math.max(4, Math.min(10, Number(parsed.savedMapZoom) || DEFAULT_MAP_ZOOM)),
        fontScalePercent: snapFontScale(parsed.fontScalePercent || 100),
        fontFamily: normalizeFontFamily(parsed.fontFamily),
        metrics: {
          ...defaultSettings.metrics,
          ...(parsed.metrics || {}),
          moonPhase: (parsed.metrics && parsed.metrics.moonPhase !== undefined)
            ? Boolean(parsed.metrics.moonPhase)
            : (!parsed.metrics || parsed.metrics.sunMoon !== false)
        },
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
  mapViewport.zoom = state.settings.leaveMapZoomedIn !== false
    ? Math.max(4, Math.min(10, Number(state.settings.savedMapZoom) || DEFAULT_MAP_ZOOM))
    : DEFAULT_MAP_ZOOM;

  const SVG = {
    sun: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="var(--solar)" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4.5" fill="var(--solar)"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>`,
    partly: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="var(--solar)" stroke-width="1.8"><circle cx="9.2" cy="8.8" r="3.6" fill="var(--solar)"/><path d="M8 19h9a3.5 3.5 0 0 0 .5-6.95A4.8 4.8 0 0 0 8.5 13 3 3 0 0 0 8 19z" fill="var(--cloud)" stroke="var(--cloud)"/></svg>`,
    cloud: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="var(--cloud)"><path d="M7 18h10a4 4 0 0 0 .6-7.95A5.5 5.5 0 0 0 7.1 10.6 3.7 3.7 0 0 0 7 18z"/></svg>`,
    fog: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M5 17.2h14M7 20.2h10" stroke="var(--text-muted)" stroke-width="2" stroke-linecap="round"/></svg>`,
    drizzle: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M9 17.2l-.6 1.8M12.5 17.2l-.6 1.8M16 17.2l-.6 1.8" stroke="var(--accent)" stroke-width="2" stroke-linecap="round"/></svg>`,
    rain: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><path d="M8.5 16.8l-1.1 3.4M12.5 16.8l-1.1 3.4M16.5 16.8l-1.1 3.4" stroke="var(--accent)" stroke-width="2.1" stroke-linecap="round"/></svg>`,
    snow: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 14h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 7.8 3.2 3.2 0 0 0 7 14z" fill="var(--cloud)"/><circle cx="8.8" cy="18" r="1.45" fill="var(--snow)"/><circle cx="12.8" cy="19.6" r="1.45" fill="var(--snow)"/><circle cx="16.6" cy="18" r="1.45" fill="var(--snow)"/></svg>`,
    storm: (s = 16) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none"><path d="M7 13h10a3.5 3.5 0 0 0 .5-6.95A5 5 0 0 0 7.3 6.8 3.2 3.2 0 0 0 7 13z" fill="var(--cloud)"/><path d="M8.2 16.5l-.9 2.6M16.6 16.5l-.9 2.6" stroke="var(--accent)" stroke-width="1.9" stroke-linecap="round"/><path d="M13.2 13l-2.6 4.2h2.1l-1.1 4.1 3.7-5.2h-2.1l1.5-3.1z" fill="var(--solar)"/></svg>`,
    moon: `<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor"><path d="M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36a5.39 5.39 0 0 1-4.4 2.26 5.4 5.4 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z"/></svg>`,
    oledBlack: `<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor"><path d="M10.5 4c-4.42 0-8 3.58-8 8s3.58 8 8 8c3.79 0 6.97-2.64 7.79-6.18-.82.5-1.78.78-2.79.78-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 2.26-4.4C11.76 4.28 11.14 4 10.5 4zM19 3l.68 1.82L21.5 5.5l-1.82.68L19 8l-.68-1.82L16.5 5.5l1.82-.68L19 3zm-3.5 5l.42 1.08L17 9.5l-1.08.42L15.5 11l-.42-1.08L14 9.5l1.08-.42L15.5 8z"/></svg>`,
    themeSun: `<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor"><path d="M12 7c-2.76 0-5 2.24-5 5s2.24 5 5 5 5-2.24 5-5-2.24-5-5-5zM2 13h2c.55 0 1-.45 1-1s-.45-1-1-1H2c-.55 0-1 .45-1 1s.45 1 1 1zm18 0h2c.55 0 1-.45 1-1s-.45-1-1-1h-2c-.55 0-1 .45-1 1s.45 1 1 1zM11 2v2c0 .55.45 1 1 1s1-.45 1-1V2c0-.55-.45-1-1-1s-1 .45-1 1zm0 18v2c0 .55.45 1 1 1s1-.45 1-1v-2c0-.55-.45-1-1-1s-1 .45-1 1zM5.99 4.58a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41L5.99 4.58zm12.37 12.37a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41l-1.06-1.06zm1.06-10.96a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06zM7.05 18.36a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06z"/></svg>`,
    themeFeels: `<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2v2M4.9 4.9l1.4 1.4M2 12h2M19.1 4.9l-1.4 1.4"/><path d="M15.8 9.2a4 4 0 0 0-7.5 1.3"/><path d="M8 19h9a3.5 3.5 0 0 0 .5-6.95A4.8 4.8 0 0 0 8.5 13 3 3 0 0 0 8 19z"/></svg>`,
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

  function fmtVisibility(meters) {
    const safeM = Math.max(0, Number(meters) || 0);
    if (state.settings.unit === "F") {
      const mi = safeM / 1609.344;
      return mi >= 9.95 ? `${Math.round(mi)} mi` : `${mi.toFixed(1)} mi`;
    }
    const km = safeM / 1000;
    return km >= 9.95 ? `${Math.round(km)} km` : `${km.toFixed(1)} km`;
  }

  function pollenIndexLabel(idx) {
    return ["None", "Low", "Moderate", "High", "Very High"][Math.max(0, Math.min(4, idx))] || "Low";
  }

  function pollenLevelMeta(idx, isLight) {
    if (idx <= 1) return { label: "Low", short: "Low", color: isLight ? "#047857" : "#10B981" };
    if (idx === 2) return { label: "Moderate", short: "Mod", color: isLight ? "#B45309" : "#F59E0B" };
    if (idx === 3) return { label: "High", short: "High", color: isLight ? "#C2410C" : "#F97316" };
    return { label: "Very High", short: "V.High", color: isLight ? "#B91C1C" : "#EF4444" };
  }

  function computePollenSnapshot(aqiCur, latitude, tempF, humidity, windMph, precipMm, weatherCode) {
    const readVal = (k) => (aqiCur && aqiCur[k] != null && Number.isFinite(Number(aqiCur[k])) ? Number(aqiCur[k]) : null);
    const alder = readVal("alder_pollen");
    const birch = readVal("birch_pollen");
    const grass = readVal("grass_pollen");
    const mugwort = readVal("mugwort_pollen");
    const olive = readVal("olive_pollen");
    const ragweed = readVal("ragweed_pollen");
    const grainsIdx = (g, mod, high, vHigh) => (g < 1 ? 0 : (g < mod ? 1 : (g < high ? 2 : (g < vHigh ? 3 : 4))));
    if ([alder, birch, grass, mugwort, olive, ragweed].some((v) => v !== null)) {
      const treeG = Math.max(0, alder || 0, birch || 0, olive || 0);
      const grassG = Math.max(0, grass || 0);
      const weedG = Math.max(0, mugwort || 0, ragweed || 0);
      const tIdx = grainsIdx(treeG, 15, 70, 220);
      const gIdx = grainsIdx(grassG, 10, 35, 100);
      const wIdx = grainsIdx(weedG, 10, 40, 120);
      const maxIdx = Math.max(tIdx, gIdx, wIdx);
      const peak = Math.max(treeG, grassG, weedG);
      const dom = peak < 1 ? "Minimal" : (treeG >= grassG && treeG >= weedG ? "Tree" : (grassG >= weedG ? "Grass" : "Weed"));
      return { levelIdx: Math.max(1, maxIdx), dominantType: dom, treeIndex: tIdx, grassIndex: gIdx, weedIndex: wIdx, peakGrains: peak, isMeasured: true };
    }
    const now = new Date();
    const startYear = new Date(now.getFullYear(), 0, 0);
    const rawDoy = Math.max(1, Math.min(366, Math.floor((now - startYear) / 86400000)));
    const adjDoy = latitude < -10 ? ((rawDoy + 182) % 365) + 1 : rawDoy;
    const subBoost = Math.abs(latitude) < 34 ? 0.55 : 0;
    const bell = (center, half) => {
      const d = Math.abs(adjDoy - center);
      return d >= half ? 0 : Math.pow(Math.cos((d / half) * (Math.PI / 2)), 1.4);
    };
    let mult = 0.65;
    if (tempF < 37) mult = 0.12;
    else if (precipMm >= 0.35 || isPrecipCode(weatherCode)) mult = 0.32;
    else if (tempF >= 56 && tempF <= 86 && humidity < 62 && windMph >= 7) mult = 1.25;
    else if (tempF >= 48 && tempF <= 90) mult = 1.0;
    const tScore = (bell(102, 58) * 3.1 + subBoost) * mult;
    const gScore = (bell(158, 56) * 2.9 + subBoost * 0.8) * mult;
    const wScore = (bell(244, 52) * 2.8 + subBoost * 0.6) * mult;
    const tIdx = Math.max(0, Math.min(4, Math.round(tScore)));
    const gIdx = Math.max(0, Math.min(4, Math.round(gScore)));
    const wIdx = Math.max(0, Math.min(4, Math.round(wScore)));
    const peakIdx = Math.max(tIdx, gIdx, wIdx);
    const dom = peakIdx === 0 ? "Minimal" : (tScore >= gScore && tScore >= wScore ? "Tree" : (gScore >= wScore ? "Grass" : "Weed"));
    return { levelIdx: Math.max(1, peakIdx), dominantType: dom, treeIndex: tIdx, grassIndex: gIdx, weedIndex: wIdx, peakGrains: null, isMeasured: false };
  }

  function computeMoonPhase(now = new Date()) {
    const synodicSec = 29.530588853 * 86400;
    const refNewSec = 947182440;
    const nowSec = now.getTime() / 1000;
    const elapsed = (((nowSec - refNewSec) % synodicSec) + synodicSec) % synodicSec;
    const frac = Math.max(0, Math.min(1, elapsed / synodicSec));
    const illuminationPercent = Math.round(((1 - Math.cos(2 * Math.PI * frac)) * 0.5) * 100);
    let phaseName = "Waning Crescent";
    let shortPhaseName = "Waning";
    if (frac < 0.03 || frac >= 0.97) { phaseName = "New Moon"; shortPhaseName = "New"; }
    else if (frac < 0.22) { phaseName = "Waxing Crescent"; shortPhaseName = "Waxing"; }
    else if (frac < 0.28) { phaseName = "First Quarter"; shortPhaseName = "1st Qtr"; }
    else if (frac < 0.47) { phaseName = "Waxing Gibbous"; shortPhaseName = "Waxing"; }
    else if (frac < 0.53) { phaseName = "Full Moon"; shortPhaseName = "Full"; }
    else if (frac < 0.72) { phaseName = "Waning Gibbous"; shortPhaseName = "Waning"; }
    else if (frac < 0.78) { phaseName = "Last Quarter"; shortPhaseName = "Last Qtr"; }
    return {
      phaseFraction: frac,
      illuminationPercent,
      phaseName,
      shortPhaseName,
      compactLabel: `${shortPhaseName} \u00B7 ${illuminationPercent}%`
    };
  }

  function renderMiniMoonSvg(moon, isLight) {
    const mr = 5.2;
    const mc = 6.5;
    const waxing = moon.phaseFraction <= 0.5;
    const k = Math.cos(moon.phaseFraction * 2 * Math.PI);
    const pts = [];
    for (let i = 0; i <= 18; i++) {
      const th = -Math.PI / 2 + (Math.PI * i) / 18;
      pts.push(`${(mc + Math.cos(th) * mr * (waxing ? 1 : -1)).toFixed(2)},${(mc + Math.sin(th) * mr).toFixed(2)}`);
    }
    for (let i = 18; i >= 0; i--) {
      const th = -Math.PI / 2 + (Math.PI * i) / 18;
      pts.push(`${(mc + Math.cos(th) * mr * k * (waxing ? 1 : -1)).toFixed(2)},${(mc + Math.sin(th) * mr).toFixed(2)}`);
    }
    const moonDark = isLight ? "#CBD5E1" : "#1E293B";
    const moonLit = isLight ? "#F59E0B" : "#F8FAFC";
    return `<svg viewBox="0 0 13 13" width="13" height="13" aria-hidden="true"><circle cx="${mc}" cy="${mc}" r="${mr}" fill="${moonDark}"/><polygon points="${pts.join(" ")}" fill="${moonLit}"/><circle cx="${mc}" cy="${mc}" r="${mr}" fill="none" stroke="var(--border)" stroke-width="1"/></svg>`;
  }

  function computeDaylightProgress(w, now = new Date()) {
    const parseMins = (iso) => {
      const t = String(iso || "").split("T")[1] || "";
      if (t.length < 5) return null;
      const h = parseInt(t.slice(0, 2), 10);
      const m = parseInt(t.slice(3, 5), 10);
      return (Number.isNaN(h) || Number.isNaN(m)) ? null : (Math.max(0, Math.min(23, h)) * 60 + Math.max(0, Math.min(59, m)));
    };
    const fmtSpan = (mins) => {
      const s = Math.max(0, Math.round(mins));
      const h = Math.floor(s / 60);
      const m = s % 60;
      return h > 0 ? `${h}h ${m}m` : `${m}m`;
    };
    const srMins = parseMins(w.sunriseIso) ?? 420;
    const ssMins = parseMins(w.sunsetIso) ?? 1050;
    const span = Math.max(1, ssMins - srMins);
    const durLabel = `${fmtSpan(span)} daylight`;
    let curMins = now.getHours() * 60 + now.getMinutes();
    if (w.timezoneId) {
      try {
        const parts = new Intl.DateTimeFormat("en-US", { timeZone: w.timezoneId, hour: "2-digit", minute: "2-digit", hour12: false }).formatToParts(now);
        const h = parseInt(parts.find((p) => p.type === "hour")?.value || "12", 10) % 24;
        const m = parseInt(parts.find((p) => p.type === "minute")?.value || "0", 10);
        curMins = h * 60 + m;
      } catch {}
    } else if (typeof w.utcOffsetSeconds === "number") {
      const shifted = new Date(now.getTime() + w.utcOffsetSeconds * 1000);
      curMins = shifted.getUTCHours() * 60 + shifted.getUTCMinutes();
    }
    if (curMins >= srMins && curMins <= ssMins) {
      return { fraction: Math.max(0, Math.min(1, (curMins - srMins) / span)), isDaytime: true, daylightDurationLabel: durLabel, statusLabel: `Sunset in ${fmtSpan(ssMins - curMins)}` };
    }
    if (curMins < srMins) {
      return { fraction: 0, isDaytime: false, daylightDurationLabel: durLabel, statusLabel: `Sunrise in ${fmtSpan(srMins - curMins)}` };
    }
    return { fraction: 1, isDaytime: false, daylightDurationLabel: durLabel, statusLabel: `Sunrise in ${fmtSpan((1440 - curMins) + srMins)}` };
  }

  function estimateSunriseSunsetMinutes(lat, lon, dayOfYear, utcOffsetSec) {
    const latRad = (Math.max(-66, Math.min(66, lat)) * Math.PI) / 180;
    const declDeg = -23.44 * Math.cos(((2 * Math.PI) / 365) * (dayOfYear + 10));
    const declRad = (declDeg * Math.PI) / 180;
    const tzMeridian = (utcOffsetSec / 3600) * 15;
    const solarNoonMins = 720 - 4 * (lon - tzMeridian);
    const cosOmega = Math.max(-0.98, Math.min(0.98, -Math.tan(latRad) * Math.tan(declRad)));
    const halfDayMins = ((Math.acos(cosOmega) * 180) / Math.PI) * 4;
    const sr = Math.max(60, Math.min(660, Math.round(solarNoonMins - halfDayMins)));
    const ss = Math.max(sr + 120, Math.min(1380, Math.round(solarNoonMins + halfDayMins)));
    return { srMins: sr, ssMins: ss };
  }

  function estimateSolarIrradianceWm2(lat, lon, dayOfYear, utcOffsetSec, localMins, cloudPct) {
    const latRad = (Math.max(-75, Math.min(75, lat)) * Math.PI) / 180;
    const declDeg = -23.44 * Math.cos(((2 * Math.PI) / 365) * (dayOfYear + 10));
    const declRad = (declDeg * Math.PI) / 180;
    const tzMeridian = (utcOffsetSec / 3600) * 15;
    const solarNoonMins = 720 - 4 * (lon - tzMeridian);
    const hourAngleRad = (((localMins - solarNoonMins) / 4) * Math.PI) / 180;
    const sinElev = Math.sin(latRad) * Math.sin(declRad) + Math.cos(latRad) * Math.cos(declRad) * Math.cos(hourAngleRad);
    if (sinElev <= 0.015) return 0;
    const clearSky = 1098 * sinElev * Math.exp(-0.059 / sinElev);
    const cf = Math.max(0, Math.min(100, Number(cloudPct) || 0)) / 100;
    const trans = Math.max(0.18, Math.min(1, 1 - 0.72 * Math.pow(cf, 3.2)));
    return Math.max(0, clearSky * trans);
  }

  function metSymbolToWmoCode(sym) {
    const base = String(sym || "").toLowerCase().split("_")[0];
    if (base.includes("thunder")) return 95;
    if (base === "clearsky") return 0;
    if (base === "fair") return 1;
    if (base === "partlycloudy") return 2;
    if (base === "cloudy") return 3;
    if (base === "fog") return 45;
    if (base.includes("sleet")) return 67;
    if (base === "heavysnow" || base === "heavysnowshowers") return 75;
    if (base === "lightsnow" || base === "lightsnowshowers") return 71;
    if (base.includes("snow")) return 73;
    if (base === "heavyrain") return 65;
    if (base === "heavyrainshowers") return 82;
    if (base === "lightrainshowers" || base === "rainshowers") return 80;
    if (base === "lightrain") return 61;
    if (base.includes("rain")) return 63;
    return 2;
  }

  function localDatePartsForOffset(epochMs, tzId, offsetSec) {
    if (tzId) {
      try {
        const parts = new Intl.DateTimeFormat("en-CA", {
          timeZone: tzId,
          year: "numeric",
          month: "2-digit",
          day: "2-digit",
          hour: "2-digit",
          hourCycle: "h23"
        }).formatToParts(new Date(epochMs));
        const y = Number(parts.find((p) => p.type === "year")?.value || 2026);
        const m = Number(parts.find((p) => p.type === "month")?.value || 1);
        const d = Number(parts.find((p) => p.type === "day")?.value || 1);
        const hr = Number(parts.find((p) => p.type === "hour")?.value || 0) % 24;
        const dateStr = `${String(y).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
        const doy = Math.max(1, Math.min(366, Math.floor((Date.UTC(y, m - 1, d) - Date.UTC(y, 0, 0)) / 86400000)));
        return { dateStr, hour: hr, doy };
      } catch {}
    }
    const shifted = new Date(epochMs + offsetSec * 1000);
    const y = shifted.getUTCFullYear();
    const m = shifted.getUTCMonth() + 1;
    const d = shifted.getUTCDate();
    const hr = shifted.getUTCHours();
    const dateStr = `${String(y).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
    const doy = Math.max(1, Math.min(366, Math.floor((Date.UTC(y, m - 1, d) - Date.UTC(y, 0, 0)) / 86400000)));
    return { dateStr, hour: hr, doy };
  }

  function parseMetNorwayBase(raw, safeLat, safeLon, tzIdHint, utcOffsetHint) {
    const ts = raw && raw.properties && Array.isArray(raw.properties.timeseries) ? raw.properties.timeseries : [];
    if (!ts.length) throw new Error("Empty MET Norway timeseries");

    const nowMs = Date.now();
    const estOffsetSec = typeof utcOffsetHint === "number"
      ? utcOffsetHint
      : Math.max(-12, Math.min(14, Math.round(safeLon / 15))) * 3600;
    const nowParts = localDatePartsForOffset(nowMs, tzIdHint, estOffsetSec);
    const { srMins, ssMins } = estimateSunriseSunsetMinutes(safeLat, safeLon, nowParts.doy, estOffsetSec);
    const sunriseIso = `${nowParts.dateStr}T${String(Math.floor(srMins / 60)).padStart(2, "0")}:${String(srMins % 60).padStart(2, "0")}`;
    const sunsetIso = `${nowParts.dateStr}T${String(Math.floor(ssMins / 60)).padStart(2, "0")}:${String(ssMins % 60).padStart(2, "0")}`;

    const points = [];
    for (const entry of ts) {
      const tMs = Date.parse(entry && entry.time);
      const det = entry && entry.data && entry.data.instant && entry.data.instant.details;
      if (!Number.isFinite(tMs) || !det) continue;
      const lp = localDatePartsForOffset(tMs, tzIdHint, estOffsetSec);
      const tempC = Number.isFinite(Number(det.air_temperature)) ? Number(det.air_temperature) : 15;
      const tempF = (tempC * 9) / 5 + 32;
      const feelsF = Number.isFinite(Number(det.apparent_air_temperature))
        ? (Number(det.apparent_air_temperature) * 9) / 5 + 32
        : tempF;
      const humidity = Math.max(0, Math.min(100, Math.round(Number(det.relative_humidity ?? 55))));
      const windMph = Math.max(0, Number(det.wind_speed ?? 0)) * 2.23694;
      const gustMph = Number.isFinite(Number(det.wind_speed_of_gust)) && Number(det.wind_speed_of_gust) > 0
        ? Math.max(windMph, Number(det.wind_speed_of_gust) * 2.23694)
        : windMph * 1.42;
      const windDeg = (((Math.round(Number(det.wind_from_direction ?? 0)) % 360) + 360) % 360);
      const cloudPct = Math.max(0, Math.min(100, Math.round(Number(det.cloud_area_fraction ?? 25))));
      const fogPct = Math.max(0, Math.min(100, Number(det.fog_area_fraction ?? 0) || 0));
      const uvClear = Math.max(0, Number(det.ultraviolet_index_clear_sky ?? 0) || 0);

      const n1 = entry.data.next_1_hours;
      const n6 = entry.data.next_6_hours;
      const n12 = entry.data.next_12_hours;
      const sym = (n1 && n1.summary && n1.summary.symbol_code)
        || (n6 && n6.summary && n6.summary.symbol_code)
        || (n12 && n12.summary && n12.summary.symbol_code)
        || "partlycloudy_day";
      const wmoCode = metSymbolToWmoCode(sym);
      const n1Det = (n1 && n1.details) || null;
      const n6Det = (n6 && n6.details) || null;
      let precipMm = 0;
      if (n1Det && n1Det.precipitation_amount != null) precipMm = Math.max(0, Number(n1Det.precipitation_amount) || 0);
      else if (n6Det && n6Det.precipitation_amount != null) precipMm = Math.max(0, (Number(n6Det.precipitation_amount) || 0) / 6);

      const expProb = (n1Det && n1Det.probability_of_precipitation != null)
        ? Number(n1Det.probability_of_precipitation)
        : ((n6Det && n6Det.probability_of_precipitation != null) ? Number(n6Det.probability_of_precipitation) : null);
      let precipProb = 0;
      if (expProb != null && Number.isFinite(expProb)) precipProb = Math.max(0, Math.min(100, Math.round(expProb)));
      else if (precipMm >= 2.5) precipProb = 90;
      else if (precipMm >= 0.8) precipProb = 75;
      else if (precipMm >= 0.15) precipProb = 55;
      else if (precipMm > 0.01 || isPrecipCode(wmoCode)) precipProb = 38;

      const min6hF = (n6Det && Number.isFinite(Number(n6Det.air_temperature_min))) ? (Number(n6Det.air_temperature_min) * 9) / 5 + 32 : null;
      const max6hF = (n6Det && Number.isFinite(Number(n6Det.air_temperature_max))) ? (Number(n6Det.air_temperature_max) * 9) / 5 + 32 : null;
      points.push({ tMs, ...lp, tempF, feelsF, humidity, windMph, gustMph, windDeg, cloudPct, fogPct, uvClear, precipMm, precipProb, wmoCode, min6hF, max6hF });
    }
    if (!points.length) throw new Error("No valid MET Norway points");

    let startIdx = points.findIndex((p) => p.tMs >= nowMs - 3500000);
    if (startIdx < 0) startIdx = 0;
    const cur = points[startIdx];

    const hourly = [];
    for (let i = startIdx; i < Math.min(startIdx + 18, points.length); i++) {
      const p = points[i];
      const iso = `${p.dateStr}T${String(p.hour).padStart(2, "0")}:00`;
      const solarWm2 = estimateSolarIrradianceWm2(safeLat, safeLon, p.doy, estOffsetSec, p.hour * 60 - 30, p.cloudPct);
      hourly.push({
        iso,
        timeLabel: i === startIdx ? "Now" : fmtHour(iso),
        tempF: p.tempF,
        weatherCode: p.wmoCode,
        condition: wmoShortLabel(p.wmoCode),
        precipProb: p.precipProb,
        precipitationMm: p.precipMm,
        cloudCover: p.cloudPct,
        solarWm2,
        isNow: i === startIdx,
        isPast: false
      });
    }

    const todayByHr = new Map();
    points.filter((p) => p.dateStr === nowParts.dateStr).forEach((p) => todayByHr.set(p.hour, p));
    const todayTimeline = [];
    let sunshineDurationSec = 0;
    for (let hr = 0; hr < 24; hr++) {
      const p = todayByHr.get(hr);
      const cloud = p ? p.cloudPct : cur.cloudPct;
      const code = p ? p.wmoCode : cur.wmoCode;
      const iso = `${nowParts.dateStr}T${String(hr).padStart(2, "0")}:00`;
      const solarWm2 = estimateSolarIrradianceWm2(safeLat, safeLon, nowParts.doy, estOffsetSec, hr * 60 - 30, cloud);
      if (solarWm2 >= 120) {
        sunshineDurationSec += 3600 * Math.max(0.15, Math.min(1, 1 - (cloud / 100) * 0.78));
      }
      todayTimeline.push({
        iso,
        timeLabel: hr === nowParts.hour ? "Now" : fmtHour(iso),
        tempF: p ? p.tempF : cur.tempF,
        weatherCode: code,
        condition: wmoShortLabel(code),
        precipProb: p ? p.precipProb : 0,
        precipitationMm: p ? p.precipMm : 0,
        cloudCover: cloud,
        solarWm2,
        isNow: hr === nowParts.hour,
        isPast: hr < nowParts.hour
      });
    }

    const todayPts = points.filter((p) => p.dateStr === nowParts.dateStr);
    const effToday = todayPts.length ? todayPts : [cur];
    const highF = Math.max(...effToday.map((p) => p.tempF), ...effToday.filter((p) => p.max6hF != null).map((p) => p.max6hF));
    const lowF = Math.min(...effToday.map((p) => p.tempF), ...effToday.filter((p) => p.min6hF != null).map((p) => p.min6hF));
    const uvIndex = Math.max(0, ...effToday.map((p) => p.uvClear * (1 - 0.65 * Math.pow(p.cloudPct / 100, 2))));
    const visibilityMeters = cur.fogPct >= 50 ? 1200 : (cur.fogPct >= 20 ? 4800 : (cur.precipMm >= 4 ? 6400 : (cur.precipMm >= 0.8 ? 11200 : 16093)));

    const futureMap = new Map();
    points.filter((p) => p.dateStr > nowParts.dateStr).forEach((p) => {
      if (!futureMap.has(p.dateStr)) futureMap.set(p.dateStr, []);
      futureMap.get(p.dateStr).push(p);
    });
    const daily = Array.from(futureMap.keys()).sort().slice(0, 6).map((dStr) => {
      const dPts = futureMap.get(dStr);
      const hi = Math.max(...dPts.map((p) => p.tempF), ...dPts.filter((p) => p.max6hF != null).map((p) => p.max6hF));
      const lo = Math.min(...dPts.map((p) => p.tempF), ...dPts.filter((p) => p.min6hF != null).map((p) => p.min6hF));
      const midPt = [...dPts].sort((a, b) => Math.abs(a.hour - 13) - Math.abs(b.hour - 13))[0] || dPts[0];
      const wetPts = dPts.filter((p) => isPrecipCode(p.wmoCode)).sort((a, b) => b.wmoCode - a.wmoCode);
      const domCode = wetPts.length ? wetPts[0].wmoCode : midPt.wmoCode;
      return {
        dayLabel: fmtDayName(dStr),
        weatherCode: domCode,
        lowF: lo,
        highF: hi,
        precipProb: Math.max(0, ...dPts.map((p) => p.precipProb))
      };
    });

    return {
      tempF: cur.tempF,
      feelsLikeF: cur.feelsF,
      humidity: cur.humidity,
      windMph: cur.windMph,
      windGustsMph: cur.gustMph,
      visibilityMeters,
      windDeg: cur.windDeg,
      windCard: cardinal(cur.windDeg),
      uvIndex,
      sunshineDurationSec,
      highF,
      lowF,
      sunriseIso,
      sunsetIso,
      sunrise: fmtClockTime(sunriseIso),
      sunset: fmtClockTime(sunsetIso),
      weatherCode: cur.wmoCode,
      conditionLabel: wmoLabel(cur.wmoCode),
      timezoneId: tzIdHint || "",
      utcOffsetSeconds: estOffsetSec,
      currentPrecipMm: cur.precipMm,
      cloudCoverPercent: cur.cloudPct,
      todayPrecipSumMm: todayTimeline.reduce((acc, h) => acc + h.precipitationMm, 0),
      todayPrecipProbMax: Math.max(cur.precipProb, ...todayTimeline.map((h) => h.precipProb)),
      todayTimeline,
      hourly,
      daily,
      latitude: safeLat
    };
  }

  function buildSolarOutlookSummary(w) {
    const timeline = (w.todayTimeline && w.todayTimeline.length) ? w.todayTimeline : (w.hourly || []);
    let peakItem = null;
    let peakW = 0;
    for (const it of timeline) {
      const sw = Number(it.solarWm2) || 0;
      if (sw > peakW) { peakW = sw; peakItem = it; }
    }
    peakW = Math.round(peakW);
    const sunHrs = Math.max(0, Math.min(24, (Number(w.sunshineDurationSec) || 0) / 3600));
    const rating = (peakW >= 550 || sunHrs >= 7.5) ? "Strong Solar" : ((peakW >= 260 || sunHrs >= 3.8) ? "Moderate Solar" : "Cloud-Limited Solar");
    const active = timeline.filter((it) => (Number(it.solarWm2) || 0) >= Math.max(140, peakW * 0.42));
    let winClause = "Low irradiance";
    if (active.length >= 2) winClause = `${fmtHour(active[0].iso)} to ${fmtHour(active[active.length - 1].iso)}`;
    else if (peakItem && peakW > 40) winClause = `Peak ${fmtHour(peakItem.iso)}`;
    const hrsClause = sunHrs > 0.05 ? `${sunHrs.toFixed(1)}h sun \u2022 ` : "";
    const peakClause = peakW > 0 ? `Peak ${peakW} W/m\u00B2 (${winClause})` : winClause;
    return { peakW, sunHrs, summary: `${rating} \u2022 ${hrsClause}${peakClause}` };
  }

  function isPrecipCode(code) {
    return (code >= 51 && code <= 67) || (code >= 71 && code <= 77) || (code >= 80 && code <= 86) || (code >= 95 && code <= 99);
  }

  function fmtPrecip(mm) {
    const safeMm = Math.max(0, Number(mm) || 0);
    if (state.settings.unit === "F") {
      const inches = safeMm / 25.4;
      if (safeMm < 0.05) return "0.00 in";
      if (inches < 0.01) return "<0.01 in";
      return `${inches.toFixed(2)} in`;
    }
    if (safeMm < 0.05) return "0.0 mm";
    if (safeMm < 0.1) return "<0.1 mm";
    return `${safeMm.toFixed(1)} mm`;
  }

  function fmtPrecipRate(mmPerHr) {
    return `${fmtPrecip(mmPerHr)}/h`;
  }

  function shortAxisHour(iso) {
    const part = (iso || "").split("T")[1] || "";
    const h = parseInt(part.slice(0, 2), 10);
    if (Number.isNaN(h)) return "--";
    if (state.settings.use24Hour) return String(h).padStart(2, "0");
    const h12 = h % 12 === 0 ? 12 : h % 12;
    return `${h12}${h >= 12 ? "p" : "a"}`;
  }

  function lonToTileX(lon, zoom) {
    const n = 1 << zoom;
    const wrapped = (((lon + 180) % 360) + 360) % 360;
    return (wrapped / 360) * n;
  }

  function latToTileY(lat, zoom) {
    const n = 1 << zoom;
    const clamped = Math.max(-85, Math.min(85, lat));
    const rad = (clamped * Math.PI) / 180;
    return ((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2) * n;
  }

  function lonToWorldPx(lon, displayZoom) {
    const world = 256 * Math.pow(2, displayZoom);
    const wrapped = (((lon + 180) % 360) + 360) % 360;
    return (wrapped / 360) * world;
  }

  function latToWorldPx(lat, displayZoom) {
    const world = 256 * Math.pow(2, displayZoom);
    const clamped = Math.max(-85, Math.min(85, lat));
    const rad = (clamped * Math.PI) / 180;
    return ((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) * 0.5) * world;
  }

  function worldPxToLon(wx, displayZoom) {
    const world = 256 * Math.pow(2, displayZoom);
    const norm = (((wx / world) % 1) + 1) % 1;
    return norm * 360 - 180;
  }

  function worldPxToLat(wy, displayZoom) {
    const world = 256 * Math.pow(2, displayZoom);
    const norm = Math.max(0.01, Math.min(0.99, wy / world));
    const n = Math.PI - 2 * Math.PI * norm;
    const sinhN = 0.5 * (Math.exp(n) - Math.exp(-n));
    const deg = (Math.atan(sinhN) * 180) / Math.PI;
    return Math.max(-84, Math.min(84, deg));
  }

  function wrapTileX(tx, zoom) {
    const n = 1 << zoom;
    return ((tx % n) + n) % n;
  }

  function clampTileY(ty, zoom) {
    const n = 1 << zoom;
    return Math.max(0, Math.min(n - 1, ty));
  }

  function windFlowVector(fromDeg) {
    const toDeg = (((Number(fromDeg) || 0) % 360) + 360 + 180) % 360;
    const rad = (toDeg * Math.PI) / 180;
    return { vx: Math.sin(rad), vy: -Math.cos(rad) };
  }

  function computeWillRainToday(w) {
    if (!w) return false;
    if (isPrecipCode(w.weatherCode)) return true;
    if ((w.currentPrecipMm || 0) >= 0.05 || (w.todayPrecipSumMm || 0) >= 0.10) return true;
    if ((w.todayPrecipProbMax || 0) >= 35) return true;
    if (Array.isArray(w.todayTimeline) && w.todayTimeline.some((h) => h.precipitationMm >= 0.05 || h.precipProb >= 30 || (!h.isPast && isPrecipCode(h.weatherCode)))) {
      return true;
    }
    return Array.isArray(w.hourly) && w.hourly.slice(0, 12).some((h) => (h.precipitationMm || 0) >= 0.05 || h.precipProb >= 35 || isPrecipCode(h.weatherCode));
  }

  function effectiveTodayPrecipMm(w) {
    const sumTimeline = (w.todayTimeline || []).reduce((acc, h) => acc + (Number(h.precipitationMm) || 0), 0);
    return Math.max(Number(w.todayPrecipSumMm) || 0, sumTimeline);
  }

  function maxTodayPrecipProb(w) {
    const tMax = Math.max(0, ...(w.todayTimeline || []).map((h) => Number(h.precipProb) || 0));
    const hMax = Math.max(0, ...(w.hourly || []).slice(0, 12).map((h) => Number(h.precipProb) || 0));
    return Math.max(Number(w.todayPrecipProbMax) || 0, tMax, hMax);
  }

  function buildPrecipitationWindowSummary(w) {
    const timeline = (w.todayTimeline && w.todayTimeline.length) ? w.todayTimeline : (w.hourly || []).slice(0, 18);
    const maxProb = maxTodayPrecipProb(w);
    if (!timeline.length) return `${w.conditionLabel} \u2022 ${maxProb}% precip chance`;

    let peakItem = timeline[0];
    for (const item of timeline) {
      if ((item.precipitationMm * 100 + item.precipProb) > (peakItem.precipitationMm * 100 + peakItem.precipProb)) {
        peakItem = item;
      }
    }
    const peakMm = peakItem ? (peakItem.precipitationMm || 0) : 0;
    const nowItem = timeline.find((h) => h.isNow);
    const rainingNow = (w.currentPrecipMm || 0) >= 0.05
      || isPrecipCode(w.weatherCode)
      || Boolean(nowItem && (nowItem.precipitationMm >= 0.05 || isPrecipCode(nowItem.weatherCode)));
    const upcomingWet = timeline.filter((h) => !h.isPast && (h.precipitationMm >= 0.05 || h.precipProb >= 30 || isPrecipCode(h.weatherCode)));

    if (rainingNow) {
      const peakClause = (peakItem && peakMm >= 0.05)
        ? `Peak ${fmtPrecipRate(peakMm)} around ${fmtHour(peakItem.iso)}`
        : `Up to ${maxProb}% chance today`;
      return `Active precipitation now \u2022 ${peakClause}`;
    }
    if (upcomingWet.length > 0) {
      const fH = fmtHour(upcomingWet[0].iso);
      const lH = fmtHour(upcomingWet[upcomingWet.length - 1].iso);
      const winText = fH === lH ? `Expected around ${fH}` : `Expected ${fH} to ${lH}`;
      const peakClause = peakMm >= 0.05 ? `Peak ${fmtPrecipRate(peakMm)}` : `${maxProb}% chance`;
      return `${winText} \u2022 ${peakClause}`;
    }
    const total = effectiveTodayPrecipMm(w);
    if (total >= 0.05) return `Earlier precipitation tapering off \u2022 ${fmtPrecip(total)} today`;
    if (maxProb <= 0) return "No precipitation expected today";
    return `Scattered rain chance (${maxProb}% peak)`;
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

    const forecastPromise = (Date.now() < openMeteoCooldownUntilMs)
      ? Promise.resolve(null)
      : fetchT(`https://api.open-meteo.com/v1/forecast?latitude=${latStr}&longitude=${lonStr}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,precipitation,cloud_cover&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cloud_cover,shortwave_radiation&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum,sunshine_duration&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=mm&timezone=auto&forecast_days=8`).then((r) => {
          if (r.status === 429) {
            openMeteoCooldownUntilMs = Date.now() + OPEN_METEO_COOLDOWN_MS;
            return null;
          }
          return r.ok ? r.json() : null;
        });
    // NWS alerts are US-only and need no API key. The /points endpoint is not used by the web dashboard.
    const alertsPromise = inUs
      ? fetchT(`https://api.weather.gov/alerts/active?point=${latStr},${lonStr}`).then((r) => (r.ok ? r.json() : null))
      : Promise.resolve(null);
    const aqiPromise = fetchT(`https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${latStr}&longitude=${lonStr}&current=us_aqi,pm2_5,pm10,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen&timezone=auto`).then((r) => (r.ok ? r.json() : null));

    const [forecastRes, alertRes, aqiRes] = await Promise.allSettled([forecastPromise, alertsPromise, aqiPromise]);
    const aqiPayload = (aqiRes.status === "fulfilled" && aqiRes.value) ? aqiRes.value : null;
    const aqiTzId = (aqiPayload && aqiPayload.timezone) ? String(aqiPayload.timezone) : "";
    const aqiUtcOffset = (aqiPayload && typeof aqiPayload.utc_offset_seconds === "number") ? aqiPayload.utc_offset_seconds : null;

    let base = null;
    if (forecastRes.status === "fulfilled" && forecastRes.value && forecastRes.value.current) {
      const data = forecastRes.value;
      const cur = data.current;
      const hr = data.hourly;
      const dy = data.daily;
      const hourPrefix = (cur.time || "").slice(0, 13);
      let startIdx = hr.time.findIndex((t) => t.startsWith(hourPrefix));
      if (startIdx < 0) startIdx = 0;

      const curCloudCover = Math.max(0, Math.min(100, Math.round(Number(cur.cloud_cover ?? 0))));
      const curPrecipMm = Math.max(0, Number(cur.precipitation ?? 0) || 0);
      const todayPrefix = (dy.time && dy.time[0] && dy.time[0].length >= 10) ? dy.time[0] : (cur.time || "").slice(0, 10);
      const todayTimeline = [];
      for (let i = 0; i < hr.time.length; i++) {
        const iso = hr.time[i];
        if (todayPrefix) {
          if (!iso.startsWith(todayPrefix)) {
            if (todayTimeline.length > 0) break;
            continue;
          }
        } else if (todayTimeline.length >= 24) {
          break;
        }
        todayTimeline.push({
          iso,
          timeLabel: i === startIdx ? "Now" : fmtHour(iso),
          tempF: hr.temperature_2m[i],
          weatherCode: hr.weather_code[i],
          condition: wmoShortLabel(hr.weather_code[i]),
          precipProb: hr.precipitation_probability ? (hr.precipitation_probability[i] || 0) : 0,
          precipitationMm: hr.precipitation ? Math.max(0, Number(hr.precipitation[i]) || 0) : 0,
          cloudCover: hr.cloud_cover ? Math.max(0, Math.min(100, Math.round(Number(hr.cloud_cover[i]) || 0))) : curCloudCover,
          solarWm2: hr.shortwave_radiation ? Math.max(0, Number(hr.shortwave_radiation[i]) || 0) : 0,
          isNow: i === startIdx,
          isPast: i < startIdx
        });
      }

      const hourly = [];
      for (let i = startIdx; i < Math.min(startIdx + 18, hr.time.length); i++) {
        hourly.push({
          iso: hr.time[i],
          timeLabel: i === startIdx ? "Now" : fmtHour(hr.time[i]),
          tempF: hr.temperature_2m[i],
          weatherCode: hr.weather_code[i],
          condition: wmoShortLabel(hr.weather_code[i]),
          precipProb: hr.precipitation_probability[i] || 0,
          precipitationMm: hr.precipitation ? Math.max(0, Number(hr.precipitation[i]) || 0) : 0,
          cloudCover: hr.cloud_cover ? Math.max(0, Math.min(100, Math.round(Number(hr.cloud_cover[i]) || 0))) : curCloudCover,
          solarWm2: hr.shortwave_radiation ? Math.max(0, Number(hr.shortwave_radiation[i]) || 0) : 0,
          isNow: i === startIdx,
          isPast: false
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

      base = {
        tempF: cur.temperature_2m,
        feelsLikeF: cur.apparent_temperature,
        humidity: cur.relative_humidity_2m,
        windMph: cur.wind_speed_10m,
        windGustsMph: Math.max(cur.wind_speed_10m, Number(cur.wind_gusts_10m ?? cur.wind_speed_10m) || 0),
        visibilityMeters: Math.max(0, Number(cur.visibility ?? 16093) || 0),
        windDeg: (((Number(cur.wind_direction_10m) || 0) % 360) + 360) % 360,
        windCard: cardinal(cur.wind_direction_10m || 0),
        uvIndex: dy.uv_index_max ? dy.uv_index_max[0] : 0,
        sunshineDurationSec: dy.sunshine_duration ? Math.max(0, Number(dy.sunshine_duration[0]) || 0) : 0,
        highF: dy.temperature_2m_max[0],
        lowF: dy.temperature_2m_min[0],
        sunriseIso: dy.sunrise ? dy.sunrise[0] : "",
        sunsetIso: dy.sunset ? dy.sunset[0] : "",
        sunrise: dy.sunrise ? fmtClockTime(dy.sunrise[0]) : "--",
        sunset: dy.sunset ? fmtClockTime(dy.sunset[0]) : "--",
        weatherCode: cur.weather_code,
        conditionLabel: wmoLabel(cur.weather_code),
        timezoneId: data.timezone || aqiTzId,
        utcOffsetSeconds: typeof data.utc_offset_seconds === "number" ? data.utc_offset_seconds : aqiUtcOffset,
        currentPrecipMm: curPrecipMm,
        cloudCoverPercent: curCloudCover,
        todayPrecipSumMm: dy.precipitation_sum ? Math.max(0, Number(dy.precipitation_sum[0]) || 0) : 0,
        todayPrecipProbMax: dy.precipitation_probability_max ? (Number(dy.precipitation_probability_max[0]) || 0) : 0,
        todayTimeline,
        hourly,
        daily,
        latitude: safeLat
      };
    } else {
      const metResp = await fetchT(`https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=${latStr}&lon=${lonStr}`);
      if (!metResp.ok) throw new Error("Forecast unavailable");
      const metJson = await metResp.json();
      base = parseMetNorwayBase(metJson, safeLat, safeLon, aqiTzId, aqiUtcOffset);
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

    const tempF = base.tempF;
    const windMph = base.windMph;
    const aqiCurObj = (aqiPayload && aqiPayload.current) ? aqiPayload.current : null;
    const pollen = computePollenSnapshot(aqiCurObj, safeLat, tempF, base.humidity, windMph, base.currentPrecipMm, base.weatherCode);
    if (base.weatherCode >= 95) {
      hazards.push({ event: "Thunderstorm Risk", severity: "severe", severityLabel: "Severe", headline: "Active thunderstorm conditions", description: "Forecast indicates storm or hail activity.", instruction: "Stay indoors until storms pass.", source: "Forecast Telemetry" });
    } else if ([66, 67, 75, 85, 86].includes(base.weatherCode)) {
      hazards.push({ event: "Winter Weather Risk", severity: "advisory", severityLabel: "Moderate", headline: wmoLabel(base.weatherCode), description: "Snow or freezing rain may cause slick roads.", instruction: "Use caution while traveling.", source: "Forecast Telemetry" });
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
      ...base,
      updatedMs: Date.now(),
      hazards,
      airQuality,
      pollen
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
        return { error: "Browsers block https:// pages from calling plain http:// LAN IPs (only http://127.0.0.1 on the same machine is exempt). For a Raspberry Pi or remote LAN proxy, use https://<hostname>.local:8676 with a trusted local CA, or open the dashboard over HTTP from hallstat_server.py.", sourceLabel: base, mode: "proxy" };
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
    setCitiesDrawerOpen(false);
    if (locId === state.selectedId) {
      openHazardsModal();
      return;
    }
    if (mapZoomIdleTimer) { clearTimeout(mapZoomIdleTimer); mapZoomIdleTimer = 0; }
    state.selectedId = locId;
    lastResolvedMapState = null;
    const keepZoom = state.settings.leaveMapZoomedIn !== false;
    mapViewport = {
      locationId: locId,
      lat: null,
      lon: null,
      zoom: keepZoom ? Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM)) : DEFAULT_MAP_ZOOM
    };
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
      lastResolvedMapState = null;
      const keepZoom = state.settings.leaveMapZoomedIn !== false;
      mapViewport = {
        locationId: "current",
        lat: null,
        lon: null,
        zoom: keepZoom ? Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM)) : DEFAULT_MAP_ZOOM
      };
      renderLocations();
      renderCenterWeather();
    }, ms);
  }

  function renderClock() {
    const now = new Date();
    const w = activeWeatherSnapshot();
    const tzId = w && w.timezoneId ? String(w.timezoneId) : "";
    let t = "";
    let d = "";
    if (tzId) {
      try {
        t = now.toLocaleTimeString("en-US", {
          timeZone: tzId,
          hour: state.settings.use24Hour ? "2-digit" : "numeric",
          minute: "2-digit",
          hour12: !state.settings.use24Hour
        });
        d = now.toLocaleDateString("en-US", {
          timeZone: tzId,
          weekday: "short",
          month: "short",
          day: "numeric"
        });
      } catch {
        t = "";
        d = "";
      }
    }
    if (!t) {
      const offsetSec = (w && Number.isFinite(Number(w.utcOffsetSeconds))) ? Number(w.utcOffsetSeconds) : null;
      if (offsetSec !== null) {
        const shifted = new Date(now.getTime() + offsetSec * 1000);
        t = shifted.toLocaleTimeString("en-US", {
          timeZone: "UTC",
          hour: state.settings.use24Hour ? "2-digit" : "numeric",
          minute: "2-digit",
          hour12: !state.settings.use24Hour
        });
        d = shifted.toLocaleDateString("en-US", {
          timeZone: "UTC",
          weekday: "short",
          month: "short",
          day: "numeric"
        });
      } else {
        t = now.toLocaleTimeString("en-US", {
          hour: state.settings.use24Hour ? "2-digit" : "numeric",
          minute: "2-digit",
          hour12: !state.settings.use24Hour
        });
        d = now.toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" });
      }
    }
    document.getElementById("clockTime").textContent = t;
    document.getElementById("clockDate").textContent = d;
    document.getElementById("fsClockTime").textContent = t;
    document.getElementById("fsClockDate").textContent = d;
    updateLiveWeatherTimeNotes();
  }

  const systemDarkQuery = typeof window.matchMedia === "function"
    ? window.matchMedia("(prefers-color-scheme: dark)")
    : null;

  function activeWeatherSnapshot() {
    const slot = state.settings.locations.find((l) => l.id === state.selectedId) || state.settings.locations[0];
    return slot ? (state.weatherById[slot.id] || state.weatherById.current || null) : null;
  }

  function resolveFeelsLikeMood(w, now = new Date()) {
    if (!w) return { mood: "cloudy-gray", isDark: false, isHot: false };
    const isDaytime = (w.sunriseIso && w.sunsetIso) ? computeDaylightProgress(w, now).isDaytime : true;
    const code = Number(w.weatherCode) || 0;
    const cloud = Number(w.cloudCoverPercent) || 0;
    const isHot = Number(w.feelsLikeF ?? 74) >= 84;
    if (code >= 95 && code <= 99) return { mood: "stormy-dusk", isDark: true, isHot: false };
    if ((code >= 71 && code <= 77) || (code >= 85 && code <= 86)) return { mood: "snowy-frost", isDark: false, isHot: false };
    if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return { mood: "rainy-slate", isDark: true, isHot: false };
    if (!isDaytime) {
      return (code === 3 || code === 45 || code === 48 || cloud >= 65)
        ? { mood: "night-cloudy", isDark: true, isHot: false }
        : { mood: "night-clear", isDark: true, isHot: false };
    }
    if (code === 3 || code === 45 || code === 48) return { mood: "cloudy-gray", isDark: false, isHot: false };
    if (code === 2) {
      if (cloud >= 62) return { mood: "cloudy-gray", isDark: false, isHot: false };
      if (cloud <= 28) return { mood: "sunny-warm", isDark: false, isHot };
      return { mood: "partly-sunny", isDark: false, isHot: false };
    }
    return { mood: "sunny-warm", isDark: false, isHot };
  }

  function effectiveTheme(mode) {
    if (mode === "system") {
      return (systemDarkQuery && !systemDarkQuery.matches) ? "light" : "dark";
    }
    return (mode === "black" || mode === "light" || mode === "feels-like" || mode === "dark") ? mode : "dark";
  }

  function isEffectiveDarkAppearance() {
    const eff = effectiveTheme(state.settings.theme);
    if (eff === "feels-like") {
      return resolveFeelsLikeMood(activeWeatherSnapshot()).isDark;
    }
    return eff !== "light";
  }

  function syncFeelsLikeThemeDom(w = activeWeatherSnapshot()) {
    const eff = effectiveTheme(state.settings.theme);
    if (eff === "feels-like") {
      const info = resolveFeelsLikeMood(w);
      document.documentElement.setAttribute("data-feels-mood", info.mood);
      document.documentElement.setAttribute("data-feels-dark", String(info.isDark));
      document.documentElement.setAttribute("data-feels-hot", String(info.isHot));
    } else {
      document.documentElement.removeAttribute("data-feels-mood");
      document.documentElement.removeAttribute("data-feels-dark");
      document.documentElement.removeAttribute("data-feels-hot");
    }
  }

  function applyDisplayState() {
    const effTheme = effectiveTheme(state.settings.theme);
    document.documentElement.setAttribute("data-theme", effTheme);
    syncFeelsLikeThemeDom();
    document.documentElement.setAttribute("data-layout", state.settings.layout);
    document.documentElement.setAttribute("data-fullscreen", String(Boolean(state.settings.fullScreen)));
    document.documentElement.setAttribute("data-font", normalizeFontFamily(state.settings.fontFamily));
    const scale = currentScale();
    document.documentElement.style.setProperty("--fs", String(scale));
    const themeBtnEl = document.getElementById("btnTheme");
    const themeLabelMap = { dark: "Dark Obsidian", black: "Pure Black OLED", light: "Warm Linen Light", "feels-like": "Feels Like" };
    const nextThemeMap = { dark: "Pure Black OLED", black: "Warm Linen Light", light: "Feels Like", "feels-like": "Dark Obsidian" };
    if (themeBtnEl) {
      themeBtnEl.innerHTML = effTheme === "black"
        ? SVG.oledBlack
        : (effTheme === "dark" ? SVG.moon : (effTheme === "light" ? SVG.themeSun : SVG.themeFeels));
      themeBtnEl.title = `Theme: ${themeLabelMap[effTheme] || "Dark Obsidian"} (Click for ${nextThemeMap[effTheme] || "Pure Black OLED"})`;
    }
    const drwThemeEl = document.getElementById("drwTheme");
    if (drwThemeEl) {
      drwThemeEl.textContent = `Theme (${themeLabelMap[effTheme] || "Dark"})`;
    }
    const aboutFeedEl = document.getElementById("aboutFeedStatus");
    if (aboutFeedEl) {
      aboutFeedEl.textContent = state.settings.feed === "noaa" ? "NOAA / NWS" : "Open-Meteo";
    }
    const aboutCitiesEl = document.getElementById("aboutCitiesCount");
    if (aboutCitiesEl) {
      aboutCitiesEl.textContent = `${(state.settings.locations || []).length} Saved Cities`;
    }
    const aboutPwEl = document.getElementById("aboutPwMode");
    if (aboutPwEl) {
      const pwM = (state.settings.powerwall && state.settings.powerwall.mode) || "demo";
      aboutPwEl.textContent = `Powerwall: ${pwM === "gateway" ? "LAN LIVE" : (pwM === "proxy" ? "PROXY" : "DEMO")}`;
    }
    document.getElementById("btnUnit").textContent = `°${state.settings.unit}`;
    document.getElementById("drawerTrigger").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("fsRefreshBtn").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("embeddedClockRow").classList.toggle("hidden", !state.settings.fullScreen);
    document.getElementById("btnPowerwallSetup").classList.toggle("hidden", Boolean(state.settings.fullScreen));
    if (!state.settings.fullScreen) setDrawerOpen(false);
    renderClock();
    if (lastRenderedMapArgs) {
      refreshAndDrawPrecipitationMap(lastRenderedMapArgs.slot, lastRenderedMapArgs.w, false);
    }
  }

  if (systemDarkQuery && typeof systemDarkQuery.addEventListener === "function") {
    systemDarkQuery.addEventListener("change", () => {
      if (state.settings.theme === "system") applyDisplayState();
    });
  }

  function setDrawerOpen(open) {
    if (open) setCitiesDrawerOpen(false);
    document.getElementById("drawerBackdrop").classList.toggle("hidden", !open);
    document.getElementById("controlDrawer").classList.toggle("hidden", !open);
    if (state.settings.fullScreen) {
      document.getElementById("drawerTrigger").classList.toggle("hidden", open);
      document.getElementById("fsRefreshBtn").classList.toggle("hidden", open);
    }
  }

  function setCitiesDrawerOpen(open) {
    if (open) {
      document.getElementById("drawerBackdrop").classList.add("hidden");
      document.getElementById("controlDrawer").classList.add("hidden");
      if (state.settings.fullScreen) {
        document.getElementById("drawerTrigger").classList.remove("hidden");
        document.getElementById("fsRefreshBtn").classList.remove("hidden");
      }
    }
    const drawer = document.getElementById("citiesDrawer");
    const backdrop = document.getElementById("citiesDrawerBackdrop");
    if (drawer) drawer.classList.toggle("open", Boolean(open));
    if (backdrop) backdrop.classList.toggle("hidden", !open);
  }

  function renderLocations() {
    const list = document.getElementById("locationsList");
    list.innerHTML = "";
    list.classList.toggle("is-scrollable", state.settings.locations.length > 5);
    let anyCityHazard = false;
    state.settings.locations.forEach((slot, idx) => {
      const w = state.weatherById[slot.id];
      const hasHaz = w && Array.isArray(w.hazards) && w.hazards.length > 0;
      if (hasHaz) anyCityHazard = true;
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
    const tabDot = document.getElementById("citiesTabHazardDot");
    if (tabDot) tabDot.classList.toggle("hidden", !anyCityHazard);
  }

  function renderCenterWeather() {
    const slot = state.settings.locations.find((l) => l.id === state.selectedId) || state.settings.locations[0];
    const w = state.weatherById[slot.id] || state.weatherById.current;
    document.getElementById("heroCity").textContent = slot.name;
    if (!w) return;
    syncFeelsLikeThemeDom(w);
    const isLightTheme = !isEffectiveDarkAppearance();

    const hazBadge = document.getElementById("heroHazardBadge");
    if (w.hazards && w.hazards.length > 0) {
      hazBadge.classList.remove("hidden");
      hazBadge.classList.toggle("severe", w.hazards.some((h) => h.severity === "severe"));
      hazBadge.textContent = `${w.hazards.length} ${w.hazards.length === 1 ? "Hazard" : "Hazards"}`;
    } else {
      hazBadge.classList.add("hidden");
    }

    const locSub = slot.isCurrent
      ? ((w.airQuality && state.settings.metrics.pollen !== false && w.pollen) ? "Current" : "Current Location")
      : slot.region;
    document.getElementById("heroSubtitle").textContent = `${locSub} | H:${fmtTemp(w.highF)} L:${fmtTemp(w.lowF)}`;
    const aqiBadge = document.getElementById("heroAqiBadge");
    if (w.airQuality) {
      const meta = aqiMeta(w.airQuality.usAqi, isLightTheme);
      aqiBadge.classList.remove("hidden");
      aqiBadge.textContent = `AQI ${w.airQuality.usAqi}`;
      aqiBadge.style.color = meta.color;
      aqiBadge.style.borderColor = `${meta.color}88`;
      aqiBadge.style.background = `${meta.color}22`;
    } else {
      aqiBadge.classList.add("hidden");
    }
    const pollenBadge = document.getElementById("heroPollenBadge");
    if (pollenBadge) {
      if (state.settings.metrics.pollen !== false && w.pollen) {
        const pMeta = pollenLevelMeta(w.pollen.levelIdx, isLightTheme);
        pollenBadge.classList.remove("hidden");
        pollenBadge.textContent = `Pollen ${pMeta.short}`;
        pollenBadge.style.color = pMeta.color;
        pollenBadge.style.borderColor = `${pMeta.color}88`;
        pollenBadge.style.background = `${pMeta.color}22`;
      } else {
        pollenBadge.classList.add("hidden");
      }
    }
    document.getElementById("heroIcon").innerHTML = wmoIcon(w.weatherCode, 38);
    document.getElementById("heroTemp").textContent = fmtTemp(w.tempF);
    document.getElementById("heroCondition").textContent = w.conditionLabel;

    const m = state.settings.metrics;
    const srVal = w.sunriseIso ? fmtClockTime(w.sunriseIso) : w.sunrise;
    const ssVal = w.sunsetIso ? fmtClockTime(w.sunsetIso) : w.sunset;
    const moonInfo = computeMoonPhase(new Date());
    const moonSvgHtml = renderMiniMoonSvg(moonInfo, isLightTheme);
    const renderMetricHtml = ([label, val, iconHtml]) => iconHtml
      ? `<div class="metric-item metric-moon">${iconHtml}<div class="metric-moon-stack"><span class="m-label">${escapeHtml(label)}</span><span class="m-val">${escapeHtml(val)}</span></div></div>`
      : `<div class="metric-item"><span class="m-label">${escapeHtml(label)}</span><span class="m-val">${escapeHtml(val)}</span></div>`;

    const strip = document.getElementById("metricsStrip");
    if (state.settings.layout === "portrait") {
      const cols = [];
      const c1 = [];
      if (m.sunrise) c1.push(["Sunrise", srVal]);
      if (m.sunset) c1.push(["Sunset", ssVal]);
      if (m.uv) c1.push(["UV", String(Math.round(w.uvIndex))]);
      if (c1.length) cols.push(c1);
      const c2 = [];
      if (m.feels) c2.push(["Feels", fmtTemp(w.feelsLikeF)]);
      if (m.humidity) c2.push(["Humid", `${Math.round(w.humidity)}%`]);
      if (m.visibility !== false) c2.push(["Visib", fmtVisibility(w.visibilityMeters ?? 16093)]);
      if (c2.length) cols.push(c2);
      const c3 = [];
      if (m.wind) c3.push(["Wind", `${fmtWind(w.windMph)} ${w.windCard}`]);
      if (m.gusts !== false) c3.push(["Gusts", fmtWind(w.windGustsMph ?? w.windMph)]);
      if (m.moonPhase !== false) c3.push(["Moon", moonInfo.compactLabel, moonSvgHtml]);
      if (c3.length) cols.push(c3);
      strip.classList.toggle("hidden", cols.length === 0);
      strip.innerHTML = cols.map((col) => `<div class="metric-col">${col.map(renderMetricHtml).join("")}</div>`).join("");
    } else {
      const metricItems = [];
      if (m.sunrise) metricItems.push(["Sunrise", srVal]);
      if (m.feels) metricItems.push(["Feels", fmtTemp(w.feelsLikeF)]);
      if (m.wind) metricItems.push(["Wind", `${fmtWind(w.windMph)} ${w.windCard}`]);
      if (m.gusts !== false) metricItems.push(["Gusts", fmtWind(w.windGustsMph ?? w.windMph)]);
      if (m.humidity) metricItems.push(["Humid", `${Math.round(w.humidity)}%`]);
      if (m.visibility !== false) metricItems.push(["Visib", fmtVisibility(w.visibilityMeters ?? 16093)]);
      if (m.uv) metricItems.push(["UV", String(Math.round(w.uvIndex))]);
      if (m.sunset) metricItems.push(["Sunset", ssVal]);
      if (m.moonPhase !== false) metricItems.push(["Moon", moonInfo.compactLabel, moonSvgHtml]);
      strip.classList.toggle("hidden", metricItems.length === 0);
      strip.innerHTML = metricItems.map(renderMetricHtml).join("");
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

    renderSolarAndAstronomyCards(w, srVal, ssVal);

    const raining = computeWillRainToday(w);
    const showMap = state.settings.showPrecipitationMap !== false;
    const showSideColumn = raining || showMap;
    const wsEl = document.getElementById("weatherWorkspace");
    const rainColEl = document.getElementById("rainColumn");
    const timelineCardEl = document.getElementById("rainTimelineCard");
    const mapCardEl = document.getElementById("rainMapCard");
    if (wsEl) wsEl.setAttribute("data-raining", String(showSideColumn));
    if (rainColEl) rainColEl.classList.toggle("hidden", !showSideColumn);
    if (timelineCardEl) timelineCardEl.classList.toggle("hidden", !showSideColumn);
    if (mapCardEl) mapCardEl.classList.toggle("hidden", !showSideColumn);

    if (showSideColumn) {
      renderPrecipitationTimeline(w);
    }

    if (showMap) {
      if (mapViewport.locationId !== slot.id) {
        const keepZoom = state.settings.leaveMapZoomedIn !== false;
        mapViewport = {
          locationId: slot.id,
          lat: null,
          lon: null,
          zoom: keepZoom ? Math.max(4, Math.min(10, Number(mapViewport.zoom) || Number(state.settings.savedMapZoom) || DEFAULT_MAP_ZOOM)) : DEFAULT_MAP_ZOOM
        };
      }
      lastRenderedMapArgs = { slot, w };
      syncMapOverlayControlsUi(w);
      refreshAndDrawPrecipitationMap(slot, w, false);
    } else {
      lastRenderedMapArgs = null;
      lastResolvedMapState = null;
      stopWindAnimationLoop();
      stopRadarLoopTimer();
    }

    updateLiveWeatherTimeNotes();
  }

  function parseIsoMinutesOfDay(iso) {
    const str = String(iso || "");
    const tIdx = str.indexOf("T");
    const tPart = tIdx >= 0 ? str.slice(tIdx + 1) : "";
    if (tPart.length < 5) return null;
    const hh = Number(tPart.slice(0, 2));
    const mm = Number(tPart.slice(3, 5));
    if (!Number.isFinite(hh) || !Number.isFinite(mm)) return null;
    return Math.max(0, Math.min(23, hh)) * 60 + Math.max(0, Math.min(59, mm));
  }

  function renderSolarAndAstronomyCards(w, srVal, ssVal) {
    const section = document.getElementById("solarOutlookSection");
    const sectionLbl = document.getElementById("solarSectionLabel");
    const card = document.getElementById("solarOutlookCard");
    if (!section || !card) return;
    const showSolar = state.settings.metrics.solarOutlook !== false;
    const showDaylightArc = state.settings.metrics.sunMoon !== false;
    if (!showSolar && !showDaylightArc) {
      section.classList.add("hidden");
      card.innerHTML = "";
      return;
    }
    section.classList.remove("hidden");
    if (sectionLbl) sectionLbl.textContent = showSolar ? "SOLAR OUTLOOK" : "DAYLIGHT ARC";

    const { peakW, sunHrs, summary } = buildSolarOutlookSummary(w);
    const daylight = computeDaylightProgress(w, new Date());
    const srMins = parseIsoMinutesOfDay(w.sunriseIso) ?? 420;
    const ssMins = Math.max(srMins + 60, parseIsoMinutesOfDay(w.sunsetIso) ?? 1050);
    const spanMins = Math.max(60, ssMins - srMins);

    const rawTimeline = (w.todayTimeline && w.todayTimeline.length) ? w.todayTimeline : (w.hourly || []).slice(0, 18);
    let effectiveTimeline = rawTimeline;
    if (!rawTimeline.some((it) => (Number(it.solarWm2) || 0) > 1)) {
      const offSec = typeof w.utcOffsetSeconds === "number" ? w.utcOffsetSeconds : (-new Date().getTimezoneOffset() * 60);
      const lp = localDatePartsForOffset(Date.now(), w.timezoneId || "", offSec);
      const estLon = (offSec / 3600) * 15;
      const lat = typeof w.latitude === "number" ? w.latitude : 37.77;
      const cloud = Number(w.cloudCoverPercent) || 25;
      effectiveTimeline = Array.from({ length: 24 }, (_, hr) => ({
        iso: `${lp.dateStr}T${String(hr).padStart(2, "0")}:00`,
        solarWm2: estimateSolarIrradianceWm2(lat, estLon, lp.doy, offSec, hr * 60 - 30, cloud),
        isNow: hr === lp.hour,
        isPast: hr < lp.hour
      }));
    }
    const effectivePeakW = Math.max(peakW, Math.round(Math.max(0, ...effectiveTimeline.map((it) => Number(it.solarWm2) || 0))));
    const effectiveSunHrs = sunHrs > 0.05
      ? sunHrs
      : effectiveTimeline.filter((it) => (Number(it.solarWm2) || 0) >= 110).length * Math.max(0.2, Math.min(1, 1 - ((Number(w.cloudCoverPercent) || 0) / 100) * 0.72));

    const headerSubtitle = (showSolar && showDaylightArc)
      ? `${effectiveSunHrs.toFixed(1)}h sun \u00B7 ${daylight.daylightDurationLabel.replace(" daylight", "")}`
      : (showSolar ? summary : daylight.daylightDurationLabel);
    const badgeHtml = showSolar
      ? `<span class="astro-pill">${escapeHtml(effectivePeakW > 0 ? `${effectivePeakW} W/m\u00B2` : `${effectiveSunHrs.toFixed(1)}h sun`)}</span>`
      : "";

    const W = 250;
    const H = 50;
    const horY = H * 0.89;
    const lX = 8;
    const rX = W - 8;
    const spanX = rX - lX;
    const arcPeakH = H * 0.76;
    const sunU = Math.max(0, Math.min(1, daylight.fraction));
    const svgParts = [
      `<line x1="0" y1="${horY.toFixed(1)}" x2="${W}" y2="${horY.toFixed(1)}" stroke="var(--border)" stroke-width="1.1" stroke-dasharray="4 3"/>`
    ];

    if (showSolar) {
      const scaleMax = Math.max(420, effectivePeakW * 1.12);
      const slotPx = spanX * (60 / spanMins);
      const barW = Math.max(3.5, Math.min(13, slotPx * 0.60));
      const maxBarPool = showDaylightArc ? arcPeakH * 0.78 : H * 0.78;

      effectiveTimeline.forEach((it, idx) => {
        const parsedMins = parseIsoMinutesOfDay(it.iso);
        const midMins = parsedMins !== null ? (parsedMins - 30) : (idx * 60 + 30);
        if (midMins < srMins - 25 || midMins > ssMins + 25) return;

        const u = Math.max(0.045, Math.min(0.955, (midMins - srMins) / spanMins));
        const cx = lX + spanX * u;
        const sw = Number(it.solarWm2) || 0;
        const rawBarH = Math.max(0, Math.min(1, sw / scaleMax)) * maxBarPool;
        let barH = 1.4;
        if (sw >= 8) {
          if (showDaylightArc) {
            const archCeiling = Math.max(2.6, Math.sin(u * Math.PI) * arcPeakH - 2.6);
            barH = Math.min(Math.max(2.8, rawBarH), archCeiling);
          } else {
            barH = Math.max(2.8, rawBarH);
          }
        }
        const isPastBar = daylight.isDaytime ? (u < sunU - 0.03) : (sunU >= 0.99 ? true : Boolean(it.isPast));
        const fill = sw >= 8
          ? ` fill="var(--solar)" fill-opacity="${isPastBar ? "0.54" : "0.92"}"`
          : ` fill="var(--border)" fill-opacity="0.38"`;
        svgParts.push(`<rect x="${(cx - barW * 0.5).toFixed(1)}" y="${(horY - barH).toFixed(1)}" width="${barW.toFixed(1)}" height="${barH.toFixed(1)}" rx="2.2"${fill}/>`);
        if (!showDaylightArc && it.isNow) {
          svgParts.push(`<line x1="${cx.toFixed(1)}" y1="${(H * 0.08).toFixed(1)}" x2="${cx.toFixed(1)}" y2="${horY.toFixed(1)}" stroke="var(--accent)" stroke-width="1.7"/>`);
        }
      });
    }

    const orbCol = (!showDaylightArc || daylight.isDaytime) ? "var(--solar)" : "var(--house)";
    if (showDaylightArc) {
      let fullPts = `M ${lX} ${horY.toFixed(1)}`;
      for (let s = 1; s <= 32; s++) {
        const u = s / 32;
        fullPts += ` L ${(lX + spanX * u).toFixed(1)} ${(horY - Math.sin(u * Math.PI) * arcPeakH).toFixed(1)}`;
      }
      svgParts.push(`<path d="${fullPts}" fill="none" stroke="var(--border)" stroke-opacity="0.65" stroke-width="1.7" stroke-linecap="round"/>`);

      if (sunU > 0.005) {
        let lp = `M ${lX} ${horY.toFixed(1)}`;
        for (let s = 1; s <= 26; s++) {
          const u = (s / 26) * sunU;
          lp += ` L ${(lX + spanX * u).toFixed(1)} ${(horY - Math.sin(u * Math.PI) * arcPeakH).toFixed(1)}`;
        }
        svgParts.push(`<path d="${lp}" fill="none" stroke="var(--solar)" stroke-width="2.4" stroke-linecap="round"/>`);
      }

      const sunX = lX + spanX * sunU;
      const sunY = horY - Math.sin(sunU * Math.PI) * arcPeakH;
      if (daylight.isDaytime && horY - sunY > 5) {
        svgParts.push(`<line x1="${sunX.toFixed(1)}" y1="${(sunY + 3.5).toFixed(1)}" x2="${sunX.toFixed(1)}" y2="${horY.toFixed(1)}" stroke="var(--accent)" stroke-opacity="0.68" stroke-width="1.3" stroke-dasharray="3 2.5"/>`);
      }
      svgParts.push(`<circle cx="${sunX.toFixed(1)}" cy="${sunY.toFixed(1)}" r="6" fill="${orbCol}" fill-opacity="0.32"/>`);
      svgParts.push(`<circle cx="${sunX.toFixed(1)}" cy="${sunY.toFixed(1)}" r="3.3" fill="${orbCol}"/>`);
    }

    const footCenter = showDaylightArc ? daylight.statusLabel : summary;
    card.innerHTML = `<div class="astro-head"><span class="astro-summary" style="display:inline-flex;align-items:center;gap:4px;">${SVG.sun(12)}<span>${escapeHtml(headerSubtitle)}</span></span>${badgeHtml}</div><svg viewBox="0 0 ${W} ${H}" width="100%" height="50">${svgParts.join("")}</svg><div class="sun-arc-foot"><span>${escapeHtml(srVal)}</span><span style="color:${orbCol};font-weight:800;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${escapeHtml(footCenter)}</span><span>${escapeHtml(ssVal)}</span></div>`;
  }

  function renderPrecipitationTimeline(w) {
    const timeline = (w.todayTimeline && w.todayTimeline.length) ? w.todayTimeline : (w.hourly || []).slice(0, 18);
    const totalMm = effectiveTodayPrecipMm(w);
    const maxProb = maxTodayPrecipProb(w);
    const peakMm = Math.max(0, ...timeline.map((h) => Number(h.precipitationMm) || 0));
    const chartScaleMm = Math.max(3.2, peakMm * 1.18);

    const totalEl = document.getElementById("rainTotalBadge");
    const probEl = document.getElementById("rainProbBadge");
    const sumEl = document.getElementById("rainSummaryText");
    if (totalEl) totalEl.textContent = `${fmtPrecip(totalMm)} today`;
    if (probEl) {
      probEl.classList.toggle("hidden", maxProb <= 0);
      probEl.textContent = `${maxProb}% max`;
    }
    if (sumEl) sumEl.textContent = buildPrecipitationWindowSummary(w);

    const svgWrap = document.getElementById("rainTimelineSvgWrap");
    const ticksEl = document.getElementById("rainTimelineTicks");
    if (!svgWrap || !ticksEl) return;
    if (!timeline.length) {
      svgWrap.innerHTML = "";
      ticksEl.innerHTML = "";
      return;
    }

    const W = 360;
    const H = 51;
    const count = timeline.length;
    const slotW = W / count;
    const barW = Math.max(3.5, Math.min(13, slotW * 0.62));
    const parts = [];

    [0.25, 0.55, 0.85].forEach((lvl) => {
      const y = (H * (1 - lvl)).toFixed(1);
      parts.push(`<line x1="0" y1="${y}" x2="${W}" y2="${y}" stroke="var(--border)" stroke-opacity="0.55" stroke-width="1" stroke-dasharray="4 4"/>`);
    });

    const pts = [];
    let nowOverlay = "";
    timeline.forEach((item, i) => {
      const cx = slotW * (i + 0.5);
      const left = cx - barW * 0.5;
      const alpha = item.isPast ? "0.44" : "0.94";

      if (item.precipProb > 0) {
        const probH = Math.max(3, H * (item.precipProb / 100) * 0.82);
        parts.push(`<rect x="${left.toFixed(1)}" y="${(H - probH).toFixed(1)}" width="${barW.toFixed(1)}" height="${probH.toFixed(1)}" rx="2.5" fill="var(--accent)" fill-opacity="${item.isPast ? "0.09" : "0.15"}"/>`);
      }

      const rawFrac = Math.max(0, Math.min(1, (item.precipitationMm || 0) / chartScaleMm));
      let barH = 0;
      if ((item.precipitationMm || 0) >= 0.03) barH = Math.max(5, rawFrac * (H - 6));
      else if (item.precipProb >= 30) barH = 3.5;

      if (barH > 0) {
        const col = item.precipitationMm >= 7.5 ? "var(--grid)" : (item.precipitationMm >= 2.5 ? "var(--accent)" : "var(--house)");
        parts.push(`<rect x="${left.toFixed(1)}" y="${(H - barH).toFixed(1)}" width="${barW.toFixed(1)}" height="${barH.toFixed(1)}" rx="2.5" fill="${col}" fill-opacity="${alpha}"/>`);
      }

      pts.push({ x: cx, y: H - Math.max(1, barH) });
      if (item.isNow) {
        nowOverlay = `<line x1="${cx.toFixed(1)}" y1="1" x2="${cx.toFixed(1)}" y2="${H}" stroke="var(--solar)" stroke-width="1.9" stroke-opacity="0.9"/><circle cx="${cx.toFixed(1)}" cy="4.5" r="3.2" fill="var(--solar)"/>`;
      }
    });

    if (pts.length >= 2 && timeline.some((h) => (h.precipitationMm || 0) >= 0.05)) {
      let d = `M ${pts[0].x.toFixed(1)} ${pts[0].y.toFixed(1)}`;
      for (let i = 1; i < pts.length; i++) {
        const prev = pts[i - 1];
        const curr = pts[i];
        const midX = ((prev.x + curr.x) * 0.5).toFixed(1);
        d += ` C ${midX} ${prev.y.toFixed(1)}, ${midX} ${curr.y.toFixed(1)}, ${curr.x.toFixed(1)} ${curr.y.toFixed(1)}`;
      }
      parts.push(`<path d="${d}" fill="none" stroke="var(--house)" stroke-opacity="0.85" stroke-width="1.7" stroke-linecap="round"/>`);
    }

    if (nowOverlay) parts.push(nowOverlay);
    svgWrap.innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none">${parts.join("")}</svg>`;

    const tickIndices = timeline.length >= 20
      ? [0, 4, 8, 12, 16, 20].filter((idx) => idx < timeline.length)
      : Array.from({ length: Math.min(6, timeline.length) }, (_, k) => Math.min(timeline.length - 1, k * Math.max(1, Math.floor(timeline.length / 5))));

    ticksEl.innerHTML = tickIndices.map((idx) => {
      const it = timeline[idx];
      const lbl = it.isNow ? "Now" : shortAxisHour(it.iso);
      return `<span class="${it.isNow ? "is-now" : ""}">${escapeHtml(lbl)}</span>`;
    }).join("");
  }

  function loadCachedTileImage(url) {
    const hit = tileImageCache.get(url);
    if (hit) {
      if (!hit.failedAt || (Date.now() - hit.failedAt) < TILE_FAILURE_RETRY_MS) {
        // Refresh recency so the least recently used tiles are evicted first.
        tileImageCache.delete(url);
        tileImageCache.set(url, hit);
        return hit.promise;
      }
      tileImageCache.delete(url);
    }
    const entry = { promise: null, failedAt: 0 };
    entry.promise = new Promise((resolve) => {
      const img = new Image();
      img.crossOrigin = "anonymous";
      img.decoding = "async";
      img.onload = () => resolve(img);
      img.onerror = () => { entry.failedAt = Date.now(); resolve(null); };
      img.src = url;
    });
    tileImageCache.set(url, entry);
    while (tileImageCache.size > TILE_IMAGE_CACHE_MAX) {
      tileImageCache.delete(tileImageCache.keys().next().value);
    }
    return entry.promise;
  }

  function releaseMapStaticLayer() {
    // Zeroing the size releases the backing store right away (Safari keeps it otherwise).
    if (mapStaticLayer.canvas) {
      mapStaticLayer.canvas.width = 0;
      mapStaticLayer.canvas.height = 0;
    }
    mapStaticLayer = { canvas: null, key: "", mapState: null, w: null };
  }

  async function fetchRadarTimelineFrames(force) {
    const now = Date.now();
    if (!force && radarTimelineCache.frames.length && (now - radarTimelineCache.ts) < MIN_WEATHER_REFRESH_MS) {
      return radarTimelineCache.frames;
    }
    try {
      const json = await (await fetchT("https://api.rainviewer.com/public/weather-maps.json")).json();
      const host = String(json.host || "https://tilecache.rainviewer.com").replace(/\/+$/, "");
      if (host.startsWith("https://") && json.radar) {
        const frames = [];
        const past = Array.isArray(json.radar.past) ? json.radar.past : [];
        const nowcast = Array.isArray(json.radar.nowcast) ? json.radar.nowcast.slice(0, 2) : [];
        past.forEach((f) => { if (f && f.path && f.time) frames.push({ epochSec: Number(f.time), baseUrl: `${host}${f.path}`, isNowcast: false }); });
        nowcast.forEach((f) => { if (f && f.path && f.time) frames.push({ epochSec: Number(f.time), baseUrl: `${host}${f.path}`, isNowcast: true }); });
        if (frames.length) {
          radarTimelineCache = { ts: now, frames };
          return frames;
        }
      }
    } catch {}
    return radarTimelineCache.frames;
  }

  function buildRegionalGridSpecs(centerLat, centerLon, gridSize, approx, stepScale = 1.0) {
    const half = Math.floor(gridSize / 2);
    const latStep = 1.0 * stepScale;
    const lonStep = 1.25 * stepScale;
    const specs = [];
    for (let r = 0; r < gridSize; r++) {
      const lat = Math.max(-84, Math.min(84, centerLat + (half - r) * latStep));
      for (let c = 0; c < gridSize; c++) {
        let lon = centerLon + (c - half) * lonStep;
        if (lon > 180) lon -= 360;
        if (lon < -180) lon += 360;
        specs.push({ row: r, col: c, latitude: roundCoord(lat, approx), longitude: roundCoord(lon, approx) });
      }
    }
    return specs;
  }

  function synthesizeRegionalCells(specs, w) {
    if (!w) return [];
    const baseCloud = Math.max(0, Math.min(100, Math.round(Number(w.cloudCoverPercent) || 0)));
    const basePrecip = Math.max(0, Number(w.currentPrecipMm) || 0);
    const baseWind = Math.max(0, Number(w.windMph) || 0);
    const baseDir = (((Math.round(Number(w.windDeg) || 0) % 360) + 360) % 360);
    return specs.map((spec) => {
      const dRow = spec.row - 2;
      const dCol = spec.col - 2;
      return {
        ...spec,
        cloudCoverPercent: Math.max(0, Math.min(100, baseCloud + dRow * 3 - dCol * 2)),
        precipitationMm: basePrecip,
        windSpeedMph: Math.max(0, baseWind * (1 + (dCol - dRow) * 0.04)),
        windDirectionDeg: (((baseDir + dRow * 4 - dCol * 3) % 360) + 360) % 360
      };
    });
  }

  async function fetchPrecipitationMapState(slot, isDarkStyle, approx, force) {
    const cityLat = roundCoord(slot.latitude, approx);
    const cityLon = roundCoord(slot.longitude, approx);
    const viewLat = Math.max(-83, Math.min(83, roundCoord(mapViewport.lat ?? slot.latitude, approx)));
    const viewLon = Math.max(-180, Math.min(180, roundCoord(mapViewport.lon ?? slot.longitude, approx)));
    const displayZoom = Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM));
    const baseZoom = Math.max(4, Math.min(10, Math.floor(displayZoom)));
    const radarZoom = Math.min(7, baseZoom);
    const zoomBucket = Math.round(displayZoom * 10);
    const cacheKey = `${gridKey(viewLat, viewLon, approx)}_${zoomBucket}_${isDarkStyle ? "dark" : "light"}`;
    const now = Date.now();
    const cached = mapSnapshotCache.get(cacheKey);
    if (!force && cached && (now - cached.ts) < MIN_WEATHER_REFRESH_MS) {
      mapSnapshotCache.delete(cacheKey);
      mapSnapshotCache.set(cacheKey, cached);
      return cached.data;
    }

    const stepScale = Math.max(0.2, Math.min(3.0, 64 / (1 << baseZoom)));
    const specs = buildRegionalGridSpecs(viewLat, viewLon, 5, approx, stepScale);
    const refWeather = state.weatherById[slot.id] || state.weatherById.current || null;
    const gridPromise = Promise.resolve(synthesizeRegionalCells(specs, refWeather));

    const centerBaseTx = Math.floor(lonToTileX(viewLon, baseZoom));
    const centerBaseTy = Math.floor(latToTileY(viewLat, baseZoom));
    const baseOffsets = [];
    for (let dy = -1; dy <= 1; dy++) {
      for (let dx = -1; dx <= 1; dx++) baseOffsets.push([dx, dy]);
    }

    const basePromise = Promise.all(baseOffsets.map(async ([dx, dy]) => {
      const tx = wrapTileX(centerBaseTx + dx, baseZoom);
      const ty = clampTileY(centerBaseTy + dy, baseZoom);
      const primaryUrl = isDarkStyle
        ? `https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/${baseZoom}/${ty}/${tx}`
        : `https://tile.openstreetmap.org/${baseZoom}/${tx}/${ty}.png`;
      const fallbackUrl = isDarkStyle
        ? `https://tile.openstreetmap.org/${baseZoom}/${tx}/${ty}.png`
        : `https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/${baseZoom}/${ty}/${tx}`;
      let img = await loadCachedTileImage(primaryUrl);
      if (!img) img = await loadCachedTileImage(fallbackUrl);
      return img ? { zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, img } : null;
    }));

    const labelPromise = isDarkStyle
      ? Promise.all(baseOffsets.map(async ([dx, dy]) => {
        const tx = wrapTileX(centerBaseTx + dx, baseZoom);
        const ty = clampTileY(centerBaseTy + dy, baseZoom);
        const img = await loadCachedTileImage(`https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/${baseZoom}/${ty}/${tx}`);
        return img ? { zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, img } : null;
      }))
      : Promise.resolve([]);

    const allFrames = await fetchRadarTimelineFrames(force);
    const selectedFrames = allFrames.slice(-8);
    const centerRadTx = Math.floor(lonToTileX(viewLon, radarZoom));
    const centerRadTy = Math.floor(latToTileY(viewLat, radarZoom));
    const radRadius = 1;
    const radOffsets = [];
    for (let dy = -radRadius; dy <= radRadius; dy++) {
      for (let dx = -radRadius; dx <= radRadius; dx++) radOffsets.push([dx, dy]);
    }

    const radarByEpoch = new Map();
    const radarPromise = Promise.all(selectedFrames.map(async (frame) => {
      const tiles = (await Promise.all(radOffsets.map(async ([dx, dy]) => {
        const tx = wrapTileX(centerRadTx + dx, radarZoom);
        const ty = clampTileY(centerRadTy + dy, radarZoom);
        const img = await loadCachedTileImage(`${frame.baseUrl}/256/${radarZoom}/${tx}/${ty}/2/1_1.png`);
        return img ? { zoom: radarZoom, tileX: centerRadTx + dx, tileY: ty, img } : null;
      }))).filter(Boolean);
      if (tiles.length > 0) radarByEpoch.set(frame.epochSec, tiles);
    }));

    const [cells, baseTilesRaw, labelTilesRaw] = await Promise.all([gridPromise, basePromise, labelPromise, radarPromise]);
    const playableFrames = selectedFrames.filter((f) => radarByEpoch.has(f.epochSec));
    const latestPast = [...playableFrames].reverse().find((f) => !f.isNowcast) || playableFrames[playableFrames.length - 1];
    const data = {
      cityLat,
      cityLon,
      centerLat: viewLat,
      centerLon: viewLon,
      zoom: baseZoom,
      displayZoom,
      radarZoom,
      cells,
      baseTiles: baseTilesRaw.filter(Boolean),
      labelTiles: labelTilesRaw.filter(Boolean),
      radarFrames: playableFrames,
      radarByEpoch,
      radarTimestampSec: latestPast ? latestPast.epochSec : 0
    };
    // Snapshots hold references to every tile image, so drop expired ones and keep only the
    // most recently used few; otherwise panning or zooming retains hundreds of decoded tiles.
    const storedAt = Date.now();
    for (const [key, entry] of mapSnapshotCache) {
      if ((storedAt - entry.ts) >= MIN_WEATHER_REFRESH_MS) mapSnapshotCache.delete(key);
    }
    mapSnapshotCache.delete(cacheKey);
    mapSnapshotCache.set(cacheKey, { ts: storedAt, data });
    while (mapSnapshotCache.size > MAP_SNAPSHOT_CACHE_MAX) {
      mapSnapshotCache.delete(mapSnapshotCache.keys().next().value);
    }
    return data;
  }

  function stopWindAnimationLoop() {
    if (windAnimRaf) {
      cancelAnimationFrame(windAnimRaf);
      windAnimRaf = 0;
    }
    releaseMapStaticLayer();
  }

  function syncWindAnimationLoop() {
    if (!state.settings.showMapWind || document.hidden || !lastRenderedMapArgs) {
      stopWindAnimationLoop();
      return;
    }
    if (windAnimRaf) return;
    let lastDrawMs = 0;
    const step = (ts) => {
      if (!state.settings.showMapWind || document.hidden || !lastRenderedMapArgs) {
        windAnimRaf = 0;
        return;
      }
      if (ts - lastDrawMs >= 44) {
        lastDrawMs = ts;
        const isDarkStyle = isEffectiveDarkAppearance();
        const windPhase = ((ts / 1000) % 2.3) / 2.3;
        drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isDarkStyle, windPhase);
      }
      windAnimRaf = requestAnimationFrame(step);
    };
    windAnimRaf = requestAnimationFrame(step);
  }

  function syncMapOverlayControlsUi(w) {
    const showClouds = state.settings.showMapClouds !== false;
    const showWind = state.settings.showMapWind === true;
    const btnClouds = document.getElementById("btnMapClouds");
    const btnWind = document.getElementById("btnMapWind");
    const cloudsTxt = document.getElementById("mapCloudsText");
    const windTxt = document.getElementById("mapWindText");
    const lgClouds = document.getElementById("lgCloudsItem");
    const lgWind = document.getElementById("lgWindItem");

    if (btnClouds) btnClouds.classList.toggle("active", showClouds);
    if (btnWind) btnWind.classList.toggle("active", showWind);
    if (lgClouds) lgClouds.classList.toggle("hidden", !showClouds);
    if (lgWind) lgWind.classList.toggle("hidden", !showWind);
    if (w) {
      if (cloudsTxt) cloudsTxt.textContent = `Clouds ${Math.round(w.cloudCoverPercent || 0)}%`;
      if (windTxt) windTxt.textContent = `Wind ${fmtWind(w.windMph || 0)} ${w.windCard || ""}`.trim();
    }
  }

  function stopRadarLoopTimer() {
    if (radarLoopTimer) {
      clearTimeout(radarLoopTimer);
      radarLoopTimer = 0;
    }
  }

  function defaultObservedRadarFrameIdx(frames) {
    if (!Array.isArray(frames) || !frames.length) return 0;
    for (let i = frames.length - 1; i >= 0; i--) {
      if (!frames[i].isNowcast) return i;
    }
    return frames.length - 1;
  }

  function currentActiveRadarFrame(mapState) {
    if (!mapState || !Array.isArray(mapState.radarFrames) || !mapState.radarFrames.length) return null;
    if (state.settings.showRadarLoop === false) {
      return mapState.radarFrames[defaultObservedRadarFrameIdx(mapState.radarFrames)];
    }
    const idx = Math.max(0, Math.min(mapState.radarFrames.length - 1, activeRadarFrameIdx));
    return mapState.radarFrames[idx];
  }

  function updateRadarHeaderAndLoopUi(mapState) {
    const radarBadgeEl = document.getElementById("mapRadarBadge");
    const barEl = document.getElementById("radarLoopBar");
    const playBtn = document.getElementById("btnRadarPlay");
    const trackEl = document.getElementById("radarScrubTrack");
    const countEl = document.getElementById("radarFrameCounter");

    const frames = (mapState && Array.isArray(mapState.radarFrames)) ? mapState.radarFrames : [];
    const activeFrame = currentActiveRadarFrame(mapState);
    const epochSec = activeFrame ? activeFrame.epochSec : (mapState ? mapState.radarTimestampSec : 0);

    if (radarBadgeEl) {
      if (epochSec > 0) {
        const dt = new Date(epochSec * 1000);
        const tStr = dt.toLocaleTimeString("en-US", {
          hour: state.settings.use24Hour ? "2-digit" : "numeric",
          minute: "2-digit",
          hour12: !state.settings.use24Hour
        });
        radarBadgeEl.textContent = `${activeFrame && activeFrame.isNowcast ? "Forecast" : "Radar"} ${tStr}`;
      } else {
        radarBadgeEl.textContent = "Precip Field";
      }
    }

    const showBar = state.settings.showRadarLoop !== false && frames.length > 1;
    if (barEl) barEl.classList.toggle("hidden", !showBar);
    if (!showBar) return;

    const safeIdx = Math.max(0, Math.min(frames.length - 1, activeRadarFrameIdx));
    if (playBtn) {
      const playState = isRadarLoopPlaying ? "playing" : "paused";
      if (playBtn.dataset.playState !== playState) {
        playBtn.dataset.playState = playState;
        playBtn.innerHTML = isRadarLoopPlaying ? "&#10074;&#10074;" : "&#9654;";
      }
    }
    if (countEl) countEl.textContent = `${safeIdx + 1}/${frames.length}`;
    if (trackEl) {
      // Build the segment buttons only when the frame count changes; each loop tick only swaps classes.
      // Clicks are handled by one delegated listener registered at startup.
      if (trackEl.children.length !== frames.length) {
        trackEl.innerHTML = frames.map((f, idx) => `<button type="button" class="radar-scrub-seg" data-frame-idx="${idx}" aria-label="Radar frame ${idx + 1}"></button>`).join("");
      }
      const segs = trackEl.children;
      for (let idx = 0; idx < segs.length; idx++) {
        const f = frames[idx];
        const cls = idx === safeIdx ? `radar-scrub-seg active${f.isNowcast ? " nowcast" : ""}` : (idx < safeIdx ? "radar-scrub-seg past" : "radar-scrub-seg");
        if (segs[idx].className !== cls) segs[idx].className = cls;
      }
    }
  }

  function syncRadarLoopTimer() {
    stopRadarLoopTimer();
    const frames = (lastResolvedMapState && lastResolvedMapState.radarFrames) ? lastResolvedMapState.radarFrames : [];
    if (state.settings.showRadarLoop === false || !isRadarLoopPlaying || document.hidden || !lastRenderedMapArgs || frames.length <= 1) {
      return;
    }
    const isLast = activeRadarFrameIdx >= frames.length - 1;
    radarLoopTimer = setTimeout(() => {
      const curFrames = (lastResolvedMapState && lastResolvedMapState.radarFrames) ? lastResolvedMapState.radarFrames : [];
      if (!curFrames.length) return;
      activeRadarFrameIdx = (activeRadarFrameIdx + 1) % curFrames.length;
      updateRadarHeaderAndLoopUi(lastResolvedMapState);
      if (lastRenderedMapArgs) {
        drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
      }
      syncRadarLoopTimer();
    }, isLast ? 1250 : 620);
  }

  function updateMapViewportBadges() {
    const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
    const cityBadgeEl = document.getElementById("mapCityBadge");
    const recenterBtn = document.getElementById("btnMapRecenter");
    const z = Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM));
    if (cityBadgeEl && slot) {
      cityBadgeEl.textContent = `${slot.name} \u00B7 z${z.toFixed(1)}`;
    }
    if (recenterBtn && slot) {
      const moved = (mapViewport.lat !== null && Math.abs(mapViewport.lat - slot.latitude) > 0.04)
        || (mapViewport.lon !== null && Math.abs(mapViewport.lon - slot.longitude) > 0.04)
        || Math.abs(z - DEFAULT_MAP_ZOOM) > 0.15;
      recenterBtn.classList.toggle("hidden", !moved);
    }
  }

  function scheduleMapViewportFetch() {
    resetIdleTimer();
    const clampedZ = Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM));
    mapViewport.zoom = clampedZ;
    if (state.settings.leaveMapZoomedIn !== false) {
      if (Math.abs((state.settings.savedMapZoom || DEFAULT_MAP_ZOOM) - clampedZ) > 0.005) {
        state.settings.savedMapZoom = clampedZ;
        saveSettings();
      }
    } else {
      if (mapZoomIdleTimer) clearTimeout(mapZoomIdleTimer);
      const timeoutMs = Math.max(60, Number(state.settings.idleReturnSeconds) || 60) * 1000;
      mapZoomIdleTimer = setTimeout(() => {
        if (state.settings.leaveMapZoomedIn === false) {
          const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
          mapViewport = { locationId: slot ? slot.id : "", lat: null, lon: null, zoom: DEFAULT_MAP_ZOOM };
          updateMapViewportBadges();
          if (lastRenderedMapArgs) {
            refreshAndDrawPrecipitationMap(lastRenderedMapArgs.slot, lastRenderedMapArgs.w, false);
          }
        }
      }, timeoutMs);
    }
    updateMapViewportBadges();
    if (lastRenderedMapArgs) {
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
    }
    if (mapViewportDebounce) clearTimeout(mapViewportDebounce);
    mapViewportDebounce = setTimeout(() => {
      if (lastRenderedMapArgs) {
        refreshAndDrawPrecipitationMap(lastRenderedMapArgs.slot, lastRenderedMapArgs.w, false);
      }
    }, 170);
  }

  async function refreshAndDrawPrecipitationMap(slot, w, force) {
    const token = ++activeMapRenderToken;
    const isDarkStyle = isEffectiveDarkAppearance();
    updateMapViewportBadges();
    syncMapOverlayControlsUi(w);

    drawPrecipitationMapCanvas(w, lastResolvedMapState, isDarkStyle, ((performance.now() / 1000) % 2.3) / 2.3);
    const approx = Boolean(state.settings.approximateLocationPrivacy);
    const mapState = await fetchPrecipitationMapState(slot, isDarkStyle, approx, force);
    if (token !== activeMapRenderToken) return;
    const prevCount = lastResolvedMapState && lastResolvedMapState.radarFrames ? lastResolvedMapState.radarFrames.length : 0;
    lastResolvedMapState = mapState;
    if (mapState.radarFrames.length > 0 && (!isRadarLoopPlaying || prevCount === 0 || activeRadarFrameIdx >= mapState.radarFrames.length)) {
      activeRadarFrameIdx = defaultObservedRadarFrameIdx(mapState.radarFrames);
    }

    updateRadarHeaderAndLoopUi(mapState);
    drawPrecipitationMapCanvas(w, mapState, isDarkStyle, ((performance.now() / 1000) % 2.3) / 2.3);
    syncWindAnimationLoop();
    syncRadarLoopTimer();
  }

  function drawPrecipitationMapCanvas(w, mapState, isDarkStyle, windPhase = 0) {
    const canvas = document.getElementById("precipMapCanvas");
    if (!canvas) return;
    const rect = canvas.getBoundingClientRect();
    const cssW = Math.max(120, Math.round(rect.width || 300));
    const cssH = Math.max(110, Math.round(rect.height || 180));
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    if (canvas.width !== Math.round(cssW * dpr) || canvas.height !== Math.round(cssH * dpr)) {
      canvas.width = Math.round(cssW * dpr);
      canvas.height = Math.round(cssH * dpr);
    }
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    ctx.save();
    ctx.scale(dpr, dpr);

    const showClouds = state.settings.showMapClouds !== false;
    const showWind = state.settings.showMapWind === true;
    const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
    const anchorLat = mapState ? mapState.cityLat : (slot ? slot.latitude : 37.7749);
    const anchorLon = mapState ? mapState.cityLon : (slot ? slot.longitude : -122.4194);
    const viewLat = mapViewport.lat ?? anchorLat;
    const viewLon = mapViewport.lon ?? anchorLon;
    const viewZoom = Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM));

    const centerWorldX = lonToWorldPx(viewLon, viewZoom);
    const centerWorldY = latToWorldPx(viewLat, viewZoom);

    const drawTileLayer = (lctx, tiles, alpha = 1) => {
      if (!tiles || !tiles.length) return;
      lctx.save();
      lctx.globalAlpha = alpha;
      for (const t of tiles) {
        const scale = Math.pow(2, viewZoom - t.zoom);
        const tilePx = 256 * scale;
        const sx = cssW * 0.5 + (t.tileX * tilePx - centerWorldX);
        const sy = cssH * 0.5 + (t.tileY * tilePx - centerWorldY);
        const side = Math.ceil(tilePx);
        if (sx + side < 0 || sy + side < 0 || sx > cssW || sy > cssH) continue;
        lctx.drawImage(t.img, sx, sy, side, side);
      }
      lctx.restore();
    };

    const projected = [];
    if (mapState && mapState.cells && mapState.cells.length > 0) {
      for (const cell of mapState.cells) {
        const wx = lonToWorldPx(cell.longitude, viewZoom);
        const wy = latToWorldPx(cell.latitude, viewZoom);
        const vec = windFlowVector(cell.windDirectionDeg);
        projected.push({
          sx: cssW * 0.5 + (wx - centerWorldX),
          sy: cssH * 0.5 + (wy - centerWorldY),
          cloud: cell.cloudCoverPercent,
          precipMm: cell.precipitationMm,
          vx: vec.vx,
          vy: vec.vy,
          windMph: cell.windSpeedMph || 0
        });
      }
    }

    const activeFrame = currentActiveRadarFrame(mapState);
    const activeRadarTiles = (activeFrame && mapState && mapState.radarByEpoch)
      ? (mapState.radarByEpoch.get(activeFrame.epochSec) || [])
      : [];

    // Static layers: background, base map, clouds / fallback precipitation, radar, labels.
    // Drawn with whichever context is passed in (the visible canvas or the offscreen cache).
    const drawStaticLayers = (lctx) => {
      lctx.fillStyle = isDarkStyle ? "#0E1522" : "#DCE5F0";
      lctx.fillRect(0, 0, cssW, cssH);

      if (mapState && mapState.baseTiles && mapState.baseTiles.length > 0) {
        drawTileLayer(lctx, mapState.baseTiles, 1);
      } else {
        lctx.strokeStyle = isDarkStyle ? "#233047" : "#B7C5D6";
        lctx.lineWidth = 1;
        for (let i = 1; i <= 4; i++) {
          const gx = (cssW * i) / 5;
          const gy = (cssH * i) / 5;
          lctx.beginPath();
          lctx.moveTo(gx, 0); lctx.lineTo(gx, cssH);
          lctx.moveTo(0, gy); lctx.lineTo(cssW, gy);
          lctx.stroke();
        }
      }

      // Layer 2: Optional Cloud coverage & fallback precipitation field
      const cloudRgb = isDarkStyle ? "203, 213, 225" : "71, 85, 105";
      if (projected.length > 0) {
        const blobR = Math.min(72, Math.max(26, Math.min(cssW, cssH) * 0.26));
        for (const p of projected) {
          if (showClouds && p.cloud >= 15) {
            const alpha = Math.min(0.095, Math.max(0.015, (p.cloud / 100) * (isDarkStyle ? 0.085 : 0.075)));
            const grad = lctx.createRadialGradient(p.sx, p.sy, 2, p.sx, p.sy, blobR);
            grad.addColorStop(0, `rgba(${cloudRgb}, ${alpha.toFixed(3)})`);
            grad.addColorStop(1, `rgba(${cloudRgb}, 0)`);
            lctx.fillStyle = grad;
            lctx.beginPath();
            lctx.arc(p.sx, p.sy, blobR, 0, Math.PI * 2);
            lctx.fill();
          }

          if (p.precipMm >= 0.06 && activeRadarTiles.length === 0) {
            const rainRgb = p.precipMm >= 4.0
              ? (isDarkStyle ? "192, 132, 252" : "126, 34, 206")
              : (p.precipMm >= 1.2 ? "59, 130, 246" : "56, 189, 248");
            const rAlpha = Math.min(0.48, Math.max(0.18, 0.18 + (p.precipMm / 6) * 0.28));
            const rR = blobR * 0.82;
            const rGrad = lctx.createRadialGradient(p.sx, p.sy, 2, p.sx, p.sy, rR);
            rGrad.addColorStop(0, `rgba(${rainRgb}, ${rAlpha.toFixed(3)})`);
            rGrad.addColorStop(1, `rgba(${rainRgb}, 0)`);
            lctx.fillStyle = rGrad;
            lctx.beginPath();
            lctx.arc(p.sx, p.sy, rR, 0, Math.PI * 2);
            lctx.fill();
          }
        }
      } else if (showClouds && (w.cloudCoverPercent || 0) >= 15) {
        const r = Math.max(cssW, cssH) * 0.55;
        const alpha = ((w.cloudCoverPercent || 0) / 100) * 0.22;
        const grad = lctx.createRadialGradient(cssW * 0.5, cssH * 0.5, 2, cssW * 0.5, cssH * 0.5, r);
        grad.addColorStop(0, `rgba(${cloudRgb}, ${alpha.toFixed(3)})`);
        grad.addColorStop(1, `rgba(${cloudRgb}, 0)`);
        lctx.fillStyle = grad;
        lctx.fillRect(0, 0, cssW, cssH);
      }

      // Layer 3: Live / Animated RainViewer Doppler radar tiles
      if (activeRadarTiles.length > 0) {
        drawTileLayer(lctx, activeRadarTiles, 0.80);
      }

      // Layer 4: Crisp Dark-Theme City Labels Above Radar
      if (mapState && mapState.labelTiles && mapState.labelTiles.length > 0) {
        drawTileLayer(lctx, mapState.labelTiles, 0.94);
      }
    };

    if (showWind) {
      // Wind frames run at about 22 fps; re-drawing every tile per frame forces the browser to
      // re-rasterize (and on iPadOS often re-decode) all tile bitmaps. Cache the static layers
      // offscreen and rebuild them only when the view, frame, theme, or data changes.
      const layerKey = [canvas.width, canvas.height, dpr, isDarkStyle ? 1 : 0, showClouds ? 1 : 0,
        viewLat, viewLon, viewZoom, activeFrame ? activeFrame.epochSec : 0].join("|");
      if (!mapStaticLayer.canvas || mapStaticLayer.key !== layerKey || mapStaticLayer.mapState !== mapState || mapStaticLayer.w !== w) {
        const off = mapStaticLayer.canvas || document.createElement("canvas");
        if (off.width !== canvas.width || off.height !== canvas.height) {
          off.width = canvas.width;
          off.height = canvas.height;
        }
        const octx = off.getContext("2d");
        if (octx) {
          octx.setTransform(1, 0, 0, 1, 0, 0);
          octx.clearRect(0, 0, off.width, off.height);
          octx.save();
          octx.scale(dpr, dpr);
          drawStaticLayers(octx);
          octx.restore();
          mapStaticLayer = { canvas: off, key: layerKey, mapState, w };
        }
      }
      if (mapStaticLayer.canvas && mapStaticLayer.key === layerKey) {
        ctx.save();
        ctx.setTransform(1, 0, 0, 1, 0, 0);
        ctx.drawImage(mapStaticLayer.canvas, 0, 0);
        ctx.restore();
      } else {
        drawStaticLayers(ctx);
      }
    } else {
      if (mapStaticLayer.canvas) releaseMapStaticLayer();
      drawStaticLayers(ctx);
    }

    // Optional Animated Wind Streamlines & Vector Field (works with or without Clouds)
    if (showWind) {
      const fbVec = windFlowVector(w.windDeg || 0);
      const fbSpd = Math.max(2, Number(w.windMph) || 2);
      const sampleWind = (px, py) => {
        if (!projected.length) return { ux: fbVec.vx, uy: fbVec.vy, spd: fbSpd };
        let sumW = 0; let sumVx = 0; let sumVy = 0; let sumSpd = 0;
        for (const p of projected) {
          const dx = px - p.sx;
          const dy = py - p.sy;
          const wt = 1 / (dx * dx + dy * dy + 850);
          sumW += wt;
          sumVx += p.vx * wt;
          sumVy += p.vy * wt;
          sumSpd += p.windMph * wt;
        }
        if (sumW <= 0) return { ux: fbVec.vx, uy: fbVec.vy, spd: fbSpd };
        const rvx = sumVx / sumW;
        const rvy = sumVy / sumW;
        const mag = Math.hypot(rvx, rvy);
        return {
          ux: mag > 0.001 ? rvx / mag : fbVec.vx,
          uy: mag > 0.001 ? rvy / mag : fbVec.vy,
          spd: Math.max(1.5, sumSpd / sumW)
        };
      };

      const windRgbForSpeed = (mph) => {
        if (mph >= 22) return isDarkStyle ? "251, 191, 36" : "217, 119, 6";
        if (mph >= 11) return isDarkStyle ? "56, 189, 248" : "2, 132, 199";
        return isDarkStyle ? "45, 212, 191" : "13, 148, 136";
      };

      ctx.save();
      ctx.lineCap = "round";
      ctx.lineWidth = 1.35;
      for (let r = 0; r < 3; r++) {
        const gy = cssH * ((r + 0.55) / 3);
        for (let c = 0; c < 4; c++) {
          const gx = cssW * ((c + 0.5) / 4);
          const s = sampleWind(gx, gy);
          const rgb = windRgbForSpeed(s.spd);
          ctx.strokeStyle = `rgba(${rgb}, ${isDarkStyle ? "0.52" : "0.62"})`;
          const halfL = 6.5;
          const tailX = gx - s.ux * halfL;
          const tailY = gy - s.uy * halfL;
          const tipX = gx + s.ux * halfL;
          const tipY = gy + s.uy * halfL;
          const px = -s.uy;
          const py = s.ux;
          ctx.beginPath();
          ctx.moveTo(tailX, tailY);
          ctx.lineTo(tipX, tipY);
          ctx.moveTo(tipX, tipY);
          ctx.lineTo(tipX - s.ux * 4.2 + px * 2.8, tipY - s.uy * 4.2 + py * 2.8);
          ctx.moveTo(tipX, tipY);
          ctx.lineTo(tipX - s.ux * 4.2 - px * 2.8, tipY - s.uy * 4.2 - py * 2.8);
          ctx.stroke();
        }
      }

      ctx.lineWidth = 2.05;
      for (let idx = 0; idx < 28; idx++) {
        const seedX = (idx * 0.61803395) % 1;
        const seedY = ((idx * 0.38196602) + Math.floor(idx / 7) * 0.17) % 1;
        const localT = (windPhase + idx * 0.137) % 1;
        const envAlpha = Math.sin(localT * Math.PI);
        if (envAlpha <= 0.04) continue;

        const baseX = cssW * (0.06 + seedX * 0.88);
        const baseY = cssH * (0.08 + seedY * 0.84);
        const s0 = sampleWind(baseX, baseY);
        const travel = 24 + Math.min(36, s0.spd) * 1.15;
        const tailLen = 14 + Math.min(30, s0.spd) * 0.55;

        const headX = baseX + s0.ux * (localT - 0.5) * travel;
        const headY = baseY + s0.uy * (localT - 0.5) * travel;
        const s1 = sampleWind(headX, headY);
        const midX = headX - s1.ux * (tailLen * 0.5);
        const midY = headY - s1.uy * (tailLen * 0.5);
        const tailX = midX - s0.ux * (tailLen * 0.5);
        const tailY = midY - s0.uy * (tailLen * 0.5);

        const rgb = windRgbForSpeed(s1.spd);
        const headAlpha = Math.min(0.95, envAlpha * (isDarkStyle ? 0.90 : 0.85));
        const grad = ctx.createLinearGradient(tailX, tailY, headX, headY);
        grad.addColorStop(0, `rgba(${rgb}, 0)`);
        grad.addColorStop(0.55, `rgba(${rgb}, ${(headAlpha * 0.55).toFixed(3)})`);
        grad.addColorStop(1, `rgba(${rgb}, ${headAlpha.toFixed(3)})`);
        ctx.strokeStyle = grad;
        ctx.beginPath();
        ctx.moveTo(tailX, tailY);
        ctx.quadraticCurveTo(midX, midY, headX, headY);
        ctx.stroke();

        ctx.fillStyle = `rgba(255, 255, 255, ${(headAlpha * 0.85).toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(headX, headY, 1.6, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.restore();
    }

    // Geo-anchored tactical range ring & active location pin
    const cityWx = lonToWorldPx(anchorLon, viewZoom);
    const cityWy = latToWorldPx(anchorLat, viewZoom);
    const cx = cssW * 0.5 + (cityWx - centerWorldX);
    const cy = cssH * 0.5 + (cityWy - centerWorldY);
    const ringR = Math.max(20, Math.min(cssW, cssH) * 0.28);
    ctx.save();
    ctx.setLineDash([5, 5]);
    ctx.strokeStyle = isDarkStyle ? "rgba(255,255,255,0.24)" : "rgba(0,0,0,0.22)";
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.arc(cx, cy, ringR, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();

    const pinCol = isDarkStyle ? "#FBBF24" : "#D97706";
    ctx.fillStyle = isDarkStyle ? "rgba(251, 191, 36, 0.34)" : "rgba(217, 119, 6, 0.32)";
    ctx.beginPath(); ctx.arc(cx, cy, 9, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = "#FFFFFF";
    ctx.beginPath(); ctx.arc(cx, cy, 4.8, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = pinCol;
    ctx.beginPath(); ctx.arc(cx, cy, 3.2, 0, Math.PI * 2); ctx.fill();

    ctx.restore();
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
    const isLight = !isEffectiveDarkAppearance();
    const houseFill = isLight ? "#E6DFD2" : "#1A2130";
    const roofIdle = isLight ? "#D7CEBE" : "#242D40";
    const pwBody = isLight ? "#FFFFFF" : "#263042";
    const cabinGlass = isLight ? "rgba(255,255,255,0.78)" : "rgba(15,23,42,0.78)";
    const tireFill = isLight ? "#1E293B" : "#0B1120";
    const hubCol = isLight ? "#1E1A16" : "#F1F3F8";
    const socPct = s.error ? 8 : Math.max(8, Math.min(100, Number(s.batteryPercent || 0)));
    const ledH = Math.round(22 * (socPct / 100));
    const ledY = 81 - ledH;

    const animPipe = (d, active, col, drawIdle = true) => active
      ? `<path d="${d}" fill="none" stroke="${col}" stroke-opacity="0.28" stroke-width="5.2" stroke-linecap="round" stroke-linejoin="round"/>
         <path d="${d}" fill="none" stroke="${col}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
         <circle r="4.0" fill="${col}" fill-opacity="0.38"><animateMotion dur="1.6s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="2.1" fill="#FFFFFF" fill-opacity="0.95"><animateMotion dur="1.6s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="4.0" fill="${col}" fill-opacity="0.38"><animateMotion dur="1.6s" begin="-0.8s" repeatCount="indefinite" path="${d}"/></circle>
         <circle r="2.1" fill="#FFFFFF" fill-opacity="0.95"><animateMotion dur="1.6s" begin="-0.8s" repeatCount="indefinite" path="${d}"/></circle>`
      : (drawIdle ? `<path d="${d}" fill="none" stroke="var(--border)" stroke-opacity="0.55" stroke-width="1.15" stroke-dasharray="3 3" stroke-linecap="round"/>` : "");

    const gridCol = (!s.error && !s.gridConnected) ? "var(--danger)" : ((gridPulling || gridExporting) ? "var(--grid)" : "var(--text-muted)");
    const carCol = evCharging ? "var(--ev)" : (evPlugged ? "var(--solar)" : "var(--text-muted)");
    const winCol = houseActive ? "var(--house)" : "var(--text-muted)";

    // Direct conduits: Grid <-> House goes STRAIGHT horizontally into right side of House (x:190 <-> x:122), NEVER through Battery (x:73..84)!
    const gridToHouseActive = !s.error && s.gridConnected && gridPulling && (houseActive || !pwCharging);
    const houseToGridActive = !s.error && s.gridConnected && gridExporting;
    const gridHousePipe = gridToHouseActive
      ? animPipe("M 190 62 L 122 62", true, "var(--grid)")
      : (houseToGridActive
        ? animPipe("M 122 62 L 190 62", true, "var(--battery)")
        : animPipe("M 190 62 L 122 62", false, "var(--grid)"));

    const gridToPwBranch = (!s.error && s.gridConnected && gridPulling && pwCharging && !solarActive)
      ? animPipe("M 191 81 L 154 84 L 78.5 84 L 78.5 83", true, "var(--grid)", false)
      : "";

    const solarHousePipe = animPipe("M 122 42 L 122 62", solarActive && (houseActive || gridExporting), "var(--solar)");
    const solarPwPipe = (solarActive && pwCharging) ? animPipe("M 78.5 42 L 78.5 57", true, "var(--solar)", false) : "";
    const pwHousePipe = animPipe("M 84 70 L 107 70", pwDischarging, "var(--battery)");
    const evSourceX = pwDischarging ? 78.5 : 70;
    const evPipe = showWallCharger
      ? animPipe(`M ${evSourceX} 65 L 66 65 L 62 65`, evCharging, evCharging ? "var(--ev)" : "var(--solar)")
      : "";

    const sunRays = [0, 45, 90, 135, 180, 225, 270, 315].map((deg) => {
      const r = (deg * Math.PI) / 180;
      return `<line x1="${(160 + Math.cos(r) * 7).toFixed(1)}" y1="${(16 + Math.sin(r) * 7).toFixed(1)}" x2="${(160 + Math.cos(r) * 11).toFixed(1)}" y2="${(16 + Math.sin(r) * 11).toFixed(1)}" stroke="var(--solar)" stroke-width="1.3" stroke-linecap="round"/>`;
    }).join("");

    const carSvg = showWallCharger ? `
      <rect x="60" y="60" width="4.4" height="9" rx="1.5" fill="${pwBody}" stroke="${carCol}" stroke-width="1.1"/>
      <path d="M 16 80.5 L 16 74.5 Q 17.8 72.5 24.5 72 L 30 65.5 L 44.5 65.5 L 50.5 72 Q 55 72.5 55 74.8 L 55 80.5 Z"
            fill="${carCol}" fill-opacity="${evCharging ? "0.34" : "0.18"}" stroke="${carCol}" stroke-width="1.35" stroke-linejoin="round"/>
      <polygon points="26.5,71.6 31,67 43.2,67 47.6,71.6" fill="${cabinGlass}"/>
      <line x1="37.5" y1="67" x2="37.5" y2="71.6" stroke="${carCol}" stroke-opacity="0.75" stroke-width="0.95"/>
      <circle cx="17.6" cy="74.6" r="1.2" fill="${evCharging ? "#FFFFFF" : "var(--solar)"}"/>
      <circle cx="24.5" cy="81" r="3.7" fill="${tireFill}" stroke="${carCol}" stroke-width="1.2"/>
      <circle cx="24.5" cy="81" r="1.5" fill="${hubCol}" fill-opacity="0.82"/>
      <circle cx="46.5" cy="81" r="3.7" fill="${tireFill}" stroke="${carCol}" stroke-width="1.2"/>
      <circle cx="46.5" cy="81" r="1.5" fill="${hubCol}" fill-opacity="0.82"/>
      ${(evPlugged || evCharging) ? `<path d="M 60 67.5 Q 57.5 74 53.8 73.2" fill="none" stroke="${evCharging ? "var(--ev)" : "var(--solar)"}" stroke-width="1.25" stroke-linecap="round"/>` : ""}
    ` : "";

    return `<svg viewBox="0 0 220 100" preserveAspectRatio="xMidYMid meet">
      <defs>
        <radialGradient id="pwSunGlow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stop-color="var(--solar)" stop-opacity="0.55"/>
          <stop offset="100%" stop-color="var(--solar)" stop-opacity="0"/>
        </radialGradient>
      </defs>
      ${solarActive ? `<circle cx="160" cy="16" r="16" fill="url(#pwSunGlow)"><animate attributeName="r" values="14;19;14" dur="2.2s" repeatCount="indefinite"/></circle>${sunRays}<circle cx="160" cy="16" r="4.6" fill="var(--solar)"/>` : ""}
      <line x1="7" y1="86" x2="213" y2="86" stroke="var(--border)" stroke-opacity="0.55" stroke-width="1.1"/>
      <rect x="11" y="50" width="56" height="36" rx="2" fill="${houseFill}" stroke="var(--border)" stroke-width="1.15"/>
      <polygon points="8,50 67,39 67,50" fill="${roofIdle}" stroke="var(--border)" stroke-width="1.15" stroke-linejoin="round"/>
      ${carSvg}
      <rect x="66" y="44" width="86" height="42" fill="${houseFill}" stroke="var(--border)" stroke-width="1.25"/>
      <rect x="73" y="57" width="11" height="26" rx="2.5" fill="${pwBody}" stroke="var(--battery)" stroke-width="1.3"/>
      <rect x="80.2" y="${ledY}" width="2.1" height="${ledH}" rx="1" fill="var(--battery)">${(pwCharging || pwDischarging) ? `<animate attributeName="opacity" values="0.5;1;0.5" dur="1.4s" repeatCount="indefinite"/>` : ""}</rect>
      <rect x="107" y="54" width="30" height="16" rx="3" fill="${winCol}" fill-opacity="${houseActive ? "0.30" : "0.10"}" stroke="${winCol}" stroke-width="1.25"/>
      <line x1="122" y1="55" x2="122" y2="69" stroke="${winCol}" stroke-opacity="0.7" stroke-width="0.95"/>
      <line x1="108" y1="62" x2="136" y2="62" stroke="${winCol}" stroke-opacity="0.55" stroke-width="0.9"/>
      <polygon points="60,44 109,18 158,44" fill="${solarActive ? "var(--solar)" : roofIdle}" fill-opacity="${solarActive ? "0.24" : "1"}" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-width="${solarActive ? "1.65" : "1.2"}" stroke-linejoin="round"/>
      <line x1="92" y1="27.5" x2="126" y2="27.5" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-opacity="0.75" stroke-width="0.95"/>
      <line x1="77" y1="36" x2="141" y2="36" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-opacity="0.75" stroke-width="0.95"/>
      <line x1="109" y1="20" x2="109" y2="44" stroke="${solarActive ? "var(--solar)" : "var(--border)"}" stroke-opacity="0.78" stroke-width="1"/>
      <path d="M 189 86 L 193.5 27 L 196 23 L 198.5 27 L 203 86 M 190 84 L 199.5 56 M 202 84 L 192.5 56 M 186.5 33 L 205.5 33 M 189 40 L 203 40"
            fill="none" stroke="${gridCol}" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round"/>
      ${gridHousePipe}
      ${gridToPwBranch}
      ${solarHousePipe}
      ${solarPwPipe}
      ${pwHousePipe}
      ${evPipe}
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
      // Energy polls often return identical values; skip rebuilding the animated SVG (which also
      // restarts its SMIL animations) when the markup has not changed.
      const markup = buildEnergyFlowSvg(s, state.wcStats, state.settings.powerwall.showWallCharger);
      if (markup !== lastEnergySvgMarkup || !graphicEl.firstElementChild) {
        lastEnergySvgMarkup = markup;
        graphicEl.innerHTML = markup;
        if (document.hidden) setEnergySvgAnimationsPaused(true);
      }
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
    const isLightModal = !isEffectiveDarkAppearance();
    if (w && w.airQuality) {
      const a = w.airQuality;
      const meta = aqiMeta(a.usAqi, isLightModal);
      parts.push(`<div class="hazard-aqi-card" style="border-color:${meta.color}88;background:${meta.color}1A;"><div class="hazard-aqi-meta"><span class="hazard-aqi-label">AIR QUALITY</span><span class="hazard-aqi-cat">${escapeHtml(meta.label)}</span><span class="hazard-aqi-pm">PM2.5: ${escapeHtml(a.pm25.toFixed(1))} ug/m3 | PM10: ${escapeHtml(a.pm10.toFixed(1))} ug/m3</span></div><span class="hazard-aqi-val" style="color:${meta.color}">AQI ${escapeHtml(a.usAqi)}</span></div>`);
    }
    if (w && w.pollen) {
      const p = w.pollen;
      const pMeta = pollenLevelMeta(p.levelIdx, isLightModal);
      const grainsNote = (p.isMeasured && p.peakGrains != null) ? ` (${Math.round(p.peakGrains)} grains/m3)` : "";
      const summary = `Tree: ${pollenIndexLabel(p.treeIndex)} | Grass: ${pollenIndexLabel(p.grassIndex)} | Weed: ${pollenIndexLabel(p.weedIndex)}${grainsNote}`;
      parts.push(`<div class="hazard-aqi-card" style="border-color:${pMeta.color}88;background:${pMeta.color}1A;"><div class="hazard-aqi-meta"><span class="hazard-aqi-label">${p.isMeasured ? "POLLEN &amp; ALLERGENS (CAMS)" : "POLLEN &amp; ALLERGENS (SEASONAL EST.)"}</span><span class="hazard-aqi-cat">${escapeHtml(pMeta.label)} (Primary: ${escapeHtml(p.dominantType)})</span><span class="hazard-aqi-pm">${escapeHtml(summary)}</span></div><span class="hazard-aqi-val" style="color:${pMeta.color};font-size:18px;">Pollen ${escapeHtml(pMeta.short)}</span></div>`);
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

  function syncFontSettingsUi() {
    const pct = snapFontScale(state.settings.fontScalePercent || 100);
    const activeFont = normalizeFontFamily(state.settings.fontFamily);
    const rangeEl = document.getElementById("fontScaleRange");
    const valEl = document.getElementById("fontScaleVal");
    if (rangeEl) rangeEl.value = String(pct);
    if (valEl) valEl.textContent = `${pct}%`;
    document.querySelectorAll(".font-preset-chip").forEach((btn) => {
      btn.classList.toggle("active", Number(btn.dataset.scale) === pct);
    });
    document.querySelectorAll(".font-choice-chip").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.fontChoice === activeFont);
    });
  }

  function applyFontScalePercent(rawPct) {
    const val = snapFontScale(rawPct);
    state.settings.fontScalePercent = val;
    syncFontSettingsUi();
    saveSettings();
    applyDisplayState();
    renderLocations();
    renderCenterWeather();
  }

  function applyFontFamilyChoice(rawFont) {
    state.settings.fontFamily = normalizeFontFamily(rawFont);
    syncFontSettingsUi();
    saveSettings();
    applyDisplayState();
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
    syncFontSettingsUi();
    document.getElementById("fullScreenToggle").checked = Boolean(state.settings.fullScreen);
    document.getElementById("idleSelect").value = String(state.settings.idleReturnSeconds);
    document.getElementById("approxPrivacyToggle").checked = state.settings.approximateLocationPrivacy !== false;
    document.getElementById("allowIpFallbackToggle").checked = Boolean(state.settings.allowIpFallback);

    document.getElementById("chkSunrise").checked = Boolean(state.settings.metrics.sunrise);
    document.getElementById("chkFeels").checked = Boolean(state.settings.metrics.feels);
    document.getElementById("chkWind").checked = Boolean(state.settings.metrics.wind);
    document.getElementById("chkGusts").checked = state.settings.metrics.gusts !== false;
    document.getElementById("chkHumidity").checked = Boolean(state.settings.metrics.humidity);
    document.getElementById("chkVisibility").checked = state.settings.metrics.visibility !== false;
    document.getElementById("chkUv").checked = Boolean(state.settings.metrics.uv);
    document.getElementById("chkSunset").checked = Boolean(state.settings.metrics.sunset);
    document.getElementById("chkMoonPhase").checked = state.settings.metrics.moonPhase !== false;
    document.getElementById("chkPollen").checked = state.settings.metrics.pollen !== false;
    document.getElementById("chkSolarOutlook").checked = state.settings.metrics.solarOutlook !== false;
    document.getElementById("chkSunMoon").checked = state.settings.metrics.sunMoon !== false;
    document.getElementById("chkShowPrecipMap").checked = state.settings.showPrecipitationMap !== false;
    document.getElementById("chkLeaveMapZoomed").checked = state.settings.leaveMapZoomedIn !== false;
    document.getElementById("chkMapClouds").checked = state.settings.showMapClouds !== false;
    document.getElementById("chkMapWind").checked = state.settings.showMapWind === true;
    document.getElementById("chkRadarLoop").checked = state.settings.showRadarLoop !== false;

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
  document.getElementById("btnEditLocations").addEventListener("click", () => { setCitiesDrawerOpen(false); openSettings("locations"); });
  document.getElementById("citiesPullTab").addEventListener("click", () => setCitiesDrawerOpen(true));
  document.getElementById("btnCloseCitiesDrawer").addEventListener("click", () => setCitiesDrawerOpen(false));
  document.getElementById("citiesDrawerBackdrop").addEventListener("click", () => setCitiesDrawerOpen(false));
  let pullTouchStartX = null;
  document.getElementById("citiesPullTab").addEventListener("touchstart", (e) => {
    pullTouchStartX = e.touches && e.touches[0] ? e.touches[0].clientX : null;
  }, { passive: true });
  document.getElementById("citiesPullTab").addEventListener("touchmove", (e) => {
    if (pullTouchStartX !== null && e.touches && e.touches[0] && (e.touches[0].clientX - pullTouchStartX) > 18) {
      pullTouchStartX = null;
      setCitiesDrawerOpen(true);
    }
  }, { passive: true });
  window.addEventListener("resize", () => {
    if (lastRenderedMapArgs) {
      refreshAndDrawPrecipitationMap(lastRenderedMapArgs.slot, lastRenderedMapArgs.w, false);
    }
  });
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
      : (cur === "black" ? "light" : (cur === "light" ? "feels-like" : "dark"));
    saveSettings();
    applyDisplayState();
    renderCenterWeather();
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
  document.getElementById("themeSelect").addEventListener("change", (e) => {
    state.settings.theme = e.target.value;
    saveSettings();
    applyDisplayState();
    renderCenterWeather();
    if (state.pwStats) renderPowerwall();
  });
  document.getElementById("fullScreenToggle").addEventListener("change", (e) => {
    state.settings.fullScreen = e.target.checked;
    saveSettings();
    applyDisplayState();
    syncBrowserFullscreen(state.settings.fullScreen);
  });
  document.getElementById("use24HourToggle").addEventListener("change", (e) => { state.settings.use24Hour = e.target.checked; saveSettings(); renderClock(); renderCenterWeather(); });
  document.getElementById("fontScaleRange").addEventListener("input", (e) => {
    applyFontScalePercent(e.target.value);
  });
  document.getElementById("btnFontMinus").addEventListener("click", () => {
    applyFontScalePercent((state.settings.fontScalePercent || 100) - 5);
  });
  document.getElementById("btnFontPlus").addEventListener("click", () => {
    applyFontScalePercent((state.settings.fontScalePercent || 100) + 5);
  });
  document.querySelectorAll(".font-preset-chip").forEach((btn) => {
    btn.addEventListener("click", () => applyFontScalePercent(btn.dataset.scale));
  });
  document.querySelectorAll(".font-choice-chip").forEach((btn) => {
    btn.addEventListener("click", () => applyFontFamilyChoice(btn.dataset.fontChoice));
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

  const metricMap = {
    chkSunrise: "sunrise",
    chkFeels: "feels",
    chkWind: "wind",
    chkGusts: "gusts",
    chkHumidity: "humidity",
    chkVisibility: "visibility",
    chkUv: "uv",
    chkSunset: "sunset",
    chkMoonPhase: "moonPhase",
    chkPollen: "pollen",
    chkSolarOutlook: "solarOutlook",
    chkSunMoon: "sunMoon"
  };
  Object.entries(metricMap).forEach(([id, key]) => {
    document.getElementById(id).addEventListener("change", (e) => {
      state.settings.metrics[key] = e.target.checked;
      saveSettings();
      renderCenterWeather();
    });
  });

  const toggleMapClouds = () => {
    state.settings.showMapClouds = !(state.settings.showMapClouds !== false);
    saveSettings();
    if (lastRenderedMapArgs) {
      syncMapOverlayControlsUi(lastRenderedMapArgs.w);
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
    }
  };
  const toggleMapWind = () => {
    state.settings.showMapWind = !state.settings.showMapWind;
    saveSettings();
    if (lastRenderedMapArgs) {
      syncMapOverlayControlsUi(lastRenderedMapArgs.w);
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
      syncWindAnimationLoop();
    }
  };
  document.getElementById("btnMapClouds").addEventListener("click", toggleMapClouds);
  document.getElementById("btnMapWind").addEventListener("click", toggleMapWind);
  document.getElementById("chkShowPrecipMap").addEventListener("change", (e) => {
    state.settings.showPrecipitationMap = e.target.checked;
    saveSettings();
    renderCenterWeather();
  });
  document.getElementById("chkLeaveMapZoomed").addEventListener("change", (e) => {
    if (mapZoomIdleTimer) { clearTimeout(mapZoomIdleTimer); mapZoomIdleTimer = 0; }
    state.settings.leaveMapZoomedIn = e.target.checked;
    if (e.target.checked) {
      state.settings.savedMapZoom = Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM));
      saveSettings();
    } else {
      state.settings.savedMapZoom = DEFAULT_MAP_ZOOM;
      const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
      mapViewport = { locationId: slot ? slot.id : "", lat: null, lon: null, zoom: DEFAULT_MAP_ZOOM };
      saveSettings();
      if (lastRenderedMapArgs) {
        refreshAndDrawPrecipitationMap(lastRenderedMapArgs.slot, lastRenderedMapArgs.w, false);
      }
    }
  });
  document.getElementById("chkMapClouds").addEventListener("change", (e) => {
    state.settings.showMapClouds = e.target.checked;
    saveSettings();
    if (lastRenderedMapArgs) {
      syncMapOverlayControlsUi(lastRenderedMapArgs.w);
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
    }
  });
  document.getElementById("chkMapWind").addEventListener("change", (e) => {
    state.settings.showMapWind = e.target.checked;
    saveSettings();
    if (lastRenderedMapArgs) {
      syncMapOverlayControlsUi(lastRenderedMapArgs.w);
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
      syncWindAnimationLoop();
    }
  });
  document.getElementById("chkRadarLoop").addEventListener("change", (e) => {
    state.settings.showRadarLoop = e.target.checked;
    saveSettings();
    if (!e.target.checked) stopRadarLoopTimer();
    if (lastRenderedMapArgs) {
      updateRadarHeaderAndLoopUi(lastResolvedMapState);
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
      syncRadarLoopTimer();
    }
  });
  document.getElementById("btnRadarPlay").addEventListener("click", () => {
    isRadarLoopPlaying = !isRadarLoopPlaying;
    updateRadarHeaderAndLoopUi(lastResolvedMapState);
    if (isRadarLoopPlaying) syncRadarLoopTimer();
    else stopRadarLoopTimer();
  });
  document.getElementById("radarScrubTrack").addEventListener("click", (e) => {
    const btn = e.target && typeof e.target.closest === "function" ? e.target.closest(".radar-scrub-seg") : null;
    if (!btn) return;
    isRadarLoopPlaying = false;
    activeRadarFrameIdx = Number(btn.dataset.frameIdx) || 0;
    stopRadarLoopTimer();
    updateRadarHeaderAndLoopUi(lastResolvedMapState);
    if (lastRenderedMapArgs) {
      drawPrecipitationMapCanvas(lastRenderedMapArgs.w, lastResolvedMapState, isEffectiveDarkAppearance(), ((performance.now() / 1000) % 2.3) / 2.3);
    }
  });

  // Interactive Pan, Wheel Zoom, Pinch Zoom & Buttons on #precipMapCanvas
  (() => {
    const canvas = document.getElementById("precipMapCanvas");
    if (!canvas) return;
    const activePointers = new Map();
    let lastPanCenter = null;
    let lastPinchDist = null;

    const ensureViewportSeeded = () => {
      const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
      if (mapViewport.lat === null || mapViewport.lon === null) {
        mapViewport.lat = slot ? slot.latitude : 37.7749;
        mapViewport.lon = slot ? slot.longitude : -122.4194;
      }
    };

    canvas.addEventListener("pointerdown", (e) => {
      canvas.setPointerCapture(e.pointerId);
      activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      lastPanCenter = null;
      lastPinchDist = null;
    });

    canvas.addEventListener("pointermove", (e) => {
      if (!activePointers.has(e.pointerId)) return;
      activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      ensureViewportSeeded();
      const pts = Array.from(activePointers.values());
      if (pts.length === 1) {
        if (lastPanCenter) {
          const dx = pts[0].x - lastPanCenter.x;
          const dy = pts[0].y - lastPanCenter.y;
          const wx = lonToWorldPx(mapViewport.lon, mapViewport.zoom) - dx;
          const wy = latToWorldPx(mapViewport.lat, mapViewport.zoom) - dy;
          mapViewport.lon = worldPxToLon(wx, mapViewport.zoom);
          mapViewport.lat = worldPxToLat(wy, mapViewport.zoom);
          scheduleMapViewportFetch();
        }
        lastPanCenter = { x: pts[0].x, y: pts[0].y };
      } else if (pts.length >= 2) {
        const cx = (pts[0].x + pts[1].x) * 0.5;
        const cy = (pts[0].y + pts[1].y) * 0.5;
        const dist = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
        if (lastPanCenter) {
          const dx = cx - lastPanCenter.x;
          const dy = cy - lastPanCenter.y;
          const wx = lonToWorldPx(mapViewport.lon, mapViewport.zoom) - dx;
          const wy = latToWorldPx(mapViewport.lat, mapViewport.zoom) - dy;
          mapViewport.lon = worldPxToLon(wx, mapViewport.zoom);
          mapViewport.lat = worldPxToLat(wy, mapViewport.zoom);
        }
        if (lastPinchDist && lastPinchDist > 8 && dist > 8) {
          mapViewport.zoom = Math.max(4, Math.min(10, mapViewport.zoom + Math.log2(dist / lastPinchDist)));
        }
        lastPanCenter = { x: cx, y: cy };
        lastPinchDist = dist;
        scheduleMapViewportFetch();
      }
    });

    const endPtr = (e) => {
      activePointers.delete(e.pointerId);
      lastPanCenter = null;
      lastPinchDist = null;
    };
    canvas.addEventListener("pointerup", endPtr);
    canvas.addEventListener("pointercancel", endPtr);

    canvas.addEventListener("wheel", (e) => {
      e.preventDefault();
      ensureViewportSeeded();
      const step = e.deltaY < 0 ? 0.45 : -0.45;
      mapViewport.zoom = Math.max(4, Math.min(10, mapViewport.zoom + step));
      scheduleMapViewportFetch();
    }, { passive: false });

    document.getElementById("btnMapZoomIn").addEventListener("click", () => {
      ensureViewportSeeded();
      mapViewport.zoom = Math.max(4, Math.min(10, mapViewport.zoom + 0.65));
      scheduleMapViewportFetch();
    });
    document.getElementById("btnMapZoomOut").addEventListener("click", () => {
      ensureViewportSeeded();
      mapViewport.zoom = Math.max(4, Math.min(10, mapViewport.zoom - 0.65));
      scheduleMapViewportFetch();
    });
    document.getElementById("btnMapRecenter").addEventListener("click", () => {
      if (mapZoomIdleTimer) { clearTimeout(mapZoomIdleTimer); mapZoomIdleTimer = 0; }
      const slot = lastRenderedMapArgs ? lastRenderedMapArgs.slot : null;
      const isPanned = Boolean(
        slot && (
          (mapViewport.lat !== null && Math.abs(mapViewport.lat - slot.latitude) > 0.04) ||
          (mapViewport.lon !== null && Math.abs(mapViewport.lon - slot.longitude) > 0.04)
        )
      );
      const keepZoom = state.settings.leaveMapZoomedIn !== false && isPanned;
      if (!keepZoom && state.settings.leaveMapZoomedIn !== false) {
        state.settings.savedMapZoom = DEFAULT_MAP_ZOOM;
        saveSettings();
      }
      mapViewport = {
        locationId: slot ? slot.id : "",
        lat: null,
        lon: null,
        zoom: keepZoom ? Math.max(4, Math.min(10, Number(mapViewport.zoom) || DEFAULT_MAP_ZOOM)) : DEFAULT_MAP_ZOOM
      };
      scheduleMapViewportFetch();
    });
  })();

  function setEnergySvgAnimationsPaused(paused) {
    const svg = document.querySelector("#pwEnergyGraphic svg");
    if (!svg) return;
    try {
      if (paused && typeof svg.pauseAnimations === "function") svg.pauseAnimations();
      else if (!paused && typeof svg.unpauseAnimations === "function") svg.unpauseAnimations();
    } catch {}
  }

  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      stopPolling();
      stopWindAnimationLoop();
      stopRadarLoopTimer();
      setEnergySvgAnimationsPaused(true);
      if (state.clockTimer) { clearTimeout(state.clockTimer); state.clockTimer = null; }
    } else {
      setEnergySvgAnimationsPaused(false);
      scheduleNextClockTick();
      refreshAll(false);
      restartPolling();
      syncWindAnimationLoop();
      syncRadarLoopTimer();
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
