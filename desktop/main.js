const { app, BrowserWindow, ipcMain, clipboard, dialog, shell, session, Tray, Menu, net: enet } = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const net = require('net');
const tls = require('tls');
const http = require('http');
const dns = require('dns');
const crypto = require('crypto');
const { spawn, execFile } = require('child_process');
const { parseLink, parseSubscription } = require('./lib/parser');
const { buildSingBox, buildBridge, buildXray, supports, pick, UDP_PROTOS } = require('./lib/config');
const { createHotspot, listScript, parseList } = require('./lib/hotspot');

if (!app.requestSingleInstanceLock()) app.quit();

const userDir = app.getPath('userData');
const dataFile = path.join(userDir, 'data.json');
const flagFile = path.join(userDir, 'sysproxy.flag');
const hotspotFlag = path.join(userDir, 'hotspot.flag');
const bundledCore = () => path.join(app.isPackaged ? process.resourcesPath : __dirname, 'core');
const userCore = () => path.join(userDir, 'core');

const defaults = {
  servers: [], subs: [], selected: null,
  settings: {
    engine: 'xray', mode: 'proxy', route: 'global', port: 10808, bypassLan: true, sniffing: true, autoReconnect: true,
    remoteDns: 'https://1.1.1.1/dns-query', directDns: '8.8.8.8', dnsHosts: '', logLevel: 'warning', language: 'auto',
    delayUrl: 'https://www.gstatic.com/generate_204', infoUrl: 'https://api.ip.sb/geoip',
    customDirect: '', customProxy: '', customBlock: '', fragment: false, mux: false, resolveOutbound: true, autoPing: false, blockWebrtc: true, allowLan: false, blockQuic: true, shareHotspot: false, shareLan: '',
  },
};
let db = loadDb();
function loadDb() {
  try {
    const d = JSON.parse(fs.readFileSync(dataFile, 'utf8'));
    return { ...defaults, ...d, settings: { ...defaults.settings, ...d.settings } };
  } catch (e) { return JSON.parse(JSON.stringify(defaults)); }
}
const saveDb = () => { fs.mkdirSync(userDir, { recursive: true }); fs.writeFileSync(dataFile, JSON.stringify(db, null, 2)); };
// 1.2.6: new defaults, applied once to saved settings too
if (!db.settings.tunedV126) {
  Object.assign(db.settings, { tunedV126: true, autoPing: false, blockQuic: false });
  if (db.settings.route === 'bypass_ir') db.settings.route = 'global';
  saveDb();
}
// 1.2.9: QUIC is blocked for TCP servers (faster upload)
if (!db.settings.tunedV129) { Object.assign(db.settings, { tunedV129: true, blockQuic: true }); saveDb(); }
if (!db.settings.tunMigrated) { if (db.settings.engine === 'singbox') db.settings.mode = 'tun'; db.settings.tunMigrated = true; saveDb(); }   // one time: sing-box => TUN for existing installs

let win, proc = null, state = 'off', wantOn = false, retries = 0, rt = null, trafficReq = null, quitting = false;
let active = { engine: '', port: 0, httpPort: 0, mode: '' };
const send = (ch, d) => { if (win && !win.isDestroyed()) win.webContents.send(ch, d); };
const log = (l) => send('log', l);
const setState = (s, extra) => { state = s; send('state', { state: s, ...active, ...extra }); };
const stripAnsi = (t) => t.replace(/\x1b\[[0-9;]*m/g, '');

// ---------- cores ----------
function coreExe(engine) {
  const dir = engine === 'xray' ? 'xray' : 'singbox';
  const exe = engine === 'xray' ? 'xray.exe' : 'sing-box.exe';
  return [path.join(userCore(), dir, exe), path.join(bundledCore(), dir, exe)].find((p) => fs.existsSync(p)) || null;
}
const geoAvailable = (bin) => fs.existsSync(path.join(path.dirname(bin), 'geoip.dat')) && fs.existsSync(path.join(path.dirname(bin), 'geosite.dat'));

function customRules(st) {
  const out = [];
  [['block', st.customBlock], ['direct', st.customDirect], ['proxy', st.customProxy]].forEach(([ob, text]) => {
    const toks = (text || '').split(/[\s,;]+/).filter(Boolean);
    const ips = toks.filter((t) => /^[\d.]+(\/\d+)?$/.test(t) || (t.includes(':') && /^[0-9a-f:]+(\/\d+)?$/i.test(t)));
    const doms = toks.filter((t) => !ips.includes(t));
    if (doms.length) out.push({ domain: doms.join(' '), outbound: ob, enabled: true });
    if (ips.length) out.push({ ip: ips.join(' '), outbound: ob, enabled: true });
  });
  return out;
}

// ---------- helpers ----------
const ps = (script) => new Promise((r) => {
  const enc = Buffer.from(script, 'utf16le').toString('base64');
  execFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-EncodedCommand', enc], { windowsHide: true }, () => r());
});
// same, but tells whether the script worked and what it printed
const psOut = (script) => new Promise((r) => {
  const enc = Buffer.from(script, 'utf16le').toString('base64');
  execFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-EncodedCommand', enc], { windowsHide: true, timeout: 45000 }, (e, out) => r({ ok: !e, out: String(out || '') }));
});
const hotspot = createHotspot({ run: psOut, interfaces: () => os.networkInterfaces(), flagFile: hotspotFlag, lan: () => db.settings.shareLan || '', onStatus: (s) => send('hotspot', s), log: (l) => log(l) });

function setSysProxy(on, port) {
  const k = 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings';
  const sc = `$k='${k}';Set-ItemProperty $k ProxyEnable ${on ? 1 : 0};`
    + (on ? `Set-ItemProperty $k ProxyServer '127.0.0.1:${port}';Set-ItemProperty $k ProxyOverride 'localhost;127.*;10.*;172.16.*;192.168.*;<local>';` : '')
    + 'Add-Type -MemberDefinition \'[DllImport("wininet.dll")] public static extern bool InternetSetOption(IntPtr a,int b,IntPtr c,int d);\' -Name W -Namespace N;'
    + '[N.W]::InternetSetOption([IntPtr]::Zero,39,[IntPtr]::Zero,0)|Out-Null;[N.W]::InternetSetOption([IntPtr]::Zero,37,[IntPtr]::Zero,0)|Out-Null';
  return ps(sc);
}

const dnsCache = new Map();
async function resolveCached(host) {
  if (/^[\d.]+$/.test(host) || host.includes(':')) return host;
  const c = dnsCache.get(host);
  if (c && Date.now() - c.t < 300000) return c.ip;
  const r = await dns.promises.lookup(host, { family: 4 });
  dnsCache.set(host, { ip: r.address, t: Date.now() });
  return r.address;
}

// Servers reached over UDP: a TCP connect says nothing about them.
const isUdp = (n) => UDP_PROTOS.has(n.proto) || n.net === 'kcp' || (n.net === 'xhttp' && (n.alpn || '').trim() === 'h3');

const connectMs = (host, port, timeout) => new Promise((res) => {
  const t0 = process.hrtime.bigint();
  const sck = net.connect({ host, port, timeout });
  sck.once('connect', () => { sck.destroy(); res(Number((process.hrtime.bigint() - t0) / 1000000n)); });
  sck.once('timeout', () => { sck.destroy(); res(-1); });
  sck.on('error', () => res(-1));
});

/** TCP connect time: best of two for a live server, one retry for a silent one. -1 = no answer. */
async function tcpPing(host, port, early) {
  let ip;
  try { ip = await resolveCached(host); } catch (e) { return -1; }
  const first = await connectMs(ip, port, 1500);
  if (first < 0) return connectMs(ip, port, 1200);
  if (early) early(first);
  const second = await connectMs(ip, port, Math.min(1500, first * 2 + 200));
  return second < 0 ? first : Math.min(first, second);
}

/** Servers that share host:port share one ping. */
function endpoints(list) {
  const m = new Map();
  list.forEach((n) => { const k = `${n.host.toLowerCase()}:${n.port}`; if (!m.has(k)) m.set(k, []); m.get(k).push(n); });
  return [...m.values()];
}
const PING_PARALLEL = 64;
async function pingEndpoints(list, alive, report, early) {
  const groups = endpoints(list);
  let i = 0;
  const worker = async () => {
    while (i < groups.length && alive()) { const same = groups[i++]; const ms = await tcpPing(same[0].host, same[0].port, early && ((v) => { if (alive()) early(same, v); })); if (alive()) report(same, ms); }
  };
  await Promise.all(Array.from({ length: Math.min(PING_PARALLEL, groups.length) }, worker));
}

const portFree = (p) => new Promise((r) => { const s = net.createServer(); s.once('error', () => r(false)); s.listen(p, '127.0.0.1', () => s.close(() => r(true))); });
const reservedPorts = new Set();
async function freePorts() {
  for (let i = 0; i < 40; i++) {
    const p = 20000 + Math.floor(Math.random() * 20000);
    if (reservedPorts.has(p) || reservedPorts.has(p + 1)) continue;
    reservedPorts.add(p); reservedPorts.add(p + 1);
    if ((await portFree(p)) && (await portFree(p + 1))) return p;
    reservedPorts.delete(p); reservedPorts.delete(p + 1);
  }
  throw new Error('no free port');
}
const releasePorts = (p) => { reservedPorts.delete(p); reservedPorts.delete(p + 1); };
const waitPort = async (port, procRef, ms = 15000) => {
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (procRef && (procRef.exitCode !== null || procRef.killed)) throw new Error('core exited (code ' + procRef.exitCode + ')');
    const ok = await new Promise((res) => { const s = net.connect({ host: '127.0.0.1', port, timeout: 200 }); s.once('connect', () => { s.destroy(); res(true); }); s.once('error', () => res(false)); s.once('timeout', () => { s.destroy(); res(false); }); });
    if (ok) return;
    await new Promise((r) => setTimeout(r, 30));
  }
  throw new Error('core did not start (timeout)');
};

