package com.tarik.dinle;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import com.tarik.dinle.core.Gv;
import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sarkilari telefonun Muzik/Dinle klasorune indirir. */
public final class Downloads {
    private Downloads() { }

    public interface Listener {
        void onDownloadsChanged();
    }

    private static final Map<String, Integer> PROGRESS = new HashMap<>(); // id -> 0..100 (-1 = bekliyor)
    private static final Set<String> CANCELLED = new HashSet<>();
    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static long lastNotify;

    public static void addListener(Listener l) {
        if (!LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    private static void changed() {
        for (Listener l : new ArrayList<>(LISTENERS)) l.onDownloadsChanged();
    }

    public static boolean active(String id) {
        return PROGRESS.containsKey(id);
    }

    /** 0..100, ya da -1 (baslamak uzere). */
    public static int progress(String id) {
        Integer p = PROGRESS.get(id);
        return p == null ? -1 : p;
    }

    public static boolean done(String id) {
        return Store.get().fileOf(id) != null;
    }

    public static boolean exists(String file) {
        try (ParcelFileDescriptor pfd = App.I.getContentResolver().openFileDescriptor(Uri.parse(file), "r")) {
            return pfd != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** Indirir; indirilen sarki otomatik olarak Kaydedilenlere de eklenir. */
    public static void start(Track t) {
        if (active(t.id)) return;
        String f = Store.get().fileOf(t.id);
        if (f != null) {
            if (exists(f)) return;
            Store.get().setFile(t, null);
        }
        Store.get().setSaved(t, true);
        PROGRESS.put(t.id, -1);
        CANCELLED.remove(t.id);
        changed();
        final Track track = Store.get().resolve(t);
        POOL.execute(() -> run(track));
    }

    public static void startAll(List<Track> list) {
        int n = 0;
        for (Track t : list) {
            if (done(t.id) || active(t.id)) continue;
            start(t);
            n++;
        }
        App.message(n == 0 ? "Hepsi zaten indirilmiş" : n + " şarkı indiriliyor");
    }

    public static void cancel(String id) {
        CANCELLED.add(id);
    }

    public static void delete(Track t) {
        String f = Store.get().fileOf(t.id);
        if (f == null) return;
        removeFile(Uri.parse(f));
        Store.get().setFile(t, null);
        changed();
    }

    /** MediaStore kaydini ya da (Android 10 oncesi) dosyayi siler. */
    private static void removeFile(Uri uri) {
        try {
            if ("file".equals(uri.getScheme())) new File(uri.getPath()).delete();
            else App.I.getContentResolver().delete(uri, null, null);
        } catch (Exception ignored) {
        }
    }

    private static final boolean MEDIASTORE = android.os.Build.VERSION.SDK_INT >= 29;

    /** Android 10 oncesi: izin gerektirmeyen uygulama muzik klasoru (Android/data/.../Music/Şarkestur). */
    private static Uri legacyFile(String name) throws Exception {
        File base = App.I.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (base == null) base = new File(App.I.getFilesDir(), "Music");
        File dir = new File(base, "Şarkestur");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("Klasör oluşturulamadı");
        File f = new File(dir, name);
        int dot = name.lastIndexOf('.');
        for (int n = 2; f.exists(); n++) f = new File(dir, name.substring(0, dot) + " (" + n + ")" + name.substring(dot));
        return Uri.fromFile(f);
    }

    private static void run(Track t) {
        ContentResolver cr = App.I.getContentResolver();
        Uri uri = null;
        try {
            Yt.Audio a = AudioCache.get(t.id);
            String name = fileName(t.title) + "." + a.ext;
            if (MEDIASTORE) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, a.mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Şarkestur");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
            } else {
                uri = legacyFile(name);
            }
            if (uri == null) throw new Exception("Dosya oluşturulamadı");
            Gv.Progress progress = (done, total) -> {
                final int pct = (int) (done * 100 / Math.max(1, total));
                long now = System.currentTimeMillis();
                if (now - lastNotify > 250 || done == total) {
                    lastNotify = now;
                    App.MAIN.post(() -> {
                        if (PROGRESS.containsKey(t.id)) {
                            PROGRESS.put(t.id, pct);
                            changed();
                        }
                    });
                }
                return !CANCELLED.contains(t.id);
            };
            try (OutputStream os = cr.openOutputStream(uri, "wt")) {
                try {
                    Gv.download(a, os, progress);
                } catch (Gv.ExpiredException e) {
                    // Baglantinin suresi dolmus: yenisini al, bastan yaz
                    a = AudioCache.refreshHq(t.id);
                    try (OutputStream os2 = cr.openOutputStream(uri, "wt")) {
                        Gv.download(a, os2, progress);
                    }
                }
            }
            if (MEDIASTORE) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                cr.update(uri, done, null, null);
            }
            final String file = uri.toString();
            App.MAIN.post(() -> {
                PROGRESS.remove(t.id);
                Store.get().setFile(t, file);
                changed();
            });
        } catch (Exception e) {
            if (uri != null) removeFile(uri);
            final boolean cancelled = CANCELLED.contains(t.id);
            App.MAIN.post(() -> {
                PROGRESS.remove(t.id);
                changed();
                if (!cancelled) App.message("“" + t.title + "” indirilemedi: " + App.friendly(e));
            });
        }
    }

    private static String fileName(String title) {
        String s = title == null ? "sarki" : title.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", " ").trim();
        if (s.length() > 90) s = s.substring(0, 90).trim();
        return s.isEmpty() ? "sarki" : s;
    }
}
