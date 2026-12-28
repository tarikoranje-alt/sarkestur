package com.tarik.dinle;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/** Muzik arka planda (ekran kapaliyken) calmaya devam etsin diye on plan hizmeti. */
public class PlayerService extends Service {
    static volatile boolean running;
    private static PlayerService instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        running = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Player p = Player.get();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(Player.NOTIF_ID, p.buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(Player.NOTIF_ID, p.buildNotification());
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String a = intent != null ? intent.getAction() : null;
        if (a != null) {
            switch (a) {
                case "toggle": p.toggle(); break;
                case "next": p.next(); break;
                case "prev": p.prev(); break;
                case "close": p.stop(); return START_NOT_STICKY;
            }
        }
        if (p.current() == null) shutdown();
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Uygulama son kullanilanlardan kaydirilinca: calmiyorsa kapat
        if (!Player.get().isActive()) Player.get().stop();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        running = false;
        instance = null;
        super.onDestroy();
    }

    static void shutdown() {
        PlayerService s = instance;
        if (s != null) {
            s.stopForeground(STOP_FOREGROUND_REMOVE);
            s.stopSelf();
        }
        running = false;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
