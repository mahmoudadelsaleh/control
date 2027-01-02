package com.mas.ricohprint;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;

import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** بيحوّل النص أو الصورة لملف PDF بمقاس A4 طولي أو عرضي (72 نقطة/بوصة). */
public class Pdf {

    static final int A4_W = 595;
    static final int A4_H = 842;
    static final int M = 36;

    static int W(boolean landscape) { return landscape ? A4_H : A4_W; }

    static int H(boolean landscape) { return landscape ? A4_W : A4_H; }

    public static byte[] fromText(String text, String title, boolean landscape) throws Exception {
        int W = W(landscape);
        int H = H(landscape);
        String body = (title == null ? "" : title + "\n\n") + (text == null ? "" : text);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.BLACK);
        tp.setTextSize(12f);

        StaticLayout sl = StaticLayout.Builder
                .obtain(body, 0, body.length(), tp, W - 2 * M)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setLineSpacing(0f, 1.15f)
                .setIncludePad(false)
                .build();

        int usable = H - 2 * M;
        int pages = Math.max(1, (sl.getHeight() + usable - 1) / usable);

        PdfDocument doc = new PdfDocument();
        try {
            for (int i = 0; i < pages; i++) {
                PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, i + 1).create();
                PdfDocument.Page pg = doc.startPage(pi);
                Canvas c = pg.getCanvas();
                c.drawColor(Color.WHITE);
                c.save();
                c.clipRect(M, M, W - M, H - M);
                c.translate(M, M - i * usable);
                sl.draw(c);
                c.restore();
                doc.finishPage(pg);
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    public static byte[] fromImage(Bitmap bmp, boolean landscape) throws Exception {
        int W = W(landscape);
        int H = H(landscape);
        int usableW = W - 2 * M;
        int usableH = H - 2 * M;
        float scale = Math.min(usableW / (float) bmp.getWidth(), usableH / (float) bmp.getHeight());
        int dw = Math.max(1, Math.round(bmp.getWidth() * scale));
        int dh = Math.max(1, Math.round(bmp.getHeight() * scale));
        int left = (W - dw) / 2;
        int top = (H - dh) / 2;

        PdfDocument doc = new PdfDocument();
        try {
            PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, 1).create();
            PdfDocument.Page pg = doc.startPage(pi);
            Canvas c = pg.getCanvas();
            c.drawColor(Color.WHITE);
            c.drawBitmap(bmp, null, new Rect(left, top, left + dw, top + dh), new Paint(Paint.FILTER_BITMAP_FLAG));
            doc.finishPage(pg);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    public static byte[] testPage(String printerLabel, String appLabel, boolean landscape) throws Exception {
        String when = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        String text =
                "صفحة اختبار — Printer MAS\n" +
                "Ricoh print test page\n\n" +
                "الطابعة: " + (printerLabel == null ? "—" : printerLabel) + "\n" +
                "النسخة: " + (appLabel == null ? "—" : appLabel) + "\n" +
                "الوقت: " + when + "\n\n" +
                "لو الصفحة دي خرجت سليمة، يبقى المسار اللي اتسجل في السجل شغال على الماكينة دي.\n" +
                "If this page prints, the route shown in the log works on this machine.\n\n" +
                "أ ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي\n" +
                "0123456789  ABCDEFGHIJKLMNOPQRSTUVWXYZ  abcdefghijklmnopqrstuvwxyz\n";
        return fromText(text, null, landscape);
    }

    /** أكتر من صورة، كل واحدة في صفحة. */
    public static byte[] fromBitmaps(java.util.List<Bitmap> bitmaps, boolean landscape) throws Exception {
        int W = W(landscape);
        int H = H(landscape);
        PdfDocument doc = new PdfDocument();
        try {
            int page = 0;
            for (Bitmap bmp : bitmaps) {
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
            }
            if (page == 0) throw new Exception("مفيش صور مقروءة");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    /** تدوير صورة بزاوية 90/180/270. */
    public static Bitmap rotate(Bitmap b, int deg) {
        if (b == null) return null;
        int d = ((deg % 360) + 360) % 360;
        if (d == 0) return b;
        try {
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.postRotate(d);
            return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        } catch (Throwable t) {
            return b;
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
