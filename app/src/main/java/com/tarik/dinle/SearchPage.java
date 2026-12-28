package com.tarik.dinle;

import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AbsListView;
import android.widget.EditText;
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
import java.util.Locale;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Arama: yazarken oneriler, Enter'a basinca YouTube sonuclari. */
final class SearchPage extends Page implements Rows.SongHost, Rows.SuggestionHost {
    private EditText edit;
    private View focusSink;
    private ImageView clear;
    private ListView results, suggest;
    private Rows.Adapter sugAdapter;
    private ProgressBar progress;
    private LinearLayout message;
    private TextView messageText;
    private List<Yt.SearchPage> pages; // cocuk modunda birden cok sorgu
    private int emptyStreak;
    private static final String[] FILTER_LABELS = {"Hepsi", "Şarkılar", "Videolar", "Listeler", "Albümler", "Sanatçılar"};
    private int filter;
    private View chips;
    private String query;
    private boolean loadingMore;
    private int token;
    private Runnable suggestTask;

    SearchPage(MainActivity a) {
        super(a);
    }

    @Override
    View create() {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), dp(10), dp(16), dp(6));
        bar.setFocusable(true);
        bar.setFocusableInTouchMode(true);
        focusSink = bar;
        bar.addView(Ui.iconButton(a, R.drawable.ic_back, Ui.TEXT, "Geri", v -> a.back()));

        LinearLayout pill = new LinearLayout(a);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(18), 0, dp(4), 0);
        pill.setBackground(Ui.round(Ui.SURFACE2, 26));
        edit = new EditText(a);
        edit.setBackground(null);
        edit.setTextSize(16);
        edit.setTextColor(Ui.TEXT);
        edit.setHintTextColor(Ui.TEXT2);
        edit.setHint(Kid.searchHint());
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        edit.setPadding(0, 0, 0, 0);
        if (android.os.Build.VERSION.SDK_INT >= 29) try {
            android.graphics.drawable.GradientDrawable cur = Ui.round(Ui.ACCENT, 1);
            cur.setSize(dp(2), dp(20));
            edit.setTextCursorDrawable(cur);
        } catch (Exception ignored) {
        }
        pill.addView(edit, Ui.lpw(WRAP));
        clear = Ui.iconButton(a, R.drawable.ic_close, Ui.TEXT2, "Temizle", v -> {
            edit.setText("");
            edit.requestFocus();
            a.showKeyboard(edit);
        });
        clear.setVisibility(View.GONE);
        pill.addView(clear, Ui.lp(dp(44), dp(44)));
        bar.addView(pill, Ui.lpw(dp(52)));
        root.addView(bar, Ui.lp(MATCH, WRAP));
        chips = Rows.chipsRow(a);
        chips.setVisibility(View.GONE);
        root.addView(chips, Ui.lp(MATCH, WRAP));
        bindFilterChips();

        FrameLayout body = new FrameLayout(a);
        results = a.newList();
        adapter = new Rows.Adapter(a);
        adapter.songs = this;
        results.setAdapter(adapter);
        body.addView(results, new FrameLayout.LayoutParams(MATCH, MATCH));

        progress = new ProgressBar(a);
        progress.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        progress.setVisibility(View.GONE);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(40), dp(40),
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        plp.topMargin = dp(80);
        body.addView(progress, plp);

        message = new LinearLayout(a);
        message.setOrientation(LinearLayout.VERTICAL);
        message.setGravity(Gravity.CENTER_HORIZONTAL);
        messageText = Ui.text(a, 15, Ui.TEXT2, false);
        messageText.setGravity(Gravity.CENTER);
        message.addView(messageText, Ui.lp(WRAP, WRAP));
        LinearLayout retry = Ui.pill(a, R.drawable.ic_replay, "Tekrar dene", false, v -> {
            if (query != null) submit(query);
        });
        retry.setTag("retry");
        LinearLayout.LayoutParams rlp = Ui.lp(WRAP, dp(44));
        rlp.topMargin = dp(16);
        message.addView(retry, rlp);
        message.setVisibility(View.GONE);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(MATCH, WRAP,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        mlp.topMargin = dp(72);
        mlp.leftMargin = mlp.rightMargin = dp(32);
        body.addView(message, mlp);

        suggest = a.newList();
        suggest.setBackgroundColor(Ui.BG);
        sugAdapter = new Rows.Adapter(a);
        sugAdapter.suggestions = this;
        suggest.setAdapter(sugAdapter);
        body.addView(suggest, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }

            @Override
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                if (edit.hasFocus()) showSuggestions(s.toString());
            }
        });
        edit.setOnEditorActionListener((v, actionId, ev) -> {
            submit(edit.getText().toString());
            return true;
        });
        edit.setOnFocusChangeListener((v, has) -> {
            if (has) showSuggestions(edit.getText().toString());
        });
        edit.setOnClickListener(v -> showSuggestions(edit.getText().toString()));

        results.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView v, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL) a.hideKeyboard();
            }

            @Override
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 4) loadMore();
            }
        });
        suggest.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView v, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL) a.hideKeyboard();
            }

            @Override
            public void onScroll(AbsListView v, int f, int vi, int t) { }
        });
        return root;
    }

    @Override
    void onShow() {
        if (pages == null && query == null) {
            edit.requestFocus();
            a.showKeyboard(edit);
            showSuggestions(edit.getText().toString());
        }
    }

    @Override
    void onHide() {
        a.hideKeyboard();
    }

    @Override
    void onDestroy() {
        token++;
        if (suggestTask != null) App.MAIN.removeCallbacks(suggestTask);
    }

    @Override
    boolean onBack() {
        if (suggest.getVisibility() == View.VISIBLE && query != null) {
            focusSink.requestFocus();
            edit.setText(query);
            hideSuggestions();
            a.hideKeyboard();
            return true;
        }
        return false;
    }

    /** Disaridan (paylasilan metin vb.) arama baslatmak icin. */
    void searchFor(String q) {
        edit.setText(q);
        submit(q);
    }

    /* ------------------------------------------------------------ oneriler */

    private void bindFilterChips() {
        Rows.bindChips(a, chips, new Rows.Chips(FILTER_LABELS, filter, i -> {
            if (i == filter) return;
            filter = i;
            bindFilterChips();
            if (query != null) submit(query);
        }));
    }

    private void showSuggestions(String q) {
        chips.setVisibility(View.GONE);
        suggest.setVisibility(View.VISIBLE);
        if (suggestTask != null) App.MAIN.removeCallbacks(suggestTask);
        final String text = q.trim();
        List<Object> hist = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);
        for (String h : Store.get().history()) {
            if (Kid.on() && !Kid.cleanText(h)) continue;
            if (text.isEmpty() || h.toLowerCase(Locale.ROOT).startsWith(lower)) {
                hist.add(new Rows.Suggestion(h, true));
                if (hist.size() >= (text.isEmpty() ? 12 : 3)) break;
            }
        }
        sugAdapter.items.clear();
        sugAdapter.items.addAll(hist);
        sugAdapter.notifyDataSetChanged();
        if (text.isEmpty()) return;
        suggestTask = () -> App.IO.execute(() -> {
            List<String> list;
            try {
                list = new ArrayList<>();
                for (String qq : Kid.queries(text)) list.addAll(Yt.suggestions(qq));
            } catch (Exception e) {
                return;
            }
            App.MAIN.post(() -> {
                if (!text.equals(edit.getText().toString().trim())
                        || suggest.getVisibility() != View.VISIBLE) return;
                List<Object> items = new ArrayList<>(hist);
                for (String s : list) {
                    if (!Kid.allowedText(s)) continue;
                    boolean dup = false;
                    for (Object o : hist) if (((Rows.Suggestion) o).text.equalsIgnoreCase(s)) dup = true;
                    if (!dup) items.add(new Rows.Suggestion(s, false));
                    if (items.size() >= 10) break;
                }
                sugAdapter.items.clear();
                sugAdapter.items.addAll(items);
                sugAdapter.notifyDataSetChanged();
            });
        });
        App.MAIN.postDelayed(suggestTask, 200);
    }

    private void hideSuggestions() {
        if (query != null && !Kid.on()) chips.setVisibility(View.VISIBLE);
        if (suggestTask != null) App.MAIN.removeCallbacks(suggestTask);
        suggest.setVisibility(View.GONE);
    }

    @Override
    public void onSuggestion(String text) {
        edit.setText(text);
        submit(text);
    }

    @Override
    public void onFill(String text) {
        edit.setText(text + " ");
        edit.setSelection(edit.getText().length());
    }

    @Override
    public void onRemove(String text) {
        Store.get().removeHistory(text);
        showSuggestions(edit.getText().toString());
    }

    /* ------------------------------------------------------------ sonuclar */

    private void submit(String raw) {
        final String q = raw.trim();
        if (q.isEmpty()) return;
        if (!q.equals(edit.getText().toString())) {
            edit.setText(q);
        }
        edit.setSelection(edit.getText().length());
        focusSink.requestFocus();
        a.hideKeyboard();
        hideSuggestions();
        Store.get().addHistory(q);
        query = q;
        chips.setVisibility(Kid.on() ? View.GONE : View.VISIBLE);
        pages = null;
        emptyStreak = 0;
        loadingMore = false;
        adapter.items.clear();
        adapter.notifyDataSetChanged();
        message.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        final int my = ++token;
        final List<String> queries = Kid.queries(q);
        final String f = Kid.on() ? "videos" : Yt.FILTERS[filter];
        App.IO.execute(() -> {
            List<Yt.SearchPage> ps = new ArrayList<>();
            Exception err = null;
            for (String qq : queries) {
                try {
                    ps.add(Yt.search(qq, f));
                } catch (Exception e) {
                    err = e;
                }
            }
            final Exception ferr = err;
            App.MAIN.post(() -> {
                if (my != token) return;
                progress.setVisibility(View.GONE);
                if (ps.isEmpty()) {
                    showMessage("Arama yapılamadı\n" + App.friendly(ferr), true);
                    return;
                }
                pages = ps;
                int added = addEntries(merge(ps));
                results.setSelection(0);
                if (added == 0) {
                    if (Kid.on() && hasMore()) {
                        emptyStreak = 1;
                        loadMore();
                    } else {
                        showEmpty(q);
                    }
                }
            });
        });
    }

    private void showEmpty(String q) {
        if (Kid.on()) {
            showMessage("Çocuk modunda “" + q + "” için bir şey çıkmadı.\n" + Kid.searchHint() + ".", false);
        } else {
            showMessage("“" + q + "” için sonuç bulunamadı", false);
        }
    }

    private boolean hasMore() {
        if (pages == null) return false;
        for (Yt.SearchPage p : pages) if (p.hasMore()) return true;
        return false;
    }

    /** Birden cok sorgunun sonuclarini sirayla karistirir. */
    private static List<Yt.Entry> merge(List<Yt.SearchPage> ps) {
        if (ps.size() == 1) return ps.get(0).entries;
        List<Yt.Entry> out = new ArrayList<>();
        for (int k = 0; ; k++) {
            boolean any = false;
            for (Yt.SearchPage p : ps) {
                if (k < p.entries.size()) {
                    out.add(p.entries.get(k));
                    any = true;
                }
            }
            if (!any) return out;
        }
    }

    private void showMessage(String text, boolean retry) {
        messageText.setText(text);
        message.findViewWithTag("retry").setVisibility(retry ? View.VISIBLE : View.GONE);
        message.setVisibility(View.VISIBLE);
    }

    /** Sonuclari ekler (cocuk modunda suzerek, ayni sarkiyi iki kez eklemeden); eklenen sayisi. */
    private int addEntries(List<Yt.Entry> entries) {
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Object o : adapter.items) if (o instanceof Track) have.add(((Track) o).id);
        int n = 0;
        for (Yt.Entry e : entries) {
            if (e.track != null) {
                if (!Kid.allowed(e.track) || !have.add(e.track.id)) continue;
                adapter.items.add(e.track);
            } else if (e.playlist != null) {
                if (Kid.on() && !Kid.allowedText(e.playlist.title)) continue;
                adapter.items.add(e.playlist);
            } else if (e.artist != null) {
                if (Kid.on() && !Kid.allowedText(e.artist.name)) continue;
                adapter.items.add(e.artist);
            } else {
                continue;
            }
            n++;
        }
        adapter.notifyDataSetChanged();
        return n;
    }

    private void loadMore() {
        if (!hasMore() || loadingMore) return;
        loadingMore = true;
        final List<Yt.SearchPage> prev = pages;
        final int my = token;
        if (!adapter.items.contains(Rows.LOADING)) adapter.items.add(Rows.LOADING);
        adapter.notifyDataSetChanged();
        App.IO.execute(() -> {
            List<Yt.SearchPage> next = new ArrayList<>();
            boolean failed = false;
            for (Yt.SearchPage p : prev) {
                if (!p.hasMore()) continue;
                try {
                    next.add(Yt.more(p));
                } catch (Exception e) {
                    failed = true;
                }
            }
            final boolean ffailed = failed && next.isEmpty();
            App.MAIN.post(() -> {
                if (my != token) return;
                adapter.items.remove(Rows.LOADING);
                int added = 0;
                if (!ffailed) {
                    pages = next;
                    added = addEntries(merge(next));
                } else {
                    adapter.notifyDataSetChanged();
                }
                // Cocuk modunda bir sayfa bos kalabilir: birkac sayfa daha dene
                boolean again = !ffailed && added == 0 && Kid.on() && hasMore() && ++emptyStreak < 6;
                if (added > 0) emptyStreak = 0;
                App.MAIN.postDelayed(() -> {
                    loadingMore = false;
                    if (my != token) return;
                    if (again) loadMore();
                    else if (adapter.items.isEmpty()) showEmpty(query);
                }, ffailed ? 3000 : 0);
            });
        });
    }

    @Override
    public void onSongClick(Track t) {
        Player.get().playOne(t);
    }

    @Override
    public void onSongMore(Track t, View anchor) {
        a.songMenu(t, anchor, null, null);
    }
}
