// Kitaplik: kaydedilenler, listeler, gecmis, istatistik, ayarlar. Diske (sunucu) kaydedilir.
import { api, post, emit, snack } from './util.js';

export const L = {
  tracks: {},      // id -> {id,title,artist,duration,artistUrl}
  saved: [],       // id'ler, en yeni basta (+ kayit zamani savedAt)
  savedAt: {},
  playlists: [],   // {id,name,cover,source,ids,created}
  history: [],     // arama gecmisi
  recent: [],      // son calinanlar (id)
  plays: {},
  seconds: {},
  resume: {},      // uzun parcalar: id -> ms
  since: Date.now(),
  player: null,    // {ids, index, pos}
  settings: {
    dark: null, autoplay: true, dataSaver: false, speed: 1, volume: 0.9, muted: false,
    sort: 'recent', filter: 'all',
    eqOn: false, eqPreset: 'Normal', eqBands: [0, 0, 0, 0, 0], bass: 0,
  },
};

export const D = { done: {}, active: {}, failed: {}, folder: '' }; // indirmeler

export async function loadLibrary() {
  const j = await api('library');
  for (const k of Object.keys(L)) {
    if (j[k] === undefined) continue;
    if (k === 'settings') Object.assign(L.settings, j.settings);
    else L[k] = j[k];
  }
  if (!j.since) L.since = Date.now();
  await refreshDownloads();
}

/* ------------------------------------------------------------ kaydetme */

let saveTimer = null;
export function changed(what = 'lib') {
  emit(what);
  if (what !== 'lib') emit('lib');
  clearTimeout(saveTimer);
  saveTimer = setTimeout(flush, 700);
}

/** Sessiz kaydet (istatistik gibi: ekrani yenilemeye gerek yok). */
export function quietSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(flush, 3000);
}

function snapshot() {
  gc();
  return JSON.stringify(L);
}

export function flush() {
  clearTimeout(saveTimer);
  saveTimer = null;
  return fetch('/api/library', { method: 'PUT', body: snapshot() }).catch(() => {});
}

/** Pencere kapanirken: es zamanli kaydet. */
export function flushSync() {
  try {
    const x = new XMLHttpRequest();
    x.open('PUT', '/api/library', false);
    x.send(snapshot());
  } catch (e) { /* yok say */ }
}

/** Hicbir yerde kullanilmayan sarki bilgilerini at. */
function gc() {
  const keep = new Set([...L.saved, ...L.recent, ...Object.keys(L.plays),
    ...Object.keys(L.resume), ...Object.keys(D.done)]);
  for (const p of L.playlists) p.ids.forEach(i => keep.add(i));
  if (L.player) L.player.ids.forEach(i => keep.add(i));
  for (const id of Object.keys(L.tracks)) if (!keep.has(id)) delete L.tracks[id];
}

/* ------------------------------------------------------------ sarkilar */

export function intern(t) {
  if (!t || !t.id) return t;
  const old = L.tracks[t.id];
  if (old) {
    if (t.title && (!old.title || old.title.length === 0)) old.title = t.title;
    if (t.artist && !old.artist) old.artist = t.artist;
    if (t.duration > 0 && !(old.duration > 0)) old.duration = t.duration;
    if (t.artistUrl && !old.artistUrl) old.artistUrl = t.artistUrl;
    return old;
  }
  const c = { id: t.id, title: t.title || '', artist: t.artist || '', duration: t.duration ?? -1 };
  if (t.artistUrl) c.artistUrl = t.artistUrl;
  L.tracks[t.id] = c;
  return c;
}

export const track = id => L.tracks[id];
export const isSaved = id => L.saved.includes(id);

export function setSaved(t, on, quiet) {
  intern(t);
  const i = L.saved.indexOf(t.id);
  if (on && i < 0) {
    L.saved.unshift(t.id);
    L.savedAt[t.id] = Date.now();
  } else if (!on && i >= 0) {
    L.saved.splice(i, 1);
    delete L.savedAt[t.id];
  } else return;
  changed();
  if (!quiet) {
    if (on) snack('Kaydedilenlere eklendi');
    else snack('Kaydedilenlerden çıkarıldı', 'Geri al', () => setSaved(t, true, true));
  }
}

export function toggleSave(t) {
  setSaved(t, !isSaved(t.id));
}

/* ------------------------------------------------------------ listeler */

