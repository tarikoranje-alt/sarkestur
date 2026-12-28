// Sarkestur masaustu: kabuk (ust cubuk, oynatici cubugu, simdi calıyor, sira paneli), kisayollar.
import { h, icon, btn, pill, art, img, thumb, bigThumb, dur, api, on, emit, snack, menu, closeMenu, closeTopDialog,
  toggle, dominant, copy, $, $$ } from './util.js';
import { L, D, loadLibrary, intern, track, isSaved, toggleSave, changed, addHistory, flush, flushSync, download,
  isDownloaded, downloading, quietSave } from './store.js';
import * as Pl from './player.js';
import { initNav, go, back, canBack, depth, view, rerender, refreshRows, search, songMenu, goArtist, addToPlaylistDialog,
  sleepDialog, speedDialog, eqDialog, shortcutsDialog, setFill, newPlaylistDialog } from './views.js';

const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.sarkestur;
const tell = msg => { try { bridge && bridge.postMessage(JSON.stringify(msg)); } catch (e) { /* */ } };

/* ================================================================ tema */

function applyTheme(dark) {
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  const mb = $('#moon');
  if (mb) mb.replaceChildren(icon(dark ? 'sun' : 'moon', 22));
  if (mb) mb.title = dark ? 'Açık mod' : 'Karanlık mod';
  tell({ type: 'theme', dark });
}

function initialDark() {
  if (L.settings.dark != null) return L.settings.dark;
  return matchMedia('(prefers-color-scheme: dark)').matches;
}

on('theme', dark => {
  L.settings.dark = dark;
  applyTheme(dark);
  changed('settings');
});

/* ================================================================ ust cubuk + arama */

function topbar() {
  const input = h('input#q', {
    type: 'search', placeholder: 'Şarkı, podcast, sanatçı ya da YouTube linki ara', autocomplete: 'off', spellcheck: 'false',
    'aria-label': 'Ara',
  });
  const clear = btn('close', 'Temizle', () => { input.value = ''; input.focus(); suggest(); }, 'small clear');
  const drop = h('div#drop', { role: 'listbox' });
  const box = h('div.searchbox', icon('search', 22, 'sic'), input, clear, drop);
  const backB = btn('back', 'Geri (Alt+←)', () => back(), 'navb');
  const homeB = btn('home', 'Ana sayfa', () => go('home'), 'navb');
  const bar = h('header#top', h('div.navs', backB, homeB), box,
    h('div.tools',
      btn('moon', 'Karanlık mod', () => emit('theme', document.documentElement.dataset.theme !== 'dark'), 'tb'),
      btn('settings', 'Ayarlar', () => go('settings'), 'tb')));
  $('.tools .tb', bar).id = 'moon';

  let sel = -1, items = [], timer = null, lastQ = null;
  const open = () => box.classList.add('open');
  const closeDrop = () => { box.classList.remove('open'); sel = -1; };
  const pick = q => {
    input.value = q;
    closeDrop();
    input.blur();
    search(q);
  };
  const paint = (list, isHistory) => {
    items = list;
    sel = -1;
    drop.replaceChildren();
    if (!list.length) {
      closeDrop();
      return;
    }
    if (isHistory) drop.appendChild(h('div.drophead', h('span', 'Son aramalar'),
      h('button.linkbtn', { onmousedown: e => { e.preventDefault(); L.history = []; quietSave(); suggest(); } }, 'Temizle')));
    list.forEach((q, i) => {
      const row = h('div.dropitem', { role: 'option', onmousedown: e => { e.preventDefault(); pick(q); } },
        icon(isHistory ? 'history' : 'search', 20), h('span', q));
      if (isHistory) {
        row.appendChild(btn('close', 'Geçmişten sil', e => {
          e.preventDefault();
          e.stopPropagation();
          L.history = L.history.filter(x => x !== q);
          quietSave();
          suggest();
        }, 'small'));
      } else {
        row.appendChild(btn('north_west', 'Kutuya yaz', e => {
          e.preventDefault();
          e.stopPropagation();
          input.value = q + ' ';
          suggest();
        }, 'small'));
      }
      row.querySelectorAll('button').forEach(b => b.addEventListener('mousedown', e => e.preventDefault()));
      drop.appendChild(row);
    });
    open();
  };
  const suggest = () => {
    box.classList.toggle('has', !!input.value);
    clearTimeout(timer);
    const q = input.value.trim();
    if (!q) {
      lastQ = null;
      paint(L.history.slice(0, 8), true);
      return;
    }
    if (/^https?:\/\//.test(q)) {
      closeDrop();
      return;
    }
    timer = setTimeout(async () => {
      lastQ = q;
      try {
        const j = await api('suggest', { q });
        if (lastQ === q && document.activeElement === input) paint(j.items.slice(0, 8), false);
      } catch (e) { /* */ }
    }, 160);
  };
  input.addEventListener('input', suggest);
  input.addEventListener('focus', suggest);
  input.addEventListener('blur', () => setTimeout(closeDrop, 120));
  input.addEventListener('keydown', e => {
    const rows = $$('.dropitem', drop);
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      if (!rows.length) return;
      e.preventDefault();
      sel = (sel + (e.key === 'ArrowDown' ? 1 : -1) + rows.length + 1) % (rows.length + 1) - 0;
      if (sel === rows.length) sel = -1;
      rows.forEach((r, i) => r.classList.toggle('sel', i === sel));
      if (sel >= 0) input.value = items[sel];
    } else if (e.key === 'Enter') {
      e.preventDefault();
      if (input.value.trim()) pick(input.value.trim());
    } else if (e.key === 'Escape') {
      e.stopPropagation();
      if (box.classList.contains('open')) closeDrop();
      else input.blur();
    }
  });
  on('focus-search', () => { input.focus(); input.select(); });
  on('nav', () => {
    closeDrop();
    if (document.activeElement === input) input.blur();
    const v = view();
    input.value = v.kind === 'search' ? v.arg.q : '';
    box.classList.toggle('has', !!input.value);
    backB.classList.toggle('hide', !canBack());
    homeB.classList.toggle('hide', depth() < 3);
  });
  return bar;
}

