// Share links -> node objects (same model as the Android app).
const crypto = require('crypto');
const id = () => crypto.randomUUID();
const b64 = (s) => {
  s = s.replace(/\s+/g, '').replace(/-/g, '+').replace(/_/g, '/');
  while (s.length % 4) s += '=';
  return Buffer.from(s, 'base64').toString('utf8');
};
const normNet = (t) => {
  t = (t || '').toLowerCase();
  if (t === '' || t === 'tcp' || t === 'raw') return 'tcp';
  if (t === 'splithttp' || t === 'xhttp') return 'xhttp';
  if (t === 'h2' || t === 'http') return 'http';
  if (t === 'mkcp' || t === 'kcp') return 'kcp';
  return t;
};
const base = () => ({
  id: id(), name: '', proto: '', host: '', port: 443, secret: '', flow: '', method: '', aid: 0, scy: 'auto',
  security: '', sni: '', alpn: '', fp: '', insecure: false, pbk: '', sid: '', net: 'tcp', path: '', hostHeader: '',
  service: '', sub: '', raw: '', fav: false, x: {},
});
const put = (x, k, v) => { if (v) x[k] = v; };
const hostOf = (u) => u.hostname.replace(/^\[|\]$/g, '');
const dec = (s) => { try { return decodeURIComponent(s); } catch (e) { return s; } };

function urlLink(link, proto) {
  const u = new URL(link);
  const q = (k) => u.searchParams.get(k) || '';
  const n = base();
  n.proto = proto; n.host = hostOf(u); n.port = +u.port || 443;
  n.name = dec(u.hash.slice(1)) || n.host;
  n.secret = dec(u.username); n.flow = q('flow');
  n.security = q('security') || (proto === 'trojan' ? 'tls' : '');
  n.sni = q('sni'); n.alpn = q('alpn'); n.fp = q('fp');
  n.insecure = q('allowInsecure') === '1' || q('insecure') === '1';
  n.pbk = q('pbk'); n.sid = q('sid');
  n.net = normNet(q('type')); n.path = q('path'); n.hostHeader = q('host'); n.service = q('serviceName');
  put(n.x, 'xmode', q('mode')); put(n.x, 'xextra', q('extra')); put(n.x, 'spx', q('spx')); put(n.x, 'seed', q('seed'));
  if (q('headerType') && q('headerType') !== 'none') n.x.hdr = q('headerType');
  put(n.x, 'authority', q('authority'));
  if (q('encryption') && q('encryption') !== 'none') n.x.enc = q('encryption');
  // TLS extras: pinned certificate SHA-256 (pcs), verify-by-name (vcn), Encrypted Client Hello (ech)
  put(n.x, 'pcs', q('pcs') || q('pinSHA256') || q('pinnedPeerCertSha256')); put(n.x, 'vcn', q('vcn') || q('verifyPeerCertByName')); put(n.x, 'ech', q('ech') || q('echConfigList'));
  return n;
}

function vmess(link) {
  const j = JSON.parse(b64(link.slice(8)));
  const n = base();
  n.proto = 'vmess'; n.host = j.add; n.port = parseInt(j.port, 10); n.name = j.ps || j.add; n.secret = j.id;
  n.aid = parseInt(j.aid, 10) || 0; n.scy = j.scy || 'auto';
  n.security = j.tls === 'tls' ? 'tls' : ''; n.sni = j.sni || ''; n.alpn = j.alpn || ''; n.fp = j.fp || '';
  n.net = normNet(j.net); n.path = j.path || ''; n.hostHeader = j.host || ''; n.service = j.path || '';
  if (j.type && j.type !== 'none') n.x.hdr = j.type;
  n.insecure = j.allowInsecure === true || j.allowInsecure === 1 || j.allowInsecure === '1' || j.insecure === '1';
  put(n.x, 'pcs', j.pcs || ''); put(n.x, 'vcn', j.vcn || ''); put(n.x, 'ech', j.ech || '');
  return n;
}

