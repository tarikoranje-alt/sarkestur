// Ekranlar: ana sayfa, arama, listeler, sanatci, ayarlar, ozet + ortak satirlar/menuler/pencereler.
import { h, icon, btn, pill, art, img, thumb, dur, longDur, subs, api, post, on, emit, snack, menu, dialog,
  confirmBox, toggle, pickImage, copy, greeting, $, $$, trTitle } from './util.js';
import { L, D, intern, track, isSaved, toggleSave, setSaved, createPlaylist, playlist, bySource, addTo,
  removeFrom, deletePlaylist, addHistory, download, deleteDownload, isDownloaded, downloading, changed,
  topTracks, topArtists, totalSeconds, clearListening, flush } from './store.js';
import * as Pl from './player.js';

/* ================================================================ gezinme */

const stack = [{ kind: 'home' }];
let main;

export function initNav(el) {
  main = el;
  render();
}

export const view = () => stack[stack.length - 1];

export function go(kind, arg) {
  const cur = view();
  cur.scroll = main.scrollTop;
  if (cur.kind === kind && JSON.stringify(cur.arg) === JSON.stringify(arg)) return;
  if (kind === 'home') stack.length = 1;
  else stack.push({ kind, arg });
  render();
  main.scrollTop = 0;
  emit('nav');
}

export function back() {
  if (stack.length <= 1) return false;
  stack.pop();
  render();
  main.scrollTop = view().scroll || 0;
  emit('nav');
  return true;
}

export const canBack = () => stack.length > 1;
export const depth = () => stack.length;

function render() {
  const v = view();
  const fn = VIEWS[v.kind] || VIEWS.home;
  main.replaceChildren(fn(v));
  main.dataset.view = v.kind;
  refreshRows();
}

/** Kitaplik degisti: yerel ekranlari yeniden ciz (kaydirmayi koruyarak). */
let reTimer = null;
export function rerender() {
  if (reTimer) return;
  reTimer = setTimeout(() => {
    reTimer = null;
    const k = view().kind;
    if (k === 'home' || k === 'local' || k === 'stats' || k === 'settings') {
      if (document.activeElement && main.contains(document.activeElement) && document.activeElement.tagName === 'INPUT') return;
      const st = main.scrollTop;
      render();
      main.scrollTop = st;
    } else refreshRows();
  });
}

/* ================================================================ sarki satiri */

/**
 * Bir sarki satiri. ctx: {list (calinacak liste), index, extras: [{label,icon,run}], reorder: fn(from,to)}
 */
export function trackRow(t, ctx = {}) {
  t = intern(t);
  const row = h('div.row.track', { 'data-id': t.id, tabindex: '0' });
  const play = () => Pl.play(ctx.list || [t], ctx.index ?? 0);
  const a = art(thumb(t.id), 'art sm');
  a.appendChild(h('div.playov', icon('play', 22)));
  a.appendChild(h('div.eq-bars', h('i'), h('i'), h('i')));
  const meta = [t.artist, dur(t.duration)].filter(Boolean).join(' · ');
  const saveB = btn('bookmark_border', 'Kaydet', e => { e.stopPropagation(); toggleSave(t); }, 'save');
  const dlB = btn('download', 'İndir', e => {
    e.stopPropagation();
    if (isDownloaded(t.id)) menu(downloadedItems(t), dlB);
    else if (downloading(t.id) != null) snack('İndiriliyor…');
    else download(t);
  }, 'dl');
  dlB.appendChild(h('span.ring'));
  const more = btn('more', 'Diğer', e => {
    e.stopPropagation();
    songMenu(t, more, ctx.extras);
  }, 'more');
  if (ctx.reorder) {
    const handle = h('div.handle', { title: 'Sürükleyerek taşı' }, icon('drag', 20));
    row.appendChild(handle);
    dragRow(row, ctx);
  }
  row.append(a,
    h('div.ti', h('div.t1', t.title), h('div.t2', meta)),
    saveB, dlB, more);
  row.onclick = play;
  row.onkeydown = e => {
    if (e.key === 'Enter') play();
  };
  row.oncontextmenu = e => {
    e.preventDefault();
    songMenu(t, { x: e.clientX, y: e.clientY }, ctx.extras);
  };
  updateRow(row);
  return row;
}

function dragRow(row, ctx) {
  row.draggable = true;
  row.addEventListener('dragstart', e => {
    row.classList.add('dragging');
    e.dataTransfer.effectAllowed = 'move';
    e.dataTransfer.setData('text/plain', String(ctx.index));
  });
  row.addEventListener('dragend', () => {
    row.classList.remove('dragging');
    $$('.drop-above,.drop-below').forEach(x => x.classList.remove('drop-above', 'drop-below'));
  });
  row.addEventListener('dragover', e => {
    e.preventDefault();
    const r = row.getBoundingClientRect();
    const below = e.clientY > r.top + r.height / 2;
    row.classList.toggle('drop-below', below);
    row.classList.toggle('drop-above', !below);
  });
  row.addEventListener('dragleave', () => row.classList.remove('drop-above', 'drop-below'));
  row.addEventListener('drop', e => {
    e.preventDefault();
    const from = parseInt(e.dataTransfer.getData('text/plain'), 10);
    const r = row.getBoundingClientRect();
    let to = ctx.index + (e.clientY > r.top + r.height / 2 ? 1 : 0);
    if (from < to) to--;
    row.classList.remove('drop-above', 'drop-below');
    if (!isNaN(from) && from !== to) ctx.reorder(from, to);
  });
}

/** Kaydet / indir / calan durumunu tum satirlarda guncelle. */
export function refreshRows() {
  for (const row of $$('.row.track[data-id], .card[data-id]')) updateRow(row);
}

