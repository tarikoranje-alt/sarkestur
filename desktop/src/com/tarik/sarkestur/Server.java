package com.tarik.sarkestur;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tarik.dinle.core.Gv;
import com.tarik.dinle.core.Lyrics;
import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Sarkestur masaustu: yerel (127.0.0.1) HTTP sunucusu. Arayuz (web/) buradan sunulur;
 * YouTube aramasi, ses akisi (googlevideo vekili), indirme, sozler ve kitaplik kaydi.
 */
public final class Server {
    static final String VERSION = "1.2";

    static File dataDir, cacheDir, musicDir;
    static String token;
    static int port;

    static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "sarkestur");
        t.setDaemon(true);
        return t;
    });

    public static void main(String[] args) throws Exception {
        boolean open = true;
        int wantPort = 0;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--no-open")) open = false;
            else if (args[i].equals("--port") && i + 1 < args.length) wantPort = Integer.parseInt(args[++i]);
        }
        System.setProperty("java.net.preferIPv4Stack", "true");
        setupDirs();
        Yt.init();
        byte[] rnd = new byte[18];
        new SecureRandom().nextBytes(rnd);
        token = hex(rnd);

        HttpServer http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), wantPort), 64);
        http.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "http");
            t.setDaemon(true);
            return t;
        }));
        http.createContext("/", Server::handle);
        http.start();
        port = http.getAddress().getPort();
        String url = "http://127.0.0.1:" + port + "/?k=" + token;
        System.out.println("SARKESTUR " + port + " " + token);
        System.out.flush();
        if (open) openExternal(url);
        // Arayuz (pencere) kapaninca stdin kapanir: biz de kapanalim
        if (!open) {
            Thread w = new Thread(() -> {
                try {
                    while (System.in.read() >= 0) { /* bekle */ }
                } catch (IOException ignored) {
                }
                Downloads.saveRegistry();
                System.exit(0);
            }, "stdin-watch");
            w.setDaemon(true);
            w.start();
        }
        Thread.currentThread().join();
    }

    static void setupDirs() {
        String home = System.getProperty("user.home");
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("linux")) {
            String xd = System.getenv("XDG_DATA_HOME");
            String xc = System.getenv("XDG_CACHE_HOME");
            dataDir = new File(xd != null && !xd.isEmpty() ? xd : home + "/.local/share", "sarkestur");
            cacheDir = new File(xc != null && !xc.isEmpty() ? xc : home + "/.cache", "sarkestur");
        } else {
            dataDir = new File(home, ".sarkestur");
            cacheDir = new File(dataDir, "cache");
        }
        String testMusic = System.getenv("SARKESTUR_MUSIC");
        musicDir = testMusic != null ? new File(testMusic) : new File(xdgMusic(home), "Şarkestur");
        dataDir.mkdirs();
        new File(cacheDir, "img").mkdirs();
        Downloads.loadRegistry();
    }

    /** ~/.config/user-dirs.dirs icindeki XDG_MUSIC_DIR (Turkce sistemde ~/Müzik olabilir). */
    static File xdgMusic(String home) {
        File f = new File(home, ".config/user-dirs.dirs");
        try {
            for (String line : Files.readAllLines(f.toPath())) {
                line = line.trim();
                if (line.startsWith("XDG_MUSIC_DIR=")) {
                    String v = line.substring(14).replace("\"", "").replace("$HOME", home);
                    if (!v.isEmpty() && !v.equals(home) && !v.equals(home + "/")) return new File(v);
                }
            }
        } catch (Exception ignored) {
        }
        return new File(home, "Music");
    }

    /* ================================================================ yonlendirme */

    static void handle(HttpExchange ex) {
        try {
            String host = ex.getRequestHeaders().getFirst("Host");
            if (host == null || !(host.equals("127.0.0.1:" + port) || host.equals("localhost:" + port))) {
                send(ex, 403, "text/plain", "host".getBytes());
                return;
            }
            String path = ex.getRequestURI().getRawPath();
            Map<String, String> q = query(ex.getRequestURI().getRawQuery());

            // Giris: ?k=TOKEN -> cerez (SameSite=Strict: baska siteler bu sunucuya istek atamaz)
            if (path.equals("/") && token.equals(q.get("k"))) {
                ex.getResponseHeaders().add("Set-Cookie", "k=" + token + "; Path=/; HttpOnly; SameSite=Strict");
                ex.getResponseHeaders().add("Location", "/");
                send(ex, 302, "text/plain", new byte[0]);
                return;
            }
            boolean authed = token.equals(cookie(ex, "k"));
            if (!authed) {
                send(ex, 403, "text/html; charset=utf-8",
                        "<meta charset=utf-8><p style='font:16px sans-serif;padding:40px'>Şarkestur'u uygulama simgesinden aç.</p>"
                                .getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (path.startsWith("/api/")) {
                api(ex, path.substring(5), q);
            } else if (path.equals("/stream")) {
                Stream.serve(ex, q.get("id"), "1".equals(q.get("low")));
            } else if (path.equals("/img")) {
                Images.serve(ex, q.get("u"));
            } else {
                Static.serve(ex, path);
            }
        } catch (Throwable t) {
            if (!(t instanceof IOException)) System.err.println("hata " + ex.getRequestURI().getPath() + ": " + t);
            try {
                sendJson(ex, 500, new JSONObject().put("error", msg(t)));
            } catch (Throwable ignored) {
            }
        } finally {
            ex.close();
        }
    }

    static final Map<String, Object> PAGES = java.util.Collections.synchronizedMap(new LinkedHashMap<String, Object>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object> e) {
            return size() > 60;
        }
    });
    static final AtomicLong PAGE_IDS = new AtomicLong(1);

    static String keep(Object page) {
        String k = "p" + PAGE_IDS.getAndIncrement();
        PAGES.put(k, page);
        return k;
    }

    /** Sanatci sayfasi icin sarki aramasi (sadece sarkilar dondurur). */
    static final class SongsPage {
        final Yt.SearchPage page;

        SongsPage(Yt.SearchPage page) {
            this.page = page;
        }
    }

    static final Map<String, JSONObject> LYRICS = new ConcurrentHashMap<>();

    static void api(HttpExchange ex, String name, Map<String, String> q) throws Exception {
        switch (name) {
            case "hello": {
                sendJson(ex, 200, new JSONObject().put("version", VERSION)
                        .put("music", musicDir.getPath()).put("data", dataDir.getPath()));
                return;
            }
            case "library": {
                File f = new File(dataDir, "library.json");
                if (ex.getRequestMethod().equals("PUT") || ex.getRequestMethod().equals("POST")) {
                    byte[] body = readBody(ex, 64 << 20);
                    new JSONObject(new String(body, StandardCharsets.UTF_8)); // gecerli mi
                    File tmp = new File(dataDir, "library.json.tmp");
                    Files.write(tmp.toPath(), body);
                    Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                    sendJson(ex, 200, new JSONObject().put("ok", true));
                } else {
                    byte[] b = f.exists() ? Files.readAllBytes(f.toPath()) : "{}".getBytes();
                    send(ex, 200, "application/json; charset=utf-8", b);
                }
                return;
            }
            case "suggest": {
                JSONArray a = new JSONArray();
                String s = q.getOrDefault("q", "").trim();
                if (!s.isEmpty()) for (String x : Yt.suggestions(s)) a.put(x);
                sendJson(ex, 200, new JSONObject().put("items", a));
                return;
            }
            case "search": {
                String s = q.getOrDefault("q", "").trim();
                String[] link = Yt.parseLink(s);
                if (link != null && link[0].equals("v")) {
                    Yt.Audio a = Stream.audio(link[1], false, false);
                    JSONObject e = new JSONObject().put("track", Json.track(a.info));
                    sendJson(ex, 200, new JSONObject().put("entries", new JSONArray().put(e)).put("link", "v"));
                    return;
                }
                if (link != null && link[0].equals("p")) {
                    sendJson(ex, 200, new JSONObject().put("entries", new JSONArray()).put("link", "p").put("url", link[1]));
                    return;
                }
                String filter = q.getOrDefault("filter", "all");
                boolean ok = false;
                for (String f : Yt.FILTERS) if (f.equals(filter)) ok = true;
                if (!ok) filter = "all";
                Yt.SearchPage p = Yt.search(s, filter);
                sendJson(ex, 200, Json.searchPage(p, p.hasMore() ? keep(p) : null));
                return;
            }
            case "more": {
                Object o = PAGES.get(q.get("token"));
                if (o instanceof SongsPage) {
                    Yt.SearchPage p = Yt.more(((SongsPage) o).page);
                    List<Track> tracks = new java.util.ArrayList<>();
                    for (Yt.Entry e : p.entries) if (e.track != null) tracks.add(e.track);
                    sendJson(ex, 200, new JSONObject().put("tracks", Json.tracks(tracks))
                            .put("more", p.hasMore() ? keep(new SongsPage(p)) : JSONObject.NULL));
                } else if (o instanceof Yt.SearchPage) {
                    Yt.SearchPage p = Yt.more((Yt.SearchPage) o);
                    sendJson(ex, 200, Json.searchPage(p, p.hasMore() ? keep(p) : null));
                } else if (o instanceof Yt.PlaylistPage) {
                    Yt.PlaylistPage p = (Yt.PlaylistPage) o;
                    int before = p.tracks.size();
                    Yt.playlistMore(p);
                    sendJson(ex, 200, new JSONObject().put("tracks", Json.tracks(p.tracks.subList(before, p.tracks.size())))
                            .put("more", p.hasMore() ? q.get("token") : JSONObject.NULL));
                } else if (o instanceof Yt.ArtistPage) {
                    Yt.ArtistPage p = (Yt.ArtistPage) o;
                    int before = p.tracks.size();
                    Yt.artistMore(p);
                    sendJson(ex, 200, new JSONObject().put("tracks", Json.tracks(p.tracks.subList(before, p.tracks.size())))
                            .put("more", p.hasMore() ? q.get("token") : JSONObject.NULL));
                } else {
                    sendJson(ex, 410, new JSONObject().put("error", "Sayfa süresi doldu"));
                }
                return;
            }
            case "playlist": {
                String url = q.get("url");
                boolean all = "1".equals(q.get("all"));
                Yt.PlaylistPage p = all ? Yt.playlistAll(url, 500) : Yt.playlist(url);
                sendJson(ex, 200, new JSONObject().put("title", p.title).put("uploader", p.uploader)
                        .put("thumb", p.thumb).put("url", url).put("tracks", Json.tracks(p.tracks))
                        .put("more", p.hasMore() && !all ? keep(p) : JSONObject.NULL));
                return;
            }
            case "artist": {
                Yt.ArtistPage p = Yt.artist(q.get("url"));
                String aname = p.name == null ? "" : p.name.replaceAll("\\s*-\\s*Topic$", "");
                List<Track> tracks = p.tracks;
                Object more = p.hasMore() ? keep(p) : null;
                if (tracks.isEmpty() && !aname.isEmpty()) {
                    // "Sanatci - Topic" kanallarinda video sekmesi yok: sanatcinin sarkilarini ara
                    Yt.SearchPage sp = Yt.search(aname, "music_songs");
                    tracks = new java.util.ArrayList<>();
                    for (Yt.Entry e : sp.entries) if (e.track != null) tracks.add(e.track);
                    more = sp.hasMore() ? keep(new SongsPage(sp)) : null;
                }
                sendJson(ex, 200, new JSONObject().put("name", aname).put("avatar", p.avatar)
                        .put("banner", p.banner).put("url", p.url).put("subscribers", p.subscribers)
                        .put("tracks", Json.tracks(tracks))
                        .put("more", more == null ? JSONObject.NULL : more));
                return;
            }
            case "related": {
                List<Track> r = Stream.related(q.get("id"));
                sendJson(ex, 200, new JSONObject().put("tracks", Json.tracks(r)));
                return;
            }
            case "prepare": {
                // Siradaki sarkiyi onceden cozumle ve ilk parcasini indir: gecis aninda baslasin
                String id = q.get("id");
                boolean low = "1".equals(q.get("low"));
                if (Downloads.file(id) == null) {
                    POOL.execute(() -> {
                        try {
                            Stream.Resolved r = Stream.resolved(id, low, false);
                            Chunks.prefetch(id, low, 0, r.total);
                        } catch (Exception ignored) {
                        }
                    });
                }
                sendJson(ex, 200, new JSONObject().put("ok", true));
                return;
            }
            case "track": {
                Yt.Audio a = Stream.audio(q.get("id"), false, false);
                sendJson(ex, 200, Json.track(a.info));
                return;
            }
            case "lyrics": {
                String key = q.getOrDefault("id", "") ;
                JSONObject cached = LYRICS.get(key);
                if (cached == null) {
                    long dur = 0;
                    try {
                        dur = Long.parseLong(q.getOrDefault("dur", "0"));
                    } catch (NumberFormatException ignored) {
                    }
                    Lyrics l = Lyrics.find(q.getOrDefault("title", ""), q.getOrDefault("artist", ""), dur);
                    JSONArray lines = new JSONArray();
                    for (Lyrics.Line line : l.synced) lines.put(new JSONObject().put("ms", line.ms).put("text", line.text));
                    cached = new JSONObject().put("synced", lines)
                            .put("plain", l.plain == null ? "" : l.plain)
                            .put("source", l.source == null ? "" : l.source);
                    if (!key.isEmpty()) LYRICS.put(key, cached);
                }
                sendJson(ex, 200, cached);
                return;
            }
            case "download": {
                if (ex.getRequestMethod().equals("POST")) {
                    JSONObject o = new JSONObject(new String(readBody(ex, 1 << 20), StandardCharsets.UTF_8));
                    Downloads.start(Json.trackFrom(o));
                } else if (ex.getRequestMethod().equals("DELETE")) {
                    Downloads.delete(q.get("id"));
                }
                sendJson(ex, 200, Downloads.status());
                return;
            }
            case "downloads": {
                sendJson(ex, 200, Downloads.status());
                return;
            }
            case "reveal": {
                File f = Downloads.file(q.get("id"));
                openExternal((f != null ? f.getParentFile() : musicDir).getAbsolutePath());
                sendJson(ex, 200, new JSONObject().put("ok", true));
                return;
            }
            case "open": {
                String u = q.getOrDefault("url", "");
                if (u.startsWith("https://")) openExternal(u);
                sendJson(ex, 200, new JSONObject().put("ok", true));
                return;
            }
            default:
                sendJson(ex, 404, new JSONObject().put("error", "yok: " + name));
        }
    }

    /* ================================================================ yardimcilar */

    static void openExternal(String what) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] cmd;
        if (os.contains("mac")) cmd = new String[]{"open", what};
        else if (os.contains("win")) cmd = new String[]{"rundll32", "url.dll,FileProtocolHandler", what};
        else cmd = new String[]{"xdg-open", what};
        try {
            new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            System.err.println("acilamadi: " + what);
        }
    }

    static String msg(Throwable t) {
        String m = t.getMessage();
        if (t instanceof java.net.UnknownHostException || t instanceof java.net.ConnectException
                || t instanceof java.net.SocketTimeoutException) return "İnternet bağlantısı yok gibi görünüyor.";
        if (m == null || m.isEmpty()) m = t.getClass().getSimpleName();
        return m.length() > 200 ? m.substring(0, 200) : m;
    }

    static String cookie(HttpExchange ex, String name) {
        List<String> all = ex.getRequestHeaders().get("Cookie");
        if (all == null) return null;
        for (String h : all) {
            for (String part : h.split(";")) {
                String p = part.trim();
                if (p.startsWith(name + "=")) return p.substring(name.length() + 1);
            }
        }
        return null;
    }

    static Map<String, String> query(String raw) {
        Map<String, String> m = new HashMap<>();
        if (raw == null) return m;
        for (String kv : raw.split("&")) {
            int i = kv.indexOf('=');
            String k = i < 0 ? kv : kv.substring(0, i);
            String v = i < 0 ? "" : kv.substring(i + 1);
            m.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return m;
    }

    static byte[] readBody(HttpExchange ex, int max) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > max) throw new IOException("çok büyük");
            }
            return bo.toByteArray();
        }
    }

    static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("Cache-Control", "no-store");
        h.set("X-Content-Type-Options", "nosniff");
        if (ex.getRequestMethod().equals("HEAD")) {
            ex.sendResponseHeaders(code, -1);
            return;
        }
        ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        if (body.length > 0) try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    static void sendJson(HttpExchange ex, int code, JSONObject o) throws IOException {
        send(ex, code, "application/json; charset=utf-8", o.toString().getBytes(StandardCharsets.UTF_8));
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static String sha1(String s) {
        try {
            return hex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    /* ================================================================ JSON */

    static final class Json {
        static JSONObject track(Track t) {
            JSONObject o = new JSONObject();
            o.put("id", t.id);
            o.put("title", t.title == null ? "" : t.title);
            o.put("artist", t.artist == null ? "" : t.artist);
            o.put("duration", t.duration);
            if (t.artistUrl != null) o.put("artistUrl", t.artistUrl);
            return o;
        }

        static Track trackFrom(JSONObject o) {
            Track t = new Track(o.getString("id"), o.optString("title"), o.optString("artist"), o.optLong("duration", -1));
            t.artistUrl = o.optString("artistUrl", null);
            if (!t.id.matches("[A-Za-z0-9_-]{6,20}")) throw new IllegalArgumentException("geçersiz id");
            return t;
        }

        static JSONArray tracks(List<Track> list) {
            JSONArray a = new JSONArray();
            for (Track t : list) a.put(track(t));
            return a;
        }

        static JSONObject searchPage(Yt.SearchPage p, String more) {
            JSONArray a = new JSONArray();
            for (Yt.Entry e : p.entries) {
                JSONObject o = new JSONObject();
                if (e.track != null) o.put("track", track(e.track));
                else if (e.playlist != null) {
                    Yt.PlaylistRef r = e.playlist;
                    o.put("playlist", new JSONObject().put("url", r.url).put("title", r.title)
                            .put("uploader", r.uploader == null ? "" : r.uploader)
                            .put("thumb", r.thumb == null ? "" : r.thumb).put("count", r.count));
                } else if (e.artist != null) {
                    Yt.ArtistRef r = e.artist;
                    o.put("artist", new JSONObject().put("url", r.url).put("name", r.name)
                            .put("avatar", r.avatar == null ? "" : r.avatar).put("subscribers", r.subscribers));
                } else continue;
                a.put(o);
            }
            return new JSONObject().put("entries", a).put("more", more == null ? JSONObject.NULL : more);
        }
    }

    /* ================================================================ ses akisi */

    static final class Stream {
        static final class Resolved {
            Yt.Audio audio;
            long total;
        }

        static final Map<String, Resolved> AUDIO = new ConcurrentHashMap<>();
        static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();
        static final Map<String, List<Track>> RELATED = new ConcurrentHashMap<>();
        static final long MAX_AGE = 4 * 3600_000L;

        static Yt.Audio audio(String id, boolean low, boolean force) throws Exception {
            return resolved(id, low, force).audio;
        }

        static Resolved resolved(String id, boolean low, boolean force) throws Exception {
            if (id == null || !id.matches("[A-Za-z0-9_-]{6,20}")) throw new IllegalArgumentException("geçersiz id");
            String key = id + (low ? ":low" : "");
            synchronized (LOCKS.computeIfAbsent(key, k -> new Object())) {
                Resolved r = AUDIO.get(key);
                if (!force && r != null && System.currentTimeMillis() - r.audio.resolvedAt < MAX_AGE) return r;
                Yt.Audio a = Yt.resolve(id, false, low);
                r = new Resolved();
                r.audio = a;
                r.total = a.length > 0 ? a.length : Gv.probeLength(a.url);
                AUDIO.put(key, r);
                if (a.related != null && !a.related.isEmpty()) RELATED.put(id, a.related);
                Chunks.forget(id);
                return r;
            }
        }

        static List<Track> related(String id) throws Exception {
            List<Track> r = RELATED.get(id);
            if (r != null) return r;
            r = Yt.related(id);
            RELATED.put(id, r);
            return r;
        }

        static void serve(HttpExchange ex, String id, boolean low) throws Exception {
            File local = Downloads.file(id);
            if (local != null) {
                serveFile(ex, local);
                return;
            }
            Resolved r;
            try {
                r = resolved(id, low, false);
            } catch (Exception e) {
                sendJson(ex, 502, new JSONObject().put("error", msg(e)));
                return;
            }
            long total = r.total;
            long[] range = range(ex, total);
            if (range == null) {
                ex.getResponseHeaders().set("Content-Range", "bytes */" + total);
                send(ex, 416, "text/plain", new byte[0]);
                return;
            }
            long start = range[0], end = range[1];
            Headers h = ex.getResponseHeaders();
            h.set("Content-Type", r.audio.mime == null ? "audio/mp4" : r.audio.mime);
            h.set("Accept-Ranges", "bytes");
            h.set("Cache-Control", "no-store");
            boolean partial = ex.getRequestHeaders().getFirst("Range") != null;
            if (partial) h.set("Content-Range", "bytes " + start + "-" + end + "/" + total);
            if (ex.getRequestMethod().equals("HEAD")) {
                h.set("Content-Length", String.valueOf(end - start + 1));
                ex.sendResponseHeaders(partial ? 206 : 200, -1);
                return;
            }
            ex.sendResponseHeaders(partial ? 206 : 200, end - start + 1);
            try (OutputStream os = ex.getResponseBody()) {
                long pos = start;
                while (pos <= end) {
                    int ci = (int) (pos / Chunks.SIZE);
                    byte[] data = Chunks.get(id, low, ci, total);
                    long cStart = (long) ci * Chunks.SIZE;
                    int off = (int) (pos - cStart);
                    int len = (int) Math.min(data.length - off, end - pos + 1);
                    if (len <= 0) throw new IOException("kisa parca");
                    os.write(data, off, len);
                    pos += len;
                    if (cStart + data.length < total) Chunks.prefetch(id, low, ci + 1, total);
                }
            }
        }

        static long[] range(HttpExchange ex, long total) {
            String rh = ex.getRequestHeaders().getFirst("Range");
            long start = 0, end = total - 1;
            if (rh != null && rh.startsWith("bytes=")) {
                String spec = rh.substring(6).split(",")[0].trim();
                int dash = spec.indexOf('-');
                try {
                    if (dash == 0) {
                        long n = Long.parseLong(spec.substring(1));
                        start = Math.max(0, total - n);
                    } else {
                        start = Long.parseLong(spec.substring(0, dash));
                        String e = spec.substring(dash + 1);
                        if (!e.isEmpty()) end = Math.min(total - 1, Long.parseLong(e));
                    }
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            if (start > end || start >= total) return null;
            return new long[]{start, end};
        }

        static void serveFile(HttpExchange ex, File f) throws IOException {
            long total = f.length();
            long[] range = range(ex, total);
            if (range == null) {
                ex.getResponseHeaders().set("Content-Range", "bytes */" + total);
                send(ex, 416, "text/plain", new byte[0]);
                return;
            }
            String n = f.getName().toLowerCase(Locale.ROOT);
            Headers h = ex.getResponseHeaders();
            h.set("Content-Type", n.endsWith(".webm") ? "audio/webm" : n.endsWith(".opus") ? "audio/ogg" : "audio/mp4");
            h.set("Accept-Ranges", "bytes");
            boolean partial = ex.getRequestHeaders().getFirst("Range") != null;
            if (partial) h.set("Content-Range", "bytes " + range[0] + "-" + range[1] + "/" + total);
            long len = range[1] - range[0] + 1;
            if (ex.getRequestMethod().equals("HEAD")) {
                h.set("Content-Length", String.valueOf(len));
                ex.sendResponseHeaders(partial ? 206 : 200, -1);
                return;
            }
            ex.sendResponseHeaders(partial ? 206 : 200, len);
            try (RandomAccessFile raf = new RandomAccessFile(f, "r"); OutputStream os = ex.getResponseBody()) {
                raf.seek(range[0]);
                byte[] buf = new byte[65536];
                long left = len;
                while (left > 0) {
                    int n2 = raf.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n2 < 0) break;
                    os.write(buf, 0, n2);
                    left -= n2;
                }
            }
        }
    }

    /** googlevideo'dan 512 KB'lik parcalar; son parcalar bellekte tutulur (ileri-geri sarma hizli olsun). */
    static final class Chunks {
        static final int SIZE = 512 * 1024;
        static final int MAX = 96; // ~48 MB

        static final Map<String, CompletableFuture<byte[]>> CACHE = java.util.Collections.synchronizedMap(
                new LinkedHashMap<String, CompletableFuture<byte[]>>(16, 0.75f, true) {
                    @Override
                    protected boolean removeEldestEntry(Map.Entry<String, CompletableFuture<byte[]>> e) {
                        return size() > MAX;
                    }
                });

        static String key(String id, boolean low, int ci) {
            return id + (low ? ":low:" : ":") + ci;
        }

        static void forget(String id) {
            synchronized (CACHE) {
                CACHE.keySet().removeIf(k -> k.startsWith(id + ":"));
            }
        }

        static CompletableFuture<byte[]> future(String id, boolean low, int ci, long total) {
            String k = key(id, low, ci);
            synchronized (CACHE) {
                CompletableFuture<byte[]> f = CACHE.get(k);
                if (f != null && !f.isCompletedExceptionally()) return f;
                CompletableFuture<byte[]> nf = CompletableFuture.supplyAsync(() -> {
                    try {
                        return load(id, low, ci, total);
                    } catch (Exception e) {
                        throw new java.util.concurrent.CompletionException(e);
                    }
                }, POOL);
                CACHE.put(k, nf);
                return nf;
            }
        }

        static void prefetch(String id, boolean low, int ci, long total) {
            future(id, low, ci, total);
        }

        static byte[] get(String id, boolean low, int ci, long total) throws IOException {
            try {
                return future(id, low, ci, total).get(60, java.util.concurrent.TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                synchronized (CACHE) {
                    CACHE.remove(key(id, low, ci));
                }
                Throwable c = e.getCause();
                throw c instanceof IOException ? (IOException) c : new IOException(c);
            } catch (Exception e) {
                throw new IOException(e);
            }
        }

        static byte[] load(String id, boolean low, int ci, long total) throws Exception {
            long start = (long) ci * SIZE;
            int len = (int) Math.min(SIZE, total - start);
            Exception last = null;
            for (int attempt = 0; attempt < 4; attempt++) {
                Stream.Resolved r = Stream.resolved(id, low, false);
                try {
                    byte[] b = Gv.fetch(r.audio.url, start, len);
                    if (b.length == 0) throw new IOException("bos yanit");
                    return b;
                } catch (Gv.ExpiredException e) {
                    last = e;
                    Stream.resolved(id, low, true);
                } catch (IOException e) {
                    last = e;
                    Thread.sleep(500L * (attempt + 1));
                }
            }
            throw last;
        }
    }

    /* ================================================================ resimler */

    static final class Images {
        static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();

        static boolean allowed(String host) {
            return host != null && (host.endsWith("ytimg.com") || host.endsWith("ggpht.com")
                    || host.endsWith("googleusercontent.com") || host.endsWith("youtube.com"));
        }

        static void serve(HttpExchange ex, String u) throws Exception {
            if (u == null) {
                send(ex, 400, "text/plain", new byte[0]);
                return;
            }
            URI uri = URI.create(u);
            if (!"https".equals(uri.getScheme()) || !allowed(uri.getHost())) {
                send(ex, 403, "text/plain", new byte[0]);
                return;
            }
            File f = new File(new File(cacheDir, "img"), sha1(u));
            File miss = new File(f.getPath() + ".404");
            if (miss.exists()) {
                send(ex, 404, "text/plain", new byte[0]);
                return;
            }
            synchronized (LOCKS.computeIfAbsent(u, k -> new Object())) {
                if (!f.exists()) {
                    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", com.tarik.dinle.core.HttpDownloader.USER_AGENT);
                    int code = c.getResponseCode();
                    if (code == 404) {
                        miss.createNewFile();
                        c.disconnect();
                        send(ex, 404, "text/plain", new byte[0]);
                        return;
                    }
                    if (code != 200) {
                        c.disconnect();
                        send(ex, 502, "text/plain", new byte[0]);
                        return;
                    }
                    File tmp = new File(f.getPath() + ".part");
                    try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(tmp)) {
                        in.transferTo(os);
                    }
                    Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            LOCKS.remove(u);
            byte[] b = Files.readAllBytes(f.toPath());
            String type = b.length > 4 && b[0] == (byte) 0x89 ? "image/png"
                    : b.length > 12 && b[8] == 'W' && b[9] == 'E' ? "image/webp" : "image/jpeg";
            ex.getResponseHeaders().set("Cache-Control", "max-age=604800");
            ex.getResponseHeaders().set("Content-Type", type);
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(b);
            }
        }
    }

    /* ================================================================ arayuz dosyalari */

    static final class Static {
        static final Map<String, String> TYPES = Map.of(
                "html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8",
                "css", "text/css; charset=utf-8", "png", "image/png", "svg", "image/svg+xml",
                "woff2", "font/woff2", "json", "application/json");

        static void serve(HttpExchange ex, String path) throws IOException {
            if (path.equals("/")) path = "/index.html";
            if (path.contains("..")) {
                send(ex, 400, "text/plain", new byte[0]);
                return;
            }
            byte[] b = null;
            // Gelistirme: SARKESTUR_WEB ortam degiskeni ile diskten
            String dev = System.getenv("SARKESTUR_WEB");
            if (dev != null) {
                File f = new File(dev, path.substring(1));
                if (f.isFile()) b = Files.readAllBytes(f.toPath());
            } else {
                try (InputStream in = Server.class.getResourceAsStream("/web" + path)) {
                    if (in != null) b = in.readAllBytes();
                }
            }
            if (b == null) {
                send(ex, 404, "text/plain", "yok".getBytes());
                return;
            }
            String ext = path.substring(path.lastIndexOf('.') + 1);
            ex.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; script-src 'self'");
            send(ex, 200, TYPES.getOrDefault(ext, "application/octet-stream"), b);
        }
    }
}
