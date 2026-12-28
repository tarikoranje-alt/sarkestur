package com.tarik.dinle;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.tarik.dinle.core.Track;

import java.io.File;
import java.util.function.Consumer;

import static com.tarik.dinle.Ui.MATCH;
import static com.tarik.dinle.Ui.WRAP;
import static com.tarik.dinle.Ui.dp;

/** Kucuk pencereler: yeni liste, listeye ekle, ad degistir, onay. */
final class Dialogs {
    private Dialogs() { }

    static AlertDialog.Builder builder(Context c) {
        return new AlertDialog.Builder(c, Ui.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private static EditText field(Context c, String hint, String initial) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setTextSize(17);
        if (initial != null) {
            e.setText(initial);
            e.setSelection(initial.length());
        }
        return e;
    }

    private static void showKeyboard(AlertDialog d) {
        Window w = d.getWindow();
        if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }

    static void input(MainActivity a, String title, String hint, String initial, String ok,
                      Consumer<String> done) {
        EditText e = field(a, hint, initial);
        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(dp(22), dp(8), dp(22), 0);
        wrap.addView(e);
        AlertDialog d = builder(a).setTitle(title).setView(wrap)
                .setPositiveButton(ok, null)
                .setNegativeButton("Vazgeç", null)
                .create();
        showKeyboard(d);
        d.show();
        e.requestFocus();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String t = e.getText().toString().trim();
            if (t.isEmpty()) {
                e.setError("Bir ad yaz");
                return;
            }
            done.accept(t);
            d.dismiss();
        });
    }

    static void confirm(MainActivity a, String title, String msg, String ok, Runnable r) {
        builder(a).setTitle(title).setMessage(msg)
                .setPositiveButton(ok, (d, w) -> r.run())
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    /** Yeni liste: ad + istege bagli kapak resmi. {@code addAfter} varsa o sarki listeye eklenir. */
    static void newPlaylist(MainActivity a, Track addAfter) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(22), dp(12), dp(22), 0);

        FrameLayout cover = new FrameLayout(a);
        cover.setBackground(Ui.round(Ui.PLACEHOLDER, 16));
        Ui.clipRound(cover, 16);
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(img, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout label = new LinearLayout(a);
        label.setOrientation(LinearLayout.VERTICAL);
        label.setGravity(Gravity.CENTER);
        label.addView(Ui.icon(a, R.drawable.ic_image, Ui.TEXT2), Ui.lp(dp(28), dp(28)));
        TextView lt = Ui.text(a, 12.5f, Ui.TEXT2, true);
        lt.setText("Kapak seç");
        label.addView(lt, Ui.lp(WRAP, WRAP));
        cover.addView(label, new FrameLayout.LayoutParams(MATCH, MATCH));
        cover.setForeground(Ui.rippleRect());
        col.addView(cover, Ui.lp(dp(120), dp(120)));

        TextView opt = Ui.text(a, 12, Ui.TEXT2, false);
        opt.setText("isteğe bağlı");
        LinearLayout.LayoutParams ol = Ui.lp(WRAP, WRAP);
        ol.topMargin = dp(4);
        col.addView(opt, ol);

        EditText name = field(a, "Liste adı", null);
        LinearLayout.LayoutParams nl = Ui.lp(MATCH, WRAP);
        nl.topMargin = dp(10);
        col.addView(name, nl);

        final String[] coverPath = {null};
        cover.setOnClickListener(v -> a.pickImage(path -> {
            if (coverPath[0] != null) new File(coverPath[0]).delete();
            coverPath[0] = path;
            Images.load(img, path);
            label.setVisibility(View.GONE);
        }));

        AlertDialog d = builder(a).setTitle("Yeni liste").setView(col)
                .setPositiveButton("Oluştur", null)
                .setNegativeButton("Vazgeç", (x, w) -> {
                    if (coverPath[0] != null) new File(coverPath[0]).delete();
                })
                .create();
        d.setCanceledOnTouchOutside(false);
        d.show();
        name.requestFocus();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("Listeye bir ad ver");
                return;
            }
            Store.Playlist p = Store.get().createPlaylist(n, coverPath[0]);
            if (addAfter != null) {
                Store.get().add(p, addAfter);
                a.snack("“" + n + "” listesine eklendi", null, null);
            } else {
                a.snack("“" + n + "” oluşturuldu", "Aç", () -> a.openLocal(p));
            }
            d.dismiss();
        });
    }

    /** Alttan acilan pencere: sarkiyi listelere ekle / cikar. */
    static void addToPlaylist(MainActivity a, Track t) {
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

        TextView title = Ui.text(a, 18, Ui.TEXT, true);
        title.setText("Listeye ekle");
        title.setPadding(dp(22), dp(14), dp(22), dp(2));
        sheet.addView(title);
        TextView sub = Ui.oneLine(Ui.text(a, 13, Ui.TEXT2, false));
        sub.setText(t.title);
        sub.setPadding(dp(22), 0, dp(22), dp(8));
        sheet.addView(sub);

        LinearLayout newRow = sheetRow(a, null, "Yeni liste", false);
        newRow.setOnClickListener(v -> {
            d.dismiss();
            newPlaylist(a, t);
        });
        sheet.addView(newRow);

        LinearLayout lists = new LinearLayout(a);
        lists.setOrientation(LinearLayout.VERTICAL);
        for (Store.Playlist p : Store.get().playlists()) {
            boolean in = Store.get().contains(p, t.id);
            LinearLayout row = sheetRow(a, p, p.name, in);
            ImageView check = (ImageView) row.getChildAt(row.getChildCount() - 1);
            row.setOnClickListener(v -> {
                if (Store.get().contains(p, t.id)) {
                    Store.get().remove(p, t.id);
                    check.setVisibility(View.INVISIBLE);
                } else {
                    Store.get().add(p, t);
                    check.setVisibility(View.VISIBLE);
                    a.snack("“" + p.name + "” listesine eklendi", null, null);
                }
            });
            lists.addView(row);
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(lists);
        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.5f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP));
        scroll.post(() -> {
            if (scroll.getHeight() > maxH) {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = maxH;
                scroll.setLayoutParams(lp);
            }
        });

        d.setContentView(sheet);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(MATCH, WRAP);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.getAttributes().horizontalMargin = 0;
        }
        d.setCanceledOnTouchOutside(true);
        d.show();
    }

    private static LinearLayout sheetRow(MainActivity a, Store.Playlist p, String text, boolean checked) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(6), dp(16), dp(6));
        row.setMinimumHeight(dp(60));
        row.setBackground(Ui.rippleRect());
        FrameLayout box = Rows.thumbBox(a, dp(46), dp(46), 10);
        ImageView img = (ImageView) box.getChildAt(0);
        if (p == null) {
            box.setBackground(Ui.round(Ui.SURFACE2, 10));
            box.addView(Ui.icon(a, R.drawable.ic_add, Ui.ACCENT), new FrameLayout.LayoutParams(MATCH, MATCH));
        } else {
            String c = Store.get().coverOf(p);
            if (c != null) Images.load(img, c);
            else box.addView(Ui.icon(a, R.drawable.ic_queue_music, Ui.TEXT2),
                    new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        row.addView(box);
        TextView tv = Ui.oneLine(Ui.text(a, 16, p == null ? Ui.ACCENT : Ui.TEXT, true));
        tv.setText(text);
        LinearLayout.LayoutParams lp = Ui.lpw(WRAP);
        lp.leftMargin = dp(14);
        row.addView(tv, lp);
        if (p != null) {
            ImageView check = Ui.icon(a, R.drawable.ic_check, Ui.ACCENT);
            check.setVisibility(checked ? View.VISIBLE : View.INVISIBLE);
            row.addView(check, Ui.lp(dp(40), dp(40)));
        }
        return row;
    }

    /* ------------------------------------------------------------ cocuk modu */

    /** Cocuk modu: durum, cihaz kodu ve sifre. Gevsetmek/kapatmak sifre ister, sikilastirmak istemez. */
    static void kidMode(MainActivity a, Runnable changed) {
        final int level = Kid.level();
        final boolean on = level != com.tarik.kidcode.KidCode.OFF;
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(4), dp(24), 0);

        TextView status = Ui.text(a, 15, Ui.TEXT, false);
        status.setText(on ? "Açık: " + com.tarik.kidcode.KidCode.LEVEL_NAMES[level]
                + ". Diğer her şey (yetişkin içerik, pop, rap, podcast, videolar) engelli."
                : "Kapalı: her şey açık.");
        col.addView(status);

        TextView codeLabel = Ui.text(a, 13, Ui.TEXT2, false);
        codeLabel.setText("Bu cihazın kodu");
        LinearLayout.LayoutParams cl = Ui.lp(WRAP, WRAP);
        cl.topMargin = dp(16);
        col.addView(codeLabel, cl);
        TextView code = Ui.text(a, 26, Ui.ACCENT, true);
        code.setText(com.tarik.kidcode.KidCode.pretty(Kid.deviceCode()));
        code.setTextIsSelectable(true);
        code.setLetterSpacing(0.08f);
        col.addView(code);
        TextView how = Ui.text(a, 13, Ui.TEXT2, false);
        how.setText(on ? "Şifreyi Şarkestur Yönetici uygulamasından al: bu kodu orada ekle."
                : "Şarkestur Yönetici uygulamasında bu kodu ekleyerek şifreleri görebilirsin.");
        col.addView(how);

        final EditText pw = new EditText(a);
        if (on) {
            pw.setHint("Şifre (4–8 hane)");
            pw.setSingleLine(true);
            pw.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            pw.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(
                    com.tarik.kidcode.KidCode.MAX_LEN)});
            pw.setTextSize(20);
            LinearLayout.LayoutParams pl = Ui.lp(MATCH, WRAP);
            pl.topMargin = dp(12);
            col.addView(pw, pl);
        }

        AlertDialog.Builder b = builder(a).setTitle("Çocuk modu").setView(col);
        if (on) {
            b.setPositiveButton("Kilidi aç", null).setNegativeButton("Vazgeç", null);
            if (level == com.tarik.kidcode.KidCode.COCUK) b.setNeutralButton("Sadece ilahiler", null);
        } else {
            b.setPositiveButton("Aç", null).setNegativeButton("Vazgeç", null)
                    .setNeutralButton("Aç: sadece ilahi", null);
        }
        AlertDialog d = b.create();
        if (on) showKeyboard(d);
        d.show();
        if (on) {
            pw.requestFocus();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String t = pw.getText().toString().trim();
                if (t.length() < com.tarik.kidcode.KidCode.MIN_LEN) {
                    pw.setError("En az " + com.tarik.kidcode.KidCode.MIN_LEN + " hane");
                    return;
                }
                int r = Kid.tryPassword(t);
                if (r == -2 || (r == -1 && Kid.lockedFor() > 0)) {
                    long min = (Kid.lockedFor() + 59_999) / 60_000;
                    pw.setText("");
                    pw.setError("Çok fazla yanlış deneme. " + min + " dakika sonra tekrar dene.");
                } else if (r == -1) {
                    pw.setText("");
                    int left = Kid.MAX_FREE_TRIES - Prefs.kidFails();
                    pw.setError("Yanlış şifre" + (left > 0 ? " (" + left + " deneme kaldı)" : ""));
                } else {
                    d.dismiss();
                    a.snack(r == com.tarik.kidcode.KidCode.OFF ? "Çocuk modu kapatıldı"
                            : "Çocuk modu: " + com.tarik.kidcode.KidCode.LEVEL_NAMES[r], null, null);
                    changed.run();
                }
            });
            if (level == com.tarik.kidcode.KidCode.COCUK) {
                d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                    Kid.tighten(com.tarik.kidcode.KidCode.ILAHI);
                    d.dismiss();
                    a.snack("Çocuk modu: sadece ilahiler", null, null);
                    changed.run();
                });
            }
        } else {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                Kid.tighten(com.tarik.kidcode.KidCode.COCUK);
                d.dismiss();
                a.snack("Çocuk modu açıldı", null, null);
                changed.run();
            });
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                Kid.tighten(com.tarik.kidcode.KidCode.ILAHI);
                d.dismiss();
                a.snack("Çocuk modu açıldı: sadece ilahiler", null, null);
                changed.run();
            });
        }
    }
}
