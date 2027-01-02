'use strict';
const $ = (s) => document.querySelector(s);
// thin white line under the header while a subscription updates / a test runs (like v2rayNG)
const BAR = new Set(['update-sub', 'update-subs', 'add-sub', 'import', 'ping', 'real-delay', 'best']);
let barN = 0;
const A = async (c, ...a) => {
  if (!BAR.has(c)) return window.api.call(c, ...a);
  barN++; $('#pbar').hidden = false;
  try { return await window.api.call(c, ...a); } finally { if (--barN <= 0) { barN = 0; $('#pbar').hidden = true; } }
};

// ---------- icons (Material paths, inline SVG so every icon has the same size) ----------
const P = {
  menu: 'M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z', add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z',
  more: 'M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z',
  search: 'M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
  fav: 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z',
  favb: 'M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z',
  place: 'M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z',
  list: 'M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z',
  up: 'M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z', down: 'M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z',
  info: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z',
  refresh: 'M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z',
  edit: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  del: 'M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z',
  back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
  star: 'M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z',
  build: 'M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z',
  lock: 'M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z',
  share: 'M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z',
  stop: 'M6 6h12v12H6z', bolt: 'M13 2L4 14h6l-1 8 9-12h-6z',
  gear: 'M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z',
};
const svg = (k) => `<svg class="ic" viewBox="0 0 24 24"><path d="${P[k]}"/></svg>`;
const ibtn = (k, cls = '', title = '') => { const b = document.createElement('button'); b.className = 'ib ' + cls; b.title = title; b.innerHTML = svg(k); return b; };
const el = (tag, props = {}, ...kids) => {
  const e = document.createElement(tag);
  Object.entries(props).forEach(([k, v]) => { if (k === 'class') e.className = v; else if (k.startsWith('on')) e.addEventListener(k.slice(2), v); else if (k === 'html') e.innerHTML = v; else e.setAttribute(k, v); });
  kids.flat().forEach((c) => { if (c != null) e.append(c.nodeType ? c : document.createTextNode(c)); });
  return e;
};

// ---------- state ----------
let db = { servers: [], subs: [], selected: null, settings: {}, state: 'off', engine: '', mode: '' };
let pings = {}, delays = {}, exit = { ip: '', cc: '' }, live = -1, speed = { down: 0, up: 0 }, since = 0, note = '';
let view = 'all', openAll = false, openSubs = new Set(), search = false, q = '', sortDelay = false, dirty = false, busy = false, page = null, justOpened = null;   // folder that was just opened or closed (animated once)
const logs = [];

const isFa = () => db.settings.language === 'fa' || (db.settings.language !== 'en' && (navigator.language || '').startsWith('fa'));
const L = (fa, en) => (isFa() ? fa : en);
const sel = () => db.servers.find((n) => n.id === db.selected);

const flagOf = (cc) => (cc && cc.length === 2 ? String.fromCodePoint(...[...cc.toUpperCase()].map((c) => 0x1F1E6 + c.charCodeAt(0) - 65)) : '');
const flagCode = (emoji) => (emoji ? [...emoji].map((c) => String.fromCharCode(c.codePointAt(0) - 0x1F1E6 + 97)).join('') : '');
const flagImg = (cc, cls = '') => el('img', { src: `flags/${cc}.webp`, alt: '', class: cls, draggable: 'false' });
const leadingFlag = (name) => (name.match(/[\u{1F1E6}-\u{1F1FF}]{2}/u) || [''])[0];
const stripFlags = (name) => name.replace(/[\u{1F1E6}-\u{1F1FF}\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\uFE0F\u20E3\u200D]/gu, '').trim();
const fmtBytes = (b) => { if (b < 0) return '—'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return (i ? b.toFixed(1) : Math.round(b)) + ' ' + u[i]; };
const fmtSpeed = (b) => fmtBytes(b) + '/s';
const fmtDate = (s) => (s > 0 ? new Date(s * 1000).toISOString().slice(0, 10) : '∞');

let toastT;
function toast(msg, err) { const t = $('#toast'); t.textContent = msg; t.className = 'show' + (err ? ' err' : ''); clearTimeout(toastT); toastT = setTimeout(() => (t.className = ''), err ? 5000 : 2600); }
async function task(fn) {
  if (busy) return; busy = true;
  try { const r = await fn(); if (typeof r === 'string') toast(r); } catch (e) { toast(e.message, true); }
  busy = false;
}
async function refreshDb() { const d = await A('db'); db = d; }
// add configs and open "All configs" when they went there (a subscription link gets its own folder)
async function importCfg(text) { const before = nodesOf('').length; const n = await A('import', text); await refreshDb(); if (nodesOf('').length > before) { openAll = true; justOpened = 'all'; } return n; }

// ---------- dialogs / menu ----------
function ask(title, fields, ok) {
  return new Promise((res) => {
    $('#dt').textContent = title; const f = $('#df'); f.innerHTML = '';
    const inputs = fields.map((x) => { const i = el('input', { type: 'text', value: x.value || '' }); f.append(el('div', { class: 'field' }, el('label', {}, x.label), i)); return i; });
    $('#d-no').hidden = false; $('#d-ok').textContent = ok || L('تأیید', 'OK'); $('#d-no').textContent = L('انصراف', 'Cancel');
    $('#dlg').hidden = false; (inputs[0] || $('#d-ok')).focus();
    const done = (v) => { $('#dlg').hidden = true; $('#d-ok').onclick = $('#d-no').onclick = null; res(v); };
    $('#d-ok').onclick = () => done(inputs.map((i) => i.value.trim())); $('#d-no').onclick = () => done(null);
  });
}
const confirmBox = async (msg) => (await ask(msg, [], L('بله', 'Yes'))) !== null;
function message(title, text) {
  $('#dt').textContent = title; const f = $('#df'); f.innerHTML = ''; f.append(el('pre', {}, text));
  $('#d-no').textContent = ''; $('#d-no').hidden = true; $('#d-ok').textContent = L('بستن', 'Close'); $('#dlg').hidden = false;
  $('#d-ok').onclick = () => { $('#dlg').hidden = true; $('#d-no').hidden = false; };
}
function showMenu(x, y, items) {
  const m = $('#menu'); m.innerHTML = '';
  items.forEach((it) => m.append(el('div', { onclick: () => { m.hidden = true; it.f(); } }, it.t)));
  m.hidden = false; const r = m.getBoundingClientRect();
  m.style.left = Math.max(6, Math.min(x, innerWidth - r.width - 6)) + 'px'; m.style.top = Math.max(6, Math.min(y, innerHeight - r.height - 6)) + 'px';
}
document.addEventListener('click', (e) => { if (!e.target.closest('#menu') && !e.target.closest('[data-menu]')) $('#menu').hidden = true; });

function hold(node, open) {
  let t, held = false;
  node.addEventListener('contextmenu', (e) => { e.preventDefault(); open(e.clientX, e.clientY); });
  node.addEventListener('pointerdown', (e) => { held = false; if (e.button === 0) t = setTimeout(() => { held = true; open(e.clientX, e.clientY); }, 500); });
  ['pointerup', 'pointerleave', 'pointercancel'].forEach((n) => node.addEventListener(n, () => clearTimeout(t)));
  node.addEventListener('click', (e) => { if (held) { held = false; e.stopImmediatePropagation(); } }, true);
  node.dataset.menu = '1';
  return node;
}
function subMenu(sub, x, y) {
  const done = async () => { await refreshDb(); render(); if (page === 'subs') openPage('subs'); };
  showMenu(x, y, [
    { t: L('پینگ‌گیری', 'Ping'), f: () => testGroup(nodesOf(sub.id)) },
    { t: L('بروزرسانی', 'Update'), f: () => task(async () => { await A('update-sub', sub.id); await done(); }) },
    { t: L('ویرایش نام', 'Rename'), f: async () => { const v = await ask(L('نام اشتراک', 'Subscription name'), [{ label: L('نام', 'Name'), value: sub.title || sub.name }]); if (v) { await A('rename-sub', sub.id, v[0]); await done(); } } },
    { t: L('کپی لینک', 'Copy link'), f: () => A('copy', sub.url).then(() => toast(L('کپی شد', 'Copied'))) },
    { t: L('کد QR', 'QR code'), f: () => showQr(sub.title || sub.name, sub.url) },
    { t: L('حذف', 'Delete'), f: async () => { if (await confirmBox(L('این اشتراک و سرورهاش حذف بشه؟', 'Delete this subscription and its servers?'))) { await A('remove-sub', sub.id); await done(); } } },
  ]);
}

