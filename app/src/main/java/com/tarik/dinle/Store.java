package com.tarik.dinle;

import android.content.Context;

import com.tarik.dinle.core.Track;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Kaydedilen sarkilar, kendi listelerin ve son aramalar. Hepsi tek bir JSON dosyasinda. */
public final class Store {
    public static final class Playlist {
        public String id, name, cover, source;
        public final List<String> ids = new ArrayList<>();
    }

    public interface Listener {
        void onStoreChanged();
    }

    private static Store I;

    public static void init(Context c) {
        I = new Store(new File(c.getFilesDir(), "library.json"));
    }

    public static Store get() {
        return I;
    }

    private final File file;
    private final LinkedHashMap<String, Track> tracks = new LinkedHashMap<>();
    private final List<String> saved = new ArrayList<>();
    private final List<Playlist> playlists = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private final List<String> recent = new ArrayList<>();              // son calinanlar
    private final java.util.Map<String, Integer> plays = new java.util.HashMap<>();
    private final java.util.Map<String, Long> seconds = new java.util.HashMap<>();
    private final java.util.Map<String, Integer> resume = new java.util.HashMap<>(); // uzun bolumler
    private long since;   // istatistiklerin basladigi an
    private final List<Listener> listeners = new ArrayList<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    private Store(File f) {
        file = f;
        load();
    }

    /* ----------------------------------------------------------- dinleyiciler */

    public void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Cocuk modu degisti: sayfalar yeniden cizilsin. */
    public void touch() {
        for (Listener l : new ArrayList<>(listeners)) l.onStoreChanged();
    }

    private void changed() {
        for (Listener l : new ArrayList<>(listeners)) l.onStoreChanged();
        App.MAIN.removeCallbacks(saver);
        App.MAIN.postDelayed(saver, 300);
    }

    /* --------------------------------------------------------------- sarkilar */

    /** Bilinen kaydi dondurur ya da yenisini ekler (indirme bilgisi korunur). */
    public Track intern(Track t) {
        Track old = tracks.get(t.id);
        if (old == null) {
            Track copy = new Track(t.id, t.title, t.artist, t.duration);
            copy.file = t.file;
            copy.artistUrl = t.artistUrl;
            tracks.put(t.id, copy);
            return copy;
        }
        if (t.title != null && !t.title.isEmpty() && !t.title.equals(old.title)) old.title = t.title;
        if (t.artist != null && !t.artist.isEmpty()) old.artist = t.artist;
        if (t.duration > 0) old.duration = t.duration;
        if (t.artistUrl != null) old.artistUrl = t.artistUrl;
        return old;
    }

    public Track track(String id) {
        return tracks.get(id);
    }

    /** Yerel dosya bilgisini (indirme) de iceren guncel hali. */
    public Track resolve(Track t) {
        Track k = tracks.get(t.id);
        return k != null ? k : t;
    }

    public String fileOf(String id) {
        Track t = tracks.get(id);
        return t == null ? null : t.file;
    }

    public void setFile(Track t, String file) {
        Track k = intern(t);
        k.file = file;
        t.file = file;
        changed();
    }

    public boolean isEmpty() {
        return saved.isEmpty() && playlists.isEmpty();
    }

    public boolean isSaved(String id) {
        return saved.contains(id);
    }

    public List<Track> savedTracks() {
        List<Track> out = new ArrayList<>();
        for (String id : saved) {
            Track t = tracks.get(id);
            if (t != null && Kid.allowed(t)) out.add(t);
        }
        return out;
    }

    public void setSaved(Track t, boolean s) {
        if (s == isSaved(t.id)) return;
        if (s) {
            intern(t);
            saved.add(0, t.id);
        } else {
            saved.remove(t.id);
        }
        changed();
    }

    /** "Geri al" icin: sarkiyi eski yerine geri koyar. */
    public void restoreSaved(Track t, int index) {
        if (isSaved(t.id)) return;
        intern(t);
        saved.add(Math.max(0, Math.min(index, saved.size())), t.id);
        changed();
    }

