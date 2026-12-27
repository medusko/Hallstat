#pragma once
#include <Arduino.h>

static const char HALLSTAT_PORTAL_HTML[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="no-referrer">
<title>Hallstat Panel Setup</title>
<style>
  :root {
    --bg: #090d16;
    --card: #121826;
    --border: #243047;
    --text: #f8fafc;
    --muted: #94a3b8;
    --accent: #38bdf8;
    --green: #34d399;
    --amber: #fbbf24;
  }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin: 0; padding: 16px; background: var(--bg); color: var(--text); max-width: 540px; margin-inline: auto; }
  h1 { font-size: 1.35rem; margin: 4px 0 2px; display: flex; align-items: center; gap: 8px; }
  .sub { color: var(--muted); font-size: 0.86rem; margin-bottom: 14px; }
  .card { background: var(--card); border: 1px solid var(--border); border-radius: 14px; padding: 14px; margin-bottom: 14px; }
  .card h2 { font-size: 0.82rem; letter-spacing: 0.08em; text-transform: uppercase; margin: 0 0 10px; color: var(--accent); }
  .card h2.solar { color: var(--green); }
  .card h2.wx { color: var(--amber); }
  label { display: block; font-size: 0.82rem; color: var(--muted); margin: 8px 0 4px; }
  input, select { width: 100%; padding: 10px 12px; background: #0b101b; border: 1px solid var(--border); border-radius: 10px; color: var(--text); font-size: 0.95rem; }
  .row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
  .chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
  .chip { background: #182235; border: 1px solid var(--border); color: var(--text); padding: 6px 10px; border-radius: 999px; font-size: 0.8rem; cursor: pointer; }
  .chip:hover { border-color: var(--accent); }
  button.primary { width: 100%; padding: 13px; border: 0; border-radius: 12px; background: linear-gradient(135deg, #0ea5e9, #10b981); color: #041019; font-weight: 700; font-size: 1rem; cursor: pointer; margin-top: 4px; }
  button.sec { background: #1b2538; color: var(--text); border: 1px solid var(--border); border-radius: 10px; padding: 8px 12px; font-size: 0.84rem; cursor: pointer; }
  .status { font-size: 0.84rem; padding: 8px 12px; border-radius: 10px; background: #0e1729; border: 1px solid var(--border); margin-bottom: 12px; }
  .ok { color: var(--green); font-weight: 600; }
  .hint { font-size: 0.76rem; color: var(--muted); margin-top: 5px; line-height: 1.35; }
</style>
</head>
<body>
  <h1>Hallstat 86-Box Panel <span style="font-size:0.8rem;color:var(--muted);font-weight:500;">v1.0.0-rc.6</span></h1>
  <div class="sub">Weather &amp; Solar / Powerwall Wall Display Configuration</div>
  <div id="st" class="status">Loading panel settings...</div>

  <form id="cfgForm">
    <div class="card">
      <h2>1. 2.4 GHz Wi-Fi Connection</h2>
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <span class="hint">Tap a nearby network or type SSID:</span>
        <button type="button" class="sec" onclick="loadScan()">Scan Wi-Fi</button>
      </div>
      <div id="nets" class="chips"></div>
      <label>Wi-Fi Network (SSID)</label>
      <input id="wifiSsid" name="wifiSsid" placeholder="Your 2.4 GHz Wi-Fi SSID" autocomplete="off">
      <label>Wi-Fi Password</label>
      <input id="wifiPass" name="wifiPass" type="password" placeholder="Leave blank to keep saved password">
    </div>

    <div class="card">
      <h2 class="wx">2. Weather Location (Open-Meteo)</h2>
      <div class="chips" style="margin-bottom:6px;">
        <span class="chip" onclick="setCity('San Francisco',37.77,-122.42)">San Francisco</span>
        <span class="chip" onclick="setCity('San Jose',37.34,-121.89)">San Jose</span>
        <span class="chip" onclick="setCity('New York',40.71,-74.01)">New York</span>
        <span class="chip" onclick="setCity('Tokyo',35.68,139.65)">Tokyo</span>
        <span class="chip" onclick="setCity('Hallstatt',47.56,13.65)">Hallstatt</span>
      </div>
      <div style="display:flex;gap:8px;margin-top:6px;">
        <input id="geoQ" placeholder="Search any city (requires internet)...">
        <button type="button" class="sec" onclick="searchCity()">Find</button>
      </div>
      <div id="geoRes" class="chips"></div>
      <label>Display City Name</label>
      <input id="cityName" name="cityName" placeholder="San Francisco">
      <div class="row">
        <div>
          <label>Latitude (rounded 2-dec)</label>
          <input id="latitude" name="latitude" type="number" step="0.01">
        </div>
        <div>
          <label>Longitude (rounded 2-dec)</label>
          <input id="longitude" name="longitude" type="number" step="0.01">
        </div>
      </div>
      <div class="row">
        <div>
          <label>Units</label>
          <select id="unit" name="unit">
            <option value="F">Fahrenheit (F / mph)</option>
            <option value="C">Celsius (C / km/h)</option>
          </select>
        </div>
        <div>
          <label>Theme</label>
          <select id="theme" name="theme">
            <option value="0">Feels Like Sky</option>
            <option value="1">Dark Obsidian</option>
            <option value="2">Pure Black OLED</option>
          </select>
        </div>
      </div>
    </div>

    <div class="card">
      <h2 class="solar">3. Solar &amp; Powerwall Telemetry</h2>
      <label>Hallstat Proxy or Companion URL (Recommended)</label>
      <input id="proxyUrl" name="proxyUrl" placeholder="http://192.168.0.10:8675">
      <div class="hint">Works with hallstat_pypowerwall_proxy.py (:8675) or hallstat_server.py (:8787). Cleartext http:// is restricted to private RFC 1918 LAN / .local hosts.</div>
      <label>Companion API Token (Optional, for hallstat_server.py)</label>
      <input id="apiToken" name="apiToken" type="password" placeholder="Optional X-Hallstat-Token">
      <div class="row">
        <div>
          <label>Direct Gateway IP (Optional)</label>
          <input id="gwHost" name="gwHost" placeholder="192.168.0.55">
        </div>
        <div>
          <label>Wall Connector IP (Optional)</label>
          <input id="wcHost" name="wcHost" placeholder="192.168.0.42">
        </div>
      </div>
      <label>Direct Gateway Customer Password (Optional)</label>
      <input id="gwPass" name="gwPass" type="password" placeholder="Leave blank to keep saved or when using Proxy">
    </div>

    <button class="primary" type="submit">Save Settings &amp; Refresh Panel</button>
  </form>

<script>
function setStatusText(prefixOk, suffixText){
  const el=document.getElementById('st');
  el.textContent='';
  if(prefixOk){
    const sp=document.createElement('span');
    sp.className='ok';
    sp.textContent=prefixOk;
    el.appendChild(sp);
  }
  if(suffixText){
    el.appendChild(document.createTextNode(suffixText));
  }
}
function setCity(n,lat,lon){
  document.getElementById('cityName').value=n;
  document.getElementById('latitude').value=Number(lat).toFixed(2);
  document.getElementById('longitude').value=Number(lon).toFixed(2);
}
async function loadStatus(){
  try{
    const r=await fetch('/api/status');
    const d=await r.json();
    if(d.wifiConnected){
      setStatusText('Connected to '+(d.connectedSsid||'Wi-Fi'), ' ('+(d.ip||'')+') | Energy: '+(d.energySource||'DEMO'));
    }else{
      setStatusText('', 'Setup Hotspot Mode | Connect panel to 2.4 GHz Wi-Fi below');
    }
    document.getElementById('wifiSsid').value=d.wifiSsid||'';
    document.getElementById('cityName').value=d.cityName||'San Francisco';
    document.getElementById('latitude').value=Number(d.latitude||37.77).toFixed(2);
    document.getElementById('longitude').value=Number(d.longitude||-122.42).toFixed(2);
    document.getElementById('unit').value=d.useFahrenheit?'F':'C';
    document.getElementById('theme').value=String(d.theme||0);
    document.getElementById('proxyUrl').value=d.proxyUrl||'';
    document.getElementById('gwHost').value=d.gwHost||'';
    document.getElementById('wcHost').value=d.wcHost||'';
  }catch(e){}
}
async function loadScan(){
  const box=document.getElementById('nets');
  box.textContent='Scanning 2.4 GHz...';
  try{
    const r=await fetch('/api/scan');
    const arr=await r.json();
    box.textContent='';
    arr.forEach(n=>{
      const b=document.createElement('button');
      b.type='button';
      b.className='chip';
      b.textContent=n.ssid+' ('+n.rssi+' dBm)';
      b.onclick=()=>{document.getElementById('wifiSsid').value=n.ssid;document.getElementById('wifiPass').focus();};
      box.appendChild(b);
    });
  }catch(e){box.textContent='Scan unavailable right now.';}
}
async function searchCity(){
  const q=document.getElementById('geoQ').value.trim();
  if(!q)return;
  const box=document.getElementById('geoRes');
  box.textContent='Searching...';
  try{
    const r=await fetch('https://geocoding-api.open-meteo.com/v1/search?name='+encodeURIComponent(q)+'&count=4&language=en&format=json');
    const d=await r.json();
    box.textContent='';
    (d.results||[]).forEach(c=>{
      const b=document.createElement('button');
      b.type='button';
      b.className='chip';
      b.textContent=c.name+(c.admin1?', '+c.admin1:'');
      b.onclick=()=>{setCity(c.name,c.latitude,c.longitude);box.textContent='';};
      box.appendChild(b);
    });
  }catch(e){
    box.textContent='Connect phone/laptop to internet or enter Lat/Lon manually.';
  }
}
document.getElementById('cfgForm').onsubmit=async(ev)=>{
  ev.preventDefault();
  const fd=new URLSearchParams(new FormData(ev.target));
  setStatusText('', 'Saving settings to panel...');
  try{
    const r=await fetch('/api/save',{method:'POST',body:fd});
    const d=await r.json();
    setStatusText(d.message||'Settings saved!', '');
    setTimeout(loadStatus,3500);
  }catch(e){setStatusText('Saved! Panel is reconnecting to Wi-Fi.', '');}
};
loadStatus();
loadScan();
</script>
</body>
</html>
)rawliteral";