function ss(link) {
  let rest = link.slice(5), name = '';
  const h = rest.indexOf('#');
  if (h >= 0) { name = dec(rest.slice(h + 1)); rest = rest.slice(0, h); }
  rest = rest.split('?')[0].replace(/\/$/, '');
  let cred, hp;
  if (rest.includes('@')) {
    const i = rest.lastIndexOf('@');
    cred = rest.slice(0, i); hp = rest.slice(i + 1);
    cred = cred.includes(':') ? dec(cred) : b64(cred);
  } else {
    const d = b64(rest); const i = d.lastIndexOf('@');
    cred = d.slice(0, i); hp = d.slice(i + 1);
  }
  const pi = hp.lastIndexOf(':');
  const n = base();
  n.proto = 'ss'; n.host = hp.slice(0, pi).replace(/^\[|\]$/g, ''); n.port = parseInt(hp.slice(pi + 1), 10);
  n.name = name || n.host; n.method = cred.slice(0, cred.indexOf(':')); n.secret = cred.slice(cred.indexOf(':') + 1);
  return n;
}

function hy2(link) {
  const u = new URL(link.replace(/^hy2:/, 'hysteria2:'));
  const q = (k) => u.searchParams.get(k) || '';
  const n = base();
  n.proto = 'hysteria2'; n.host = hostOf(u); n.port = +u.port || 443; n.name = dec(u.hash.slice(1)) || n.host;
  n.secret = dec(u.username + (u.password ? ':' + u.password : ''));
  n.security = 'tls'; n.sni = q('sni'); n.alpn = q('alpn'); n.insecure = q('insecure') === '1' || q('allowInsecure') === '1';
  if (q('obfs')) { n.x.obfs = q('obfs'); n.x.obfsPw = q('obfs-password'); }
  return n;
}

function tuic(link) {
  const u = new URL(link);
  const q = (k) => u.searchParams.get(k) || '';
  const n = base();
  n.proto = 'tuic'; n.host = hostOf(u); n.port = +u.port || 443; n.name = dec(u.hash.slice(1)) || n.host;
  n.secret = dec(u.username); n.x.pw = dec(u.password);
  put(n.x, 'cc', q('congestion_control')); put(n.x, 'udp', q('udp_relay_mode'));
  n.security = 'tls'; n.sni = q('sni'); n.alpn = q('alpn');
  n.insecure = q('allow_insecure') === '1' || q('insecure') === '1' || q('allowInsecure') === '1';
  return n;
}

function wg(link) {
  const u = new URL(link.replace(/^wg:/, 'wireguard:'));
  const q = (k) => u.searchParams.get(k) || '';
  const n = base();
  n.proto = 'wireguard'; n.host = hostOf(u); n.port = +u.port || 51820; n.name = dec(u.hash.slice(1)) || n.host;
  n.secret = dec(u.username);
  put(n.x, 'pub', q('publickey') || q('publicKey')); put(n.x, 'addr', q('address')); put(n.x, 'mtu', q('mtu'));
  put(n.x, 'reserved', q('reserved')); put(n.x, 'psk', q('presharedkey'));
  return n;
}

function socks(link) {
  const u = new URL(link.replace(/^socks[45]?:/, 'socks:'));
  const n = base();
  n.proto = 'socks'; n.host = hostOf(u); n.port = +u.port || 1080; n.name = dec(u.hash.slice(1)) || n.host;
  let ui = dec(u.username + (u.password ? ':' + u.password : ''));
  if (ui && !ui.includes(':')) { try { ui = b64(ui); } catch (e) { /* keep */ } }
  if (ui.includes(':')) { n.x.user = ui.slice(0, ui.indexOf(':')); n.secret = ui.slice(ui.indexOf(':') + 1); } else n.secret = ui;
  return n;
}

function parseLink(link) {
  const l = link.trim();
  try {
    let n = null;
    if (l.startsWith('vless://')) n = urlLink(l, 'vless');
    else if (l.startsWith('trojan://')) n = urlLink(l, 'trojan');
    else if (l.startsWith('vmess://')) n = vmess(l);
    else if (l.startsWith('ss://')) n = ss(l);
    else if (l.startsWith('hysteria2://') || l.startsWith('hy2://')) n = hy2(l);
    else if (l.startsWith('tuic://')) n = tuic(l);
    else if (l.startsWith('wireguard://') || l.startsWith('wg://')) n = wg(l);
    else if (/^socks[45]?:\/\//.test(l)) n = socks(l);
    if (n) n.raw = l;
    return n;
  } catch (e) { return null; }
}

function parseSubscription(text) {
  text = text.trim();
  if (!/:\/\//.test(text)) { try { text = b64(text); } catch (e) { /* keep */ } }
  return text.split(/\r?\n/).map(parseLink).filter(Boolean);
}

module.exports = { parseLink, parseSubscription };