/* ================================================================ oynatici cubugu */

let seeking = false;

function playerBar() {
  const artBox = h('div.bart');
  const title = h('div.btitle', { title: 'Şimdi çalıyor ekranını aç', onclick: () => openNp() });
  const artist = h('div.bartist', { onclick: () => { const t = Pl.current(); if (t) goArtist(t); } });
  const save = btn('bookmark_border', 'Kaydet', () => { const t = Pl.current(); if (t) toggleSave(t); }, 'save');
  const left = h('div.bleft', artBox, h('div.bmeta', title, artist), save);
  artBox.onclick = () => openNp();

  const sideL = btn('shuffle', 'Karıştır (S)', () => sideAction('l'), 'side');
  const prev = btn('prev', 'Önceki (Ctrl+←)', () => Pl.prev(), 'ctl');
  const playB = h('button.playbig', { title: 'Çal / duraklat (Boşluk)', onclick: () => Pl.toggle() }, icon('play', 30));
  const next = btn('next', 'Sonraki (Ctrl+→)', () => Pl.next(), 'ctl');
  const sideR = btn('repeat', 'Tekrar (R)', () => sideAction('r'), 'side');
  const pos = h('span.tpos', '0:00');
  const len = h('span.tlen', '0:00');
  const seek = h('input.slider.seek', { type: 'range', min: '0', max: '1000', value: '0', 'aria-label': 'Konum' });
  seek.addEventListener('pointerdown', () => { seeking = true; });
  seek.addEventListener('input', () => {
    seeking = true;
    setFill(seek);
    pos.textContent = dur(seek.value / 1000 * Pl.length());
  });
  seek.addEventListener('change', () => {
    Pl.seek(seek.value / 1000 * Pl.length());
    seeking = false;
  });
  seek.addEventListener('pointerup', () => setTimeout(() => { seeking = false; }, 50));
  const center = h('div.bcenter',
    h('div.ctls', sideL, prev, playB, next, sideR),
    h('div.timeline', pos, seek, len));

  const lyr = btn('lyrics', 'Şarkı sözleri (L)', () => toggleNp('lyrics'), 'tool');
  const q = btn('queue_music', 'Sıradakiler (Q)', () => toggleQueue(), 'tool');
  const sleep = h('button.ib.tool.sleep', { title: 'Uyku zamanlayıcısı', onclick: () => sleepDialog() }, icon('timer', 22), h('span.badge'));
  const speed = h('button.ib.tool.speedb', { title: 'Çalma hızı', onclick: () => speedDialog() }, h('span', '1x'));
  const eqB = btn('equalizer', 'Ekolayzer', () => eqDialog(), 'tool eqb');
  const volB = btn('volume', 'Sesi kapat (M)', () => Pl.toggleMute(), 'tool vol');
  const vol = h('input.slider.volume', { type: 'range', min: '0', max: '100', value: String(Math.round(L.settings.volume * 100)), 'aria-label': 'Ses' });
  vol.addEventListener('input', () => { Pl.setVolume(vol.value / 100); setFill(vol); });
  const volWrap = h('div.volwrap', volB, vol);
  volWrap.addEventListener('wheel', e => {
    e.preventDefault();
    Pl.setVolume(L.settings.volume + (e.deltaY < 0 ? 0.05 : -0.05));
  }, { passive: false });
  const right = h('div.bright', lyr, q, sleep, speed, eqB, volWrap,
    btn('expand', 'Şimdi çalıyor', () => toggleNp(), 'tool expandb'));

  const bar = h('footer#bar.hidden', left, center, right);

  const sideAction = s => {
    const t = Pl.current();
    if (Pl.isLong(t)) Pl.skipBy(s === 'l' ? -15 : 15);
    else if (s === 'l') Pl.setShuffle(!Pl.P.shuffle);
    else Pl.cycleRepeat();
  };

  let lastId = null;
  const onTrack = () => {
    const t = Pl.current();
    bar.classList.toggle('hidden', !t);
    document.body.classList.toggle('hasbar', !!t);
    if (!t) {
      document.title = 'Şarkestur';
      lastId = null;
      tell({ type: 'meta', id: null });
      return;
    }
    document.title = t.title + ' · Şarkestur';
    if (t.id !== lastId) {
      lastId = t.id;
      artBox.replaceChildren(art(thumb(t.id), 'art bar-art'));
      title.textContent = t.title;
      artist.textContent = t.artist || '';
      tell({ type: 'meta', id: t.id, title: t.title, artist: t.artist || '', art: 'https://i.ytimg.com/vi/' + t.id + '/hqdefault.jpg', length: t.duration });
      mediaSession(t);
    }
    onSave();
    onState();
  };
  const onSave = () => {
    const t = Pl.current();
    if (!t) return;
    const s = isSaved(t.id);
    save.replaceChildren(icon(s ? 'bookmark' : 'bookmark_border', 22));
    save.classList.toggle('on', s);
    save.title = s ? 'Kaydedildi' : 'Kaydet';
  };
  const onState = () => {
    const st = Pl.P.state;
    const playing = st === 'playing' || st === 'loading';
    playB.replaceChildren(st === 'loading' ? h('div.spinner.light') : icon(playing ? 'pause' : 'play', 30));
    playB.classList.toggle('loading', st === 'loading');
    const t = Pl.current();
    const long = Pl.isLong(t);
    sideL.replaceChildren(icon(long ? 'rewind' : 'shuffle', 22));
    sideR.replaceChildren(icon(long ? 'forward' : Pl.P.repeat === Pl.REPEAT_ONE ? 'repeat_one' : 'repeat', 22));
    sideL.title = long ? '15 sn geri' : 'Karıştır (S)';
    sideR.title = long ? '15 sn ileri' : ['Tekrar kapalı', 'Hepsini tekrarla', 'Bu şarkıyı tekrarla'][Pl.P.repeat];
    sideL.classList.toggle('on', !long && Pl.P.shuffle);
    sideR.classList.toggle('on', !long && Pl.P.repeat !== Pl.REPEAT_OFF);
    bar.classList.toggle('err', st === 'error');
    tell({ type: 'state', playing: st === 'playing' || st === 'loading', pos: Pl.position(), shuffle: Pl.P.shuffle, repeat: Pl.P.repeat });
    if ('mediaSession' in navigator) navigator.mediaSession.playbackState = playing ? 'playing' : 'paused';
    refreshRows();
  };
  let lastTell = 0;
  const onTime = () => {
    const l = Pl.length();
    const p = Pl.position();
    if (!seeking) {
      seek.value = l ? String(Math.round(p / l * 1000)) : '0';
      setFill(seek);
      pos.textContent = dur(p);
    }
    seek.style.setProperty('--b', (l ? Pl.buffered() / l * 100 : 0) + '%');
    len.textContent = l ? dur(l) : '';
    if (Date.now() - lastTell > 4000) {
      lastTell = Date.now();
      tell({ type: 'pos', pos: p, length: l });
    }
  };
  const onVol = () => {
    const v = L.settings.muted ? 0 : L.settings.volume;
    vol.value = String(Math.round(v * 100));
    setFill(vol);
    volB.replaceChildren(icon(v === 0 ? 'volume_off' : v < 0.45 ? 'volume_low' : 'volume', 22));
  };
  const onSleep = () => {
    const left = Pl.sleepLeft();
    sleep.classList.toggle('on', !!(left || Pl.P.sleepEnd));
    sleep.querySelector('.badge').textContent = left ? Math.ceil(left / 60000) + 'dk' : Pl.P.sleepEnd ? '♪' : '';
  };
  const onSettings = () => {
    speed.firstChild.textContent = String(L.settings.speed || 1).replace('.', ',') + 'x';
    speed.classList.toggle('on', (L.settings.speed || 1) !== 1);
    eqB.classList.toggle('on', !!L.settings.eqOn);
  };
  on('track', onTrack);
  on('state', onState);
  on('time', onTime);
  on('volume', onVol);
  on('sleep', onSleep);
  on('settings', () => { onSettings(); Pl.onSettingsChanged(); });
  on('lib', onSave);
  setTimeout(() => { onVol(); onSettings(); }, 0);
  return bar;
}

