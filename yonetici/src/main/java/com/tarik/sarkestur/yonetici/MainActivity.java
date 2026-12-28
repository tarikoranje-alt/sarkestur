package com.tarik.sarkestur.yonetici;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tarik.kidcode.KidCode;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Sarkestur Yonetici: cocuk modundaki cihazlar, her birinin sifreleri ve bakabilecegi icerik.
 * Sunucu yok: cihazlar, telefondaki Ayarlar > Cocuk modu'nda yazan kodla elle eklenir; sifreler
 * o koddan hesaplanir (Sarkestur ile ayni KidCode).
 */
public class MainActivity extends Activity {

    static final class Device {
        String name, code;
        int level = KidCode.DEFAULT;
        long added;
    }

    private final List<Device> devices = new ArrayList<>();
    private LinearLayout list;
    private boolean dark;
    private int BG, SURFACE, SURFACE2, TEXT, TEXT2, ACCENT, ON_ACCENT, LINE;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        BG = dark ? 0xFF0E0E11 : 0xFFFAFAFC;
        SURFACE = dark ? 0xFF1A1A20 : 0xFFFFFFFF;
        SURFACE2 = dark ? 0xFF24242C : 0xFFF0EEF8;
        TEXT = dark ? 0xFFF2F2F6 : 0xFF16161A;
        TEXT2 = dark ? 0xFF9C9CA8 : 0xFF6E6E78;
        ACCENT = dark ? 0xFFA08BFF : 0xFF6A4DF5;
        ON_ACCENT = dark ? 0xFF16161A : 0xFFFFFFFF;
        LINE = dark ? 0xFF2E2E38 : 0xFFE6E4EE;
        load();
        setContentView(build());
        render();
    }

    /* ------------------------------------------------------------ kayit */

    private SharedPreferences prefs() {
        return getSharedPreferences("cihazlar", MODE_PRIVATE);
    }

    private void load() {
        devices.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Device d = new Device();
                d.name = o.getString("name");
                d.code = o.getString("code");
                d.level = o.optInt("level", KidCode.DEFAULT);
                d.added = o.optLong("added", 0);
                devices.add(d);
            }
        } catch (Exception ignored) {
        }
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Device d : devices) {
                JSONObject o = new JSONObject();
                o.put("name", d.name);
                o.put("code", d.code);
                o.put("level", d.level);
                o.put("added", d.added);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs().edit().putString("list", a.toString()).apply();
    }

    /* ------------------------------------------------------------ arayuz */

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(22), dp(20), dp(22), dp(8));
        TextView t = text(26, TEXT, true);
        t.setText("Şarkestur Yönetici");
        head.addView(t);
        TextView s = text(14, TEXT2, false);
        s.setText("Cihazlar, şifreleri ve bakabilecekleri içerik");
        head.addView(s);
        root.addView(head);

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView add = text(17, ON_ACCENT, true);
        add.setText("+  Cihaz ekle");
        add.setGravity(Gravity.CENTER);
        add.setBackground(round(ACCENT, 28));
        add.setOnClickListener(v -> addDialog());
        add.setContentDescription("Cihaz ekle");
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        al.setMargins(dp(16), dp(4), dp(16), dp(16));
        root.addView(add, al);
        return root;
    }

    private void render() {
        list.removeAllViews();
        if (devices.isEmpty()) {
            LinearLayout card = card();
            TextView t1 = text(17, TEXT, true);
            t1.setText("Henüz cihaz yok");
            card.addView(t1);
            TextView t2 = text(14, TEXT2, false);
            t2.setText("Çocuğun telefonunda Şarkestur'u aç: Ayarlar → Çocuk modu. Orada yazan "
                    + "8 harfli cihaz kodunu (ör. ABCD-EFGH) aşağıdaki \"Cihaz ekle\" ile buraya ekle.\n\n"
                    + "Çocuk modu Şarkestur'da kendiliğinden açık gelir: sadece ilahiler ve çocuk "
                    + "şarkıları. Kapatmak ya da içeriği değiştirmek için buradaki şifre gerekir.");
            t2.setPadding(0, dp(6), 0, 0);
            card.addView(t2);
            list.addView(card, cardLp());
            return;
        }
        TextView n = text(13, TEXT2, false);
        n.setText(devices.size() + " cihaz");
        n.setPadding(dp(6), 0, 0, dp(6));
        list.addView(n);
        for (Device d : devices) list.addView(deviceCard(d), cardLp());
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable g = round(SURFACE, 20);
        g.setStroke(dp(1), LINE);
        c.setBackground(g);
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        l.bottomMargin = dp(12);
        return l;
    }

    /** Seviyeler, katidan serbeste. */
    private static final int[] ORDER = {KidCode.ILAHI, KidCode.COCUK, KidCode.OFF};

    private View deviceCard(Device d) {
        LinearLayout c = card();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(18, TEXT, true);
        name.setText(d.name);
        names.addView(name);
        TextView code = text(14, TEXT2, false);
        String date = d.added > 0 ? " · " + new SimpleDateFormat("d MMM yyyy", new Locale("tr")).format(new Date(d.added)) : "";
        code.setText("Kod " + KidCode.pretty(d.code) + date);
        code.setTypeface(Typeface.MONOSPACE);
        names.addView(code);
        top.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView more = text(22, TEXT2, true);
        more.setText("⋮");
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("Seçenekler");
        more.setOnClickListener(v -> deviceMenu(d));
        top.addView(more, new LinearLayout.LayoutParams(dp(40), dp(40)));
        c.addView(top);

        TextView lab = text(13, ACCENT, true);
        lab.setText("BAKABİLECEĞİ İÇERİK · ŞİFRESİ");
        lab.setLetterSpacing(0.05f);
        lab.setPadding(0, dp(14), 0, dp(6));
        c.addView(lab);

        String[] pw = KidCode.passwords(d.code);
        for (int level : ORDER) c.addView(levelRow(d, level, pw[level]));

        TextView how = text(13, TEXT2, false);
        how.setText("Seçili içeriği açmak için telefonda Ayarlar → Çocuk modu'na "
                + pw[d.level] + " şifresini gir. Daha katı bir içeriğe geçmek şifre istemez.");
        how.setPadding(0, dp(10), 0, 0);
        c.addView(how);
        return c;
    }

    private View levelRow(Device d, int level, String pw) {
        boolean sel = d.level == level;
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), dp(10), dp(14), dp(10));
        r.setBackground(sel ? round(SURFACE2, 14) : null);
        r.setMinimumHeight(dp(52));

        View dot = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (sel) g.setColor(ACCENT);
        g.setStroke(dp(2), sel ? ACCENT : TEXT2);
        dot.setBackground(g);
        r.addView(dot, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView name = text(15, TEXT, sel);
        name.setText(KidCode.LEVEL_NAMES[level]);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.leftMargin = dp(12);
        nl.rightMargin = dp(8);
        r.addView(name, nl);

        TextView p = text(sel ? 22 : 17, sel ? ACCENT : TEXT2, true);
        p.setText(pw);
        p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        p.setLetterSpacing(0.06f);
        p.setTextIsSelectable(false);
        r.addView(p);

        r.setOnClickListener(v -> {
            if (d.level == level) return;
            d.level = level;
            save();
            render();
            Toast.makeText(this, d.name + ": " + KidCode.LEVEL_NAMES[level] + " · şifre " + pw,
                    Toast.LENGTH_SHORT).show();
        });
        r.setContentDescription(KidCode.LEVEL_NAMES[level] + ", şifre " + pw + (sel ? ", seçili" : ""));
        return r;
    }

    /* ------------------------------------------------------------ pencereler */

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(this, dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private EditText field(String hint, boolean code) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(18);
        if (code) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(9)});
            e.setTypeface(Typeface.MONOSPACE);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        }
        return e;
    }

    void addDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(8), dp(22), 0);
        TextView info = text(14, TEXT2, false);
        info.setText("Kodu çocuğun telefonunda bul: Şarkestur → Ayarlar → Çocuk modu.");
        col.addView(info);
        EditText name = field("Cihaz adı (ör. Ali'nin telefonu)", false);
        EditText code = field("Cihaz kodu (ABCD-EFGH)", true);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        l.topMargin = dp(10);
        col.addView(name, l);
        col.addView(code, l);
        AlertDialog dlg = builder().setTitle("Cihaz ekle").setView(col)
                .setPositiveButton("Ekle", null).setNegativeButton("Vazgeç", null).create();
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dlg.show();
        name.requestFocus();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String c = KidCode.normalize(code.getText().toString());
            if (n.isEmpty()) {
                name.setError("Bir ad yaz");
                return;
            }
            if (c == null) {
                code.setError("Kod hatalı. 8 karakter olmalı; telefondakiyle aynen yaz.");
                return;
            }
            for (Device d : devices) {
                if (d.code.equals(c)) {
                    code.setError("Bu cihaz zaten ekli: " + d.name);
                    return;
                }
            }
            Device d = new Device();
            d.name = n;
            d.code = c;
            d.level = KidCode.DEFAULT;
            d.added = System.currentTimeMillis();
            devices.add(d);
            save();
            render();
            dlg.dismiss();
        });
    }

    private void deviceMenu(Device d) {
        builder().setTitle(d.name).setItems(new String[]{"Adını değiştir", "Kaldır"}, (x, which) -> {
            if (which == 0) renameDialog(d);
            else builder().setTitle("“" + d.name + "” kaldırılsın mı?")
                    .setMessage("Sadece bu listeden çıkar. Telefondaki çocuk modu değişmez; kodu tekrar ekleyince aynı şifreler gelir.")
                    .setPositiveButton("Kaldır", (y, w) -> {
                        devices.remove(d);
                        save();
                        render();
                    }).setNegativeButton("Vazgeç", null).show();
        }).show();
    }

    private void renameDialog(Device d) {
        EditText e = field("Cihaz adı", false);
        e.setText(d.name);
        e.setSelection(d.name.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(22), dp(8), dp(22), 0);
        wrap.addView(e);
        AlertDialog dlg = builder().setTitle("Adını değiştir").setView(wrap)
                .setPositiveButton("Kaydet", null).setNegativeButton("Vazgeç", null).create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = e.getText().toString().trim();
            if (n.isEmpty()) {
                e.setError("Bir ad yaz");
                return;
            }
            d.name = n;
            save();
            render();
            dlg.dismiss();
        });
    }

    /* testler icin */
    List<Device> devicesForTest() {
        return devices;
    }

    void addForTest(String name, String code, int level) {
        Device d = new Device();
        d.name = name;
        d.code = KidCode.normalize(code);
        d.level = level;
        d.added = System.currentTimeMillis();
        devices.add(d);
        save();
        render();
    }

}
