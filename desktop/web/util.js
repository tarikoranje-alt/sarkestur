// Kucuk yardimcilar: DOM, simgeler, ag, menuler, pencereler, bildirim seridi.
import { ICONS } from './icons.js';

// Telefonda olmayan birkac masaustu simgesi (Material)
const EXTRA = {
  home: ['24 24', [['M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z']]],
  volume: ['24 24', [['M3,9v6h4l5,5V4L7,9H3zM16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02zM14,3.23v2.06c2.89,0.86 5,3.54 5,6.71s-2.11,5.85 -5,6.71v2.06c4.01,-0.91 7,-4.49 7,-8.77s-2.99,-7.86 -7,-8.77z']]],
  volume_low: ['24 24', [['M7,9v6h4l5,5V4l-5,5H7zM18.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02z']]],
  volume_off: ['24 24', [['M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v2.21l2.45,2.45c0.03,-0.2 0.05,-0.41 0.05,-0.63zM19,12c0,0.94 -0.2,1.82 -0.54,2.64l1.51,1.51C20.63,14.91 21,13.5 21,12c0,-4.28 -2.99,-7.86 -7,-8.77v2.06c2.89,0.86 5,3.54 5,6.71zM4.27,3L3,4.27 7.73,9H3v6h4l5,5v-6.73l4.25,4.25c-0.67,0.52 -1.42,0.93 -2.25,1.18v2.06c1.38,-0.31 2.63,-0.95 3.69,-1.81L19.73,21 21,19.73l-9,-9L4.27,3zM12,4L9.91,6.09 12,8.18V4z']]],
  folder: ['24 24', [['M10,4H4c-1.1,0 -1.99,0.9 -1.99,2L2,18c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8l-2,-2z']]],
  open: ['24 24', [['M19,19H5V5h7V3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2v7zM14,3v2h3.59l-9.83,9.83 1.41,1.41L19,6.41V10h2V3h-7z']]],
  drag: ['24 24', [['M11,18c0,1.1 -0.9,2 -2,2s-2,-0.9 -2,-2 0.9,-2 2,-2 2,0.9 2,2zM9,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM9,4c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM15,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM15,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM15,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z']]],
  keyboard: ['24 24', [['M20,5H4c-1.1,0 -1.99,0.9 -1.99,2L2,17c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM11,8h2v2h-2V8zM11,11h2v2h-2v-2zM8,8h2v2H8V8zM8,11h2v2H8v-2zM7,13H5v-2h2v2zM7,10H5V8h2v2zM16,17H8v-2h8v2zM16,13h-2v-2h2v2zM16,10h-2V8h2v2zM19,13h-2v-2h2v2zM19,10h-2V8h2v2z']]],
  link: ['24 24', [['M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7c-1.71,0 -3.1,-1.39 -3.1,-3.1zM8,13h8v-2H8v2zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5z']]],
  fullscreen_exit: ['24 24', [['M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6 -6,-6 1.41,-1.41z']]],
};

export function icon(name, size = 22, cls = '') {
  const d = ICONS[name] || EXTRA[name];
  if (!d) return document.createTextNode('');
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 ' + d[0]);
  svg.setAttribute('width', size);
  svg.setAttribute('height', size);
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('class', 'ic ' + cls);
  for (const p of d[1]) {
    const path = document.createElementNS(ns, 'path');
    path.setAttribute('d', p[0]);
    path.setAttribute('fill', 'currentColor');
    svg.appendChild(path);
  }
  return svg;
}

