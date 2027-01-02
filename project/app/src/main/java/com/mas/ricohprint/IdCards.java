package com.mas.ricohprint;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * ورقة كروت هوية: A4 فيها 10 خانات (عمودين × 5 صفوف)، مقاس الكارت 85.6×54 مم.
 * الوجه الخلفي بيتحط في العمود المعاكس عشان يطلع ورا صح في الطباعة على الوجهين.
 */
public class IdCards {

    static final float MM = 2.83465f;
    static final float PAGE_W = 210 * MM;
    static final float PAGE_H = 297 * MM;
    static final float CARD_W = 85.6f * MM;
    static final float CARD_H = 54f * MM;
    static final int COLS = 2;
    static final int ROWS = 5;
    static final int PER_SHEET = COLS * ROWS;

    public static class Card {
        public Bitmap front;
        public Bitmap back;
    }

    public static int slotCount() {
        return PER_SHEET;
    }

    public static RectF slot(int index, boolean mirrored) {
        int row = index / COLS;
        int col = index % COLS;
        if (mirrored) col = COLS - 1 - col;
        float cellW = PAGE_W / COLS;
        float cellH = PAGE_H / ROWS;
        float x = col * cellW + (cellW - CARD_W) / 2f;
        float y = row * cellH + (cellH - CARD_H) / 2f;
        return new RectF(x, y, x + CARD_W, y + CARD_H);
    }

    /** يبني ورقة/ورقين لكل 10 كروت. */
    public static byte[] build(List<Card> cards, boolean duplex) throws Exception {
        PdfDocument doc = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        try {
            int pageNo = 0;
            for (int start = 0; start < cards.size(); start += PER_SHEET) {
                List<Card> chunk = new ArrayList<>();
                for (int i = start; i < Math.min(cards.size(), start + PER_SHEET); i++) chunk.add(cards.get(i));

                // الوجه الأول: الأمارات
                pageNo++;
                PdfDocument.Page p1 = doc.startPage(new PdfDocument.PageInfo.Builder((int) PAGE_W, (int) PAGE_H, pageNo).create());
                Canvas c1 = p1.getCanvas();
                c1.drawColor(Color.WHITE);
                boolean hasBack = false;
                for (int i = 0; i < chunk.size(); i++) {
                    Card card = chunk.get(i);
                    if (card.front != null) drawCover(c1, card.front, slot(i, false), paint);
                    if (card.back != null) hasBack = true;
                }
                doc.finishPage(p1);

                // الوجه التاني: الظهور، معكوسة لو الطباعة على الوجهين
                if (hasBack) {
                    pageNo++;
                    PdfDocument.Page p2 = doc.startPage(new PdfDocument.PageInfo.Builder((int) PAGE_W, (int) PAGE_H, pageNo).create());
                    Canvas c2 = p2.getCanvas();
                    c2.drawColor(Color.WHITE);
                    for (int i = 0; i < chunk.size(); i++) {
                        Card card = chunk.get(i);
                        if (card.back != null) drawCover(c2, card.back, slot(i, duplex), paint);
                    }
                    doc.finishPage(p2);
                }
            }
            if (pageNo == 0) throw new Exception("مفيش كروت");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    /** بيرسم الصورة وهي مغطية الخانة بالكامل من غير تشويه. */
    static void drawCover(Canvas c, Bitmap b, RectF dst, Paint p) {
        if (b == null) return;
        float scale = Math.max(dst.width() / b.getWidth(), dst.height() / b.getHeight());
        float sw = dst.width() / scale;
        float sh = dst.height() / scale;
        float left = (b.getWidth() - sw) / 2f;
        float top = (b.getHeight() - sh) / 2f;
        Rect src = new Rect((int) left, (int) top, (int) (left + sw), (int) (top + sh));
        c.drawBitmap(b, src, dst, p);
    }

    /** نسبة الكارت: 85.6×54. */
    public static int cardPxW(int h) {
        return Math.max(1, Math.round(h * (CARD_W / CARD_H)));
    }
}