// ---------- header ----------
function renderHeader() {
  const s = db.state, node = sel();
  $('#hd').className = s === 'on' ? 'on' : s === 'connecting' ? 'busy' : '';
  $('#pill').textContent = s === 'on' ? 'ON' : s === 'connecting' ? '•••' : 'OFF';
  $('#protoT').textContent = node ? `${node.proto.toUpperCase()}  ${node.port}` : ''; $('#proto').hidden = !node;
  // big title: the config's own name; the server address sits opposite the ping, same size, shrinking a little for long hosts
  const nm = node ? stripFlags(node.name) || node.host : L('یک سرور انتخاب کن', 'Select a location'); const loc = $('#loc'); loc.textContent = nm;
  loc.style.fontSize = (nm.length <= 14 ? 32 : nm.length <= 20 ? 26 : nm.length <= 28 ? 21 : 17) + 'px';
  // the flag is only shown while connecting / connected (exit country when connected, otherwise the selected server's flag)
  const cc = s === 'on' && exit.cc ? exit.cc.toLowerCase() : node ? flagCode(leadingFlag(node.name)) : '';
  const show = s !== 'off' && !!cc; const bg = $('#hbg'); const want = show ? `url("flags/${cc}.webp")` : '';
  if (show && bg.dataset.v !== want) { bg.dataset.v = want; bg.style.backgroundImage = want; }
  $('#top').classList.toggle('flag', show);
  const c = $('#cores'); c.innerHTML = '';
  [['xray', 'Xray'], ['singbox', 'sing-box']].forEach(([id, label]) => c.append(el('button', {
    class: db.settings.engine === id ? 'on' : '',
    onclick: () => task(async () => { if (db.settings.engine === id) return; const sv = await A('save-settings', { engine: id }); db.settings.engine = id; if (sv && sv.mode) db.settings.mode = sv.mode; renderHeader(); if (db.state !== 'off') await A('connect'); }),
  }, label)));
  if (s === 'on' && db.engine && db.engine !== db.settings.engine) c.append(el('span', { class: 'dim', style: 'color:var(--amber);align-self:center' }, '→ ' + (db.engine === 'xray' ? 'Xray' : 'sing-box')));
  renderStats();
  $('#ir').checked = db.settings.route === 'bypass_ir'; $('#irlabel').textContent = L('عبور ایران', 'IRAN BYPASS');
  const sh = $('#share'); sh.className = 'share-btn' + (db.settings.allowLan || db.settings.shareHotspot ? ' on' : ''); $('#sharelbl').textContent = L('اشتراک VPN', 'Share VPN');
  $('#shareic').innerHTML = svg('share');
  $('#t-all').classList.toggle('on', view === 'all' && !search); $('#t-fav').classList.toggle('on', view === 'fav'); $('#t-search').classList.toggle('on', search);
  $('#t-fav').innerHTML = svg(view === 'fav' ? 'fav' : 'favb');
}
function renderStats() {
  const s = db.state; const t = s === 'on' ? Math.max(0, Math.floor((Date.now() - since) / 1000)) : 0;
  const tm = t >= 3600 ? `${Math.floor(t / 3600)}:${String(Math.floor(t / 60) % 60).padStart(2, '0')}:${String(t % 60).padStart(2, '0')}` : `${String(Math.floor(t / 60)).padStart(2, '0')}:${String(t % 60).padStart(2, '0')}`;
  $('#stats').textContent = s === 'on' ? `${db.engine === 'singbox' ? `↓ ${fmtSpeed(speed.down)}  ↑ ${fmtSpeed(speed.up)}  ` : ''}${tm}` : s === 'connecting' ? note || L('در حال اتصال...', 'Connecting...') : '';
  // server address opposite the ping: while connected its IP (short and readable), otherwise the host name; same size as the ping
  const hostTxt = s === 'on' && exit.ip ? exit.ip : sel() ? sel().host : ''; const hs = (hostTxt.length <= 15 ? 20 : hostTxt.length <= 19 ? 18 : hostTxt.length <= 24 ? 16 : 14) + 'px';
  $('#host').textContent = hostTxt; $('#host').style.fontSize = hs; $('#pingbtn').style.fontSize = hs;
  // ping of the selected server: live while connected, otherwise its last test result
  const node = sel(); const pg = $('#ping'); let ms = null;
  if (s === 'on') ms = live >= 0 ? live : null; else if (node) { const d = delays[node.id] ?? pings[node.id]; ms = d === undefined ? null : d; }
  let txt = '— ms', col = '#ffffffcc';
  if (s === 'on' && ms == null) col = 'var(--amber)';
  else if (ms != null) { txt = ms === -3 ? 'UDP' : ms < 0 ? 'timeout' : ms + ' ms'; col = ms === -3 ? '#ffffffcc' : ms < 0 || ms > 800 ? 'var(--red)' : ms > 300 ? 'var(--amber)' : 'var(--green)'; }
  pg.textContent = txt; pg.style.color = col; $('#sigbox').replaceChildren(signal(ms));
}
setInterval(() => { if (db.state === 'on') renderStats(); }, 1000);

