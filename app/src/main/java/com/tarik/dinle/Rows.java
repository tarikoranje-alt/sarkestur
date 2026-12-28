package com.tarik.dinle;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import java.util.ArrayList;
import java.util.List;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Listelerde kullanilan satirlar ve tek bir ortak adaptor. */
final class Rows {
    private Rows() { }

    interface SongHost {
        void onSongClick(Track t);

        void onSongMore(Track t, View anchor);
    }

    static final class Header {
        final String title, action;
        final int actionIcon;
        final Runnable onAction;

        Header(String title, String action, int actionIcon, Runnable onAction) {
            this.title = title;
            this.action = action;
            this.actionIcon = actionIcon;
            this.onAction = onAction;
        }
    }

    /** Yatay kayan kart seridi (son calinanlar, senin icin). */
    static final class Carousel {
        final List<Track> tracks;

        Carousel(List<Track> tracks) {
            this.tracks = tracks;
        }
    }

    /** Secilebilir cipler (filtreler). */
    static final class Chips {
        final String[] labels;
        final int selected;
        final java.util.function.IntConsumer onPick;

        Chips(String[] labels, int selected, java.util.function.IntConsumer onPick) {
            this.labels = labels;
            this.selected = selected;
            this.onPick = onPick;
        }
    }

    static final class Loading { }

    static final Loading LOADING = new Loading();

    static final class Suggestion {
        final String text;
        final boolean history;

        Suggestion(String text, boolean history) {
            this.text = text;
            this.history = history;
        }
    }

    interface SuggestionHost {
        void onSuggestion(String text);

        void onFill(String text);

        void onRemove(String text);
    }

    private static final int T_HEADER = 0, T_SONG = 1, T_LIST = 2, T_YTLIST = 3, T_LOADING = 4,
            T_SUGGEST = 5, T_CAROUSEL = 6, T_CHIPS = 7, T_ARTIST = 8;

    static final class Adapter extends BaseAdapter {
        final MainActivity a;
        final List<Object> items = new ArrayList<>();
        SongHost songs;
        SuggestionHost suggestions;
        /** Kart seridindeki sarkiya dokununca (liste + indeks). */
        java.util.function.BiConsumer<List<Track>, Integer> onCard;

        Adapter(MainActivity a) {
            this.a = a;
        }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public int getViewTypeCount() { return 9; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int p) { return false; }

        @Override
        public int getItemViewType(int p) {
            Object o = items.get(p);
            if (o instanceof Header) return T_HEADER;
            if (o instanceof Track) return T_SONG;
            if (o instanceof Store.Playlist) return T_LIST;
            if (o instanceof Yt.PlaylistRef) return T_YTLIST;
            if (o instanceof Loading) return T_LOADING;
            if (o instanceof Suggestion) return T_SUGGEST;
            if (o instanceof Carousel) return T_CAROUSEL;
            if (o instanceof Chips) return T_CHIPS;
            if (o instanceof Yt.ArtistRef) return T_ARTIST;
            return AdapterView.ITEM_VIEW_TYPE_IGNORE;
        }

        @Override
        public View getView(int p, View v, ViewGroup parent) {
            Object o = items.get(p);
            switch (getItemViewType(p)) {
                case T_HEADER:
                    if (v == null) v = headerRow(a);
                    bindHeader(v, (Header) o);
                    return v;
                case T_SONG:
                    if (v == null) v = songRow(a, this);
                    bindSong((SongVH) v.getTag(), (Track) o);
                    return v;
                case T_LIST:
                    if (v == null) v = listRow(a);
                    bindList((ListVH) v.getTag(), (Store.Playlist) o);
                    return v;
                case T_YTLIST:
                    if (v == null) v = ytListRow(a);
                    bindYtList((YtVH) v.getTag(), (Yt.PlaylistRef) o);
                    return v;
                case T_LOADING:
                    return v != null ? v : loadingRow(a);
                case T_SUGGEST:
                    if (v == null) v = suggestRow(a, this);
                    bindSuggest((SugVH) v.getTag(), (Suggestion) o);
                    return v;
                case T_CAROUSEL:
                    if (v == null) v = carouselRow(a);
                    bindCarousel(a, this, v, (Carousel) o);
                    return v;
                case T_CHIPS:
                    if (v == null) v = chipsRow(a);
                    bindChips(a, v, (Chips) o);
                    return v;
                case T_ARTIST:
                    if (v == null) v = artistRow(a);
                    bindArtist((ArtistVH) v.getTag(), (Yt.ArtistRef) o);
                    return v;
                default:
                    return (View) o;
            }
        }
    }