function roundtrip(stream, host, p) {
  return new Promise((res) => {
    const t = process.hrtime.bigint();
    let buf = '';
    const onData = (d) => {
      buf += d.toString('latin1');
      if (buf.includes('\r\n\r\n')) { stream.removeListener('data', onData); res({ ms: Number((process.hrtime.bigint() - t) / 1000000n), status: parseInt(buf.slice(9, 12), 10) }); }
    };
    stream.on('data', onData);
    stream.write(`GET ${p} HTTP/1.1\r\nHost: ${host}\r\nConnection: keep-alive\r\nUser-Agent: curl/8\r\n\r\n`);
  });
}

/** Latency through a local HTTP proxy: CONNECT + TLS, then two requests on the same connection (the 2nd is the real RTT). */
async function timeOne(proxyPort, urlStr, timeoutMs) {
  let raw = null;
  const work = (async () => {
    const u = new URL(urlStr);
    const secure = u.protocol === 'https:';
    const port = u.port || (secure ? 443 : 80);
    const sock = await new Promise((res, rej) => { const s = net.connect(proxyPort, '127.0.0.1'); raw = s; s.on('error', rej); s.once('connect', () => res(s)); });
    sock.write(`CONNECT ${u.hostname}:${port} HTTP/1.1\r\nHost: ${u.hostname}:${port}\r\n\r\n`);
    await new Promise((res, rej) => {
      let b = '';
      const f = (d) => { b += d.toString(); if (b.includes('\r\n\r\n')) { sock.removeListener('data', f); /^HTTP\/1\.[01] 200/.test(b) ? res() : rej(new Error(b.split('\r\n')[0])); } };
      sock.on('data', f); sock.once('error', rej);
    });
    let stream = sock;
    if (secure) stream = await new Promise((res, rej) => { const t = tls.connect({ socket: sock, servername: u.hostname }, () => res(t)); t.once('error', rej); });
    const p = u.pathname + u.search;
    const a = await roundtrip(stream, u.hostname, p);
    if (a.status < 200 || a.status >= 400) { stream.destroy(); return -1; }
    let best = a.ms;
    if (a.status === 204) for (let k = 0; k < 1; k++) { const b2 = await roundtrip(stream, u.hostname, p); if (b2.ms < best) best = b2.ms; }   // best of two
    stream.destroy();
    return best;
  })();
  let timer;
  try { return await Promise.race([work, new Promise((r) => { timer = setTimeout(() => r(-1), timeoutMs); })]); } catch (e) { return -1; } finally { clearTimeout(timer); if (raw) raw.destroy(); }
}
// The configured URL first; if it fails fast (blocked/reset) a fallback URL is tried. A dead server costs about 6.5 s at most.
const DELAY_FALLBACKS = ['http://cp.cloudflare.com/generate_204', 'https://www.gstatic.com/generate_204'];
async function timeViaProxy(proxyPort, urlStr) {
  const deadline = Date.now() + 6500;
  for (const u of new Set([urlStr, ...DELAY_FALLBACKS])) {
    const left = deadline - Date.now();
    if (left < 1500) break;
    const ms = await timeOne(proxyPort, u, Math.min(4500, left));
    if (ms >= 0) return ms;
  }
  return -1;
}