// ---------- locations ----------
const orderBy = (l) => { if (!sortDelay) return l; const sc = (n) => { const d = delays[n.id] ?? pings[n.id]; return d == null || d < 0 ? 1e9 : d; }; return [...l].sort((a, b) => sc(a) - sc(b)); };
function nodesOf(id) { const known = new Set(db.subs.map((x) => x.id)); return db.servers.filter((n) => (id === '' ? !known.has(n.sub) : n.sub === id)); }
// what the list-level buttons act on: the favourites / search results, otherwise every server
function sortedFiltered() { return orderBy(db.servers.filter((n) => (view !== 'fav' || n.fav) && (!q || n.name.toLowerCase().includes(q) || n.host.toLowerCase().includes(q)))); }
function signal(d) {
  const bars = d == null || d < 0 ? 0 : d < 150 ? 4 : d < 300 ? 3 : d < 600 ? 2 : 1;
  const s = el('span', { class: 'sig' }); for (let i = 0; i < 4; i++) s.append(el('i', { class: i < bars ? 'on' : '', style: `height:${35 + 22 * i}%` })); return s;
}
const testGroup = (l) => { if (l.length) runDelay(l); };
const flagBox = (cc, icon) => el('div', { class: 'fl' }, cc ? flagImg(cc) : el('span', { html: svg(icon) }));
function bestEl(label, fn, indent) { return el('div', { class: 'best' + (indent ? ' in' : '') + (db.state === 'connecting' ? ' dis' : ''), onclick: fn }, flagBox('', 'bolt'), el('div', { class: 't' }, label), el('i', { class: 'chev' })); }
function groupEl(title, count, open, cc, icon, indent, fn, testFn, moved) {
  return el('div', { class: 'grp' + (indent ? ' in' : ''), onclick: fn }, flagBox(cc, icon), el('div', { class: 't' }, title),
    testFn ? Object.assign(ibtn('bolt', 'bolt', L('تست پینگ همه‌ی سرورها', 'Test every server')), { onclick: (e) => { e.stopPropagation(); testFn(); } }) : null, el('span', { class: 'n' }, count),
    el('span', { class: 'pm' + (open ? ' open' : '') + (moved ? ' just' : '') }, el('i'), el('i')));
}
function subCard(sub) {
  const exp = sub.expire > 0 && sub.expire * 1000 < Date.now();
  const card = el('div', { class: 'sc' }, el('div', { class: 't' }, el('b', {}, sub.title || sub.name),
    Object.assign(ibtn('info'), { onclick: () => subInfo(sub) }), Object.assign(ibtn('refresh'), { onclick: () => task(async () => { const n = await A('update-sub', sub.id); await refreshDb(); render(); return L(`${n} سرور بروز شد`, `${n} servers updated`); }), style: 'color:var(--accent)' })),
    el('div', { class: 'u' }, el('span', {}, sub.total >= 0 ? `${fmtBytes(sub.used)} / ${fmtBytes(sub.total)}` : L('حجم نامشخص', 'Traffic unknown')), el('span', { style: exp ? 'color:var(--red)' : '' }, fmtDate(sub.expire))));
  if (sub.total > 0 && sub.used >= 0) card.append(el('div', { class: 'bar' }, el('i', { style: `width:${Math.min(100, sub.used / sub.total * 100)}%` })));
  return card;
}
function rowEl(n) {
  const d = delays[n.id] ?? pings[n.id];
  const col = d == null || d === -3 ? 'dim' : d < 0 || d > 800 ? 'bad' : d > 300 ? 'mid' : 'good';
  const secs = n.security && n.security !== 'none' ? ` / ${n.security}` : '';
  const more = Object.assign(ibtn('more', 'h'), { onclick: (e) => { e.stopPropagation(); nodeMenu(n, e.clientX, e.clientY); } }); more.dataset.menu = '1';
  const heart = Object.assign(ibtn(n.fav ? 'fav' : 'favb', 'heart' + (n.fav ? ' on' : '')), { onclick: async (e) => { e.stopPropagation(); await A('fav', n.id); await refreshDb(); render(); } });
  return hold(el('div', { class: 'lr' + (n.id === db.selected ? ' sel' : ''), onclick: async () => { db.selected = n.id; await A('select', n.id); renderHeader(); renderList(); if (db.state !== 'off') task(() => A('connect')); } },
    flagBox(flagCode(leadingFlag(n.name)), 'place'),
    el('div', { class: 'nm' }, el('b', {}, stripFlags(n.name) || n.host), el('small', {}, `${n.proto.toUpperCase()} / ${n.net}${secs} · ${n.host}:${n.port}`)),
    d != null ? el('div', { class: 'pg' }, signal(d), el('span', { class: 'dly ' + col }, d === -3 ? 'UDP' : d < 0 ? 'timeout' : d + ' ms')) : null, heart, more), (x, y) => nodeMenu(n, x, y));
}
function renderList() {
  const flat = view === 'fav' || !!q; const flatList = flat ? sortedFiltered() : [];
  $('#cap').textContent = `${view === 'fav' ? L('موردعلاقه‌ها', 'Favourites') : L('همه‌ی سرورها', 'All locations')} (${flat ? flatList.length : db.servers.length})`;
  const box = $('#list'); const keep = box.scrollTop; box.innerHTML = '';
  if (!db.servers.length) { box.append(el('p', { class: 'dim', style: 'text-align:center;padding:40px 24px' }, L('هنوز سروری نداری. لینک کانفیگ یا سابسکریپشن رو کپی کن و با دکمه‌ی + وارد کن.', 'No locations yet. Copy a config link or subscription and import it with the + button.'))); return; }
  if (flat) {
    if (!flatList.length) box.append(el('p', { class: 'dim', style: 'text-align:center;padding:30px' }, L('موردی پیدا نشد.', 'Nothing found.')));
    flatList.forEach((n) => box.append(rowEl(n)));
  } else {
    // best over everything, then "All configs" (only what was added by hand), then every subscription as its own folder. Everything starts closed.
    box.append(bestEl(L('بهترین لوکیشن', 'Best Location'), () => connectBest(orderBy(db.servers))));
    // rows of a folder that was just opened slide in once
    const add = (node, key) => { if (justOpened === key) node.classList.add('anim'); box.append(node); };
    const toggle = (key) => { justOpened = key; if (key === 'all') openAll = !openAll; else if (openSubs.has(key)) openSubs.delete(key); else openSubs.add(key); renderList(); };
    const manual = orderBy(nodesOf(''));
    box.append(groupEl(L('همه‌ی کانفیگ‌ها', 'All configs'), manual.length, openAll, '', 'list', false, () => toggle('all'), () => testGroup(manual), justOpened === 'all'));
    if (openAll) {
      if (!manual.length) add(el('p', { class: 'dim hint' }, L('کانفیگ‌هایی که با دکمه‌ی + اضافه کنی اینجا میان.', 'Configs you add with the + button show up here.')), 'all');
      else add(bestEl(L('بهترین لوکیشن', 'Best Location'), () => connectBest(manual), true), 'all');
      manual.forEach((n) => add(rowEl(n), 'all'));
    }
    db.subs.forEach((sub) => {
      const id = sub.id; const nodes = orderBy(nodesOf(id)); const open = openSubs.has(id);
      const fc = nodes.map((n) => flagCode(leadingFlag(n.name))).find(Boolean) || '';
      box.append(hold(groupEl(sub.title || sub.name, nodes.length, open, fc, 'place', false, () => toggle(id), () => testGroup(nodes), justOpened === id), (x, y) => subMenu(sub, x, y)));
      if (open) {
        add(subCard(sub), id);
        add(bestEl(L('بهترین لوکیشن', 'Best Location'), () => connectBest(nodes), true), id);
        nodes.forEach((n) => add(rowEl(n), id));
      }
    });
    justOpened = null;
  }
  box.scrollTop = keep;
}
function closeDlg() { $('#dlg').hidden = true; $('#d-no').hidden = false; $('#d-ok').onclick = $('#d-no').onclick = null; }
function subInfo(s) {
  const left = s.total >= 0 && s.used >= 0 ? fmtBytes(Math.max(0, s.total - s.used)) : '—';
  const days = s.expire > 0 ? Math.floor((s.expire * 1000 - Date.now()) / 864e5) : '∞';
  const name = s.title || s.name;
  $('#dt').textContent = name; const f = $('#df'); f.innerHTML = '';
  f.append(el('pre', {}, `${L('مصرف', 'Used')}: ${fmtBytes(s.used)}\n${L('حجم کل', 'Total')}: ${fmtBytes(s.total)}\n${L('باقی‌مانده', 'Remaining')}: ${left}\n${L('انقضا', 'Expire')}: ${fmtDate(s.expire)} (${days} ${L('روز', 'days')})\n${L('آخرین بروزرسانی', 'Last update')}: ${s.updated ? new Date(s.updated).toLocaleString() : '—'}\n\n${s.url}`),
    el('div', { class: 'bar-btns', style: 'padding:8px 0 0' },
      el('button', { class: 'btn', onclick: () => { closeDlg(); showQr(name, s.url); } }, L('کد QR', 'QR code')),
      el('button', { class: 'btn ghost', onclick: () => A('copy', s.url).then(() => toast(L('کپی شد', 'Copied'))) }, L('کپی لینک', 'Copy link'))));
  $('#d-no').textContent = ''; $('#d-no').hidden = true; $('#d-ok').textContent = L('بستن', 'Close'); $('#dlg').hidden = false;
  $('#d-ok').onclick = closeDlg;
}
// QR code of a server link / subscription URL
async function showQr(title, text) {
  let svgText;
  try { svgText = await A('qr-make', text); } catch (e) { toast(e.message, true); return; }
  $('#dt').textContent = title; const f = $('#df'); f.innerHTML = '';
  f.append(el('div', { class: 'qrbox' }, el('img', { src: 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svgText), alt: 'QR', draggable: 'false' })),
    el('small', { class: 'qrtxt' }, text.length > 110 ? text.slice(0, 110) + '…' : text));
  $('#d-no').hidden = false; $('#d-no').textContent = L('کپی لینک', 'Copy link'); $('#d-ok').textContent = L('بستن', 'Close'); $('#dlg').hidden = false;
  $('#d-ok').onclick = closeDlg;
  $('#d-no').onclick = () => A('copy', text).then(() => toast(L('کپی شد', 'Copied')));
}