    /* ------------------------------------------------------------- baslik */

    private static View headerRow(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(18), dp(8), dp(4));
        TextView title = Ui.oneLine(Ui.text(c, 20, Ui.TEXT, true));
        row.addView(title, Ui.lpw(WRAP));
        LinearLayout action = new LinearLayout(c);
        action.setOrientation(LinearLayout.HORIZONTAL);
        action.setGravity(Gravity.CENTER_VERTICAL);
        action.setPadding(dp(10), dp(8), dp(12), dp(8));
        action.setBackground(Ui.rippleRound(Color.TRANSPARENT, 18));
        ImageView ic = Ui.icon(c, R.drawable.ic_add, Ui.ACCENT);
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        action.addView(ic, Ui.lp(dp(18), dp(18)));
        TextView at = Ui.text(c, 14, Ui.ACCENT, true);
        LinearLayout.LayoutParams lp = Ui.lp(WRAP, WRAP);
        lp.leftMargin = dp(6);
        action.addView(at, lp);
        row.addView(action, Ui.lp(WRAP, WRAP));
        row.setTag(new View[]{title, action, ic, at});
        return row;
    }

    private static void bindHeader(View v, Header h) {
        View[] p = (View[]) v.getTag();
        ((TextView) p[0]).setText(h.title);
        if (h.action == null) {
            p[1].setVisibility(View.GONE);
        } else {
            p[1].setVisibility(View.VISIBLE);
            ((ImageView) p[2]).setImageResource(h.actionIcon);
            ((TextView) p[3]).setText(h.action);
            p[1].setOnClickListener(x -> h.onAction.run());
        }
    }

    /* -------------------------------------------------------------- sarki */

    static final class SongVH {
        ImageView thumb, save, more;
        TextView dur, title, sub;
        DownloadButton dl;
        Track t;
    }

    static FrameLayout thumbBox(Context c, int w, int h, float radius) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(Ui.round(Ui.PLACEHOLDER, radius));
        Ui.clipRound(box, radius);
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(iv, new FrameLayout.LayoutParams(MATCH, MATCH));
        box.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        return box;
    }

    private static View songRow(MainActivity a, Adapter ad) {
        SongVH h = new SongVH();
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(7), dp(4), dp(7));
        row.setBackground(Ui.rippleRect());
        row.setMinimumHeight(dp(72));

        FrameLayout box = thumbBox(a, dp(100), dp(56), 8);
        h.thumb = (ImageView) box.getChildAt(0);
        h.dur = Ui.text(a, 10.5f, Color.WHITE, true);
        h.dur.setBackground(Ui.round(0xCC000000, 4));
        h.dur.setPadding(dp(4), dp(1), dp(4), dp(1));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.END);
        dlp.setMargins(0, 0, dp(4), dp(4));
        box.addView(h.dur, dlp);
        row.addView(box);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        h.title = Ui.text(a, 15, Ui.TEXT, true);
        h.title.setMaxLines(2);
        h.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.sub = Ui.oneLine(Ui.text(a, 13, Ui.TEXT2, false));
        col.addView(h.title);
        col.addView(h.sub);
        LinearLayout.LayoutParams clp = Ui.lpw(WRAP);
        clp.leftMargin = dp(12);
        clp.rightMargin = dp(2);
        row.addView(col, clp);

        h.save = Ui.icon(a, R.drawable.ic_bookmark_border, Ui.TEXT2);
        h.save.setBackground(Ui.rippleBorderless());
        row.addView(h.save, Ui.lp(dp(40), dp(48)));
        h.dl = new DownloadButton(a);
        row.addView(h.dl, Ui.lp(dp(40), dp(48)));
        h.more = Ui.icon(a, R.drawable.ic_more, Ui.TEXT2);
        h.more.setBackground(Ui.rippleBorderless());
        h.more.setContentDescription("Diğer");
        row.addView(h.more, Ui.lp(dp(40), dp(48)));

        row.setOnClickListener(v -> {
            if (h.t != null && ad.songs != null) ad.songs.onSongClick(h.t);
        });
        row.setOnLongClickListener(v -> {
            if (h.t != null && ad.songs != null) ad.songs.onSongMore(h.t, h.more);
            return true;
        });
        h.save.setOnClickListener(v -> {
            if (h.t != null) a.toggleSave(h.t);
        });
        h.dl.setOnClickListener(v -> {
            if (h.t != null) a.downloadClick(h.t, h.dl);
        });
        h.more.setOnClickListener(v -> {
            if (h.t != null && ad.songs != null) ad.songs.onSongMore(h.t, h.more);
        });
        row.setTag(h);
        return row;
    }

    private static void bindSong(SongVH h, Track t) {
        h.t = t;
        Images.load(h.thumb, t.thumb());
        if (t.duration > 0) {
            h.dur.setVisibility(View.VISIBLE);
            h.dur.setText(Track.formatDuration(t.duration));
        } else {
            h.dur.setVisibility(View.GONE);
        }
        h.title.setText(t.title == null || t.title.isEmpty() ? "…" : t.title);
        h.title.setTextColor(Player.get().isCurrent(t.id) ? Ui.ACCENT : Ui.TEXT);
        h.sub.setText(t.artist);
        boolean saved = Store.get().isSaved(t.id);
        h.save.setImageResource(saved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
        h.save.setImageTintList(ColorStateList.valueOf(saved ? Ui.ACCENT : Ui.TEXT2));
        h.save.setContentDescription(saved ? "Kaydedildi" : "Kaydet");
        h.dl.bind(t.id);
    }

    /* ------------------------------------------------------ kendi listen */

    static final class ListVH {
        ImageView cover, icon;
        TextView title, sub;
        Store.Playlist p;
    }

    private static View listRow(MainActivity a) {
        ListVH h = new ListVH();
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(6));
        row.setBackground(Ui.rippleRect());
        row.setMinimumHeight(dp(68));
        FrameLayout box = thumbBox(a, dp(56), dp(56), 10);
        h.cover = (ImageView) box.getChildAt(0);
        h.icon = Ui.icon(a, R.drawable.ic_queue_music, Ui.TEXT2);
        box.addView(h.icon, new FrameLayout.LayoutParams(MATCH, MATCH));
        row.addView(box);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        h.title = Ui.oneLine(Ui.text(a, 16, Ui.TEXT, true));
        h.sub = Ui.oneLine(Ui.text(a, 13, Ui.TEXT2, false));
        col.addView(h.title);
        col.addView(h.sub);
        LinearLayout.LayoutParams clp = Ui.lpw(WRAP);
        clp.leftMargin = dp(14);
        row.addView(col, clp);
        row.setOnClickListener(v -> {
            if (h.p != null) a.openLocal(h.p);
        });
        row.setTag(h);
        return row;
    }

    private static void bindList(ListVH h, Store.Playlist p) {
        h.p = p;
        String cover = Store.get().coverOf(p);
        Images.load(h.cover, cover);
        h.icon.setVisibility(cover == null ? View.VISIBLE : View.GONE);
        h.title.setText(p.name);
        int n = p.ids.size();
        h.sub.setText(n == 0 ? "Boş liste" : n + " şarkı");
    }

    /* --------------------------------------------- YouTube oynatma listesi */

    static final class YtVH {
        ImageView thumb, save;
        TextView count, title, sub;
        Yt.PlaylistRef r;
    }

    private static View ytListRow(MainActivity a) {
        YtVH h = new YtVH();
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(7), dp(4), dp(7));
        row.setBackground(Ui.rippleRect());
        row.setMinimumHeight(dp(72));
        FrameLayout box = thumbBox(a, dp(100), dp(56), 8);
        h.thumb = (ImageView) box.getChildAt(0);
        LinearLayout overlay = new LinearLayout(a);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER);
        overlay.setBackgroundColor(0xB3000000);
        ImageView qi = Ui.icon(a, R.drawable.ic_queue_music, Color.WHITE);
        overlay.addView(qi, Ui.lp(dp(22), dp(22)));
        h.count = Ui.text(a, 11, Color.WHITE, true);
        overlay.addView(h.count, Ui.lp(WRAP, WRAP));
        box.addView(overlay, new FrameLayout.LayoutParams(dp(42), MATCH, Gravity.END));
        row.addView(box);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        h.title = Ui.text(a, 15, Ui.TEXT, true);
        h.title.setMaxLines(2);
        h.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.sub = Ui.oneLine(Ui.text(a, 13, Ui.TEXT2, false));
        col.addView(h.title);
        col.addView(h.sub);
        LinearLayout.LayoutParams clp = Ui.lpw(WRAP);
        clp.leftMargin = dp(12);
        row.addView(col, clp);

        h.save = Ui.icon(a, R.drawable.ic_bookmark_border, Ui.TEXT2);
        h.save.setBackground(Ui.rippleBorderless());
        row.addView(h.save, Ui.lp(dp(48), dp(48)));

        row.setOnClickListener(v -> {
            if (h.r != null) a.openRemote(h.r);
        });
        h.save.setOnClickListener(v -> {
            if (h.r != null) a.saveYtList(h.r.url, h.r.title);
        });
        row.setTag(h);
        return row;
    }

    private static void bindYtList(YtVH h, Yt.PlaylistRef r) {
        h.r = r;
        Images.load(h.thumb, r.thumb);
        h.count.setText(r.count >= 0 ? String.valueOf(r.count) : r.count == -2 ? "Mix" : "");
        h.title.setText(r.title);
        String sub = r.url != null && r.url.contains("list=OLAK") ? "Albüm" : "Liste";
        if (r.uploader != null && !r.uploader.isEmpty()) sub += " · " + r.uploader;
        h.sub.setText(sub);
        boolean saved = Store.get().bySource(r.url) != null;
        h.save.setImageResource(saved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
        h.save.setImageTintList(ColorStateList.valueOf(saved ? Ui.ACCENT : Ui.TEXT2));
        h.save.setContentDescription(saved ? "Liste kaydedildi" : "Listeyi kaydet");
    }

    /* --------------------------------------------------------- yukleniyor */

    private static View loadingRow(Context c) {
        FrameLayout f = new FrameLayout(c);
        ProgressBar pb = new ProgressBar(c);
        pb.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        f.addView(pb, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        f.setMinimumHeight(dp(64));
        f.setLayoutParams(new android.widget.AbsListView.LayoutParams(MATCH, dp(64)));
        return f;
    }

    /* ------------------------------------------------------------- oneri */

    static final class SugVH {
        ImageView icon, action;
        TextView text;
        Suggestion s;
    }

    private static View suggestRow(MainActivity a, Adapter ad) {
        SugVH h = new SugVH();
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), 0, dp(4), 0);
        row.setBackground(Ui.rippleRect());
        row.setMinimumHeight(dp(52));
        h.icon = Ui.icon(a, R.drawable.ic_search, Ui.TEXT2);
        row.addView(h.icon, Ui.lp(dp(24), dp(24)));
        h.text = Ui.oneLine(Ui.text(a, 16, Ui.TEXT, false));
        LinearLayout.LayoutParams lp = Ui.lpw(WRAP);
        lp.leftMargin = dp(16);
        row.addView(h.text, lp);
        h.action = Ui.icon(a, R.drawable.ic_north_west, Ui.TEXT2);
        h.action.setBackground(Ui.rippleBorderless());
        row.addView(h.action, Ui.lp(dp(48), dp(48)));
        row.setOnClickListener(v -> {
            if (h.s != null && ad.suggestions != null) ad.suggestions.onSuggestion(h.s.text);
        });
        h.action.setOnClickListener(v -> {
            if (h.s == null || ad.suggestions == null) return;
            if (h.s.history) ad.suggestions.onRemove(h.s.text);
            else ad.suggestions.onFill(h.s.text);
        });
        row.setTag(h);
        return row;
    }

    private static void bindSuggest(SugVH h, Suggestion s) {
        h.s = s;
        h.icon.setImageResource(s.history ? R.drawable.ic_history : R.drawable.ic_search);
        h.text.setText(s.text);
        h.action.setImageResource(s.history ? R.drawable.ic_close : R.drawable.ic_north_west);
        h.action.setContentDescription(s.history ? "Geçmişten sil" : "Kutucuğa yaz");
    }

    /* --------------------------------------------------------- kart seridi */

    private static View carouselRow(MainActivity a) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(dp(12), dp(4), dp(12), dp(6));
        LinearLayout strip = new LinearLayout(a);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(strip);
        hs.setTag(strip);
        return hs;
    }

    private static void bindCarousel(MainActivity a, Adapter ad, View v, Carousel c) {
        LinearLayout strip = (LinearLayout) v.getTag();
        // ayni liste ise yeniden kurma (kaydirma konumu kaybolmasin)
        StringBuilder sig = new StringBuilder();
        for (Track t : c.tracks) sig.append(t.id).append(',');
        String key = sig.toString();
        if (key.equals(strip.getTag()) && strip.getChildCount() == c.tracks.size()) {
            for (int i = 0; i < strip.getChildCount(); i++) {
                TextView title = (TextView) ((ViewGroup) strip.getChildAt(i)).getChildAt(1);
                title.setTextColor(Player.get().isCurrent(c.tracks.get(i).id) ? Ui.ACCENT : Ui.TEXT);
            }
            return;
        }
        strip.setTag(key);
        strip.removeAllViews();
        v.scrollTo(0, 0);
        for (int i = 0; i < c.tracks.size(); i++) {
            final Track t = c.tracks.get(i);
            final int idx = i;
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(4), dp(4), dp(4), dp(4));
            card.setBackground(Ui.rippleRound(Color.TRANSPARENT, 12));
            FrameLayout box = thumbBox(a, dp(156), dp(88), 10);
            Images.load((ImageView) box.getChildAt(0), t.thumb());
            card.addView(box);
            TextView title = Ui.text(a, 13.5f, Player.get().isCurrent(t.id) ? Ui.ACCENT : Ui.TEXT, true);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setText(t.title);
            LinearLayout.LayoutParams tl = Ui.lp(dp(156), WRAP);
            tl.topMargin = dp(6);
            card.addView(title, tl);
            TextView sub = Ui.oneLine(Ui.text(a, 12, Ui.TEXT2, false));
            sub.setText(t.artist);
            card.addView(sub, Ui.lp(dp(156), WRAP));
            card.setOnClickListener(x -> {
                if (ad.onCard != null) ad.onCard.accept(c.tracks, idx);
            });
            card.setOnLongClickListener(x -> {
                a.songMenu(t, x, null, null);
                return true;
            });
            strip.addView(card, Ui.lp(WRAP, WRAP));
        }
    }

    /* ---------------------------------------------------------------- cipler */

    static View chipsRow(MainActivity a) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setPadding(dp(14), dp(4), dp(14), dp(6));
        hs.setClipToPadding(false);
        LinearLayout strip = new LinearLayout(a);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(strip);
        hs.setTag(strip);
        return hs;
    }

    static void bindChips(MainActivity a, View v, Chips c) {
        LinearLayout strip = (LinearLayout) v.getTag();
        strip.removeAllViews();
        for (int i = 0; i < c.labels.length; i++) {
            final int idx = i;
            boolean on = i == c.selected;
            TextView chip = Ui.text(a, 14, on ? Ui.ON_ACCENT : Ui.TEXT, true);
            chip.setText(c.labels[i]);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), 0, dp(16), 0);
            chip.setBackground(new android.graphics.drawable.RippleDrawable(
                    ColorStateList.valueOf(Ui.RIPPLE), Ui.round(on ? Ui.ACCENT : Ui.SURFACE2, 18),
                    Ui.round(Color.WHITE, 18)));
            chip.setOnClickListener(x -> c.onPick.accept(idx));
            LinearLayout.LayoutParams lp = Ui.lp(WRAP, dp(36));
            lp.rightMargin = dp(8);
            strip.addView(chip, lp);
        }
    }

    /* -------------------------------------------------------------- sanatci */

    static final class ArtistVH {
        ImageView avatar;
        TextView name, sub;
        Yt.ArtistRef r;
    }

    private static View artistRow(MainActivity a) {
        ArtistVH h = new ArtistVH();
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setBackground(Ui.rippleRect());
        row.setMinimumHeight(dp(76));
        FrameLayout box = thumbBox(a, dp(60), dp(60), 30);
        h.avatar = (ImageView) box.getChildAt(0);
        box.addView(Ui.icon(a, R.drawable.ic_person, Ui.TEXT2), 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        row.addView(box);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        h.name = Ui.oneLine(Ui.text(a, 16, Ui.TEXT, true));
        h.sub = Ui.oneLine(Ui.text(a, 13, Ui.TEXT2, false));
        col.addView(h.name);
        col.addView(h.sub);
        LinearLayout.LayoutParams cl = Ui.lpw(WRAP);
        cl.leftMargin = dp(14);
        row.addView(col, cl);
        row.setOnClickListener(x -> {
            if (h.r != null) a.openArtist(h.r.url, h.r.name);
        });
        row.setTag(h);
        return row;
    }

    private static void bindArtist(ArtistVH h, Yt.ArtistRef r) {
        h.r = r;
        Images.load(h.avatar, r.avatar);
        h.name.setText(r.name);
        h.sub.setText(r.subscribers > 0 ? "Sanatçı · " + subs(r.subscribers) + " abone" : "Sanatçı");
    }

    static String subs(long n) {
        if (n >= 1_000_000) return String.format(new java.util.Locale("tr"), "%.1f Mn", n / 1e6);
        if (n >= 1_000) return String.format(new java.util.Locale("tr"), "%.0f B", n / 1e3);
        return String.valueOf(n);
    }
}
