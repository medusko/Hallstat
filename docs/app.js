(() => {
  const STORAGE_KEY = "hallstat_web_settings_v1";

  const DEFAULT_CUSTOM = [
    { index: 1, name: "San Francisco", region: "California, US", latitude: 37.7749, longitude: -122.4194 },
    { index: 2, name: "New York", region: "New York, US", latitude: 40.7128, longitude: -74.0060 },
    { index: 3, name: "Tokyo", region: "Japan", latitude: 35.6762, longitude: 139.6503 },
    { index: 4, name: "Hallstatt", region: "Upper Austria, AT", latitude: 47.5622, longitude: 13.6493 }
  ];

  const defaultSettings = {
    theme: "dark",
    unit: "F",
    feed: "open-meteo",
    idleReturnSeconds: 60,
    customLocations: DEFAULT_CUSTOM,
    powerwall: {
      mode: "demo",
      proxyUrl: "",
      gatewayHost: "",
      gatewayEmail: "",
      gatewayPassword: ""
    }
  };

  function loadSettings() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return structuredClone(defaultSettings);
      const parsed = JSON.parse(raw);
      return {
        ...structuredClone(defaultSettings),
        ...parsed,
        customLocations: Array.isArray(parsed.customLocations) && parsed.customLocations.length === 4
          ? parsed.customLocations
          : structuredClone(DEFAULT_CUSTOM),
        powerwall: { ...defaultSettings.powerwall, ...(parsed.powerwall || {}) }
      };
    } catch {
      return structuredClone(defaultSettings);
    }
  }

  function saveSettings() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state.settings));
    } catch {}
  }

  const state = {
    settings: loadSettings(),
    locations: [],
    weatherBySlot: {},
    selectedSlot: 0,
    editingSlot: 1,
    idleRemaining: 0,
    idleTimer: null,
    cachedGatewayToken: "",
    pwStats: null
  };

  state.locations = [
    { index: 0, isCurrent: true, name: "Current Location", region: "Detecting...", latitude: 37.7749, longitude: -122.4194 },
    ...state.settings.customLocations.map((c, idx) => ({ ...c, index: idx + 1, isCurrent: false }))
  ];

  // Weather Helpers
  function wmoLabel(code) {
    const map = {
      0: "Clear Sky", 1: "Mostly Clear", 2: "Partly Cloudy", 3: "Overcast",
      45: "Foggy", 48: "Foggy", 51: "Drizzle", 53: "Drizzle", 55: "Drizzle",
      61: "Light Rain", 63: "Rain", 65: "Heavy Rain", 71: "Light Snow",
      73: "Snow", 75: "Heavy Snow", 80: "Showers", 81: "Showers", 82: "Heavy Showers",
      95: "Thunderstorm", 96: "Storm & Hail", 99: "Storm & Hail"
    };
    return map[code] || "Partly Cloudy";
  }

  function wmoIcon(code) {
    if (code === 0 || code === 1) return "☀️";
    if (code === 2) return "⛅";
    if (code === 3) return "☁️";
    if (code === 45 || code === 48) return "🌫️";
    if (code >= 51 && code <= 67) return "🌧️";
    if (code >= 71 && code <= 77) return "❄️";
    if (code >= 80 && code <= 82) return "🌦️";
    if (code >= 85 && code <= 86) return "🌨️";
    if (code >= 95) return "⛈️";
    return "⛅";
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
    return state.settings.unit === "F"
      ? `${Math.round(mph)} mph`
      : `${Math.round(mph * 1.60934)} km/h`;
  }

  function fmtHour(iso) {
    const part = iso.split("T")[1] || "";
    const h = parseInt(part.slice(0, 2), 10);
    if (Number.isNaN(h)) return part.slice(0, 5);
    const suffix = h >= 12 ? "PM" : "AM";
    const hr12 = h % 12 === 0 ? 12 : h % 12;
    return `${hr12} ${suffix}`;
  }

  function fmtClockTime(iso) {
    const part = iso.split("T")[1] || "";
    const h = parseInt(part.slice(0, 2), 10);
    const m = part.slice(3, 5) || "00";
    if (Number.isNaN(h)) return part.slice(0, 5);
    const suffix = h >= 12 ? "PM" : "AM";
    const hr12 = h % 12 === 0 ? 12 : h % 12;
    return `${hr12}:${m} ${suffix}`;
  }

  function fmtDayName(dateStr, idx) {
    if (idx === 0) return "Today";
    const d = new Date(`${dateStr}T12:00:00`);
    return d.toLocaleDateString("en-US", { weekday: "short" });
  }

  async function resolveCurrentLocation() {
    if (navigator.geolocation) {
      try {
        const pos = await new Promise((resolve, reject) => {
          navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 3500, maximumAge: 300000 });
        });
        const lat = pos.coords.latitude;
        const lon = pos.coords.longitude;
        const revRes = await fetch(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${lat}&longitude=${lon}&localityLanguage=en`);
        const rev = await revRes.json();
        const name = rev.city || rev.locality || "Current Location";
        const region = [rev.principalSubdivision, rev.countryCode].filter(Boolean).join(", ");
        return { index: 0, isCurrent: true, name, region, latitude: lat, longitude: lon };
      } catch {}
    }

    try {
      const geoRes = await fetch("https://get.geojs.io/v1/ip/geo.json");
      const geo = await geoRes.json();
      const lat = parseFloat(geo.latitude);
      const lon = parseFloat(geo.longitude);
      if (!Number.isNaN(lat) && !Number.isNaN(lon)) {
        return {
          index: 0,
          isCurrent: true,
          name: geo.city || "Current Location",
          region: [geo.region, geo.country_code].filter(Boolean).join(", ") || "IP Location",
          latitude: lat,
          longitude: lon
        };
      }
    } catch {}

    return { index: 0, isCurrent: true, name: "San Francisco", region: "California, US", latitude: 37.7749, longitude: -122.4194 };
  }

  async function fetchWeatherForSlot(slot) {
    const url = `https://api.open-meteo.com/v1/forecast?latitude=${slot.latitude.toFixed(4)}&longitude=${slot.longitude.toFixed(4)}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=7`;
    const res = await fetch(url);
    const data = await res.json();
    let providerLabel = "Open-Meteo";

    if (state.settings.feed === "noaa" && slot.latitude >= 18 && slot.latitude <= 72 && slot.longitude >= -172 && slot.longitude <= -64) {
      try {
        const ptRes = await fetch(`https://api.weather.gov/points/${slot.latitude.toFixed(4)},${slot.longitude.toFixed(4)}`);
        if (ptRes.ok) {
          const pt = await ptRes.json();
          if (pt.properties && pt.properties.gridId) {
            providerLabel = `NOAA ${pt.properties.gridId}`;
          }
        }
      } catch {}
    }

    const cur = data.current;
    const hr = data.hourly;
    const dy = data.daily;
    const hourPrefix = (cur.time || "").slice(0, 13);
    let startIdx = hr.time.findIndex((t) => t.startsWith(hourPrefix));
    if (startIdx < 0) startIdx = 0;

    const hourly = [];
    for (let i = startIdx; i < Math.min(startIdx + 18, hr.time.length); i++) {
      hourly.push({
        timeLabel: i === startIdx ? "Now" : fmtHour(hr.time[i]),
        tempF: hr.temperature_2m[i],
        weatherCode: hr.weather_code[i],
        precipProb: hr.precipitation_probability[i] || 0,
        isNow: i === startIdx
      });
    }

    const daily = [];
    for (let i = 0; i < Math.min(6, dy.time.length); i++) {
      daily.push({
        dayLabel: fmtDayName(dy.time[i], i),
        weatherCode: dy.weather_code[i],
        lowF: dy.temperature_2m_min[i],
        highF: dy.temperature_2m_max[i],
        precipProb: dy.precipitation_probability_max[i] || 0
      });
    }

    return {
      tempF: cur.temperature_2m,
      feelsLikeF: cur.apparent_temperature,
      humidity: cur.relative_humidity_2m,
      windMph: cur.wind_speed_10m,
      windCard: cardinal(cur.wind_direction_10m || 0),
      uvIndex: dy.uv_index_max ? dy.uv_index_max[0] : 0,
      highF: dy.temperature_2m_max[0],
      lowF: dy.temperature_2m_min[0],
      sunset: dy.sunset ? fmtClockTime(dy.sunset[0]) : "--",
      weatherCode: cur.weather_code,
      conditionLabel: wmoLabel(cur.weather_code),
      providerLabel,
      hourly,
      daily
    };
  }

  async function refreshAllWeather() {
    const current = await resolveCurrentLocation();
    state.locations[0] = current;
    renderLocations();

    const results = await Promise.all(
      state.locations.map(async (slot) => {
        try {
          const w = await fetchWeatherForSlot(slot);
          return [slot.index, w];
        } catch {
          return [slot.index, null];
        }
      })
    );
    for (const [idx, w] of results) {
      if (w) state.weatherBySlot[idx] = w;
    }
    renderLocations();
    renderCenterWeather();
  }

  // Powerwall Telemetry (Sign convention matches Tesla Gateway /api/meters/aggregates)
  // battery.instant_power > 0 => discharging, < 0 => charging
  // site.instant_power > 0 => importing from grid, < 0 => exporting to grid
  function derivePowerwallStats(soeObj, aggObj, gridObj, opObj, mode, sourceLabel) {
    const pct = Math.max(0, Math.min(100, Number(soeObj.percentage ?? 0)));
    const reserve = opObj && opObj.backup_reserve_percent != null
      ? Math.max(0, Math.min(100, Number(opObj.backup_reserve_percent)))
      : 20;
    const gridKw = Number(aggObj.site?.instant_power ?? 0) / 1000;
    const batteryKw = Number(aggObj.battery?.instant_power ?? 0) / 1000;
    const houseKw = Math.max(0, Number(aggObj.load?.instant_power ?? 0) / 1000);
    const solarKw = Math.max(0, Number(aggObj.solar?.instant_power ?? 0) / 1000);
    const gridConnected = gridObj && gridObj.grid_status
      ? !String(gridObj.grid_status).toLowerCase().includes("island")
      : true;

    let activity = "Holding reserve on standby";
    let accent = "var(--accent)";
    if (!gridConnected) {
      activity = "Running on off-grid backup";
      accent = "var(--danger)";
    } else if (batteryKw < -0.1 && solarKw > 0.2) {
      activity = `Charging from solar (+${Math.abs(batteryKw).toFixed(2)} kW)`;
      accent = "var(--solar)";
    } else if (batteryKw < -0.1) {
      activity = `Charging from grid (+${Math.abs(batteryKw).toFixed(2)} kW)`;
      accent = "var(--grid)";
    } else if (batteryKw > 0.1) {
      activity = `Discharging to home (${batteryKw.toFixed(2)} kW)`;
      accent = "var(--battery)";
    } else if (gridKw < -0.1) {
      activity = `Exporting excess solar (${Math.abs(gridKw).toFixed(2)} kW)`;
      accent = "var(--solar)";
    }

    const selfPowered = houseKw > 0.05
      ? Math.max(0, Math.min(100, Math.round((1 - Math.max(0, gridKw) / houseKw) * 100)))
      : 100;

    return {
      batteryPercent: pct,
      reservePercent: reserve,
      houseKw,
      solarKw,
      batteryKw,
      gridKw,
      gridConnected,
      voltageV: aggObj.site?.instant_average_voltage || null,
      frequencyHz: aggObj.site?.frequency || null,
      selfPowered,
      activity,
      accent,
      mode,
      sourceLabel,
      error: null
    };
  }

  function buildDemoPowerwall() {
    const now = new Date();
    const hour = now.getHours() + now.getMinutes() / 60;
    const ripple = Math.sin(Date.now() / 6000) * 0.14;
    const solarRaw = (hour >= 6.5 && hour <= 18.5)
      ? Math.sin(((hour - 6.5) / 12) * Math.PI) * 5.6
      : 0;
    const solarKw = Math.max(0, solarRaw + ripple * 0.5);
    const houseKw = Math.max(0.65, 1.85 + Math.sin(hour * 0.55) * 0.65 + ripple);
    const balance = solarKw - houseKw;
    let batteryKw = 0;
    let gridKw = 0;
    let pct = 64;

    if (balance >= 0) {
      const cap = Math.min(3.6, balance * 0.72);
      batteryKw = -cap;
      gridKw = -(balance - cap);
      pct = Math.max(30, Math.min(96, 58 + Math.max(0, hour - 6.5) * 3.8));
    } else {
      const deficit = -balance;
      batteryKw = Math.min(3.2, deficit * 0.92);
      gridKw = Math.max(0, deficit - batteryKw);
      pct = hour >= 18
        ? Math.max(28, Math.min(88, 86 - (hour - 18) * 4.5))
        : Math.max(26, Math.min(58, 52 - Math.max(0, 6.5 - hour) * 2.5));
    }

    return derivePowerwallStats(
      { percentage: pct },
      {
        site: { instant_power: gridKw * 1000, instant_average_voltage: 241.2 + ripple, frequency: 60.0 },
        battery: { instant_power: batteryKw * 1000 },
        load: { instant_power: houseKw * 1000 },
        solar: { instant_power: solarKw * 1000 }
      },
      { grid_status: "SystemGridConnected" },
      { backup_reserve_percent: 20 },
      "demo",
      "Simulated Powerwall"
    );
  }

  async function fetchPowerwallStats(pwCfg = state.settings.powerwall) {
    if (pwCfg.mode === "demo") {
      return buildDemoPowerwall();
    }

    if (pwCfg.mode === "proxy") {
      const base = (pwCfg.proxyUrl || "").trim().replace(/\/+$/, "");
      if (!base) {
        return { error: "Set Proxy Base URL in Settings.", sourceLabel: "Proxy not configured", mode: "proxy" };
      }
      try {
        const unified = await fetch(`${base}/api/powerwall/status`);
        if (unified.ok) {
          const j = await unified.json();
          if (j.soe && j.aggregates) {
            return derivePowerwallStats(j.soe, j.aggregates, j.grid_status, j.operation, "proxy", `Proxy ${base.replace(/^https?:\/\//, "")}`);
          }
        }
      } catch {}

      try {
        const [soeRes, aggRes] = await Promise.all([
          fetch(`${base}/soe`),
          fetch(`${base}/aggregates`)
        ]);
        if (soeRes.ok && aggRes.ok) {
          return derivePowerwallStats(await soeRes.json(), await aggRes.json(), null, null, "proxy", `pypowerwall ${base.replace(/^https?:\/\//, "")}`);
        }
      } catch {}

      return { error: `Unable to reach proxy at ${base}.`, sourceLabel: base, mode: "proxy" };
    }

    // Direct gateway HTTPS (note: browsers often require accepting the self-signed cert or using hallstat_server.py)
    const host = (pwCfg.gatewayHost || "").trim().replace(/^https?:\/\//, "").replace(/\/+$/, "");
    if (!host) {
      return { error: "Enter Gateway IP in Settings.", sourceLabel: "Gateway not configured", mode: "gateway" };
    }
    try {
      const headers = { Accept: "application/json" };
      if (!state.cachedGatewayToken && pwCfg.gatewayPassword) {
        const loginRes = await fetch(`https://${host}/api/login/Basic`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            username: "customer",
            password: pwCfg.gatewayPassword,
            email: pwCfg.gatewayEmail || "owner@local.lan",
            force_sm_off: false
          })
        });
        if (loginRes.ok) {
          const loginData = await loginRes.json();
          state.cachedGatewayToken = loginData.token || "";
        }
      }
      if (state.cachedGatewayToken) {
        headers.Authorization = `Bearer ${state.cachedGatewayToken}`;
      }
      const [soeRes, aggRes] = await Promise.all([
        fetch(`https://${host}/api/system_status/soe`, { headers }),
        fetch(`https://${host}/api/meters/aggregates`, { headers })
      ]);
      if (!soeRes.ok || !aggRes.ok) {
        throw new Error(`HTTP ${soeRes.status}/${aggRes.status}`);
      }
      return derivePowerwallStats(await soeRes.json(), await aggRes.json(), null, null, "gateway", `Gateway ${host}`);
    } catch {
      return {
        error: `Blocked by browser CORS/TLS or unreachable at ${host}. Run server/hallstat_server.py as a local proxy.`,
        sourceLabel: host,
        mode: "gateway"
      };
    }
  }

  async function refreshPowerwall() {
    state.pwStats = await fetchPowerwallStats();
    renderPowerwall();
  }

  // Idle return timer
  function selectLocation(index) {
    state.selectedSlot = index;
    renderLocations();
    renderCenterWeather();
    if (index === 0) {
      clearIdleTimer();
    } else {
      resetIdleTimer();
    }
  }

  function clearIdleTimer() {
    if (state.idleTimer) clearInterval(state.idleTimer);
    state.idleTimer = null;
    state.idleRemaining = 0;
    document.getElementById("idlePill").classList.add("hidden");
  }

  function resetIdleTimer() {
    if (state.idleTimer) clearInterval(state.idleTimer);
    const configured = Number(state.settings.idleReturnSeconds || 0);
    if (configured <= 0 || state.selectedSlot === 0) {
      clearIdleTimer();
      return;
    }
    state.idleRemaining = configured;
    const pill = document.getElementById("idlePill");
    const countEl = document.getElementById("idleCountdown");
    countEl.textContent = String(state.idleRemaining);
    pill.classList.remove("hidden");

    state.idleTimer = setInterval(() => {
      state.idleRemaining -= 1;
      if (state.idleRemaining <= 0) {
        selectLocation(0);
      } else {
        countEl.textContent = String(state.idleRemaining);
      }
    }, 1000);
  }

  // Renderers
  function renderClock() {
    const now = new Date();
    document.getElementById("clockTime").textContent = now.toLocaleTimeString("en-US", {
      hour: "numeric",
      minute: "2-digit"
    });
    document.getElementById("clockDate").textContent = now.toLocaleDateString("en-US", {
      weekday: "short",
      month: "short",
      day: "numeric"
    });
  }

  function applyThemeAndUnit() {
    document.documentElement.setAttribute("data-theme", state.settings.theme);
    document.getElementById("btnTheme").textContent = state.settings.theme === "dark" ? "☀" : "☾";
    document.getElementById("btnUnit").textContent = `°${state.settings.unit}`;
  }

  function renderLocations() {
    const list = document.getElementById("locationsList");
    list.innerHTML = "";
    state.locations.forEach((slot) => {
      const w = state.weatherBySlot[slot.index];
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `location-card${slot.index === state.selectedSlot ? " selected" : ""}${slot.isCurrent ? " is-current" : ""}`;
      const tag = slot.isCurrent ? "CURRENT" : (slot.region || "").split(",")[0].trim().toUpperCase();
      btn.innerHTML = `
        <div class="loc-left">
          <span class="loc-tag">${tag || "SAVED"}</span>
          <span class="loc-name">${slot.name}</span>
          <span class="loc-cond">${w ? w.conditionLabel : "Loading..."}</span>
        </div>
        <div class="loc-right">
          <div class="loc-temp-row">
            <span class="loc-icon">${w ? wmoIcon(w.weatherCode) : "⏳"}</span>
            <span class="loc-temp">${w ? fmtTemp(w.tempF) : "--"}</span>
          </div>
          <span class="loc-hl">${w ? `H:${fmtTemp(w.highF)} L:${fmtTemp(w.lowF)}` : "--"}</span>
        </div>
      `;
      btn.addEventListener("click", () => selectLocation(slot.index));
      list.appendChild(btn);
    });
  }

  function renderCenterWeather() {
    const slot = state.locations[state.selectedSlot] || state.locations[0];
    const w = state.weatherBySlot[slot.index] || state.weatherBySlot[0];
    document.getElementById("heroCity").textContent = slot.name;
    if (!w) return;

    document.getElementById("heroProvider").textContent = w.providerLabel;
    document.getElementById("heroSubtitle").textContent = `${slot.isCurrent ? "Current Location" : slot.region}  •  H:${fmtTemp(w.highF)}  L:${fmtTemp(w.lowF)}`;
    document.getElementById("heroIcon").textContent = wmoIcon(w.weatherCode);
    document.getElementById("heroTemp").textContent = fmtTemp(w.tempF);
    document.getElementById("heroCondition").textContent = w.conditionLabel;

    document.getElementById("mFeels").textContent = fmtTemp(w.feelsLikeF);
    document.getElementById("mWind").textContent = `${fmtWind(w.windMph)} ${w.windCard}`;
    document.getElementById("mHumidity").textContent = `${Math.round(w.humidity)}%`;
    document.getElementById("mUv").textContent = String(Math.round(w.uvIndex));
    document.getElementById("mSunset").textContent = w.sunset;

    const hourlyEl = document.getElementById("hourlyRow");
    hourlyEl.innerHTML = w.hourly.map((h) => `
      <div class="hourly-tile${h.isNow ? " now" : ""}">
        <span class="hr-time">${h.timeLabel}</span>
        <span class="hr-icon">${wmoIcon(h.weatherCode)}</span>
        <span class="hr-temp">${fmtTemp(h.tempF)}</span>
        <span class="hr-precip">${h.precipProb > 0 ? `${h.precipProb}%` : "--"}</span>
      </div>
    `).join("");

    const minAll = Math.min(...w.daily.map((d) => d.lowF));
    const maxAll = Math.max(...w.daily.map((d) => d.highF));
    const span = Math.max(1, maxAll - minAll);

    const dailyEl = document.getElementById("dailyList");
    dailyEl.innerHTML = w.daily.map((d) => {
      const leftPct = Math.max(0, Math.min(90, ((d.lowF - minAll) / span) * 100));
      const widthPct = Math.max(8, Math.min(100 - leftPct, ((d.highF - d.lowF) / span) * 100));
      return `
        <div class="daily-row">
          <span class="day-name">${d.dayLabel}</span>
          <span class="day-icon-wrap">${wmoIcon(d.weatherCode)} ${d.precipProb > 0 ? `${d.precipProb}%` : ""}</span>
          <span class="day-low">${fmtTemp(d.lowF)}</span>
          <div class="temp-bar-track"><div class="temp-bar-fill" style="left:${leftPct}%;width:${widthPct}%"></div></div>
          <span class="day-high">${fmtTemp(d.highF)}</span>
        </div>
      `;
    }).join("");
  }

  function renderPowerwall() {
    const s = state.pwStats;
    if (!s) return;

    const badge = document.getElementById("modeBadge");
    const badgeText = document.getElementById("modeBadgeText");
    badge.className = "status-pill";
    if (s.error) {
      badge.classList.add("error");
      badgeText.textContent = "OFFLINE";
    } else if (s.mode === "demo") {
      badgeText.textContent = "DEMO";
    } else {
      badge.classList.add("live");
      badgeText.textContent = s.mode === "proxy" ? "PROXY" : "LAN LIVE";
    }

    const gridBadge = document.getElementById("pwGridBadge");
    if (s.error) {
      document.getElementById("pwPercent").textContent = "--%";
      document.getElementById("pwBarFill").style.width = "0%";
      document.getElementById("pwActivityText").textContent = s.error;
      document.getElementById("pwActivityDot").style.background = "var(--danger)";
      gridBadge.textContent = "Offline";
      gridBadge.classList.add("offline");
      document.getElementById("pwSourceLabel").textContent = s.sourceLabel;
      return;
    }

    document.getElementById("pwPercent").textContent = `${Math.round(s.batteryPercent)}%`;
    document.getElementById("pwReserve").textContent = `Reserve ${Math.round(s.reservePercent)}%`;
    document.getElementById("pwBarFill").style.width = `${s.batteryPercent}%`;
    document.getElementById("pwReserveMark").style.left = `${s.reservePercent}%`;
    document.getElementById("pwActivityText").textContent = s.activity;
    document.getElementById("pwActivityDot").style.background = s.accent;
    gridBadge.textContent = s.gridConnected ? "Grid Connected" : "Off-Grid Islanded";
    gridBadge.classList.toggle("offline", !s.gridConnected);

    document.getElementById("pwHouseVal").textContent = s.houseKw.toFixed(2);
    document.getElementById("pwSolarVal").textContent = s.solarKw.toFixed(2);
    document.getElementById("pwSolarSub").textContent = s.solarKw > 0.05 ? "Generating" : "Idle";
    document.getElementById("pwBatteryVal").textContent = Math.abs(s.batteryKw).toFixed(2);
    document.getElementById("pwBatterySub").textContent = s.batteryKw < -0.05 ? "Charging" : (s.batteryKw > 0.05 ? "Discharging" : "Standby");
    document.getElementById("pwGridVal").textContent = Math.abs(s.gridKw).toFixed(2);
    document.getElementById("pwGridSub").textContent = s.gridKw > 0.05 ? "Pulling" : (s.gridKw < -0.05 ? "Exporting" : "Balanced");

    document.getElementById("pwSelfPowered").textContent = `${s.selfPowered}%`;
    document.getElementById("pwSelfBar").style.width = `${s.selfPowered}%`;
    document.getElementById("pwSourceLabel").textContent = s.sourceLabel;
    document.getElementById("pwElecMeta").textContent = (s.voltageV && s.frequencyHz)
      ? `${Math.round(s.voltageV)}V • ${s.frequencyHz.toFixed(1)}Hz`
      : "--";
  }

  // Settings Modal Wiring
  const settingsModal = document.getElementById("settingsModal");
  const aboutModal = document.getElementById("aboutModal");

  function openSettings(tab = "locations") {
    switchTab(tab);
    renderSlotPicker();
    document.getElementById("pwModeSelect").value = state.settings.powerwall.mode;
    document.getElementById("pwProxyUrl").value = state.settings.powerwall.proxyUrl || "";
    document.getElementById("pwGatewayHost").value = state.settings.powerwall.gatewayHost || "";
    document.getElementById("pwGatewayEmail").value = state.settings.powerwall.gatewayEmail || "";
    document.getElementById("pwGatewayPassword").value = state.settings.powerwall.gatewayPassword || "";
    document.getElementById("pwTestMsg").textContent = "";
    updatePowerwallFieldVisibility();

    document.getElementById("feedSelect").value = state.settings.feed;
    document.getElementById("unitSelect").value = state.settings.unit;
    document.getElementById("themeSelect").value = state.settings.theme;
    document.getElementById("idleSelect").value = String(state.settings.idleReturnSeconds);
    settingsModal.classList.remove("hidden");
  }

  function switchTab(tabName) {
    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tabName));
    document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${tabName}`));
  }

  function updatePowerwallFieldVisibility() {
    const mode = document.getElementById("pwModeSelect").value;
    document.getElementById("pwProxyFields").classList.toggle("hidden", mode !== "proxy");
    document.getElementById("pwGatewayFields").classList.toggle("hidden", mode !== "gateway");
  }

  function renderSlotPicker() {
    const row = document.getElementById("slotPickerRow");
    row.innerHTML = "";
    state.locations.slice(1).forEach((slot) => {
      const chip = document.createElement("button");
      chip.type = "button";
      chip.className = `slot-chip${slot.index === state.editingSlot ? " active" : ""}`;
      chip.innerHTML = `<small>SLOT ${slot.index + 1}</small><span>${slot.name}</span>`;
      chip.addEventListener("click", () => {
        state.editingSlot = slot.index;
        renderSlotPicker();
        document.getElementById("citySearchInput").value = "";
        document.getElementById("citySearchResults").innerHTML = "";
      });
      row.appendChild(chip);
    });
  }

  let searchTimeout = null;
  document.getElementById("citySearchInput").addEventListener("input", (e) => {
    const q = e.target.value.trim();
    clearTimeout(searchTimeout);
    const resultsEl = document.getElementById("citySearchResults");
    if (q.length < 2) {
      resultsEl.innerHTML = "";
      return;
    }
    searchTimeout = setTimeout(async () => {
      try {
        const res = await fetch(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=6&language=en&format=json`);
        const json = await res.json();
        const items = json.results || [];
        resultsEl.innerHTML = "";
        items.forEach((city) => {
          const region = [city.admin1, city.country_code || city.country].filter(Boolean).join(", ");
          const row = document.createElement("button");
          row.type = "button";
          row.className = "search-result-item";
          row.innerHTML = `<div><strong>${city.name}</strong><br><small style="color:var(--text-muted)">${region}</small></div><span style="color:var(--accent);font-weight:800;font-size:11px">Set Slot ${state.editingSlot + 1}</span>`;
          row.addEventListener("click", async () => {
            const updated = {
              index: state.editingSlot,
              isCurrent: false,
              name: city.name,
              region,
              latitude: city.latitude,
              longitude: city.longitude
            };
            state.locations[state.editingSlot] = updated;
            state.settings.customLocations = state.locations.slice(1).map(({ index, name, region: r, latitude, longitude }) => ({
              index, name, region: r, latitude, longitude
            }));
            saveSettings();
            renderSlotPicker();
            renderLocations();
            resultsEl.innerHTML = "";
            document.getElementById("citySearchInput").value = "";
            const w = await fetchWeatherForSlot(updated);
            state.weatherBySlot[updated.index] = w;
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

  // Event Listeners
  document.getElementById("pwModeSelect").addEventListener("change", updatePowerwallFieldVisibility);
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  document.getElementById("btnSettings").addEventListener("click", () => openSettings("display"));
  document.getElementById("btnEditLocations").addEventListener("click", () => openSettings("locations"));
  document.getElementById("btnPowerwallSetup").addEventListener("click", () => openSettings("powerwall"));
  document.getElementById("modeBadge").addEventListener("click", () => openSettings("powerwall"));
  document.getElementById("btnCloseSettings").addEventListener("click", () => settingsModal.classList.add("hidden"));
  document.getElementById("btnAbout").addEventListener("click", () => aboutModal.classList.remove("hidden"));
  document.getElementById("btnCloseAbout").addEventListener("click", () => aboutModal.classList.add("hidden"));
  document.getElementById("idlePill").addEventListener("click", () => selectLocation(0));

  document.getElementById("hourlyRow").addEventListener("scroll", () => {
    if (state.selectedSlot !== 0) resetIdleTimer();
  });

  document.getElementById("btnUnit").addEventListener("click", () => {
    state.settings.unit = state.settings.unit === "F" ? "C" : "F";
    saveSettings();
    applyThemeAndUnit();
    renderLocations();
    renderCenterWeather();
  });

  document.getElementById("btnTheme").addEventListener("click", () => {
    state.settings.theme = state.settings.theme === "dark" ? "light" : "dark";
    saveSettings();
    applyThemeAndUnit();
  });

  document.getElementById("btnRefresh").addEventListener("click", () => {
    refreshAllWeather();
    refreshPowerwall();
  });

  document.getElementById("btnSavePowerwall").addEventListener("click", () => {
    state.cachedGatewayToken = "";
    state.settings.powerwall = {
      mode: document.getElementById("pwModeSelect").value,
      proxyUrl: document.getElementById("pwProxyUrl").value.trim(),
      gatewayHost: document.getElementById("pwGatewayHost").value.trim(),
      gatewayEmail: document.getElementById("pwGatewayEmail").value.trim(),
      gatewayPassword: document.getElementById("pwGatewayPassword").value
    };
    saveSettings();
    refreshPowerwall();
    document.getElementById("pwTestMsg").style.color = "var(--battery)";
    document.getElementById("pwTestMsg").textContent = "Saved. Polling updated source.";
  });

  document.getElementById("btnTestPowerwall").addEventListener("click", async () => {
    const msgEl = document.getElementById("pwTestMsg");
    msgEl.style.color = "var(--text-muted)";
    msgEl.textContent = "Testing connection...";
    state.cachedGatewayToken = "";
    const testCfg = {
      mode: document.getElementById("pwModeSelect").value,
      proxyUrl: document.getElementById("pwProxyUrl").value.trim(),
      gatewayHost: document.getElementById("pwGatewayHost").value.trim(),
      gatewayEmail: document.getElementById("pwGatewayEmail").value.trim(),
      gatewayPassword: document.getElementById("pwGatewayPassword").value
    };
    const res = await fetchPowerwallStats(testCfg);
    if (res.error) {
      msgEl.style.color = "var(--danger)";
      msgEl.textContent = res.error;
    } else {
      msgEl.style.color = "var(--battery)";
      msgEl.textContent = `Connected (${res.sourceLabel}): ${Math.round(res.batteryPercent)}% SoC, Load ${res.houseKw.toFixed(2)} kW`;
    }
  });

  document.getElementById("feedSelect").addEventListener("change", (e) => {
    state.settings.feed = e.target.value;
    saveSettings();
    refreshAllWeather();
  });
  document.getElementById("unitSelect").addEventListener("change", (e) => {
    state.settings.unit = e.target.value;
    saveSettings();
    applyThemeAndUnit();
    renderLocations();
    renderCenterWeather();
  });
  document.getElementById("themeSelect").addEventListener("change", (e) => {
    state.settings.theme = e.target.value;
    saveSettings();
    applyThemeAndUnit();
  });
  document.getElementById("idleSelect").addEventListener("change", (e) => {
    state.settings.idleReturnSeconds = Number(e.target.value);
    saveSettings();
    if (state.selectedSlot !== 0) resetIdleTimer();
  });

  // Boot
  applyThemeAndUnit();
  renderClock();
  renderLocations();
  refreshAllWeather();
  refreshPowerwall();
  setInterval(renderClock, 1000);
  setInterval(refreshPowerwall, 4000);
  setInterval(refreshAllWeather, 10 * 60 * 1000);
})();
