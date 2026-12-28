package com.tarik.dinle;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.tarik.dinle.core.Track;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Dinleme ozetin: toplam sure, en cok dinlenen sarkilar ve sanatcilar. */
final class StatsPage extends Page {
    private static final int YEL = 0xFFFFC93C, NAVY = 0xFF1B1440, CORAL = 0xFFFF5A4E, VIOLET = 0xFF6A4DF5;

    StatsPage(MainActivity a) {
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
        title.setText("Dinleme özetin");
        bar.addView(title, Ui.lpw(WRAP));
        root.addView(bar);

        Store s = Store.get();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(4), dp(16), dp(28));

        long min = s.totalSeconds() / 60;
        LinearLayout big = card(YEL);
        TextView n = Ui.text(a, 64, NAVY, true);
        n.setText(String.valueOf(min));
        n.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL));
        big.addView(n);
        TextView n2 = Ui.text(a, 18, NAVY, true);
        n2.setText("dakika dinledin");
        big.addView(n2);
        TextView n3 = Ui.text(a, 13, 0xCC1B1440, false);
        String since = s.statsSince() > 0
                ? new SimpleDateFormat("d MMMM yyyy", new Locale("tr")).format(new Date(s.statsSince())) + " tarihinden beri"
                : "Dinledikçe burası dolacak";
        n3.setText(since + " · " + s.distinctListened() + " farklı şarkı");
        big.addView(n3);
        col.addView(big, cardLp());

        List<Track> top = s.topTracks(5);
        LinearLayout songs = card(VIOLET);
        TextView st = Ui.text(a, 20, 0xFFFFFFFF, true);
        st.setText("En çok dinlediğin şarkılar");
        songs.addView(st);
        if (top.isEmpty()) songs.addView(note("Henüz yok: biraz müzik dinle!", 0xDDFFFFFF));
        for (int i = 0; i < top.size(); i++) {
            Track t = top.get(i);
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, 0);
            TextView rank = Ui.text(a, 24, YEL, true);
            rank.setText(String.valueOf(i + 1));
            row.addView(rank, Ui.lp(dp(34), WRAP));
            FrameLayout box = Rows.thumbBox(a, dp(72), dp(41), 6);
            Images.load((ImageView) box.getChildAt(0), t.thumb());
            row.addView(box);
            LinearLayout tc = new LinearLayout(a);
            tc.setOrientation(LinearLayout.VERTICAL);
            TextView t1 = Ui.oneLine(Ui.text(a, 14.5f, 0xFFFFFFFF, true));
            t1.setText(t.title);
            TextView t2 = Ui.oneLine(Ui.text(a, 12.5f, 0xDDFFFFFF, false));
            t2.setText(t.artist + " · " + Math.max(1, s.secondsOf(t.id) / 60) + " dk · " + s.playsOf(t.id) + " kez");
            tc.addView(t1);
            tc.addView(t2);
            LinearLayout.LayoutParams tl = Ui.lpw(WRAP);
            tl.leftMargin = dp(12);
            row.addView(tc, tl);
            row.setOnClickListener(v -> Player.get().play(top, top.indexOf(t)));
            songs.addView(row);
        }
        if (!top.isEmpty()) {
            LinearLayout play = Ui.pill(a, R.drawable.ic_play, "Hepsini çal", true, v -> Player.get().play(top, 0));
            LinearLayout.LayoutParams pl = Ui.lp(WRAP, dp(44));
            pl.topMargin = dp(16);
            songs.addView(play, pl);
        }
        col.addView(songs, cardLp());

        List<Object[]> artists = s.topArtists(5);
        LinearLayout ar = card(CORAL);
        TextView at = Ui.text(a, 20, 0xFFFFFFFF, true);
        at.setText("En çok dinlediğin sanatçılar");
        ar.addView(at);
        if (artists.isEmpty()) ar.addView(note("Henüz yok.", 0xDDFFFFFF));
        for (int i = 0; i < artists.size(); i++) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, 0);
            TextView rank = Ui.text(a, 24, NAVY, true);
            rank.setText(String.valueOf(i + 1));
            row.addView(rank, Ui.lp(dp(34), WRAP));
            TextView name = Ui.oneLine(Ui.text(a, 17, 0xFFFFFFFF, true));
            name.setText((String) artists.get(i)[0]);
            row.addView(name, Ui.lpw(WRAP));
            TextView mins = Ui.text(a, 13, 0xEEFFFFFF, false);
            mins.setText(Math.max(1, (Long) artists.get(i)[1] / 60) + " dk");
            row.addView(mins);
            ar.addView(row);
        }
        col.addView(ar, cardLp());

        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        return root;
    }

    private LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(18), dp(20), dp(20));
        c.setBackground(Ui.round(color, 22));
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = Ui.lp(MATCH, WRAP);
        lp.topMargin = dp(12);
        return lp;
    }

    private TextView note(String s, int color) {
        TextView t = Ui.text(a, 14, color, false);
        t.setText(s);
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    @Override
    void onStoreChanged() { }
}
