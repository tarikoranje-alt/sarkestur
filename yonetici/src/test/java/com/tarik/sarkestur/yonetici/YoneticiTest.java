package com.tarik.sarkestur.yonetici;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import com.tarik.kidcode.KidCode;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class YoneticiTest {

    static void idle() {
        for (int i = 0; i < 4; i++) ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
    }

    static void shot(View v, String name) throws Exception {
        idle();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File out = new File(System.getProperty("shots.dir", "/tmp"), name + ".png");
        try (FileOutputStream fo = new FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, fo);
        }
        System.out.println("SHOT " + out);
    }

    static EditText edit(View v, int nth) {
        java.util.List<EditText> l = new java.util.ArrayList<>();
        collect(v, l);
        return l.get(nth);
    }

    static void collect(View v, java.util.List<EditText> l) {
        if (v instanceof EditText) l.add((EditText) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), l);
    }

    private void run(String tag) throws Exception {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        shot(a.getWindow().getDecorView(), tag + "1-empty");

        // Cihaz ekle penceresi: once hatali kod, sonra dogru
        String code = KidCode.deviceCode("test-android-id-1");
        a.addDialog();
        idle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        edit(d.getWindow().getDecorView(), 0).setText("Ali'nin telefonu");
        EditText ce = edit(d.getWindow().getDecorView(), 1);
        ce.setText(code.substring(0, 7) + (code.charAt(7) == 'A' ? 'B' : 'A'));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertNotNull(ce.getError());
        shot(d.getWindow().getDecorView(), tag + "2-add-error");
        ce.setText(KidCode.pretty(code).toLowerCase());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(1, a.devicesForTest().size());

        a.addForTest("Salondaki tablet", KidCode.deviceCode("test-android-id-2"), KidCode.ILAHI);
        shot(a.getWindow().getDecorView(), tag + "3-list");
        c.pause().stop().destroy();

        // Kayit kalici
        ActivityController<MainActivity> c2 = Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals(2, c2.get().devicesForTest().size());
        assertEquals(KidCode.ILAHI, c2.get().devicesForTest().get(1).level);
        c2.pause().stop().destroy();
    }

    @Test
    @Config(sdk = 35, qualifiers = "w393dp-h873dp-xxhdpi")
    public void light() throws Exception {
        run("yon-");
    }

    @Test
    @Config(sdk = 35, qualifiers = "w393dp-h873dp-night-xxhdpi")
    public void dark() throws Exception {
        run("yon-dark-");
    }
}
