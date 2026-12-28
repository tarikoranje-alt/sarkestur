package com.tarik.dinle;

import com.tarik.dinle.core.Lyrics;
import com.tarik.dinle.core.Track;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Sarki sozleri onbellegi. */
final class Discover {
    private Discover() { }

    /* ------------------------------------------------------------ sozler */

    private static final Map<String, Lyrics> LYRICS = new LinkedHashMap<String, Lyrics>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Lyrics> e) {
            return size() > 30;
        }
    };
    private static final Set<String> LOADING = new HashSet<>();

    /** Onbellekte varsa hemen verir; yoksa null doner ve yukleyip cb'yi cagirir. */
    static Lyrics lyrics(Track t, Consumer<Lyrics> cb) {
        Lyrics l = LYRICS.get(t.id);
        if (l != null) return l;
        if (LOADING.contains(t.id)) return null;
        LOADING.add(t.id);
        final String id = t.id, title = t.title, artist = t.artist;
        final long dur = t.duration;
        App.IO.execute(() -> {
            Lyrics res;
            try {
                res = Lyrics.find(title, artist, dur);
            } catch (Exception e) {
                res = null;
            }
            final Lyrics fr = res;
            App.MAIN.post(() -> {
                LOADING.remove(id);
                if (fr != null) LYRICS.put(id, fr);
                cb.accept(fr);
            });
        });
        return null;
    }
}
