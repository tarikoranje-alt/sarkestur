package com.tarik.dinle;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.tarik.dinle.core.Yt;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    public static App I;
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    public static final ExecutorService IO = Executors.newCachedThreadPool();

    /** Ekranda bir mesaj gostermek icin (MainActivity acikken snackbar, degilse Toast). */
    public interface MessageSink {
        void show(String text);
    }

    static MessageSink sink;

    @Override
    public void onCreate() {
        super.onCreate();
        I = this;
        installCrashLogger();
        Prefs.initKidLevel(BuildConfig.KID_DEFAULT_ON, updated());
        IO.execute(Yt::init);
        Store.init(this);
        Player.init(this);
        Images.init(this);
    }

    /** Yeni kurulum degil, eski bir surumun ustune mi kuruldu? */
    private boolean updated() {
        try {
            android.content.pm.PackageInfo i = getPackageManager().getPackageInfo(getPackageName(), 0);
            return i.lastUpdateTime != i.firstInstallTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static void message(String text) {
        MAIN.post(() -> {
            if (sink != null) sink.show(text);
            else Toast.makeText(I, text, Toast.LENGTH_SHORT).show();
        });
    }

    public static File crashFile() {
        return new File(I.getFilesDir(), "crash.txt");
    }

    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                try (FileOutputStream fo = new FileOutputStream(crashFile())) {
                    fo.write(("Şarkestur " + BuildConfig.VERSION_NAME + " / thread " + t.getName() + "\n\n"
                            + sw).getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            if (def != null) def.uncaughtException(t, e);
        });
    }

    /** Hata mesajini kullaniciya anlasilir Turkce'ye cevirir. */
    public static String friendly(Throwable e) {
        String n = e.getClass().getSimpleName();
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException)
            return "İnternet bağlantısı yok";
        if (e instanceof java.net.SocketTimeoutException) return "Bağlantı zaman aşımına uğradı";
        if (n.contains("AgeRestricted")) return "Yaş sınırlı video, çalınamıyor";
        if (n.contains("GeographicRestriction")) return "Bu video bu ülkede yok";
        if (n.contains("Private")) return "Bu video gizli";
        if (n.contains("Paid") || n.contains("Premium")) return "Bu video ücretli";
        if (n.contains("SignInConfirmNotBot") || n.contains("ReCaptcha"))
            return "YouTube geçici olarak engelledi, biraz sonra dene";
        if (n.contains("ContentNotAvailable")) return "Bu video kullanılamıyor";
        if (m.isEmpty()) return n;
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }
}
