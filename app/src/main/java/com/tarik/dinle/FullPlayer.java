package com.tarik.dinle;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import com.tarik.dinle.core.Track;

import java.util.ArrayList;
import java.util.List;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Mini oynaticiya dokununca acilan buyuk oynatici. */
final class FullPlayer {
    private final MainActivity a;
    final FrameLayout root;
    private ImageView art, playIcon, leftBtn, rightBtn, nextBtn;
    private TextView leftLabel, rightLabel;
    private FrameLayout artBox;
    private LyricsView lyrics;
    private ProgressBar artSpinner, playSpinner;
    private TextView title, artist, elapsed, total, errorText, label, upNext;
    private SeekBar seek;
    private LinearLayout saveBtn, dlBtn;
    private LinearLayout[] tools = new LinearLayout[4];
    private boolean open, dragging, lyricsOpen;
    private String artFor, colorFor;

    FullPlayer(MainActivity a) {
        this.a = a;
        root = new FrameLayout(a);
        root.setBackgroundColor(Ui.BG);
        root.setClickable(true);
        root.setVisibility(View.GONE);
        build();
    }

    boolean isOpen() {
        return open;
    }

    private void build() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(4), dp(22), dp(14));
        root.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        // ust cubuk
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.iconButton(a, R.drawable.ic_expand, Ui.TEXT, "Küçült", v -> close()));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        label = Ui.text(a, 12, Ui.TEXT2, true);
        label.setText("ŞİMDİ ÇALIYOR");
        label.setLetterSpacing(0.08f);
        upNext = Ui.oneLine(Ui.text(a, 12.5f, Ui.TEXT, false));
        upNext.setGravity(Gravity.CENTER);
        label.setGravity(Gravity.CENTER);
        mid.addView(label, Ui.lp(MATCH, WRAP));
        mid.addView(upNext, Ui.lp(MATCH, WRAP));
        top.addView(mid, Ui.lpw(WRAP));
        ImageView more = Ui.iconButton(a, R.drawable.ic_more, Ui.TEXT, "Diğer", null);
        more.setOnClickListener(this::menu);
        top.addView(more);
        LinearLayout.LayoutParams tlp = Ui.lp(MATCH, WRAP);
        tlp.leftMargin = -dp(12);
        tlp.rightMargin = -dp(12);
        col.addView(top, tlp);

        // sahne: kapak ya da sozler
        FrameLayout stage = new FrameLayout(a);
        artBox = new FrameLayout(a) {
            @Override
            protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
            }
        };
        artBox.setBackground(Ui.round(Ui.PLACEHOLDER, 18));
        Ui.clipRound(artBox, 18);
        artBox.setElevation(dp(Ui.dark ? 0 : 6));
        art = new ImageView(a);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artBox.addView(art, new FrameLayout.LayoutParams(MATCH, MATCH));
        artSpinner = new ProgressBar(a);
        artSpinner.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        artBox.addView(artSpinner, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
        artBox.setOnClickListener(v -> setLyricsOpen(true));
        stage.addView(artBox, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL));
        lyrics = new LyricsView(a);
        lyrics.setVisibility(View.GONE);
        lyrics.setOnClickListener(v -> setLyricsOpen(false));
        stage.addView(lyrics, new FrameLayout.LayoutParams(MATCH, MATCH));
        col.addView(stage, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        title = Ui.text(a, 21, Ui.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = Ui.lp(MATCH, WRAP);
        tl.topMargin = dp(14);
        col.addView(title, tl);
        artist = Ui.oneLine(Ui.text(a, 15, Ui.TEXT2, false));
        artist.setOnClickListener(v -> {
            Track t = Player.get().current();
            if (t != null) a.goToArtist(t);
        });
        LinearLayout.LayoutParams al = Ui.lp(MATCH, WRAP);
        al.topMargin = dp(2);
        col.addView(artist, al);

        seek = new SeekBar(a);
        seek.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.TEXT2));
        seek.setPadding(dp(4), dp(8), dp(4), dp(8));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) elapsed.setText(Track.formatDuration(p / 1000));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                Player.get().seekTo(s.getProgress());
            }
        });
        LinearLayout.LayoutParams sl = Ui.lp(MATCH, WRAP);
        sl.topMargin = dp(10);
        sl.leftMargin = -dp(4);
        sl.rightMargin = -dp(4);
        col.addView(seek, sl);

        LinearLayout times = new LinearLayout(a);
        times.setOrientation(LinearLayout.HORIZONTAL);
        elapsed = Ui.text(a, 12, Ui.TEXT2, false);
        total = Ui.text(a, 12, Ui.TEXT2, false);
        total.setGravity(Gravity.END);
        times.addView(elapsed, Ui.lpw(WRAP));
        times.addView(total, Ui.lpw(WRAP));
        col.addView(times, Ui.lp(MATCH, WRAP));

        // kontroller: kisa sarkida karistir/tekrar, uzun bolumde 15 sn
        LinearLayout controls = new LinearLayout(a);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        FrameLayout lb = sideButton(true);
        FrameLayout rb = sideButton(false);
        ImageView prev = bigIcon(R.drawable.ic_prev, "Önceki", v -> Player.get().prev());
        ImageView next = bigIcon(R.drawable.ic_next, "Sonraki", v -> Player.get().next());
        nextBtn = next;
        FrameLayout play = new FrameLayout(a);
        play.setBackground(Ui.rippleRound(Ui.ACCENT, 38));
        play.setContentDescription("Çal / duraklat");
        play.setOnClickListener(v -> Player.get().toggle());
        playIcon = Ui.icon(a, R.drawable.ic_play, Ui.ON_ACCENT);
        playIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        play.addView(playIcon, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
        playSpinner = new ProgressBar(a);
        playSpinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.ON_ACCENT));
        play.addView(playSpinner, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        controls.addView(lb, Ui.lp(dp(52), dp(52)));
        controls.addView(new View(a), Ui.lpw(1));
        controls.addView(prev, Ui.lp(dp(58), dp(58)));
        LinearLayout.LayoutParams pl = Ui.lp(dp(74), dp(74));
        pl.leftMargin = pl.rightMargin = dp(12);
        controls.addView(play, pl);
        controls.addView(next, Ui.lp(dp(58), dp(58)));
        controls.addView(new View(a), Ui.lpw(1));
        controls.addView(rb, Ui.lp(dp(52), dp(52)));
        LinearLayout.LayoutParams cl = Ui.lp(MATCH, WRAP);
        cl.topMargin = dp(8);
        col.addView(controls, cl);

        errorText = Ui.text(a, 13.5f, 0xFFE5484D, false);
        errorText.setGravity(Gravity.CENTER);
        errorText.setVisibility(View.GONE);
        LinearLayout.LayoutParams el = Ui.lp(MATCH, WRAP);
        el.topMargin = dp(6);
        col.addView(errorText, el);

        // arac cubugu: sozler, sira, uyku, hiz
        LinearLayout toolRow = new LinearLayout(a);
        toolRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] icons = {R.drawable.ic_lyrics, R.drawable.ic_queue_music, R.drawable.ic_timer, R.drawable.ic_speed};
        String[] names = {"Sözler", "Sıra", "Uyku", "1x"};
        Runnable[] acts = {() -> setLyricsOpen(!lyricsOpen), () -> Sheets.queue(a), () -> Sheets.sleep(a),
                () -> Sheets.speed(a)};
        for (int i = 0; i < 4; i++) {
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.rippleRound(Color.TRANSPARENT, 14));
            t.setPadding(0, dp(6), 0, dp(4));
            ImageView iv = Ui.icon(a, icons[i], Ui.TEXT2);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            t.addView(iv, Ui.lp(dp(22), dp(22)));
            TextView tv = Ui.text(a, 11.5f, Ui.TEXT2, true);
            tv.setText(names[i]);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tvl = Ui.lp(WRAP, WRAP);
            tvl.topMargin = dp(2);
            t.addView(tv, tvl);
            final Runnable r = acts[i];
            t.setOnClickListener(v -> r.run());
            t.setContentDescription(names[i]);
            tools[i] = t;
            toolRow.addView(t, Ui.lpw(WRAP));
        }
        LinearLayout.LayoutParams trl = Ui.lp(MATCH, WRAP);
        trl.topMargin = dp(8);
        col.addView(toolRow, trl);

        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        saveBtn = Ui.pill(a, R.drawable.ic_bookmark_border, "Kaydet", false, v -> {
            Track t = Player.get().current();
            if (t != null) a.toggleSave(t);
        });
        dlBtn = Ui.pill(a, R.drawable.ic_download, "İndir", false, v -> {
            Track t = Player.get().current();
            if (t != null) a.downloadClick(t, v);
        });
        LinearLayout addBtn = Ui.pill(a, R.drawable.ic_playlist_add, "Listeye", false, v -> {
            Track t = Player.get().current();
            if (t != null) Dialogs.addToPlaylist(a, t);
        });
        for (LinearLayout b : new LinearLayout[]{saveBtn, dlBtn, addBtn}) {
            b.setPadding(dp(8), 0, dp(10), 0);
            ((TextView) b.findViewWithTag("label")).setTextSize(13);
        }
        actions.addView(saveBtn, Ui.lpw(dp(44)));
        LinearLayout.LayoutParams g = Ui.lpw(dp(44));
        g.leftMargin = dp(8);
        actions.addView(dlBtn, g);
        LinearLayout.LayoutParams g2 = Ui.lpw(dp(44));
        g2.leftMargin = dp(8);
        actions.addView(addBtn, g2);
        LinearLayout.LayoutParams acl = Ui.lp(MATCH, WRAP);
        acl.topMargin = dp(10);
        col.addView(actions, acl);

        // Asagi kaydirarak kapatma
        root.setOnTouchListener(new View.OnTouchListener() {
            float startY;
            boolean tracking;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY = e.getRawY();
                        tracking = true;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (tracking) root.setTranslationY(Math.max(0, e.getRawY() - startY));
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        tracking = false;
                        if (root.getTranslationY() > dp(120)) close();
                        else root.animate().translationY(0).setDuration(150).start();
                        return true;
                }
                return false;
            }
        });
    }

    /** Karistir/tekrar ya da 15 sn geri/ileri (uzun bolumlerde). */
    private FrameLayout sideButton(boolean left) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.rippleBorderless());
        ImageView iv = Ui.icon(a, left ? R.drawable.ic_shuffle : R.drawable.ic_repeat, Ui.TEXT2);
        f.addView(iv, new FrameLayout.LayoutParams(MATCH, MATCH));
        TextView t = Ui.text(a, 10, Ui.TEXT2, true);
        t.setText("15");
        t.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        f.addView(t, lp);
        if (left) {
            leftBtn = iv;
            leftLabel = t;
        } else {
            rightBtn = iv;
            rightLabel = t;
        }
        f.setOnClickListener(v -> {
            Player p = Player.get();
            if (p.isLong()) p.skipBy(left ? -15000 : 15000);
            else if (left) p.setShuffle(!p.shuffle());
            else p.cycleRepeat();
        });
        return f;
    }

    private ImageView bigIcon(int res, String desc, View.OnClickListener l) {
        ImageView iv = Ui.icon(a, res, Ui.TEXT);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(12), dp(12), dp(12), dp(12));
        iv.setBackground(Ui.rippleBorderless());
        iv.setContentDescription(desc);
        iv.setOnClickListener(l);
        return iv;
    }

    private void menu(View anchor) {
        Track t = Player.get().current();
        if (t == null) return;
        List<String> l = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        l.add("Sanatçıya git");
        r.add(() -> a.goToArtist(t));
        l.add("Radyoyu başlat");
        r.add(() -> {
            Player.get().startRadio(t);
            a.snack("Radyo: “" + t.title + "” ve benzerleri", null, null);
        });
        l.add("Paylaş");
        r.add(() -> a.share(t));
        l.add("Ekolayzer");
        r.add(() -> Sheets.equalizer(a));
        l.add("Uyku zamanlayıcısı");
        r.add(() -> Sheets.sleep(a));
        l.add("Çalma hızı");
        r.add(() -> Sheets.speed(a));
        a.menu(anchor, l, r);
    }

    private void setLyricsOpen(boolean on) {
        lyricsOpen = on;
        Track t = Player.get().current();
        if (on && t != null) lyrics.setTrack(t);
        lyrics.setVisibility(on ? View.VISIBLE : View.GONE);
        artBox.setVisibility(on ? View.GONE : View.VISIBLE);
        bindTools();
        App.MAIN.removeCallbacks(tick);
        tick.run();
    }

    void show() {
        if (Player.get().current() == null) return;
        open = true;
        a.hideKeyboard();
        root.setVisibility(View.VISIBLE);
        bind();
        tick.run();
        root.post(() -> {
            root.setTranslationY(root.getHeight());
            root.animate().translationY(0).setDuration(220).start();
        });
    }

    void close() {
        if (!open) return;
        open = false;
        App.MAIN.removeCallbacks(tick);
        root.animate().translationY(root.getHeight()).setDuration(200)
                .withEndAction(() -> {
                    if (!open) root.setVisibility(View.GONE);
                }).start();
    }

    void bind() {
        if (!open) return;
        Player p = Player.get();
        Track t = p.current();
        if (t == null) {
            close();
            return;
        }
        if (!t.id.equals(artFor)) {
            artFor = t.id;
            Images.load(art, t.bigThumb(), t.thumb());
            tintFrom(t);
        }
        if (lyricsOpen) lyrics.setTrack(t);
        title.setText(t.title == null || t.title.isEmpty() ? "Yükleniyor…" : t.title);
        artist.setText(t.artist);
        int st = p.state();
        boolean loading = st == Player.LOADING;
        artSpinner.setVisibility(loading ? View.VISIBLE : View.GONE);
        playSpinner.setVisibility(loading ? View.VISIBLE : View.GONE);
        playIcon.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        playIcon.setImageResource(p.isActive() ? R.drawable.ic_pause : R.drawable.ic_play);
        nextBtn.setAlpha(p.hasNext() ? 1f : 0.3f);
        nextBtn.setEnabled(p.hasNext());
        boolean lng = p.isLong();
        leftLabel.setVisibility(lng ? View.VISIBLE : View.GONE);
        rightLabel.setVisibility(lng ? View.VISIBLE : View.GONE);
        if (lng) {
            leftBtn.setImageResource(R.drawable.ic_rewind);
            rightBtn.setImageResource(R.drawable.ic_forward);
            leftBtn.setImageTintList(ColorStateList.valueOf(Ui.TEXT));
            rightBtn.setImageTintList(ColorStateList.valueOf(Ui.TEXT));
            ((View) leftBtn.getParent()).setContentDescription("15 saniye geri");
            ((View) rightBtn.getParent()).setContentDescription("15 saniye ileri");
        } else {
            leftBtn.setImageResource(R.drawable.ic_shuffle);
            leftBtn.setImageTintList(ColorStateList.valueOf(p.shuffle() ? Ui.ACCENT : Ui.TEXT2));
            rightBtn.setImageResource(p.repeat() == Player.REPEAT_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
            rightBtn.setImageTintList(ColorStateList.valueOf(p.repeat() != Player.REPEAT_OFF ? Ui.ACCENT : Ui.TEXT2));
            ((View) leftBtn.getParent()).setContentDescription(p.shuffle() ? "Karıştırma açık" : "Karıştır");
            ((View) rightBtn.getParent()).setContentDescription(p.repeat() == Player.REPEAT_OFF ? "Tekrar kapalı"
                    : p.repeat() == Player.REPEAT_ALL ? "Listeyi tekrarla" : "Bu şarkıyı tekrarla");
        }
        // siradaki
        List<Track> q = p.queue();
        int i = p.index();
        if (i + 1 < q.size()) {
            Track n = q.get(i + 1);
            upNext.setText((n.auto ? "Otomatik: " : "Sıradaki: ") + n.title);
        } else {
            upNext.setText(p.autoplayActive() ? "Sonra: benzer şarkılar" : "");
        }
        if (st == Player.ERROR && p.error() != null) {
            errorText.setText("Çalınamadı: " + p.error() + "\nTekrar denemek için ▶ tuşuna bas");
            errorText.setVisibility(View.VISIBLE);
        } else {
            errorText.setVisibility(View.GONE);
        }
        bindTools();
        bindActions();
    }

    private void bindTools() {
        Player p = Player.get();
        setTool(0, "Sözler", lyricsOpen);
        setTool(1, "Sıra", false);
        long left = p.sleepLeft();
        setTool(2, p.sleepAtEnd() ? "Şarkı sonu" : left > 0 ? ((left + 59_999) / 60_000) + " dk" : "Uyku",
                left > 0 || p.sleepAtEnd());
        setTool(3, Sheets.speedLabel(p.speed()), Math.abs(p.speed() - 1f) > 0.01f);
    }

    private void setTool(int i, String text, boolean on) {
        LinearLayout t = tools[i];
        ((ImageView) t.getChildAt(0)).setImageTintList(ColorStateList.valueOf(on ? Ui.ACCENT : Ui.TEXT2));
        TextView tv = (TextView) t.getChildAt(1);
        tv.setText(text);
        tv.setTextColor(on ? Ui.ACCENT : Ui.TEXT2);
    }

    void bindActions() {
        if (!open) return;
        Track t = Player.get().current();
        if (t == null) return;
        boolean saved = Store.get().isSaved(t.id);
        setPill(saveBtn, saved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border,
                saved ? "Kaydedildi" : "Kaydet", saved);
        if (Downloads.active(t.id)) {
            int pr = Downloads.progress(t.id);
            setPill(dlBtn, R.drawable.ic_download, pr < 0 ? "Başlıyor" : "%" + pr, true);
        } else if (Downloads.done(t.id)) {
            setPill(dlBtn, R.drawable.ic_download_done, "İndirildi", true);
        } else {
            setPill(dlBtn, R.drawable.ic_download, "İndir", false);
        }
    }

    private void setPill(LinearLayout b, int icon, String text, boolean accent) {
        ImageView iv = (ImageView) b.getChildAt(0);
        iv.setImageResource(icon);
        iv.setImageTintList(ColorStateList.valueOf(accent ? Ui.ACCENT : Ui.TEXT));
        TextView tv = b.findViewWithTag("label");
        tv.setText(text);
        tv.setTextColor(accent ? Ui.ACCENT : Ui.TEXT);
    }

    /** Kapak resminin baskin renginden yumusak bir arka plan. */
    private void tintFrom(Track t) {
        final String id = t.id;
        colorFor = id;
        Images.get(t.bigThumb(), t.thumb(), bm -> {
            if (!id.equals(colorFor) || bm == null) return;
            int c = dominant(bm);
            int topC = Ui.dark ? blend(c, Ui.BG, 0.55f) : blend(c, Ui.BG, 0.72f);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{topC, blend(topC, Ui.BG, 0.6f), Ui.BG});
            root.setBackground(g);
        });
    }

    static int dominant(Bitmap bm) {
        Bitmap s = Bitmap.createScaledBitmap(bm, 24, 14, true);
        float[] best = null;
        float bestScore = -1;
        float[] hsv = new float[3];
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = 0; y < s.getHeight(); y++) {
            for (int x = 0; x < s.getWidth(); x++) {
                int p = s.getPixel(x, y);
                Color.colorToHSV(p, hsv);
                // canli ve ne cok karanlik ne cok parlak renkleri sec
                float score = hsv[1] * (1 - Math.abs(hsv[2] - 0.65f));
                if (score > bestScore) {
                    bestScore = score;
                    best = hsv.clone();
                }
                r += Color.red(p);
                g += Color.green(p);
                b += Color.blue(p);
                n++;
            }
        }
        if (best == null || bestScore < 0.12f) return Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
        best[1] = Math.min(0.75f, best[1]);
        best[2] = Math.max(0.45f, Math.min(0.8f, best[2]));
        return Color.HSVToColor(best);
    }

    static int blend(int c1, int c2, float t) {
        return Color.rgb((int) (Color.red(c1) * (1 - t) + Color.red(c2) * t),
                (int) (Color.green(c1) * (1 - t) + Color.green(c2) * t),
                (int) (Color.blue(c1) * (1 - t) + Color.blue(c2) * t));
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!open) return;
            Player p = Player.get();
            int dur = p.duration();
            int pos = Math.min(p.position(), Math.max(dur, 0));
            if (!dragging) {
                seek.setMax(Math.max(1, dur));
                seek.setProgress(pos);
                elapsed.setText(Track.formatDuration(pos / 1000));
            }
            total.setText(dur > 0 ? Track.formatDuration(dur / 1000) : "");
            if (lyricsOpen) lyrics.tick(p.position());
            if (p.sleepLeft() > 0) bindTools();
            App.MAIN.postDelayed(this, lyricsOpen ? 200 : 500);
        }
    };
}
