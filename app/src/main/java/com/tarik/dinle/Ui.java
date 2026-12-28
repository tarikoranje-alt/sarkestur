package com.tarik.dinle;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Renkler, olculer ve kucuk gorunum yardimcilari. Tum arayuz koddan kurulur. */
public final class Ui {
    private Ui() { }

    public static boolean dark;
    public static int BG, SURFACE, SURFACE2, TEXT, TEXT2, ACCENT, ON_ACCENT, DIVIDER, PLACEHOLDER,
            RIPPLE, SNACK_BG, SNACK_TEXT, SNACK_ACTION;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("ui", Context.MODE_PRIVATE);
    }

    /** Tercihe (yoksa sistem ayarina) gore renkleri secer. */
    public static void init(Context c) {
        SharedPreferences p = prefs(c);
        boolean d;
        if (p.contains("dark")) d = p.getBoolean("dark", false);
        else d = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        setDark(d);
    }

    public static void saveDark(Context c, boolean d) {
        prefs(c).edit().putBoolean("dark", d).apply();
        setDark(d);
    }

    static void setDark(boolean d) {
        dark = d;
        if (d) {
            BG = 0xFF0E0E11;
            SURFACE = 0xFF1A1A20;
            SURFACE2 = 0xFF24242B;
            TEXT = 0xFFF2F2F6;
            TEXT2 = 0xFF9C9CA8;
            ACCENT = 0xFFA08BFF;
            ON_ACCENT = 0xFF120C2B;
            DIVIDER = 0xFF2A2A31;
            PLACEHOLDER = 0xFF2A2A31;
            RIPPLE = 0x33FFFFFF;
            SNACK_BG = 0xFFEDEDF2;
            SNACK_TEXT = 0xFF16161A;
            SNACK_ACTION = 0xFF5B3FE0;
        } else {
            BG = 0xFFFAFAFC;
            SURFACE = 0xFFFFFFFF;
            SURFACE2 = 0xFFEEEEF3;
            TEXT = 0xFF16161A;
            TEXT2 = 0xFF6E6E78;
            ACCENT = 0xFF6A4DF5;
            ON_ACCENT = 0xFFFFFFFF;
            DIVIDER = 0xFFE6E6EC;
            PLACEHOLDER = 0xFFE4E4EB;
            RIPPLE = 0x1F000000;
            SNACK_BG = 0xFF26262C;
            SNACK_TEXT = 0xFFFFFFFF;
            SNACK_ACTION = 0xFFB9A8FF;
        }
    }

    public static int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                Resources.getSystem().getDisplayMetrics()));
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable outline(int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.TRANSPARENT);
        g.setStroke(dp(1.2f), stroke);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Kenarlari yuvarlatilmis, dokununca dalgalanan arka plan. */
    public static Drawable rippleRound(int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), round(color, radiusDp),
                round(Color.WHITE, radiusDp));
    }

    public static Drawable rippleRect() {
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), null,
                new android.graphics.drawable.ColorDrawable(Color.WHITE));
    }

    public static Drawable rippleBorderless() {
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, null);
    }

    public static void clipRound(View v, float radiusDp) {
        final int r = dp(radiusDp);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        v.setClipToOutline(true);
    }

    public static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setIncludeFontPadding(true);
        return t;
    }

    public static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    public static ImageView icon(Context c, int res, int color) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    /** 48dp'lik yuvarlak dokunma alanli ikon butonu. */
    public static ImageView iconButton(Context c, int res, int color, String desc, View.OnClickListener l) {
        ImageView iv = icon(c, res, color);
        iv.setBackground(rippleBorderless());
        iv.setContentDescription(desc);
        iv.setOnClickListener(l);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return iv;
    }

    /** Ikonlu, yazili hap seklinde buton. */
    public static LinearLayout pill(Context c, int iconRes, String label, boolean filled, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), 0, dp(18), 0);
        int fg = filled ? ON_ACCENT : TEXT;
        if (filled) b.setBackground(rippleRound(ACCENT, 22));
        else b.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), round(SURFACE2, 22),
                round(Color.WHITE, 22)));
        if (iconRes != 0) {
            ImageView iv = icon(c, iconRes, fg);
            b.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        TextView t = text(c, 14, fg, true);
        t.setText(label);
        t.setTag("label");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = iconRes != 0 ? dp(8) : dp(4);
        b.addView(t, lp);
        b.setOnClickListener(l);
        b.setMinimumHeight(dp(44));
        return b;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpw(int h) {
        return new LinearLayout.LayoutParams(0, h, 1f);
    }

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
}