/** h('div.row#x', {onclick}, ...cocuklar) */
export function h(tag, attrs, ...kids) {
  let cls = [];
  let id = null;
  tag = tag.replace(/([.#])([\w-]+)/g, (_, k, v) => {
    if (k === '.') cls.push(v); else id = v;
    return '';
  }) || 'div';
  const el = document.createElement(tag);
  if (cls.length) el.className = cls.join(' ');
  if (id) el.id = id;
  if (attrs && (attrs.constructor !== Object)) {
    kids.unshift(attrs);
    attrs = null;
  }
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v == null || v === false) continue;
      if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
      else if (k === 'class') el.className += (el.className ? ' ' : '') + v;
      else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
      else if (k === 'html') el.innerHTML = v;
      else if (k in el && k !== 'list' && typeof v !== 'string') el[k] = v;
      else el.setAttribute(k, v === true ? '' : v);
    }
  }
  append(el, kids);
  return el;
}

function append(el, kids) {
  for (const k of kids) {
    if (k == null || k === false) continue;
    if (Array.isArray(k)) append(el, k);
    else el.appendChild(k instanceof Node ? k : document.createTextNode(String(k)));
  }
}

export function btn(name, title, onclick, cls = '', size = 22) {
  const b = h('button.ib' + (cls ? '.' + cls.split(' ').join('.') : ''), { title, 'aria-label': title, onclick }, icon(name, size));
  return b;
}

export function pill(label, onclick, opts = {}) {
  return h('button.pill' + (opts.filled ? '.filled' : '') + (opts.cls ? '.' + opts.cls : ''), { onclick },
    opts.icon ? icon(opts.icon, 20) : null, label ? h('span', label) : null);
}

export const $ = (s, r = document) => r.querySelector(s);
export const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));

/* ------------------------------------------------------------ resimler */

export function img(url) {
  if (!url) return '';
  if (url.startsWith('data:') || url.startsWith('/')) return url;
  return '/img?u=' + encodeURIComponent(url);
}

export const thumb = id => img('https://i.ytimg.com/vi/' + id + '/mqdefault.jpg');
export const bigThumb = id => img('https://i.ytimg.com/vi/' + id + '/hq720.jpg');

/** Kucuk resim kutusu: yuklenemezse yer tutucu nota kalir. */
export function art(src, cls = 'art', fallback) {
  const box = h('div.' + cls.split(' ').join('.'));
  box.appendChild(icon('note', 22, 'ph'));
  if (src) {
    const im = h('img', { alt: '', loading: 'lazy', decoding: 'async', draggable: 'false' });
    im.onload = () => box.classList.add('loaded');
    im.onerror = () => {
      if (fallback && im.dataset.fb !== '1') {
        im.dataset.fb = '1';
        im.src = fallback;
      } else im.remove();
    };
    im.src = src;
    box.appendChild(im);
  }
  return box;
}

/* ------------------------------------------------------------ bicimler */

export function dur(s) {
  if (s == null || s < 0 || isNaN(s)) return '';
  s = Math.floor(s);
  const hh = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), sec = s % 60;
  return hh > 0 ? `${hh}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}` : `${m}:${String(sec).padStart(2, '0')}`;
}

export function longDur(s) {
  const m = Math.round(s / 60);
  if (m < 60) return m + ' dk';
  const hh = Math.floor(m / 60), r = m % 60;
  return hh + ' sa' + (r ? ' ' + r + ' dk' : '');
}

export function subs(n) {
  if (n == null || n < 0) return '';
  if (n >= 1e9) return (n / 1e9).toFixed(1).replace('.0', '').replace('.', ',') + ' Mr abone';
  if (n >= 1e6) return (n / 1e6).toFixed(1).replace('.0', '').replace('.', ',') + ' Mn abone';
  if (n >= 1e3) return Math.round(n / 1e3) + ' B abone';
  return n + ' abone';
}

export function count(n, word = 'şarkı') {
  return n + ' ' + word;
}

/* ------------------------------------------------------------ ag */

export async function api(name, params = {}, opts = {}) {
  const qs = new URLSearchParams(params).toString();
  const r = await fetch('/api/' + name + (qs ? '?' + qs : ''), opts);
  let j;
  try {
    j = await r.json();
  } catch (e) {
    throw new Error('Sunucu yanıt vermedi');
  }
  if (!r.ok || j.error) throw new Error(j.error || ('HTTP ' + r.status));
  return j;
}

