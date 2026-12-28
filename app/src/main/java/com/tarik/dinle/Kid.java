package com.tarik.dinle;

import android.provider.Settings;

import com.tarik.dinle.core.Track;
import com.tarik.kidcode.KidCode;
import com.tarik.kidcode.KidRules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cocuk modu. Acikken yalnizca ilahiler (ve COCUK seviyesinde cocuk sarkilari) gorunur ve
 * calinir. Kapatmak / gevsetmek icin bu cihaza ozel sifre gerekir; sifreyi Sarkestur
 * Yonetici uygulamasi cihaz kodundan hesaplar.
 */
final class Kid {
    private Kid() { }

    static final int MAX_FREE_TRIES = 5;
    static final String BLOCKED = "Çocuk modunda bu açılamaz";

    static int level() {
        return Prefs.kidLevel();
    }

    static boolean on() {
        return level() != KidCode.OFF;
    }

    static boolean allowed(Track t) {
        int l = level();
        return l == KidCode.OFF || (t != null && KidRules.allowed(l, t.title, t.artist, t.duration));
    }

    static boolean allowedText(String s) {
        int l = level();
        return l == KidCode.OFF || KidRules.allowedText(l, s);
    }

    /** Kara listede bir sey gecmiyor mu (arama gecmisi icin). */
    static boolean cleanText(String s) {
        return KidRules.clean(s);
    }

    static String searchHint() {
        switch (level()) {
            case KidCode.ILAHI: return "İlahi ara";
            case KidCode.COCUK: return "İlahi veya çocuk şarkısı ara";
            default: return "Şarkı veya podcast ara";
        }
    }

    static List<Track> filter(List<Track> in) {
        if (!on() || in == null) return in;
        List<Track> out = new ArrayList<>();
        for (Track t : in) if (allowed(t)) out.add(t);
        return out;
    }

    static List<String> queries(String q) {
        return KidRules.queries(level(), q);
    }

    /** Bu cihazin kodu (ABCD-EFGH). Uygulama silinip kurulsa da ayni kalir. */
    static String deviceCode() {
        String id = null;
        try {
            id = Settings.Secure.getString(App.I.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception ignored) {
        }
        if (id == null || id.isEmpty() || "9774d56d682e549c".equals(id)) {
            id = Prefs.kidDeviceId();
            if (id == null) {
                id = "r-" + UUID.randomUUID();
                Prefs.setKidDeviceId(id);
            }
        }
        return KidCode.deviceCode(id);
    }

    /** Kilitliyse kalan milisaniye, degilse 0. */
    static long lockedFor() {
        return Math.max(0, Prefs.kidLockedUntil() - System.currentTimeMillis());
    }

    /**
     * Sifreyi dener. Dogruysa o sifrenin seviyesine gecer ve seviyeyi dondurur; yanlissa -1,
     * kilitliyse -2. 5 yanlistan sonra her yanlis bekleme suresini ikiye katlar (1 dk .. 60 dk).
     */
    static int tryPassword(String pw) {
        if (lockedFor() > 0) return -2;
        int level = KidCode.unlock(deviceCode(), pw);
        if (level >= 0) {
            Prefs.setKidFails(0, 0);
            setLevel(level);
            return level;
        }
        int fails = Prefs.kidFails() + 1;
        long lock = 0;
        if (fails >= MAX_FREE_TRIES) {
            long min = Math.min(60, 1L << Math.min(6, fails - MAX_FREE_TRIES));
            lock = System.currentTimeMillis() + min * 60_000L;
        }
        Prefs.setKidFails(fails, lock);
        return -1;
    }

    /** Daha kati bir seviyeye gecmek sifre istemez. */
    static void tighten(int level) {
        if (level > level()) setLevel(level);
    }

    private static void setLevel(int level) {
        Prefs.setKidLevel(level);
        Player.get().kidModeChanged();
        Store.get().touch();
    }
}
