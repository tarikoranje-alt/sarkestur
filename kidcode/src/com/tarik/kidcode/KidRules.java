package com.tarik.kidcode;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cocuk modu icerik kurallari: beyaz liste. Basliginda ya da kanal adinda ilahi (ya da
 * COCUK seviyesinde cocuk sarkisi / ninni) gecmeyen hicbir sey cikmaz. Kara listedeki bir
 * kelime gecerse beyaz listede olsa bile engellenir.
 */
public final class KidRules {
    private KidRules() { }

    /** Kelime basi eslesir: "ilahi" -> "ilahiler", "ilahisi"; "cocuk sarki" -> "cocuk sarkilari". */
    static final String[] ILAHI = {
            "ilahi", "nasheed", "nashid", "nasyid", "nesid", "kaside", "kasida", "qasida",
            "mevlid", "mevlit", "salavat", "esmaul husna", "esma ul husna", "esmaulhusna",
            "naat", "tekbir", "ezan", "kuran", "kur an", "tilavet", "zikir", "sufi muzik",
    };

    static final String[] COCUK = {
            "cocuk sarki", "cocuk sarkilari", "cocuklar icin", "cocuk muzik", "cocuk sarkisi",
            "ninni", "bebek sarki", "bebekler icin", "okul oncesi", "anaokulu", "kres sarki",
            "egitici sarki", "egitici cocuk", "cizgi film sarki",
            "kids song", "songs for kids", "song for kids", "nursery rhyme", "lullab",
            "children s song", "childrens song", "children song", "baby song", "toddler",
            "cocomelon", "pinkfong", "super simple song", "trt cocuk", "pepee", "niloya",
            "kukuli", "akilli tavsan momo", "bebe fasulye", "cocuksarki", "cocukilahi",
    };

    /** COCUK seviyesinde yalnizca kanal adinda aranir ("Diyanet Çocuk", "Baby Kids World"). */
    static final String[] COCUK_CHANNEL = {"cocuk", "bebek", "ninni"};

    /** Tam kelime eslesir. */
    static final String[] BLOCK_WORD = {
            "sexy", "seksi", "nude", "ciplak", "argo", "horror", "korku", "scary", "creepy", "dehset",
            "gerilim", "diss", "drill", "trap", "twerk", "rap", "rapci", "parodi", "parody", "prank",
            "sarhos", "alkol", "raki", "bira", "beer", "sigara", "esrar", "weed", "uyusturucu", "drug",
            "drugs", "kumar", "bahis", "casino", "silah", "kill", "olduruyor", "blood", "kan",
            "zombie", "zombi", "hayalet", "ghost", "seytan", "satan", "cin", "cinler", "evil",
            "explicit", "uncensored", "sansursuz", "yetiskin", "adult", "nsfw", "hot", "kiss", "opucuk",
            "aldatma", "remix", "club", "parti", "party", "twerking",
    };

    /** Kelime basi eslesir. */
    static final String[] BLOCK_PREFIX = {
            "sex", "seks", "porn", "erotik", "erotic", "kufur", "korkunc", "vahset", "katil", "cinayet",
            "olum kalim", "intihar", "suicide", "fuck", "shit", "bitch",
            // pop / film sarkilari: basliginda "ilahi" gecse bile
            "official music video", "official video", "official audio", "official visuali", "music video",
            "video song", "full song", "song lyrics", "lyric video", "lyrics video", "t series",
            "dharma production", "netd muzik", "takdir i ilahi", "bollywood", "trailer", "fragman",
            // yarisma programlari: cocuk pop sarki soyluyor
            "the voice", "voice kids", "o ses turkiye", "o ses cocuk", "yetenek sizsiniz", "got talent",
    };

    /** Cok uzun yayinlar (12 saat ustu) cikmaz; uzun ninni/ilahi derlemeleri kalir. */
    static final long MAX_SECONDS = 12 * 3600;

    public static boolean allowed(int level, String title, String channel, long durationSec) {
        if (level <= KidCode.OFF) return true;
        String raw = (title == null ? "" : title) + "  " + (channel == null ? "" : channel);
        if (raw.contains("18+") || raw.contains("+18")) return false;
        if (durationSec > MAX_SECONDS) return false;
        String t = norm(raw);
        if (blocked(t)) return false;
        // Ilahi kelimeleri basligin kendisinde gecmeli (kanal adi "İlahiler" olsa da pop yukleyebilir)
        String tt = norm(title);
        for (String k : ILAHI) if (tt.contains(" " + k)) return true;
        if (level != KidCode.COCUK) return false;
        for (String k : COCUK) if (t.contains(" " + k)) return true;
        if (channel != null) {
            String c = norm(channel);
            for (String k : COCUK_CHANNEL) if (c.contains(" " + k)) return true;
        }
        return false;
    }

    /** Liste adi, arama onerisi gibi tek bir metin icin. */
    public static boolean allowedText(int level, String text) {
        return allowed(level, text, null, -1);
    }

    /** Kara listede bir sey gecmiyor mu. */
    public static boolean clean(String text) {
        if (text == null) return true;
        if (text.contains("18+") || text.contains("+18")) return false;
        return !blocked(norm(text));
    }

    /** Cocuk modunda aranacak sorgular: sorguda izinli bir kelime yoksa sonuna eklenir. */
    public static List<String> queries(int level, String q) {
        List<String> out = new ArrayList<>();
        if (level <= KidCode.OFF || whitelisted(level, norm(q))) {
            out.add(q);
        } else {
            out.add(q + " ilahi");
            if (level == KidCode.COCUK) out.add(q + " çocuk şarkısı");
        }
        return out;
    }

    static boolean whitelisted(int level, String t) {
        for (String k : ILAHI) if (t.contains(" " + k)) return true;
        if (level == KidCode.COCUK) for (String k : COCUK) if (t.contains(" " + k)) return true;
        return false;
    }

    static boolean blocked(String t) {
        for (String k : BLOCK_WORD) if (t.contains(" " + k + " ")) return true;
        for (String k : BLOCK_PREFIX) if (t.contains(" " + k)) return true;
        return false;
    }

    /** Kucuk harf, Turkce harfler sadelesir, harf/rakam disi bosluk; basta ve sonda bosluk. */
    static String norm(String s) {
        if (s == null) return " ";
        String l = s.toLowerCase(new Locale("tr"))
                .replace('ı', 'i').replace('ç', 'c').replace('ğ', 'g').replace('ö', 'o')
                .replace('ş', 's').replace('ü', 'u');
        l = Normalizer.normalize(l, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        StringBuilder b = new StringBuilder(" ");
        boolean space = true;
        for (char c : l.toCharArray()) {
            if (Character.isLetterOrDigit(c)) {
                b.append(c);
                space = false;
            } else if (!space) {
                b.append(' ');
                space = true;
            }
        }
        if (!space) b.append(' ');
        return b.toString();
    }
}