// ---------- TLS certificate pin ----------
// Recent Xray versions deprecate allowInsecure; a pinned SHA-256 of the server certificate is the supported way.
// For links that carry allowInsecure=1 but no pin, read the server's leaf certificate once and pin it.
const pinCache = new Map();
function fetchCertPin(ip, port, sni) {
  const key = `${ip}:${port}:${sni}`;
  if (pinCache.has(key)) return Promise.resolve(pinCache.get(key));
  return new Promise((res) => {
    let done = false;
    const fin = (v) => { if (!done) { done = true; if (v) pinCache.set(key, v); res(v); } };
    try {
      const s = tls.connect({ host: ip, port, servername: /^[\d.]+$/.test(sni) || sni.includes(':') ? undefined : sni, rejectUnauthorized: false, timeout: 6000 }, () => {
        const c = s.getPeerCertificate();
        s.destroy();
        fin(c && c.raw ? crypto.createHash('sha256').update(c.raw).digest('hex') : '');
      });
      s.once('error', () => fin(''));
      s.once('timeout', () => { s.destroy(); fin(''); });
    } catch (e) { fin(''); }
  });
}
async function withPin(n, ip) {
  if (n.security !== 'tls' || !n.insecure || (n.x && n.x.pcs)) return n;
  const pin = await fetchCertPin(ip, n.port, n.sni || n.hostHeader || n.host);
  if (!pin) return n;
  return { ...n, x: { ...(n.x || {}), pcs: pin } };
}

const probes = new Set();                    // running test cores
const killProc = (p) => { try { p.kill(); } catch (e) { /* ignore */ } };
/** [bag] groups the test cores of one search so they can all be stopped at its deadline. */
async function realDelay(n, bag) {
  const st = db.settings;
  const engine = pick(n, st.engine);
  const bin = engine && coreExe(engine);
  if (!bin) return -1;
  const port = await freePorts();
  const ip = st.resolveOutbound !== false ? await resolveCached(n.host).catch(() => n.host) : n.host;
  if (engine === 'xray') n = await withPin(n, ip);
  const cfg = path.join(os.tmpdir(), `amiric-t-${n.id}-${port}.json`);
  const tst = { ...st, fragment: st.fragment, allowLan: false };
  let p = null;
  try {
    if (bag && bag.closed) return -1;
    fs.writeFileSync(cfg, engine === 'xray' ? buildXray(n, ip, tst, customRules(st), port, geoAvailable(bin)) : buildSingBox(n, ip, tst, customRules(st), port, false).replace('"external_controller": "127.0.0.1:19090"', `"external_controller": "127.0.0.1:${port + 7}"`));
    p = spawn(bin, engine === 'xray' ? ['run', '-c', cfg] : ['run', '-c', cfg, '-D', os.tmpdir()], { windowsHide: true, env: { ...process.env, XRAY_LOCATION_ASSET: path.dirname(bin) } });
    probes.add(p); if (bag) bag.add(p);
    p.on('error', () => {});
    const tail = [];
    const cap = (d) => { stripAnsi(d.toString()).split(/\r?\n/).filter(Boolean).forEach((l) => { tail.push(l); if (tail.length > 8) tail.shift(); }); };
    p.stdout.on('data', cap); p.stderr.on('data', cap);
    const httpPort = engine === 'xray' ? port + 1 : port;
    try { await waitPort(httpPort, p, 6000); } catch (e) { if (!(bag && bag.closed)) log(`test ${n.name} [${engine}]: ${e.message}\n${tail.join('\n')}`); return -1; }
    const ms = await timeViaProxy(httpPort, st.delayUrl);
    if (ms < 0 && !(bag && bag.closed)) log(`test ${n.name} [${engine}]: no answer through the server\n${tail.join('\n')}`);
    return ms;
  } finally {
    if (p) { killProc(p); probes.delete(p); if (bag) bag.delete(p); }
    fs.rmSync(cfg, { force: true });
    releasePorts(port);
  }
}

// ---------- best location ----------
const BEST_BUDGET_MS = 12500;   // testing limit; connecting afterwards keeps click-to-connected under 15 s
const BEST_GRACE_MS = 2500;     // after the first server passes the real test, others get this long to beat it
let cancelBest = null;

/**
 * Every server is TCP pinged; the ones that answer are real-delay tested right away, lowest ping first.
 * If none passes in time, the best server that answered the ping is taken. Resolves null when nothing answers.
 */
function findBest(list) {
  if (cancelBest) cancelBest();
  return new Promise((resolve) => {
    const bag = new Set(); bag.closed = false;
    const tcp = new Map(), real = new Map();
    const udpQueue = list.filter(isUdp);
    const tcpNodes = list.filter((n) => !isUdp(n));
    const tcpQueue = [];
    const workers = Math.min(12, Math.max(4, db.settings.delayConcurrent || 8));
    let waitingPings = endpoints(tcpNodes).length, running = 0, udpRunning = 0, grace = null;
    const choose = () => {
      const passed = list.filter((n) => real.get(n.id) >= 0).sort((a, b) => real.get(a.id) - real.get(b.id))[0];
      if (passed) return { id: passed.id, ms: real.get(passed.id), tcpOnly: false };
      // untested servers that answered the ping come before ones that failed the real test
      const rank = (n) => (real.get(n.id) === -1 ? 1 : 0);
      const n = list.filter((x) => tcp.has(x.id)).sort((a, b) => rank(a) - rank(b) || tcp.get(a.id) - tcp.get(b.id))[0];
      return n ? { id: n.id, ms: tcp.get(n.id), tcpOnly: true } : null;
    };
    const finish = (result) => {
      if (bag.closed) return;
      bag.closed = true; cancelBest = null;
      clearTimeout(deadline); clearTimeout(grace);
      bag.forEach(killProc);
      resolve(result !== undefined ? result : choose());
    };
    const deadline = setTimeout(() => finish(), BEST_BUDGET_MS);
    const pump = () => {
      while (!bag.closed && running < workers) {
        // UDP servers can't be pre-filtered: don't let them take every worker while pings are still coming in
        const udpAllowed = udpQueue.length > 0 && (udpRunning < workers / 2 || (!tcpQueue.length && !waitingPings));
        const takeUdp = udpAllowed && (!tcpQueue.length || udpRunning <= running - udpRunning);
        const n = takeUdp ? udpQueue.shift() : tcpQueue.shift();
        if (!n) break;
        running++; if (takeUdp) udpRunning++;
        realDelay(n, bag).catch(() => -1).then((ms) => {
          if (bag.closed) return;
          running--; if (takeUdp) udpRunning--;
          real.set(n.id, ms); send('delay-result', { id: n.id, ms });
          if (ms >= 0 && !grace) grace = setTimeout(() => finish(), BEST_GRACE_MS);
          pump();
        });
      }
      if (!running && !waitingPings) finish();
    };
    cancelBest = () => finish({ cancelled: true });
    udpQueue.forEach((n) => send('ping-result', { id: n.id, ms: -3 }));
    pingEndpoints(tcpNodes, () => !bag.closed, (same, ms) => {
      waitingPings--;
      same.forEach((n) => { send('ping-result', { id: n.id, ms }); if (ms >= 0) { tcp.set(n.id, ms); tcpQueue.push(n); } });
      tcpQueue.sort((a, b) => tcp.get(a.id) - tcp.get(b.id));
      pump();
    });
    pump();
  });
}

