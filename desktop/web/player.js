// Calar: sira, karistir/tekrar, otomatik calma, uyku zamanlayicisi, hiz, ekolayzer, istatistik.
import { api, emit, snack, shuffleArr } from './util.js';
import { L, intern, addRecent, addListen, countPlay, changed, quietSave, isDownloaded } from './store.js';

export const LONG = 600; // 10 dk'dan uzun: podcast gibi davran (±15 sn, kaldigin yerden devam)
export const REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;

const audio = new Audio();
audio.preload = 'auto';
audio.preservesPitch = true;
audio.webkitPreservesPitch = true;

export const P = {
  queue: [],        // sarki nesneleri (auto: otomatik eklendi)
  original: null,   // karistirmadan onceki sira
  index: -1,
  shuffle: false,
  repeat: REPEAT_OFF,
  state: 'idle',    // idle | loading | playing | paused | error
  error: null,
  sleepAt: 0,
  sleepEnd: false,
  fetchingAuto: false,
};

export const current = () => P.queue[P.index] || null;
export const isLong = t => t && t.duration > LONG;
let restorePos = 0; // acilista geri yuklenen konum (sarki henuz yuklenmedi)
const loaded = () => !!audio.getAttribute('src');
export const position = () => (loaded() ? audio.currentTime || 0 : restorePos);
export const length = () => (isFinite(audio.duration) && audio.duration > 0 ? audio.duration : (current()?.duration || 0));
export const buffered = () => {
  const b = audio.buffered;
  const t = audio.currentTime;
  for (let i = 0; i < b.length; i++) if (b.start(i) <= t + 1 && b.end(i) >= t) return b.end(i);
  return 0;
};

function setState(s, err) {
  P.state = s;
  P.error = err || null;
  emit('state');
}

/* ------------------------------------------------------------ yukleme */

let loadToken = 0;
let counted = false, heard = 0, pending = 0, lastResumeSave = 0;

function srcFor(t) {
  const low = L.settings.dataSaver && !isDownloaded(t.id);
  return '/stream?id=' + encodeURIComponent(t.id) + (low ? '&low=1' : '');
}

function load(i, opts = {}) {
  flushListen();
  if (i < 0 || i >= P.queue.length) return;
  P.index = i;
  restorePos = 0;
  const t = P.queue[i];
  intern(t);
  addRecent(t);
  counted = false;
  heard = 0;
  const tok = ++loadToken;
  let startAt = opts.startAt || 0;
  if (!startAt && isLong(t) && L.resume[t.id] > 15000) {
    startAt = L.resume[t.id];
    snack('Kaldığın yerden devam ediyor: ' + fmt(startAt / 1000), 'Baştan başla', () => seek(0));
  }
  setState('loading');
  audio.src = srcFor(t);
  audio.playbackRate = L.settings.speed || 1;
  applyVolume();
  if (startAt) {
    audio.addEventListener('loadedmetadata', () => {
      if (tok === loadToken) audio.currentTime = startAt / 1000;
    }, { once: true });
  }
  if (opts.paused) {
    audio.load();
    audio.addEventListener('loadedmetadata', () => {
      if (tok === loadToken && P.state === 'loading') setState('paused');
    }, { once: true });
  } else {
    ensureGraph();
    audio.play().catch(e => {
      if (tok !== loadToken) return;
      if (e.name === 'AbortError') return;
      if (e.name === 'NotAllowedError') setState('paused');
    });
  }
  saveState();
  emit('track');
  maybeAuto();
}

function fmt(s) {
  s = Math.floor(s);
  const m = Math.floor(s / 60);
  return m + ':' + String(s % 60).padStart(2, '0');
}

/* ------------------------------------------------------------ dis arayuz */

