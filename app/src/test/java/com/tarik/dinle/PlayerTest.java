package com.tarik.dinle;

import android.app.Notification;

import com.tarik.dinle.core.Track;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Calma sirasi mantigi + bildirim (ses gercekten cozulur, MediaPlayer sahte). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PlayerTest {

    private static void waitUntil(java.util.function.BooleanSupplier cond, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && !cond.getAsBoolean()) {
            Thread.sleep(200);
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS);
        }
    }

    @Test
    public void queueFlow() throws Exception {
        Prefs.setKidLevel(com.tarik.kidcode.KidCode.OFF); // bu test cocuk modu kapali
        ShadowLog.stream = System.out;
        ShadowMediaPlayer.setMediaInfoProvider(ds -> new ShadowMediaPlayer.MediaInfo(234000, 0));
        Player p = Player.get();
        List<Track> list = Arrays.asList(
                new Track("NAHRpEqgcL4", "Kuzu Kuzu", "Tarkan", 234),
                new Track("SCZgGVqVsbY", "Dudu", "Tarkan", 264),
                new Track("cpp69ghR1IM", "Şımarık", "Tarkan", 192));

        p.play(list, 0);
        assertEquals(Player.LOADING, p.state());
        waitUntil(() -> p.state() != Player.LOADING, 20000);
        System.out.println("STATE after play: " + p.state() + " err=" + p.error());
        assertEquals(Player.PLAYING, p.state());

        // Hizmet + bildirim
        ServiceController<PlayerService> sc = Robolectric.buildService(PlayerService.class).create().startCommand(0, 1);
        Notification n = shadowOf(sc.get()).getLastForegroundNotification();
        assertNotNull(n);
        System.out.println("NOTIF: " + n.extras.getString(Notification.EXTRA_TITLE) + " actions=" + n.actions.length);

        p.pause();
        assertEquals(Player.PAUSED, p.state());
        p.resume();
        assertEquals(Player.PLAYING, p.state());

        p.next();
        assertEquals("SCZgGVqVsbY", p.current().id);
        waitUntil(() -> p.state() == Player.PLAYING, 20000);
        assertEquals(Player.PLAYING, p.state());

        p.prev();
        waitUntil(() -> p.state() == Player.PLAYING, 20000);
        System.out.println("after prev: " + p.current().id + " state=" + p.state());

        p.setShuffle(true);
        assertEquals(3, p.queue().size());
        assertEquals(0, p.index());
        p.setShuffle(false);
        assertEquals(3, p.queue().size());

        p.cycleRepeat();
        assertEquals(Player.REPEAT_ALL, p.repeat());
        p.cycleRepeat();
        assertEquals(Player.REPEAT_ONE, p.repeat());
        p.cycleRepeat();

        // Sira sonunda tekrar kapaliyken sonraki yok
        p.jump(2);
        waitUntil(() -> p.state() == Player.PLAYING, 20000);
        // Otomatik calma: son sarkida benzerler eklenmeli
        waitUntil(() -> p.queue().size() > 3, 25000);
        System.out.println("AUTOPLAY queue=" + p.queue().size() + " auto=" + p.queue().get(3).auto + " " + p.queue().get(3).title);
        assertTrue(p.queue().size() > 3 && p.queue().get(3).auto);
        Track extra = new Track("_GOZDXq7I-I", "Yolla", "Tarkan", 286);
        p.playNext(extra);
        assertEquals("_GOZDXq7I-I", p.queue().get(p.index() + 1).id);
        int qn = p.queue().size();
        p.removeAt(p.index() + 1);
        assertEquals(qn - 1, p.queue().size());
        p.move(p.index() + 2, p.index() + 1);
        p.setSpeed(1.5f);
        assertEquals(1.5f, p.speed(), 0.001);
        p.setSpeed(1f);
        p.setSleep(5);
        assertTrue(p.sleepLeft() > 0);
        p.setSleep(0);
        System.out.println("STATS recent=" + Store.get().recentIds().size());

        // Bildirimden "kapat"
        sc.startCommand(0, 2);
        sc.get().onStartCommand(new android.content.Intent("close"), 0, 3);
        ShadowLooper.idleMainLooper();
        System.out.println("after close: state=" + p.state() + " running=" + PlayerService.running);
        assertTrue(!p.isActive());

        // Indirme (Robolectric'te MediaStore yok: hata mesaji vermeli, cokmemeli)
        Downloads.start(list.get(0));
        waitUntil(() -> !Downloads.active("NAHRpEqgcL4"), 20000);
        System.out.println("download active=" + Downloads.active("NAHRpEqgcL4") + " saved=" + Store.get().isSaved("NAHRpEqgcL4"));

        p.clear();
        assertEquals(null, p.current());
    }
}