// ---------- sharing over the local network ----------
function lanIps() {
  const out = [];
  Object.values(os.networkInterfaces()).forEach((l) => (l || []).forEach((i) => {
    if (i.family === 'IPv4' && !i.internal && !i.address.startsWith('169.254.') && !i.address.startsWith('172.19.0.')) out.push(i.address);
  }));
  return out.sort((a, b) => (a.startsWith('192.168.') ? 0 : 1) - (b.startsWith('192.168.') ? 0 : 1));
}
const fwDone = new Set();
function ensureFirewall(bin) {          // the app runs as administrator, so this normally succeeds; Windows asks otherwise
  if (process.platform !== 'win32' || fwDone.has(bin)) return;
  fwDone.add(bin);
  const name = 'AmiricNG ' + path.basename(bin);
  // a "block" rule that Windows made from a cancelled prompt wins over "allow": remove every rule of this program first
  execFile('netsh', ['advfirewall', 'firewall', 'delete', 'rule', 'name=all', 'dir=in', `program=${bin}`], { windowsHide: true }, () => {
    execFile('netsh', ['advfirewall', 'firewall', 'add', 'rule', `name=${name}`, 'dir=in', 'action=allow', `program=${bin}`, 'enable=yes', 'profile=any', 'protocol=any'], { windowsHide: true },
      (e) => { if (e) log('firewall rule failed: ' + e.message); });
  });
}

let bridge = null;
async function waitAdapter() {
  for (let i = 0; i < 40; i++) { if (os.networkInterfaces().AmiricNG) return; await new Promise((r) => setTimeout(r, 250)); }
  throw new Error('The AmiricNG network adapter was not created. Check the logs.');
}

// System-proxy mode cannot stop a browser's WebRTC from sending UDP/STUN straight out, so block the usual STUN ports while connected.
function setStunBlock(on) {
  if (process.platform !== 'win32') return;
  const name = 'AmiricNG block STUN';
  execFile('netsh', ['advfirewall', 'firewall', 'delete', 'rule', `name=${name}`], { windowsHide: true }, () => {
    if (!on) return;
    execFile('netsh', ['advfirewall', 'firewall', 'add', 'rule', `name=${name}`, 'dir=out', 'action=block', 'protocol=UDP', 'remoteport=3478,5349,19302-19309', 'enable=yes', 'profile=any'], { windowsHide: true },
      (e) => { if (e) log('STUN block rule failed: ' + e.message); });
  });
}

// ---------- connection ----------
function watchTraffic() {
  stopTraffic();
  if (active.engine !== 'singbox') return;
  setTimeout(() => {
    if (state !== 'on') return;
    trafficReq = http.get({ host: '127.0.0.1', port: 19090, path: '/traffic' }, (res) => {
      res.on('data', (d) => d.toString().split('\n').filter(Boolean).forEach((l) => { try { send('traffic', JSON.parse(l)); } catch (e) { /* ignore */ } }));
    });
    trafficReq.on('error', () => {});
  }, 800);
}
function stopTraffic() { if (trafficReq) { trafficReq.destroy(); trafficReq = null; } }

async function disconnect(silent, keepProxy) {
  wantOn = false; clearTimeout(rt); stopTraffic();
  if (bridge) { const b = bridge; bridge = null; await new Promise((r) => { b.once('exit', r); try { b.kill(); } catch (e) { r(); } setTimeout(r, 2500); }); }
  if (proc) { const p = proc; proc = null; await new Promise((r) => { p.once('exit', r); try { p.kill(); } catch (e) { r(); } setTimeout(r, 2500); }); }
  if (!keepProxy && fs.existsSync(flagFile)) { await setSysProxy(false); fs.rmSync(flagFile, { force: true }); }
  // between two servers (keepProxy) sharing is left alone, so that hotspot clients never go around the VPN
  if (keepProxy) hotspot.pause(); else await hotspot.stop();
  active = { engine: '', port: 0, httpPort: 0, mode: '' };
  setStunBlock(false);
  if (!silent) setState('off');
}

let upSince = 0, userStopped = false;
function scheduleReconnect() {
  retries++; setState('connecting', { note: retries + '/5' });
  rt = setTimeout(() => connect(false).catch((e) => {
    log('reconnect failed: ' + e.message);
    if (!userStopped && retries < 5) scheduleReconnect(); else setState('off', { error: 'connection lost' });
  }), Math.min(1000 * retries, 4000));
}

function onExit(p, code) {
  if (proc !== p) return;
  proc = null; stopTraffic(); hotspot.pause();
  if (bridge) { const b = bridge; bridge = null; b.kill(); }
  log('core exited (code ' + code + ')');
  const was = state === 'on';
  (fs.existsSync(flagFile) ? setSysProxy(false).then(() => fs.rmSync(flagFile, { force: true })) : Promise.resolve()).then(() => {
    // the 5 retries are per incident: a core that ran for a minute starts counting again
    if (was && Date.now() - upSince > 60000) retries = 0;
    if (was && wantOn && db.settings.autoReconnect && retries < 5) {
      scheduleReconnect();
    } else if (was) { wantOn = false; hotspot.stop(); setState('off', { error: 'connection lost' }); }
  });
}