function mediaSession(t) {
  if (!('mediaSession' in navigator) || bridge) return;
  try {
    navigator.mediaSession.metadata = new MediaMetadata({ title: t.title, artist: t.artist || '', artwork: [{ src: thumb(t.id), sizes: '320x180', type: 'image/jpeg' }] });
    const ms = navigator.mediaSession;
    ms.setActionHandler('play', () => Pl.resume());
    ms.setActionHandler('pause', () => Pl.pause());
    ms.setActionHandler('previoustrack', () => Pl.prev());
    ms.setActionHandler('nexttrack', () => Pl.next());
    ms.setActionHandler('seekto', d => Pl.seek(d.seekTime));
  } catch (e) { /* */ }
}

/* ================================================================ simdi caliyor */

const lyricsCache = new Map();

function lyricsPane() {
  const scroll = h('div.lyrics');
  const lines = h('div.llines');
  const status = h('div.lstatus');
  scroll.append(status, lines);
  let tid = null, data = null, cur = -2, userScroll = 0;
  scroll.addEventListener('wheel', () => { userScroll = Date.now(); }, { passive: true });
  scroll.addEventListener('pointerdown', () => { userScroll = Date.now(); });
  const show = d => {
    data = d;
    cur = -2;
    lines.replaceChildren();
    if (!d) {
      status.textContent = 'Sözler yüklenemedi. İnternet bağlantını kontrol et.';
      status.hidden = false;
      return;
    }
    if (!d.synced.length && !d.plain.trim()) {
      status.replaceChildren(icon('lyrics', 34), h('div', 'Bu şarkının sözleri bulunamadı.'));
      status.hidden = false;
      return;
    }
    status.hidden = true;
    if (d.synced.length) {
      d.synced.forEach(l => lines.appendChild(h('p.line', { onclick: () => { Pl.seek(l.ms / 1000); userScroll = 0; } }, l.text || '♪')));
    } else {
      lines.appendChild(h('div.plain', d.plain));
      lines.appendChild(h('p.lnote', 'Bu şarkının sözleri zamanlı değil.'));
    }
    lines.appendChild(h('p.lsrc', 'Sözler: LRCLIB' + (d.source ? ' · ' + d.source : '')));
    tick();
  };
  const setTrack = t => {
    if (!t || t.id === tid) return;
    tid = t.id;
    data = null;
    lines.replaceChildren();
    if (lyricsCache.has(t.id)) {
      show(lyricsCache.get(t.id));
      return;
    }
    status.replaceChildren(h('div.spinner'), h('div', 'Sözler aranıyor…'));
    status.hidden = false;
    const id = t.id;
    api('lyrics', { id, title: t.title, artist: t.artist || '', dur: String(Math.max(0, t.duration || 0)) })
      .then(d => { lyricsCache.set(id, d); if (tid === id) show(d); }, () => { if (tid === id) show(null); });
  };
  const tick = () => {
    if (!data || !data.synced.length) return;
    const ms = Pl.position() * 1000 + 250;
    let lo = 0, hi = data.synced.length - 1, idx = -1;
    while (lo <= hi) {
      const m = (lo + hi) >> 1;
      if (data.synced[m].ms <= ms) { idx = m; lo = m + 1; } else hi = m - 1;
    }
    if (idx === cur) return;
    const ps = lines.children;
    if (cur >= 0 && ps[cur]) ps[cur].classList.remove('on');
    cur = idx;
    for (let i = 0; i < data.synced.length; i++) ps[i].classList.toggle('past', i < idx);
    if (idx >= 0 && ps[idx]) {
      ps[idx].classList.add('on');
      if (Date.now() - userScroll > 3500) {
        const y = ps[idx].offsetTop - scroll.clientHeight * 0.36;
        scroll.scrollTo({ top: Math.max(0, y), behavior: 'smooth' });
      }
    }
  };
  return { el: scroll, setTrack, tick, has: () => !!(data && (data.synced.length || data.plain.trim())) };
}

