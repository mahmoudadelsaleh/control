package com.mas.ricohprint;

import android.graphics.Bitmap;

/**
 * تنضيف صور الورق قبل الطباعة: إزالة الظلال وانعكاس الضوء بتقسيم الصورة
 * على خلفيتها المقدّرة، ثم توسيع التباين وحدّة خفيفة تحافظ على الخطوط الرفيعة.
 */
public class ImageClean {

    public static final int OFF = 0;
    public static final int GRAY = 1;
    public static final int BW = 2;

    public static Bitmap clean(Bitmap src, int mode) {
        if (src == null || mode == OFF) return src;
        try {
            Bitmap small = fit(src, 1800);
            int w = small.getWidth();
            int h = small.getHeight();
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);

            int[] lum = new int[w * h];
            for (int i = 0; i < px.length; i++) {
                int c = px[i];
                int r = (c >> 16) & 0xff;
                int g = (c >> 8) & 0xff;
                int b = c & 0xff;
                lum[i] = (r * 77 + g * 151 + b * 28) >> 8;
            }

            long[] integral = integral(lum, w, h);
            int radius = Math.max(10, Math.min(w, h) / 10);

            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                int y0 = Math.max(0, y - radius);
                int y1 = Math.min(h - 1, y + radius);
                for (int x = 0; x < w; x++) {
                    int x0 = Math.max(0, x - radius);
                    int x1 = Math.min(w - 1, x + radius);
                    long sum = box(integral, w, x0, y0, x1, y1);
                    int area = (x1 - x0 + 1) * (y1 - y0 + 1);
                    int bg = (int) (sum / area);
                    if (bg < 35) bg = 35;
                    int v = (int) (lum[y * w + x] * 240L / bg);
                    out[y * w + x] = v > 255 ? 255 : v;
                }
            }

            stretch(out);
            sharpen(out, w, h, 0.55f);

            if (mode == BW) {
                int t = otsu(out);
                for (int i = 0; i < out.length; i++) out[i] = out[i] < t ? 0 : 255;
            }

            int[] argb = new int[w * h];
            for (int i = 0; i < out.length; i++) {
                int v = out[i];
                argb[i] = 0xff000000 | (v << 16) | (v << 8) | v;
            }
            Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            res.setPixels(argb, 0, w, 0, 0, w, h);
            if (small != src) small.recycle();
            return res;
        } catch (Throwable t) {
            return src;
        }
    }

    static Bitmap fit(Bitmap src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        int max = Math.max(w, h);
        if (max <= maxDim) return src;
        float s = maxDim / (float) max;
        Bitmap b = Bitmap.createScaledBitmap(src, Math.max(1, (int) (w * s)), Math.max(1, (int) (h * s)), true);
        return b;
    }

    static long[] integral(int[] lum, int w, int h) {
        long[] it = new long[(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) {
            long rowSum = 0;
            for (int x = 0; x < w; x++) {
                rowSum += lum[y * w + x];
                it[(y + 1) * (w + 1) + (x + 1)] = it[y * (w + 1) + (x + 1)] + rowSum;
            }
        }
        return it;
    }

    static long box(long[] it, int w, int x0, int y0, int x1, int y1) {
        int W = w + 1;
        return it[(y1 + 1) * W + (x1 + 1)] - it[y0 * W + (x1 + 1)] - it[(y1 + 1) * W + x0] + it[y0 * W + x0];
    }

    /** توسيع التباين على أساس النسب المئوية، مش على أقصى وأدنى قيمة. */
    static void stretch(int[] v) {
        int[] hist = new int[256];
        for (int x : v) hist[Math.max(0, Math.min(255, x))]++;
        int total = v.length;
        int low = 0, high = 255;
        int acc = 0;
        for (int i = 0; i < 256; i++) {
            acc += hist[i];
            if (acc > total * 0.02) { low = i; break; }
        }
        acc = 0;
        for (int i = 255; i >= 0; i--) {
            acc += hist[i];
            if (acc > total * 0.02) { high = i; break; }
        }
        if (high - low < 40) return;
        float scale = 255f / (high - low);
        for (int i = 0; i < v.length; i++) {
            int nv = (int) ((v[i] - low) * scale);
            v[i] = Math.max(0, Math.min(255, nv));
        }
    }

    static void sharpen(int[] v, int w, int h, float amount) {
        int[] src = v.clone();
        long[] it = integral(src, w, h);
        int r = 1;
        for (int y = 0; y < h; y++) {
            int y0 = Math.max(0, y - r), y1 = Math.min(h - 1, y + r);
            for (int x = 0; x < w; x++) {
                int x0 = Math.max(0, x - r), x1 = Math.min(w - 1, x + r);
                int area = (x1 - x0 + 1) * (y1 - y0 + 1);
                int blur = (int) (box(it, w, x0, y0, x1, y1) / area);
                int val = src[y * w + x];
                int sharp = (int) (val + amount * (val - blur));
                v[y * w + x] = Math.max(0, Math.min(255, sharp));
            }
        }
    }

    static int otsu(int[] v) {
        int[] hist = new int[256];
        for (int x : v) hist[Math.max(0, Math.min(255, x))]++;
        int total = v.length;
        double sum = 0;
        for (int i = 0; i < 256; i++) sum += i * (double) hist[i];
        double sumB = 0;
        int wB = 0;
        double best = -1;
        int threshold = 128;
        for (int t = 0; t < 256; t++) {
            wB += hist[t];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += t * (double) hist[t];
            double mB = sumB / wB;
            double mF = (sum - sumB) / wF;
            double between = (double) wB * wF * (mB - mF) * (mB - mF);
            if (between > best) { best = between; threshold = t; }
        }
        return threshold;
    }
}
