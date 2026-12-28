package com.tarik.dinle;

import android.content.Context;
import android.content.SharedPreferences;

/** Uygulama ayarlari. */
public final class Prefs {
    private Prefs() { }

    private static SharedPreferences p() {
        return App.I.getSharedPreferences("ayarlar", Context.MODE_PRIVATE);
    }

    /** Sira bitince benzer sarkilarla devam et. */
    public static boolean autoplay() {
        return p().getBoolean("autoplay", true);
    }

    public static void setAutoplay(boolean v) {
        p().edit().putBoolean("autoplay", v).apply();
    }

    /**
     * Ilk acilista cocuk modunun baslangicini kalici yazar. "acik" surumunde yeni kurulum kapali
     * baslar; guncellemede ise eski surum kilitli geldiginden kilit sifresiz kalkmasin diye acik kalir.
     */
    static void initKidLevel(boolean defaultOn, boolean updated) {
        if (p().contains("kidLevel")) return;
        setKidLevel(defaultOn || updated ? com.tarik.kidcode.KidCode.COCUK : com.tarik.kidcode.KidCode.OFF);
    }

    /** Cocuk modu seviyesi (KidCode.OFF/COCUK/ILAHI). */
    public static int kidLevel() {
        return p().getInt("kidLevel", com.tarik.kidcode.KidCode.DEFAULT);
    }

    public static void setKidLevel(int v) {
        p().edit().putInt("kidLevel", v).commit();
    }

    /** Yanlis sifre denemeleri: {sayi, kilitliBitis}. */
    static int kidFails() {
        return p().getInt("kidFails", 0);
    }

    static long kidLockedUntil() {
        return p().getLong("kidLockedUntil", 0);
    }

    static void setKidFails(int n, long lockedUntil) {
        p().edit().putInt("kidFails", n).putLong("kidLockedUntil", lockedUntil).commit();
    }

    static String kidDeviceId() {
        return p().getString("kidDeviceId", null);
    }

    static void setKidDeviceId(String id) {
        p().edit().putString("kidDeviceId", id).commit();
    }

    /** Veri tasarrufu: en dusuk ses kalitesi. */
    public static boolean dataSaver() {
        return p().getBoolean("dataSaver", false);
    }

    public static void setDataSaver(boolean v) {
        p().edit().putBoolean("dataSaver", v).apply();
    }

    public static float speed() {
        return p().getFloat("speed", 1f);
    }

    public static void setSpeed(float v) {
        p().edit().putFloat("speed", v).apply();
    }

    /** Kitaplik: 0 son eklenen, 1 A-Z, 2 sanatci. */
    public static int sort() {
        return p().getInt("sort", 0);
    }

    public static void setSort(int v) {
        p().edit().putInt("sort", v).apply();
    }

    public static boolean eqOn() {
        return p().getBoolean("eqOn", false);
    }

    public static void setEqOn(boolean v) {
        p().edit().putBoolean("eqOn", v).apply();
    }

    public static int eqPreset() {
        return p().getInt("eqPreset", -1);
    }

    public static void setEqPreset(int v) {
        p().edit().putInt("eqPreset", v).apply();
    }

    public static int eqBand(int i) {
        return p().getInt("eqBand" + i, 0);
    }

    public static void setEqBand(int i, int v) {
        p().edit().putInt("eqBand" + i, v).apply();
    }

    public static int bass() {
        return p().getInt("bass", 0);
    }

    public static void setBass(int v) {
        p().edit().putInt("bass", v).apply();
    }
}
