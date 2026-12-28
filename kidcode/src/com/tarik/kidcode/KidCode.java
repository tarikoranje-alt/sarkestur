package com.tarik.kidcode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cocuk modu: cihaz kodu ve sifreler. Sunucu yok; Sarkestur ve Sarkestur Yonetici bu ayni
 * dosyayi kullanir. Her cihazin kodu farklidir, sifreler de koda gore hesaplanir, yani her
 * cihazin sifresi ayridir. Her icerik seviyesinin ayri sifresi vardir: telefonda hangi sifre
 * girilirse o seviye acilir.
 */
public final class KidCode {
    private KidCode() { }

    /** Icerik seviyeleri: sayi buyudukce daha kati. */
    public static final int OFF = 0, COCUK = 1, ILAHI = 2;
    public static final int DEFAULT = COCUK;
    public static final String[] LEVEL_NAMES = {
            "Her şey açık (çocuk modu kapalı)",
            "İlahiler ve çocuk şarkıları",
            "Sadece ilahiler",
    };
    public static final String[] LEVEL_SHORT = {"Kapalı", "İlahi + çocuk şarkısı", "Sadece ilahi"};

    public static final int MIN_LEN = 4, MAX_LEN = 8, PW_LEN = 6;

    /** Karistirilmayan harf ve rakamlar (0/O, 1/I/L yok). 31 karakter, asal: kontrol hanesi icin. */
    static final String ALPHA = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    /** Sifrelerin turetildigi anahtar; depoda yok, bkz. kidcode/ornek. */
    private static final byte[] SECRET = hex(KidSecret.HEX);

    /** Cihazin kalici kimliginden 8 karakterlik kod (7 karakter + 1 kontrol). */
    public static String deviceCode(String deviceId) {
        byte[] h = sha256(("sarkestur-cihaz|" + deviceId).getBytes(StandardCharsets.UTF_8));
        StringBuilder s = new StringBuilder();
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (h[i] & 0xff);
        v &= Long.MAX_VALUE;
        for (int i = 0; i < 7; i++) {
            s.append(ALPHA.charAt((int) (v % ALPHA.length())));
            v /= ALPHA.length();
        }
        s.append(check(s));
        return s.toString();
    }

    static char check(CharSequence s7) {
        int sum = 0;
        for (int i = 0; i < 7; i++) sum += (i + 1) * ALPHA.indexOf(s7.charAt(i));
        return ALPHA.charAt(sum % ALPHA.length());
    }

    /** Yazilan kodu temizler: kucuk harf, bosluk ve tire olabilir. Gecersizse null. */
    public static String normalize(String input) {
        if (input == null) return null;
        StringBuilder s = new StringBuilder();
        for (char c : input.toUpperCase(Locale.ROOT).toCharArray()) {
            if (c == ' ' || c == '-' || c == '_' || c == '.') continue;
            if (c == 'İ') c = 'I';
            s.append(c);
        }
        if (s.length() != 8) return null;
        for (int i = 0; i < 8; i++) if (ALPHA.indexOf(s.charAt(i)) < 0) return null;
        return check(s) == s.charAt(7) ? s.toString() : null;
    }

    /** ABCD-EFGH gorunumu. */
    public static String pretty(String code) {
        return code == null || code.length() != 8 ? String.valueOf(code) : code.substring(0, 4) + "-" + code.substring(4);
    }

    /** Uc seviyenin sifreleri (6 rakam), hepsi birbirinden farkli. Indeks = seviye. */
    public static String[] passwords(String code) {
        String[] out = new String[3];
        for (int level = 0; level < 3; level++) {
            for (int salt = 0; ; salt++) {
                String pw = pw(code, level, salt);
                boolean dup = false;
                for (int k = 0; k < level; k++) if (pw.equals(out[k])) dup = true;
                if (!dup) {
                    out[level] = pw;
                    break;
                }
            }
        }
        return out;
    }

    public static String password(String code, int level) {
        return passwords(code)[level];
    }

    /** Girilen sifre bu cihazin hangi seviyesini aciyor; hicbiri degilse -1. */
    public static int unlock(String code, String entered) {
        if (entered == null) return -1;
        String e = entered.trim();
        if (e.length() < MIN_LEN || e.length() > MAX_LEN) return -1;
        String[] p = passwords(code);
        for (int level = 0; level < p.length; level++) {
            if (MessageDigest.isEqual(p[level].getBytes(StandardCharsets.UTF_8), e.getBytes(StandardCharsets.UTF_8))) {
                return level;
            }
        }
        return -1;
    }

    private static String pw(String code, int level, int salt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET, "HmacSHA256"));
            byte[] h = mac.doFinal((code + "|" + level + "|" + salt).getBytes(StandardCharsets.UTF_8));
            long v = ((h[0] & 0xffL) << 24) | ((h[1] & 0xffL) << 16) | ((h[2] & 0xffL) << 8) | (h[3] & 0xffL);
            return String.format(Locale.ROOT, "%06d", v % 1_000_000L);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] sha256(byte[] b) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(b);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] hex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }
}
