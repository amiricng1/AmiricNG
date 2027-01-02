'use strict';
const ACCENTS = { blue: ['#2F7BFF', '#38D5FF', 0], violet: ['#7C5CFF', '#C56BFF', 37], emerald: ['#10B981', '#5EEAD4', -58], amber: ['#F08C00', '#FFD43B', 177], rose: ['#E8457C', '#FF8A80', 122] };
function setAccent(k) {
  const [a, b, h] = ACCENTS[k] || ACCENTS.blue; const r = document.documentElement.style;
  r.setProperty('--accent', a); r.setProperty('--accent2', b); r.setProperty('--hue', h + 'deg');
  try { localStorage.setItem('accent', k); } catch (e) { /* ignore */ }
}
function go(tab) {
  document.body.dataset.tab = tab; $('#page').hidden = true; page = null; document.documentElement.dir = 'ltr';
  if (tab === 'tools' || tab === 'settings') {
    openPage(tab === 'tools' ? 'logs' : 'settings');
    if (tab === 'tools') toolsPage(); else accentRow();
  } else refreshDb().then(() => { render(); if (dirty) { dirty = false; if (db.state !== 'off') task(() => A('connect')); } });
  document.querySelectorAll('#nav button').forEach((x) => x.classList.toggle('on', x.dataset.t === tab));
}
function toolsPage() {
  $('#ptitle').textContent = L('ابزارها', 'Tools'); const body = $('#pbody'); body.innerHTML = '';
  const grid = el('div', { class: 'tools' }); body.append(grid);
  [['star', L('اشتراک‌ها', 'Subscriptions'), () => openPage('subs')], ['share', L('اشتراک VPN', 'Share VPN'), shareDialog],
    ['list', L('گزارش‌ها', 'Logs'), () => openPage('logs')], ['info', L('درباره', 'About'), () => openPage('about')]]
    .forEach(([k, t, f]) => grid.append(el('button', { class: 'tool', onclick: f }, el('span', { html: svg(k) }), t)));
}
function accentRow() {
  $('#pbody').prepend(el('div', { class: 'accents' }, Object.entries(ACCENTS).map(([k, v]) => el('button', { title: k, style: `background:linear-gradient(135deg,${v[0]},${v[1]})`, onclick: () => setAccent(k) }))));
}
const nav = el('nav', { id: 'nav' }, [['home', 'place', 'خانه', 'Home'], ['configs', 'list', 'کانفیگ‌ها', 'Configs'], ['tools', 'build', 'ابزارها', 'Tools'], ['settings', 'gear', 'تنظیمات', 'Settings']]
  .map(([t, k, fa, en]) => el('button', { 'data-t': t, onclick: () => go(t) }, el('span', { html: svg(k) }), el('small', {}, (navigator.language || '').startsWith('fa') ? fa : en))));
document.body.append(nav);
$('#b-back').addEventListener('click', (e) => { e.stopImmediatePropagation(); go(document.body.dataset.tab); }, true);
let saved = 'blue'; try { saved = localStorage.getItem('accent') || 'blue'; } catch (e) { /* ignore */ }
setAccent(saved); document.body.dataset.tab = 'home'; nav.firstChild.classList.add('on');
