package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;

/** بيبني ملف الطباعة النهائي بنفس التخطيط اللي اتشاف في المعاينة. */
public class LayoutPdf {

    public static byte[] build(Context c, byte[] srcPdf, PageLayout layout, boolean landscape) throws Exception {
        int pw = landscape ? 842 : 595;
        int ph = landscape ? 595 : 842;
        File f = PageRender.writeTemp(c, srcPdf);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer src = new PdfRenderer(pfd);
        PdfDocument out = new PdfDocument();
        try {
            int total = src.getPageCount();
            Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
            Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(1.2f);
            border.setColor(Color.parseColor("#666666"));
            for (int i = 0; i < total; i++) {
                PdfRenderer.Page p = src.openPage(i);
                try {
                    Bitmap bmp = Bitmap.createBitmap(Math.max(1, p.getWidth() * 2), Math.max(1, p.getHeight() * 2), Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(pw, ph, i + 1).create();
                    PdfDocument.Page pg = out.startPage(pi);
                    Canvas cv = pg.getCanvas();
                    cv.drawColor(Color.WHITE);
                    layout.draw(cv, pw, ph, bmp, bmpPaint, border);
                    out.finishPage(pg);
                    bmp.recycle();
                } finally {
                    try { p.close(); } catch (Throwable ignored) { }
                }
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
}
