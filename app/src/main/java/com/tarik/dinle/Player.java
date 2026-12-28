package com.tarik.dinle;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.PowerManager;
import android.os.SystemClock;

import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Calma sirasi ve MediaPlayer'in tamami. Tek ornek; arayuz dinleyici olarak baglanir. */
public final class Player {
    public interface Listener {
        void onPlayerChanged();
    }

    public static final int IDLE = 0, LOADING = 1, PLAYING = 2, PAUSED = 3, ERROR = 4;
    public static final int REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;
    static final int NOTIF_ID = 7;
    static final String CHANNEL = "player";

    private static Player I;

    static void init(App app) {
        I = new Player(app);
    }

    public static Player get() {
        return I;
    }

    private final App app;
    private final AudioManager am;
    private final NotificationManager nm;
    private final MediaSession session;
    private final SharedPreferences prefs;
    private final AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();
    private final List<Listener> listeners = new ArrayList<>();
    private final List<Track> queue = new ArrayList<>();
    private List<Track> unshuffled;
    private int index = -1;
    private int state = IDLE;
    private boolean shuffle;
    private int repeat = REPEAT_OFF;
    private String error;
    private MediaPlayer mp;
    private boolean prepared;
    private boolean streaming;
    private StreamSource source;
    private boolean retried;     // ayni bicimi yeniden denedik mi
    private boolean altFormat;   // M4A yerine Opus deneniyor
    private boolean forceStream; // indirilen dosya acilamadi, internetten cal
    private int token;
    private int resumePos;
    private Bitmap art;
    private String artId;
    private boolean resumeOnGain;
    private int failStreak;
    private AudioFocusRequest focusRequest;
    private boolean noisyRegistered;
    private PowerManager.WakeLock loadLock;
    private final Random random = new Random();
    private float speed = 1f;
    private long sleepAt;            // elapsedRealtime; 0 = kapali
    private boolean sleepEndOfTrack;
    private int heard;               // bu sarkida dinlenen saniye
    private boolean counted;
    private int pendingSecs;
    private boolean fetchingAuto;
    private int queueVersion;

    /** 10 dakikadan uzun: podcast gibi davran (15 sn atlama, kaldigi yer). */
    public static final int LONG_MS = 10 * 60 * 1000;