    public int savedIndex(String id) {
        return saved.indexOf(id);
    }

    /* ---------------------------------------------------------------- listeler */

    public List<Playlist> playlists() {
        return playlists;
    }

    public Playlist playlist(String id) {
        for (Playlist p : playlists) if (p.id.equals(id)) return p;
        return null;
    }

    public Playlist bySource(String url) {
        if (url == null) return null;
        for (Playlist p : playlists) if (url.equals(p.source)) return p;
        return null;
    }

    public Playlist createPlaylist(String name, String cover) {
        Playlist p = new Playlist();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        p.cover = cover;
        playlists.add(0, p);
        changed();
        return p;
    }

    public void rename(Playlist p, String name) {
        p.name = name;
        changed();
    }

    public void setCover(Playlist p, String cover) {
        String old = p.cover;
        p.cover = cover;
        if (old != null && !old.equals(cover)) new File(old).delete();
        changed();
    }

    public void deletePlaylist(Playlist p) {
        playlists.remove(p);
        if (p.cover != null) new File(p.cover).delete();
        changed();
    }

    public boolean contains(Playlist p, String id) {
        return p.ids.contains(id);
    }

    public void add(Playlist p, Track t) {
        if (p.ids.contains(t.id)) return;
        intern(t);
        p.ids.add(t.id);
        changed();
    }

    public void addAll(Playlist p, List<Track> list) {
        for (Track t : list) {
            if (p.ids.contains(t.id)) continue;
            intern(t);
            p.ids.add(t.id);
        }
        changed();
    }

    public void remove(Playlist p, String id) {
        if (p.ids.remove(id)) changed();
    }

    public void move(Playlist p, int from, int to) {
        if (from < 0 || from >= p.ids.size() || to < 0 || to >= p.ids.size()) return;
        p.ids.add(to, p.ids.remove(from));
        changed();
    }

    public List<Track> tracksOf(Playlist p) {
        List<Track> out = new ArrayList<>();
        for (String id : p.ids) {
            Track t = tracks.get(id);
            if (t != null && Kid.allowed(t)) out.add(t);
        }
        return out;
    }

    /** Liste kapagi: ozel resim, yoksa ilk sarkinin kucuk resmi. */
    public String coverOf(Playlist p) {
        if (p.cover != null) return p.cover;
        for (String id : p.ids) {
            Track t = tracks.get(id);
            if (t != null) return t.thumb();
        }
        return null;
    }

    public Playlist importPlaylist(String name, String source, List<Track> list) {
        Playlist p = new Playlist();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        p.source = source;
        for (Track t : list) {
            if (p.ids.contains(t.id)) continue;
            intern(t);
            p.ids.add(t.id);
        }
        playlists.add(0, p);
        changed();
        return p;
    }

    /* ----------------------------------------------- son calinanlar, istatistik */

    public void addRecent(Track t) {
        if (t.title == null || t.title.isEmpty()) return;
        intern(t);
        recent.remove(t.id);
        recent.add(0, t.id);
        while (recent.size() > 40) recent.remove(recent.size() - 1);
        changed();
    }

    public List<Track> recentTracks() {
        List<Track> out = new ArrayList<>();
        for (String id : recent) {
            Track t = tracks.get(id);
            if (t != null && Kid.allowed(t)) out.add(t);
        }
        return out;
    }

    public List<String> recentIds() {
        return recent;
    }

    /** Dinleme sureleri: arayuzu yenilemeden sessizce kaydeder. */
    public void addListen(Track t, long secs) {
        intern(t);
        seconds.merge(t.id, secs, Long::sum);
        if (since == 0) since = System.currentTimeMillis();
        quietSave();
    }

    public void countPlay(Track t) {
        intern(t);
        plays.merge(t.id, 1, Integer::sum);
        if (since == 0) since = System.currentTimeMillis();
        quietSave();
    }