let np, npLyrics, npMode = 'art';

function nowPlaying() {
  npLyrics = lyricsPane();
  const bg = h('div.npbg');
  const artBox = h('div.npart');
  const title = h('h1.nptitle');
  const artist = h('button.npartist', { onclick: () => { const t = Pl.current(); if (t) { closeNp(); goArtist(t); } } });
  const saveP = pill('Kaydet', () => { const t = Pl.current(); if (t) toggleSave(t); }, { icon: 'bookmark_border', cls: 'glass' });
  const dlP = pill('İndir', () => {
    const t = Pl.current();
    if (!t) return;
    if (isDownloaded(t.id)) api('reveal', { id: t.id });
    else if (downloading(t.id) == null) download(t);
  }, { icon: 'download', cls: 'glass' });
  const addP = pill('Listeye ekle', () => { const t = Pl.current(); if (t) addToPlaylistDialog(t); }, { icon: 'playlist_add', cls: 'glass' });
  const more = btn('more', 'Diğer', () => { const t = Pl.current(); if (t) songMenu(t, more); }, 'glassb');
  const nextUp = h('div.nextup');
  const left = h('div.npleft', artBox, h('div.npmeta', title, artist), h('div.npactions', saveP, dlP, addP, more));
  const lyrTab = h('button.tab', { onclick: () => setNpMode('lyrics') }, 'Sözler');
  const artTab = h('button.tab', { onclick: () => setNpMode('art') }, 'Kapak');
  const right = h('div.npright', npLyrics.el);
  np = h('section#np', { 'aria-hidden': 'true' }, bg,
    h('div.nphead', btn('expand', 'Kapat (Esc)', () => closeNp(), 'glassb'),
      h('div.nplabel', h('div', 'ŞİMDİ ÇALIYOR'), nextUp),
      h('div.tabs', artTab, lyrTab)),
    h('div.npbody', left, right));

  const upd = async () => {
    const t = Pl.current();
    if (!t) {
      closeNp();
      return;
    }
    if (np.dataset.id !== t.id) {
      np.dataset.id = t.id;
      const big = art(bigThumb(t.id), 'art npcover', img('https://i.ytimg.com/vi/' + t.id + '/hqdefault.jpg'));
      artBox.replaceChildren(big);
      title.textContent = t.title;
      artist.textContent = t.artist || '';
      const c = await dominant(thumb(t.id));
      if (np.dataset.id === t.id) {
        const [r, g, b] = c || [106, 77, 245];
        const k = 0.55;
        np.style.setProperty('--np1', `rgb(${r * k | 0},${g * k | 0},${b * k | 0})`);
        np.style.setProperty('--np2', `rgb(${r * 0.18 | 0},${g * 0.18 | 0},${b * 0.18 | 0})`);
      }
    }
    if (np.classList.contains('show')) npLyrics.setTrack(t);
    const s = isSaved(t.id);
    saveP.replaceChildren(icon(s ? 'bookmark' : 'bookmark_border', 20), h('span', s ? 'Kaydedildi' : 'Kaydet'));
    const dl = isDownloaded(t.id), p = downloading(t.id);
    dlP.replaceChildren(icon(dl ? 'download_done' : 'download', 20), h('span', dl ? 'İndirildi' : p != null ? `%${p}` : 'İndir'));
    const n = Pl.P.queue[Pl.P.index + 1];
    nextUp.textContent = n ? 'Sıradaki: ' + n.title : Pl.P.fetchingAuto ? 'Benzer şarkılar ekleniyor…' : '';
  };
  on('track', upd);
  on('lib', upd);
  on('queue', upd);
  on('downloads', upd);
  on('time', () => { if (np.classList.contains('show')) npLyrics.tick(); });
  return np;
}

