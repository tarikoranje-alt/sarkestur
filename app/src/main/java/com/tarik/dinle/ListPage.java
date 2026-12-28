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

/** Bir oynatma listesinin icerigi: ya senin listen ya da YouTube'daki bir liste. */
final class ListPage extends Page implements Rows.SongHost {
    private final Store.Playlist local;
    private final Yt.PlaylistRef ref;
    private Yt.PlaylistPage remote;
    private TextView barTitle, name, meta;
    private ImageView cover, coverIcon;
    private LinearLayout saveBtn;
    private View header;
    private ProgressBar progress;
    private TextView error;
    private boolean loadingMore, saving;

    ListPage(MainActivity a, Store.Playlist local) {
        super(a);
        this.local = local;
        this.ref = null;
    }

    ListPage(MainActivity a, Yt.PlaylistRef ref) {
        super(a);
        this.local = null;
        this.ref = ref;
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
        LinearLayout.LayoutParams tl = Ui.lpw(WRAP);
        tl.leftMargin = dp(4);
        bar.addView(barTitle, tl);
        if (local != null) {
            ImageView more = Ui.iconButton(a, R.drawable.ic_more, Ui.TEXT, "Liste ayarları", null);
            more.setOnClickListener(v -> listMenu(v));
            bar.addView(more);
        }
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
                if (remote != null && total > 0 && first + visible >= total - 4) loadMore();
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        rebuild();
        if (ref != null) loadRemote();
        return root;
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(a);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        h.setPadding(dp(24), dp(8), dp(24), dp(12));
        h.setLayoutParams(new AbsListView.LayoutParams(MATCH, WRAP));

        boolean square = local != null;
        FrameLayout box = Rows.thumbBox(a, square ? dp(176) : dp(288), square ? dp(176) : dp(162), 16);
        cover = (ImageView) box.getChildAt(0);
        coverIcon = Ui.icon(a, R.drawable.ic_queue_music, Ui.TEXT2);
        coverIcon.setScaleX(2f);
        coverIcon.setScaleY(2f);
        box.addView(coverIcon, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (local != null) {
            box.setOnClickListener(v -> changeCover());
            box.setContentDescription("Kapak resmi seç");
        }
        h.addView(box);

        name = Ui.text(a, 22, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(3);
        LinearLayout.LayoutParams nl = Ui.lp(WRAP, WRAP);
        nl.topMargin = dp(16);
        h.addView(name, nl);
        meta = Ui.text(a, 13.5f, Ui.TEXT2, false);
        meta.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ml = Ui.lp(WRAP, WRAP);
        ml.topMargin = dp(4);
        h.addView(meta, ml);

        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        buttons.addView(Ui.pill(a, R.drawable.ic_play, "Çal", true, v -> {
            List<Track> t = tracks();
            if (!t.isEmpty()) {
                Player.get().setShuffle(false);
                Player.get().play(t, 0);
            }
        }), Ui.lp(WRAP, dp(44)));
        LinearLayout.LayoutParams gap = Ui.lp(WRAP, dp(44));
        gap.leftMargin = dp(8);
        buttons.addView(Ui.pill(a, R.drawable.ic_shuffle, "Karıştır", false,
                v -> Player.get().playShuffled(tracks())), gap);
        if (ref != null) {
            saveBtn = Ui.pill(a, R.drawable.ic_bookmark_border, "Kaydet", false, v -> saveRemote());
            LinearLayout.LayoutParams g2 = Ui.lp(WRAP, dp(44));
            g2.leftMargin = dp(8);
            buttons.addView(saveBtn, g2);
        } else {
            LinearLayout.LayoutParams g2 = Ui.lp(WRAP, dp(44));
            g2.leftMargin = dp(8);
            buttons.addView(Ui.pill(a, R.drawable.ic_download, "İndir", false,
                    v -> Downloads.startAll(tracks())), g2);
        }
        LinearLayout.LayoutParams bl = Ui.lp(WRAP, WRAP);
        bl.topMargin = dp(16);
        h.addView(buttons, bl);

        progress = new ProgressBar(a);
        progress.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pl = Ui.lp(dp(36), dp(36));
        pl.topMargin = dp(28);
        h.addView(progress, pl);
        error = Ui.text(a, 14, Ui.TEXT2, false);
        error.setGravity(Gravity.CENTER);
        error.setVisibility(View.GONE);
        LinearLayout.LayoutParams el = Ui.lp(WRAP, WRAP);
        el.topMargin = dp(20);
        h.addView(error, el);
        return h;
    }

    private List<Track> tracks() {
        if (local != null) return Store.get().tracksOf(local);
        return remote != null ? Kid.filter(new ArrayList<>(remote.tracks)) : new ArrayList<>();
    }

    private void rebuild() {
        List<Track> list = tracks();
        String title = local != null ? local.name : (remote != null ? remote.title : ref.title);
        barTitle.setText(title);
        name.setText(title);

        long total = 0;
        for (Track t : list) if (t.duration > 0) total += t.duration;
        StringBuilder m = new StringBuilder();
        if (ref != null && ref.uploader != null && !ref.uploader.isEmpty()) m.append(ref.uploader).append(" · ");
        if (local != null || remote != null) {
            m.append(list.isEmpty() ? "Boş liste" : list.size() + (remote != null && remote.hasMore() ? "+" : "") + " şarkı");
            if (total > 0) m.append(" · ").append(formatTotal(total));
        }
        meta.setText(m.toString());

        String c = local != null ? Store.get().coverOf(local)
                : (!list.isEmpty() ? list.get(0).bigThumb() : ref.thumb);
        String fallback = local == null && !list.isEmpty() ? list.get(0).thumb() : null;
        Images.load(cover, c, fallback);
        coverIcon.setVisibility(c == null ? View.VISIBLE : View.GONE);

        if (saveBtn != null) {
            boolean saved = Store.get().bySource(ref.url) != null;
            TextView lbl = saveBtn.findViewWithTag("label");
            ImageView ic = (ImageView) saveBtn.getChildAt(0);
            lbl.setText(saving ? "Kaydediliyor…" : saved ? "Kaydedildi" : "Kaydet");
            ic.setImageResource(saved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
            ic.setImageTintList(ColorStateList.valueOf(saved ? Ui.ACCENT : Ui.TEXT));
        }
        if (local != null && list.isEmpty()) {
            error.setText("Bu liste boş.\nArama yapıp şarkıların yanındaki ⋮ menüsünden\n“Listeye ekle”yi seç.");
            error.setVisibility(View.VISIBLE);
        } else if (local != null) {
            error.setVisibility(View.GONE);
        }

        adapter.items.clear();
        adapter.items.add(header);
        adapter.items.addAll(list);
        if (remote != null && loadingMore) adapter.items.add(Rows.LOADING);
        adapter.notifyDataSetChanged();
    }

    private static String formatTotal(long s) {
        long h = s / 3600, m = (s % 3600) / 60;
        if (h > 0) return h + " sa " + m + " dk";
        return Math.max(1, m) + " dk";
    }

    @Override
    void onStoreChanged() {
        if (local != null && Store.get().playlist(local.id) == null) {
            a.back();
            return;
        }
        rebuild();
    }

    /* ----------------------------------------------------- YouTube listesi */

    private void loadRemote() {
        progress.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        App.IO.execute(() -> {
            try {
                Yt.PlaylistPage p = Yt.playlist(ref.url);
                App.MAIN.post(() -> {
                    progress.setVisibility(View.GONE);
                    remote = p;
                    if (Kid.filter(p.tracks).isEmpty() && !p.hasMore()) {
                        error.setText(Kid.on() && !p.tracks.isEmpty()
                                ? "Çocuk modunda bu listedeki şarkılar açılamaz" : "Bu listede çalınabilecek şarkı yok");
                        error.setVisibility(View.VISIBLE);
                    }
                    rebuild();
                });
            } catch (Exception e) {
                App.MAIN.post(() -> {
                    progress.setVisibility(View.GONE);
                    error.setText("Liste açılamadı\n" + App.friendly(e));
                    error.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void loadMore() {
        if (remote == null || !remote.hasMore() || loadingMore) return;
        loadingMore = true;
        rebuild();
        final Yt.PlaylistPage p = remote;
        App.IO.execute(() -> {
            boolean ok;
            try {
                Yt.playlistMore(p);
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
            final boolean fok = ok;
            App.MAIN.post(() -> {
                rebuild();
                App.MAIN.postDelayed(() -> {
                    loadingMore = false;
                    rebuild();
                }, fok ? 0 : 3000);
            });
        });
    }

    private void saveRemote() {
        Store.Playlist existing = Store.get().bySource(ref.url);
        if (existing != null) {
            a.openLocal(existing);
            return;
        }
        if (saving) return;
        saving = true;
        rebuild();
        a.saveYtList(ref.url, remote != null ? remote.title : ref.title, () -> {
            saving = false;
            rebuild();
        });
    }

    /* -------------------------------------------------------- kendi listen */

    private void listMenu(View anchor) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add("Adını değiştir");
        actions.add(() -> Dialogs.input(a, "Listenin adı", "Liste adı", local.name, "Kaydet",
                n -> Store.get().rename(local, n)));
        labels.add("Kapak resmi seç");
        actions.add(this::changeCover);
        if (local.cover != null) {
            labels.add("Kapak resmini kaldır");
            actions.add(() -> Store.get().setCover(local, null));
        }
        labels.add("Hepsini indir");
        actions.add(() -> Downloads.startAll(tracks()));
        labels.add("Listeyi sil");
        actions.add(() -> Dialogs.confirm(a, "“" + local.name + "” silinsin mi?",
                "Şarkılar silinmez, sadece liste kaldırılır.", "Sil",
                () -> Store.get().deletePlaylist(local)));
        a.menu(anchor, labels, actions);
    }

    private void changeCover() {
        a.pickImage(path -> Store.get().setCover(local, path));
    }

    @Override
    public void onSongClick(Track t) {
        List<Track> list = tracks();
        int i = 0;
        for (int k = 0; k < list.size(); k++) if (list.get(k).id.equals(t.id)) i = k;
        Player.get().play(list, i);
    }

    @Override
    public void onSongMore(Track t, View anchor) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (local != null) {
            int idx = local.ids.indexOf(t.id);
            labels.add("Listeden çıkar");
            actions.add(() -> {
                Store.get().remove(local, t.id);
                a.snack("Listeden çıkarıldı", "Geri al", () -> {
                    Store.get().add(local, t);
                    Store.get().move(local, local.ids.size() - 1, Math.min(idx, local.ids.size() - 1));
                });
            });
            if (idx > 0) {
                labels.add("Yukarı taşı");
                actions.add(() -> Store.get().move(local, idx, idx - 1));
            }
            if (idx >= 0 && idx < local.ids.size() - 1) {
                labels.add("Aşağı taşı");
                actions.add(() -> Store.get().move(local, idx, idx + 1));
            }
        }
        a.songMenu(t, anchor, labels, actions);
    }
}