export function post(name, body, params = {}) {
  return api(name, params, { method: 'POST', body: JSON.stringify(body), headers: { 'Content-Type': 'application/json' } });
}

/* ------------------------------------------------------------ olaylar */

const bus = new EventTarget();
export const on = (n, f) => bus.addEventListener(n, e => f(e.detail));
export const emit = (n, d) => bus.dispatchEvent(new CustomEvent(n, { detail: d }));

/* ------------------------------------------------------------ bildirim seridi */

let snackTimer;
export function snack(text, action, onAction, ms = 4000) {
  const s = $('#snack');
  s.replaceChildren(h('span', text));
  if (action) s.appendChild(h('button', { onclick: () => { hide(); onAction(); } }, action));
  s.classList.add('show');
  clearTimeout(snackTimer);
  const hide = () => s.classList.remove('show');
  snackTimer = setTimeout(hide, ms);
}

/* ------------------------------------------------------------ menuler */

let openMenu = null;
export function closeMenu() {
  if (openMenu) {
    openMenu.remove();
    openMenu = null;
  }
}

/** items: [{label, icon, run, danger}] ya da '-' (ayirici). at: {x,y} ya da bir oge. */
export function menu(items, at) {
  closeMenu();
  const m = h('div.menu', { role: 'menu' });
  for (const it of items) {
    if (!it) continue;
    if (it === '-') {
      m.appendChild(h('div.sep'));
      continue;
    }
    m.appendChild(h('button.mi' + (it.danger ? '.danger' : ''), {
      role: 'menuitem',
      onclick: e => {
        e.stopPropagation();
        closeMenu();
        it.run();
      },
    }, it.icon ? icon(it.icon, 20) : h('span.noic'), h('span', it.label)));
  }
  document.body.appendChild(m);
  openMenu = m;
  let x, y;
  if (at instanceof Element) {
    const r = at.getBoundingClientRect();
    x = r.right - m.offsetWidth;
    y = r.bottom + 4;
    if (y + m.offsetHeight > innerHeight - 8) y = r.top - m.offsetHeight - 4;
  } else {
    x = at.x;
    y = at.y;
    if (y + m.offsetHeight > innerHeight - 8) y = at.y - m.offsetHeight;
  }
  x = Math.max(8, Math.min(x, innerWidth - m.offsetWidth - 8));
  y = Math.max(8, Math.min(y, innerHeight - m.offsetHeight - 8));
  m.style.left = x + 'px';
  m.style.top = y + 'px';
  const first = m.querySelector('button');
  if (first) first.focus({ preventScroll: true });
}

document.addEventListener('mousedown', e => {
  if (openMenu && !openMenu.contains(e.target)) closeMenu();
}, true);
window.addEventListener('blur', closeMenu);
window.addEventListener('resize', closeMenu);

/* ------------------------------------------------------------ pencereler */

let dialogs = [];
export function dialog(title, body, opts = {}) {
  const close = () => {
    wrap.classList.remove('show');
    dialogs = dialogs.filter(d => d !== close);
    setTimeout(() => wrap.remove(), 160);
    if (opts.onclose) opts.onclose();
  };
  const card = h('div.dialog' + (opts.wide ? '.wide' : ''), { role: 'dialog', 'aria-label': title },
    h('div.dhead', h('h2', title), btn('close', 'Kapat', close, 'small')),
    body);
  const wrap = h('div.scrim', { onmousedown: e => { if (e.target === wrap) close(); } }, card);
  document.body.appendChild(wrap);
  setTimeout(() => wrap.classList.add('show'), 10);
  dialogs.push(close);
  const f = card.querySelector('input.field, button.filled');
  if (f) setTimeout(() => f.focus(), 30);
  return close;
}