/** Listeyi siraya koy ve i'nci sarkidan basla. */
export function play(list, i = 0) {
  if (!list.length) return;
  P.queue = list.map(t => ({ ...intern(t) }));
  P.original = null;
  if (P.shuffle) {
    const first = P.queue[i];
    const rest = P.queue.filter((_, k) => k !== i);
    P.original = P.queue.slice();
    P.queue = [first, ...shuffleArr(rest)];
    i = 0;
  }
  P.queueVersion = (P.queueVersion || 0) + 1;
  load(i);
  emit('queue');
}

export function playShuffled(list) {
  if (!list.length) return;
  P.shuffle = true;
  play(list, Math.floor(Math.random() * list.length));
}

export function toggle() {
  if (!current()) return;
  if (P.state === 'playing' || P.state === 'loading') pause();
  else resume();
}

export function pause() {
  audio.pause();
  if (P.state !== 'idle') setState('paused');
  saveState();
}

export function resume() {
  if (!current()) return;
  if (P.state === 'error' || !loaded()) {
    load(P.index, { startAt: position() * 1000 });
    return;
  }
  ensureGraph();
  if (audio.ended) audio.currentTime = 0;
  audio.play().catch(() => {});
}

export function next(auto = false) {
  if (!current()) return;
  if (P.index < P.queue.length - 1) load(P.index + 1);
  else if (P.repeat === REPEAT_ALL) load(0);
  else if (L.settings.autoplay) {
    if (!P.fetchingAuto) fetchAuto(true).then(n => { if (n) load(P.index + 1); else if (auto) endOfQueue(); });
    else waitingAuto = true;
  } else if (auto) endOfQueue();
}

let waitingAuto = false;

function endOfQueue() {
  audio.pause();
  audio.currentTime = 0;
  setState('paused');
}

export function prev() {
  if (!current()) return;
  if (position() > 3 || P.index === 0) seek(0);
  else load(P.index - 1);
}

export function jump(i) {
  if (i === P.index) {
    toggle();
    return;
  }
  load(i);
}

export function seek(sec) {
  if (!current()) return;
  if (!loaded()) {
    restorePos = Math.max(0, sec);
    emit('time');
    return;
  }
  const l = length();
  audio.currentTime = Math.max(0, l ? Math.min(sec, l - 0.5) : sec);
  emit('time');
}

export const skipBy = s => seek(position() + s);

export function setShuffle(on) {
  P.shuffle = on;
  const cur = current();
  if (on && P.queue.length > 1) {
    P.original = P.queue.slice();
    const rest = P.queue.filter((_, k) => k !== P.index);
    P.queue = [cur, ...shuffleArr(rest)];
    P.index = 0;
  } else if (!on && P.original) {
    const extra = P.queue.filter(t => !P.original.includes(t));
    P.queue = [...P.original, ...extra];
    P.index = Math.max(0, P.queue.indexOf(cur));
    P.original = null;
  }
  saveState();
  emit('queue');
  emit('state');
}

export function cycleRepeat() {
  P.repeat = (P.repeat + 1) % 3;
  emit('state');
  saveState();
}

export function playNext(t) {
  const c = { ...intern(t) };
  if (!current()) {
    play([c], 0);
    return;
  }
  P.queue.splice(P.index + 1, 0, c);
  if (P.original) P.original.push(c);
  emit('queue');
  saveState();
  snack('Sıradaki olarak çalacak');
}

export function enqueue(t) {
  const c = { ...intern(t) };
  if (!current()) {
    play([c], 0);
    return;
  }
  // otomatik eklenenlerin onune koy
  let at = P.queue.length;
  while (at > P.index + 1 && P.queue[at - 1].auto) at--;
  P.queue.splice(at, 0, c);
  if (P.original) P.original.push(c);
  emit('queue');
  saveState();
  snack('Sıraya eklendi');
}

export function removeAt(i) {
  if (i === P.index || i < 0 || i >= P.queue.length) return;
  const [t] = P.queue.splice(i, 1);
  if (P.original) P.original = P.original.filter(x => x !== t);
  if (i < P.index) P.index--;
  emit('queue');
  saveState();
}