function updateRow(row) {
  const id = row.dataset.id;
  const cur = Pl.current();
  const playing = cur && cur.id === id;
  row.classList.toggle('playing', !!playing);
  row.classList.toggle('active', !!playing && Pl.P.state === 'playing');
  const sb = row.querySelector('.ib.save');
  if (sb) {
    const s = isSaved(id);
    if (sb.dataset.s !== String(s)) {
      sb.dataset.s = String(s);
      sb.replaceChild(icon(s ? 'bookmark' : 'bookmark_border', 22), sb.querySelector('svg'));
      sb.title = s ? 'Kaydedildi' : 'Kaydet';
      sb.classList.toggle('on', s);
    }
  }
  const db = row.querySelector('.ib.dl');
  if (db) {
    const done = isDownloaded(id);
    const p = downloading(id);
    const st = done ? 'done' : p != null ? 'run' : 'no';
    if (db.dataset.s !== st) {
      db.dataset.s = st;
      db.replaceChild(icon(done ? 'download_done' : 'download', 22), db.querySelector('svg'));
      db.title = done ? 'İndirildi' : p != null ? 'İndiriliyor' : 'İndir';
      db.classList.toggle('on', done);
      db.classList.toggle('running', p != null);
    }
    if (p != null) db.style.setProperty('--p', p);
  }
}

function downloadedItems(t) {
  return [
    { label: 'Klasörde göster', icon: 'folder', run: () => api('reveal', { id: t.id }) },
    { label: 'İndirileni sil', icon: 'delete', danger: true, run: () => deleteDownload(t) },
  ];
}

/** Her sarkinin ⋮ menusu (sag tik da ayni). */
export function songMenu(t, at, extras = []) {
  const items = [...(extras || [])];
  if (items.length) items.push('-');
  items.push(
    { label: 'Sıradaki olarak çal', icon: 'play_next', run: () => Pl.playNext(t) },
    { label: 'Sıraya ekle', icon: 'queue_music', run: () => Pl.enqueue(t) },
    { label: 'Listeye ekle', icon: 'playlist_add', run: () => addToPlaylistDialog(t) },
    { label: isSaved(t.id) ? 'Kaydedilenlerden çıkar' : 'Kaydet', icon: isSaved(t.id) ? 'bookmark' : 'bookmark_border', run: () => toggleSave(t) },
    '-',
    { label: 'Radyoyu başlat', icon: 'radio', run: () => Pl.startRadio(t) },
    { label: 'Sanatçıya git', icon: 'person', run: () => goArtist(t) },
    { label: 'Bağlantıyı kopyala', icon: 'share', run: () => copy('https://www.youtube.com/watch?v=' + t.id) },
    { label: "YouTube'da aç", icon: 'open', run: () => api('open', { url: 'https://www.youtube.com/watch?v=' + t.id }) },
  );
  if (isDownloaded(t.id)) items.push('-', ...downloadedItems(t));
  else if (downloading(t.id) == null) items.push({ label: 'İndir', icon: 'download', run: () => download(t) });
  menu(items, at);
}

export async function goArtist(t) {
  if (t.artistUrl) {
    go('artist', { url: t.artistUrl, name: t.artist });
    return;
  }
  // eski kayitlarda kanal adresi yok: kanal aramasi ile bul
  snack('Sanatçı aranıyor…');
  try {
    const j = await api('search', { q: t.artist, filter: 'channels' });
    const a = j.entries.find(e => e.artist);
    if (!a) throw new Error('bulunamadı');
    go('artist', { url: a.artist.url, name: a.artist.name });
  } catch (e) {
    snack('Sanatçı bulunamadı');
  }
}

/* ================================================================ ortak parcalar */

function section(title, action, ...kids) {
  return h('section.sec', h('div.sechead', h('h2', title), action || null), ...kids);
}

function card(t, list, i, sub) {
  t = intern(t);
  const a = art(thumb(t.id), 'art card-art');
  a.appendChild(h('button.fab', { title: 'Çal', onclick: e => { e.stopPropagation(); Pl.play(list, i); } }, icon('play', 26)));
  const c = h('div.card', { 'data-id': t.id, tabindex: '0', title: t.title },
    a, h('div.c1', t.title), h('div.c2', sub ?? t.artist));
  c.onclick = () => Pl.play(list, i);
  c.onkeydown = e => { if (e.key === 'Enter') Pl.play(list, i); };
  c.oncontextmenu = e => {
    e.preventDefault();
    songMenu(t, { x: e.clientX, y: e.clientY });
  };
  return c;
}

function carousel(tracks) {
  const strip = h('div.strip', tracks.map((t, i) => card(t, tracks, i)));
  const wrap = h('div.carousel', strip);
  const left = btn('back', 'Geri', () => strip.scrollBy({ left: -strip.clientWidth * 0.8, behavior: 'smooth' }), 'nav-l small');
  const right = btn('back', 'İleri', () => strip.scrollBy({ left: strip.clientWidth * 0.8, behavior: 'smooth' }), 'nav-r small');
  wrap.append(left, right);
  const upd = () => {
    left.classList.toggle('hide', strip.scrollLeft < 8);
    right.classList.toggle('hide', strip.scrollLeft + strip.clientWidth >= strip.scrollWidth - 8);
  };
  strip.addEventListener('scroll', upd, { passive: true });
  setTimeout(upd, 30);
  strip.addEventListener('wheel', e => {
    if (Math.abs(e.deltaY) > Math.abs(e.deltaX) && strip.scrollWidth > strip.clientWidth && e.shiftKey) {
      strip.scrollLeft += e.deltaY;
      e.preventDefault();
    }
  }, { passive: false });
  return wrap;
}

