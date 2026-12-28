package com.tarik.dinle.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sarki sozleri: LRCLIB (lrclib.net, acik ve ucretsiz soz veritabani). */
public final class Lyrics {
    public static final class Line {
        public final long ms;
        public final String text;

        Line(long ms, String text) {
            this.ms = ms;
            this.text = text;
        }
    }

    /** synced bos degilse zamanli; degilse plain kullanilir. */
    public final List<Line> synced = new ArrayList<>();
    public String plain;
    public String source; // "Sanatci – Sarki"

    public boolean isEmpty() {
        return synced.isEmpty() && (plain == null || plain.trim().isEmpty());
    }

    /** Su anki satirin indeksi (-1: henuz baslamadi). */
    public int indexAt(long ms) {
        int lo = 0, hi = synced.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (synced.get(mid).ms <= ms) {
                ans = mid;
                lo = mid + 1;
            } else hi = mid - 1;
        }
        return ans;
    }

    private static final String UA = "Sarkestur/1.2 (Android muzik calar)";
    private static final Pattern BRACKETS = Pattern.compile("\\s*[\\(\\[【\\{][^\\)\\]】\\}]*[\\)\\]】\\}]");
    private static final Pattern FEAT = Pattern.compile("(?i)\\s+(ft\\.?|feat\\.?|featuring)\\s+.*$");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\b(official\\s+(music\\s+)?(video|audio|lyric video|visualizer)|lyrics?|lyric video|"
                    + "music video|klip|resmi video|sözleri|hd|4k|mv|audio|visualizer)\\b");

    /** YouTube basligindan {sanatci, sarki} tahmini. */
    public static String[] guess(String title, String uploader) {
        String t = BRACKETS.matcher(title == null ? "" : title).replaceAll("");
        int bar = t.indexOf('|');
        if (bar > 0) t = t.substring(0, bar);
        t = NOISE.matcher(t).replaceAll("").replaceAll("\\s+", " ").trim();
        String artist = null, track = t;
        boolean fromTitle = false;
        for (String sep : new String[]{" - ", " – ", " — ", " -- "}) {
            int i = t.indexOf(sep);
            if (i > 0) {
                artist = t.substring(0, i).trim();
                track = t.substring(i + sep.length()).trim();
                fromTitle = !artist.isEmpty();
                break;
            }
        }
        if (artist == null || artist.isEmpty()) {
            artist = uploader == null ? "" : uploader
                    .replaceAll("(?i)\\s*-\\s*topic$", "")
                    .replaceAll("(?i)vevo$", "")
                    .replaceAll("(?i)\\s*(official|resmi)\\s*$", "").trim();
        }
        track = FEAT.matcher(track).replaceAll("").replaceAll("^[\"'“]|[\"'”]$", "").trim();
        return new String[]{artist, track, fromTitle ? "1" : ""};
    }

    public static Lyrics find(String title, String uploader, long durationSec) throws Exception {
        String[] g = guess(title, uploader);
        List<String> urls = new ArrayList<>();
        if (!g[0].isEmpty() && !g[1].isEmpty()) {
            urls.add("https://lrclib.net/api/search?track_name=" + enc(g[1]) + "&artist_name=" + enc(g[0]));
            urls.add("https://lrclib.net/api/search?q=" + enc(g[0] + " " + g[1]));
        }
        if (!g[1].isEmpty()) urls.add("https://lrclib.net/api/search?q=" + enc(g[1]));
        Exception last = null;
        for (String u : urls) {
            JSONArray arr;
            try {
                arr = new JSONArray(get(u));
            } catch (Exception e) {
                last = e;
                continue;
            }
            JSONObject best = null;
            double bestScore = -1e9;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (o.optBoolean("instrumental")) continue;
                String syn = o.optString("syncedLyrics", "");
                String pl = o.optString("plainLyrics", "");
                if (isNull(syn) && isNull(pl)) continue;
                String tn = norm(o.optString("trackName", ""));
                String want = norm(g[1]);
                if (want.isEmpty() || tn.isEmpty() || !(tn.contains(want) || want.contains(tn))) continue;
                double score = 0;
                double d = o.optDouble("duration", -1);
                if (durationSec > 0 && d > 0) {
                    double diff = Math.abs(d - durationSec);
                    if (diff > 20) continue; // farkli surum
                    score -= diff;
                }
                if (!isNull(syn)) score += 15;
                String an = norm(o.optString("artistName", ""));
                String wa = norm(g[0]);
                boolean artistOk = !wa.isEmpty() && !an.isEmpty() && (an.contains(wa) || wa.contains(an));
                // Yanlis sarkinin sozleri hic soz olmamasindan kotu: sanatci tutmali
                if (!artistOk && (!g[2].isEmpty() || !tn.equals(want))) continue;
                if (artistOk) score += 6;
                if (score > bestScore) {
                    bestScore = score;
                    best = o;
                }
            }
            if (best != null) return parse(best);
        }
        if (last != null && urls.size() > 0) throw last;
        return new Lyrics();
    }

    /** Kucuk harf, Turkce harfler ve aksanlar sade, sadece harf/rakam. */
    static String norm(String s) {
        String t = s.toLowerCase(new Locale("tr")).replace('ı', 'i');
        t = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t.replaceAll("[^a-z0-9]", "");
    }

    private static boolean isNull(String s) {
        return s == null || s.isEmpty() || s.equals("null");
    }

    static Lyrics parse(JSONObject o) {
        Lyrics l = new Lyrics();
        l.source = o.optString("artistName", "") + " – " + o.optString("trackName", "");
        String syn = o.optString("syncedLyrics", "");
        if (!isNull(syn)) {
            Pattern p = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]");
            for (String raw : syn.split("\n")) {
                Matcher m = p.matcher(raw);
                List<Long> times = new ArrayList<>();
                int end = 0;
                while (m.find()) {
                    times.add((long) (Integer.parseInt(m.group(1)) * 60000L + Double.parseDouble(m.group(2)) * 1000));
                    end = m.end();
                }
                String text = raw.substring(end).trim();
                for (long ms : times) l.synced.add(new Line(ms, text));
            }
            Collections.sort(l.synced, (a, b) -> Long.compare(a.ms, b.ms));
        }
        String pl = o.optString("plainLyrics", "");
        if (!isNull(pl)) l.plain = pl;
        return l;
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", UA);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                return new String(HttpDownloader.readAll(in), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