async function connect(manual = true) {
  const srv = db.servers.find((s) => s.id === db.selected);
  if (!srv) throw new Error('Select a server first.');
  await disconnect(true, true);      // apps must not fall back to the bare network while the server changes
  if (manual) retries = 0;
  wantOn = true; setState('connecting');
  try {
    const st = { ...db.settings, lanIp: lanIps()[0] || '' };
    let engine = pick(srv, st.engine);
    if (!engine) throw new Error(`Unsupported protocol/transport: ${srv.proto}/${srv.net}`);
    let tun = st.mode === 'tun' || !!st.shareHotspot;      // sharing only works through the whole-system tunnel
    let viaXray = false;
    if (tun && engine !== 'singbox') {
      if (supports('singbox', srv)) engine = 'singbox';
      else if (coreExe('singbox')) { viaXray = true; }
      else throw new Error('TUN needs sing-box. Open Settings > Update cores.');
    }
    if (engine !== st.engine) log(`core switched automatically to ${engine}`);
    const bin = coreExe(engine);
    if (!bin) throw new Error('Core not found. Open Settings > Update cores.');
    if (st.allowLan || st.shareHotspot) ensureFirewall(bin);
    if (tun && engine === 'singbox') await ensureWintun(path.dirname(bin));
    const ip = st.resolveOutbound !== false ? await resolveCached(srv.host) : srv.host;
    const node = engine === 'xray' ? await withPin(srv, ip) : srv;
    const port = st.port;
    const cfgPath = path.join(userDir, 'run.json');
    fs.mkdirSync(userDir, { recursive: true });
    fs.writeFileSync(cfgPath, engine === 'xray' ? buildXray(node, ip, st, customRules(st), port, geoAvailable(bin)) : buildSingBox(node, ip, st, customRules(st), port, tun));
    log(`--- ${srv.name} · ${engine} · ${tun ? 'TUN' : 'system proxy'}${st.allowLan ? ' · shared on LAN' + (st.lanIp ? ' (' + st.lanIp + ')' : '') : ''} ---`);
    const p = spawn(bin, engine === 'xray' ? ['run', '-c', cfgPath] : ['run', '-c', cfgPath, '-D', userDir], { windowsHide: true, cwd: path.dirname(bin), env: { ...process.env, XRAY_LOCATION_ASSET: path.dirname(bin) } });
    proc = p;
    p.on('exit', (c) => onExit(p, c));
    const onData = (d) => stripAnsi(d.toString()).split(/\r?\n/).filter(Boolean).forEach(log);
    p.stdout.on('data', onData); p.stderr.on('data', onData);
    await waitPort(port, p, 20000);
    if (viaXray) {
      const sb = coreExe('singbox'); await ensureWintun(path.dirname(sb));
      if (st.shareHotspot) ensureFirewall(sb);
      const bp = path.join(userDir, 'tun.json'); fs.writeFileSync(bp, buildBridge(ip, st, port, path.basename(bin)));
      const b = spawn(sb, ['run', '-c', bp, '-D', userDir], { windowsHide: true, cwd: path.dirname(sb) });
      bridge = b; b.stdout.on('data', onData); b.stderr.on('data', onData);
      b.on('error', (e) => log('TUN bridge: ' + e.message));
      b.on('exit', (c) => { if (bridge === b) { bridge = null; log('TUN bridge exited (code ' + c + ')'); if (proc) proc.kill(); } });
    }
    if (tun && process.platform === 'win32') await waitAdapter();
    active = { engine, port, httpPort: engine === 'xray' ? port + 1 : port, mode: tun ? 'tun' : 'proxy' };
    setStunBlock(db.settings.blockWebrtc !== false && !tun);
    if (!tun) { fs.writeFileSync(flagFile, '1'); await setSysProxy(true, active.httpPort); }
    else if (fs.existsSync(flagFile)) { await setSysProxy(false); fs.rmSync(flagFile, { force: true }); }
    upSince = Date.now(); setState('on'); watchTraffic();
    if (tun && st.shareHotspot) hotspot.start();
  } catch (e) {
    await disconnect(true); setState('off'); throw e;
  }
}

// ---------- servers / subscriptions ----------
const keyOf = (n) => [n.proto, n.host, n.port, n.secret, n.net, n.path, n.sni, n.service].join('|');
// duplicates are only skipped inside the same folder ('' = added by hand): a config that is also in a subscription can still be added by hand
const folderOf = (n) => (db.subs.some((s) => s.id === n.sub) ? n.sub : '');
function addNodes(list, sub) {
  const seen = new Set(db.servers.filter((s) => folderOf(s) === sub).map(keyOf));
  let c = 0;
  list.forEach((n) => { if (seen.has(keyOf(n))) return; seen.add(keyOf(n)); n.sub = sub; db.servers.push(n); c++; });
  return c;
}
const decodeTitle = (t) => { try { return t.startsWith('base64:') ? Buffer.from(t.slice(7), 'base64').toString('utf8') : decodeURIComponent(t); } catch (e) { return t; } };

async function fetchSub(sub) {
  const r = await enet.fetch(sub.url, { headers: { 'User-Agent': 'v2rayN/6.0' } });
  if (!r.ok) throw new Error('HTTP ' + r.status);
  const list = parseSubscription(await r.text());
  if (!list.length) throw new Error('No valid configs in the subscription.');
  const ui = r.headers.get('subscription-userinfo') || '';
  const num = (k) => { const m = ui.match(new RegExp(k + '=(\\d+)')); return m ? +m[1] : null; };
  const old = db.servers.find((s) => s.id === db.selected);
  const favs = new Set(db.servers.filter((s) => s.sub === sub.id && s.fav).map(keyOf));
  db.servers = db.servers.filter((s) => s.sub !== sub.id);
  addNodes(list, sub.id);
  db.servers.forEach((s) => { if (s.sub === sub.id && favs.has(keyOf(s))) s.fav = true; });
  const title = decodeTitle(r.headers.get('profile-title') || '');
  if (title) sub.title = title;
  if (ui) { sub.used = (num('upload') || 0) + (num('download') || 0); if (num('total') !== null) sub.total = num('total'); if (num('expire') !== null) sub.expire = num('expire'); }
  sub.updated = Date.now();
  if (!db.servers.some((s) => s.id === db.selected)) {
    const same = old && db.servers.find((s) => s.sub === sub.id && s.name === old.name);
    db.selected = same ? same.id : db.servers[0] ? db.servers[0].id : null;
  }
  return list.length;
}

