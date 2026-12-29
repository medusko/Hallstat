#pragma once
#include <Arduino.h>

static const char HALLSTAT_PORTAL_HTML[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="no-referrer">
<title>Hallstat + Tidecast Panel Setup</title>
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
    --red: #f87171;
    --purple: #c084fc;
  }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin: 0; padding: 16px; background: var(--bg); color: var(--text); max-width: 560px; margin-inline: auto; }
  h1 { font-size: 1.32rem; margin: 4px 0 2px; display: flex; align-items: center; gap: 8px; }
  .sub { color: var(--muted); font-size: 0.85rem; margin-bottom: 12px; }
  .card { background: var(--card); border: 1px solid var(--border); border-radius: 14px; padding: 14px; margin-bottom: 14px; }
  .card h2 { font-size: 0.82rem; letter-spacing: 0.08em; text-transform: uppercase; margin: 0 0 10px; color: var(--accent); }
  .card h2.solar { color: var(--green); }
  .card h2.wx { color: var(--amber); }
  .card h2.ble { color: var(--purple); }
  .card h2.alrt { color: var(--red); }
  label { display: block; font-size: 0.82rem; color: var(--muted); margin: 8px 0 4px; }
  input, select { width: 100%; padding: 10px 12px; background: #0b101b; border: 1px solid var(--border); border-radius: 10px; color: var(--text); font-size: 0.94rem; }
  .row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
  .chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
  .chip { background: #182235; border: 1px solid var(--border); color: var(--text); padding: 6px 10px; border-radius: 999px; font-size: 0.8rem; cursor: pointer; }
  .chip:hover { border-color: var(--accent); }
  button.primary { width: 100%; padding: 13px; border: 0; border-radius: 12px; background: linear-gradient(135deg, #0ea5e9, #10b981); color: #041019; font-weight: 700; font-size: 1rem; cursor: pointer; margin-top: 4px; }
  button.sec { background: #1b2538; color: var(--text); border: 1px solid var(--border); border-radius: 10px; padding: 8px 12px; font-size: 0.83rem; cursor: pointer; }
  button.warn { background: #2c161d; color: var(--red); border: 1px solid #632633; border-radius: 10px; padding: 8px 12px; font-size: 0.83rem; cursor: pointer; }
  .status { font-size: 0.84rem; padding: 9px 12px; border-radius: 10px; background: #0e1729; border: 1px solid var(--border); margin-bottom: 10px; line-height: 1.4; }
  .ok { color: var(--green); font-weight: 600; }
  .hint { font-size: 0.76rem; color: var(--muted); margin-top: 5px; line-height: 1.38; }
</style>
</head>
<body>
  <h1>Hallstat + Tidecast Panel <span style="font-size:0.8rem;color:var(--muted);font-weight:500;">v1.0.2</span></h1>
  <div class="sub">Weather, Forecast, Doppler Radar, NOAA Tides, BLE Wake &amp; Solar / Powerwall Display</div>
  <div id="st" class="status">Loading panel settings...</div>

  <div style="display:flex;gap:6px;margin-bottom:12px;flex-wrap:wrap;">
    <button type="button" class="sec" style="flex:1" onclick="postAct('/api/wake')">Wake Screen</button>
    <button type="button" class="sec" style="flex:1" onclick="postAct('/api/sleep')">Sleep Screen</button>
    <button type="button" class="sec" style="flex:1" onclick="window.open('/api/screenshot.bmp','_blank')">Screenshot</button>
    <button type="button" class="warn" style="flex:1.2" onclick="postAct('/api/test-alert')">Test Alert</button>
  </div>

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
      <label>Wi-Fi Password <span id="passBadge" style="font-weight:600;margin-left:6px;"></span></label>
      <input id="wifiPass" name="wifiPass" type="password" placeholder="Leave blank to keep saved password">
    </div>

    <div class="card">
      <h2 class="wx">2. Weather Location, Radar Map &amp; Tidecast Station</h2>
      <div class="chips" style="margin-bottom:6px;">
        <span class="chip" onclick="setCity('Half Moon Bay',37.46,-122.43,'9414131')">Half Moon Bay</span>
        <span class="chip" onclick="setCity('San Francisco',37.77,-122.42,'9414290')">San Francisco</span>
        <span class="chip" onclick="setCity('Monterey',36.60,-121.89,'9413450')">Monterey</span>
        <span class="chip" onclick="setCity('San Jose',37.34,-121.89,'')">San Jose</span>
        <span class="chip" onclick="setCity('Seattle',47.61,-122.33,'9447130')">Seattle</span>
      </div>
      <div style="display:flex;gap:8px;margin-top:6px;">
        <input id="geoQ" placeholder="Search any city (requires internet)...">
        <button type="button" class="sec" onclick="searchCity()">Find</button>
      </div>
      <div id="geoRes" class="chips"></div>
      <label>Display City Name</label>
      <input id="cityName" name="cityName" placeholder="Half Moon Bay">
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
          <label>NOAA Tide Station ID</label>
          <input id="tideStationId" name="tideStationId" placeholder="Auto nearest (e.g. 9414131)">
        </div>
        <div>
          <label>Tidepool Threshold (ft)</label>
          <input id="poolThresholdFt" name="poolThresholdFt" type="number" step="0.1" value="1.5">
        </div>
      </div>
      <div class="hint">Leave NOAA Station blank to pick the nearest coastal station automatically (9414131 = Pillar Point Harbor, Half Moon Bay).</div>
      <div class="row">
        <div>
          <label>Units</label>
          <select id="unit" name="unit">
            <option value="F">Fahrenheit (F / mph / ft)</option>
            <option value="C">Celsius (C / km/h / m)</option>
          </select>
        </div>
        <div>
          <label>Clock Format</label>
          <select id="clock24" name="clock24">
            <option value="0">12-Hour (AM / PM)</option>
            <option value="1">24-Hour</option>
          </select>
        </div>
      </div>
      <label>Default Map Zoom</label>
      <select id="mapZoom" name="mapZoom">
        <option value="6">z6 (Wide State)</option>
        <option value="7">z7 (Regional)</option>
        <option value="8">z8 (Bay / Metro)</option>
        <option value="9">z9 (Coast / County)</option>
        <option value="10">z10 (Local Town)</option>
        <option value="11">z11 (Neighborhood)</option>
      </select>
    </div>

    <div class="card">
      <h2 class="ble">3. Bluetooth Phone Pairing &amp; Proximity Auto-Wake</h2>
      <div class="hint" id="bleInfo" style="margin-bottom:8px;">Loading Bluetooth status...</div>
      <div class="row">
        <div>
          <label>Phone Proximity Wake</label>
          <select id="bleWakeEnabled" name="bleWakeEnabled">
            <option value="1">Enabled (Wake when phone near)</option>
            <option value="0">Disabled</option>
          </select>
        </div>
        <div>
          <label>Wake Distance (RSSI)</label>
          <select id="bleWakeRssi" name="bleWakeRssi">
            <option value="-55">Close (~1 m / -55 dBm)</option>
            <option value="-65">Near (~2 m / -65 dBm)</option>
            <option value="-72">Hallway (~3.5 m / -72 dBm)</option>
            <option value="-80">Room (~6 m / -80 dBm)</option>
          </select>
        </div>
      </div>
      <div style="display:flex;gap:8px;margin-top:10px;">
        <button type="button" class="sec" style="flex:1" onclick="postAct('/api/ble-pair')">Start 2-Min BLE Pairing</button>
        <button type="button" class="warn" onclick="postAct('/api/ble-clear')">Clear Paired Phones</button>
      </div>
      <div class="hint">To pair: open <b>Settings &rarr; Bluetooth</b> directly on your iPhone or Android phone (no extra app needed!), tap <b>Hallstat Panel</b> under Other Devices, and tap <b>Pair</b>. You can also tap "Start 2-Min BLE Pairing" above (or PAIR PHONE in the pull-down Settings screen) to refresh advertising. The panel stores your phone's Identity Resolving Key (IRK) so it wakes hands-free when you walk near it.</div>
    </div>

    <div class="card">
      <h2 class="alrt">4. Sleep, Brightness &amp; Outage / Weather Alerts</h2>
      <div class="row">
        <div>
          <label>Theme</label>
          <select id="theme" name="theme">
            <option value="0">Feels Like Sky</option>
            <option value="1">Dark Obsidian</option>
            <option value="2">Pure Black OLED</option>
            <option value="3">Warm Linen Light</option>
          </select>
        </div>
        <div>
          <label>Screen Rotation</label>
          <select id="rotation" name="rotation">
            <option value="0">0 deg (Standard)</option>
            <option value="1">90 deg</option>
            <option value="2">180 deg</option>
            <option value="3">270 deg</option>
          </select>
        </div>
      </div>
      <label>Auto-Sleep Idle Timer</label>
      <select id="sleepMinutes" name="sleepMinutes">
        <option value="0">Always On</option>
        <option value="5">After 5 min</option>
        <option value="15">After 15 min</option>
        <option value="30">After 30 min</option>
        <option value="60">After 60 min</option>
      </select>
      <label>Auto-Wake on Power Outage or Severe NWS Alert</label>
      <select id="alertAutoWake" name="alertAutoWake">
        <option value="1">Enabled (Wake screen + highlight alert banner)</option>
        <option value="0">Disabled (Quiet mode)</option>
      </select>
      <label>Backlight Brightness (<span id="brVal">100</span>%)</label>
      <input id="brightness" name="brightness" type="range" min="15" max="255" value="255" oninput="document.getElementById('brVal').textContent=Math.round(this.value*100/255)">
      <div class="hint" id="macHint">Wake screen via touch, BLE phone proximity, /api/wake, or UDP Port 9 Wake-on-LAN.</div>
    </div>

    <div class="card">
      <h2 class="solar">5. Solar &amp; Powerwall Telemetry</h2>
      <label>Hallstat Proxy or Companion URL (Recommended)</label>
      <input id="proxyUrl" name="proxyUrl" placeholder="http://192.168.0.10:8675">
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

  <div class="card" style="margin-top:14px;">
    <h2>6. Wireless Firmware Update (Wi-Fi OTA)</h2>
    <div class="hint" style="margin-bottom:8px;">Upload a compiled <code>hallstat_panel.ino.bin</code> over Wi-Fi without unplugging the panel from wall power.</div>
    <input id="otaFile" type="file" accept=".bin">
    <button type="button" class="sec" style="margin-top:8px;width:100%;" onclick="uploadOta()">Upload Firmware (.bin)</button>
  </div>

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
async function postAct(path){
  try{
    const r=await fetch(path,{method:'POST'});
    const d=await r.json();
    setStatusText(d.message||'Done','');
    setTimeout(loadStatus,1200);
  }catch(e){}
}
function setCity(n,lat,lon,stId){
  document.getElementById('cityName').value=n;
  document.getElementById('latitude').value=Number(lat).toFixed(2);
  document.getElementById('longitude').value=Number(lon).toFixed(2);
  if(stId!==undefined) document.getElementById('tideStationId').value=stId;
}
async function loadStatus(){
  try{
    const r=await fetch('/api/status');
    const d=await r.json();
    if(d.wifiConnected){
      setStatusText('Connected to '+(d.connectedSsid||'Wi-Fi'),
        ' ('+(d.ip||'')+') | Energy: '+(d.energySource||'DEMO')+
        ' | Alerts: '+(d.activeAlerts||0)+(d.sleeping?' | Sleeping':''));
    }else{
      setStatusText('', 'Setup Hotspot Mode | Connect panel to 2.4 GHz Wi-Fi below');
    }
    document.getElementById('wifiSsid').value=d.wifiSsid||'';
    const pb=document.getElementById('passBadge');
    const pi=document.getElementById('wifiPass');
    if(d.hasWifiPass){
      pb.style.color='var(--green)';
      pb.textContent='(Saved in flash)';
      pi.placeholder='******** (Saved in flash - leave blank to keep)';
    }else{
      pb.style.color='var(--amber)';
      pb.textContent='(No password saved yet)';
      pi.placeholder='Enter your 2.4 GHz Wi-Fi password';
    }
    document.getElementById('cityName').value=d.cityName||'Half Moon Bay';
    document.getElementById('latitude').value=Number(d.latitude||37.46).toFixed(2);
    document.getElementById('longitude').value=Number(d.longitude||-122.43).toFixed(2);
    document.getElementById('tideStationId').value=d.tideStationId||'';
    document.getElementById('poolThresholdFt').value=Number(d.poolThresholdFt||1.5).toFixed(1);
    document.getElementById('unit').value=d.useFahrenheit?'F':'C';
    document.getElementById('clock24').value=d.use24Hour?'1':'0';
    document.getElementById('theme').value=String(d.theme||0);
    document.getElementById('rotation').value=String(d.rotation||0);
    document.getElementById('mapZoom').value=String(d.mapZoom||10);
    document.getElementById('sleepMinutes').value=String(d.sleepMinutes||0);
    document.getElementById('bleWakeEnabled').value=d.bleWakeEnabled?'1':'0';
    document.getElementById('bleWakeRssi').value=String(d.bleWakeRssi||-68);
    document.getElementById('alertAutoWake').value=d.alertAutoWake?'1':'0';
    const br=Number(d.brightness||255);
    document.getElementById('brightness').value=br;
    document.getElementById('brVal').textContent=Math.round(br*100/255);
    document.getElementById('bleInfo').textContent =
      'BLE Device Name: "Hallstat Panel" | Paired Phones: '+(d.bleBonds||0)+
      (d.bleConnected?' (Phone Connected now)':'')+(d.blePairing?' | PAIRING WINDOW OPEN':'');
    if(d.mac){
      document.getElementById('macHint').textContent='Panel WoL MAC: '+d.mac+' (UDP Port 9 Magic Packet, BLE proximity, touch, or /api/wake).';
    }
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
      b.onclick=()=>{setCity(c.name,c.latitude,c.longitude,'');box.textContent='';};
      box.appendChild(b);
    });
  }catch(e){
    box.textContent='Connect phone/laptop to internet or enter Lat/Lon manually.';
  }
}
async function uploadOta(){
  const f=document.getElementById('otaFile').files[0];
  if(!f){setStatusText('','Choose a .bin firmware file first.');return;}
  setStatusText('','Uploading firmware over Wi-Fi ('+Math.round(f.size/1024)+' KB)...');
  const fd=new FormData();
  fd.append('firmware',f);
  try{
    const r=await fetch('/api/ota',{method:'POST',body:fd});
    const d=await r.json();
    setStatusText(d.message||'Rebooting...','');
  }catch(e){setStatusText('Firmware uploaded! Panel is rebooting...','');}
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
