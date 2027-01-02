package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** محرر المنظور: بتسحب الأربع نقط على الصورة. */
public class QuadEditorView extends View {

    private Bitmap image;
    private final float[] quad = new float[8];   // إحداثيات الصورة الأصلية
    private final Paint imgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF fit = new RectF();
    private int active = -1;

    public QuadEditorView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(3f);
        line.setColor(Color.parseColor("#D4AF37"));
        handle.setColor(Color.parseColor("#D4AF37"));
        handleRing.setStyle(Paint.Style.STROKE);
        handleRing.setStrokeWidth(3f);
        handleRing.setColor(Color.WHITE);
        setBackgroundColor(Color.parseColor("#07070A"));
    }

    public void setImage(Bitmap b) {
        image = b;
        if (b != null) {
            float w = b.getWidth();
            float h = b.getHeight();
            float inset = 0.06f;
            // ترتيب: أعلى يسار، أعلى يمين، أسفل يمين، أسفل يسار
            quad[0] = w * inset;      quad[1] = h * inset;
            quad[2] = w * (1 - inset); quad[3] = h * inset;
            quad[4] = w * (1 - inset); quad[5] = h * (1 - inset);
            quad[6] = w * inset;       quad[7] = h * (1 - inset);
        }
        invalidate();
    }

    public float[] getQuad() {
        return quad.clone();
    }

    public void resetQuad() {
        if (image != null) setImage(image);
    }

    private void computeFit() {
        if (image == null) return;
        float vw = getWidth() - 20;
        float vh = getHeight() - 20;
        float s = Math.min(vw / image.getWidth(), vh / image.getHeight());
        float w = image.getWidth() * s;
        float h = image.getHeight() * s;
        fit.set((getWidth() - w) / 2f, (getHeight() - h) / 2f, (getWidth() + w) / 2f, (getHeight() + h) / 2f);
    }

    private float sx(float ix) {
        return fit.left + ix * fit.width() / image.getWidth();
    }

    private float sy(float iy) {
        return fit.top + iy * fit.height() / image.getHeight();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (image == null) return;
        computeFit();
        c.drawBitmap(image, null, fit, imgPaint);

        Path p = new Path();
        p.moveTo(sx(quad[0]), sy(quad[1]));
        p.lineTo(sx(quad[2]), sy(quad[3]));
        p.lineTo(sx(quad[4]), sy(quad[5]));
        p.lineTo(sx(quad[6]), sy(quad[7]));
        p.close();
        c.drawPath(p, line);

        for (int i = 0; i < 4; i++) {
            float x = sx(quad[i * 2]);
            float y = sy(quad[i * 2 + 1]);
            c.drawCircle(x, y, 16f, handle);
            c.drawCircle(x, y, 16f, handleRing);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (image == null) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                active = nearest(e.getX(), e.getY());
                return active >= 0;
            }
            case MotionEvent.ACTION_MOVE: {
                if (active < 0) return false;
                float ix = (e.getX() - fit.left) * image.getWidth() / fit.width();
                float iy = (e.getY() - fit.top) * image.getHeight() / fit.height();
                ix = Math.max(0, Math.min(image.getWidth(), ix));
                iy = Math.max(0, Math.min(image.getHeight(), iy));
                quad[active * 2] = ix;
                quad[active * 2 + 1] = iy;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                active = -1;
                return true;
        }
        return super.onTouchEvent(e);
    }

    private int nearest(float x, float y) {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float dx = sx(quad[i * 2]) - x;
            float dy = sy(quad[i * 2 + 1]) - y;
            float d = dx * dx + dy * dy;
            if (d < bestD) { bestD = d; best = i; }
        }
        return bestD < 120f * 120f ? best : -1;
    }
}