function setNpMode(m) {
  npMode = m;
  np.dataset.mode = m;
  $$('.tabs .tab', np).forEach((t, i) => t.classList.toggle('on', (i === 1) === (m === 'lyrics')));
  if (m === 'lyrics') npLyrics.setTrack(Pl.current());
}

function openNp(mode) {
  if (!Pl.current()) return;
  closeQueue();
  np.classList.add('show');
  np.setAttribute('aria-hidden', 'false');
  document.body.classList.add('npopen');
  setNpMode(mode || npMode);
  npLyrics.setTrack(Pl.current());
  emit('lib');
  setTimeout(() => npLyrics.tick(), 50);
}

function closeNp() {
  np.classList.remove('show');
  np.setAttribute('aria-hidden', 'true');
  document.body.classList.remove('npopen');
}

function toggleNp(mode) {
  if (np.classList.contains('show') && (!mode || npMode === mode || innerWidth > 980)) closeNp();
  else openNp(mode);
}

/* ================================================================ sira paneli */

let qp;

function queuePanel() {
  const list = h('div.qlist');
  qp = h('aside#queue', { 'aria-hidden': 'true' },
    h('div.qhead', h('h2', 'Sıradakiler'), btn('close', 'Kapat', () => closeQueue(), 'small')),
    list);
  const draw = () => {
    if (!qp.classList.contains('open')) return;
    const st = list.scrollTop;
    list.replaceChildren();
    const P = Pl.P;
    const cur = Pl.current();
    list.appendChild(h('div.qauto', h('div.ti', h('div.t1', 'Otomatik çalma'), h('div.t2', 'Sıra bitince benzer şarkılar eklenir')),
      toggle(L.settings.autoplay, v => { L.settings.autoplay = v; changed('settings'); if (v) Pl.fetchAuto(); })));
    if (!cur) {
      list.appendChild(h('p.hint', 'Sıra boş.'));
      return;
    }
    list.appendChild(h('h3', 'Şimdi çalıyor'));
    list.appendChild(qRow(cur, P.index, false));
    const ups = [], autos = [];
    for (let i = P.index + 1; i < P.queue.length; i++) (P.queue[i].auto ? autos : ups).push(i);
    if (ups.length) {
      list.appendChild(h('div.qsec', h('h3', 'Sıradaki'), h('button.linkbtn', { onclick: () => Pl.clearUpcoming() }, 'Temizle')));
      ups.forEach(i => list.appendChild(qRow(P.queue[i], i, true)));
    }
    if (autos.length) {
      list.appendChild(h('h3', 'Otomatik çalma ile eklenenler'));
      autos.forEach(i => list.appendChild(qRow(P.queue[i], i, true)));
    }
    if (P.fetchingAuto) list.appendChild(h('div.loading.small', h('div.spinner'), h('span', 'Benzer şarkılar aranıyor…')));
    if (!ups.length && !autos.length && !P.fetchingAuto) list.appendChild(h('p.hint', L.settings.autoplay ? 'Sırada başka şarkı yok.' : 'Sırada başka şarkı yok. Otomatik çalmayı açarsan benzer şarkılarla devam eder.'));
    const before = P.queue.slice(0, P.index);
    if (before.length) {
      list.appendChild(h('h3', 'Daha önce çalınanlar'));
      before.forEach((t, i) => list.appendChild(qRow(t, i, false, true)));
    }
    list.scrollTop = st;
  };
  on('queue', draw);
  on('track', draw);
  on('settings', draw);
  qp.draw = draw;
  return qp;
}

