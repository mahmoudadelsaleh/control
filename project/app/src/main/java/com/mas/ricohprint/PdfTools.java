package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;

/** اختيار صفحات من PDF وبناء ملف جديد بالصفحات المختارة بس. */
public class PdfTools {

    public static int pageCount(Context c, byte[] pdf) {
        return PageRender.pageCount(c, pdf);
    }

    public static byte[] subset(Context c, byte[] pdf, boolean[] keep) throws Exception {
        File f = PageRender.writeTemp(c, pdf);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer src = new PdfRenderer(pfd);
        PdfDocument out = new PdfDocument();
        try {
            int total = src.getPageCount();
            int pageNo = 0;
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < total; i++) {
                if (keep != null && i < keep.length && !keep[i]) continue;
                PdfRenderer.Page p = src.openPage(i);
                try {
                    int pw = p.getWidth();
                    int ph = p.getHeight();
                    int scale = 2; // ~144 نقطة/بوصة
                    Bitmap bmp = Bitmap.createBitmap(Math.max(1, pw * scale), Math.max(1, ph * scale), Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    pageNo++;
                    PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(pw, ph, pageNo).create();
                    PdfDocument.Page pg = out.startPage(pi);
                    Canvas cv = pg.getCanvas();
                    cv.drawColor(Color.WHITE);
                    cv.drawBitmap(bmp, null, new Rect(0, 0, pw, ph), paint);
                    out.finishPage(pg);
                    bmp.recycle();
                } finally {
                    try { p.close(); } catch (Throwable ignored) { }
                }
            }
            if (pageNo == 0) throw new Exception("مفيش صفحات مختارة");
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
}
