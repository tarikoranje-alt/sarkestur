package com.tarik.dinle;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import com.tarik.dinle.core.Track;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Ekranlari acip (cokme var mi diye) goruntulerini kaydeder. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiSmokeTest {

    static void idle() {
        for (int i = 0; i < 5; i++) ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
    }

    static void waitNet(long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(250);
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS);
        }
    }

    static void shot(View v, String name) throws Exception {
        idle();
        if (v.getWidth() == 0) {
            v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        }
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File out = new File(System.getProperty("shots.dir", "/tmp"), name + ".png");
        try (FileOutputStream fo = new FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, fo);
        }
        System.out.println("SHOT " + out);
    }

    static Track t(String id, String title, String artist, long d) {
        return new Track(id, title, artist, d);
    }

    @Test
    public void screens() throws Exception {
        Prefs.setKidLevel(com.tarik.kidcode.KidCode.OFF); // bu test cocuk modu kapali
        // Robolectric'in yerel grafik katmanini ana is parcaciginda isit (arka planda ilk
        // resim cozumu JNI sinif aramasinda cokebiliyor)
        Bitmap warm = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        warm.compress(Bitmap.CompressFormat.JPEG, 80, bo);
        byte[] jpg = bo.toByteArray();
        android.graphics.BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        File wf = new File(System.getProperty("java.io.tmpdir"), "warm.jpg");
        try (FileOutputStream fo = new FileOutputStream(wf)) { fo.write(jpg); }
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = 1;
        android.graphics.BitmapFactory.decodeFile(wf.getPath(), o);
        java.nio.ShortBuffer.allocate(1);

        org.robolectric.shadows.ShadowLog.stream = System.out;
        Context ctx = App.I;
        ctx.getSharedPreferences("ui", 0).edit().putBoolean("dark", false).commit();

        // 1) Bos ana ekran
        ActivityController<MainActivity> c1 = Robolectric.buildActivity(MainActivity.class).setup();
        shot(c1.get().getWindow().getDecorView(), "01-home-empty");
        c1.pause().stop().destroy();

        // Ornek veriler
        List<Track> songs = Arrays.asList(
                t("NAHRpEqgcL4", "TARKAN - Kuzu Kuzu (Official Music Video)", "Tarkan", 234),
                t("SCZgGVqVsbY", "TARKAN - Dudu (Official Music Video)", "Tarkan", 264),
                t("cpp69ghR1IM", "TARKAN - Şımarık (Official Music Video)", "Tarkan", 192),
                t("_GOZDXq7I-I", "TARKAN - Yolla (Official Music Video)", "Tarkan", 286),
                t("VA32zFmy5OQ", "TARKAN En İyi 15 Şarkı - BEST TURKEY POP REMIX SONG 2024 - EN ÇOK İZLENEN",
                        "Nice Music", 6332));
        Store s = Store.get();
        for (int i = songs.size() - 1; i >= 0; i--) s.setSaved(songs.get(i), true);
        Store.Playlist spor = s.createPlaylist("Spor", null);
        s.add(spor, songs.get(1));
        s.add(spor, songs.get(0));
        s.add(spor, songs.get(3));
        s.createPlaylist("Gece yürüyüşü", null);
        s.setFile(songs.get(2), "content://media/external/audio/media/999");
        s.addHistory("tarkan kuzu kuzu");
        s.addHistory("sezen aksu");
        s.addHistory("bir podcast");

        JSONArray q = new JSONArray();
        q.put(songs.get(0).toJson());
        q.put(songs.get(1).toJson());
        ctx.getSharedPreferences("player", 0).edit().putString("q", q.toString())
                .putInt("i", 0).putInt("p", 83000).commit();
        Player.init(App.I);

        // 2) Dolu ana ekran + mini oynatici
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        waitNet(4000);
        shot(a.getWindow().getDecorView(), "02-home");

        // 3) Arama: gecmis
        a.openSearch();
        idle();
        shot(a.getWindow().getDecorView(), "03-search-history");

        // 4) Arama: oneriler (internetten)
        EditText edit = findEdit(a.getWindow().getDecorView());
        edit.setText("tarkan");
        waitNet(3500);
        shot(a.getWindow().getDecorView(), "04-search-suggest");

        // 5) Arama sonuclari
        edit.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitNet(9000);
        shot(a.getWindow().getDecorView(), "05-search-results");
        a.back();
        idle();

        // 6) Kendi listen
        a.openLocal(spor);
        waitNet(1500);
        shot(a.getWindow().getDecorView(), "06-list");
        a.back();
        idle();

        // 7) Buyuk oynatici
        a.openPlayer();
        waitNet(3000);
        shot(a.getWindow().getDecorView(), "07-player");
        a.back();
        idle();

        // 8) Yeni liste penceresi
        Dialogs.newPlaylist(a, null);
        idle();
        Dialog d = ShadowDialog.getLatestDialog();
        shot(d.getWindow().getDecorView(), "08-newlist");
        d.dismiss();

        // 9) Listeye ekle
        Dialogs.addToPlaylist(a, songs.get(0));
        waitNet(1500);
        d = ShadowDialog.getLatestDialog();
        shot(d.getWindow().getDecorView(), "09-addto");
        d.dismiss();
        idle();

        // 10) Snack
        a.toggleSave(songs.get(4));
        idle();
        shot(a.getWindow().getDecorView(), "10-snack");
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);

        // 10b) YouTube listesi sayfasi ve kaydetme
        com.tarik.dinle.core.Yt.PlaylistRef ref = new com.tarik.dinle.core.Yt.PlaylistRef();
        ref.url = "https://www.youtube.com/playlist?list=PLXh0suDe8zdmM2JbDWEG7jXi5GTrKbPo0";
        ref.title = "Tarkan Kuzu kuzu";
        ref.uploader = "Biri";
        a.openRemote(ref);
        waitNet(7000);
        shot(a.getWindow().getDecorView(), "15-remote-list");
        a.saveYtList(ref.url, ref.title, null);
        waitNet(7000);
        Store.Playlist imported = Store.get().bySource(ref.url);
        System.out.println("IMPORTED " + (imported == null ? "null" : imported.name + " " + imported.ids.size()));
        if (imported == null || imported.ids.isEmpty()) throw new AssertionError("liste kaydedilemedi");
        shot(a.getWindow().getDecorView(), "16-remote-saved");
        a.back();
        idle();

        // 11) Karanlik mod
        a.toggleTheme();
        idle();
        c.pause().stop().destroy();
        ActivityController<MainActivity> c3 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity b = c3.get();
        waitNet(1500);
        shot(b.getWindow().getDecorView(), "11-home-dark");
        b.openPlayer();
        waitNet(1500);
        shot(b.getWindow().getDecorView(), "12-player-dark");
        b.back();
        b.openLocal(spor);
        waitNet(1000);
        shot(b.getWindow().getDecorView(), "13-list-dark");
        b.back();
        b.openSearch();
        EditText e2 = findEdit(b.getWindow().getDecorView());
        e2.setText("podcast");
        e2.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitNet(9000);
        shot(b.getWindow().getDecorView(), "14-search-dark");
        c3.pause().stop().destroy();
    }

    static EditText findEdit(View v) {
        if (v instanceof EditText && v.isShown()) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText e = findEdit(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }
}