    private Player(App app) {
        this.app = app;
        am = app.getSystemService(AudioManager.class);
        nm = app.getSystemService(NotificationManager.class);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Çalan şarkı",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }

        session = new MediaSession(app, "Şarkestur");
        session.setSessionActivity(activityIntent());
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long pos) { seekTo((int) pos); }
            @Override public void onStop() { stop(); }
            @Override public void onCustomAction(String action, android.os.Bundle extras) {
                if ("close".equals(action)) stop();
            }
        });
        prefs = app.getSharedPreferences("player", Context.MODE_PRIVATE);
        speed = Prefs.speed();
        restore();
    }

    /* ---------------------------------------------------------- dinleyiciler */

    public void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void changed() {
        for (Listener l : new ArrayList<>(listeners)) l.onPlayerChanged();
        PlayerWidget.update(app, this, art);
    }

    /* ------------------------------------------------------------ durum */

    public Track current() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    public boolean isCurrent(String id) {
        Track t = current();
        return t != null && t.id.equals(id);
    }

    public List<Track> queue() {
        return queue;
    }

    public int index() {
        return index;
    }

    public int state() {
        return state;
    }

    public boolean isPlaying() {
        return state == PLAYING;
    }

    /** Calmasi istenmis mi (yukleniyor ya da caliyor). */
    public boolean isActive() {
        return state == PLAYING || state == LOADING;
    }

    public String error() {
        return error;
    }

    public boolean shuffle() {
        return shuffle;
    }

    public int repeat() {
        return repeat;
    }

    public boolean isLong() {
        return duration() > LONG_MS;
    }

    public float speed() {
        return speed;
    }

    /** Uyku zamanlayicisi: kalan ms (0 = kapali). */
    public long sleepLeft() {
        return sleepAt == 0 ? 0 : Math.max(0, sleepAt - SystemClock.elapsedRealtime());
    }

    public boolean sleepAtEnd() {
        return sleepEndOfTrack;
    }

    public boolean hasNext() {
        return index + 1 < queue.size() || (repeat == REPEAT_ALL && !queue.isEmpty());
    }

    public int position() {
        if (prepared && mp != null) {
            try {
                return mp.getCurrentPosition();
            } catch (IllegalStateException ignored) {
            }
        }
        return resumePos;
    }

    public int duration() {
        if (prepared && mp != null) {
            try {
                int d = mp.getDuration();
                if (d > 0) return d;
            } catch (IllegalStateException ignored) {
            }
        }
        Track t = current();
        return t != null && t.duration > 0 ? (int) (t.duration * 1000) : 0;
    }

    /* ------------------------------------------------------------- komutlar */

    public void play(List<Track> list, int start) {
        if (list == null || list.isEmpty()) return;
        if (Kid.on()) {
            Track want = list.get(Math.max(0, Math.min(start, list.size() - 1)));
            if (!Kid.allowed(want)) {
                App.message(Kid.BLOCKED);
                return;
            }
            list = Kid.filter(list);
            start = list.indexOf(want);
        }
        queue.clear();
        queue.addAll(list);
        queueVersion++;
        index = Math.max(0, Math.min(start, queue.size() - 1));
        unshuffled = null;
        if (shuffle) applyShuffle();
        failStreak = 0;
        load(0, false);
    }

    public void playShuffled(List<Track> list) {
        if (list == null || list.isEmpty()) return;
        shuffle = true;
        play(list, random.nextInt(list.size()));
    }

    public void playOne(Track t) {
        List<Track> l = new ArrayList<>();
        l.add(t);
        play(l, 0);
    }

    /** Calan sarkidan hemen sonra calar. */
    public void playNext(Track t) {
        if (!Kid.allowed(t)) {
            App.message(Kid.BLOCKED);
            return;
        }
        if (queue.isEmpty()) {
            playOne(t);
            return;
        }
        queue.add(index + 1, t);
        if (unshuffled != null) unshuffled.add(t);
        queueVersion++;
        changed();
        persist();
    }

    /** Radyo: bu sarki ve ardindan benzerleri. */
    public void startRadio(Track t) {
        playOne(t);
        fetchAuto(true);
    }

    public void removeAt(int i) {
        if (i < 0 || i >= queue.size() || i == index) return;
        Track t = queue.remove(i);
        if (unshuffled != null) unshuffled.remove(t);
        if (i < index) index--;
        queueVersion++;
        changed();
        persist();
    }

    public void move(int from, int to) {
        if (from < 0 || from >= queue.size() || to < 0 || to >= queue.size() || from == to) return;
        Track cur = current();
        queue.add(to, queue.remove(from));
        index = queue.indexOf(cur);
        queueVersion++;
        changed();
        persist();
    }

    public void setSpeed(float s) {
        speed = s;
        Prefs.setSpeed(s);
        applySpeed();
        changed();
    }

    private void applySpeed() {
        if (mp == null || !prepared || state != PLAYING) return;
        try {
            mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed));
        } catch (Exception ignored) {
        }
    }

    public void skipBy(int ms) {
        int d = duration();
        int p = position() + ms;
        if (d > 0) p = Math.min(p, d - 1000);
        seekTo(Math.max(0, p));
    }

    /** dakika > 0: o kadar sonra dur; -1: sarki bitince; 0: kapat. */
    public void setSleep(int minutes) {
        App.MAIN.removeCallbacks(sleeper);
        sleepAt = 0;
        sleepEndOfTrack = minutes == -1;
        if (minutes > 0) {
            sleepAt = SystemClock.elapsedRealtime() + minutes * 60_000L;
            App.MAIN.postDelayed(sleeper, minutes * 60_000L);
        }
        if (mp != null) mp.setVolume(1f, 1f);
        changed();
    }

    private final Runnable sleeper = () -> {
        sleepAt = 0;
        if (isActive()) {
            pause();
            App.message("Uyku zamanlayıcısı: müzik durduruldu");
        }
        if (mp != null) mp.setVolume(1f, 1f);
        changed();
    };

    /* ----------------------------------------------- otomatik calma (radyo) */

    public boolean autoplayActive() {
        return Prefs.autoplay() && repeat != REPEAT_ALL;
    }

    /** Siranin sonuna benzer sarkilar ekler. */
    private void fetchAuto(boolean force) {
        final Track cur = current();
        if (cur == null || fetchingAuto) return;
        if (!force && (!autoplayActive() || index != queue.size() - 1)) return;
        fetchingAuto = true;
        final int ver = queueVersion;
        final boolean shortSong = cur.duration <= 0 || cur.duration < 600;
        final java.util.Set<String> skip = new java.util.HashSet<>();
        for (Track t : queue) skip.add(t.id);
        List<String> rec = Store.get().recentIds();
        skip.addAll(rec.subList(0, Math.min(15, rec.size())));
        App.IO.execute(() -> {
            List<Track> add = new ArrayList<>();
            try {
                for (Track t : AudioCache.related(cur.id)) {
                    if (skip.contains(t.id)) continue;
                    if (!Kid.allowed(t)) continue;
                    if (shortSong && t.duration > 0 && (t.duration < 60 || t.duration > 900)) continue;
                    t.auto = true;
                    add.add(t);
                    if (add.size() >= 12) break;
                }
            } catch (Exception ignored) {
            }
            App.MAIN.post(() -> {
                fetchingAuto = false;
                if (ver != queueVersion || add.isEmpty()) return;
                queue.addAll(add);
                if (unshuffled != null) unshuffled.addAll(add);
                queueVersion++;
                persist();
                changed();
                if (state == PAUSED && index == queue.size() - add.size() - 1 && waitingAuto) {
                    waitingAuto = false;
                    next();
                }
            });
        });
    }

    private boolean waitingAuto;

    /** Siranin sonuna ekler; hicbir sey calmiyorsa hemen calar. */
    public void enqueue(Track t) {
        if (!Kid.allowed(t)) {
            App.message(Kid.BLOCKED);
            return;
        }
        if (queue.isEmpty()) {
            playOne(t);
            return;
        }
        queue.add(t);
        if (unshuffled != null) unshuffled.add(t);
        queueVersion++;
        changed();
        persist();
    }

    public void toggle() {
        if (isActive()) pause();
        else resume();
    }

    public void resume() {
        if (current() == null) return;
        if (prepared && mp != null) {
            startPlayback();
        } else if (state != LOADING) {
            load(resumePos, false);
        }
    }

    public void pause() {
        pause(true);
    }

    private void pause(boolean abandonFocus) {
        if (current() == null) return;
        if (prepared && mp != null) {
            try {
                if (mp.isPlaying()) mp.pause();
                resumePos = mp.getCurrentPosition();
            } catch (IllegalStateException ignored) {
            }
        } else if (state == LOADING) {
            token++; // yuklemeyi iptal et
            releasePlayer();
        }
        state = PAUSED;
        App.MAIN.removeCallbacks(secTick);
        flushListen();
        Track ct = current();
        if (ct != null && duration() > LONG_MS) Store.get().setResume(ct, resumePos);
        releaseLoadLock();
        if (abandonFocus) abandonFocus();
        unregisterNoisy();
        App.MAIN.removeCallbacks(ticker);
        persist();
        updateSession();
        updateNotification();
        changed();
    }

    public void next() {
        if (queue.isEmpty()) return;
        flushListen();
        if (index + 1 < queue.size()) index++;
        else if (repeat == REPEAT_ALL) index = 0;
        else return;
        failStreak = 0;
        load(0, false);
    }

    public void prev() {
        if (queue.isEmpty()) return;
        if (position() > 4000 || index == 0) {
            seekTo(0);
            if (!isActive()) resume();
            return;
        }
        index--;
        failStreak = 0;
        load(0, false);
    }

    public void jump(int i) {
        if (i < 0 || i >= queue.size()) return;
        flushListen();
        index = i;
        failStreak = 0;
        load(0, false);
    }

    public void seekTo(int ms) {
        resumePos = Math.max(0, ms);
        if (prepared && mp != null) {
            try {
                mp.seekTo(resumePos);
            } catch (IllegalStateException ignored) {
            }
        }
        updateSession();
        changed();
    }

    public void setShuffle(boolean on) {
        if (on == shuffle) return;
        shuffle = on;
        if (!queue.isEmpty()) {
            if (on) applyShuffle();
            else if (unshuffled != null) {
                Track cur = current();
                queue.clear();
                queue.addAll(unshuffled);
                unshuffled = null;
                index = Math.max(0, queue.indexOf(cur));
            }
        }
        persist();
        changed();
    }

    public void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        persist();
        changed();
    }

    /** Her seyi durdurur, bildirimi kaldirir. */
    public void stop() {
        resumePos = position();
        App.MAIN.removeCallbacks(secTick);
        flushListen();
        token++;
        releasePlayer();
        Eq.release();
        state = queue.isEmpty() ? IDLE : PAUSED;
        releaseLoadLock();
        abandonFocus();
        unregisterNoisy();
        App.MAIN.removeCallbacks(ticker);
        persist();
        updateSession();
        session.setActive(false);
        PlayerService.shutdown();
        changed();
    }

    /** Mini oynaticiyi tamamen kapatir (siradakileri unutur). */
    public void clear() {
        stop();
        queue.clear();
        unshuffled = null;
        index = -1;
        state = IDLE;
        resumePos = 0;
        persist();
        changed();
    }

    /* -------------------------------------------------------------- yukleme */

    private void applyShuffle() {
        Track cur = current();
        unshuffled = new ArrayList<>(queue);
        List<Track> rest = new ArrayList<>(queue);
        rest.remove(index);
        Collections.shuffle(rest, random);
        queue.clear();
        queue.add(cur);
        queue.addAll(rest);
        index = 0;
    }

    /** Cocuk modu acildi/degisti: izin verilmeyenleri siradan cikar. */
    void kidModeChanged() {
        if (!Kid.on() || queue.isEmpty()) return;
        Track cur = current();
        boolean curOk = Kid.allowed(cur);
        List<Track> keep = Kid.filter(queue);
        if (keep.size() == queue.size()) return;
        if (!curOk) {
            stop();
            queue.clear();
            queue.addAll(keep);
            index = 0;
            unshuffled = null;
            state = queue.isEmpty() ? IDLE : PAUSED;
            resumePos = 0;
        } else {
            queue.clear();
            queue.addAll(keep);
            index = Math.max(0, queue.indexOf(cur));
            if (unshuffled != null) unshuffled = Kid.filter(unshuffled);
        }
        queueVersion++;
        persist();
        changed();
    }

    private void load(int startMs, boolean refresh) {
        Track first = current();
        if (first == null) return;
        if (!Kid.allowed(first)) {
            // Engelli sarki siraya bir sekilde girdiyse: cikar, siradakine gec
            kidModeChanged();
            if (queue.isEmpty() || !Kid.allowed(current())) {
                App.message(Kid.BLOCKED);
                return;
            }
        }
        final Track t = current();
        if (t == null) return;
        final int my = ++token;
        App.MAIN.removeCallbacks(ticker);
        App.MAIN.removeCallbacks(secTick);
        releasePlayer();
        if (!refresh) {
            retried = false;
            altFormat = false;
            forceStream = false;
            heard = 0;
            counted = false;
            Store.get().addRecent(t);
            if (startMs == 0) {
                int r = Store.get().resumeOf(t.id);
                long d = t.duration * 1000L;
                if (r > 15000 && (d <= 0 || r < d - 30000)) {
                    startMs = r;
                    App.message("Kaldığın yerden devam: " + Track.formatDuration(r / 1000));
                }
            }
        }
        final boolean alt = altFormat;
        state = LOADING;
        error = null;
        final int startAt = startMs;
        resumePos = startAt;
        session.setActive(true);
        holdLoadLock();
        requestFocus();
        updateMeta();
        updateSession();
        ensureService();
        persist();
        changed();

        String file = Store.get().fileOf(t.id);
        if (file != null && !forceStream && Downloads.exists(file)) {
            startPlayer(my, null, Uri.parse(file), startAt);
            return;
        }
        App.IO.execute(() -> {
            try {
                Yt.Audio a = refresh ? AudioCache.refresh(t.id, alt) : AudioCache.get(t.id, alt);
                StreamSource s = new StreamSource(t.id, a, alt);
                App.MAIN.post(() -> {
                    if (my != token) {
                        s.close();
                        return;
                    }
                    if (a.info != null && (t.title == null || t.title.isEmpty() || t.duration <= 0)) {
                        t.title = a.info.title;
                        t.artist = a.info.artist;
                        t.duration = a.info.duration;
                        updateMeta();
                    }
                    startPlayer(my, s, null, startAt);
                });
            } catch (Exception e) {
                App.MAIN.post(() -> {
                    if (my == token) fail(App.friendly(e));
                });
            }
        });
    }

    private void startPlayer(int my, StreamSource s, Uri uri, int startMs) {
        MediaPlayer m = new MediaPlayer();
        m.setAudioAttributes(attrs);
        m.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
        try {
            if (s != null) m.setDataSource(s);
            else m.setDataSource(app, uri);
        } catch (Exception e) {
            m.release();
            if (s != null) s.close();
            fail("Dosya açılamadı");
            return;
        }
        mp = m;
        source = s;
        Eq.attach(m.getAudioSessionId());
        streaming = s != null;
        m.setOnPreparedListener(p -> {
            if (my != token) return;
            prepared = true;
            if (startMs > 0) {
                try {
                    p.seekTo(startMs);
                } catch (IllegalStateException ignored) {
                }
            }
            failStreak = 0;
            startPlayback();
            updateMeta();
            prefetchNext();
        });
        m.setOnCompletionListener(p -> {
            if (my == token) onCompleted();
        });
        m.setOnErrorListener((p, what, extra) -> {
            if (my == token) onError(what, extra);
            return true;
        });
        m.prepareAsync();
    }

    private void startPlayback() {
        if (mp == null) return;
        requestFocus();
        try {
            mp.setVolume(1f, 1f);
            mp.start();
        } catch (IllegalStateException e) {
            fail("Çalınamadı");
            return;
        }
        state = PLAYING;
        error = null;
        applySpeed();
        releaseLoadLock();
        registerNoisy();
        App.MAIN.removeCallbacks(secTick);
        App.MAIN.postDelayed(secTick, 1000);
        ensureService();
        App.MAIN.removeCallbacks(ticker);
        App.MAIN.postDelayed(ticker, 15000);
        updateSession();
        updateNotification();
        changed();
    }

    private void onCompleted() {
        int pos = position();
        int dur = duration();
        // Ag hatasi yuzunden erken biten akisi bastan degil kaldigi yerden dene
        if (streaming && dur > 0 && pos < dur - 8000 && !retried) {
            retried = true;
            load(pos, true);
            return;
        }
        Track done = current();
        if (done != null && done.duration * 1000L > LONG_MS) Store.get().setResume(done, 0);
        if (sleepEndOfTrack) {
            sleepEndOfTrack = false;
            try {
                mp.seekTo(0);
            } catch (IllegalStateException ignored) {
            }
            resumePos = 0;
            if (index + 1 < queue.size()) {
                index++;
                resumePos = 0;
                releasePlayer();
            }
            pause();
            App.message("Uyku zamanlayıcısı: şarkı bitti, müzik durdu");
            return;
        }
        if (repeat == REPEAT_ONE) {
            seekTo(0);
            startPlayback();
            return;
        }
        if (index + 1 < queue.size() || repeat == REPEAT_ALL) {
            next();
            return;
        }
        if (autoplayActive()) {
            // Benzerler henuz gelmediyse gelince devam et
            waitingAuto = true;
            fetchAuto(false);
        }
        // Sira bitti
        try {
            mp.seekTo(0);
        } catch (IllegalStateException ignored) {
        }
        resumePos = 0;
        state = PAUSED;
        releaseLoadLock();
        abandonFocus();
        unregisterNoisy();
        App.MAIN.removeCallbacks(ticker);
        persist();
        updateSession();
        updateNotification();
        changed();
    }

    private void onError(int what, int extra) {
        int pos = position();
        if (!streaming && !forceStream) {
            forceStream = true; // indirilen dosya bozuksa internetten dene
            load(pos, true);
            return;
        }
        if (streaming && !retried) {
            retried = true;
            load(pos, true);
            return;
        }
        if (streaming && !altFormat) {
            altFormat = true; // bu bicim calmadi: digerini dene
            load(pos, true);
            return;
        }
        fail("Çalınamadı (" + what + "/" + extra + ")");
    }

    private void fail(String msg) {
        final int my = token;
        resumePos = position();
        releasePlayer();
        state = ERROR;
        error = msg;
        unregisterNoisy();
        if (!(failStreak + 1 < 3 && index + 1 < queue.size())) releaseLoadLock();
        updateSession();
        updateNotification();
        changed();
        Track t = current();
        boolean named = t != null && t.title != null && !t.title.isEmpty();
        App.message((named ? "“" + t.title + "” " : "") + "çalınamadı: " + msg);
        failStreak++;
        if (failStreak < 3 && index + 1 < queue.size()) {
            App.MAIN.postDelayed(() -> {
                if (my == token && state == ERROR) {
                    index++;
                    load(0, false);
                }
            }, 2500);
        }
    }

    private void prefetchNext() {
        if (index == queue.size() - 1) fetchAuto(false);
        if (index + 1 < queue.size()) {
            Track n = queue.get(index + 1);
            String f = Store.get().fileOf(n.id);
            if (f == null) AudioCache.prefetch(n.id);
        }
    }

    private void releasePlayer() {
        prepared = false;
        if (source != null) {
            source.close(); // bekleyen indirmeleri hemen keser
            source = null;
        }
        if (mp != null) {
            final MediaPlayer old = mp;
            mp = null;
            try {
                old.setOnPreparedListener(null);
                old.setOnCompletionListener(null);
                old.setOnErrorListener(null);
                old.setVolume(0f, 0f);
            } catch (Exception ignored) {
            }
            // release() internetten okuma bitene kadar bekleyebilir: ana is parcacigini bekletme
            App.IO.execute(() -> {
                try {
                    old.release();
                } catch (Exception ignored) {
                }
            });
        }
    }

    /** Her saniye: dinleme suresi, kaldigi yer, uyku zamanlayicisinda yavasca kisma. */
    private final Runnable secTick = new Runnable() {
        @Override
        public void run() {
            if (state != PLAYING) return;
            Track t = current();
            if (t != null) {
                heard++;
                pendingSecs++;
                if (!counted && (heard >= 30 || (t.duration > 0 && heard >= t.duration / 2))) {
                    counted = true;
                    Store.get().countPlay(t);
                }
                if (pendingSecs >= 10) {
                    Store.get().addListen(t, pendingSecs);
                    pendingSecs = 0;
                    if (duration() > LONG_MS) Store.get().setResume(t, position());
                }
            }
            long left = sleepLeft();
            if (sleepAt != 0 && left < 12000 && mp != null) {
                float v = Math.max(0.05f, left / 12000f);
                mp.setVolume(v, v);
            }
            App.MAIN.postDelayed(this, 1000);
        }
    };

    private void flushListen() {
        Track t = current();
        if (t != null && pendingSecs > 0) Store.get().addListen(t, pendingSecs);
        pendingSecs = 0;
    }

    /** Sarkilar arasinda (internetten yuklerken) ekran kapaliysa telefon uyumasin. */
    private void holdLoadLock() {
        if (loadLock == null) {
            loadLock = app.getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sarkestur:yukleme");
            loadLock.setReferenceCounted(false);
        }
        loadLock.acquire(90_000);
    }

    private void releaseLoadLock() {
        if (loadLock != null && loadLock.isHeld()) loadLock.release();
    }

    /* -------------------------------------------------------- ses odagi */

    private final AudioManager.OnAudioFocusChangeListener focusListener = this::onFocus;

    @SuppressWarnings("deprecation")
    private void requestFocus() {
        if (android.os.Build.VERSION.SDK_INT < 26) {
            am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            return;
        }
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(this::onFocus, App.MAIN)
                    .build();
        }
        am.requestAudioFocus(focusRequest);
    }

    private void abandonFocus() {
        resumeOnGain = false;
        if (android.os.Build.VERSION.SDK_INT < 26) am.abandonAudioFocus(focusListener);
        else if (focusRequest != null) am.abandonAudioFocusRequest(focusRequest);
    }

    private void onFocus(int change) {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                resumeOnGain = false;
                if (isActive()) pause(true);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (isActive()) {
                    pause(false);
                    resumeOnGain = true;
                }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                if (mp != null) mp.setVolume(0.25f, 0.25f);
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                if (mp != null) mp.setVolume(1f, 1f);
                if (resumeOnGain) {
                    resumeOnGain = false;
                    resume();
                }
                break;
        }
    }

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(i.getAction())) pause();
        }
    };

    private void registerNoisy() {
        if (noisyRegistered) return;
        IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (android.os.Build.VERSION.SDK_INT >= 33) app.registerReceiver(noisy, f, Context.RECEIVER_EXPORTED);
        else app.registerReceiver(noisy, f);
        noisyRegistered = true;
    }

    private void unregisterNoisy() {
        if (!noisyRegistered) return;
        try {
            app.unregisterReceiver(noisy);
        } catch (Exception ignored) {
        }
        noisyRegistered = false;
    }

    /* ------------------------------------------------ oturum ve bildirim */

    private PendingIntent activityIntent() {
        Intent i = new Intent(app, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("open_player", true);
        return PendingIntent.getActivity(app, 1, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent serviceIntent(String action) {
        Intent i = new Intent(app, PlayerService.class).setAction(action);
        return PendingIntent.getService(app, action.hashCode(), i, PendingIntent.FLAG_IMMUTABLE);
    }

    private void updateSession() {
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO
                | PlaybackState.ACTION_STOP;
        int st;
        switch (state) {
            case PLAYING: st = PlaybackState.STATE_PLAYING; break;
            case LOADING: st = PlaybackState.STATE_BUFFERING; break;
            case PAUSED: st = PlaybackState.STATE_PAUSED; break;
            case ERROR: st = PlaybackState.STATE_PAUSED; break;
            default: st = PlaybackState.STATE_NONE;
        }
        PlaybackState.Builder b = new PlaybackState.Builder()
                .setActions(actions)
                .setState(st, position(), state == PLAYING ? 1f : 0f, SystemClock.elapsedRealtime())
                .addCustomAction(new PlaybackState.CustomAction.Builder(
                        "close", "Kapat", R.drawable.ic_close).build());
        session.setPlaybackState(b.build());
    }

    private void updateMeta() {
        Track t = current();
        if (t == null) return;
        MediaMetadata.Builder m = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration());
        if (art != null && t.id.equals(artId)) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
        if (!t.id.equals(artId)) {
            final String id = t.id;
            artId = id;
            art = null;
            Images.get(t.bigThumb(), t.thumb(), bm -> {
                if (id.equals(artId)) {
                    art = bm;
                    updateMeta();
                    updateNotification();
                    PlayerWidget.update(app, this, art);
                }
            });
        }
    }

    @SuppressWarnings("deprecation")
    private Notification.Builder legacyBuilder() {
        return new Notification.Builder(app).setPriority(Notification.PRIORITY_LOW).setSound(null);
    }

    Notification buildNotification() {
        Track t = current();
        boolean active = isActive();
        Notification.Builder b = (android.os.Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(app, CHANNEL) : legacyBuilder())
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(t != null ? t.title : "Şarkestur")
                .setContentText(t != null ? t.artist : "")
                .setContentIntent(activityIntent())
                .setDeleteIntent(serviceIntent("close"))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(active)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(app, R.drawable.ic_prev), "Önceki",
                        serviceIntent("prev")).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(app, active ? R.drawable.ic_pause : R.drawable.ic_play),
                        active ? "Duraklat" : "Çal", serviceIntent("toggle")).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(app, R.drawable.ic_next), "Sonraki",
                        serviceIntent("next")).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(app, R.drawable.ic_close), "Kapat",
                        serviceIntent("close")).build())
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        if (art != null && t != null && t.id.equals(artId)) b.setLargeIcon(art);
        return b.build();
    }

    private void updateNotification() {
        if (PlayerService.running && current() != null) {
            nm.notify(NOTIF_ID, buildNotification());
        }
    }

    private void ensureService() {
        if (PlayerService.running) {
            updateNotification();
            return;
        }
        try {
            Intent i = new Intent(app, PlayerService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
            else app.startService(i);
        } catch (Exception e) {
            // Arka planda baslatilamadiysa calmaya yine de devam et
        }
    }

    /* ------------------------------------------------------ kalicilik */

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            persist();
            if (state == PLAYING) App.MAIN.postDelayed(this, 15000);
        }
    };

    private void persist() {
        try {
            JSONArray q = new JSONArray();
            for (Track t : queue) q.put(t.toJson());
            prefs.edit()
                    .putString("q", q.toString())
                    .putInt("i", index)
                    .putInt("p", position())
                    .putBoolean("sh", shuffle)
                    .putInt("rp", repeat)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private void restore() {
        try {
            shuffle = prefs.getBoolean("sh", false);
            repeat = prefs.getInt("rp", REPEAT_OFF);
            JSONArray q = new JSONArray(prefs.getString("q", "[]"));
            for (int i = 0; i < q.length(); i++) {
                Track t = Track.fromJson(q.getJSONObject(i));
                t.file = null;
                queue.add(t);
            }
            index = prefs.getInt("i", -1);
            if (index < 0 || index >= queue.size()) {
                queue.clear();
                index = -1;
            } else {
                resumePos = prefs.getInt("p", 0);
                state = PAUSED;
            }
        } catch (Exception e) {
            queue.clear();
            index = -1;
        }
    }
}
