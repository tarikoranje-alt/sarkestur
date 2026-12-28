package com.tarik.dinle;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.widget.EditText;

import com.tarik.dinle.core.Track;
import com.tarik.kidcode.KidCode;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Cocuk modu: ilk kurulumdaki durum, arama/calma/kayitlar suzuluyor, sifre ve kilit. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KidTest {

    private static void pause(long ms) throws Exception {
        UiSmokeTest.waitNet(ms);
    }

    @Test
    public void kidMode() throws Exception {
        ShadowLog.stream = System.out;
        Bitmap warm = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        warm.compress(Bitmap.CompressFormat.PNG, 100, bo);
        android.graphics.BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size());
        java.nio.ShortBuffer.allocate(1);
        App.I.getSharedPreferences("ui", 0).edit().putBoolean("dark", false).commit();
        ShadowMediaPlayer.setMediaInfoProvider(ds -> new ShadowMediaPlayer.MediaInfo(234000, 0));

        // 1) Ilk kurulum: "kilitli" surumde acik, "acik" surumde kapali gelir
        assertEquals(BuildConfig.KID_DEFAULT_ON ? KidCode.COCUK : KidCode.OFF, Prefs.kidLevel());
        android.content.SharedPreferences ayar = App.I.getSharedPreferences("ayarlar", 0);
        ayar.edit().remove("kidLevel").commit();
        Prefs.initKidLevel(false, false);
        assertEquals(KidCode.OFF, Prefs.kidLevel());
        assertTrue(Kid.allowed(new Track("NAHRpEqgcL4", "TARKAN - Kuzu Kuzu (Official Music Video)", "Tarkan", 234)));
        Prefs.initKidLevel(true, true); // bir kez yazilinca surum degisse de ayar korunur
        assertEquals(KidCode.OFF, Prefs.kidLevel());
        ayar.edit().remove("kidLevel").commit();
        Prefs.initKidLevel(false, true); // kilitli telefonun guncellenmesi kilidi kaldirmaz
        assertEquals(KidCode.COCUK, Prefs.kidLevel());
        assertTrue(Kid.on());
        String code = Kid.deviceCode();
        System.out.println("CODE " + KidCode.pretty(code) + " pw=" + Arrays.toString(KidCode.passwords(code)));
        assertNotNull(KidCode.normalize(code));

        // Eskiden kaydedilmis (cocuga uygun olmayan) sarkilar gorunmez
        Track pop = new Track("NAHRpEqgcL4", "TARKAN - Kuzu Kuzu (Official Music Video)", "Tarkan", 234);
        Track ilahi = new Track("x1", "Sevilen İlahi - Allah Allah / Beytullah Kuzu", "Ağlatan İlahiler", 300);
        Store.get().setSaved(pop, true);
        Store.get().setSaved(ilahi, true);
        List<Track> saved = Store.get().savedTracks();
        assertEquals(1, saved.size());
        assertEquals("x1", saved.get(0).id);

        // Engelli sarki calinmaz
        Player p = Player.get();
        p.play(Arrays.asList(pop), 0);
        assertEquals(Player.IDLE, p.state());
        assertTrue(p.queue().isEmpty());

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        pause(1500);
        UiSmokeTest.shot(a.getWindow().getDecorView(), "kid-01-home");

        // 2) Arama: "kuzu kuzu" -> sadece ilahi / cocuk sarkisi
        a.openSearch();
        pause(600);
        EditText e = UiSmokeTest.findEdit(a.getWindow().getDecorView());
        e.setText("kuzu kuzu");
        e.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        pause(12000);
        UiSmokeTest.shot(a.getWindow().getDecorView(), "kid-02-search");
        int n = 0;
        SearchPage sp = (SearchPage) a.top();
        for (Object o : sp.adapter.items) {
            if (o instanceof Track) {
                Track t = (Track) o;
                n++;
                System.out.println("  RESULT " + t.title + " | " + t.artist);
                assertTrue(t.title, Kid.allowed(t));
            }
        }
        System.out.println("RESULTS " + n);
        assertTrue(n >= 5);

        // Izinli bir sonuc calar
        // (canli arama: bazi videolar o an kullanilamiyor olabilir, ilk birkaci denenir)
        int tries = 0;
        for (Object o : new java.util.ArrayList<>(sp.adapter.items)) {
            if (!(o instanceof Track)) continue;
            Track first = (Track) o;
            p.play(Arrays.asList(pop, first), 1);
            assertEquals(1, p.queue().size()); // pop siradan cikti
            UiSmokeTest.waitNet(0);
            long end = System.currentTimeMillis() + 25000;
            while (p.state() == Player.LOADING && System.currentTimeMillis() < end) pause(300);
            System.out.println("PLAY " + first.title + " state=" + p.state() + " err=" + p.error());
            if (p.state() == Player.PLAYING || ++tries == 4) break;
        }
        assertEquals(Player.PLAYING, p.state());
        p.pause();

        // 3) "tarkan": hicbir pop sarki cikmaz
        e.setText("tarkan sımarık");
        e.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        pause(14000);
        for (Object o : sp.adapter.items) {
            if (o instanceof Track) {
                System.out.println("  T-RESULT " + ((Track) o).title + " | " + ((Track) o).artist);
                assertFalse(((Track) o).artist.equalsIgnoreCase("Tarkan"));
            }
        }
        UiSmokeTest.shot(a.getWindow().getDecorView(), "kid-03-search-pop");
        a.back();
        pause(400);

        // 4) Ayarlar + cocuk modu penceresi
        a.openSettings();
        pause(500);
        UiSmokeTest.shot(a.getWindow().getDecorView(), "kid-04-settings");
        Dialogs.kidMode(a, () -> { });
        pause(400);
        Dialog d = ShadowDialog.getLatestDialog();
        UiSmokeTest.shot(d.getWindow().getDecorView(), "kid-05-dialog");
        EditText pw = UiSmokeTest.findEdit(d.getWindow().getDecorView());

        // Yanlis sifre x5 -> kilit
        for (int i = 0; i < 5; i++) {
            pw.setText("111111".equals(KidCode.password(code, 0)) ? "222222" : "111111");
            ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        }
        System.out.println("LOCKED " + Kid.lockedFor() + " err=" + pw.getError());
        assertTrue(Kid.lockedFor() > 0);
        assertEquals(-2, Kid.tryPassword(KidCode.password(code, KidCode.OFF))); // kilitliyken dogru sifre de olmaz
        UiSmokeTest.shot(d.getWindow().getDecorView(), "kid-06-locked");
        assertTrue(Kid.on());

        // Kilit bitti: Yoneticideki "Her sey acik" sifresi cocuk modunu kapatir
        Prefs.setKidFails(0, 0);
        pw.setText(KidCode.password(code, KidCode.OFF));
        ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        pause(300);
        assertFalse(Kid.on());
        assertEquals(2, Store.get().savedTracks().size());

        // Tekrar acmak sifre istemez; "sadece ilahi" sifresi o seviyeye gecirir
        Kid.tighten(KidCode.COCUK);
        assertEquals(KidCode.COCUK, Kid.level());
        assertEquals(KidCode.ILAHI, Kid.tryPassword(KidCode.password(code, KidCode.ILAHI)));
        assertEquals(KidCode.ILAHI, Kid.level());
        assertEquals(KidCode.COCUK, Kid.tryPassword(KidCode.password(code, KidCode.COCUK)));
        a.back();
        pause(500);
        UiSmokeTest.shot(a.getWindow().getDecorView(), "kid-07-home-after");
        c.pause().stop().destroy();
    }
}