// ---------- reading QR codes: camera, picture file, picture in the clipboard ----------
const needJsQR = () => { if (typeof jsQR === 'undefined') throw new Error(L('کتابخانه‌ی خواندن QR همراه این نسخه نیست.', 'The QR reader library is missing from this build.')); };
function decodePicture(src, w, h) {                 // tries a few sizes: huge screenshots and tiny codes both work
  needJsQR();
  const c = document.createElement('canvas'); const x = c.getContext('2d', { willReadFrequently: true }); let last = 0;
  for (const side of [1600, 1000, 600]) {
    const f = Math.min(1, side / Math.max(w, h)); if (f === last) continue; last = f;
    c.width = Math.max(1, Math.round(w * f)); c.height = Math.max(1, Math.round(h * f));
    x.fillStyle = '#fff'; x.fillRect(0, 0, c.width, c.height); x.drawImage(src, 0, 0, c.width, c.height);
    const d = x.getImageData(0, 0, c.width, c.height);
    const r = jsQR(d.data, c.width, c.height, { inversionAttempts: 'attemptBoth' });
    if (r && r.data) return r.data;
  }
  return '';
}
const decodeB64 = ({ mime, b64 }) => new Promise((res, rej) => {
  const im = new Image();
  im.onload = () => { try { res(decodePicture(im, im.naturalWidth, im.naturalHeight)); } catch (e) { rej(e); } };
  im.onerror = () => rej(new Error(L('عکس باز نشد.', 'Could not open this picture.')));
  im.src = `data:${mime};base64,${b64}`;
});
const importQrText = (text) => task(async () => { const n = await importCfg(text); render(); return L(`${n} سرور اضافه شد`, `${n} servers added`); });
function scanPicture(fromClipboard) {
  return task(async () => {
    const r = await A(fromClipboard ? 'qr-clipboard-image' : 'qr-pick-image');
    if (!r) return;                                   // dialog cancelled
    const text = await decodeB64(r);
    if (!text) throw new Error(L('توی عکس QR کدی پیدا نشد.', 'No QR code found in the picture.'));
    const n = await importCfg(text); render();
    return L(`${n} سرور اضافه شد`, `${n} servers added`);
  });
}
async function scanCamera() {
  try { needJsQR(); } catch (e) { return toast(e.message, true); }
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) return toast(L('دوربین در دسترس نیست.', 'No camera available.'), true);
  const wrap = $('#scan'), v = $('#scanv'); let stream = null, stop = false;
  const close = () => { stop = true; if (stream) stream.getTracks().forEach((t) => t.stop()); v.srcObject = null; wrap.hidden = true; };
  $('#scanhint').textContent = L('QR کد رو جلوی دوربین بگیر', 'Show a QR code to the camera');
  $('#scan-img').textContent = L('عکس', 'Picture'); $('#scan-x').textContent = L('بستن', 'Close');
  $('#scan-x').onclick = close; $('#scan-img').onclick = () => { close(); scanPicture(false); };
  wrap.hidden = false;
  try { stream = await navigator.mediaDevices.getUserMedia({ video: { width: { ideal: 1280 }, height: { ideal: 720 } }, audio: false }); }
  catch (e) { close(); return toast(L('دوربین پیدا نشد یا اجازه داده نشد. از «عکس» استفاده کن.', 'No camera found, or access was denied. Use "Picture" instead.'), true); }
  if (stop) { stream.getTracks().forEach((t) => t.stop()); return; }
  v.srcObject = stream; try { await v.play(); } catch (e) { /* ignore */ }
  const c = document.createElement('canvas'), x = c.getContext('2d', { willReadFrequently: true }); let n = 0;
  const tick = () => {
    if (stop) return;
    if (v.videoWidth) {
      const f = Math.min(1, 1100 / v.videoWidth); c.width = Math.round(v.videoWidth * f); c.height = Math.round(v.videoHeight * f);
      x.drawImage(v, 0, 0, c.width, c.height);
      const d = x.getImageData(0, 0, c.width, c.height);
      const r = jsQR(d.data, c.width, c.height, { inversionAttempts: ++n % 4 === 0 ? 'attemptBoth' : 'dontInvert' });
      if (r && r.data) { close(); importQrText(r.data); return; }
    }
    setTimeout(tick, 90);
  };
  tick();
}
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !$('#scan').hidden) $('#scan-x').click(); });
// hidden in the tray or minimized: never leave the camera on
document.addEventListener('visibilitychange', () => { if (document.hidden && !$('#scan').hidden) $('#scan-x').click(); });

// ---------- connect to the fastest server of the current tab ----------
function connectBest(list) {
  if (!list.length) return toast(L('سروری برای تست نیست.', 'No servers to test.'), true);
  return task(async () => {
    toast(L('در حال پیدا کردن بهترین سرور...', 'Finding the best server...'));
    const ids = list.map((n) => n.id);
    ids.forEach((id) => { delete pings[id]; delete delays[id]; }); renderList();
    const found = await A('best', ids);
    if (found && found.cancelled) return;
    const best = found && list.find((n) => n.id === found.id);
    if (!best) throw new Error(L('هیچ سروری جواب نداد.', 'No server responded.'));
    if (found.tcpOnly) delete delays[best.id];
    db.selected = best.id; await A('select', best.id); renderHeader(); renderList();
    await A('connect');
    const nm = stripFlags(best.name) || best.host;
    const kind = found.tcpOnly ? L('پینگ TCP: ', 'TCP ping: ') : '';
    return L(`بهترین سرور: ${nm} (${kind}${found.ms} ms)`, `Best server: ${nm} (${kind}${found.ms} ms)`);
  });
}

function nodeMenu(n, x, y) {
  showMenu(x, y, [
    { t: L('ویرایش', 'Edit'), f: async () => { const d = await A('node', n.id); const v = await ask(L('ویرایش سرور', 'Edit server'), [{ label: L('نام', 'Name'), value: d.name }, { label: 'Address', value: d.host }, { label: 'Port', value: String(d.port) }, { label: 'UUID / password', value: d.secret }, { label: 'SNI', value: d.sni }, { label: 'Path', value: d.path }, { label: 'Host header', value: d.hostHeader }]); if (v) { await A('edit-node', n.id, { name: v[0], host: v[1], port: v[2], secret: v[3], sni: v[4], path: v[5], hostHeader: v[6] }); await refreshDb(); render(); } } },
    { t: n.fav ? L('حذف از موردعلاقه', 'Remove favourite') : L('افزودن به موردعلاقه', 'Add to favourites'), f: async () => { await A('fav', n.id); await refreshDb(); render(); } },
    { t: L('کپی لینک', 'Copy link'), f: async () => { await A('copy', await A('link', n.id)); toast(L('کپی شد', 'Copied')); } },
    { t: L('کد QR', 'QR code'), f: async () => { const l = await A('link', n.id); if (!l) return toast(L('لینک این سرور در دسترس نیست (ویرایش شده).', 'The link of this server is not available (it was edited).'), true); showQr(stripFlags(n.name) || n.host, l); } },
    { t: L('تست تأخیر واقعی', 'Real delay test'), f: () => { delete delays[n.id]; renderList(); A('real-delay', [n.id], true).catch((x) => toast(x.message, true)); } },
    { t: L('حذف', 'Delete'), f: async () => { if (!(await confirmBox(L('این سرور حذف بشه؟', 'Delete this server?')))) return; await A('remove', n.id); await refreshDb(); render(); } },
  ]);
}