function qRow(t, i, editable, past) {
  const r = h('div.qrow' + (i === Pl.P.index ? '.now' : '') + (past ? '.past' : ''), { tabindex: '0', title: t.title },
    art(thumb(t.id), 'art xs'),
    h('div.ti', h('div.t1', t.title), h('div.t2', [t.artist, dur(t.duration)].filter(Boolean).join(' · '))),
    editable ? btn('close', 'Sıradan çıkar', e => { e.stopPropagation(); Pl.removeAt(i); }, 'small') : null);
  r.onclick = () => Pl.jump(i);
  r.oncontextmenu = e => {
    e.preventDefault();
    songMenu(t, { x: e.clientX, y: e.clientY }, editable ? [
      { label: 'Sıradakinin başına al', icon: 'up', run: () => Pl.move(i, Pl.P.index + 1) },
      { label: 'Sıradan çıkar', icon: 'close', run: () => Pl.removeAt(i) }] : []);
  };
  if (editable) {
    r.draggable = true;
    r.addEventListener('dragstart', e => { e.dataTransfer.setData('text/x-q', String(i)); r.classList.add('dragging'); });
    r.addEventListener('dragend', () => r.classList.remove('dragging'));
    r.addEventListener('dragover', e => {
      e.preventDefault();
      const b = r.getBoundingClientRect();
      const below = e.clientY > b.top + b.height / 2;
      r.classList.toggle('drop-below', below);
      r.classList.toggle('drop-above', !below);
    });
    r.addEventListener('dragleave', () => r.classList.remove('drop-above', 'drop-below'));
    r.addEventListener('drop', e => {
      e.preventDefault();
      r.classList.remove('drop-above', 'drop-below');
      const from = parseInt(e.dataTransfer.getData('text/x-q'), 10);
      if (isNaN(from)) return;
      const b = r.getBoundingClientRect();
      let to = i + (e.clientY > b.top + b.height / 2 ? 1 : 0);
      if (from < to) to--;
      to = Math.max(Pl.P.index + 1, to);
      Pl.move(from, to);
    });
  }
  return r;
}

