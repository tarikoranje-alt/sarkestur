package com.tarik.dinle;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.tarik.dinle.core.Track;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/**
 * Ilk ekran: ustte arama. Hic bir sey yoksa bombos; dinledikce / kaydettikce
 * son calinanlar, senin icin, listelerin ve kaydettiklerin gorunur.
 */
final class HomePage extends Page implements Rows.SongHost {
    private static final String[] SORTS = {"Son eklenen", "A–Z", "Sanatçı"};
    private boolean onlyDownloaded;

    private TextView hint;

    HomePage(MainActivity a) {
        super(a);
    }

    @Override
    View create() {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(4), dp(6));

        LinearLayout pill = new LinearLayout(a);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(16), 0, dp(16), 0);
        pill.setBackground(Ui.rippleRound(Ui.SURFACE2, 26));
        pill.addView(Ui.icon(a, R.drawable.ic_search, Ui.TEXT2), Ui.lp(dp(24), dp(24)));
        hint = Ui.oneLine(Ui.text(a, 16, Ui.TEXT2, false));
        hint.setText(Kid.searchHint());
        LinearLayout.LayoutParams hlp = Ui.lpw(WRAP);
        hlp.leftMargin = dp(12);
        pill.addView(hint, hlp);
        pill.setOnClickListener(v -> a.openSearch());
        pill.setContentDescription("Ara");
        bar.addView(pill, Ui.lpw(dp(52)));

        ImageView theme = Ui.iconButton(a, Ui.dark ? R.drawable.ic_sun : R.drawable.ic_moon, Ui.TEXT,
                Ui.dark ? "Açık mod" : "Karanlık mod", v -> a.toggleTheme());
        LinearLayout.LayoutParams tlp = Ui.lp(dp(46), dp(48));
        tlp.leftMargin = dp(2);
        bar.addView(theme, tlp);
        bar.addView(Ui.iconButton(a, R.drawable.ic_settings, Ui.TEXT, "Ayarlar", v -> a.openSettings()),
                Ui.lp(dp(46), dp(48)));
        root.addView(bar, Ui.lp(MATCH, WRAP));

        ListView list = a.newList();
        adapter = new Rows.Adapter(a);
        adapter.songs = this;
        adapter.onCard = (l, i) -> Player.get().play(new ArrayList<>(l), i);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        rebuild();
        return root;
    }

    private static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 5) return "İyi geceler";
        if (h < 12) return "Günaydın";
        if (h < 18) return "İyi günler";
        return "İyi akşamlar";
    }

    private List<Track> library() {
        List<Track> l = Store.get().savedTracks();
        if (onlyDownloaded) {
            List<Track> d = new ArrayList<>();
            for (Track t : l) if (t.file != null) d.add(t);
            l = d;
        }
        int sort = Prefs.sort();
        Locale tr = new Locale("tr");
        if (sort == 1) l.sort((x, y) -> x.title.toLowerCase(tr).compareTo(y.title.toLowerCase(tr)));
        else if (sort == 2) l.sort((x, y) -> {
            int c = String.valueOf(x.artist).toLowerCase(tr).compareTo(String.valueOf(y.artist).toLowerCase(tr));
            return c != 0 ? c : x.title.toLowerCase(tr).compareTo(y.title.toLowerCase(tr));
        });
        return l;
    }

    private void rebuild() {
        if (hint != null) hint.setText(Kid.searchHint());
        adapter.items.clear();
        Store s = Store.get();
        List<Track> recent = s.recentTracks();
        boolean any = !s.isEmpty() || !recent.isEmpty();
        if (any) {
            adapter.items.add(new Rows.Header(greeting(), null, 0, null));
            if (!recent.isEmpty()) {
                adapter.items.add(new Rows.Header("Son çalınanlar", null, 0, null));
                adapter.items.add(new Rows.Carousel(recent.size() > 15 ? recent.subList(0, 15) : recent));
            }
            adapter.items.add(new Rows.Header("Listelerim", "Yeni liste", R.drawable.ic_add,
                    () -> Dialogs.newPlaylist(a, null)));
            adapter.items.addAll(s.playlists());
            if (!s.savedTracks().isEmpty()) {
                List<Track> lib = library();
                adapter.items.add(new Rows.Header("Kaydedilenler", "Tümünü çal", R.drawable.ic_play,
                        () -> {
                            List<Track> l = library();
                            if (!l.isEmpty()) Player.get().play(l, 0);
                        }));
                adapter.items.add(new Rows.Chips(new String[]{"Tümü", "İndirilenler", "⇅ " + SORTS[Prefs.sort()]},
                        onlyDownloaded ? 1 : 0, i -> {
                            if (i == 2) {
                                Prefs.setSort((Prefs.sort() + 1) % SORTS.length);
                                a.snack("Sıralama: " + SORTS[Prefs.sort()], null, null);
                            } else {
                                onlyDownloaded = i == 1;
                            }
                            rebuild();
                        }));
                if (lib.isEmpty()) {
                    TextView empty = Ui.text(a, 14, Ui.TEXT2, false);
                    empty.setText("Henüz indirilen şarkı yok. Bir şarkının yanındaki ⬇ ile indir.");
                    empty.setPadding(dp(20), dp(12), dp(20), dp(12));
                    empty.setLayoutParams(new android.widget.AbsListView.LayoutParams(MATCH, WRAP));
                    adapter.items.add(empty);
                }
                adapter.items.addAll(lib);
            }
        }
        adapter.notifyDataSetChanged();
    }

    @Override
    void onStoreChanged() {
        rebuild();
    }

    @Override
    public void onSongClick(Track t) {
        List<Track> lib = library();
        int i = 0;
        for (int k = 0; k < lib.size(); k++) if (lib.get(k).id.equals(t.id)) i = k;
        Player.get().play(lib, i);
    }

    @Override
    public void onSongMore(Track t, View anchor) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add("Kaydedilenlerden çıkar");
        actions.add(() -> a.toggleSave(t));
        a.songMenu(t, anchor, labels, actions);
    }
}