// ---------- header buttons ----------
$('#b-menu').innerHTML = svg('menu'); $('#b-add').innerHTML = svg('add'); $('#b-more').innerHTML = svg('more'); $('#b-ir-info').innerHTML = svg('info'); $('#b-back').innerHTML = svg('back'); $('#b-node').innerHTML = svg('more');
$('#t-all').innerHTML = svg('place'); $('#t-fav').innerHTML = svg('favb'); $('#t-log').innerHTML = svg('list'); $('#t-search').innerHTML = svg('search');
$('#b-add').dataset.menu = $('#b-more').dataset.menu = $('#b-node').dataset.menu = '1';
$('#t-all').title = L('همه‌ی سرورها', 'All locations'); $('#t-fav').title = L('موردعلاقه‌ها', 'Favourites'); $('#t-log').title = L('گزارش', 'Log'); $('#t-search').title = L('جستجو', 'Search'); $('#b-add').title = L('افزودن', 'Add');
$('#t-all').addEventListener('click', () => { view = 'all'; if (search) { search = false; q = ''; $('#q').value = ''; $('#searchbar').hidden = true; } renderHeader(); renderList(); });
$('#t-fav').addEventListener('click', () => { view = view === 'fav' ? 'all' : 'fav'; renderHeader(); renderList(); });
$('#t-log').addEventListener('click', () => openPage('logs'));
$('#t-search').addEventListener('click', () => { search = !search; if (!search) { q = ''; $('#q').value = ''; } $('#searchbar').hidden = !search; if (search) $('#q').focus(); renderHeader(); renderList(); });
$('#b-node').addEventListener('click', (e) => { const n = sel(); if (!n) return; const r = e.currentTarget.getBoundingClientRect(); nodeMenu(n, r.left - 150, r.bottom); });
$('#proto').addEventListener('click', (e) => { const n = sel(); if (!n) return; const r = e.currentTarget.getBoundingClientRect(); nodeMenu(n, r.left, r.bottom); });
$('#pingbtn').addEventListener('click', () => { const n = sel(); if (!n) return; if (db.state === 'on') refreshLive(); else runDelay([n]); });
document.querySelectorAll('[data-w]').forEach((b) => b.addEventListener('click', () => A('win', b.dataset.w)));
$('#power').addEventListener('click', () => task(() => (db.state === 'off' ? A('connect') : A('disconnect'))));
$('#ir').addEventListener('change', (e) => task(async () => { const route = e.target.checked ? 'bypass_ir' : 'global'; await A('save-settings', { route }); db.settings.route = route; if (db.state !== 'off') await A('connect'); }));
$('#b-ir-info').addEventListener('click', () => message(L('عبور ایران', 'Iran bypass'), L('وقتی روشنه، دامنه‌های .ir (و با Xray + فایل‌های Geo، ترافیک ایران) مستقیم و بدون سرور می‌رن.', 'When on, .ir domains (and Iran traffic with Xray + geo files) go direct, not through the server.')));
$('#q').addEventListener('input', (e) => { q = e.target.value.toLowerCase(); renderList(); });
$('#b-add').addEventListener('click', (e) => { const r = e.currentTarget.getBoundingClientRect(); showMenu(r.left - 150, r.bottom, [
  { t: L('وارد کردن از کلیپ‌بورد', 'Import from clipboard'), f: () => task(async () => { const n = await importCfg(await A('clip')); render(); return L(`${n} سرور اضافه شد`, `${n} servers added`); }) },
  { t: L('اسکن QR با دوربین', 'Scan QR with camera'), f: scanCamera },
  { t: L('QR از روی عکس (فایل)', 'QR from a picture (file)'), f: () => scanPicture(false) },
  { t: L('QR از عکس کلیپ‌بورد', 'QR from clipboard picture'), f: () => scanPicture(true) },
  { t: L('افزودن سابسکریپشن', 'Add subscription'), f: addSub },
]); });
$('#b-more').addEventListener('click', (e) => { const r = e.currentTarget.getBoundingClientRect(); showMenu(r.left - 150, r.bottom, [
  { t: L('تست پینگ TCP همه', 'TCP ping all'), f: () => runPing(sortedFiltered()) },
  { t: L('تست تأخیر واقعی همه', 'Real delay test all'), f: () => runDelay(sortedFiltered()) },
  { t: L('توقف تست‌ها', 'Stop tests'), f: () => A('stop-tests') },
  { t: (sortDelay ? '✓ ' : '') + L('مرتب‌سازی بر اساس تأخیر', 'Sort by delay'), f: () => { sortDelay = !sortDelay; renderList(); } },
  { t: L('حذف همه', 'Delete all'), f: async () => { if (await confirmBox(L('همه‌ی سرورها حذف بشن؟', 'Delete all servers?'))) { await A('remove-all'); await refreshDb(); render(); } } },
]); });
// A new test replaces the running one; old numbers are cleared so they can't hide the new ones.
function runPing(list) { list.forEach((n) => { delete pings[n.id]; delete delays[n.id]; }); renderList(); return A('ping', list.map((n) => n.id)).catch((x) => toast(x.message, true)); }
function runDelay(list) { list.forEach((n) => { delete pings[n.id]; delete delays[n.id]; }); renderList(); return A('real-delay', list.map((n) => n.id)).catch((x) => toast(x.message, true)); }
async function addSub() { const v = await ask(L('افزودن سابسکریپشن', 'Add subscription'), [{ label: L('نام', 'Name') }, { label: 'URL' }]); if (v) task(async () => { const n = await A('add-sub', v[0], v[1]); await refreshDb(); render(); return L(`${n} سرور اضافه شد`, `${n} servers added`); }); }

