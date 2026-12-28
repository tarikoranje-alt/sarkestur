package com.tarik.dinle;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.tarik.dinle.core.Lyrics;
import com.tarik.dinle.core.Track;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Sarki sozleri: zamanli ise calan satir vurgulanir ve kendiliginden kayar. */
final class LyricsView extends FrameLayout {
    private final ScrollView scroll;
    private final LinearLayout lines;
    private final TextView status;
    private String trackId;
    private Lyrics lyrics;
    private int current = -2;
    private long lastUserScroll;

    LyricsView(Context c) {
        super(c);
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(48));
        lines = new LinearLayout(c);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(dp(4), dp(40), dp(4), dp(160));
        scroll.addView(lines);
        addView(scroll, new LayoutParams(MATCH, MATCH));
        status = Ui.text(c, 16, Ui.TEXT2, false);
        status.setGravity(Gravity.CENTER);
        addView(status, new LayoutParams(MATCH, WRAP, Gravity.CENTER));
        scroll.setOnTouchListener((v, e) -> {
            lastUserScroll = System.currentTimeMillis();
            return false;
        });
    }

    void setTrack(Track t) {
        if (t == null || t.id.equals(trackId)) return;
        if (t.title == null || t.title.isEmpty()) return;
        trackId = t.id;
        lyrics = null;
        current = -2;
        lines.removeAllViews();
        Lyrics cached = Discover.lyrics(t, l -> {
            if (t.id.equals(trackId)) show(l);
        });
        if (cached != null) show(cached);
        else {
            status.setText("Sözler aranıyor…");
            status.setVisibility(VISIBLE);
        }
    }

    boolean hasLyrics() {
        return lyrics != null && !lyrics.isEmpty();
    }

    private void show(Lyrics l) {
        lyrics = l;
        lines.removeAllViews();
        current = -2;
        if (l == null) {
            status.setText("Sözler yüklenemedi.\nİnternet bağlantını kontrol et.");
            status.setVisibility(VISIBLE);
            return;
        }
        if (l.isEmpty()) {
            status.setText("Bu şarkının sözleri bulunamadı.");
            status.setVisibility(VISIBLE);
            return;
        }
        status.setVisibility(GONE);
        if (!l.synced.isEmpty()) {
            for (Lyrics.Line line : l.synced) {
                TextView tv = Ui.text(getContext(), 23, Ui.TEXT2, true);
                tv.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                tv.setText(line.text.isEmpty() ? "♪" : line.text);
                tv.setPadding(0, dp(8), 0, dp(8));
                tv.setAlpha(0.45f);
                final long ms = line.ms;
                tv.setOnClickListener(v -> Player.get().seekTo((int) ms));
                lines.addView(tv, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
        } else {
            TextView tv = Ui.text(getContext(), 19, Ui.TEXT, true);
            tv.setText(l.plain);
            tv.setLineSpacing(dp(4), 1f);
            lines.addView(tv, new LinearLayout.LayoutParams(MATCH, WRAP));
            TextView note = Ui.text(getContext(), 12.5f, Ui.TEXT2, false);
            note.setText("Bu şarkının sözleri zamanlı değil.");
            note.setPadding(0, dp(12), 0, 0);
            lines.addView(note);
        }
        TextView src = Ui.text(getContext(), 12, Ui.TEXT2, false);
        src.setText("Sözler: LRCLIB" + (l.source != null ? " · " + l.source : ""));
        src.setPadding(0, dp(24), 0, 0);
        lines.addView(src);
    }

    /** Calma konumuna gore vurgula / kaydir. */
    void tick(long posMs) {
        if (lyrics == null || lyrics.synced.isEmpty()) return;
        int idx = lyrics.indexAt(posMs + 250);
        if (idx == current) return;
        if (current >= 0 && current < lyrics.synced.size()) style(current, false);
        current = idx;
        if (idx >= 0) {
            style(idx, true);
            if (System.currentTimeMillis() - lastUserScroll > 3000) {
                View v = lines.getChildAt(idx);
                if (v != null) {
                    int y = v.getTop() - scroll.getHeight() / 3;
                    scroll.smoothScrollTo(0, Math.max(0, y));
                }
            }
        }
    }

    private void style(int i, boolean on) {
        View v = lines.getChildAt(i);
        if (!(v instanceof TextView)) return;
        TextView tv = (TextView) v;
        tv.setTextColor(on ? Ui.TEXT : Ui.TEXT2);
        tv.animate().alpha(on ? 1f : 0.45f).setDuration(200).start();
    }
}