/** Liste kapagi: ozel resim ya da ilk 4 sarkinin mozaigi. */
export function coverOf(p, cls = 'cover') {
  if (p.cover) return art(p.cover, 'art ' + cls);
  const ids = p.ids.slice(0, 4);
  if (ids.length >= 4) {
    return h('div.' + cls.split(' ').join('.') + '.mosaic', ids.map(id => art(thumb(id), 'art')));
  }
  if (ids.length) return art(thumb(ids[0]), 'art ' + cls);
  const e = h('div.' + cls.split(' ').join('.') + '.empty', icon('queue_music', 40));
  return e;
}

function plCard(p) {
  const tracks = p.ids.map(track).filter(Boolean);
  const label = p.source && p.source.includes('list=OLAK') ? 'Albüm · ' + tracks.length + ' şarkı'
    : p.source && p.source.includes('list=RD') ? 'Mix' : tracks.length + ' şarkı';
  const cv = coverOf(p, 'cover');
  cv.appendChild(h('button.fab', { title: 'Çal', onclick: e => { e.stopPropagation(); if (tracks.length) Pl.play(tracks, 0); else snack('Bu liste boş'); } }, icon('play', 26)));
  const c = h('div.plcard', { tabindex: '0', title: p.name }, cv, h('div.c1', p.name), h('div.c2', label));
  c.onclick = () => go('local', { id: p.id });
  c.onkeydown = e => { if (e.key === 'Enter') go('local', { id: p.id }); };
  c.oncontextmenu = e => {
    e.preventDefault();
    menu(playlistItems(p), { x: e.clientX, y: e.clientY });
  };
  // Sarkiyi listenin uzerine birak: listeye ekle
  c.addEventListener('dragover', e => {
    if (e.dataTransfer.types.includes('application/x-sarki')) {
      e.preventDefault();
      c.classList.add('drop');
    }
  });
  c.addEventListener('dragleave', () => c.classList.remove('drop'));
  c.addEventListener('drop', e => {
    c.classList.remove('drop');
    const id = e.dataTransfer.getData('application/x-sarki');
    if (id && track(id)) {
      e.preventDefault();
      if (addTo(p, track(id))) snack(`“${p.name}” listesine eklendi`);
      else snack('Bu şarkı zaten listede');
    }
  });
  return c;
}

function chips(items, active, onpick) {
  return h('div.chips', items.map(([k, label]) =>
    h('button.chip' + (k === active ? '.on' : ''), { onclick: () => onpick(k) }, label)));
}

function loader(text = 'Yükleniyor…') {
  return h('div.loading', h('div.spinner'), h('span', text));
}

function errorBox(msg, retry) {
  return h('div.errbox', icon('note', 34), h('p', msg), retry ? pill('Tekrar dene', retry, { icon: 'replay' }) : null);
}

/** Sayfanin sonuna gelinince daha fazlasini yukle. */
function moreLoader(fetchMore) {
  // Kaydirma ile kontrol (IntersectionObserver pencere gizliyken/arka planda tetiklenmeyebiliyor)
  const el = h('div.loadmore', loader('Daha fazlası yükleniyor…'));
  let busy = false, done = false;
  const check = async () => {
    if (busy || done || !el.isConnected) return;
    const r = el.getBoundingClientRect();
    if (r.top > main.getBoundingClientRect().bottom + 500) return;
    busy = true;
    try {
      if (await fetchMore()) {
        done = true;
        el.remove();
        main.removeEventListener('scroll', check);
      }
    } catch (e) {
      done = true;
      main.removeEventListener('scroll', check);
      el.replaceChildren(pill('Daha fazla yükle', () => {
        el.replaceChildren(loader());
        done = false;
        main.addEventListener('scroll', check, { passive: true });
        check();
      }));
    }
    busy = false;
    if (!done) setTimeout(check, 50); // sayfa hala kisa ise devam
  };
  main.addEventListener('scroll', check, { passive: true });
  setTimeout(check, 60);
  return el;
}

/* ================================================================ ana sayfa */

function homeView() {
  const root = h('div.page.home');
  const saved = L.saved.map(track).filter(Boolean);
  const recent = L.recent.map(track).filter(Boolean).slice(0, 20);
  if (!saved.length && !L.playlists.length && !recent.length) {
    root.classList.add('empty');
    return root; // ilk ekran: bombos, sadece ustteki arama
  }
  root.appendChild(h('h1.greet', greeting()));
  if (recent.length) root.appendChild(section('Son çalınanlar', null, carousel(recent)));
  root.appendChild(section('Listelerim', pill('Yeni liste', () => newPlaylistDialog(), { icon: 'add' }),
    L.playlists.length ? h('div.grid', L.playlists.map(plCard))
      : h('p.hint', 'Kendi listeni oluştur: adını sen koy, kapağını sen seç.')));

  if (saved.length) {
    const f = L.settings.filter;
    let list = f === 'dl' ? saved.filter(t => isDownloaded(t.id)) : saved;
    const sort = L.settings.sort;
    if (sort === 'az') list = list.slice().sort((a, b) => a.title.localeCompare(b.title, 'tr'));
    else if (sort === 'artist') list = list.slice().sort((a, b) => (a.artist || '').localeCompare(b.artist || '', 'tr') || a.title.localeCompare(b.title, 'tr'));
    const SORTS = { recent: 'Son eklenen', az: 'A–Z', artist: 'Sanatçı' };
    const order = ['recent', 'az', 'artist'];
    const head = h('div.savedhead',
      chips([['all', 'Tümü'], ['dl', 'İndirilenler']], f, k => { L.settings.filter = k; changed('settings'); }),
      h('button.chip.sort', {
        title: 'Sırala', onclick: () => {
          L.settings.sort = order[(order.indexOf(sort) + 1) % order.length];
          changed('settings');
        },
      }, icon('sort', 18), SORTS[sort] || SORTS.recent),
      h('span.grow'),
      list.length ? pill('Çal', () => Pl.play(list, 0), { icon: 'play', filled: true }) : null,
      list.length > 1 ? pill('Karıştır', () => Pl.playShuffled(list), { icon: 'shuffle' }) : null);
    const rows = list.length ? h('div.rows', list.map((t, i) => trackRow(t, { list, index: i })))
      : h('p.hint', 'Henüz indirilen şarkı yok. Bir şarkının ⤓ düğmesine bas.');
    root.appendChild(section('Kaydedilenler', h('span.count', list.length + ' şarkı'), head, rows));
  }
  // satirlar listelerin uzerine suruklenebilsin
  for (const r of $$('.row.track', root)) {
    if (r.draggable) continue;
    r.draggable = true;
    r.addEventListener('dragstart', e => {
      e.dataTransfer.setData('application/x-sarki', r.dataset.id);
      e.dataTransfer.effectAllowed = 'copy';
    });
  }
  return root;
}

