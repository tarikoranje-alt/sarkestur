package com.tarik.dinle;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Kucuk resimleri (thumbnail) indirir, bellekte ve diskte saklar. */
public final class Images {
    private Images() { }

    private static final LruCache<String, Bitmap> MEM =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 1024 / 8)) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount() / 1024;
                }
            };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static File dir;

    static void init(Context c) {
        dir = new File(c.getCacheDir(), "img");
        dir.mkdirs();
        POOL.execute(Images::trimDisk);
    }

    public static void load(ImageView iv, String url) {
        load(iv, url, null);
    }

    /** {@code url} yuklenemezse {@code fallback} denenir. */
    public static void load(ImageView iv, String url, String fallback) {
        Object old = iv.getTag(R.id.img_url);
        if (url != null && url.equals(old) && iv.getDrawable() != null) return;
        iv.setTag(R.id.img_url, url);
        if (url == null) {
            iv.setImageDrawable(null);
            return;
        }
        Bitmap b = MEM.get(url);
        if (b != null) {
            iv.setImageBitmap(b);
            return;
        }
        iv.setImageDrawable(null);
        POOL.execute(() -> {
            Bitmap bm = fetch(url);
            if (bm == null && fallback != null) {
                bm = fetch(fallback);
                if (bm != null) MEM.put(url, bm);
            }
            final Bitmap fb = bm;
            if (fb == null) return;
            App.MAIN.post(() -> {
                if (url.equals(iv.getTag(R.id.img_url))) {
                    iv.setAlpha(0f);
                    iv.setImageBitmap(fb);
                    iv.animate().alpha(1f).setDuration(160).start();
                }
            });
        });
    }

    /** Bildirim icin: sonucu ana is parcaciginda verir (bulunamazsa null). */
    public static void get(String url, String fallback, Consumer<Bitmap> cb) {
        Bitmap b = url == null ? null : MEM.get(url);
        if (b != null) {
            cb.accept(b);
            return;
        }
        POOL.execute(() -> {
            Bitmap bm = url == null ? null : fetch(url);
            if (bm == null && fallback != null) bm = fetch(fallback);
            final Bitmap fb = bm;
            App.MAIN.post(() -> cb.accept(fb));
        });
    }

    public static void forget(String url) {
        if (url != null) MEM.remove(url);
    }

    private static final ConcurrentHashMap<String, Object> LOCKS = new ConcurrentHashMap<>();

    /** Ayni resim ayni anda iki kez indirilmesin diye adres basina kilit. */
    private static Bitmap fetch(String url) {
        Object lock = LOCKS.computeIfAbsent(url, k -> new Object());
        try {
            synchronized (lock) {
                return fetchLocked(url);
            }
        } finally {
            LOCKS.remove(url, lock);
        }
    }

    private static Bitmap fetchLocked(String url) {
        Bitmap mem = MEM.get(url);
        if (mem != null) return mem;
        try {
            File f;
            if (url.startsWith("/")) {
                f = new File(url);
            } else {
                f = new File(dir, sha1(url));
                if (!f.exists()) {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(15000);
                    try {
                        if (c.getResponseCode() != 200) return null;
                        File tmp = File.createTempFile("img", ".part", dir);
                        try (InputStream in = c.getInputStream();
                             FileOutputStream out = new FileOutputStream(tmp)) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        }
                        if (!tmp.renameTo(f)) {
                            tmp.delete();
                            if (!f.exists()) return null;
                        }
                    } finally {
                        c.disconnect();
                    }
                } else {
                    f.setLastModified(System.currentTimeMillis());
                }
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 640) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b != null) MEM.put(url, b);
            else {
                android.util.Log.w("Sarkestur", "resim cozulemedi: " + url + " (" + f.length() + " bayt)");
                if (!url.startsWith("/")) f.delete();
            }
            return b;
        } catch (Exception e) {
            android.util.Log.w("Sarkestur", "resim yuklenemedi: " + url, e);
            return null;
        }
    }

    private static String sha1(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** Disk onbellegi 60 MB'i gecerse en eskileri siler. */
    private static void trimDisk() {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        long total = 0;
        for (File f : fs) total += f.length();
        if (total < 60L * 1024 * 1024) return;
        Arrays.sort(fs, Comparator.comparingLong(File::lastModified));
        for (File f : fs) {
            if (total < 40L * 1024 * 1024) break;
            total -= f.length();
            f.delete();
        }
    }
}
