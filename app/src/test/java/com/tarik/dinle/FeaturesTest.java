package com.tarik.dinle;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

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
import org.robolectric.shadows.ShadowLog;

import java.util.Arrays;
import java.util.List;

import static com.tarik.dinle.UiSmokeTest.idle;
import static com.tarik.dinle.UiSmokeTest.shot;
import static com.tarik.dinle.UiSmokeTest.t;
import static com.tarik.dinle.UiSmokeTest.waitNet;

/** Yeni ozelliklerin ekranlari. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FeaturesTest {

    static void warm() throws Exception {
        Bitmap w = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        w.compress(Bitmap.CompressFormat.JPEG, 80, bo);
        byte[] jpg = bo.toByteArray();
        android.graphics.BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        java.io.File wf = new java.io.File(System.getProperty("java.io.tmpdir"), "warm2.jpg");
        try (java.io.FileOutputStream fo = new java.io.FileOutputStream(wf)) { fo.write(jpg); }
        android.graphics.BitmapFactory.decodeFile(wf.getPath());
        java.nio.ShortBuffer.allocate(1);
    }

    static View findText(View v, String text) {
        if (v instanceof TextView && text.equals(((TextView) v).getText().toString()) && v.isShown()) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findText(g.getChildAt(i), text);
                if (r != null) return r;
            }
        }
        return null;
    }

    static void click(View root, String text) {
        View v = findText(root, text);
        if (v == null) throw new AssertionError("bulunamadi: " + text);
        while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
        if (v == null) throw new AssertionError("tiklanamaz: " + text);
        v.performClick();
    }

    static ListView findList(View v) {
        if (v instanceof ListView && v.isShown()) return (ListView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ListView r = findList(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    static void dialogShot(String name) throws Exception {
        idle();
        Dialog d = ShadowDialog.getLatestDialog();
        shot(d.getWindow().getDecorView(), name);
        d.dismiss();
        idle();
    }

    @Test
    public void screens() throws Exception {
        Prefs.setKidLevel(com.tarik.kidcode.KidCode.OFF); // bu test cocuk modu kapali
        warm();
        ShadowLog.stream = System.out;
        Context ctx = App.I;
        ctx.getSharedPreferences("ui", 0).edit().putBoolean("dark", false).commit();
        List<Track> songs = Arrays.asList(
                t("NAHRpEqgcL4", "TARKAN - Kuzu Kuzu (Official Music Video)", "Tarkan", 234),
                t("SCZgGVqVsbY", "TARKAN - Dudu (Official Music Video)", "Tarkan", 264),
                t("cpp69ghR1IM", "TARKAN - Şımarık (Official Music Video)", "Tarkan", 192),
                t("_GOZDXq7I-I", "TARKAN - Yolla (Official Music Video)", "Tarkan", 286));
        Store s = Store.get();
        for (Track x : songs) x.artistUrl = "https://www.youtube.com/channel/UCnxZBLfmnZwjh8vSg6Kt-Dg";
        for (int i = songs.size() - 1; i >= 0; i--) s.setSaved(songs.get(i), true);
        s.createPlaylist("Spor", null);
        for (int i = songs.size() - 1; i >= 0; i--) s.addRecent(songs.get(i));
        s.addListen(songs.get(0), 1260);
        s.addListen(songs.get(1), 840);
        s.addListen(songs.get(2), 300);
        for (int k = 0; k < 6; k++) s.countPlay(songs.get(0));
        JSONArray q = new JSONArray();
        for (Track x : songs) q.put(x.toJson());
        ctx.getSharedPreferences("player", 0).edit().putString("q", q.toString())
                .putInt("i", 0).putInt("p", 62000).commit();
        Player.init(App.I);

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        View root = a.getWindow().getDecorView();
        waitNet(3000);
        shot(root, "21-home");
        ListView home = findList(root);
        home.setSelection(home.getCount() - 1);
        waitNet(800);
        shot(root, "22-home-library");

        a.openSearch();
        idle();
        EditText e = UiSmokeTest.findEdit(root);
        e.setText("tarkan");
        waitNet(1000);
        e.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitNet(6000);
        click(root, "Şarkılar");
        waitNet(6000);
        shot(root, "23-search-songs");
        click(root, "Sanatçılar");
        waitNet(6000);
        shot(root, "24-search-artists");
        a.back();
        idle();

        a.openArtist("https://www.youtube.com/channel/UCnxZBLfmnZwjh8vSg6Kt-Dg", "Tarkan");
        waitNet(9000);
        shot(root, "25-artist");
        a.back();
        idle();

        a.openPlayer();
        waitNet(3000);
        shot(root, "26-player");
        click(root, "Sözler");
        waitNet(5000);
        shot(root, "27-lyrics");
        click(root, "Sözler");
        idle();

        Sheets.queue(a);
        dialogShot("28-queue");
        Sheets.sleep(a);
        dialogShot("29-sleep");
        Player.get().setSleep(30);
        Player.get().setSpeed(1.25f);
        Sheets.speed(a);
        dialogShot("30-speed");
        Sheets.equalizer(a);
        dialogShot("31-eq");
        idle();
        shot(root, "32-player-tools");
        a.back();
        idle();

        a.openSettings();
        idle();
        shot(root, "33-settings");
        a.back();
        a.openStats();
        waitNet(1500);
        shot(root, "34-stats");
        a.back();
        idle();

        // Podcast: uzun bolum -> 15 sn dugmeleri
        Player.get().setSleep(0);
        Player.get().setSpeed(1f);
        Track pod = t("0LBnbASl1lk", "Joe Rogan Experience #2581 - Protect Our Parks 18", "PowerfulJRE", 13289);
        JSONArray q2 = new JSONArray();
        q2.put(pod.toJson());
        ctx.getSharedPreferences("player", 0).edit().putString("q", q2.toString())
                .putInt("i", 0).putInt("p", 1830000).commit();
        c.pause().stop().destroy();
        Player.init(App.I);
        ctx.getSharedPreferences("ui", 0).edit().putBoolean("dark", true).commit();
        ActivityController<MainActivity> c2 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity b = c2.get();
        View r2 = b.getWindow().getDecorView();
        waitNet(2000);
        shot(r2, "35-home-dark");
        b.openPlayer();
        waitNet(3000);
        shot(r2, "36-podcast-dark");
        c2.pause().stop().destroy();
    }
}