/* ================================================================ arama */

const FILTERS = [['all', 'Hepsi'], ['music_songs', 'Şarkılar'], ['videos', 'Videolar'], ['playlists', 'Listeler'],
  ['music_albums', 'Albümler'], ['channels', 'Sanatçılar']];

export function search(q, filter) {
  q = q.trim();
  if (!q) return;
  addHistory(q);
  const v = view();
  if (v.kind === 'search') {
    v.scroll = 0;
    stack.pop();
  }
  go('search', { q, filter: filter || (v.kind === 'search' ? v.arg.filter : 'all') });
}

function searchView(v) {
  const { q, filter } = v.arg;
  const root = h('div.page.search');
  root.appendChild(h('div.searchhead',
    h('h1', `“${q}”`),
    chips(FILTERS, filter, k => {
      stack.pop();
      go('search', { q, filter: k });
    })));
  const body = h('div.results');
  root.appendChild(body);
  const fill = data => {
    body.replaceChildren();
    const tracks = [];
    const addEntries = (entries, before = null) => {
      for (const e of entries) {
        let el = null;
        if (e.track) {
          tracks.push(intern(e.track));
          el = trackRow(e.track, { list: tracks, index: tracks.length - 1 });
        } else if (e.playlist) el = remoteRow(e.playlist);
        else if (e.artist) el = artistRow(e.artist);
        if (el) body.insertBefore(el, before);
      }
    };
    if (!data.entries.length) {
      body.appendChild(h('div.errbox', icon('search', 34), h('p', 'Sonuç bulunamadı. Başka bir şey dene.')));
      return;
    }
    addEntries(data.entries);
    let token = data.more;
    if (token) {
      body.appendChild(moreLoader(async () => {
        const j = await api('more', { token });
        addEntries(j.entries, body.querySelector('.loadmore'));
        token = j.more;
        refreshRows();
        return !token;
      }));
    }
    refreshRows();
  };
  if (v.data) fill(v.data);
  else {
    body.appendChild(loader('Aranıyor…'));
    api('search', { q, filter }).then(j => {
      if (j.link === 'p') {
        stack.pop();
        go('remote', { url: j.url, title: '' });
        return;
      }
      v.data = j;
      if (view() === v) fill(j);
    }, e => {
      if (view() === v) body.replaceChildren(errorBox(e.message, () => { stack.pop(); go('search', v.arg); }));
    });
  }
  return root;
}

function remoteRow(p) {
  const album = p.url.includes('list=OLAK');
  const mix = p.url.includes('list=RD');
  const meta = [album ? 'Albüm' : mix ? 'Mix' : 'Liste', p.uploader, !mix && p.count >= 0 ? p.count + ' şarkı' : ''].filter(Boolean).join(' · ');
  const r = h('div.row.list', { tabindex: '0' },
    art(img(p.thumb), 'art sm'),
    h('div.ti', h('div.t1', p.title), h('div.t2', meta)),
    icon('back', 20, 'chev'));
  r.onclick = () => go('remote', { url: p.url, title: p.title, thumb: p.thumb, uploader: p.uploader });
  r.onkeydown = e => { if (e.key === 'Enter') r.onclick(); };
  return r;
}

function artistRow(a) {
  const r = h('div.row.artist', { tabindex: '0' },
    art(img(a.avatar), 'art sm round'),
    h('div.ti', h('div.t1', (a.name || '').replace(/\s*-\s*Topic$/, '')), h('div.t2', ['Sanatçı', subs(a.subscribers)].filter(Boolean).join(' · '))),
    icon('back', 20, 'chev'));
  r.onclick = () => go('artist', { url: a.url, name: a.name, avatar: a.avatar });
  r.onkeydown = e => { if (e.key === 'Enter') r.onclick(); };
  return r;
}

/* ================================================================ YouTube listesi */

