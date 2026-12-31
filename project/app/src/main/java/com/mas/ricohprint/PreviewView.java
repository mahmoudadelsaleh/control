package com.mas.ricohprint;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** معاينة حيّة: تسحب المحتوى بإصبعك وتكبّره بإصبعين، والتغيير بيظهر فورًا. */
public class PreviewView extends View {

    public interface OnChange {
        void changed();
    }

    private Bitmap page;
    private final PageLayout layout;
    private OnChange onChange;

    private final Paint pagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pageRect = new RectF();

    private float lastX, lastY;
    private float lastDist;
    private boolean dragging;

    public PreviewView(Context c, PageLayout layout) {
        super(c);
        this.layout = layout;
        pagePaint.setColor(Color.WHITE);
        shadow.setColor(0x66000000);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.2f);
        border.setColor(Color.parseColor("#666666"));
        setBackgroundColor(Color.parseColor("#121216"));
    }

    public void setPage(Bitmap b) {
        page = b;
        invalidate();
    }

    public void setOnChange(OnChange l) {
        onChange = l;
    }

    private void computePageRect() {
        float availW = getWidth() - 24;
        float availH = getHeight() - 24;
        float ar = 595f / 842f;   // نسبة A4؛ بتتظبط من المحتوى
        if (page != null) {
            int pw = page.getWidth();
            int ph = page.getHeight();
            ar = pw / (float) ph;
        }
        if (ar <= 0) ar = 595f / 842f;
        float w = availW;
        float h = w / ar;
        if (h > availH) { h = availH; w = h * ar; }
        float left = (getWidth() - w) / 2f;
        float top = (getHeight() - h) / 2f;
        pageRect.set(left, top, left + w, top + h);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        computePageRect();
        c.drawRect(pageRect.left + 4, pageRect.top + 6, pageRect.right + 4, pageRect.bottom + 6, shadow);
        c.drawRect(pageRect, pagePaint);
        c.save();
        c.translate(pageRect.left, pageRect.top);
        float pw = pageRect.width();
        float ph = pageRect.height();
        if (page != null) {
            float sc = Math.min(pw / page.getWidth(), ph / page.getHeight());
            c.scale(sc, sc);
            layout.draw(c, (int) (pw / sc), (int) (ph / sc), page, bmpPaint, border);
        }
        c.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                dragging = true;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() >= 2) {
                    lastDist = dist(e);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() >= 2) {
                    float d = dist(e);
                    if (lastDist > 10 && d > 10) {
                        float f = d / lastDist;
                        layout.zoom = Math.max(0.2f, Math.min(4f, layout.zoom * f));
                        lastDist = d;
                        fire();
                    }
                } else if (dragging) {
                    float ddx = (e.getX() - lastX) / Math.max(1f, pageRect.width());
                    float ddy = (e.getY() - lastY) / Math.max(1f, pageRect.height());
                    layout.dx += ddx;
                    layout.dy += ddy;
                    layout.dx = Math.max(-1f, Math.min(1f, layout.dx));
                    layout.dy = Math.max(-1f, Math.min(1f, layout.dy));
                    lastX = e.getX();
                    lastY = e.getY();
                    fire();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
        }
        return super.onTouchEvent(e);
    }

    private float dist(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void fire() {
        invalidate();
        if (onChange != null) onChange.changed();
    }
}