export function move(from, to) {
  if (from === to || from < 0 || to < 0 || from >= P.queue.length || to >= P.queue.length) return;
  const cur = current();
  const [t] = P.queue.splice(from, 1);
  t.auto = false;
  P.queue.splice(to, 0, t);
  P.index = P.queue.indexOf(cur);
  emit('queue');
  saveState();
}

export function clearUpcoming() {
  P.queue.splice(P.index + 1);
  P.original = null;
  emit('queue');
  saveState();
}

export function stop() {
  flushListen();
  audio.pause();
  audio.removeAttribute('src');
  audio.load();
  P.queue = [];
  P.index = -1;
  setState('idle');
  saveState();
  emit('track');
  emit('queue');
}

/** Radyo: bu sarki + benzerleri. */
export async function startRadio(t) {
  snack('Radyo hazırlanıyor…');
  try {
    const j = await api('related', { id: t.id });
    const rel = j.tracks.filter(x => x.id !== t.id).slice(0, 25).map(x => ({ ...x, auto: true }));
    P.shuffle = false;
    play([t, ...rel], 0);
    snack(`“${t.title}” radyosu çalıyor`);
  } catch (e) {
    snack('Radyo başlatılamadı: ' + e.message);
  }
}

/* ------------------------------------------------------------ otomatik calma */

function maybeAuto() {
  if (L.settings.autoplay && P.repeat === REPEAT_OFF && P.index >= P.queue.length - 2) fetchAuto(false);
}

/** Sira bitmek uzereyken benzer sarkilari ekler; eklenen sayisini dondurur. */
export async function fetchAuto() {
  const seed = P.queue[P.queue.length - 1];
  if (!seed || P.fetchingAuto) return 0;
  P.fetchingAuto = true;
  emit('queue');
  let added = 0;
  try {
    const j = await api('related', { id: seed.id });
    const have = new Set(P.queue.map(t => t.id));
    const recentSet = new Set(L.recent.slice(0, 15));
    let picks = j.tracks.filter(t => !have.has(t.id) && !recentSet.has(t.id) && !(t.duration > 1200));
    if (picks.length < 3) picks = j.tracks.filter(t => !have.has(t.id));
    for (const t of picks.slice(0, 6)) {
      P.queue.push({ ...intern(t), auto: true });
      added++;
    }
  } catch (e) { /* internet yok */ }
  P.fetchingAuto = false;
  emit('queue');
  saveState();
  if (waitingAuto) {
    waitingAuto = false;
    if (added) load(P.index + 1);
  }
  return added;
}

/* ------------------------------------------------------------ hiz, ses, uyku */

export const SPEEDS = [0.5, 0.75, 0.9, 1, 1.1, 1.25, 1.5, 1.75, 2];
export const speedLabel = s => (s === 1 ? 'Normal' : String(s).replace('.', ',') + 'x');

export function setSpeed(s) {
  L.settings.speed = s;
  audio.playbackRate = s;
  changed('settings');
}

export function setVolume(v) {
  L.settings.volume = Math.max(0, Math.min(1, v));
  L.settings.muted = false;
  applyVolume();
  quietSave();
  emit('volume');
}

export function toggleMute() {
  L.settings.muted = !L.settings.muted;
  applyVolume();
  quietSave();
  emit('volume');
}

let fade = 1;
function applyVolume() {
  const v = L.settings.muted ? 0 : L.settings.volume;
  audio.volume = Math.max(0, Math.min(1, v * v * fade)); // kulaga dogal gelen egri
}

/** min: dakika (0: kapat, -1: bu sarki bitince). */
export function setSleep(min) {
  P.sleepEnd = min === -1;
  P.sleepAt = min > 0 ? Date.now() + min * 60000 : 0;
  fade = 1;
  applyVolume();
  emit('sleep');
  if (min > 0) snack(`Uyku zamanlayıcısı: ${min} dakika`);
  else if (min === -1) snack('Bu şarkı bitince duracak');
  else snack('Uyku zamanlayıcısı kapatıldı');
}

