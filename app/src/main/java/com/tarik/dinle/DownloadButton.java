package com.tarik.dinle;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** Indirme butonu: ok -> ilerleme halkasi -> tik. */
final class DownloadButton extends View {
    private String id;
    private final Drawable dl, done;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    DownloadButton(Context c) {
        super(c);
        dl = c.getDrawable(R.drawable.ic_download).mutate();
        dl.setTint(Ui.TEXT2);
        done = c.getDrawable(R.drawable.ic_download_done).mutate();
        done.setTint(Ui.ACCENT);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(Ui.dp(2.4f));
        track.setColor((Ui.TEXT2 & 0x00FFFFFF) | 0x4D000000);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(Ui.dp(2.4f));
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(Ui.ACCENT);
        fill.setColor(Ui.ACCENT);
        setBackground(Ui.rippleBorderless());
        setClickable(true);
    }

    void bind(String id) {
        this.id = id;
        boolean a = Downloads.active(id);
        setContentDescription(a ? "İndirmeyi durdur" : Downloads.done(id) ? "İndirildi" : "İndir");
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (id == null) return;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        if (Downloads.active(id)) {
            int p = Downloads.progress(id);
            float r = Ui.dp(9);
            oval.set(cx - r, cy - r, cx + r, cy + r);
            c.drawCircle(cx, cy, r, track);
            if (p < 0) {
                float start = (SystemClock.uptimeMillis() % 1000) * 0.36f;
                c.drawArc(oval, start, 90, false, arc);
                postInvalidateOnAnimation();
            } else {
                c.drawArc(oval, -90, Math.max(10, p * 3.6f), false, arc);
            }
            float s = Ui.dp(3);
            c.drawRect(cx - s, cy - s, cx + s, cy + s, fill);
        } else {
            Drawable d = Downloads.done(id) ? done : dl;
            int h = Ui.dp(12);
            d.setBounds((int) cx - h, (int) cy - h, (int) cx + h, (int) cy + h);
            d.draw(c);
        }
    }
}