// ---------- share VPN over the local network ----------
// the whole tunnel for other devices (Windows hotspot or LAN cable), and a proxy on the local network ----------
let refreshShare = null;
window.api.on('hotspot', () => { if (refreshShare) refreshShare(); });
async function shareDialog() {
  let info = await A('share-info'), nics = null;
  $('#dt').textContent = L('اشتراک VPN', 'Share VPN');
  const f = $('#df'); f.innerHTML = '';
  const row = (text, input) => el('div', { class: 'field sw-row', style: 'padding:9px 14px;margin:6px 0' }, el('div', {}, text), el('label', { class: 'sw' }, input, el('i')));
  const hs = el('input', { type: 'checkbox' }); hs.checked = !!db.settings.shareHotspot;
  const sw = el('input', { type: 'checkbox' }); sw.checked = !!db.settings.allowLan;
  const hsBox = el('div', { class: 'shbox', style: 'padding:4px 0 10px' });
  const box = el('div', { class: 'shbox', style: 'padding:4px 0 0' });
  let cable = !!db.settings.shareLan;      // which way is picked: false = Wi-Fi hotspot, true = LAN cable
  f.append(row(L('اشتراک VPN با دستگاه‌های دیگه (کل اینترنت)', 'Share the VPN with other devices (all traffic)'), hs), hsBox,
    row(L('پروکسی برای دستگاه‌های همین شبکه', 'Proxy for devices on this network'), sw), box);

  const line = (text, color) => hsBox.append(el('small', { dir: 'auto', style: 'display:block;padding:2px 6px' + (color ? ';color:var(--' + color + ')' : '') }, text));
  const button = (text, fn) => hsBox.append(el('button', { class: 'btn ghost', type: 'button', onclick: fn }, text));
  const note = (text) => line(text);
  const share = async (on, lan) => {
    try { await A('hotspot', on, lan); } catch (e) { toast(e.message, true); }
    await refreshDb(); renderHeader(); await refreshShare();
  };
  const fillTargets = () => {
    const tab = (text, isCable) => el('button', { class: 'btn' + (cable === isCable ? '' : ' ghost'), type: 'button', style: 'flex:1', onclick: async () => {
      cable = isCable;
      if (!cable) { if (db.settings.shareLan) await share(hs.checked, ''); else fill(); return; }
      fill(); nics = await A('lan-adapters'); fill();
    } }, text);
    hsBox.append(el('div', { style: 'display:flex;gap:8px;padding:0 14px 6px' }, tab(L('هات‌اسپات وای‌فای', 'Wi-Fi hotspot'), false), tab(L('کابل LAN به مودم دوم', 'LAN cable to a second modem'), true)));
  };
  const fillNics = () => {
    if (!nics) { note(L('در حال پیدا کردن کارت‌های شبکه…', 'Looking for network adapters…')); return; }
    if (!nics.length) line(L('کارت شبکه‌ی کابلی پیدا نشد. یه مبدل USB به LAN لازمه.', 'No wired network adapter found. A USB to LAN adapter is needed.'), 'amber');
    nics.forEach((n) => {
      const picked = db.settings.shareLan === n.name;
      const why = n.internet ? L('اینترنت خود کامپیوتر از این میاد', 'this is the computer\'s own internet') : n.up ? L('کابل وصله', 'cable connected') : L('کابل وصل نیست', 'no cable');
      hsBox.append(el('div', { class: 'shr', style: (picked ? 'border-color:var(--green);' : '') + (n.internet && !picked ? 'opacity:.5' : ''), onclick: () => {
        if (n.internet && !picked) { toast(L('این کارت اینترنت خود کامپیوتره؛ کارت دیگه‌ای انتخاب کن.', 'This adapter is the computer\'s own internet; pick another one.'), true); return; }
        share(hs.checked, n.name);
      } }, el('span', {}, why), el('b', {}, (picked ? '✓ ' : '') + n.name)));
    });
    button(L('بررسی دوباره', 'Refresh'), async () => { nics = await A('lan-adapters'); fill(); });
  };
  const errorText = (code) => code === 'lan-has-internet' ? L('کابل به پورت LAN مودم دوم خورده یا اینترنت کامپیوتر از همین میاد. به پورت WAN (Internet) بزنش.', 'The cable is in a LAN port of the other modem, or this adapter is the computer\'s own internet. Use the WAN (Internet) port.')
    : code === 'lan-missing' ? L('این کارت شبکه پیدا نشد.', 'That network adapter was not found.') : L('تنظیم نشد: ', 'Could not set it up: ') + code;
  const fillHotspot = () => {
    hsBox.innerHTML = '';
    const h = info.hotspot, lan = db.settings.shareLan || '';
    fillTargets();
    if (cable) {
      note(L('کابل: از کارت LAN کامپیوتر به پورت WAN (Internet) مودم دوم. اینترنت خود کامپیوتر باید از وای‌فای یا یه کارت دیگه باشه.', 'Cable: from the computer\'s LAN port to the WAN (Internet) port of the second modem. The computer itself must get its internet from Wi-Fi or another adapter.'));
      note(L('توی مودم دوم، WAN رو روی «دریافت خودکار IP (DHCP)» بذار.', 'On the second modem set WAN to automatic IP (DHCP).'));
      fillNics();
    }
    if (!hs.checked) { note(L('کلید بالا رو روشن کن تا همه‌ی اینترنت اون دستگاه‌ها از VPN رد بشه.', 'Turn the switch on to send all their traffic through the VPN.')); return; }
    if (cable && !lan) { line(L('یکی از کارت‌های بالا رو انتخاب کن.', 'Pick one of the adapters above.'), 'amber'); return; }
    if (db.state === 'off') line(L('اتصال خاموشه؛ اول وصل شو.', 'The VPN is off - connect first.'), 'amber');
    else if (h.state === 'on') line(cable ? L('مودم دوم حالا اینترنت رو از VPN می‌گیره.', 'The second modem now gets its internet through the VPN.')
      : L('هات‌اسپات از VPN رد می‌شه. گوشی رو به هات‌اسپات همین کامپیوتر وصل کن.', 'The hotspot goes through the VPN. Connect your phone to this computer\'s hotspot.'), 'green');
    else if (h.state === 'applying') line(L('در حال تنظیم…', 'Setting up…'), 'amber');
    else if (h.state === 'error') { line(errorText(h.error), 'amber'); button(L('دوباره امتحان کن', 'Try again'), () => A('hotspot-retry')); }
    else line(cable ? L('کابل رو وصل و مودم دوم رو روشن کن؛ بقیه‌اش خودکاره.', 'Plug the cable in and power the second modem; the rest is automatic.')
      : L('«Mobile hotspot» ویندوز رو روشن کن؛ بقیه‌اش خودکاره.', 'Switch on "Mobile hotspot" in Windows; the rest is automatic.'), 'amber');
    if (cable) note(L('با قطع VPN، مودم دوم اینترنت نداره تا بدون VPN چیزی رد نشه.', 'While the VPN is off the second modem has no internet, so nothing goes around the VPN.'));
    else {
      button(L('تنظیمات هات‌اسپات ویندوز', 'Windows hotspot settings'), () => A('open-hotspot'));
      note(L('اگه بعد از قطع VPN گوشی اینترنت نداشت، هات‌اسپات رو یک بار خاموش و روشن کن.', 'If the phone has no internet after disconnecting, switch the hotspot off and on once.'));
    }
  };
  const fillProxy = () => {
    box.innerHTML = '';
    if (!sw.checked) { box.append(el('small', { dir: 'auto', style: 'display:block;padding:2px 6px' }, L('فقط برای برنامه‌هایی که تنظیم پروکسی دارن (مرورگر، تلگرام). اینستاگرام و خیلی برنامه‌ها ازش رد نمی‌شن.', 'Only for apps with a proxy setting (browser, Telegram). Instagram and many others ignore it.'))); return; }
    if (!info.ips.length) { box.append(el('small', {}, L('به هیچ شبکه‌ای وصل نیستی.', 'No network connection found.'))); return; }
    info.ips.forEach((ip) => (info.active === 'tun' || info.engine !== 'xray' ? [['SOCKS5 / HTTP', `${ip}:${info.port}`]] : [['SOCKS5', `${ip}:${info.port}`], ['HTTP', `${ip}:${info.httpPort}`]])
      .forEach(([k, a]) => box.append(el('div', { class: 'shr', onclick: () => A('copy', a).then(() => toast(L('کپی شد', 'Copied'))) }, el('span', {}, k), el('b', {}, a)))));
    box.append(el('small', { dir: 'auto', style: 'display:block;padding:2px 6px' }, L('توی دستگاه دیگه پروکسی دستی رو با یکی از این آدرس‌ها تنظیم کن. فقط برنامه‌هایی که پروکسی رو رعایت می‌کنن از VPN رد می‌شن؛ برای همه‌ی برنامه‌ها از کلید اشتراک بالا استفاده کن. هر کسی توی این شبکه می‌تونه از پروکسی استفاده کنه.', 'Set a manual proxy on the other device. Only apps that honour it use the VPN; for every app use the sharing switch above. Anyone on this network can use the proxy.')));
  };
  const fill = () => { fillHotspot(); fillProxy(); };
  refreshShare = async () => { info = await A('share-info'); fill(); };
  const change = async (key, input) => {
    await A('save-settings', { [key]: input.checked }); db.settings[key] = input.checked; renderHeader(); await refreshShare();
    if (db.state !== 'off') { try { await A('connect'); } catch (e) { toast(e.message, true); } await refreshShare(); }
  };
  hs.addEventListener('change', () => share(hs.checked, cable ? db.settings.shareLan || '' : ''));
  sw.addEventListener('change', () => change('allowLan', sw));
  fill();
  if (cable) A('lan-adapters').then((list) => { nics = list; fill(); });
  $('#d-no').textContent = ''; $('#d-no').hidden = true; $('#d-ok').textContent = L('بستن', 'Close'); $('#dlg').hidden = false;
  $('#d-ok').onclick = () => { refreshShare = null; $('#dlg').hidden = true; $('#d-no').hidden = false; };
}
$('#share').addEventListener('click', shareDialog);

