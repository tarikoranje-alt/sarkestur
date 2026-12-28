package com.tarik.dinle;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Ayarlar. */
final class SettingsPage extends Page {
    SettingsPage(MainActivity a) {
        super(a);
    }

    @Override
    View create() {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), dp(8), dp(4), dp(4));
        bar.addView(Ui.iconButton(a, R.drawable.ic_back, Ui.TEXT, "Geri", v -> a.back()));
        TextView title = Ui.text(a, 20, Ui.TEXT, true);
        title.setText("Ayarlar");
        LinearLayout.LayoutParams tl = Ui.lpw(WRAP);
        tl.leftMargin = dp(4);
        bar.addView(title, tl);
        root.addView(bar);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(24));

        // Ozet karti
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(Ui.rippleRound(Ui.ACCENT, 18));
        ImageView ci = Ui.icon(a, R.drawable.ic_stats, Ui.ON_ACCENT);
        card.addView(ci, Ui.lp(dp(32), dp(32)));
        LinearLayout ct = new LinearLayout(a);
        ct.setOrientation(LinearLayout.VERTICAL);
        TextView c1 = Ui.text(a, 17, Ui.ON_ACCENT, true);
        c1.setText("Dinleme özetin");
        TextView c2 = Ui.text(a, 13, Ui.ON_ACCENT, false);
        long min = Store.get().totalSeconds() / 60;
        c2.setText(min > 0 ? min + " dakika dinledin · en çok dinlediklerin" : "En çok dinlediğin şarkılar ve sanatçılar");
        ct.addView(c1);
        ct.addView(c2);
        LinearLayout.LayoutParams ctl = Ui.lpw(WRAP);
        ctl.leftMargin = dp(14);
        card.addView(ct, ctl);
        card.setOnClickListener(v -> a.openStats());
        LinearLayout.LayoutParams cl = Ui.lp(MATCH, WRAP);
        cl.setMargins(dp(16), dp(8), dp(16), dp(8));
        col.addView(card, cl);

        section(col, "Çocuk modu");
        final TextView[] kidSub = new TextView[1];
        kidSub[0] = item(col, R.drawable.ic_lock, "Çocuk modu", kidStatus(),
                () -> Dialogs.kidMode(a, () -> kidSub[0].setText(kidStatus())));

        section(col, "Oynatma");
        toggle(col, "Otomatik çalma", "Sıra bitince benzer şarkılarla devam et", Prefs.autoplay(), Prefs::setAutoplay);
        toggle(col, "Veri tasarrufu", "Daha düşük ses kalitesi, daha az internet", Prefs.dataSaver(), Prefs::setDataSaver);
        item(col, R.drawable.ic_equalizer, "Ekolayzer", Prefs.eqOn() ? "Açık" : "Kapalı", () -> Sheets.equalizer(a));
        item(col, R.drawable.ic_timer, "Uyku zamanlayıcısı", "Belli bir süre sonra müziği durdur", () -> Sheets.sleep(a));
        item(col, R.drawable.ic_speed, "Çalma hızı", Sheets.speedLabel(Player.get().speed()), () -> Sheets.speed(a));

        section(col, "Görünüm");
        toggle(col, "Karanlık mod", "Koyu renkler", Ui.dark, on -> {
            if (on != Ui.dark) a.toggleTheme();
        });

        section(col, "Kitaplık");
        item(col, R.drawable.ic_history, "Dinleme geçmişini temizle", "Son çalınanlar ve dinleme özeti sıfırlanır", () ->
                Dialogs.confirm(a, "Dinleme geçmişi silinsin mi?", "Kaydettiklerin ve listelerin silinmez.", "Sil", () -> {
                    Store.get().clearListening();
                    a.snack("Dinleme geçmişi temizlendi", null, null);
                }));
        item(col, R.drawable.ic_search, "Arama geçmişini temizle", null, () -> {
            for (String h : new java.util.ArrayList<>(Store.get().history())) Store.get().removeHistory(h);
            a.snack("Arama geçmişi temizlendi", null, null);
        });

        section(col, "Hakkında");
        item(col, R.drawable.ic_note, "Şarkestur " + BuildConfig.VERSION_NAME, "Reklamsız, ücretsiz müzik ve podcast", null);
        item(col, R.drawable.ic_lyrics, "Şarkı sözleri", "LRCLIB (lrclib.net) açık söz veritabanı", null);
        item(col, R.drawable.ic_radio, "Arama ve ses", "YouTube, NewPipe Extractor ile", null);

        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        return root;
    }

    private void section(LinearLayout col, String text) {
        TextView t = Ui.text(a, 14, Ui.ACCENT, true);
        t.setText(text);
        t.setPadding(dp(22), dp(20), dp(22), dp(6));
        col.addView(t);
    }

    private TextView item(LinearLayout col, int icon, String title, String sub, Runnable r) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(10), dp(22), dp(10));
        row.setMinimumHeight(dp(60));
        if (r != null) {
            row.setBackground(Ui.rippleRect());
            row.setOnClickListener(v -> r.run());
        }
        row.addView(Ui.icon(a, icon, Ui.TEXT2), Ui.lp(dp(24), dp(24)));
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Ui.text(a, 16, Ui.TEXT, false);
        t1.setText(title);
        t.addView(t1);
        TextView t2 = null;
        if (sub != null) {
            t2 = Ui.text(a, 13, Ui.TEXT2, false);
            t2.setText(sub);
            t.addView(t2);
        }
        LinearLayout.LayoutParams lp = Ui.lpw(WRAP);
        lp.leftMargin = dp(18);
        row.addView(t, lp);
        col.addView(row);
        return t2;
    }

    private static String kidStatus() {
        int l = Kid.level();
        return l == com.tarik.kidcode.KidCode.OFF ? "Kapalı · her şey açık"
                : "Açık · " + com.tarik.kidcode.KidCode.LEVEL_NAMES[l];
    }

    private void toggle(LinearLayout col, String title, String sub, boolean on, Consumer<Boolean> set) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(10), dp(16), dp(10));
        row.setMinimumHeight(dp(60));
        row.setBackground(Ui.rippleRect());
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Ui.text(a, 16, Ui.TEXT, false);
        t1.setText(title);
        TextView t2 = Ui.text(a, 13, Ui.TEXT2, false);
        t2.setText(sub);
        t.addView(t1);
        t.addView(t2);
        LinearLayout.LayoutParams lp = Ui.lpw(WRAP);
        lp.leftMargin = dp(42);
        row.addView(t, lp);
        Switch sw = new Switch(a);
        Sheets.tintSwitch(sw);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener((v, c) -> set.accept(c));
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        col.addView(row);
    }

    @Override
    void onStoreChanged() { }
}