// ---------- cores update ----------
async function download(url, dest) {
  const r = await enet.fetch(url);
  if (!r.ok) throw new Error('HTTP ' + r.status + ' ' + url);
  fs.writeFileSync(dest, Buffer.from(await r.arrayBuffer()));
}
const findDir = (dir, name) => {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const f = path.join(dir, e.name);
    if (e.isDirectory()) { const r = findDir(f, name); if (r) return r; } else if (e.name === name) return dir;
  }
  return null;
};
const run = (file, args) => new Promise((res, rej) => execFile(file, args, { windowsHide: true }, (e) => (e ? rej(e) : res())));
const BSDTAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
async function unzipFile(zip, out) {
  fs.mkdirSync(out, { recursive: true });
  const tries = [
    () => run(BSDTAR, ['-xf', zip, '-C', out]),
    () => run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', `Add-Type -AssemblyName System.IO.Compression.FileSystem; [System.IO.Compression.ZipFile]::ExtractToDirectory('${zip}', '${out}')`]),
  ];
  let last;
  for (const f of tries) { try { await f(); return; } catch (e) { last = e; } }
  throw last;
}
async function installZip(url, name, exe) {
  const tmp = path.join(userDir, 'core-tmp');
  fs.rmSync(tmp, { recursive: true, force: true }); fs.mkdirSync(tmp, { recursive: true });
  const zip = path.join(tmp, 'c.zip');
  await download(url, zip);
  await unzipFile(zip, path.join(tmp, 'x'));
  const src = findDir(path.join(tmp, 'x'), exe);
  if (!src) throw new Error('archive has no ' + exe);
  const dst = path.join(userCore(), name);
  fs.rmSync(dst, { recursive: true, force: true }); fs.mkdirSync(dst, { recursive: true });
  fs.cpSync(src, dst, { recursive: true });
  fs.rmSync(tmp, { recursive: true, force: true });
  if (name === 'singbox') await ensureWintun(dst);
}
// TUN needs wintun.dll next to sing-box.exe (it creates the "AmiricNG" adapter). Copy it from the bundled core, or download it.
async function ensureWintun(dir) {
  const dll = path.join(dir, 'wintun.dll');
  if (fs.existsSync(dll)) return;
  const bundled = path.join(bundledCore(), 'singbox', 'wintun.dll');
  if (fs.existsSync(bundled)) { fs.copyFileSync(bundled, dll); return; }
  const tmp = path.join(userDir, 'wintun-tmp');
  try {
    fs.rmSync(tmp, { recursive: true, force: true }); fs.mkdirSync(tmp, { recursive: true });
    await download('https://www.wintun.net/builds/wintun-0.14.1.zip', path.join(tmp, 'w.zip'));
    await unzipFile(path.join(tmp, 'w.zip'), path.join(tmp, 'x'));
    fs.copyFileSync(path.join(tmp, 'x', 'wintun', 'bin', 'amd64', 'wintun.dll'), dll);
    log('wintun.dll installed');
  } catch (e) { log('could not get wintun.dll: ' + e.message); }
  fs.rmSync(tmp, { recursive: true, force: true });
}
async function updateCores() {
  await disconnect(false);
  log('updating Xray...');
  await installZip('https://github.com/XTLS/Xray-core/releases/latest/download/Xray-windows-64.zip', 'xray', 'xray.exe');
  log('updating sing-box...');
  const rr = await enet.fetch('https://github.com/SagerNet/sing-box/releases/latest');
  const m = /\/tag\/v([\d.]+)$/.exec(rr.url);
  const cands = [m && m[1], ...Array.from({ length: 31 }, (_, i) => '1.14.' + (30 - i)), ...Array.from({ length: 31 }, (_, i) => '1.13.' + (30 - i)), ...Array.from({ length: 31 }, (_, i) => '1.12.' + (30 - i))].filter(Boolean);
  for (const v of cands) {
    const url = `https://github.com/SagerNet/sing-box/releases/download/v${v}/sing-box-${v}-windows-amd64.zip`;
    try { await installZip(url, 'singbox', 'sing-box.exe'); log('sing-box ' + v + ' installed'); return true; } catch (e) { /* try older */ }
  }
  throw new Error('sing-box download failed');
}
const coreVersion = (engine) => new Promise((res) => {
  const bin = coreExe(engine);
  if (!bin) return res('');
  execFile(bin, ['version'], { windowsHide: true }, (e, so) => res(e ? '' : (so.split('\n')[0] || '').trim()));
});

