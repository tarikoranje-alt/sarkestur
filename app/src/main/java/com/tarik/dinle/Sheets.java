package com.tarik.dinle;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.tarik.dinle.core.Track;

import java.util.List;
import java.util.Locale;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Alttan acilan pencereler: siradakiler, uyku, hiz, ekolayzer. */
final class Sheets {
    private Sheets() { }

    /** Bos bir alt pencere: baslik + icerik. */
    static Dialog sheet(MainActivity a, String title, View content, boolean tall) {
        Dialog d = new Dialog(a, Ui.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar);
        LinearLayout sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.SURFACE);
        float r = dp(22);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(0, dp(10), 0, dp(12));
        View handle = new View(a);
        handle.setBackground(Ui.round((Ui.TEXT2 & 0x00FFFFFF) | 0x66000000, 2));
        LinearLayout.LayoutParams hl = Ui.lp(dp(36), dp(4));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(handle, hl);
        TextView t = Ui.text(a, 19, Ui.TEXT, true);
        t.setText(title);
        t.setPadding(dp(22), dp(14), dp(22), dp(8));
        sheet.addView(t);
        int h = a.getResources().getDisplayMetrics().heightPixels;
        sheet.addView(content, new LinearLayout.LayoutParams(MATCH, tall ? (int) (h * 0.62f) : WRAP));
        d.setContentView(sheet);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(MATCH, WRAP);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        d.setCanceledOnTouchOutside(true);
        d.show();
        return d;
    }

    private static LinearLayout option(MainActivity a, int icon, String text, boolean selected, Runnable r) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), 0, dp(16), 0);
        row.setMinimumHeight(dp(54));
        row.setBackground(Ui.rippleRect());
        if (icon != 0) {
            row.addView(Ui.icon(a, icon, selected ? Ui.ACCENT : Ui.TEXT2), Ui.lp(dp(24), dp(24)));
        }
        TextView tv = Ui.text(a, 16, selected ? Ui.ACCENT : Ui.TEXT, selected);
        tv.setText(text);
        LinearLayout.LayoutParams lp = Ui.lpw(WRAP);
        lp.leftMargin = icon != 0 ? dp(16) : 0;
        row.addView(tv, lp);
        if (selected) row.addView(Ui.icon(a, R.drawable.ic_check, Ui.ACCENT), Ui.lp(dp(32), dp(32)));
        row.setOnClickListener(v -> r.run());
        return row;
    }

    /* ---------------------------------------------------------- uyku */

    static void sleep(MainActivity a) {
        Player p = Player.get();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] d = new Dialog[1];
        long left = p.sleepLeft();
        if (left > 0 || p.sleepAtEnd()) {
            TextView info = Ui.text(a, 14, Ui.TEXT2, false);
            info.setText(p.sleepAtEnd() ? "Şarkı bitince duracak"
                    : "Müzik " + Math.max(1, (left + 59_999) / 60_000) + " dakika sonra duracak");
            info.setPadding(dp(22), 0, dp(22), dp(8));
            col.addView(info);
            col.addView(option(a, R.drawable.ic_close, "Zamanlayıcıyı kapat", false, () -> {
                p.setSleep(0);
                a.snack("Uyku zamanlayıcısı kapatıldı", null, null);
                d[0].dismiss();
            }));
        }
        int[] mins = {5, 15, 30, 45, 60, 90};
        for (int m : mins) {
            col.addView(option(a, R.drawable.ic_timer, m < 60 ? m + " dakika" : (m == 60 ? "1 saat" : "1,5 saat"), false, () -> {
                p.setSleep(m);
                a.snack("Müzik " + m + " dakika sonra duracak", null, null);
                d[0].dismiss();
            }));
        }
        col.addView(option(a, R.drawable.ic_note, "Bu şarkı bitince", p.sleepAtEnd(), () -> {
            p.setSleep(-1);
            a.snack("Şarkı bitince müzik duracak", null, null);
            d[0].dismiss();
        }));
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        d[0] = sheet(a, "Uyku zamanlayıcısı", sv, false);
    }

    /* ----------------------------------------------------------- hiz */

    static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};

    static String speedLabel(float s) {
        String t = String.format(Locale.ROOT, "%.2f", s).replaceAll("0+$", "").replaceAll("\\.$", "");
        return t.replace('.', ',') + "x";
    }

    static void speed(MainActivity a) {
        Player p = Player.get();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] d = new Dialog[1];
        for (float s : SPEEDS) {
            String label = speedLabel(s) + (s == 1f ? "  (normal)" : "");
            col.addView(option(a, R.drawable.ic_speed, label, Math.abs(p.speed() - s) < 0.01f, () -> {
                p.setSpeed(s);
                d[0].dismiss();
            }));
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        d[0] = sheet(a, "Çalma hızı", sv, false);
    }

    /* ---------------------------------------------------- siradakiler */

    static void queue(MainActivity a) {
        Player p = Player.get();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout auto = new LinearLayout(a);
        auto.setOrientation(LinearLayout.HORIZONTAL);
        auto.setGravity(Gravity.CENTER_VERTICAL);
        auto.setPadding(dp(22), dp(2), dp(16), dp(6));
        LinearLayout at = new LinearLayout(a);
        at.setOrientation(LinearLayout.VERTICAL);
        TextView a1 = Ui.text(a, 15, Ui.TEXT, true);
        a1.setText("Otomatik çalma");
        TextView a2 = Ui.text(a, 12.5f, Ui.TEXT2, false);
        a2.setText("Sıra bitince benzer şarkılarla devam et");
        at.addView(a1);
        at.addView(a2);
        auto.addView(at, Ui.lpw(WRAP));
        Switch sw = new Switch(a);
        sw.setChecked(Prefs.autoplay());
        tintSwitch(sw);
        sw.setOnCheckedChangeListener((v, on) -> Prefs.setAutoplay(on));
        auto.addView(sw);
        col.addView(auto);

        ListView list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return p.queue().size(); }
            @Override public Object getItem(int i) { return p.queue().get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 1; }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                if (v == null) v = queueRow(a);
                bindQueueRow(a, v, i);
                return v;
            }
        };
        list.setAdapter(ad);
        col.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        Dialog d = sheet(a, "Sıradakiler", col, true);
        Player.Listener l = ad::notifyDataSetChanged;
        p.addListener(l);
        d.setOnDismissListener(x -> p.removeListener(l));
        list.setSelection(Math.max(0, p.index() - 1));
    }

    private static View queueRow(MainActivity a) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setLayoutParams(new AbsListView.LayoutParams(MATCH, WRAP));
        TextView section = Ui.text(a, 13, Ui.ACCENT, true);
        section.setPadding(dp(22), dp(12), dp(22), dp(4));
        row.addView(section);
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(5), dp(6), dp(5));
        r.setBackground(Ui.rippleRect());
        FrameLayout box = Rows.thumbBox(a, dp(72), dp(41), 6);
        r.addView(box);
        LinearLayout tc = new LinearLayout(a);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(Ui.oneLine(Ui.text(a, 14.5f, Ui.TEXT, true)));
        tc.addView(Ui.oneLine(Ui.text(a, 12.5f, Ui.TEXT2, false)));
        LinearLayout.LayoutParams tl = Ui.lpw(WRAP);
        tl.leftMargin = dp(12);
        r.addView(tc, tl);
        r.addView(Ui.icon(a, R.drawable.ic_up, Ui.TEXT2), Ui.lp(dp(40), dp(44)));
        r.addView(Ui.icon(a, R.drawable.ic_close, Ui.TEXT2), Ui.lp(dp(40), dp(44)));
        row.addView(r);
        row.setTag(new Object[]{section, box, tc, r});
        return row;
    }

    private static void bindQueueRow(MainActivity a, View v, int i) {
        Player p = Player.get();
        List<Track> q = p.queue();
        Track t = q.get(i);
        Object[] h = (Object[]) v.getTag();
        TextView section = (TextView) h[0];
        FrameLayout box = (FrameLayout) h[1];
        LinearLayout tc = (LinearLayout) h[2];
        LinearLayout r = (LinearLayout) h[3];
        int cur = p.index();
        String sec = null;
        if (i == cur) sec = "Şimdi çalıyor";
        else if (i == cur + 1) sec = t.auto ? "Otomatik çalma: benzer şarkılar" : "Sıradakiler";
        else if (i > cur && t.auto && !q.get(i - 1).auto) sec = "Otomatik çalma: benzer şarkılar";
        else if (i == 0 && cur > 0) sec = "Daha önce çalınanlar";
        section.setVisibility(sec == null ? View.GONE : View.VISIBLE);
        section.setText(sec);
        Images.load((ImageView) box.getChildAt(0), t.thumb());
        TextView title = (TextView) tc.getChildAt(0);
        title.setText(t.title == null || t.title.isEmpty() ? "…" : t.title);
        title.setTextColor(i == cur ? Ui.ACCENT : (i < cur ? Ui.TEXT2 : Ui.TEXT));
        ((TextView) tc.getChildAt(1)).setText(t.artist);
        View up = r.getChildAt(2), rm = r.getChildAt(3);
        boolean editable = i != cur;
        up.setVisibility(editable && i > cur + 1 ? View.VISIBLE : View.INVISIBLE);
        rm.setVisibility(editable ? View.VISIBLE : View.INVISIBLE);
        up.setBackground(Ui.rippleBorderless());
        rm.setBackground(Ui.rippleBorderless());
        up.setContentDescription("Yukarı taşı");
        rm.setContentDescription("Sıradan çıkar");
        up.setOnClickListener(x -> p.move(i, i - 1));
        rm.setOnClickListener(x -> p.removeAt(i));
        r.setOnClickListener(x -> {
            if (i != cur) p.jump(i);
        });
    }

    static void tintSwitch(Switch sw) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{Ui.ACCENT, Ui.dark ? 0xFFBBBBC4 : 0xFFF4F4F7}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{(Ui.ACCENT & 0x00FFFFFF) | 0x88000000,
                Ui.dark ? 0xFF44444C : 0xFFC9C9D2}));
    }

    /* ------------------------------------------------------ ekolayzer */

    static void equalizer(MainActivity a) {
        Eq.Info info = Eq.info();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(8));
        if (info == null) {
            TextView t = Ui.text(a, 15, Ui.TEXT2, false);
            t.setText("Bu cihazda ekolayzer kullanılamıyor.");
            t.setPadding(dp(22), dp(8), dp(22), dp(20));
            col.addView(t);
            sheet(a, "Ekolayzer", col, false);
            return;
        }
        LinearLayout onRow = new LinearLayout(a);
        onRow.setOrientation(LinearLayout.HORIZONTAL);
        onRow.setGravity(Gravity.CENTER_VERTICAL);
        onRow.setPadding(dp(22), 0, dp(16), dp(4));
        TextView ot = Ui.text(a, 16, Ui.TEXT, true);
        ot.setText("Ekolayzer açık");
        onRow.addView(ot, Ui.lpw(WRAP));
        Switch sw = new Switch(a);
        tintSwitch(sw);
        sw.setChecked(Prefs.eqOn());
        onRow.addView(sw);
        col.addView(onRow);

        // hazir ayarlar
        View chips = Rows.chipsRow(a);
        col.addView(chips);
        LinearLayout bands = new LinearLayout(a);
        bands.setOrientation(LinearLayout.VERTICAL);
        bands.setPadding(dp(14), dp(4), dp(14), 0);
        col.addView(bands);
        SeekBar[] bars = new SeekBar[info.bands];
        final Runnable[] bindChips = new Runnable[1];
        Runnable showLevels = () -> {
            int pr = Prefs.eqPreset();
            short[] lv = pr >= 0 ? Eq.presetLevels(pr) : null;
            for (int b = 0; b < bars.length; b++) {
                int val = lv != null && b < lv.length ? lv[b] : Prefs.eqBand(b);
                bars[b].setProgress(val - info.min);
            }
        };
        String[] labels = new String[info.presets.length + 1];
        labels[0] = "Özel";
        System.arraycopy(info.presets, 0, labels, 1, info.presets.length);
        bindChips[0] = () -> Rows.bindChips(a, chips, new Rows.Chips(labels, Prefs.eqPreset() + 1, i -> {
            Prefs.setEqPreset(i - 1);
            if (!Prefs.eqOn()) {
                Prefs.setEqOn(true);
                sw.setChecked(true);
            }
            showLevels.run();
            bindChips[0].run();
            Eq.refresh();
        }));
        for (int b = 0; b < info.bands; b++) {
            final int band = b;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView hz = Ui.text(a, 13, Ui.TEXT2, true);
            int f = info.centers[b] / 1000;
            hz.setText(f >= 1000 ? (f / 1000) + " kHz" : f + " Hz");
            row.addView(hz, Ui.lp(dp(64), WRAP));
            SeekBar sb = new SeekBar(a);
            sb.setMax(info.max - info.min);
            sb.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
            sb.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (!user) return;
                    if (Prefs.eqPreset() >= 0) {
                        // hazir ayardan "ozel"e gec: diger bantlari koru
                        for (int k = 0; k < bars.length; k++) Prefs.setEqBand(k, bars[k].getProgress() + info.min);
                        Prefs.setEqPreset(-1);
                        bindChips[0].run();
                    }
                    Prefs.setEqBand(band, p + info.min);
                    if (!Prefs.eqOn()) {
                        Prefs.setEqOn(true);
                        sw.setChecked(true);
                    }
                }

                @Override public void onStartTrackingTouch(SeekBar s) { }

                @Override
                public void onStopTrackingTouch(SeekBar s) {
                    Eq.refresh();
                }
            });
            bars[b] = sb;
            row.addView(sb, Ui.lpw(dp(44)));
            bands.addView(row);
        }
        // bas guclendirici
        LinearLayout brow = new LinearLayout(a);
        brow.setOrientation(LinearLayout.HORIZONTAL);
        brow.setGravity(Gravity.CENTER_VERTICAL);
        brow.setPadding(dp(14), dp(8), dp(14), 0);
        TextView bt = Ui.text(a, 13, Ui.TEXT, true);
        bt.setText("Bas");
        brow.addView(bt, Ui.lp(dp(64), WRAP));
        SeekBar bass = new SeekBar(a);
        bass.setMax(1000);
        bass.setProgress(Prefs.bass());
        bass.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        bass.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        bass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) {
                    Prefs.setBass(p);
                    if (!Prefs.eqOn()) {
                        Prefs.setEqOn(true);
                        sw.setChecked(true);
                    }
                }
            }

            @Override public void onStartTrackingTouch(SeekBar s) { }

            @Override public void onStopTrackingTouch(SeekBar s) {
                Eq.refresh();
            }
        });
        brow.addView(bass, Ui.lpw(dp(44)));
        col.addView(brow);

        sw.setOnCheckedChangeListener((v, on) -> {
            Prefs.setEqOn(on);
            Eq.refresh();
        });
        bindChips[0].run();
        showLevels.run();
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        sheet(a, "Ekolayzer", sv, false);
    }
}
