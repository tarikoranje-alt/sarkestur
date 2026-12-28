package com.tarik.dinle;

import android.app.Notification;
import android.graphics.Bitmap;
import android.os.Build;
import android.widget.EditText;

import com.tarik.dinle.core.Track;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** minSdk 24: eski Android surumlerinde (7 ve 11) acilis, arama, calma, bildirim ve indirme cokmuyor mu. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w393dp-h873dp-xxhdpi")
public class CompatTest {

    private static void waitUntil(java.util.function.BooleanSupplier cond, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && !cond.getAsBoolean()) {
            Thread.sleep(200);
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS);
        }
    }

    @Test
    @Config(sdk = 30)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void android11() throws Exception {
        run(true);
    }

    @Test
    @Config(sdk = 24)
    public void android7() throws Exception {
        run(false);
    }

    private void run(boolean shots) throws Exception {
        Prefs.setKidLevel(com.tarik.kidcode.KidCode.OFF); // bu test cocuk modu kapali
        ShadowLog.stream = System.out;
        String tag = "compat-api" + Build.VERSION.SDK_INT + "-";
        System.out.println("SDK_INT=" + Build.VERSION.SDK_INT);
        if (shots) {
            Bitmap warm = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            warm.compress(Bitmap.CompressFormat.PNG, 100, bo);
            android.graphics.BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size());
            java.nio.ShortBuffer.allocate(1);
        }
        ShadowMediaPlayer.setMediaInfoProvider(ds -> new ShadowMediaPlayer.MediaInfo(234000, 0));
        List<Track> songs = Arrays.asList(
                new Track("NAHRpEqgcL4", "TARKAN - Kuzu Kuzu (Official Music Video)", "Tarkan", 234),
                new Track("cpp69ghR1IM", "TARKAN - Şımarık (Official Music Video)", "Tarkan", 192));
        for (Track t : songs) Store.get().setSaved(t, true);

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        waitUntil(() -> false, 2500);
        if (shots) UiSmokeTest.shot(a.getWindow().getDecorView(), tag + "1-home");

        // Arama + klavye ac/kapa (Android 11 oncesi InputMethodManager yolu)
        a.openSearch();
        waitUntil(() -> false, 800);
        EditText e = UiSmokeTest.findEdit(a.getWindow().getDecorView());
        a.showKeyboard(e);
        a.hideKeyboard();
        e.setText("tarkan");
        e.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitUntil(() -> false, 8000);
        if (shots) UiSmokeTest.shot(a.getWindow().getDecorView(), tag + "2-search");
        a.onBackPressed();

        // Calma + bildirim hizmeti (bildirim kanali / eski Notification.Builder, ses odagi)
        Player p = Player.get();
        p.play(songs, 0);
        waitUntil(() -> p.state() != Player.LOADING, 25000);
        System.out.println("STATE " + p.state() + " err=" + p.error());
        assertEquals(Player.PLAYING, p.state());
        ServiceController<PlayerService> sc = Robolectric.buildService(PlayerService.class).create().startCommand(0, 1);
        Notification n = shadowOf(sc.get()).getLastForegroundNotification();
        assertNotNull(n);
        waitUntil(() -> false, 1500);
        if (shots) {
            a.openPlayer();
            waitUntil(() -> false, 1500);
            UiSmokeTest.shot(a.getWindow().getDecorView(), tag + "3-player");
            a.onBackPressed();
        }
        a.openSettings();
        waitUntil(() -> false, 500);
        if (shots) UiSmokeTest.shot(a.getWindow().getDecorView(), tag + "4-settings");
        a.onBackPressed();
        PlayerWidget.update(App.I, p, null);
        p.pause();

        // Indirme: Android 10 oncesi uygulamanin kendi Music klasorune dosya olarak
        if (Build.VERSION.SDK_INT < 29) {
            Track t = songs.get(1);
            Downloads.start(t);
            waitUntil(() -> !Downloads.active(t.id), 60000);
            String f = Store.get().fileOf(t.id);
            System.out.println("DOWNLOADED " + f);
            assertNotNull(f);
            File file = new File(android.net.Uri.parse(f).getPath());
            System.out.println("SIZE " + file.length());
            assertTrue(file.length() > 100_000);
            assertTrue(Downloads.exists(f));
            Downloads.delete(t);
            assertTrue(!file.exists());
        }
        c.pause().stop().destroy();
    }
}
