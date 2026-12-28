package com.tarik.dinle;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

import com.tarik.dinle.core.Track;

/** Ana ekran widget'i: kapak, sarki adi, onceki / cal / sonraki. */
public class PlayerWidget extends AppWidgetProvider {
    private static String lastKey;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        lastKey = null;
        Player p = Player.get();
        update(c, p, null);
    }

    static void update(Context c, Player p, Bitmap art) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, PlayerWidget.class));
            if (ids == null || ids.length == 0) return;
            Track t = p == null ? null : p.current();
            boolean active = p != null && p.isActive();
            String key = (t == null ? "-" : t.id + t.title) + active + (art != null);
            if (key.equals(lastKey)) return;
            lastKey = key;
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            v.setTextViewText(R.id.w_title, t == null ? "Şarkestur" : (t.title == null || t.title.isEmpty() ? "Yükleniyor…" : t.title));
            v.setTextViewText(R.id.w_artist, t == null ? "Bir şarkı seç" : t.artist);
            v.setImageViewResource(R.id.w_play, active ? R.drawable.ic_pause : R.drawable.ic_play);
            if (art != null) {
                int w = 264, h = Math.max(1, art.getHeight() * 264 / Math.max(1, art.getWidth()));
                v.setImageViewBitmap(R.id.w_art, Bitmap.createScaledBitmap(art, w, h, true));
            } else {
                v.setImageViewResource(R.id.w_art, R.drawable.widget_art_placeholder);
            }
            v.setOnClickPendingIntent(R.id.w_prev, action(c, "prev"));
            v.setOnClickPendingIntent(R.id.w_play, action(c, "toggle"));
            v.setOnClickPendingIntent(R.id.w_next, action(c, "next"));
            Intent open = new Intent(c, MainActivity.class).putExtra("open_player", t != null)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 7, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            m.updateAppWidget(ids, v);
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent action(Context c, String a) {
        Intent i = new Intent(c, PlayerService.class).setAction(a);
        int code = 100 + a.hashCode() % 100;
        if (android.os.Build.VERSION.SDK_INT >= 26) return PendingIntent.getForegroundService(c, code, i, PendingIntent.FLAG_IMMUTABLE);
        return PendingIntent.getService(c, code, i, PendingIntent.FLAG_IMMUTABLE);
    }
}
