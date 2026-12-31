package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

/**
 * تجميع أكتر من صفحة أو صورة في ورقة واحدة (N-up)، كله على الموبايل
 * قبل ما الجوب يتبعت للطابعة.
 */
public class Impose {

    static final int PW = 595;
    static final int PH = 842;
    static final int M = 16;
    static final int GAP = 8;

    public static int[] grid(int perSheet, boolean landscape) {
        if (landscape && perSheet == 2) return new int[]{2, 1};
        switch (perSheet) {
            case 2: return new int[]{1, 2};
            case 4: return new int[]{2, 2};
            case 6: return new int[]{2, 3};
            case 9: return new int[]{3, 3};
            default: return new int[]{1, 1};
        }
    }

    /** يحوّل PDF لورقات فيها perSheet صفحات في الورقة. */
    public static byte[] apply(Context c, byte[] srcPdf, int perSheet, boolean landscape) throws Exception {
        if (perSheet <= 1 || srcPdf == null || srcPdf.length == 0) return srcPdf;
        final int W = landscape ? PH : PW;
        final int H = landscape ? PW : PH;
        int[] g = grid(perSheet, landscape);
        int cols = g[0], rows = g[1];

        File f = PageRender.writeTemp(c, srcPdf);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer src = new PdfRenderer(pfd);
        PdfDocument out = new PdfDocument();
        try {
            int total = src.getPageCount();
            int perPage = cols * rows;
            int sheets = (total + perPage - 1) / perPage;
            int cellW = (W - 2 * M - (cols - 1) * GAP) / cols;
            int cellH = (H - 2 * M - (rows - 1) * GAP) / rows;

            Paint frame = new Paint();
            frame.setStyle(Paint.Style.STROKE);
            frame.setStrokeWidth(0.5f);
            frame.setColor(Color.parseColor("#CCCCCC"));

            Paint draw = new Paint(Paint.FILTER_BITMAP_FLAG);

            for (int s = 0; s < sheets; s++) {
                PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, s + 1).create();
                PdfDocument.Page pg = out.startPage(pi);
                Canvas cv = pg.getCanvas();
                cv.drawColor(Color.WHITE);
                for (int k = 0; k < perPage; k++) {
                    int idx = s * perPage + k;
                    if (idx >= total) break;
                    int col = k % cols;
                    int row = k / cols;
                    int x = M + col * (cellW + GAP);
                    int y = M + row * (cellH + GAP);

                    PdfRenderer.Page p = src.openPage(idx);
                    try {
                        float scale = Math.min(cellW / (float) p.getWidth(), cellH / (float) p.getHeight());
                        int pw = Math.max(1, (int) (p.getWidth() * scale));
                        int ph = Math.max(1, (int) (p.getHeight() * scale));
                        Bitmap bmp = Bitmap.createBitmap(pw * 2, ph * 2, Bitmap.Config.ARGB_8888);
                        bmp.eraseColor(Color.WHITE);
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        int dx = x + (cellW - pw) / 2;
                        int dy = y + (cellH - ph) / 2;
                        cv.drawBitmap(bmp, null, new Rect(dx, dy, dx + pw, dy + ph), draw);
                        bmp.recycle();
                    } finally {
                        try { p.close(); } catch (Throwable ignored) { }
                    }
                    cv.drawRect(x, y, x + cellW, y + cellH, frame);
                }
                out.finishPage(pg);
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            out.writeTo(bos);
            return bos.toByteArray();
        } finally {
            out.close();
            src.close();
            pfd.close();
            f.delete();
        }
    }

    /** يحوّل عدة صور لملف PDF، كل صورة في صفحة. */
    public static byte[] fromImages(List<byte[]> images, boolean landscape) throws Exception {
        final int W = landscape ? PH : PW;
        final int H = landscape ? PW : PH;
        PdfDocument doc = new PdfDocument();
        try {
            int page = 0;
            for (byte[] img : images) {
                Bitmap bmp = decode(img, 2400);
                if (bmp == null) continue;
                page++;
                PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, page).create();
                PdfDocument.Page pg = doc.startPage(pi);
                Canvas c = pg.getCanvas();
                c.drawColor(Color.WHITE);
                int usableW = W - 2 * M;
                int usableH = H - 2 * M;
                float scale = Math.min(usableW / (float) bmp.getWidth(), usableH / (float) bmp.getHeight());
                int dw = Math.max(1, Math.round(bmp.getWidth() * scale));
                int dh = Math.max(1, Math.round(bmp.getHeight() * scale));
                int left = (W - dw) / 2;
                int top = (H - dh) / 2;
                c.drawBitmap(bmp, null, new Rect(left, top, left + dw, top + dh), new Paint(Paint.FILTER_BITMAP_FLAG));
                doc.finishPage(pg);
                bmp.recycle();
            }
            if (page == 0) throw new Exception("مفيش صور مقروءة");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    static Bitmap decode(byte[] bytes, int maxDim) {
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, probe);
        if (probe.outWidth <= 0) return null;
        BitmapFactory.Options opt = new BitmapFactory.Options();
        int sample = 1;
        int max = Math.max(probe.outWidth, probe.outHeight);
        while (max / sample > maxDim) sample *= 2;
        opt.inSampleSize = sample;
        opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opt);
    }
}