// ---------- drawer ----------
function drawer(open) { $('#drawer').classList.toggle('open', open); $('#scrim').hidden = !open; }
$('#b-menu').addEventListener('click', () => drawer(true)); $('#scrim').addEventListener('click', () => drawer(false));
function renderDrawer() {
  const m = $('#dmenu'); m.innerHTML = '';
  const it = (k, t, f) => m.append(el('div', { class: 'di', onclick: () => { drawer(false); f(); } }, el('span', { html: svg(k) }), t));
  it('share', L('اشتراک VPN', 'Share VPN'), shareDialog); it('star', L('اشتراک‌ها', 'Subscriptions'), () => openPage('subs')); it('gear', L('تنظیمات', 'Settings'), () => openPage('settings')); m.append(el('hr'));
  it('list', L('لاگ', 'Logs'), () => openPage('logs')); it('refresh', L('بروزرسانی هسته‌ها', 'Update cores'), () => task(async () => { toast(L('در حال دانلود...', 'Downloading...')); await A('update-cores'); return L('هسته‌ها بروز شدن', 'Cores updated'); }));
  it('build', L('پشتیبان‌گیری', 'Backup'), () => task(async () => { if (await A('backup')) return L('ذخیره شد', 'Saved'); })); it('lock', L('بازیابی', 'Restore'), () => task(async () => { if (await A('restore')) { await refreshDb(); render(); return L('بازیابی شد', 'Restored'); } }));
  it('info', L('درباره', 'About'), () => openPage('about'));
}

// ---------- pages ----------
const SCHEMA = () => [
  { sec: L('عمومی', 'General'), items: [
    { k: 'autoPing', t: 'bool', label: L('تست تأخیر واقعی خودکار هنگام ورود', 'Auto real-delay test on app start') },
    { k: 'language', t: 'select', label: L('زبان', 'Language'), o: [['auto', L('خودکار', 'Auto')], ['fa', 'فارسی'], ['en', 'English']] },
    { k: 'engine', t: 'select', label: L('هسته', 'Core'), o: [['xray', 'Xray-core'], ['singbox', 'sing-box']] },
    { k: 'mode', t: 'select', label: L('نوع اتصال', 'Connection type'), o: [['proxy', L('پروکسی سیستم', 'System proxy')], ['tun', 'TUN (' + L('کل سیستم، با sing-box', 'whole system, sing-box') + ')']] },
    { k: 'route', t: 'select', label: L('مسیریابی', 'Routing'), o: [['global', L('همه از سرور', 'Global')], ['bypass_ir', L('ایران مستقیم', 'Bypass Iran')], ['blacklist', L('لیست سیاه', 'Blacklist')]] },
    { k: 'bypassLan', t: 'bool', label: L('عبور شبکه محلی', 'Bypass LAN') }, { k: 'autoReconnect', t: 'bool', label: L('اتصال مجدد خودکار', 'Auto reconnect') },
    { k: 'allowLan', t: 'bool', label: L('اشتراک VPN با شبکه (Share)', 'Share VPN on the local network') },
    { k: 'blockWebrtc', t: 'bool', label: L('جلوگیری از نشت WebRTC', 'Block WebRTC leaks') },
    { k: 'blockQuic', t: 'bool', label: L('آپلود سریع‌تر (بستن QUIC)', 'Faster upload (block QUIC)') },
  ] },
  { sec: 'DNS', items: [
    { k: 'remoteDns', t: 'text', label: 'Remote DNS' }, { k: 'directDns', t: 'text', label: 'Direct DNS' }, { k: 'dnsHosts', t: 'text', label: 'DNS hosts (domain:address,…)' },
  ] },
  { sec: L('قوانین سفارشی', 'Custom rules'), items: [
    { k: 'customDirect', t: 'area', label: L('مستقیم (دامنه/IP)', 'Direct (domain/IP)') }, { k: 'customProxy', t: 'area', label: L('از طریق سرور', 'Via server') }, { k: 'customBlock', t: 'area', label: L('مسدود', 'Block') },
  ] },
  { sec: L('پیشرفته', 'Advanced'), items: [
    { k: 'port', t: 'num', label: L('پورت پروکسی محلی', 'Local proxy port') }, { k: 'sniffing', t: 'bool', label: 'Sniffing' },
    { k: 'mux', t: 'bool', label: 'Mux (Xray)' }, { k: 'fragment', t: 'bool', label: 'Fragment (TLS)' },
    { k: 'resolveOutbound', t: 'bool', label: L('تبدیل آدرس سرور به IP', 'Resolve server address') },
    { k: 'logLevel', t: 'select', label: 'Log level', o: ['debug', 'info', 'warning', 'error', 'none'].map((x) => [x, x]) },
    { k: 'delayUrl', t: 'text', label: 'Real delay test URL' }, { k: 'infoUrl', t: 'text', label: 'Connection info URL' },
  ] },
];
async function setSetting(k, v) {
  db.settings[k] = v; dirty = true;
  const sv = await A('save-settings', { [k]: v });
  if (k === 'engine' && sv) db.settings.mode = sv.mode;                       // sing-box => TUN, Xray => system proxy
  if (k === 'language' || k === 'engine') { render(); openPage('settings'); }
}
function buildSettings(body) {
  SCHEMA().forEach((sc) => {
    body.append(el('div', { class: 'sec' }, sc.sec));
    sc.items.forEach((it) => {
      const v = db.settings[it.k];
      if (it.t === 'bool') { const inp = el('input', { type: 'checkbox' }); inp.checked = !!v; inp.addEventListener('change', () => setSetting(it.k, inp.checked)); body.append(el('div', { class: 'field sw-row' }, el('div', {}, it.label), el('label', { class: 'sw' }, inp, el('i')))); return; }
      let ctl;
      if (it.t === 'select') { ctl = el('select', {}, it.o.map(([val, label]) => el('option', { value: val }, label))); ctl.value = v; ctl.addEventListener('change', () => setSetting(it.k, ctl.value)); }
      else if (it.t === 'area') { ctl = el('textarea', {}); ctl.value = v || ''; ctl.addEventListener('change', () => setSetting(it.k, ctl.value)); }
      else { ctl = el('input', { type: 'text' }); ctl.value = v ?? ''; ctl.style.direction = 'ltr'; ctl.addEventListener('change', () => setSetting(it.k, it.t === 'num' ? Math.min(65534, Math.max(1024, parseInt(ctl.value, 10) || 10808)) : ctl.value.trim())); }
      body.append(el('div', { class: 'field' }, el('label', {}, it.label), ctl));
    });
  });
}
function buildSubs(body) {
  body.append(el('div', { class: 'bar-btns' }, el('button', { class: 'btn', onclick: addSub }, L('افزودن', 'Add')), el('button', { class: 'btn ghost', onclick: () => task(async () => { const n = await A('update-subs'); await refreshDb(); render(); openPage('subs'); return L(`${n} سرور بروز شد`, `${n} servers updated`); }) }, L('بروزرسانی همه', 'Update all'))));
  if (!db.subs.length) body.append(el('p', { class: 'dim', style: 'padding:14px 18px' }, L('اشتراکی ثبت نشده.', 'No subscriptions.')));
  db.subs.forEach((s) => {
    const sw = el('input', { type: 'checkbox' }); sw.checked = s.enabled !== false; sw.addEventListener('change', async () => { await A('toggle-sub', s.id); await refreshDb(); });
    body.append(el('div', { class: 'card' }, el('div', { class: 'grow' }, el('b', {}, s.title || s.name), el('small', {}, s.url), el('small', {}, `${db.servers.filter((n) => n.sub === s.id).length} ${L('سرور', 'servers')}` + (s.total >= 0 ? ` · ${fmtBytes(s.used)} / ${fmtBytes(s.total)} · ${fmtDate(s.expire)}` : ''))),
      el('label', { class: 'sw' }, sw, el('i')),
      Object.assign(ibtn('refresh'), { onclick: () => task(async () => { const n = await A('update-sub', s.id); await refreshDb(); render(); openPage('subs'); return L(`${n} سرور بروز شد`, `${n} servers updated`); }) }),
      Object.assign(ibtn('edit'), { onclick: async () => { const v = await ask(L('نام اشتراک', 'Subscription name'), [{ label: L('نام', 'Name'), value: s.title || s.name }]); if (v) { await A('rename-sub', s.id, v[0]); await refreshDb(); render(); openPage('subs'); } } }),
      Object.assign(ibtn('del'), { onclick: async () => { if (await confirmBox(L('این اشتراک و سرورهاش حذف بشه؟', 'Delete this subscription and its servers?'))) { await A('remove-sub', s.id); await refreshDb(); render(); openPage('subs'); } } })));
  });
}
async function buildAbout(body) {
  body.append(el('div', { style: 'text-align:center;padding:24px' }, el('img', { src: '../assets/logo.png', style: 'width:96px' }), el('h2', { style: 'margin-top:8px' }, 'AmiricNG')));
  const info = el('pre', { style: 'height:auto;min-height:60px' }, '...'); body.append(info);
  body.append(el('div', { class: 'bar-btns' }, el('button', { class: 'btn', onclick: () => task(async () => { toast(L('در حال دانلود...', 'Downloading...')); await A('update-cores'); return L('هسته‌ها بروز شدن', 'Cores updated'); }) }, L('بروزرسانی هسته‌ها', 'Update cores')),
    el('button', { class: 'btn', onclick: checkUpdateNow }, L('بررسی آپدیت برنامه', 'Check for app update')),
    el('button', { class: 'btn ghost', onclick: () => A('open', 'https://github.com/amiricng1/AmiricNG') }, 'GitHub')));
  const v = await A('versions'); info.textContent = `App: v${v.app}\nXray: ${v.xray || '—'}\nsing-box: ${v.singbox || '—'}\n\nAmiricNG — GPL-3.0\nXray-core (MPL-2.0), sing-box (GPL-3.0+)\nTwemoji flags — CC-BY 4.0`;
}
function openPage(kind) {
  page = kind; $('#page').hidden = false; document.documentElement.dir = isFa() ? 'rtl' : 'ltr';
  $('#ptitle').textContent = { settings: L('تنظیمات', 'Settings'), subs: L('اشتراک‌ها', 'Subscriptions'), logs: L('لاگ', 'Logs'), about: L('درباره', 'About') }[kind];
  const body = $('#pbody'); body.innerHTML = '';
  if (kind === 'settings') buildSettings(body);
  else if (kind === 'subs') buildSubs(body);
  else if (kind === 'logs') {
    body.append(el('div', { class: 'bar-btns' }, el('button', { class: 'btn ghost', onclick: () => A('copy', logs.join('\n')).then(() => toast(L('کپی شد', 'Copied'))) }, L('کپی', 'Copy')), el('button', { class: 'btn ghost', onclick: () => { logs.length = 0; $('#logpre').textContent = ''; } }, L('پاک‌کردن', 'Clear'))));
    const pre = el('pre', { id: 'logpre' }, logs.join('\n')); body.append(pre); pre.scrollTop = pre.scrollHeight;
  } else buildAbout(body);
}
$('#b-back').addEventListener('click', async () => {
  $('#page').hidden = true; document.documentElement.dir = 'ltr'; const was = page; page = null;
  if (was === 'settings' && dirty) { dirty = false; await refreshDb(); render(); if (db.state !== 'off') task(() => A('connect')); }
  else { await refreshDb(); render(); }
});