// ---------- IPC ----------
const h = (ch, fn) => ipcMain.handle(ch, async (_, ...a) => { try { return { ok: true, data: await fn(...a) }; } catch (e) { return { ok: false, error: e.message }; } });
h('db', () => ({ servers: db.servers.map(({ id, name, proto, host, port, net, security, sub, fav }) => ({ id, name, proto, host, port, net, security, sub, fav })), subs: db.subs, selected: db.selected, settings: db.settings, state, ...active }));
h('save-settings', (st) => {
  if (st.mode === undefined && st.engine === 'singbox') st = { ...st, mode: 'tun' };     // sing-box => TUN automatically
  if (st.mode === undefined && st.engine === 'xray') st = { ...st, mode: 'proxy' };      // Xray has no TUN here
  const hadHotspot = db.settings.shareHotspot;
  db.settings = { ...db.settings, ...st }; saveDb();
  if (hadHotspot && !db.settings.shareHotspot) hotspot.stop();
  return db.settings;
});
h('select', (id) => { db.selected = id; saveDb(); });
h('fav', (id) => { const n = db.servers.find((s) => s.id === id); if (n) n.fav = !n.fav; saveDb(); });
h('remove', (id) => { db.servers = db.servers.filter((s) => s.id !== id); if (db.selected === id) db.selected = db.servers[0] ? db.servers[0].id : null; saveDb(); });
h('remove-all', () => { db.servers = []; db.selected = null; saveDb(); });
h('node', (id) => { const n = db.servers.find((s) => s.id === id); return n && { id: n.id, name: n.name, host: n.host, port: n.port, secret: n.secret, sni: n.sni, path: n.path, hostHeader: n.hostHeader }; });
h('edit-node', (id, v) => { const n = db.servers.find((s) => s.id === id); if (!n) return; Object.assign(n, { name: v.name || n.name, host: v.host || n.host, port: +v.port || n.port, secret: v.secret, sni: v.sni, path: v.path, hostHeader: v.hostHeader, raw: '' }); saveDb(); });
h('link', (id) => { const n = db.servers.find((s) => s.id === id); return n ? n.raw || '' : ''; });
h('clip', () => clipboard.readText());
h('copy', (t) => clipboard.writeText(t));
h('import', async (text) => {
  text = (text || '').trim();
  if (!text) throw new Error('Clipboard is empty.');
  let c;
  if (/^https?:\/\/\S+$/i.test(text)) {
    const sub = { id: crypto.randomUUID(), name: new URL(text).hostname, url: text, enabled: true, title: '', used: -1, total: -1, expire: 0, updated: 0 };
    db.subs.push(sub); c = await fetchSub(sub);
  } else {
    const list = parseSubscription(text);
    if (!list.length) throw new Error('No valid link found.');
    c = addNodes(list, '');
    if (!db.selected && db.servers[0]) db.selected = db.servers[0].id;
  }
  saveDb(); return c;
});
h('add-sub', async (name, url) => {
  if (!/^https?:\/\/\S+$/i.test(url || '')) throw new Error('Invalid URL.');
  const sub = { id: crypto.randomUUID(), name: name || new URL(url).hostname, url, enabled: true, title: '', used: -1, total: -1, expire: 0, updated: 0 };
  db.subs.push(sub);
  try { const c = await fetchSub(sub); saveDb(); return c; } catch (e) { saveDb(); throw e; }
});
h('update-sub', async (id) => { const sub = db.subs.find((s) => s.id === id); if (!sub) throw new Error('not found'); const c = await fetchSub(sub); saveDb(); return c; });
h('update-subs', async () => {
  const list = db.subs.filter((s) => s.enabled !== false);
  if (!list.length) throw new Error('No enabled subscriptions.');
  let c = 0, err = null;
  for (const s of list) { try { c += await fetchSub(s); } catch (e) { err = e.message; } }
  saveDb(); if (!c && err) throw new Error(err); return c;
});
h('remove-sub', (id) => { db.subs = db.subs.filter((s) => s.id !== id); db.servers = db.servers.filter((s) => s.sub !== id); if (!db.servers.some((s) => s.id === db.selected)) db.selected = db.servers[0] ? db.servers[0].id : null; saveDb(); });
h('toggle-sub', (id) => { const s = db.subs.find((x) => x.id === id); if (s) s.enabled = !s.enabled; saveDb(); });
h('rename-sub', (id, name) => { const s = db.subs.find((x) => x.id === id); if (s) { s.name = name || s.name; s.title = ''; } saveDb(); });
let pingGen = 0, delayGen = 0;       // a new test supersedes the running one (old workers stop, old results are dropped)
h('ping', async (ids) => {
  const gen = ++pingGen;
  const list = db.servers.filter((s) => ids.includes(s.id));
  list.filter(isUdp).forEach((n) => send('ping-result', { id: n.id, ms: -3 }));
  const report = (same, ms) => same.forEach((n) => send('ping-result', { id: n.id, ms }));
  await pingEndpoints(list.filter((n) => !isUdp(n)), () => gen === pingGen, report, report);   // first sample shows at once
  return gen === pingGen;
});
h('real-delay', async (ids, single) => {
  const gen = single ? delayGen : ++delayGen;   // a single-server test never cancels a running "test all"
  let list = db.servers.filter((s) => ids.includes(s.id));
  // quick TCP check first: a server that does not even accept a connection needs no core and no 9 s wait
  if (!single && db.settings.resolveOutbound !== false) {
    const ping = new Map();
    await pingEndpoints(list.filter((n) => !isUdp(n)), () => gen === delayGen, (same, ms) => same.forEach((n) => {
      ping.set(n.id, ms);
      if (ms < 0) send('delay-result', { id: n.id, ms: -1 });
    }));
    list = list.filter((n) => ping.get(n.id) !== -1).sort((a, b) => (ping.get(a.id) ?? 500) - (ping.get(b.id) ?? 500));
  }
  const run = async (items) => {
    const failed = [];
    let i = 0;
    const worker = async () => {
      while (i < items.length && gen === delayGen) { const n = items[i++]; const ms = await realDelay(n); if (ms < 0) failed.push(n); if (gen === delayGen) send('delay-result', { id: n.id, ms }); }
    };
    await Promise.all(Array.from({ length: Math.min(Math.max(1, db.settings.delayConcurrent || 8), items.length) }, worker));
    return failed;
  };
  const failed = await run(list);
  // one more try for the failures: a flaky first attempt must not mark a working server as dead
  if (!single && failed.length && failed.length < list.length && failed.length <= 20 && gen === delayGen) await run(failed);
  return gen === delayGen;
});
h('best', async (ids) => {
  pingGen++; delayGen++; probes.forEach(killProc);          // a running test must not slow the search down
  return findBest(db.servers.filter((s) => ids.includes(s.id)));
});
h('stop-tests', () => { pingGen++; delayGen++; if (cancelBest) cancelBest(); probes.forEach(killProc); return true; });
h('share-info', () => {
  const xray = (active.engine || db.settings.engine || 'xray') === 'xray';      // the running core decides which ports exist
  return { ips: lanIps(), port: db.settings.port, httpPort: db.settings.port + 1, engine: xray ? 'xray' : 'singbox', mode: db.settings.mode, tunUp: Object.prototype.hasOwnProperty.call(os.networkInterfaces(), 'AmiricNG'), active: active.mode,
    hotspot: { ...hotspot.status(), adapter: hotspot.adapter() } };
});
h('lan-adapters', async () => parseList((await psOut(listScript())).out));
h('hotspot', async (on, lan) => {
  // another target (hotspot <-> cable): give the old one back before the setting changes
  if (lan !== undefined && lan !== (db.settings.shareLan || '')) { await hotspot.stop(); db.settings.shareLan = lan; }
  db.settings.shareHotspot = on; if (on) db.settings.mode = 'tun'; saveDb();
  if (!on) { await hotspot.stop(); return 'OFF'; }
  // reconnect even when connected: the tunnel has its own settings for the hotspot
  if (state !== 'off') { userStopped = false; await connect(true); }
  return hotspot.status().state;
});
h('hotspot-retry', () => { hotspot.retry(); return true; });
h('open-hotspot', () => { shell.openExternal('ms-settings:network-mobilehotspot'); return true; });
h('ensure-adapter', async () => {
  db.settings.mode = 'tun'; saveDb();
  if (state !== 'on' || active.mode !== 'tun') { userStopped = false; await connect(true); }
  execFile('control.exe', ['ncpa.cpl'], { windowsHide: false }, () => {});
  return true;
});
h('live-delay', async () => (state === 'on' ? timeViaProxy(active.httpPort, db.settings.delayUrl) : -1));
h('exit-info', async () => {
  if (state !== 'on') return null;
  const r = await enet.fetch(db.settings.infoUrl);
  const j = await r.json();
  const cc = ['country_code', 'countryCode', 'country'].map((k) => j[k]).find((v) => typeof v === 'string' && v.length === 2) || '';
  return { ip: j.ip || '', cc: cc.toUpperCase() };
});
h('connect', () => { userStopped = false; return connect(true); });
h('disconnect', () => { userStopped = true; return disconnect(false); });
const appVer = () => app.getVersion().replace(/-(\d+)$/, '.$1');      // package.json keeps 1.2.3-1, the user sees 1.2.3.1
h('versions', async () => ({ xray: await coreVersion('xray'), singbox: await coreVersion('singbox'), app: appVer() }));
h('update-cores', updateCores);
h('backup', async () => {
  const r = await dialog.showSaveDialog(win, { defaultPath: 'amiric-backup.json', filters: [{ name: 'JSON', extensions: ['json'] }] });
  if (r.canceled) return false;
  fs.writeFileSync(r.filePath, JSON.stringify(db, null, 2)); return true;
});
h('restore', async () => {
  const r = await dialog.showOpenDialog(win, { filters: [{ name: 'JSON', extensions: ['json'] }], properties: ['openFile'] });
  if (r.canceled) return false;
  const d = JSON.parse(fs.readFileSync(r.filePaths[0], 'utf8'));
  db = { ...defaults, ...d, settings: { ...defaults.settings, ...d.settings } }; saveDb(); return true;
});
h('open', (u) => shell.openExternal(u));
h('open-adapters', () => { execFile('control.exe', ['ncpa.cpl'], { windowsHide: false }, () => {}); return true; });
const UPDATE_REPO = 'amiricng1/AmiricNG';      // the repo whose latest GitHub release is the newest version (must be public)
const verParts = (v) => String(v).replace(/^v/, '').split(/[.\-+]/).map((x) => parseInt(x, 10) || 0);
function isNewer(a, b) { const x = verParts(a), y = verParts(b); for (let i = 0; i < Math.max(x.length, y.length); i++) { const p = x[i] || 0, q = y[i] || 0; if (p !== q) return p > q; } return false; }
h('check-update', async () => {
  const r = await enet.fetch(`https://api.github.com/repos/${UPDATE_REPO}/releases/latest`, { headers: { 'User-Agent': 'AmiricNG', Accept: 'application/vnd.github+json' } });
  if (!r.ok) throw new Error('HTTP ' + r.status);
  const j = await r.json();
  const version = String(j.tag_name || '').replace(/^v/, '');
  const pick = (re) => ((j.assets || []).find((a) => re.test(a.name)) || {}).browser_download_url || '';
  return { newer: !!version && isNewer(version, appVer()), version, current: appVer(), url: j.html_url,
    setupUrl: pick(/^AmiricNG-Setup-.*\.exe$/), portableUrl: pick(/^AmiricNG-Portable-.*\.exe$/) };
});
// Download the new installer, start it and close the app (so Windows can replace the files). Portable build: save the new exe to Downloads.
let updAbort = null;
async function downloadProgress(url, dest, onPct) {
  updAbort = new AbortController();
  try {
    const r = await enet.fetch(url, { signal: updAbort.signal });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    const total = Number(r.headers.get('content-length')) || 0;
    const ws = fs.createWriteStream(dest);
    const closed = new Promise((res) => ws.on('close', res));
    let done = 0, last = -1;
    const reader = r.body.getReader();
    try {
      for (;;) {
        const { done: end, value } = await reader.read();
        if (end) break;
        ws.write(Buffer.from(value)); done += value.length;
        if (total) { const p = Math.floor((done * 100) / total); if (p !== last) { last = p; onPct(p); } }
      }
    } finally { ws.end(); await closed; }
  } finally { updAbort = null; }
}
h('cancel-update', () => { if (updAbort) updAbort.abort(); return true; });
h('install-update', async (u) => {
  const portable = !!process.env.PORTABLE_EXECUTABLE_FILE;
  const url = portable ? u.portableUrl : u.setupUrl;
  if (!url) { shell.openExternal(u.url); return 'page'; }
  const dest = path.join(app.getPath(portable ? 'downloads' : 'temp'), decodeURIComponent(path.basename(new URL(url).pathname)));
  try { await downloadProgress(url, dest, (p) => send('update-progress', p)); }
  catch (e) { fs.rmSync(dest, { force: true }); if (e.name === 'AbortError' || /abort/i.test(String(e.message))) return 'cancelled'; throw e; }
  if (portable) { shell.showItemInFolder(dest); return 'saved'; }
  spawn(dest, [], { detached: true, stdio: 'ignore' }).unref();
  setTimeout(() => app.quit(), 800);
  return 'installing';
});
// ---------- QR codes ----------
// Making a QR is done here (the `qrcode` package); reading one is done in the window (jsQR), because the camera lives there.
const IMG_MIME = { '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.webp': 'image/webp', '.gif': 'image/gif', '.bmp': 'image/bmp' };
h('qr-make', async (text) => {
  text = String(text || '');
  if (!text) throw new Error('Nothing to encode.');
  let QRCode;
  try { QRCode = require('qrcode'); } catch (e) { throw new Error('QR support is missing from this build.'); }
  try {
    return await QRCode.toString(text, { type: 'svg', margin: 2, errorCorrectionLevel: text.length > 700 ? 'L' : 'M', color: { dark: '#000000', light: '#ffffff' } });
  } catch (e) { throw new Error('This link is too long for a QR code.'); }
});
h('qr-pick-image', async () => {
  const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'Images', extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'] }] });
  if (r.canceled || !r.filePaths[0]) return null;
  const f = r.filePaths[0];
  if (fs.statSync(f).size > 25 * 1024 * 1024) throw new Error('The picture is too large.');
  return { mime: IMG_MIME[path.extname(f).toLowerCase()] || 'image/png', b64: fs.readFileSync(f).toString('base64') };
});
h('qr-clipboard-image', () => {
  const img = clipboard.readImage();
  if (img.isEmpty()) throw new Error('There is no picture in the clipboard (copy a screenshot of the QR code first).');
  return { mime: 'image/png', b64: img.toPNG().toString('base64') };
});
h('win', (a) => { if (a === 'min') win.minimize(); else win.close(); });   // close = hide to the tray (see createWindow)