export const sleepLeft = () => (P.sleepAt ? Math.max(0, P.sleepAt - Date.now()) : 0);

/* ------------------------------------------------------------ ekolayzer (Web Audio) */

export const EQ_FREQS = [60, 230, 910, 3600, 14000];
export const EQ_LABELS = ['60 Hz', '230 Hz', '910 Hz', '3,6 kHz', '14 kHz'];
export const EQ_PRESETS = {
  'Normal': [0, 0, 0, 0, 0],
  'Pop': [-1, 2, 4, 2, -1],
  'Rock': [4, 2, -2, 2, 4],
  'Caz': [3, 1, -1, 2, 3],
  'Klasik': [4, 2, -1, 2, 3],
  'Dans': [5, 1, 0, 2, 3],
  'Hip-hop': [5, 3, 0, 1, 2],
  'Akustik': [3, 1, 1, 2, 2],
  'Vokal': [-2, 0, 3, 3, 0],
  'Podcast': [-3, 0, 3, 3, -1],
};

let ctx = null, filters = [], bassNode = null;

function ensureGraph() {
  if (!L.settings.eqOn && !ctx) return;
  try {
    if (!ctx) {
      ctx = new (window.AudioContext || window.webkitAudioContext)();
      const src = ctx.createMediaElementSource(audio);
      bassNode = ctx.createBiquadFilter();
      bassNode.type = 'lowshelf';
      bassNode.frequency.value = 90;
      let node = src;
      node.connect(bassNode);
      node = bassNode;
      filters = EQ_FREQS.map((f, i) => {
        const b = ctx.createBiquadFilter();
        b.type = i === 0 ? 'lowshelf' : i === EQ_FREQS.length - 1 ? 'highshelf' : 'peaking';
        b.frequency.value = f;
        b.Q.value = 0.9;
        node.connect(b);
        node = b;
        return b;
      });
      node.connect(ctx.destination);
    }
    if (ctx.state === 'suspended') ctx.resume();
    applyEq();
  } catch (e) {
    console.warn('ekolayzer yok', e);
  }
}

export function applyEq() {
  const s = L.settings;
  if (!ctx) {
    if (s.eqOn && current()) ensureGraph();
    return;
  }
  filters.forEach((f, i) => { f.gain.value = s.eqOn ? (s.eqBands[i] || 0) : 0; });
  if (bassNode) bassNode.gain.value = s.eqOn ? (s.bass || 0) * 0.12 : 0; // 0..100 -> 0..12 dB
}

/* ------------------------------------------------------------ olaylar */

audio.addEventListener('playing', () => setState('playing'));
audio.addEventListener('waiting', () => { if (!audio.paused) setState('loading'); });
audio.addEventListener('pause', () => { if (P.state === 'playing') setState('paused'); });
let lastT = -1;
audio.addEventListener('timeupdate', () => {
  // WebKit sarmadan sonra her zaman 'playing' gondermiyor: zaman ilerliyorsa caliyordur
  if (P.state === 'loading' && !audio.paused && lastT >= 0 && audio.currentTime > lastT) setState('playing');
  lastT = audio.currentTime;
  emit('time');
});
audio.addEventListener('seeking', () => { lastT = -1; });
audio.addEventListener('canplay', () => { if (P.state === 'loading' && !audio.paused && audio.readyState >= 3) setState('playing'); });
audio.addEventListener('durationchange', () => emit('time'));
audio.addEventListener('progress', () => emit('time'));
audio.addEventListener('ended', () => {
  const t = current();
  if (t) delete L.resume[t.id];
  if (P.sleepEnd) {
    P.sleepEnd = false;
    emit('sleep');
    endOfQueue();
    snack('Uyku zamanlayıcısı: durduruldu');
    return;
  }
  if (P.repeat === REPEAT_ONE) {
    audio.currentTime = 0;
    audio.play();
    return;
  }
  next(true);
});
audio.addEventListener('error', () => {
  if (!audio.src || !current()) return;
  const tok = loadToken;
  const t = current();
  const msg = 'Bu şarkı çalınamadı';
  setState('error', msg);
  // Bir kez daha dene (baglanti kopmus olabilir), olmazsa sonrakine gec
  if (!t._retried) {
    t._retried = true;
    const at = position() * 1000;
    setTimeout(() => { if (tok === loadToken) load(P.index, { startAt: at }); }, 1200);
  } else {
    snack(msg + ': ' + t.title);
    if (P.index < P.queue.length - 1) setTimeout(() => { if (tok === loadToken) next(true); }, 1500);
  }
});

