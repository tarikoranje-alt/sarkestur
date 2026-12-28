package com.tarik.sarkestur;

import com.tarik.dinle.core.Gv;
import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sarkilari ~/Music/Şarkestur klasorune indirir; hangi sarkinin nerede oldugunu hatirlar. */
final class Downloads {
    private Downloads() { }

    /** id -> dosya yolu */
    static final Map<String, String> DONE = new ConcurrentHashMap<>();
    /** id -> yuzde (0..100) */
    static final Map<String, Integer> ACTIVE = new ConcurrentHashMap<>();
    /** id -> son hata */
    static final Map<String, String> FAILED = new ConcurrentHashMap<>();

    static File registry() {
        return new File(Server.dataDir, "downloads.json");
    }

    static void loadRegistry() {
        try {
            File f = registry();
            if (!f.exists()) return;
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            for (String k : o.keySet()) DONE.put(k, o.getString(k));
        } catch (Exception e) {
            System.err.println("indirme kaydi okunamadi: " + e);
        }
    }

    static synchronized void saveRegistry() {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, String> e : DONE.entrySet()) o.put(e.getKey(), e.getValue());
            File tmp = new File(Server.dataDir, "downloads.json.tmp");
            Files.write(tmp.toPath(), o.toString(1).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), registry().toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("indirme kaydi yazilamadi: " + e);
        }
    }

    static File file(String id) {
        if (id == null) return null;
        String p = DONE.get(id);
        if (p == null) return null;
        File f = new File(p);
        return f.isFile() ? f : null;
    }

    static JSONObject status() {
        JSONObject done = new JSONObject();
        for (Map.Entry<String, String> e : DONE.entrySet()) {
            if (new File(e.getValue()).isFile()) done.put(e.getKey(), e.getValue());
        }
        JSONObject active = new JSONObject();
        for (Map.Entry<String, Integer> e : ACTIVE.entrySet()) active.put(e.getKey(), e.getValue());
        JSONObject failed = new JSONObject();
        for (Map.Entry<String, String> e : FAILED.entrySet()) failed.put(e.getKey(), e.getValue());
        return new JSONObject().put("done", done).put("active", active).put("failed", failed)
                .put("folder", Server.musicDir.getPath());
    }

    static void start(Track t) {
        if (file(t.id) != null || ACTIVE.containsKey(t.id)) return;
        ACTIVE.put(t.id, 0);
        FAILED.remove(t.id);
        Server.POOL.execute(() -> {
            File part = null;
            try {
                Yt.Audio a = Yt.resolve(t.id, false, false);
                Server.musicDir.mkdirs();
                String base = safe(t.title == null || t.title.isEmpty() ? a.info.title : t.title);
                File out = new File(Server.musicDir, base + "." + a.ext);
                if (out.exists()) out = new File(Server.musicDir, base + " [" + t.id + "]." + a.ext);
                part = new File(out.getPath() + ".part");
                try (OutputStream os = new BufferedOutputStream(new FileOutputStream(part))) {
                    Gv.download(a, os, (done, total) -> {
                        ACTIVE.put(t.id, total > 0 ? (int) (done * 100 / total) : 0);
                        return ACTIVE.containsKey(t.id);
                    });
                }
                Files.move(part.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                DONE.put(t.id, out.getAbsolutePath());
                saveRegistry();
            } catch (Exception e) {
                if (part != null) part.delete();
                FAILED.put(t.id, Server.msg(e));
                System.err.println("indirilemedi " + t.id + ": " + e);
            } finally {
                ACTIVE.remove(t.id);
            }
        });
    }

    static void delete(String id) {
        if (id == null) return;
        ACTIVE.remove(id); // suren indirme kendini iptal eder
        String p = DONE.remove(id);
        if (p != null) {
            new File(p).delete();
            saveRegistry();
        }
    }

    static String safe(String s) {
        String r = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (r.startsWith(".")) r = "_" + r;
        if (r.length() > 120) r = r.substring(0, 120).trim();
        return r.isEmpty() ? "şarkı" : r;
    }
}