function toggleQueue() {
  if (qp.classList.contains('open')) closeQueue();
  else {
    closeNp();
    qp.classList.add('open');
    qp.setAttribute('aria-hidden', 'false');
    document.body.classList.add('qopen');
    qp.draw();
  }
}

function closeQueue() {
  qp.classList.remove('open');
  qp.setAttribute('aria-hidden', 'true');
  document.body.classList.remove('qopen');
}

/* ================================================================ kisayollar */

function keys(e) {
  const tag = (e.target.tagName || '').toLowerCase();
  const typing = tag === 'input' && !['range', 'checkbox'].includes(e.target.type) || tag === 'textarea';
  if (e.key === 'Escape') {
    if (closeTopDialog()) return;
    if (np.classList.contains('show')) { closeNp(); return; }
    if (qp.classList.contains('open')) { closeQueue(); return; }
    if (!typing) back();
    return;
  }
  if ((e.ctrlKey && (e.key === 'f' || e.key === 'l' || e.key === 'k')) || (!typing && e.key === '/')) {
    e.preventDefault();
    closeNp();
    emit('focus-search');
    return;
  }
  if (e.altKey && e.key === 'ArrowLeft') { e.preventDefault(); back(); return; }
  if (typing || $('.scrim')) return;
  const k = e.key;
  if (k === ' ' || k === 'MediaPlayPause') { e.preventDefault(); Pl.toggle(); }
  else if (k === 'ArrowLeft' && e.ctrlKey) { e.preventDefault(); Pl.prev(); }
  else if (k === 'ArrowRight' && e.ctrlKey) { e.preventDefault(); Pl.next(); }
  else if (k === 'ArrowLeft' && !e.altKey && e.target.type !== 'range') { e.preventDefault(); Pl.skipBy(-5); }
  else if (k === 'ArrowRight' && !e.altKey && e.target.type !== 'range') { e.preventDefault(); Pl.skipBy(5); }
  else if (k === 'ArrowUp' && e.ctrlKey) { e.preventDefault(); Pl.setVolume(L.settings.volume + 0.05); }
  else if (k === 'ArrowDown' && e.ctrlKey) { e.preventDefault(); Pl.setVolume(L.settings.volume - 0.05); }
  else if (e.ctrlKey || e.altKey || e.metaKey) return;
  else if (k === 'm' || k === 'M') Pl.toggleMute();
  else if (k === 'l' || k === 'L') toggleNp('lyrics');
  else if (k === 'q' || k === 'Q') toggleQueue();
  else if (k === 's' || k === 'S') Pl.setShuffle(!Pl.P.shuffle);
  else if (k === 'r' || k === 'R') Pl.cycleRepeat();
  else if (k === '?') shortcutsDialog();
}