function remoteView(v) {
  const a = v.arg;
  const root = h('div.page.listpage');
  const head = h('div.lhead');
  const rows = h('div.rows');
  root.append(head, rows);
  const fill = d => {
    const tracks = d.tracks.map(intern);
    const album = a.url.includes('list=OLAK');
    const saved = bySource(a.url);
    head.replaceChildren(
      art(img(d.thumb || a.thumb), 'art cover big'),
      h('div.lmeta',
        h('div.kind', album ? 'ALBÜM' : 'YOUTUBE LİSTESİ'),
        h('h1', d.title || a.title),
        h('div.sub', [d.uploader, tracks.length + (d.more ? '+' : '') + ' şarkı'].filter(Boolean).join(' · ')),
        h('div.actions',
          pill('Çal', () => tracks.length && Pl.play(tracks, 0), { icon: 'play', filled: true }),
          pill('Karıştır', () => tracks.length && Pl.playShuffled(tracks), { icon: 'shuffle' }),
          saved ? pill('Listelerimde', () => go('local', { id: saved.id }), { icon: 'check' })
            : pill('Listelerime kaydet', () => saveYtList(a.url, d.title || a.title), { icon: 'bookmark_border' }))));
    rows.replaceChildren(...tracks.map((t, i) => trackRow(t, { list: tracks, index: i })));
    if (d.more) {
      let token = d.more;
      rows.appendChild(moreLoader(async () => {
        const j = await api('more', { token });
        const ml = rows.querySelector('.loadmore');
        for (const t of j.tracks) {
          tracks.push(intern(t));
          rows.insertBefore(trackRow(t, { list: tracks, index: tracks.length - 1 }), ml);
        }
        d.tracks = tracks;
        token = j.more;
        d.more = token;
        refreshRows();
        return !token;
      }));
    }
    refreshRows();
  };
  if (v.data) fill(v.data);
  else {
    head.appendChild(loader());
    api('playlist', { url: a.url }).then(d => {
      v.data = d;
      if (view() === v) fill(d);
    }, e => { if (view() === v) head.replaceChildren(errorBox(e.message, () => { stack.pop(); go('remote', a); })); });
  }
  return root;
}

export async function saveYtList(url, title) {
  const ex = bySource(url);
  if (ex) {
    go('local', { id: ex.id });
    return;
  }
  snack('Liste kaydediliyor…', null, null, 20000);
  try {
    const d = await api('playlist', { url, all: '1' });
    const p = createPlaylist(d.title || title || 'YouTube listesi', null, url);
    for (const t of d.tracks) {
      intern(t);
      p.ids.push(t.id);
    }
    changed();
    snack(`“${p.name}” listelerine kaydedildi (${p.ids.length} şarkı)`, 'Aç', () => go('local', { id: p.id }));
    if (view().kind === 'remote') rerenderRemote();
  } catch (e) {
    snack('Liste kaydedilemedi: ' + e.message);
  }
}

function rerenderRemote() {
  const st = main.scrollTop;
  render();
  main.scrollTop = st;
}

/* ================================================================ kendi listem */

function playlistItems(p) {
  const tracks = p.ids.map(track).filter(Boolean);
  return [
    { label: 'Çal', icon: 'play', run: () => tracks.length && Pl.play(tracks, 0) },
    { label: 'Karıştırarak çal', icon: 'shuffle', run: () => tracks.length && Pl.playShuffled(tracks) },
    { label: 'Hepsini sıraya ekle', icon: 'queue_music', run: () => tracks.forEach(t => Pl.enqueue(t)) },
    '-',
    { label: 'Düzenle', icon: 'edit', run: () => editPlaylistDialog(p) },
    { label: 'Hepsini indir', icon: 'download', run: () => downloadAll(tracks) },
    p.source ? { label: "YouTube'dan güncelle", icon: 'replay', run: () => updateFromYt(p) } : null,
    '-',
    { label: 'Listeyi sil', icon: 'delete', danger: true, run: () => confirmBox('Liste silinsin mi?', `“${p.name}” listesi silinecek. Şarkılar kaydedilenlerde kalır.`, 'Sil', () => { if (view().kind === 'local') back(); deletePlaylist(p); }) },
  ];
}

function downloadAll(tracks) {
  const todo = tracks.filter(t => !isDownloaded(t.id) && downloading(t.id) == null);
  if (!todo.length) {
    snack('Hepsi zaten indirildi');
    return;
  }
  todo.forEach((t, i) => setTimeout(() => download(t), i * 150));
  snack(todo.length + ' şarkı indiriliyor…');
}

async function updateFromYt(p) {
  snack('Liste güncelleniyor…', null, null, 20000);
  try {
    const d = await api('playlist', { url: p.source, all: '1' });
    let n = 0;
    for (const t of d.tracks) {
      intern(t);
      if (!p.ids.includes(t.id)) {
        p.ids.push(t.id);
        n++;
      }
    }
    changed();
    snack(n ? n + ' yeni şarkı eklendi' : 'Liste zaten güncel');
  } catch (e) {
    snack('Güncellenemedi: ' + e.message);
  }
}

function localView(v) {
  const p = playlist(v.arg.id);
  const root = h('div.page.listpage');
  if (!p) {
    root.appendChild(errorBox('Bu liste artık yok.'));
    return root;
  }
  const tracks = p.ids.map(track).filter(Boolean);
  const total = tracks.reduce((s, t) => s + Math.max(0, t.duration || 0), 0);
  const cv = coverOf(p, 'cover big');
  cv.classList.add('editable');
  cv.title = 'Kapağı değiştir';
  cv.appendChild(h('div.coveredit', icon('image', 28), h('span', 'Kapağı değiştir')));
  cv.onclick = () => pickImage(url => {
    p.cover = url;
    changed();
  });
  const title = h('h1.editable', { title: 'Yeniden adlandır', onclick: () => editPlaylistDialog(p) }, p.name);
  const more = btn('more', 'Diğer', () => menu(playlistItems(p), more));
  root.appendChild(h('div.lhead', cv,
    h('div.lmeta',
      h('div.kind', p.source ? (p.source.includes('list=OLAK') ? 'ALBÜM' : 'KAYDEDİLEN LİSTE') : 'LİSTE'),
      title,
      h('div.sub', [tracks.length + ' şarkı', total ? longDur(total) : ''].filter(Boolean).join(' · ')),
      h('div.actions',
        pill('Çal', () => tracks.length && Pl.play(tracks, 0), { icon: 'play', filled: true }),
        pill('Karıştır', () => tracks.length && Pl.playShuffled(tracks), { icon: 'shuffle' }),
        pill('Hepsini indir', () => downloadAll(tracks), { icon: 'download' }),
        more))));
  if (!tracks.length) {
    root.appendChild(h('div.errbox', icon('playlist_add', 34),
      h('p', 'Bu liste boş. Bir şarkının ⋮ menüsünden “Listeye ekle”yi seç ya da şarkıyı ana sayfadaki listenin üstüne sürükle.'),
      pill('Şarkı ara', () => emit('focus-search'), { icon: 'search' })));
    return root;
  }
  const reorder = (from, to) => {
    const [x] = p.ids.splice(from, 1);
    p.ids.splice(to, 0, x);
    changed();
  };
  root.appendChild(h('div.rows', tracks.map((t, i) => trackRow(t, {
    list: tracks, index: i, reorder,
    extras: [{ label: 'Listeden çıkar', icon: 'close', run: () => removeFrom(p, t.id) }],
  }))));
  return root;
}

