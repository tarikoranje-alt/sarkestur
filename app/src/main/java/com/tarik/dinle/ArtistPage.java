package com.tarik.dinle;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.AbsListView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import java.util.ArrayList;
import java.util.List;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Sanatci (YouTube kanali): fotograf, abone sayisi, sarkilari. */
final class ArtistPage extends Page implements Rows.SongHost {
    private final String url;
    private final String initialName;
    private Yt.ArtistPage data;
    private TextView barTitle, name, meta, error;
    private ImageView avatar;
    private ProgressBar progress;
    private View header;
    private boolean loadingMore;

    ArtistPage(MainActivity a, String url, String name) {
        super(a);
        this.url = url;
        this.initialName = name;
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
        barTitle = Ui.oneLine(Ui.text(a, 18, Ui.TEXT, true));
        barTitle.setText(initialName);
        LinearLayout.LayoutParams tl = Ui.lpw(WRAP);
        tl.leftMargin = dp(4);
        bar.addView(barTitle, tl);
        root.addView(bar, Ui.lp(MATCH, WRAP));

        ListView list = a.newList();
        adapter = new Rows.Adapter(a);
        adapter.songs = this;
        header = buildHeader();
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int s) { }

            @Override
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (data != null && total > 0 && first + visible >= total - 4) loadMore();
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        rebuild();
        load();
        return root;
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(a);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        h.setPadding(dp(24), dp(8), dp(24), dp(12));
        h.setLayoutParams(new AbsListView.LayoutParams(MATCH, WRAP));
        FrameLayout box = Rows.thumbBox(a, dp(150), dp(150), 75);
        box.addView(Ui.icon(a, R.drawable.ic_person, Ui.TEXT2), 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        avatar = (ImageView) box.getChildAt(1);
        h.addView(box);
        name = Ui.text(a, 26, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setText(initialName);
        LinearLayout.LayoutParams nl = Ui.lp(WRAP, WRAP);
        nl.topMargin = dp(14);
        h.addView(name, nl);
        meta = Ui.text(a, 13.5f, Ui.TEXT2, false);
        h.addView(meta, Ui.lp(WRAP, WRAP));

        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        buttons.addView(Ui.pill(a, R.drawable.ic_play, "Çal", true, v -> {
            if (data != null && !data.tracks.isEmpty()) {
                Player.get().setShuffle(false);
                Player.get().play(new ArrayList<>(data.tracks), 0);
            }
        }), Ui.lp(WRAP, dp(44)));
        LinearLayout.LayoutParams g = Ui.lp(WRAP, dp(44));
        g.leftMargin = dp(8);
        buttons.addView(Ui.pill(a, R.drawable.ic_shuffle, "Karıştır", false, v -> {
            if (data != null) Player.get().playShuffled(new ArrayList<>(data.tracks));
        }), g);
        LinearLayout.LayoutParams g2 = Ui.lp(WRAP, dp(44));
        g2.leftMargin = dp(8);
        buttons.addView(Ui.pill(a, R.drawable.ic_radio, "Radyo", false, v -> {
            if (data != null && !data.tracks.isEmpty()) {
                Player.get().startRadio(data.tracks.get(0));
                a.snack("Radyo: " + data.name + " ve benzerleri", null, null);
            }
        }), g2);
        LinearLayout.LayoutParams bl = Ui.lp(WRAP, WRAP);
        bl.topMargin = dp(16);
        h.addView(buttons, bl);

        progress = new ProgressBar(a);
        progress.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        LinearLayout.LayoutParams pl = Ui.lp(dp(36), dp(36));
        pl.topMargin = dp(24);
        h.addView(progress, pl);
        error = Ui.text(a, 14, Ui.TEXT2, false);
        error.setGravity(Gravity.CENTER);
        error.setVisibility(View.GONE);
        h.addView(error, Ui.lp(WRAP, WRAP));
        TextView sec = Ui.text(a, 20, Ui.TEXT, true);
        sec.setText("Şarkılar ve videolar");
        sec.setTag("sec");
        sec.setVisibility(View.GONE);
        LinearLayout.LayoutParams sl = Ui.lp(MATCH, WRAP);
        sl.topMargin = dp(20);
        h.addView(sec, sl);
        return h;
    }

    private void load() {
        App.IO.execute(() -> {
            try {
                Yt.ArtistPage p = Yt.artist(url);
                App.MAIN.post(() -> {
                    data = p;
                    progress.setVisibility(View.GONE);
                    barTitle.setText(p.name);
                    name.setText(p.name);
                    meta.setText(p.subscribers > 0 ? Rows.subs(p.subscribers) + " abone" : "");
                    Images.load(avatar, p.avatar);
                    boolean none = Kid.filter(p.tracks).isEmpty();
                    header.findViewWithTag("sec").setVisibility(none ? View.GONE : View.VISIBLE);
                    if (none) {
                        error.setText(Kid.on() && !p.tracks.isEmpty()
                                ? "Çocuk modunda bu sanatçının şarkıları açılamaz" : "Bu sanatçının şarkısı bulunamadı");
                        error.setVisibility(View.VISIBLE);
                    }
                    rebuild();
                });
            } catch (Exception e) {
                App.MAIN.post(() -> {
                    progress.setVisibility(View.GONE);
                    error.setText("Sanatçı açılamadı\n" + App.friendly(e));
                    error.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void loadMore() {
        if (data == null || !data.hasMore() || loadingMore) return;
        loadingMore = true;
        rebuild();
        final Yt.ArtistPage p = data;
        App.IO.execute(() -> {
            boolean ok;
            try {
                Yt.artistMore(p);
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
            final boolean fok = ok;
            App.MAIN.post(() -> App.MAIN.postDelayed(() -> {
                loadingMore = false;
                rebuild();
            }, fok ? 0 : 3000));
        });
    }

    private void rebuild() {
        adapter.items.clear();
        adapter.items.add(header);
        if (data != null) adapter.items.addAll(Kid.filter(data.tracks));
        if (loadingMore) adapter.items.add(Rows.LOADING);
        adapter.notifyDataSetChanged();
    }

    @Override
    public void onSongClick(Track t) {
        List<Track> l = new ArrayList<>(data.tracks);
        int i = 0;
        for (int k = 0; k < l.size(); k++) if (l.get(k).id.equals(t.id)) i = k;
        Player.get().play(l, i);
    }

    @Override
    public void onSongMore(Track t, View anchor) {
        a.songMenu(t, anchor, null, null);
    }
}