// ---------- lifecycle ----------
function createWindow() {
  win = new BrowserWindow({
    width: 420, height: 780, minWidth: 380, minHeight: 640, frame: false, backgroundColor: '#01132F', show: false,
    icon: path.join(__dirname, 'assets', 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false },
  });
  win.setMenu(null);
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  win.once('ready-to-show', () => win.show());
  // Closing the window keeps the app (and the connection) running next to the clock; "Exit" there really quits.
  win.on('close', (e) => { if (!quitting && !loggingOff && tray) { e.preventDefault(); win.hide(); } });
  win.on('session-end', () => { loggingOff = true; });      // never hold up a Windows shutdown
}
let tray = null, loggingOff = false;
function showWindow() {
  if (!win || win.isDestroyed()) return createWindow();
  if (win.isMinimized()) win.restore();
  win.show(); win.focus();
}
// built each time it is opened, so it follows the language chosen in the settings
function trayMenu() {
  const fa = db.settings.language === 'fa' || (db.settings.language !== 'en' && app.getLocale().startsWith('fa'));
  return Menu.buildFromTemplate([
    { label: fa ? 'باز کردن AmiricNG' : 'Open AmiricNG', click: showWindow },
    { type: 'separator' },
    { label: fa ? 'خروج کامل' : 'Exit', click: () => app.quit() },
  ]);
}
function createTray() {
  try {
    const t = new Tray(path.join(__dirname, 'assets', process.platform === 'win32' ? 'icon.ico' : 'logo.png'));
    t.setToolTip('AmiricNG');
    t.on('click', showWindow);
    t.on('double-click', showWindow);
    t.on('right-click', () => t.popUpContextMenu(trayMenu()));
    tray = t;
  } catch (e) { tray = null; }      // without a tray icon, closing the window quits as before
}
app.whenReady().then(async () => {
  fs.mkdirSync(userDir, { recursive: true });
  // the window may use the camera (QR scanner) and nothing else
  session.defaultSession.setPermissionRequestHandler((wc, permission, cb) => cb(permission === 'media'));
  session.defaultSession.setPermissionCheckHandler((wc, permission) => permission === 'media');
  if (fs.existsSync(flagFile)) { await setSysProxy(false); fs.rmSync(flagFile, { force: true }); }
  hotspot.stop();      // a crash may have left the hotspot pointed at the tunnel
  createTray();
  createWindow();
});
app.on('second-instance', () => { if (win) showWindow(); });   // started again while hidden in the tray
app.on('window-all-closed', () => app.quit());
app.whenReady().then(() => setStunBlock(false));      // clear a rule left behind by a crash
app.on('before-quit', async (e) => {
  if (quitting) return;
  e.preventDefault(); quitting = true;
  await disconnect(true);
  if (tray) tray.destroy();
  app.exit(0);
});
