package com.tarik.dinle;

import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;

/** Ekolayzer + bas guclendirici. Her yeni MediaPlayer oturumuna baglanir. */
final class Eq {
    private Eq() { }

    private static Equalizer eq;
    private static BassBoost bass;
    private static int session = -1;

    /** Ayarlar ekrani icin bant bilgisi. */
    static final class Info {
        short bands;
        short min, max;
        int[] centers; // mHz
        String[] presets;
    }

    private static Info info;

    static synchronized void attach(int sessionId) {
        release();
        session = sessionId;
        if (!Prefs.eqOn()) return;
        try {
            eq = new Equalizer(0, sessionId);
            apply();
            eq.setEnabled(true);
        } catch (Throwable e) {
            eq = null;
        }
        try {
            bass = new BassBoost(0, sessionId);
            if (bass.getStrengthSupported()) bass.setStrength((short) Prefs.bass());
            bass.setEnabled(Prefs.bass() > 0);
        } catch (Throwable e) {
            bass = null;
        }
    }

    static synchronized void release() {
        try {
            if (eq != null) eq.release();
        } catch (Throwable ignored) {
        }
        try {
            if (bass != null) bass.release();
        } catch (Throwable ignored) {
        }
        eq = null;
        bass = null;
    }

    /** Ayar degisince calan sarkiya hemen uygula. */
    static synchronized void refresh() {
        if (session >= 0) attach(session);
    }

    private static void apply() {
        int preset = Prefs.eqPreset();
        if (preset >= 0 && preset < eq.getNumberOfPresets()) {
            eq.usePreset((short) preset);
        } else {
            for (short b = 0; b < eq.getNumberOfBands(); b++) {
                eq.setBandLevel(b, (short) Prefs.eqBand(b));
            }
        }
    }

    static synchronized Info info() {
        if (info != null) return info;
        Equalizer e = null;
        try {
            e = eq != null ? eq : new Equalizer(0, session >= 0 ? session : 0);
            Info i = new Info();
            i.bands = e.getNumberOfBands();
            short[] r = e.getBandLevelRange();
            i.min = r[0];
            i.max = r[1];
            i.centers = new int[i.bands];
            for (short b = 0; b < i.bands; b++) i.centers[b] = e.getCenterFreq(b);
            i.presets = new String[e.getNumberOfPresets()];
            for (short p = 0; p < i.presets.length; p++) i.presets[p] = e.getPresetName(p);
            info = i;
            return i;
        } catch (Throwable t) {
            return null;
        } finally {
            if (e != null && e != eq) {
                try {
                    e.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Hazir ayarin bant seviyeleri (gostermek icin). */
    static synchronized short[] presetLevels(int preset) {
        Equalizer e = null;
        try {
            e = new Equalizer(0, session >= 0 ? session : 0);
            e.usePreset((short) preset);
            short[] out = new short[e.getNumberOfBands()];
            for (short b = 0; b < out.length; b++) out[b] = e.getBandLevel(b);
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            if (e != null) {
                try {
                    e.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
