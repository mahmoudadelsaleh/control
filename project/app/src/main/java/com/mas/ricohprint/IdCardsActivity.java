package com.mas.ricohprint;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** طباعة كروت هوية: 10 خانات في ورقة A4، وجهين، وتعديل منظور. */
public class IdCardsActivity extends Activity {

    private static final int REQ_IMAGES = 2001;

    private LinearLayout list;
    private TextView duplexValue;
    private TextView copiesValue;
    private TextView countLabel;

    private final List<Bitmap> images = new ArrayList<>();
    private final List<Boolean> isBack = new ArrayList<>();
    private boolean duplex = true;
    private int copies = 1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(MainActivity.C_BG);
        setContentView(buildUi());
        refreshList();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(int color, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView title(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button primary(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFF0A0A0A);
        b.setBackground(round(MainActivity.C_GOLD, 0, 14));
        b.setStateListAnimator(null);
        return b;
    }

    private Button secondary(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(MainActivity.C_GOLD);
        b.setBackground(round(0x00000000, MainActivity.C_GOLD_DIM, 14));
        b.setStateListAnimator(null);
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(MainActivity.C_CARD, 0x40D4AF37, 18));
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private View buildUi() {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(MainActivity.C_BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(14), dp(18), dp(14), dp(30));
        sc.addView(root);

        root.addView(title("كروت الهوية", 24, MainActivity.C_GOLD, true));
        TextView sub = title("ورقة A4 فيها 10 خانات (عمودين × 5 صفوف)، مقاس الكارت 85.6 × 54 مم.", 12, MainActivity.C_DIM, false);
        sub.setPadding(0, dp(2), 0, dp(14));
        root.addView(sub);

        LinearLayout c1 = card();
        c1.addView(title("صور الكروت", 15, MainActivity.C_GOLD, true));
        TextView hint = title("اختار صور الأوجه. التطبيق بيرتبهم: الأولى أمامي كارت ١، التانية خلفي كارت ١، وبعدها كارت ٢… تقدر تعكس أي صورة بالضغط على اسمها.", 11, MainActivity.C_DIM, false);
        hint.setPadding(0, dp(4), 0, dp(10));
        c1.addView(hint);

        Button pick = primary("اختار صور الكروت");
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickImages(); }
        });
        c1.addView(pick);

        countLabel = title("", 12, MainActivity.C_SILVER, true);
        countLabel.setPadding(0, dp(10), 0, dp(6));
        c1.addView(countLabel);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        c1.addView(list);
        root.addView(c1);

        LinearLayout c2 = card();
        c2.addView(title("إعدادات الورقة", 15, MainActivity.C_GOLD, true));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        row1.setPadding(0, dp(10), 0, dp(10));
        row1.addView(title("طباعة على الوجهين", 14, MainActivity.C_SILVER, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        duplexValue = title("مفعّلة", 14, MainActivity.C_GOLD, true);
        row1.addView(duplexValue);
        row1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                duplex = !duplex;
                duplexValue.setText(duplex ? "مفعّلة" : "متوقفة");
            }
        });
        c2.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        row2.setPadding(0, dp(10), 0, dp(10));
        row2.addView(title("عدد النسخ", 14, MainActivity.C_SILVER, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        copiesValue = title("1", 14, MainActivity.C_GOLD, true);
        row2.addView(copiesValue);
        row2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askCopies(); }
        });
        c2.addView(row2);

        TextView note = title("لو الوجهين مفعّلة: الورقة الأولى فيها الأمارات، والتانية فيها الظهور في العمود المقابل — فكل ظهر بيطلع ورا أمامه بالظبط.", 11, MainActivity.C_DIM, false);
        note.setPadding(0, dp(6), 0, 0);
        c2.addView(note);
        root.addView(c2);

        Button go = primary("معاينة واطبع");
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { buildAndPreview(); }
        });
        root.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return sc;
    }

    // ---------- الصور ----------

    private void pickImages() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_IMAGES);
        } catch (Throwable t) {
            toast("مش لاقي مدير الملفات");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMAGES || res != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData cd = data.getClipData();
            for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        for (Uri u : uris) {
            Bitmap b = loadImage(u);
            if (b != null) {
                images.add(b);
                isBack.add(images.size() % 2 == 0);
            }
        }
        refreshList();
    }

    private Bitmap loadImage(Uri u) {
        try {
            InputStream in = getContentResolver().openInputStream(u);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            byte[] raw = bos.toByteArray();
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, probe);
            int sample = 1;
            int max = Math.max(probe.outWidth, probe.outHeight);
            while (max / sample > 2200) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        } catch (Throwable t) {
            return null;
        }
    }

    private void refreshList() {
        list.removeAllViews();
        int cards = (images.size() + 1) / 2;
        countLabel.setText(images.isEmpty() ? "مفيش صور لسه" : (images.size() + " صورة · " + cards + " كارت"));

        for (int i = 0; i < images.size(); i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setBackground(round(0x0DFFFFFF, 0x22FFFFFF, 12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            ImageView thumb = new ImageView(this);
            thumb.setImageBitmap(images.get(i));
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(round(0xFF000000, 0x33D4AF37, 8));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(64), dp(40));
            tlp.leftMargin = dp(8);
            row.addView(thumb, tlp);

            int cardNo = (i / 2) + 1;
            final TextView label = title("كارت " + cardNo + " — " + (isBack.get(i) ? "خلفي" : "أمامي"), 13,
                    isBack.get(i) ? MainActivity.C_SILVER : MainActivity.C_GOLD, true);
            label.setPadding(dp(10), 0, dp(6), 0);
            label.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    isBack.set(index, !isBack.get(index));
                    refreshList();
                }
            });
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button rot = secondary("تدوير");
            rot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    images.set(index, Pdf.rotate(images.get(index), 90));
                    refreshList();
                }
            });
            LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT);
            row.addView(rot, rtlp);

            Button persp = secondary("المنظور");
            persp.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editPerspective(index); }
            });
            row.addView(persp, new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT));

            Button del = secondary("حذف");
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    images.remove(index);
                    isBack.remove(index);
                    refreshList();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(6);
            row.addView(del, dlp);

            list.addView(row);
        }
    }

    private void editPerspective(final int index) {
        final Bitmap src = images.get(index);
        final QuadEditorView view = new QuadEditorView(this);
        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(0xFF07070A);
        holder.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        view.setImage(src);

        final AlertDialog d = new AlertDialog.Builder(this).setView(holder).create();
        d.getWindow().setBackgroundDrawable(round(0xFF07070A, 0, 0));
        d.show();
        try {
            d.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        } catch (Throwable ignored) { }

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(10), dp(10), dp(10), dp(10));
        bar.setBackgroundColor(0xCC000000);
        Button ok = primary("تم");
        Button reset = secondary("إعادة");
        Button cancel = secondary("إلغاء");
        bar.addView(ok, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(reset, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        holder.addView(bar, blp);

        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int h = 640;
                int w = IdCards.cardPxW(h);
                Bitmap fixed = QuadCrop.crop(src, view.getQuad(), w, h);
                images.set(index, fixed);
                d.dismiss();
                refreshList();
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { view.resetQuad(); }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
    }

    private void askCopies() {
        final EditText et = new EditText(this);
        et.setTextColor(MainActivity.C_SILVER);
        et.setText(String.valueOf(copies));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("عدد النسخ")
                .setView(et)
                .setPositiveButton("تمام", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) {
                        try { copies = Math.max(1, Math.min(99, Integer.parseInt(et.getText().toString().trim()))); }
                        catch (Throwable t) { copies = 1; }
                        copiesValue.setText(String.valueOf(copies));
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        d.show();
        try {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(MainActivity.C_GOLD);
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(MainActivity.C_GOLD);
        } catch (Throwable ignored) { }
    }

    // ---------- البناء والطباعة ----------

    private List<IdCards.Card> buildCards() {
        List<IdCards.Card> cards = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            int k = i / 2;
            while (cards.size() <= k) cards.add(new IdCards.Card());
            IdCards.Card c = cards.get(k);
            if (isBack.get(i)) c.back = images.get(i);
            else c.front = images.get(i);
        }
        return cards;
    }

    private boolean hasBack() {
        for (boolean b : isBack) if (b) return true;
        return false;
    }

    private void buildAndPreview() {
        if (images.isEmpty()) { toast("اختار صور الكروت الأول"); return; }
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بجهّز الورقة…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                byte[] pdf = null;
                String err = null;
                try {
                    pdf = IdCards.build(buildCards(), duplex && hasBack());
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final byte[] fpdf = pdf;
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (ferr != null || fpdf == null) {
                            toast("مقدرتش أجهّز الورقة: " + ferr);
                            return;
                        }
                        showPreview(fpdf);
                    }
                });
            }
        }).start();
    }

    private void showPreview(final byte[] pdf) {
        final int pages = PageRender.pageCount(this, pdf);
        final int[] idx = {0};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(MainActivity.C_CARD);
        box.setPadding(dp(10), dp(10), dp(10), dp(6));

        final ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setBackgroundColor(Color.WHITE);
        box.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));

        final TextView pager = title("", 12, MainActivity.C_GOLD, true);
        pager.setGravity(Gravity.CENTER);
        box.addView(pager);

        final Runnable render = new Runnable() {
            @Override public void run() {
                pager.setText(("صفحة " + (idx[0] + 1) + " من " + Math.max(1, pages))
                        + (idx[0] == 0 ? "  ·  الأمارات" : "  ·  الظهور"));
                final int p = idx[0];
                new Thread(new Runnable() {
                    @Override public void run() {
                        final Bitmap b = PageRender.render(IdCardsActivity.this, pdf, p, 900);
                        runOnUiThread(new Runnable() {
                            @Override public void run() { if (b != null) iv.setImageBitmap(b); }
                        });
                    }
                }).start();
            }
        };

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = secondary("السابق");
        Button next = secondary("التالي");
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (idx[0] > 0) { idx[0]--; render.run(); } }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (idx[0] < pages - 1) { idx[0]++; render.run(); } }
        });
        nav.addView(prev, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(next, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(nav);

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("معاينة الورقة")
                .setView(box)
                .setPositiveButton("اطبع", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) { send(pdf); }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        d.show();
        try {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(MainActivity.C_GOLD);
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(MainActivity.C_GOLD);
        } catch (Throwable ignored) { }
        render.run();
    }

    private void send(final byte[] pdf) {
        String id = PrinterStore.selected(this);
        final Printer p = PrinterStore.find(this, id);
        if (p == null) { toast("اختار طابعة من الشاشة الرئيسية الأول"); return; }

        final PrintOptions o = new PrintOptions();
        o.copies = copies;
        o.color = true;
        o.media = "iso_a4_210x297mm";
        o.sides = (duplex && hasBack()) ? "two-sided-long-edge" : "one-sided";
        o.jobName = "ID cards";

        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("ببعت للطابعة…");
        pd.setCancelable(false);
        pd.show();

        new Thread(new Runnable() {
            @Override public void run() {
                final Diag diag = new Diag();
                final Sender.Result r = Sender.send(p, pdf, o, diag);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        AlertDialog d = new AlertDialog.Builder(IdCardsActivity.this)
                                .setTitle(r.ok ? "تم الإرسال" : "فشل الإرسال")
                                .setMessage((r.ok ? "اتبعت على " + r.route : "مقدرتش أطبع") + "\n\n" + r.message)
                                .setPositiveButton("تمام", null)
                                .create();
                        d.show();
                        try { d.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(MainActivity.C_GOLD); } catch (Throwable ignored) { }
                    }
                });
            }
        }).start();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
