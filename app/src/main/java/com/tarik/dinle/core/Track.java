package com.tarik.dinle.core;

import org.json.JSONException;
import org.json.JSONObject;

/** Bir sarki / podcast bolumu (bir YouTube videosu). */
public final class Track {
    public String id;        // YouTube video id
    public String title;
    public String artist;    // kanal adi
    public long duration;    // saniye, bilinmiyorsa -1
    public String file;      // indirildiyse yerel dosya (content:// ya da yol)
    public String artistUrl; // kanal adresi (sanatci sayfasi icin)
    public transient boolean auto; // otomatik calma ile siraya eklendi

    public Track() { }

    public Track(String id, String title, String artist, long duration) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.duration = duration;
    }

    public String thumb() {
        return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
    }

    public String bigThumb() {
        return "https://i.ytimg.com/vi/" + id + "/hq720.jpg";
    }

    public String url() {
        return "https://www.youtube.com/watch?v=" + id;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("artist", artist == null ? "" : artist);
        o.put("duration", duration);
        if (file != null) o.put("file", file);
        if (artistUrl != null) o.put("artistUrl", artistUrl);
        return o;
    }

    public static Track fromJson(JSONObject o) {
        Track t = new Track(o.optString("id"), o.optString("title"), o.optString("artist"),
                o.optLong("duration", -1));
        t.file = o.has("file") ? o.optString("file") : null;
        t.artistUrl = o.has("artistUrl") ? o.optString("artistUrl") : null;
        return t;
    }

    public static String formatDuration(long s) {
        if (s < 0) return "";
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(java.util.Locale.ROOT, "%d:%02d", m, sec);
    }
}
