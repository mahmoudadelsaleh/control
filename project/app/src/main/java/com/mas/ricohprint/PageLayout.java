package com.mas.ricohprint;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

/** إعدادات تخطيط الصفحة: ملء، تكبير، إزاحة، تدوير، وحدود. */
public class PageLayout {
    public float zoom = 1f;
    public float dx = 0f;          // نسبة من عرض الصفحة
    public float dy = 0f;          // نسبة من ارتفاع الصفحة
    public int rotation = 0;       // 0 / 90 / 180 / 270
    public boolean fill = false;   // ملء الصفحة (قص) بدل الاحتواء
    public boolean pageBorder = false;
    public boolean docBorder = false;

    public void reset() {
        zoom = 1f; dx = 0f; dy = 0f; rotation = 0; fill = false;
    }

    public boolean isDefault() {
        return Math.abs(zoom - 1f) < 0.001f && Math.abs(dx) < 0.001f && Math.abs(dy) < 0.001f
                && rotation == 0 && !fill && !pageBorder && !docBorder;
    }

    /** بيرسم الصفحة والمحتوى عليها بنفس الإعدادات في المعاينة والطباعة. */
    public void draw(Canvas c, int pw, int ph, Bitmap bmp, Paint bmpPaint, Paint border) {
        if (bmp == null) return;
        c.save();
        c.translate(pw / 2f + dx * pw, ph / 2f + dy * ph);
        c.rotate(rotation);
        float bw = bmp.getWidth();
        float bh = bmp.getHeight();
        float base = fill ? Math.max(pw / bw, ph / bh) : Math.min(pw / bw, ph / bh);
        float s = base * zoom;
        float w = bw * s;
        float h = bh * s;
        RectF dst = new RectF(-w / 2f, -h / 2f, w / 2f, h / 2f);
        c.drawBitmap(bmp, null, dst, bmpPaint);
        if (docBorder && border != null) c.drawRect(dst, border);
        c.restore();
        if (pageBorder && border != null) {
            border.setColor(Color.parseColor("#0B3D91"));
            c.drawRect(1f, 1f, pw - 1f, ph - 1f, border);
            border.setColor(Color.parseColor("#666666"));
        }
    }

    public PageLayout copy() {
        PageLayout l = new PageLayout();
        l.zoom = zoom; l.dx = dx; l.dy = dy; l.rotation = rotation;
        l.fill = fill; l.pageBorder = pageBorder; l.docBorder = docBorder;
        return l;
    }
}