    public int playsOf(String id) {
        Integer p = plays.get(id);
        return p == null ? 0 : p;
    }

    public long secondsOf(String id) {
        Long s = seconds.get(id);
        return s == null ? 0 : s;
    }

    public long totalSeconds() {
        long s = 0;
        for (long v : seconds.values()) s += v;
        return s;
    }

    public long statsSince() {
        return since;
    }

    /** En cok dinlenenler (dinleme suresine gore). */
    public List<Track> topTracks(int n) {
        List<Track> all = new ArrayList<>();
        for (String id : seconds.keySet()) {
            Track t = tracks.get(id);
            if (t != null && seconds.get(id) >= 20 && Kid.allowed(t)) all.add(t);
        }
        all.sort((a, b) -> Long.compare(secondsOf(b.id), secondsOf(a.id)));
        return all.size() > n ? new ArrayList<>(all.subList(0, n)) : all;
    }

    /** {sanatci, saniye} listesi, cok dinlenenden aza. */
    public List<Object[]> topArtists(int n) {
        java.util.Map<String, Long> m = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, Long> e : seconds.entrySet()) {
            Track t = tracks.get(e.getKey());
            if (t == null || t.artist == null || t.artist.isEmpty() || !Kid.allowed(t)) continue;
            m.merge(t.artist, e.getValue(), Long::sum);
        }
        List<Object[]> out = new ArrayList<>();
        for (java.util.Map.Entry<String, Long> e : m.entrySet()) out.add(new Object[]{e.getKey(), e.getValue()});
        out.sort((a, b) -> Long.compare((Long) b[1], (Long) a[1]));
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }

    public int distinctListened() {
        int n = 0;
        for (long v : seconds.values()) if (v >= 20) n++;
        return n;
    }

    public void clearListening() {
        recent.clear();
        plays.clear();
        seconds.clear();
        resume.clear();
        since = 0;
        changed();
    }

    /* ------------------------------------------------ uzun bolumler: kaldigi yer */

    public int resumeOf(String id) {
        Integer r = resume.get(id);
        return r == null ? 0 : r;
    }

    public void setResume(Track t, int ms) {
        intern(t);
        if (ms <= 0) resume.remove(t.id);
        else resume.put(t.id, ms);
        quietSave();
    }

    private void quietSave() {
        App.MAIN.removeCallbacks(saver);
        App.MAIN.postDelayed(saver, 3000);
    }

    /* ---------------------------------------------------------- son aramalar */

    public List<String> history() {
        return history;
    }

    public void addHistory(String q) {
        q = q.trim();
        if (q.isEmpty()) return;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).equalsIgnoreCase(q)) history.remove(i);
        }
        history.add(0, q);
        while (history.size() > 12) history.remove(history.size() - 1);
        changed();
    }

    public void removeHistory(String q) {
        if (history.remove(q)) changed();
    }

    /* ------------------------------------------------------------- dosya i/o */

    private final Runnable saver = this::saveNow;

    private void saveNow() {
        final String json;
        try {
            json = toJson().toString();
        } catch (Exception e) {
            return;
        }
        writer.execute(() -> {
            try {
                File tmp = new File(file.getPath() + ".tmp");
                try (FileOutputStream fo = new FileOutputStream(tmp)) {
                    fo.write(json.getBytes(StandardCharsets.UTF_8));
                    fo.getFD().sync();
                }
                if (!tmp.renameTo(file)) throw new Exception("rename");
            } catch (Exception e) {
                App.message("Kaydedilemedi: " + e.getMessage());
            }
        });
    }

    private JSONObject toJson() throws Exception {
        Set<String> used = new HashSet<>(saved);
        for (Playlist p : playlists) used.addAll(p.ids);
        used.addAll(recent);
        used.addAll(seconds.keySet());
        used.addAll(resume.keySet());
        JSONObject o = new JSONObject();
        JSONArray ts = new JSONArray();
        for (Track t : tracks.values()) {
            if (used.contains(t.id) || t.file != null) ts.put(t.toJson());
        }
        o.put("tracks", ts);
        o.put("saved", new JSONArray(saved));
        JSONArray ps = new JSONArray();
        for (Playlist p : playlists) {
            JSONObject j = new JSONObject();
            j.put("id", p.id);
            j.put("name", p.name);
            if (p.cover != null) j.put("cover", p.cover);
            if (p.source != null) j.put("source", p.source);
            j.put("ids", new JSONArray(p.ids));
            ps.put(j);
        }
        o.put("playlists", ps);
        o.put("history", new JSONArray(history));
        o.put("recent", new JSONArray(recent));
        o.put("since", since);
        o.put("plays", new JSONObject(plays));
        o.put("seconds", new JSONObject(seconds));
        o.put("resume", new JSONObject(resume));
        return o;
    }

    private void load() {
        if (!file.exists()) return;
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] b = new byte[(int) file.length()];
            int off = 0;
            while (off < b.length) {
                int n = in.read(b, off, b.length - off);
                if (n < 0) break;
                off += n;
            }
            JSONObject o = new JSONObject(new String(b, 0, off, StandardCharsets.UTF_8));
            JSONArray ts = o.optJSONArray("tracks");
            if (ts != null) for (int i = 0; i < ts.length(); i++) {
                Track t = Track.fromJson(ts.getJSONObject(i));
                tracks.put(t.id, t);
            }
            JSONArray sv = o.optJSONArray("saved");
            if (sv != null) for (int i = 0; i < sv.length(); i++) {
                String id = sv.getString(i);
                if (tracks.containsKey(id) && !saved.contains(id)) saved.add(id);
            }
            JSONArray ps = o.optJSONArray("playlists");
            if (ps != null) for (int i = 0; i < ps.length(); i++) {
                JSONObject j = ps.getJSONObject(i);
                Playlist p = new Playlist();
                p.id = j.getString("id");
                p.name = j.optString("name", "Liste");
                p.cover = j.has("cover") ? j.getString("cover") : null;
                if (p.cover != null && !new File(p.cover).exists()) p.cover = null;
                p.source = j.has("source") ? j.getString("source") : null;
                JSONArray ids = j.optJSONArray("ids");
                if (ids != null) for (int k = 0; k < ids.length(); k++) {
                    String id = ids.getString(k);
                    if (tracks.containsKey(id) && !p.ids.contains(id)) p.ids.add(id);
                }
                playlists.add(p);
            }
            JSONArray h = o.optJSONArray("history");
            if (h != null) for (int i = 0; i < h.length(); i++) history.add(h.getString(i));
            JSONArray r = o.optJSONArray("recent");
            if (r != null) for (int i = 0; i < r.length(); i++) {
                if (tracks.containsKey(r.getString(i))) recent.add(r.getString(i));
            }
            since = o.optLong("since", 0);
            JSONObject pj = o.optJSONObject("plays");
            if (pj != null) for (java.util.Iterator<String> it = pj.keys(); it.hasNext(); ) {
                String k = it.next();
                plays.put(k, pj.getInt(k));
            }
            JSONObject sj = o.optJSONObject("seconds");
            if (sj != null) for (java.util.Iterator<String> it = sj.keys(); it.hasNext(); ) {
                String k = it.next();
                seconds.put(k, sj.getLong(k));
            }
            JSONObject rj = o.optJSONObject("resume");
            if (rj != null) for (java.util.Iterator<String> it = rj.keys(); it.hasNext(); ) {
                String k = it.next();
                resume.put(k, rj.getInt(k));
            }
        } catch (Exception e) {
            // Bozuk dosyayi kenara al ki kaybolmasin
            file.renameTo(new File(file.getPath() + ".bozuk"));
        }
    }
}