export function closeTopDialog() {
  if (openMenu) {
    closeMenu();
    return true;
  }
  if (dialogs.length) {
    dialogs[dialogs.length - 1]();
    return true;
  }
  return false;
}

export function confirmBox(title, text, okLabel, run) {
  const close = dialog(title, h('div',
    h('p.dtext', text),
    h('div.dactions',
      pill('Vazgeç', () => close()),
      pill(okLabel, () => { close(); run(); }, { filled: true, cls: 'danger' }))));
}

/** Acik / kapali dugmesi */
export function toggle(on, onchange) {
  const t = h('button.switch' + (on ? '.on' : ''), { role: 'switch', 'aria-checked': String(on) }, h('span'));
  t.onclick = e => {
    e.stopPropagation();
    on = !on;
    t.classList.toggle('on', on);
    t.setAttribute('aria-checked', String(on));
    onchange(on);
  };
  return t;
}

/** Resmi kare kirpip kucultur (liste kapagi icin). */
export function pickImage(cb) {
  const inp = h('input', { type: 'file', accept: 'image/*', style: { display: 'none' } });
  inp.onchange = () => {
    const f = inp.files[0];
    inp.remove();
    if (!f) return;
    const url = URL.createObjectURL(f);
    const im = new Image();
    im.onload = () => {
      const S = 480;
      const c = document.createElement('canvas');
      c.width = c.height = S;
      const side = Math.min(im.width, im.height);
      c.getContext('2d').drawImage(im, (im.width - side) / 2, (im.height - side) / 2, side, side, 0, 0, S, S);
      URL.revokeObjectURL(url);
      cb(c.toDataURL('image/jpeg', 0.86));
    };
    im.onerror = () => snack('Bu resim açılamadı.');
    im.src = url;
  };
  document.body.appendChild(inp);
  inp.click();
}

/** Resmin baskin rengi (oynatici arka plani icin). */
export function dominant(src) {
  return new Promise(res => {
    const im = new Image();
    im.onload = () => {
      try {
        const c = document.createElement('canvas');
        c.width = c.height = 24;
        const g = c.getContext('2d', { willReadFrequently: true });
        g.drawImage(im, 0, 0, 24, 24);
        const d = g.getImageData(0, 0, 24, 24).data;
        let r = 0, gg = 0, b = 0, w = 0;
        for (let i = 0; i < d.length; i += 4) {
          const mx = Math.max(d[i], d[i + 1], d[i + 2]), mn = Math.min(d[i], d[i + 1], d[i + 2]);
          const sat = mx === 0 ? 0 : (mx - mn) / mx;
          const wt = 0.05 + sat * sat * (mx > 30 ? 1 : 0.1);
          r += d[i] * wt; gg += d[i + 1] * wt; b += d[i + 2] * wt; w += wt;
        }
        res([r / w, gg / w, b / w]);
      } catch (e) {
        res(null);
      }
    };
    im.onerror = () => res(null);
    im.src = src;
  });
}

export function copy(text) {
  const done = () => snack('Bağlantı kopyalandı');
  if (navigator.clipboard && window.isSecureContext) {
    navigator.clipboard.writeText(text).then(done, () => fallbackCopy(text, done));
  } else fallbackCopy(text, done);
}

function fallbackCopy(text, done) {
  const t = h('textarea', { style: { position: 'fixed', opacity: '0' } });
  t.value = text;
  document.body.appendChild(t);
  t.select();
  try {
    document.execCommand('copy');
    done();
  } catch (e) {
    snack(text);
  }
  t.remove();
}

export function greeting() {
  const hr = new Date().getHours();
  if (hr < 5) return 'İyi geceler';
  if (hr < 12) return 'Günaydın';
  if (hr < 18) return 'İyi günler';
  return 'İyi akşamlar';
}

export function shuffleArr(a) {
  a = a.slice();
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

export function trTitle(s) {
  return (s || '').toLocaleLowerCase('tr');
}