export function createPlaylist(name, cover, source) {
  const p = { id: 'l' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6), name, cover: cover || null, source: source || null, ids: [], created: Date.now() };
  L.playlists.unshift(p);
  changed();
  return p;
}

export const playlist = id => L.playlists.find(p => p.id === id);
export const bySource = url => L.playlists.find(p => p.source === url);

export function addTo(p, t) {
  intern(t);
  if (p.ids.includes(t.id)) return false;
  p.ids.push(t.id);
  changed();
  return true;
}

export function removeFrom(p, id) {
  const i = p.ids.indexOf(id);
  if (i < 0) return;
  p.ids.splice(i, 1);
  changed();
  snack('Listeden çıkarıldı', 'Geri al', () => {
    p.ids.splice(i, 0, id);
    changed();
  });
}

export function deletePlaylist(p) {
  const i = L.playlists.indexOf(p);
  if (i < 0) return;
  L.playlists.splice(i, 1);
  changed();
  snack(`“${p.name}” silindi`, 'Geri al', () => {
    L.playlists.splice(i, 0, p);
    changed();
  });
}

/* ------------------------------------------------------------ gecmis ve istatistik */

export function addHistory(q) {
  q = q.trim();
  if (!q) return;
  L.history = [q, ...L.history.filter(x => x.toLocaleLowerCase('tr') !== q.toLocaleLowerCase('tr'))].slice(0, 30);
  quietSave();
}

export function addRecent(t) {
  intern(t);
  L.recent = [t.id, ...L.recent.filter(x => x !== t.id)].slice(0, 40);
  changed('recent');
}

export function addListen(id, secs) {
  L.seconds[id] = (L.seconds[id] || 0) + secs;
  quietSave();
}

export function countPlay(id) {
  L.plays[id] = (L.plays[id] || 0) + 1;
  quietSave();
}

export function totalSeconds() {
  return Object.values(L.seconds).reduce((a, b) => a + b, 0);
}

export function topTracks(n = 10) {
  return Object.keys(L.seconds).filter(id => L.tracks[id])
    .sort((a, b) => (L.plays[b] || 0) - (L.plays[a] || 0) || L.seconds[b] - L.seconds[a]).slice(0, n)
    .map(id => L.tracks[id]);
}

export function topArtists(n = 8) {
  const m = new Map();
  for (const [id, s] of Object.entries(L.seconds)) {
    const t = L.tracks[id];
    if (!t || !t.artist) continue;
    const a = m.get(t.artist) || { name: t.artist, secs: 0, url: t.artistUrl, id };
    a.secs += s;
    if (!a.url && t.artistUrl) a.url = t.artistUrl;
    m.set(t.artist, a);
  }
  return [...m.values()].sort((a, b) => b.secs - a.secs).slice(0, n);
}

export function clearListening() {
  L.recent = [];
  L.plays = {};
  L.seconds = {};
  L.resume = {};
  L.since = Date.now();
  changed();
}

/* ------------------------------------------------------------ indirmeler */

let pollTimer = null;

export async function refreshDownloads() {
  try {
    const j = await api('downloads');
    applyDownloads(j);
  } catch (e) { /* sunucu yok */ }
}

function applyDownloads(j) {
  const before = Object.keys(D.active);
  const failedBefore = Object.keys(D.failed).length;
  Object.assign(D, j);
  for (const id of before) {
    if (!D.active[id] && D.done[id]) {
      const t = L.tracks[id];
      snack('İndirildi' + (t ? ': ' + t.title : ''));
    }
    if (!D.active[id] && D.failed[id]) snack('İndirilemedi: ' + D.failed[id]);
  }
  emit('downloads');
  clearTimeout(pollTimer);
  if (Object.keys(D.active).length) pollTimer = setTimeout(refreshDownloads, 900);
  return failedBefore;
}

export async function download(t) {
  intern(t);
  if (!isSaved(t.id)) setSaved(t, true, true); // indirilen sarki kaydedilir de
  try {
    applyDownloads(await post('download', t));
    snack('İndiriliyor…');
  } catch (e) {
    snack('İndirilemedi: ' + e.message);
  }
}

export async function deleteDownload(t) {
  try {
    applyDownloads(await api('download', { id: t.id }, { method: 'DELETE' }));
    snack('İndirilen dosya silindi');
  } catch (e) {
    snack(e.message);
  }
}

export const isDownloaded = id => !!D.done[id];
export const downloading = id => D.active[id];
