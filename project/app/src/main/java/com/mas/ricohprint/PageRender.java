package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;

/** تحويل صفحات PDF لصور للمعاينة (على الموبايل قبل الإرسال). */
public class PageRender {

    public static File writeTemp(Context c, byte[] pdf) throws Exception {
        File f = File.createTempFile("ricoh", ".pdf", c.getCacheDir());
        FileOutputStream fo = new FileOutputStream(f);
        try {
            fo.write(pdf);
        } finally {
            try { fo.close(); } catch (Throwable ignored) { }
        }
        return f;
    }

    public static int pageCount(Context c, byte[] pdf) {
        File f = null;
        ParcelFileDescriptor pfd = null;
        PdfRenderer r = null;
        try {
            f = writeTemp(c, pdf);
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            r = new PdfRenderer(pfd);
            return r.getPageCount();
        } catch (Throwable t) {
            return 0;
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
            try { if (pfd != null) pfd.close(); } catch (Throwable ignored) { }
            try { if (f != null) f.delete(); } catch (Throwable ignored) { }
        }
    }

    public static Bitmap render(Context c, byte[] pdf, int index, int targetWidth) {
        File f = null;
        ParcelFileDescriptor pfd = null;
        PdfRenderer r = null;
        try {
            f = writeTemp(c, pdf);
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            r = new PdfRenderer(pfd);
            if (index < 0 || index >= r.getPageCount()) return null;
            PdfRenderer.Page p = r.openPage(index);
            try {
                int w = Math.max(200, targetWidth);
                int h = Math.max(1, (int) (w * (float) p.getHeight() / Math.max(1, p.getWidth())));
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bmp;
            } finally {
                try { p.close(); } catch (Throwable ignored) { }
            }
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
            try { if (pfd != null) pfd.close(); } catch (Throwable ignored) { }
            try { if (f != null) f.delete(); } catch (Throwable ignored) { }
        }
    }
}