/* ================================================================ baslat */

window.sarkestur = {
  cmd(c, arg) {
    switch (c) {
      case 'playpause': Pl.toggle(); break;
      case 'play': Pl.resume(); break;
      case 'pause': Pl.pause(); break;
      case 'next': Pl.next(); break;
      case 'prev': Pl.prev(); break;
      case 'stop': Pl.pause(); break;
      case 'seek': Pl.seek(arg); break;
      case 'seekby': Pl.skipBy(arg); break;
      case 'volume': Pl.setVolume(arg); break;
      case 'shuffle': Pl.setShuffle(!!arg); break;
      default: break;
    }
  },
  position: () => Pl.position(),
  flush: () => { Pl.saveStateNow(); flushSync(); return true; },
};

async function boot() {
  const app = $('#app');
  const main = h('main#main', { tabindex: '-1' });
  app.append(topbar(), h('div#mid', main, queuePanel()), nowPlaying(), playerBar(), h('div#snack', { role: 'status' }));
  try {
    await loadLibrary();
  } catch (e) {
    snack('Kitaplık okunamadı: ' + e.message, null, null, 8000);
  }
  applyTheme(initialDark());
  initNav(main);
  emit('nav');
  Pl.restore();
  on('lib', rerender);
  on('downloads', rerender);
  document.addEventListener('keydown', keys);
  document.addEventListener('mouseup', e => {
    if (e.button === 3) { e.preventDefault(); back(); }
  });
  document.addEventListener('contextmenu', e => {
    // tarayicinin kendi menusu sadece yazi kutularinda
    if (!e.defaultPrevented && !(e.target.closest && e.target.closest('input,textarea'))) e.preventDefault();
  });
  window.addEventListener('pagehide', () => {
    Pl.saveStateNow();
    if (navigator.sendBeacon) navigator.sendBeacon('/api/library', new Blob([JSON.stringify(L)], { type: 'application/json' }));
  });
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', ev => {
    if (L.settings.dark == null) applyTheme(ev.matches);
  });
  document.body.classList.add('ready');
}

boot();

window.__t = { L, D, Pl, go, back, search, view, emit, changed }; // testler icin
