package com.tarik.dinle;

import com.tarik.dinle.core.Gv;
import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cozumlenmis ses baglantilarini suresi dolana kadar saklar. */
final class AudioCache {
    private AudioCache() { }

    private static final Map<String, Yt.Audio> MAP = new HashMap<>();
    /** Benzer sarkilar (otomatik calma, oneriler) icin. */
    private static final Map<String, List<Track>> RELATED = new LinkedHashMap<String, List<Track>>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Track>> e) {
            return size() > 60;
        }
    };
    private static final Pattern EXPIRE = Pattern.compile("[?&]expire=(\\d+)");

    private static String key(String id, boolean alt, boolean low) {
        return id + (alt ? "#alt" : "") + (low ? "#low" : "");
    }

    /** Calmak icin: veri tasarrufu ayarina uyar. */
    static Yt.Audio get(String id, boolean alt) throws Exception {
        return get(id, alt, Prefs.dataSaver());
    }

    /** Indirmek icin: her zaman iyi kalite. */
    static Yt.Audio get(String id) throws Exception {
        return get(id, false, false);
    }

    static Yt.Audio get(String id, boolean alt, boolean low) throws Exception {
        String key = key(id, alt, low);
        synchronized (MAP) {
            Yt.Audio a = MAP.get(key);
            if (a != null && valid(a)) return a;
        }
        Yt.Audio a = Yt.resolve(id, alt, low);
        if (a.length <= 0) a.length = Gv.probeLength(a.url);
        synchronized (MAP) {
            MAP.put(key, a);
            if (!a.related.isEmpty()) RELATED.put(id, a.related);
        }
        return a;
    }

    static Yt.Audio refresh(String id) throws Exception {
        return refresh(id, false);
    }

    static Yt.Audio refresh(String id, boolean alt) throws Exception {
        boolean low = Prefs.dataSaver();
        synchronized (MAP) {
            MAP.remove(key(id, alt, low));
        }
        return get(id, alt, low);
    }

    /** Indirme icin yenile (iyi kalite). */
    static Yt.Audio refreshHq(String id) throws Exception {
        synchronized (MAP) {
            MAP.remove(key(id, false, false));
        }
        return get(id, false, false);
    }

    static void prefetch(String id) {
        boolean low = Prefs.dataSaver();
        synchronized (MAP) {
            Yt.Audio a = MAP.get(key(id, false, low));
            if (a != null && valid(a)) return;
        }
        App.IO.execute(() -> {
            try {
                get(id, false, low);
            } catch (Exception ignored) {
            }
        });
    }

    /** Benzer sarkilar; onbellekte yoksa internetten (yavas, arka planda cagir). */
    static List<Track> related(String id) throws Exception {
        synchronized (MAP) {
            List<Track> r = RELATED.get(id);
            if (r != null) return new ArrayList<>(r);
        }
        List<Track> r = Yt.related(id);
        synchronized (MAP) {
            RELATED.put(id, r);
        }
        return new ArrayList<>(r);
    }

    private static boolean valid(Yt.Audio a) {
        Matcher m = EXPIRE.matcher(a.url);
        long now = System.currentTimeMillis();
        if (m.find()) {
            try {
                return now < Long.parseLong(m.group(1)) * 1000L - 15 * 60 * 1000L;
            } catch (NumberFormatException ignored) {
            }
        }
        return now - a.resolvedAt < 3 * 60 * 60 * 1000L;
    }
}
