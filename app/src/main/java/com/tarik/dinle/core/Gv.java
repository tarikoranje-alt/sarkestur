package com.tarik.dinle.core;

import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicLong;

/**
 * googlevideo.com'dan parca parca (Range) veri ceker. NewPipe'in yaptigi gibi:
 * POST + "x\0" govdesi, istek numarasi (rn) ve istemciye uygun User-Agent.
 */
public final class Gv {
    private Gv() { }

    private static final AtomicLong RN = new AtomicLong(1);
    private static final byte[] POST_BODY = {0x78, 0};

    /** Sunucu 403/410 dondu: baglanti suresi doldu, yeniden cozumlemek gerek. */
    public static final class ExpiredException extends IOException {
        public ExpiredException(String m) { super(m); }
    }

    public static HttpURLConnection open(String url, long start, long endInclusive) throws IOException {
        String u = url.contains("&rn=") ? url : url + "&rn=" + RN.getAndIncrement();
        boolean post = true;
        HttpURLConnection c = null;
        int code = 0;
        for (int redirects = 0; redirects < 6; redirects++) {
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", YoutubeParsingHelper.isVisionOsStreamingUrl(url)
                    ? YoutubeParsingHelper.getVisionOsUserAgent(null) : HttpDownloader.USER_AGENT);
            c.setRequestProperty("Accept-Encoding", "identity");
            c.setRequestProperty("Range", "bytes=" + start + "-" + (endInclusive >= 0 ? endInclusive : ""));
            if (post) {
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(POST_BODY.length);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(POST_BODY);
                }
            }
            code = c.getResponseCode();
            if (code >= 300 && code <= 308 && code != 304) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("HTTP " + code + " (Location yok)");
                u = new URL(new URL(u), loc).toString();
                if (code != 307 && code != 308) post = false; // 301/302/303: GET ile devam
                continue;
            }
            break;
        }
        if (code == 403 || code == 410 || code == 401) {
            c.disconnect();
            throw new ExpiredException("HTTP " + code);
        }
        if (code != 200 && code != 206) {
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        if (code == 200 && start > 0) {
            // Sunucu araligi yok saydi: basini atla
            InputStream in = c.getInputStream();
            long skipped = 0;
            byte[] tmp = new byte[16384];
            while (skipped < start) {
                int n = in.read(tmp, 0, (int) Math.min(tmp.length, start - skipped));
                if (n < 0) break;
                skipped += n;
            }
        }
        return c;
    }

    /** [start, start+len) araligini okur; dosya sonuna gelinirse daha az doner. */
    public static byte[] fetch(String url, long start, int len) throws IOException {
        return fetch(url, start, len, null);
    }

    /** {@code active} verilirse acik baglanti oraya konur; disaridan disconnect() ile kesilebilir. */
    public static byte[] fetch(String url, long start, int len,
                               java.util.Set<HttpURLConnection> active) throws IOException {
        HttpURLConnection c = open(url, start, start + len - 1);
        if (active != null) active.add(c);
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[len];
            int got = 0;
            while (got < len) {
                int n = in.read(buf, got, len - got);
                if (n < 0) break;
                got += n;
            }
            if (got == len) return buf;
            byte[] out = new byte[got];
            System.arraycopy(buf, 0, out, 0, got);
            return out;
        } finally {
            if (active != null) active.remove(c);
            c.disconnect();
        }
    }

    /** Toplam boyutu ogrenir (Content-Range basligindan). */
    public static long probeLength(String url) throws IOException {
        HttpURLConnection c = open(url, 0, 0);
        try {
            String cr = c.getHeaderField("Content-Range");
            if (cr != null && cr.contains("/")) {
                String total = cr.substring(cr.lastIndexOf('/') + 1).trim();
                if (!total.equals("*")) return Long.parseLong(total);
            }
            return c.getContentLengthLong();
        } finally {
            c.disconnect();
        }
    }

    public interface Progress {
        /** false donerse indirme iptal edilir. */
        boolean onProgress(long done, long total);
    }

    /** Tum dosyayi 1 MB'lik parcalar halinde {@code out}'a yazar. */
    public static void download(Yt.Audio a, OutputStream out, Progress p) throws IOException {
        long total = a.length > 0 ? a.length : probeLength(a.url);
        final int chunk = 1024 * 1024;
        long pos = 0;
        while (pos < total) {
            int len = (int) Math.min(chunk, total - pos);
            byte[] data = null;
            IOException last = null;
            for (int attempt = 0; attempt < 3 && data == null; attempt++) {
                try {
                    data = fetch(a.url, pos, len);
                } catch (ExpiredException e) {
                    throw e;
                } catch (IOException e) {
                    last = e;
                    try { Thread.sleep(800L * (attempt + 1)); } catch (InterruptedException ie) { throw new IOException(ie); }
                }
            }
            if (data == null) throw last;
            if (data.length == 0) throw new IOException("Bos yanit");
            out.write(data);
            pos += data.length;
            if (p != null && !p.onProgress(pos, total)) throw new IOException("Iptal edildi");
        }
    }
}