/* ================================================================ sanatci */

function artistView(v) {
  const a = v.arg;
  const root = h('div.page.listpage.artistpage');
  const head = h('div.lhead');
  const rows = h('div.rows');
  root.append(head, rows);
  const fill = d => {
    const tracks = d.tracks.map(intern);
    head.replaceChildren(
      art(img(d.avatar || a.avatar), 'art cover big round'),
      h('div.lmeta',
        h('div.kind', 'SANATÇI'),
        h('h1', d.name || a.name),
        h('div.sub', subs(d.subscribers)),
        h('div.actions',
          pill('Çal', () => tracks.length && Pl.play(tracks, 0), { icon: 'play', filled: true }),
          pill('Karıştır', () => tracks.length && Pl.playShuffled(tracks), { icon: 'shuffle' }),
          pill('Radyo', () => tracks.length && Pl.startRadio(tracks[0]), { icon: 'radio' }))));
    rows.replaceChildren(h('h2.subhead', 'Şarkılar ve videolar'), ...tracks.map((t, i) => trackRow(t, { list: tracks, index: i })));
    if (!tracks.length) rows.appendChild(h('p.hint', 'Bu kanalda şarkı bulunamadı.'));
    if (d.more) {
      let token = d.more;
      rows.appendChild(moreLoader(async () => {
        const j = await api('more', { token });
        const ml = rows.querySelector('.loadmore');
        for (const t of j.tracks) {
          tracks.push(intern(t));
          rows.insertBefore(trackRow(t, { list: tracks, index: tracks.length - 1 }), ml);
        }
        d.tracks = tracks;
        token = j.more;
        d.more = token;
        refreshRows();
        return !token;
      }));
    }
    refreshRows();
  };
  if (v.data) fill(v.data);
  else {
    head.append(art(img(a.avatar), 'art cover big round'), h('div.lmeta', h('div.kind', 'SANATÇI'), h('h1', a.name || ''), loader()));
    api('artist', { url: a.url }).then(d => {
      v.data = d;
      if (view() === v) fill(d);
    }, e => { if (view() === v) rows.replaceChildren(errorBox(e.message, () => { stack.pop(); go('artist', a); })); });
  }
  return root;
}

/* ================================================================ ayarlar */

function setRow(ic, title, sub, right, onclick) {
  return h('div.setrow' + (onclick ? '.click' : ''), { onclick },
    h('div.seticon', icon(ic, 22)), h('div.ti', h('div.t1', title), sub ? h('div.t2', sub) : null), right || null);
}

function settingsView() {
  const s = L.settings;
  const root = h('div.page.settings', h('h1', 'Ayarlar'));
  root.append(
    h('h2.subhead', 'Oynatma'),
    h('div.setgroup',
      setRow('radio', 'Otomatik çalma', 'Sıra bitince benzer şarkılarla devam et', toggle(s.autoplay, on => { s.autoplay = on; changed('settings'); })),
      setRow('download', 'Veri tasarrufu', 'Daha düşük ses kalitesi (indirilenler etkilenmez)', toggle(s.dataSaver, on => { s.dataSaver = on; changed('settings'); })),
      setRow('equalizer', 'Ekolayzer', s.eqOn ? s.eqPreset : 'Kapalı', icon('back', 20, 'chev'), () => eqDialog()),
      setRow('speed', 'Çalma hızı', Pl.speedLabel(s.speed || 1), icon('back', 20, 'chev'), () => speedDialog()),
      setRow('timer', 'Uyku zamanlayıcısı', Pl.P.sleepAt ? 'Açık' : Pl.P.sleepEnd ? 'Şarkı bitince' : 'Kapalı', icon('back', 20, 'chev'), () => sleepDialog())),
    h('h2.subhead', 'Görünüm'),
    h('div.setgroup',
      setRow('moon', 'Karanlık mod', null, toggle(document.documentElement.dataset.theme === 'dark', on => emit('theme', on)))),
    h('h2.subhead', 'İndirilenler'),
    h('div.setgroup',
      setRow('folder', 'İndirme klasörü', D.folder || '…', pill('Aç', () => api('reveal', {}), { icon: 'open' })),
      setRow('download_done', 'İndirilen şarkılar', Object.keys(D.done).length + ' şarkı')),
    h('h2.subhead', 'Geçmiş'),
    h('div.setgroup',
      setRow('stats', 'Dinleme özetin', 'En çok dinlediklerin ve toplam süre', icon('back', 20, 'chev'), () => go('stats')),
      setRow('history', 'Arama geçmişini temizle', L.history.length + ' arama', null, () => {
        L.history = [];
        changed();
        snack('Arama geçmişi temizlendi');
      }),
      setRow('delete', 'Dinleme geçmişini temizle', 'Son çalınanlar, öneriler ve özet sıfırlanır', null, () =>
        confirmBox('Dinleme geçmişi silinsin mi?', 'Son çalınanlar ve dinleme özetin sıfırlanacak. Kaydettiklerin ve listelerin kalır.', 'Temizle', () => {
          clearListening();
          snack('Dinleme geçmişi temizlendi');
        }))),
    h('h2.subhead', 'Kısayollar'),
    h('div.setgroup', setRow('keyboard', 'Klavye kısayolları', 'Boşluk: çal/duraklat · ← →: sar · Ctrl+F: ara', icon('back', 20, 'chev'), () => shortcutsDialog())),
    h('p.about', 'Şarkestur 1.2 · bilgisayar sürümü', h('br'), 'Sesler YouTube\'dan, şarkı sözleri LRCLIB\'den gelir.'));
  return root;
}

