package com.mas.ricohprint;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;

/** تعديل منظور: أربع نقط على الصورة بتتحول لمستطيل مستقيم. */
public class QuadCrop {

    public static Bitmap crop(Bitmap src, float[] quad, int outW, int outH) {
        if (src == null || quad == null || quad.length < 8) return src;
        try {
            float[] dst = {0, 0, outW, 0, outW, outH, 0, outH};
            Matrix m = new Matrix();
            if (!m.setPolyToPoly(quad, 0, dst, 0, 4)) return src;
            Bitmap out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.drawColor(Color.WHITE);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(src, m, p);
            return out;
        } catch (Throwable t) {
            return src;
        }
    }
}
