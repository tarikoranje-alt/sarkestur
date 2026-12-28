package com.tarik.dinle;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.tarik.dinle.core.Track;
import com.tarik.dinle.core.Yt;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

public class MainActivity extends Activity
        implements Player.Listener, Store.Listener, Downloads.Listener {
    private static final int REQ_PICK = 11;

    private FrameLayout root, pageHost;
    private LinearLayout shell, mini, snack;
    private ImageView miniThumb, miniPlay, miniNext;
    private ProgressBar miniSpinner, miniProgress;
    private TextView miniTitle, miniArtist, snackText, snackAction;
    private FullPlayer full;
    private final ArrayList<Page> stack = new ArrayList<>();
    private Consumer<String> pendingPick;
    private boolean keyboardOpen;
    private String miniArtFor;

    /* ------------------------------------------------------------ yasam */

    @Override
    protected void onCreate(Bundle state) {
        Ui.init(this);
        setTheme(Ui.dark ? R.style.AppTheme_Dark : R.style.AppTheme_Light);
        super.onCreate(state);
        Window w = getWindow();
        if (android.os.Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (android.os.Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        w.setBackgroundDrawable(new ColorDrawable(Ui.BG));
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        build();
        setContentView(root);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(Ui.dark ? 0 : light, light);
            }
        } else {
            legacySystemBars(w);
        }
        push(new HomePage(this));
        handleIntent(getIntent());
        showCrashIfAny();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Player.get().addListener(this);
        Store.get().addListener(this);
        Downloads.addListener(this);
        App.sink = t -> snack(t, null, null);
        onPlayerChanged();
        Page top = top();
        if (top != null) top.onStoreChanged();
        App.MAIN.post(miniTick);
    }

    @Override
    protected void onStop() {
        Player.get().removeListener(this);
        Store.get().removeListener(this);
        Downloads.removeListener(this);
        App.sink = null;
        App.MAIN.removeCallbacks(miniTick);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        for (Page p : stack) p.onDestroy();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        back();
    }

    /* ------------------------------------------------------------ iskelet */

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        root.addView(shell, new FrameLayout.LayoutParams(MATCH, MATCH));

        pageHost = new FrameLayout(this);
        shell.addView(pageHost, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        buildSnack();
        buildMini();
        LinearLayout.LayoutParams ml = Ui.lp(MATCH, dp(64));
        ml.setMargins(dp(8), dp(2), dp(8), dp(8));
        shell.addView(mini, ml);

        full = new FullPlayer(this);
        root.addView(full.root, new FrameLayout.LayoutParams(MATCH, MATCH));

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (android.os.Build.VERSION.SDK_INT < 30) return legacyInsets(ins);
            Insets sys = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = ins.getInsets(WindowInsets.Type.ime());
            keyboardOpen = ins.isVisible(WindowInsets.Type.ime());
            shell.setPadding(sys.left, sys.top, sys.right, Math.max(sys.bottom, ime.bottom));
            full.root.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            updateMiniVisibility();
            return WindowInsets.CONSUMED;
        });
    }

    /** Android 10 ve oncesi: kenardan kenara cizim ve acik renk sistem cubuklari. */
    @SuppressWarnings("deprecation")
    private void legacySystemBars(Window w) {
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!Ui.dark) {
            f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (android.os.Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(f);
    }

    @SuppressWarnings("deprecation")
    private WindowInsets legacyInsets(WindowInsets ins) {
        int l = ins.getSystemWindowInsetLeft(), t = ins.getSystemWindowInsetTop();
        int r = ins.getSystemWindowInsetRight(), b = ins.getSystemWindowInsetBottom();
        int stable = ins.getStableInsetBottom();
        keyboardOpen = b > stable + dp(80); // klavye acikken alt bosluk buyur
        shell.setPadding(l, t, r, b);
        full.root.setPadding(l, t, r, stable);
        updateMiniVisibility();
        return ins.consumeSystemWindowInsets();
    }

    private void buildMini() {
        mini = new LinearLayout(this);
        mini.setOrientation(LinearLayout.VERTICAL);
        mini.setBackground(Ui.rippleRound(Ui.dark ? Ui.SURFACE2 : Ui.SURFACE, 16));
        mini.setElevation(Ui.dark ? 0 : dp(5));
        Ui.clipRound(mini, 16);
        mini.setOnClickListener(v -> full.show());
        // Mini oynaticida sola/saga kaydir: sonraki / onceki
        mini.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            boolean swiping;

            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        swiping = false;
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - x0;
                        if (!swiping && Math.abs(dx) > dp(18) && Math.abs(dx) > Math.abs(e.getRawY() - y0) * 1.5f) {
                            swiping = true;
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                            android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
                            c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                            v.onTouchEvent(c);
                            c.recycle();
                        }
                        if (swiping) {
                            v.setTranslationX(dx * 0.6f);
                            v.setAlpha(1f - Math.min(0.6f, Math.abs(dx) / (v.getWidth() * 1.5f)));
                            return true;
                        }
                        return false;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (swiping) {
                            float d = e.getRawX() - x0;
                            if (Math.abs(d) > dp(90)) {
                                if (d < 0) Player.get().next();
                                else Player.get().prev();
                            }
                            v.animate().translationX(0).alpha(1f).setDuration(180).start();
                            swiping = false;
                            return true;
                        }
                        return false;
                }
                return false;
            }
        });
        mini.setContentDescription("Oynatıcıyı aç");

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(4), 0);
        FrameLayout box = Rows.thumbBox(this, dp(72), dp(41), 7);
        miniThumb = (ImageView) box.getChildAt(0);
        row.addView(box);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        miniTitle = Ui.oneLine(Ui.text(this, 14.5f, Ui.TEXT, true));
        miniArtist = Ui.oneLine(Ui.text(this, 12.5f, Ui.TEXT2, false));
        col.addView(miniTitle);
        col.addView(miniArtist);
        LinearLayout.LayoutParams cl = Ui.lpw(WRAP);
        cl.leftMargin = dp(12);
        row.addView(col, cl);

        FrameLayout play = new FrameLayout(this);
        play.setBackground(Ui.rippleBorderless());
        play.setOnClickListener(v -> Player.get().toggle());
        play.setContentDescription("Çal / duraklat");
        miniPlay = Ui.icon(this, R.drawable.ic_play, Ui.TEXT);
        miniPlay.setScaleType(ImageView.ScaleType.FIT_CENTER);
        play.addView(miniPlay, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        miniSpinner = new ProgressBar(this);
        miniSpinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        play.addView(miniSpinner, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        row.addView(play, Ui.lp(dp(48), dp(48)));
        miniNext = Ui.iconButton(this, R.drawable.ic_next, Ui.TEXT, "Sonraki", v -> Player.get().next());
        row.addView(miniNext, Ui.lp(dp(44), dp(48)));
        mini.addView(row, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        miniProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        miniProgress.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        miniProgress.setProgressBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        miniProgress.setIndeterminate(false);
        miniProgress.setMax(1000);
        mini.addView(miniProgress, new LinearLayout.LayoutParams(MATCH, dp(3)));
        mini.setVisibility(View.GONE);
    }

    private void buildSnack() {
        snack = new LinearLayout(this);
        snack.setOrientation(LinearLayout.HORIZONTAL);
        snack.setGravity(Gravity.CENTER_VERTICAL);
        snack.setBackground(Ui.round(Ui.SNACK_BG, 12));
        snack.setElevation(dp(8));
        snack.setPadding(dp(16), dp(4), dp(4), dp(4));
        snack.setMinimumHeight(dp(48));
        snackText = Ui.text(this, 14, Ui.SNACK_TEXT, false);
        snackText.setMaxLines(3);
        snack.addView(snackText, Ui.lpw(WRAP));
        snackAction = Ui.text(this, 14, Ui.SNACK_ACTION, true);
        snackAction.setPadding(dp(12), dp(10), dp(12), dp(10));
        snackAction.setBackground(Ui.rippleRound(Color.TRANSPARENT, 8));
        snack.addView(snackAction, Ui.lp(WRAP, WRAP));
        snack.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM);
        lp.setMargins(dp(12), 0, dp(12), dp(10));
        pageHost.addView(snack, lp);
    }

    ListView newList() {
        ListView l = new ListView(this);
        l.setDivider(null);
        l.setDividerHeight(0);
        l.setSelector(new ColorDrawable(Color.TRANSPARENT));
        l.setCacheColorHint(Color.TRANSPARENT);
        l.setClipToPadding(false);
        l.setPadding(0, 0, 0, dp(16));
        l.setItemsCanFocus(true);
        return l;
    }

    /* ------------------------------------------------------- sayfa yigini */

    Page top() {
        return stack.isEmpty() ? null : stack.get(stack.size() - 1);
    }

    void push(Page p) {
        Page old = top();
        if (old != null) {
            old.onHide();
            old.view.setVisibility(View.GONE);
        }
        p.view = p.create();
        pageHost.addView(p.view, pageHost.getChildCount() - 1,
                new FrameLayout.LayoutParams(MATCH, MATCH)); // snack hep ustte kalsin
        stack.add(p);
        p.onShow();
    }

    private void pop() {
        Page p = top();
        if (p == null) return;
        p.onHide();
        p.onDestroy();
        pageHost.removeView(p.view);
        stack.remove(stack.size() - 1);
        Page n = top();
        if (n != null) {
            n.view.setVisibility(View.VISIBLE);
            n.onStoreChanged();
            n.onShow();
        }
    }

    void back() {
        if (full.isOpen()) {
            full.close();
            return;
        }
        Page p = top();
        if (p != null && p.onBack()) return;
        if (stack.size() > 1) {
            pop();
            return;
        }
        moveTaskToBack(true);
    }

    void openPlayer() {
        full.show();
    }

    void openArtist(String url, String name) {
        full.close();
        push(new ArtistPage(this, url, name));
    }

    void openSettings() {
        push(new SettingsPage(this));
    }

    void openStats() {
        push(new StatsPage(this));
    }

    /** Sanatci sayfasi: adres yoksa adi ile kanal ara. */
    void goToArtist(Track t) {
        if (t.artistUrl != null && !t.artistUrl.isEmpty()) {
            openArtist(t.artistUrl, t.artist);
            return;
        }
        snack("Sanatçı aranıyor…", null, null);
        App.IO.execute(() -> {
            try {
                Yt.SearchPage p = Yt.search(t.artist, "channels");
                for (Yt.Entry e : p.entries) {
                    if (e.artist != null) {
                        App.MAIN.post(() -> openArtist(e.artist.url, e.artist.name));
                        return;
                    }
                }
                App.message("Sanatçı bulunamadı");
            } catch (Exception e) {
                App.message("Sanatçı bulunamadı: " + App.friendly(e));
            }
        });
    }

    void share(Track t) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, t.title + "\n" + t.url());
        startActivity(Intent.createChooser(i, "Paylaş"));
    }

    void playNext(Track t) {
        boolean wasEmpty = Player.get().current() == null;
        Player.get().playNext(t);
        if (!wasEmpty) snack("Sıradaki olarak çalacak", null, null);
    }

    /** Tum sarki menuleri: sayfaya ozel secenekler basa eklenir. */
    void songMenu(Track t, View anchor, List<String> extraLabels, List<Runnable> extraActions) {
        List<String> l = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        if (extraLabels != null) {
            l.addAll(extraLabels);
            r.addAll(extraActions);
        }
        l.add("Sıradaki olarak çal");
        r.add(() -> playNext(t));
        l.add("Sıraya ekle");
        r.add(() -> enqueue(t));
        l.add("Listeye ekle");
        r.add(() -> Dialogs.addToPlaylist(this, t));
        l.add("Radyoyu başlat");
        r.add(() -> {
            Player.get().startRadio(t);
            snack("Radyo: “" + t.title + "” ve benzerleri", null, null);
        });
        l.add("Sanatçıya git");
        r.add(() -> goToArtist(t));
        l.add("Paylaş");
        r.add(() -> share(t));
        if (Downloads.done(t.id)) {
            l.add("İndirileni sil");
            r.add(() -> deleteDownload(t));
        }
        menu(anchor, l, r);
    }

    void openSearch() {
        push(new SearchPage(this));
    }

    void openLocal(Store.Playlist p) {
        full.close();
        push(new ListPage(this, p));
    }

    void openRemote(Yt.PlaylistRef r) {
        full.close();
        push(new ListPage(this, r));
    }

    /* ----------------------------------------------------- dinleyiciler */

    @Override
    public void onPlayerChanged() {
        Page p = top();
        if (p != null) p.onPlayerChanged();
        bindMini();
        full.bind();
    }

    @Override
    public void onStoreChanged() {
        Page p = top();
        if (p != null) p.onStoreChanged();
        full.bindActions();
    }

    @Override
    public void onDownloadsChanged() {
        Page p = top();
        if (p != null) p.onDownloadsChanged();
        full.bindActions();
    }

    /* --------------------------------------------------------- mini oynatici */

    private void bindMini() {
        Player pl = Player.get();
        Track t = pl.current();
        updateMiniVisibility();
        if (t == null) return;
        if (!t.id.equals(miniArtFor)) {
            miniArtFor = t.id;
            Images.load(miniThumb, t.thumb());
        }
        miniTitle.setText(t.title == null || t.title.isEmpty() ? "Yükleniyor…" : t.title);
        String sub = t.artist == null ? "" : t.artist;
        if (pl.state() == Player.ERROR) sub = "Çalınamadı · tekrar denemek için ▶";
        miniArtist.setText(sub);
        boolean loading = pl.state() == Player.LOADING;
        miniSpinner.setVisibility(loading ? View.VISIBLE : View.GONE);
        miniPlay.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        miniPlay.setImageResource(pl.isActive() ? R.drawable.ic_pause : R.drawable.ic_play);
        miniNext.setAlpha(pl.hasNext() ? 1f : 0.3f);
        miniNext.setEnabled(pl.hasNext());
        updateMiniProgress();
    }

    private void updateMiniVisibility() {
        boolean show = Player.get().current() != null && !keyboardOpen;
        mini.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void updateMiniProgress() {
        Player pl = Player.get();
        int d = pl.duration();
        miniProgress.setProgress(d > 0 ? (int) (1000L * pl.position() / d) : 0);
    }

    private final Runnable miniTick = new Runnable() {
        @Override
        public void run() {
            if (mini.getVisibility() == View.VISIBLE) updateMiniProgress();
            App.MAIN.postDelayed(this, 1000);
        }
    };

    /* ------------------------------------------------------------- snack */

    private final Runnable hideSnack = () -> snack.animate().alpha(0f).setDuration(180)
            .withEndAction(() -> snack.setVisibility(View.GONE)).start();

    void snack(String text, String action, Runnable onAction) {
        App.MAIN.removeCallbacks(hideSnack);
        snack.animate().cancel();
        snackText.setText(text);
        if (action != null) {
            snackAction.setVisibility(View.VISIBLE);
            snackAction.setText(action);
            snackAction.setOnClickListener(v -> {
                App.MAIN.removeCallbacks(hideSnack);
                hideSnack.run();
                onAction.run();
            });
        } else {
            snackAction.setVisibility(View.GONE);
        }
        snack.setAlpha(0f);
        snack.setTranslationY(dp(12));
        snack.setVisibility(View.VISIBLE);
        snack.animate().alpha(1f).translationY(0).setDuration(180).start();
        App.MAIN.postDelayed(hideSnack, action != null ? 4500 : 2800);
    }

    /* ------------------------------------------------ ortak sarki islemleri */

    void toggleSave(Track t) {
        Store s = Store.get();
        if (s.isSaved(t.id)) {
            int idx = s.savedIndex(t.id);
            Track k = s.resolve(t);
            s.setSaved(t, false);
            snack("Kaydedilenlerden çıkarıldı", "Geri al", () -> s.restoreSaved(k, idx));
        } else {
            s.setSaved(t, true);
            snack("Kaydedildi", "Listeye ekle", () -> Dialogs.addToPlaylist(this, t));
        }
    }

    void downloadClick(Track t, View anchor) {
        if (Downloads.active(t.id)) {
            Downloads.cancel(t.id);
            snack("İndirme durduruldu", null, null);
        } else if (Downloads.done(t.id)) {
            List<String> l = new ArrayList<>();
            List<Runnable> r = new ArrayList<>();
            l.add("İndirileni sil");
            r.add(() -> deleteDownload(t));
            menu(anchor, l, r);
        } else {
            Downloads.start(t);
            snack("İndiriliyor… (Müzik/Şarkestur klasörüne)", null, null);
        }
    }

    void deleteDownload(Track t) {
        Dialogs.confirm(this, "İndirilen dosya silinsin mi?",
                "Şarkı kayıtlı kalır, sadece telefondaki dosya silinir.", "Sil",
                () -> Downloads.delete(t));
    }

    void enqueue(Track t) {
        boolean wasEmpty = Player.get().current() == null;
        Player.get().enqueue(t);
        if (!wasEmpty) snack("Sıraya eklendi", null, null);
    }

    /** YouTube listesini kendi listelerine kopyalar. */
    void saveYtList(String url, String title) {
        saveYtList(url, title, null);
    }

    void saveYtList(String url, String title, Runnable done) {
        Store.Playlist existing = Store.get().bySource(url);
        if (existing != null) {
            Dialogs.confirm(this, "“" + existing.name + "” kaldırılsın mı?",
                    "Liste kayıtlarından silinir.", "Kaldır", () -> Store.get().deletePlaylist(existing));
            if (done != null) done.run();
            return;
        }
        snack("“" + title + "” kaydediliyor…", null, null);
        final boolean mix = url.contains("list=RD");
        App.IO.execute(() -> {
            try {
                Yt.PlaylistPage p = Yt.playlistAll(url, mix ? 50 : 500);
                App.MAIN.post(() -> {
                    if (Store.get().bySource(url) == null) {
                        Store.Playlist pl = Store.get().importPlaylist(
                                p.title != null ? p.title : title, url, p.tracks);
                        snack("“" + pl.name + "” kaydedildi (" + pl.ids.size() + " şarkı)", "Aç",
                                () -> openLocal(pl));
                    }
                    if (done != null) done.run();
                });
            } catch (Exception e) {
                App.MAIN.post(() -> {
                    snack("Liste kaydedilemedi: " + App.friendly(e), null, null);
                    if (done != null) done.run();
                });
            }
        });
    }

    void menu(View anchor, List<String> labels, List<Runnable> actions) {
        PopupMenu pm = new PopupMenu(this, anchor, Gravity.END);
        for (int i = 0; i < labels.size(); i++) pm.getMenu().add(0, i, i, labels.get(i));
        pm.setOnMenuItemClickListener(item -> {
            actions.get(item.getItemId()).run();
            return true;
        });
        pm.show();
    }

    void toggleTheme() {
        Ui.saveDark(this, !Ui.dark);
        recreate();
    }

    /* ----------------------------------------------------------- klavye */

    void showKeyboard(EditText e) {
        e.requestFocus();
        e.post(() -> {
            if (!e.hasFocus()) return;
            if (android.os.Build.VERSION.SDK_INT < 30) {
                InputMethodManager im = getSystemService(InputMethodManager.class);
                if (im != null) im.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
                return;
            }
            WindowInsetsController c = e.getWindowInsetsController();
            if (c != null) c.show(WindowInsets.Type.ime());
        });
    }

    void hideKeyboard() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            InputMethodManager im = getSystemService(InputMethodManager.class);
            View f = getCurrentFocus();
            if (im != null) im.hideSoftInputFromWindow(f != null ? f.getWindowToken() : root.getWindowToken(), 0);
            return;
        }
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) c.hide(WindowInsets.Type.ime());
    }

    /* ------------------------------------------------------ kapak resmi */

    void pickImage(Consumer<String> cb) {
        pendingPick = cb;
        try {
            if (android.os.Build.VERSION.SDK_INT < 33) throw new ActivityNotFoundException(); // yeni resim secici yok
            Intent i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.setType("image/*");
            startActivityForResult(i, REQ_PICK);
        } catch (ActivityNotFoundException e) {
            Intent g = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(Intent.createChooser(g, "Resim seç"), REQ_PICK);
            } catch (Exception e2) {
                snack("Resim seçici bulunamadı", null, null);
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK) return;
        final Consumer<String> cb = pendingPick;
        pendingPick = null;
        if (res != RESULT_OK || data == null || data.getData() == null || cb == null) return;
        final Uri uri = data.getData();
        App.IO.execute(() -> {
            String path = saveCover(uri);
            App.MAIN.post(() -> {
                if (path != null) cb.accept(path);
                else snack("Resim açılamadı", null, null);
            });
        });
    }

    /** Secilen resmi kare kirpip uygulama klasorune kaydeder. */
    private String saveCover(Uri uri) {
        try {
            Bitmap b = android.os.Build.VERSION.SDK_INT >= 28 ? decodeNew(uri) : decodeOld(uri);
            if (b == null) return null;
            int side = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
            if (side > 700) sq = Bitmap.createScaledBitmap(sq, 700, 700, true);
            File dir = new File(getFilesDir(), "covers");
            dir.mkdirs();
            File f = new File(dir, UUID.randomUUID() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(f)) {
                sq.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            return f.getPath();
        } catch (Exception e) {
            return null;
        }
    }

    /** Android 10 ve oncesi icin: BitmapFactory ile kucultup acar. */
    private Bitmap decodeOld(Uri uri) throws java.io.IOException {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            android.graphics.BitmapFactory.decodeStream(in, null, o);
        }
        int sample = 1;
        while (Math.min(o.outWidth, o.outHeight) / (sample * 2) >= 700) sample *= 2;
        o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = sample;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            return android.graphics.BitmapFactory.decodeStream(in, null, o);
        }
    }

    @android.annotation.TargetApi(28)
    private Bitmap decodeNew(Uri uri) throws java.io.IOException {
        ImageDecoder.Source src = ImageDecoder.createSource(getContentResolver(), uri);
        return ImageDecoder.decodeBitmap(src, (dec, info, s) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            int sample = 1;
            while (Math.min(w, h) / (sample * 2) >= 700) sample *= 2;
            dec.setTargetSampleSize(sample);
            dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    /* ------------------------------------------------- paylasilan linkler */

    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (i.getBooleanExtra("open_player", false)) {
            i.removeExtra("open_player");
            App.MAIN.post(full::show);
            return;
        }
        if (!Intent.ACTION_SEND.equals(i.getAction())) return;
        String text = i.getStringExtra(Intent.EXTRA_TEXT);
        i.setAction(Intent.ACTION_MAIN);
        if (text == null || text.trim().isEmpty()) return;
        Matcher m = URL.matcher(text);
        if (!m.find()) {
            // Link degil: metni ara
            SearchPage sp = new SearchPage(this);
            push(sp);
            sp.searchFor(text.trim());
            return;
        }
        final String url = m.group();
        App.IO.execute(() -> {
            String[] link = Yt.parseLink(url);
            App.MAIN.post(() -> {
                if (link == null) {
                    snack("Bu bağlantı açılamadı", null, null);
                } else if (link[0].equals("v")) {
                    Track known = Store.get().track(link[1]);
                    Player.get().playOne(known != null ? known : new Track(link[1], "", "", -1));
                    full.show();
                } else {
                    Yt.PlaylistRef r = new Yt.PlaylistRef();
                    r.url = link[1];
                    r.title = "Liste";
                    openRemote(r);
                }
            });
        });
    }

    /* ------------------------------------------------------- hata raporu */

    private void showCrashIfAny() {
        File f = App.crashFile();
        if (!f.exists()) return;
        String text;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 20000)];
            int n = in.read(b);
            text = new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8);
        } catch (Exception e) {
            text = "?";
        }
        f.delete();
        final String report = text;
        TextView tv = Ui.text(this, 12, Ui.TEXT, false);
        tv.setText(report);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(22), dp(8), dp(22), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        Dialogs.builder(this)
                .setTitle("Uygulama bir hatayla kapanmıştı")
                .setView(sv)
                .setPositiveButton("Kopyala", (d, w) -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    cm.setPrimaryClip(ClipData.newPlainText("Şarkestur hata", report));
                })
                .setNegativeButton("Kapat", null)
                .show();
    }
}