/* ================================================================ dinleme ozeti */

function statsView() {
  const root = h('div.page.stats', h('h1', 'Dinleme özetin'));
  const secs = totalSeconds();
  const since = new Date(L.since || Date.now()).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', year: 'numeric' });
  const top = topTracks(10);
  const arts = topArtists(8);
  const songs = Object.keys(L.seconds).length;
  if (!secs) {
    root.appendChild(h('div.errbox', icon('stats', 34), h('p', 'Henüz bir şey dinlemedin. Dinledikçe burada en sevdiklerin görünecek.')));
    return root;
  }
  root.append(
    h('p.since', since + ' tarihinden beri'),
    h('div.statcards',
      h('div.statcard.yel', h('div.big', Math.round(secs / 60).toLocaleString('tr-TR')), h('div.lbl', 'dakika dinledin')),
      h('div.statcard.vio', h('div.big', String(songs)), h('div.lbl', 'farklı şarkı')),
      arts[0] ? h('div.statcard.cor', { onclick: () => arts[0].url && go('artist', { url: arts[0].url, name: arts[0].name }) },
        h('div.big.name', arts[0].name), h('div.lbl', 'en çok dinlediğin sanatçı')) : null));
  if (top.length) {
    root.append(h('h2.subhead', 'En çok dinlediğin şarkılar'),
      h('div.rows', top.map((t, i) => {
        const r = trackRow(t, { list: top, index: i });
        r.insertBefore(h('div.rank', String(i + 1)), r.firstChild);
        r.querySelector('.t2').textContent = [t.artist, (L.plays[t.id] ? L.plays[t.id] + ' kez · ' : '') + longDur(L.seconds[t.id] || 0)].filter(Boolean).join(' · ');
        return r;
      })));
  }
  if (arts.length) {
    root.append(h('h2.subhead', 'En çok dinlediğin sanatçılar'),
      h('div.artistgrid', arts.map(a => h('div.acard', {
        tabindex: '0',
        onclick: () => (a.url ? go('artist', { url: a.url, name: a.name }) : goArtist({ artist: a.name })),
      }, art(thumb(a.id), 'art round'), h('div.c1', a.name), h('div.c2', longDur(a.secs))))));
  }
  return root;
}

const VIEWS = { home: homeView, search: searchView, remote: remoteView, local: localView, artist: artistView, settings: settingsView, stats: statsView };

/* ================================================================ pencereler */

export function newPlaylistDialog(withTrack) {
  let cover = null;
  const name = h('input.field', { placeholder: 'Liste adı', maxlength: '60' });
  const cv = h('button.coverpick', { title: 'Kapak seç' }, icon('image', 30), h('span', 'Kapak seç'));
  cv.onclick = () => pickImage(url => {
    cover = url;
    cv.replaceChildren(h('img', { src: url, alt: '' }));
  });
  const create = () => {
    const n = name.value.trim();
    if (!n) {
      name.focus();
      name.classList.add('shake');
      setTimeout(() => name.classList.remove('shake'), 400);
      return;
    }
    const p = createPlaylist(n, cover);
    close();
    if (withTrack) {
      addTo(p, withTrack);
      snack(`“${n}” oluşturuldu ve şarkı eklendi`);
    } else snack(`“${n}” oluşturuldu`, 'Aç', () => go('local', { id: p.id }));
  };
  name.onkeydown = e => { if (e.key === 'Enter') create(); };
  const close = dialog('Yeni liste', h('div.newlist', cv, h('div.nlright', name,
    h('div.dactions', pill('Vazgeç', () => close()), pill('Oluştur', create, { filled: true })))));
}

export function editPlaylistDialog(p) {
  let cover = p.cover;
  const name = h('input.field', { value: p.name, maxlength: '60' });
  const cv = h('button.coverpick', { title: 'Kapak seç' });
  const showCover = () => cv.replaceChildren(cover ? h('img', { src: cover, alt: '' }) : h('span.cp', icon('image', 30), h('span', 'Kapak seç')));
  showCover();
  cv.onclick = () => pickImage(url => { cover = url; showCover(); });
  const save = () => {
    const n = name.value.trim();
    if (!n) return;
    p.name = n;
    p.cover = cover;
    changed();
    close();
  };
  name.onkeydown = e => { if (e.key === 'Enter') save(); };
  const close = dialog('Listeyi düzenle', h('div.newlist', cv, h('div.nlright', name,
    cover ? h('button.linkbtn', { onclick: () => { cover = null; showCover(); } }, 'Kapağı kaldır') : null,
    h('div.dactions', pill('Vazgeç', () => close()), pill('Kaydet', save, { filled: true })))));
  setTimeout(() => name.select(), 40);
}