/* Her saniye: istatistik, uzun parcada konum, uyku, sonrakini hazirla */
let prepared = null;
setInterval(() => {
  const t = current();
  if (P.sleepAt) {
    const left = P.sleepAt - Date.now();
    if (left <= 0) {
      P.sleepAt = 0;
      fade = 1;
      pause();
      applyVolume();
      emit('sleep');
      snack('Uyku zamanlayıcısı: durduruldu');
    } else if (left < 12000) {
      fade = left / 12000;
      applyVolume();
    }
    emit('sleep');
  }
  if (!t || P.state !== 'playing') return;
  heard++;
  pending++;
  if (heard % 5 === 0) saveState();
  if (pending >= 10) flushListen();
  if (!counted && (heard >= 30 || (length() > 0 && heard >= length() / 2))) {
    counted = true;
    countPlay(t.id);
  }
  if (isLong(t) && Date.now() - lastResumeSave > 5000) {
    lastResumeSave = Date.now();
    L.resume[t.id] = Math.floor(position() * 1000);
    saveState();
  }
  const left = length() - position();
  if (left < 25 && left > 0) {
    const n = P.queue[P.index + 1];
    if (n && prepared !== n.id) {
      prepared = n.id;
      api('prepare', { id: n.id, low: L.settings.dataSaver ? '1' : '0' }).catch(() => {});
    }
    maybeAuto();
  }
}, 1000);

function flushListen() {
  const t = current();
  if (t && pending > 0) addListen(t.id, pending);
  pending = 0;
}

/* ------------------------------------------------------------ durum kaydi */

let stateTimer = null;
export function saveState() {
  clearTimeout(stateTimer);
  stateTimer = setTimeout(saveStateNow, 400);
}

export function saveStateNow() {
  clearTimeout(stateTimer);
  {
    if (!current()) L.player = null;
    else {
      L.player = {
        ids: P.queue.map(t => t.id), auto: P.queue.map(t => (t.auto ? 1 : 0)), index: P.index,
        pos: Math.floor(position() * 1000), shuffle: P.shuffle, repeat: P.repeat,
      };
      P.queue.forEach(intern);
    }
    quietSave();
  }
}

/** Uygulama acilinca son sirayi duraklatilmis olarak geri getir. */
export function restore() {
  const s = L.player;
  if (!s || !s.ids || !s.ids.length) return;
  P.queue = s.ids.map((id, i) => L.tracks[id] && { ...L.tracks[id], auto: !!(s.auto && s.auto[i]) }).filter(Boolean);
  if (!P.queue.length) return;
  P.shuffle = !!s.shuffle;
  P.repeat = s.repeat || 0;
  const i = Math.min(Math.max(0, s.index), P.queue.length - 1);
  P.index = i;
  P.state = 'paused';
  restorePos = (s.pos || 0) / 1000;
  emit('track');
  emit('queue');
  emit('state');
  emit('time');
}

export function onSettingsChanged() {
  applyVolume();
  applyEq();
}

window.__audio = audio; // testler icin