// ---------- live data ----------
async function refreshExit() { for (let i = 0; i < 3 && db.state === 'on'; i++) { try { const r = await A('exit-info'); if (r && r.ip) { exit = r; renderHeader(); return; } } catch (e) { /* retry */ } await new Promise((r) => setTimeout(r, 2000)); } }
async function refreshLive() { if (db.state !== 'on') return; try { live = await A('live-delay'); } catch (e) { live = -1; } renderStats(); }

window.api.on('state', async (d) => {
  const was = db.state; db.state = d.state; db.engine = d.engine || ''; db.mode = d.mode || ''; note = d.note || '';
  if (d.state === 'on' && was !== 'on') { since = Date.now(); renderHeader(); refreshExit(); refreshLive(); }
  if (d.state !== 'on') { exit = { ip: '', cc: '' }; live = -1; speed = { down: 0, up: 0 }; }
  renderHeader(); if (d.error) toast(d.error, true);
});
window.api.on('traffic', (d) => { speed = { down: d.down || 0, up: d.up || 0 }; renderStats(); });
let rq = 0;
const scheduleList = () => { if (!rq) rq = requestAnimationFrame(() => { rq = 0; renderList(); renderStats(); }); };   // many results per second -> one redraw per frame
window.api.on('ping-result', ({ id, ms }) => { pings[id] = ms; scheduleList(); });
window.api.on('delay-result', ({ id, ms }) => { delays[id] = ms; scheduleList(); });
window.api.on('log', (l) => { logs.push(l); if (logs.length > 900) logs.splice(0, 150); const p = $('#logpre'); if (p && page === 'logs') { const stick = p.scrollTop + p.clientHeight >= p.scrollHeight - 30; p.textContent += l + '\n'; if (stick) p.scrollTop = p.scrollHeight; } });

function render() { renderHeader(); renderList(); renderDrawer(); }
// update notice: checked at start and every 10 minutes until one is shown (GitHub may only be reachable once the VPN is up)
let updShown = false;
let updPct = null;
window.api.on('update-progress', (p) => { if (updPct) updPct(p); });
function showUpdate(u) {
  $('#dt').textContent = L('نسخه‌ی جدید ' + u.version, 'New version ' + u.version);
  const f = $('#df'); f.innerHTML = '';
  const msg = el('pre', {}, L(`نسخه‌ی شما ${u.current} است و نسخه‌ی ${u.version} منتشر شده. دانلود و نصب بشه؟`, `You have ${u.current}; ${u.version} is available. Download and install it?`));
  f.append(msg);
  $('#d-ok').textContent = L('دانلود', 'Download'); $('#d-no').textContent = L('لغو', 'Cancel'); $('#d-no').hidden = false; $('#dlg').hidden = false;
  let busy = false;
  const done = () => { $('#dlg').hidden = true; $('#d-ok').onclick = $('#d-no').onclick = null; $('#d-ok').disabled = false; updPct = null; };
  updPct = (p) => { msg.textContent = L(`در حال دانلود... ${p}٪`, `Downloading... ${p}%`); };
  $('#d-ok').onclick = async () => {
    busy = true; $('#d-ok').disabled = true; updPct(0);
    try {
      const r = await A('install-update', u);
      if (r !== 'cancelled') toast(r === 'installing' ? L('نصب‌کننده باز می‌شه و برنامه بسته می‌شه.', 'The installer is opening and the app will close.') : r === 'saved' ? L('فایل جدید توی Downloads ذخیره شد.', 'The new file was saved to Downloads.') : '');
    } catch (e) { toast(L('دانلود نشد؛ صفحه‌ی دانلود باز شد.', 'Download failed; opening the download page.'), true); A('open', u.url); }
    done();
  };
  $('#d-no').onclick = () => { if (busy) A('cancel-update'); else done(); };
}
// About page > Check for update: says clearly if you are up to date or why the check failed
async function checkUpdateNow() {
  try {
    const u = await A('check-update');
    if (u.newer) { updShown = true; showUpdate(u); }
    else toast(L(`نسخه‌ی شما به‌روزه (${u.current}).`, `You are up to date (${u.current}).`));
  } catch (e) { toast(L('بررسی ممکن نشد: ', 'Could not check: ') + e.message + L(' (ریپازیتوری باید public باشه)', ' (the repo must be public)'), true); }
}
async function checkUpdate() {
  if (updShown) return;
  try { const u = await A('check-update'); if (u && u.newer) { updShown = true; showUpdate(u); } } catch (e) { /* offline, or the repo is private */ }
}
(async () => {
  await refreshDb(); render();
  if (db.settings.autoPing === true && db.servers.length) runDelay(db.servers);
  setTimeout(checkUpdate, 3000); setInterval(checkUpdate, 10 * 60 * 1000);
})();