export function addToPlaylistDialog(t) {
  t = intern(t);
  const list = h('div.picklist');
  const close = dialog('Listeye ekle', h('div', list));
  list.appendChild(h('button.pickrow.new', { onclick: () => { close(); newPlaylistDialog(t); } },
    h('div.cover.sm.empty', icon('add', 26)), h('div.ti', h('div.t1', 'Yeni liste'))));
  for (const p of L.playlists) {
    const has = p.ids.includes(t.id);
    list.appendChild(h('button.pickrow', {
      onclick: () => {
        close();
        if (has) {
          snack('Bu şarkı zaten “' + p.name + '” listesinde');
          return;
        }
        addTo(p, t);
        snack(`“${p.name}” listesine eklendi`, 'Aç', () => go('local', { id: p.id }));
      },
    }, coverOf(p, 'cover sm'), h('div.ti', h('div.t1', p.name), h('div.t2', p.ids.length + ' şarkı')),
    has ? icon('check', 22, 'acc') : null));
  }
}

export function sleepDialog() {
  const opts = [[5, '5 dakika'], [10, '10 dakika'], [15, '15 dakika'], [30, '30 dakika'], [45, '45 dakika'], [60, '1 saat'], [90, '1,5 saat'], [-1, 'Bu şarkı bitince']];
  const active = Pl.P.sleepAt || Pl.P.sleepEnd;
  const left = Pl.sleepLeft();
  const close = dialog('Uyku zamanlayıcısı', h('div.picklist',
    active ? h('p.dtext', Pl.P.sleepEnd ? 'Bu şarkı bitince duracak.' : 'Kalan: ' + dur(left / 1000)) : h('p.dtext', 'Müzik seçtiğin sürenin sonunda yavaşça kısılıp durur.'),
    opts.map(([m, label]) => h('button.pickrow.simple', { onclick: () => { Pl.setSleep(m); close(); } }, h('div.ti', h('div.t1', label)))),
    active ? h('button.pickrow.simple.danger', { onclick: () => { Pl.setSleep(0); close(); } }, h('div.ti', h('div.t1', 'Zamanlayıcıyı kapat'))) : null));
}

export function speedDialog() {
  const cur = L.settings.speed || 1;
  const close = dialog('Çalma hızı', h('div',
    h('p.dtext', 'Podcast\'leri hızlı dinlemek için ideal. Ses tonu değişmez.'),
    h('div.chips.wrap', Pl.SPEEDS.map(s => h('button.chip' + (s === cur ? '.on' : ''), {
      onclick: () => { Pl.setSpeed(s); close(); },
    }, Pl.speedLabel(s))))));
}

export function eqDialog() {
  const s = L.settings;
  const body = h('div.eq');
  const draw = () => {
    const sliders = Pl.EQ_FREQS.map((f, i) => {
      const val = h('span.eqval', fmtDb(s.eqBands[i] || 0));
      const r = h('input.vslider', { type: 'range', min: '-12', max: '12', step: '1', value: String(s.eqBands[i] || 0), disabled: !s.eqOn });
      setFill(r);
      r.oninput = () => {
        s.eqBands[i] = parseInt(r.value, 10);
        s.eqPreset = 'Özel';
        val.textContent = fmtDb(s.eqBands[i]);
        setFill(r);
        Pl.applyEq();
        presetChips.querySelectorAll('.chip').forEach(c => c.classList.toggle('on', c.textContent === 'Özel'));
      };
      r.onchange = () => changed('settings');
      return h('div.band', val, h('div.vwrap', r), h('span.eqlbl', Pl.EQ_LABELS[i]));
    });
    const names = [...Object.keys(Pl.EQ_PRESETS), ...(s.eqPreset === 'Özel' ? ['Özel'] : [])];
    const presetChips = h('div.chips.wrap', names.map(n => h('button.chip' + (n === s.eqPreset ? '.on' : ''), {
      disabled: !s.eqOn,
      onclick: () => {
        if (n === 'Özel') return;
        s.eqPreset = n;
        s.eqBands = Pl.EQ_PRESETS[n].slice();
        Pl.applyEq();
        changed('settings');
        draw();
      },
    }, n)));
    const bass = h('input.slider', { type: 'range', min: '0', max: '100', value: String(s.bass || 0), disabled: !s.eqOn });
    setFill(bass);
    bass.oninput = () => { s.bass = parseInt(bass.value, 10); setFill(bass); Pl.applyEq(); };
    bass.onchange = () => changed('settings');
    body.replaceChildren(
      h('div.eqtop', h('span', 'Ekolayzer'), toggle(s.eqOn, onv => { s.eqOn = onv; Pl.applyEq(); changed('settings'); draw(); })),
      presetChips,
      h('div.bands' + (s.eqOn ? '' : '.off'), sliders),
      h('div.bassrow' + (s.eqOn ? '' : '.off'), h('span', 'Bas güçlendirme'), bass));
  };
  draw();
  dialog('Ekolayzer', body, { wide: true });
}

const fmtDb = v => (v > 0 ? '+' : '') + v + ' dB';

export function setFill(r) {
  const min = parseFloat(r.min || 0), max = parseFloat(r.max || 100);
  r.style.setProperty('--p', ((parseFloat(r.value) - min) / (max - min) * 100) + '%');
}

export function shortcutsDialog() {
  const keys = [
    ['Boşluk', 'Çal / duraklat'], ['← / →', '5 saniye geri / ileri'], ['Ctrl + ← / →', 'Önceki / sonraki şarkı'],
    ['Ctrl + ↑ / ↓', 'Ses aç / kıs'], ['M', 'Sesi kapat / aç'], ['Ctrl + F  ya da  /', 'Ara'],
    ['L', 'Şarkı sözleri'], ['Q', 'Sıradakiler'], ['S', 'Karıştır'], ['R', 'Tekrar'],
    ['Esc', 'Geri / kapat'], ['Alt + ←', 'Geri'],
  ];
  dialog('Klavye kısayolları', h('div.keys', keys.map(([k, d]) => h('div.krow', h('kbd', k), h('span', d)))));
}

on('downloads', refreshRows);
