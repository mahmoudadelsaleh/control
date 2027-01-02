package com.mas.ricohprint;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.SparseArray;
import android.text.InputType;
import android.util.TypedValue;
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
import java.util.Arrays;
import java.util.List;

/** الواجهة: فضّي على ذهبي على أسود. */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 1001;

    static final int C_BG = 0xFF07070A;
    static final int C_CARD = 0xFF121216;
    static final int C_GOLD = 0xFFD4AF37;
    static final int C_GOLD_DIM = 0xFF8C6F22;
    static final int C_SILVER = 0xFFEDEDED;
    static final int C_DIM = 0xFF9AA0A6;

    static final int SEL_COLOR = 0, SEL_PAPER = 1, SEL_DUPLEX = 2, SEL_SHEET = 3, SEL_PROTO = 4, SEL_ORIENT = 5, SEL_CLEAN = 6;

    static final String[][] OPTIONS = {
            {"ألوان", "أبيض وأسود"},
            {"A4", "A5", "Letter", "Legal", "B5"},
            {"وجه واحد", "وجهين (قلب طويل)"},
            {"1 (صفحة لكل ورقة)", "2 في الورقة", "4 في الورقة", "6 في الورقة", "9 في الورقة"},
            {"تلقائي", "IPP", "LPR", "9100"},
            {"طولي", "عرضي (لاند سكيب)"},
            {"تنضيف تلقائي (مستند)", "أبيض وأسود حاد", "من غير تنضيف"}
    };

    private final int[] sel = {0, 0, 0, 0, 0, 0, 0};
    private int copies = 1;

    private LinearLayout printerList;
    private TextView selectedLabel;
    private TextView logView;
    private TextView copiesValue;
    private TextView colourValue;
    private final TextView[] values = new TextView[OPTIONS.length];

    private Discovery discovery;
    private final StringBuilder logBuf = new StringBuilder();
    private String selectedId = "";
    private final List<Bitmap> srcImages = new ArrayList<>();
    private int imgRotation = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(C_BG);
        setContentView(buildUi());
        selectedId = PrinterStore.selected(this);
        refreshPrinters();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onDestroy() {
        stopDiscovery();
        super.onDestroy();
    }

    // ---------- أدوات الواجهة ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(int color, int strokeColor, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(C_CARD, 0x40D4AF37, 18));
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView title(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView sectionTitle(String s) {
        TextView t = title(s, 15, C_GOLD, true);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }

    private Button primary(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFF0A0A0A);
        b.setBackground(round(C_GOLD, 0, 14));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setStateListAnimator(null);
        return b;
    }

    private Button secondary(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(C_GOLD);
        b.setBackground(round(0x00000000, C_GOLD_DIM, 14));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setStateListAnimator(null);
        return b;
    }

    private View gap(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    private View hgap(int w) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1));
        return v;
    }

    private void styleDialog(AlertDialog d) {
        try {
            d.getWindow().setBackgroundDrawable(round(C_CARD, C_GOLD_DIM, 18));
        } catch (Throwable ignored) { }
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface dialog) {
                AlertDialog ad = (AlertDialog) dialog;
                int[] ids = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
                for (int id : ids) {
                    Button b = ad.getButton(id);
                    if (b != null) b.setTextColor(C_GOLD);
                }
                TextView t = ad.findViewById(getResources().getIdentifier("alertTitle", "id", "android"));
                if (t != null) t.setTextColor(C_GOLD);
            }
        });
    }

    // ---------- بناء الشاشة ----------

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(C_BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(C_BG);
        root.setPadding(dp(14), dp(18), dp(14), dp(30));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, 0, 0, dp(4));
        TextView app = title("Printer MAS", 26, C_GOLD, true);
        head.addView(app, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tag = title(getString(R.string.app_name).replace("Printer MAS", "").trim(), 12, C_DIM, false);
        head.addView(tag);
        root.addView(head);

        TextView sub = title("طباعة من الموبايل على Ricoh Aficio و MP على الشبكة — بدون تعريف خاص.", 12, C_DIM, false);
        sub.setPadding(0, 0, 0, dp(16));
        root.addView(sub);

        // 1) الطابعة
        LinearLayout pCard = card();
        pCard.addView(sectionTitle("الطابعة"));
        selectedLabel = title("—", 15, C_SILVER, true);
        selectedLabel.setPadding(0, 0, 0, dp(4));
        pCard.addView(selectedLabel);
        TextView hint = title("بتظهر تلقائي على الشبكة، أو اكتب عنوانها بنفسك.", 11, C_DIM, false);
        hint.setPadding(0, 0, 0, dp(10));
        pCard.addView(hint);

        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        Button bFind = primary("بحث في الشبكة");
        bFind.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startDiscovery(); }
        });
        Button bIp = secondary("عنوان IP");
        bIp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addByIp(); }
        });
        pRow.addView(bFind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pRow.addView(hgap(8));
        pRow.addView(bIp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pCard.addView(pRow);

        printerList = new LinearLayout(this);
        printerList.setOrientation(LinearLayout.VERTICAL);
        printerList.setPadding(0, dp(10), 0, 0);
        pCard.addView(printerList);
        root.addView(pCard);

        // 2) الإعدادات
        LinearLayout sCard = card();
        sCard.addView(sectionTitle("إعدادات الطباعة"));

        copiesValue = addChoiceRow(sCard, "عدد النسخ", -1);
        copiesValue.setText("1");
        copiesValue.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askCopies(); }
        });

        colourValue = addChoiceRow(sCard, "اللون", SEL_COLOR);
        addChoiceRow(sCard, "مقاس الورق", SEL_PAPER);
        addChoiceRow(sCard, "الاتجاه", SEL_ORIENT);
        addChoiceRow(sCard, "الوجهين", SEL_DUPLEX);
        addChoiceRow(sCard, "صفحات في الورقة", SEL_SHEET);
        addChoiceRow(sCard, "تنضيف الصور", SEL_CLEAN);
        addChoiceRow(sCard, "البروتوكول", SEL_PROTO);
        root.addView(sCard);

        // 3) اطبع
        LinearLayout prCard = card();
        prCard.addView(sectionTitle("اطبع"));
        Button bFile = primary("اختار ملف واطبع  ·  PDF / صورة / وورد / إكسل");
        bFile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickFile(); }
        });
        prCard.addView(bFile, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(8), 0, 0);
        Button bText = secondary("نص");
        bText.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askText(); }
        });
        Button bTest = secondary("صفحة اختبار");
        bTest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { printTestPage(); }
        });
        Button bInfo = secondary("فحص الطابعة");
        bInfo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inspectPrinter(); }
        });
        row2.addView(bText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row2.addView(hgap(6));
        row2.addView(bTest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        row2.addView(hgap(6));
        row2.addView(bInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        prCard.addView(row2);

        Button bCards = secondary("كروت هوية (١٠ في ورقة A4)");
        bCards.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, IdCardsActivity.class));
            }
        });
        prCard.addView(bCards, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(prCard);

        // 4) السجل
        LinearLayout lCard = card();
        LinearLayout lHead = new LinearLayout(this);
        lHead.setOrientation(LinearLayout.HORIZONTAL);
        lHead.setGravity(Gravity.CENTER_VERTICAL);
        lHead.addView(sectionTitle("السجل"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bCopy = secondary("نسخ");
        bCopy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyLog(); }
        });
        Button bClear = secondary("مسح");
        bClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                logBuf.setLength(0);
                if (logView != null) logView.setText("");
            }
        });
        lHead.addView(bCopy, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));
        lHead.addView(hgap(6));
        lHead.addView(bClear, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));
        lCard.addView(lHead);

        logView = title("", 11, 0xFFCFD3D8, false);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setBackground(round(0xFF0B0B0E, 0x22D4AF37, 12));
        logView.setPadding(dp(10), dp(10), dp(10), dp(10));
        logView.setTextIsSelectable(true);
        lCard.addView(logView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        root.addView(lCard);

        Button about = secondary("عن التطبيق والمطور");
        about.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showAbout(); }
        });
        root.addView(about, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return scroll;
    }

    /** صف اختيار: القيمة على اليمين، والضغط بيفتح قائمة. which = -1 يعني رقم مخصص. */
    private TextView addChoiceRow(LinearLayout card, String label, final int which) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));

        TextView l = title(label, 14, C_SILVER, false);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView value = title("", 14, C_GOLD, true);
        value.setGravity(Gravity.END);
        row.addView(value);

        View line = new View(this);
        line.setBackgroundColor(0x1FD4AF37);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row);
        wrap.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        card.addView(wrap);

        if (which >= 0) {
            values[which] = value;
            value.setText(OPTIONS[which][sel[which]]);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { choose(which); }
            });
        }
        return value;
    }

    private void choose(final int which) {
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(which == SEL_COLOR ? "اللون" : which == SEL_PAPER ? "مقاس الورق"
                        : which == SEL_ORIENT ? "الاتجاه" : which == SEL_DUPLEX ? "الوجهين"
                        : which == SEL_SHEET ? "صفحات في الورقة" : which == SEL_CLEAN ? "تنضيف الصور" : "البروتوكول")
                .setSingleChoiceItems(OPTIONS[which], sel[which], new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int item) {
                        sel[which] = item;
                        if (values[which] != null) values[which].setText(OPTIONS[which][item]);
                        if (which == SEL_PROTO) saveProtocol();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDialog(d);
        d.show();
    }

    private void askCopies() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(copies));
        et.setTextColor(C_SILVER);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("عدد النسخ")
                .setView(et)
                .setPositiveButton("تمام", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) {
                        try { copies = Math.max(1, Math.min(999, Integer.parseInt(et.getText().toString().trim()))); }
                        catch (Throwable t) { copies = 1; }
                        copiesValue.setText(String.valueOf(copies));
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDialog(d);
        d.show();
    }

    // ---------- الطابعات ----------

    private Printer currentPrinter() {
        if (selectedId == null || selectedId.isEmpty()) return null;
        return PrinterStore.find(this, selectedId);
    }

    private void refreshPrinters() {
        List<Printer> list = PrinterStore.load(this);
        printerList.removeAllViews();
        if (list.isEmpty()) {
            TextView t = title("مفيش طابعة لسه. اضغط «بحث في الشبكة».", 12, C_DIM, false);
            t.setPadding(0, dp(4), 0, dp(4));
            printerList.addView(t);
        }
        for (final Printer p : list) {
            final boolean selected = p.id.equals(selectedId);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(11), dp(12), dp(11));
            row.setBackground(round(selected ? 0x1FD4AF37 : 0x0DFFFFFF, selected ? C_GOLD : 0x22FFFFFF, 12));

            TextView dot = title(selected ? "●" : "○", 12, C_GOLD, true);
            dot.setPadding(0, 0, dp(8), 0);
            row.addView(dot);
            TextView name = title(p.label(), 13, selected ? C_GOLD : C_SILVER, selected);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            row.setLayoutParams(lp);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedId = p.id;
                    PrinterStore.select(MainActivity.this, p.id);
                    refreshPrinters();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    AlertDialog d = new AlertDialog.Builder(MainActivity.this)
                            .setTitle("مسح الطابعة")
                            .setMessage("أمسح " + p.label() + " من القائمة؟")
                            .setPositiveButton("امسح", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface dd, int w) {
                                    PrinterStore.remove(MainActivity.this, p.id);
                                    if (p.id.equals(selectedId)) selectedId = "";
                                    refreshPrinters();
                                }
                            })
                            .setNegativeButton("إلغاء", null)
                            .create();
                    styleDialog(d);
                    d.show();
                    return true;
                }
            });
            printerList.addView(row);
        }

        Printer cur = currentPrinter();
        if (cur == null && !list.isEmpty()) {
            cur = list.get(0);
            selectedId = cur.id;
            PrinterStore.select(this, cur.id);
            refreshPrinters();
            return;
        }
        if (cur == null) {
            selectedLabel.setText("مفيش طابعة مختارة");
            colourValue.setText("ألوان");
        } else {
            selectedLabel.setText(cur.label()
                    + (cur.mono ? "\nماكينة أبيض وأسود — لو اخترت ألوان هتطبع أبيض وأسود" : ""));
            int pos = "ipp".equals(cur.protocol) ? 1 : "lpr".equals(cur.protocol) ? 2 : "raw".equals(cur.protocol) ? 3 : 0;
            if (sel[SEL_PROTO] != pos) {
                sel[SEL_PROTO] = pos;
                if (values[SEL_PROTO] != null) values[SEL_PROTO].setText(OPTIONS[SEL_PROTO][pos]);
            }
            colourValue.setTextColor(C_GOLD);
            colourValue.setText(OPTIONS[SEL_COLOR][sel[SEL_COLOR]]);
        }
    }

    private void saveProtocol() {
        Printer p = currentPrinter();
        if (p == null) return;
        int pos = sel[SEL_PROTO];
        String v = pos == 1 ? "ipp" : pos == 2 ? "lpr" : pos == 3 ? "raw" : "auto";
        if (v.equals(p.protocol)) return;
        p.protocol = v;
        PrinterStore.upsert(this, p);
    }

    private void addByIp() {
        final EditText et = new EditText(this);
        et.setHint("192.168.1.50");
        et.setTextColor(C_SILVER);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("عنوان الطابعة")
                .setMessage("اكتب IP الطابعة على الشبكة.")
                .setView(et)
                .setPositiveButton("إضافة", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) {
                        String ip = et.getText().toString().trim();
                        if (ip.isEmpty()) return;
                        Printer p = new Printer("طابعة " + ip, ip);
                        PrinterStore.upsert(MainActivity.this, p);
                        selectedId = p.id;
                        PrinterStore.select(MainActivity.this, p.id);
                        refreshPrinters();
                        appendLog("اتضافت طابعة يدوي: " + ip);
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDialog(d);
        d.show();
    }

    private void startDiscovery() {
        stopDiscovery();
        appendLog("— بدء البحث —");
        discovery = new Discovery(this);
        discovery.start(new Discovery.Listener() {
            @Override public void onFound(final Printer p) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        PrinterStore.upsert(MainActivity.this, p);
                        if (selectedId == null || selectedId.isEmpty()) {
                            selectedId = p.id;
                            PrinterStore.select(MainActivity.this, p.id);
                        }
                        refreshPrinters();
                    }
                });
            }
            @Override public void onStatus(final String msg) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { appendLog(msg); }
                });
            }
            @Override public void onDone() {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        appendLog("— خلص البحث —");
                        refreshPrinters();
                    }
                });
            }
        });
    }

    private void stopDiscovery() {
        if (discovery != null) {
            try { discovery.stop(); } catch (Throwable ignored) { }
            discovery = null;
        }
    }

    // ---------- تجهيز المستند ----------

    private PrintOptions options() {
        PrintOptions o = new PrintOptions();
        o.copies = copies;
        o.color = sel[SEL_COLOR] == 0;
        String[] media = {"iso_a4_210x297mm", "iso_a5_148x210mm", "na_letter_8.5x11in", "na_legal_8.5x14in", "iso_b5_176x250mm"};
        o.media = media[Math.max(0, Math.min(sel[SEL_PAPER], media.length - 1))];
        o.sides = sel[SEL_DUPLEX] == 0 ? "one-sided" : "two-sided-long-edge";
        o.landscape = sel[SEL_ORIENT] == 1;
        return o;
    }

    private int perSheet() {
        int[] vals = {1, 2, 4, 6, 9};
        return vals[Math.max(0, Math.min(sel[SEL_SHEET], vals.length - 1))];
    }

    private String summary() {
        Printer p = currentPrinter();
        String paper = OPTIONS[SEL_PAPER][sel[SEL_PAPER]];
        String colour = (p != null && p.mono) ? "أبيض وأسود" : OPTIONS[SEL_COLOR][sel[SEL_COLOR]];
        return copies + " نسخة · " + colour + " · " + paper + " · " + OPTIONS[SEL_ORIENT][sel[SEL_ORIENT]]
                + " · " + (sel[SEL_DUPLEX] == 0 ? "وجه واحد" : "وجهين")
                + " · " + perSheet() + " في الورقة";
    }

    private int cleanMode() {
        return sel[SEL_CLEAN] == 0 ? ImageClean.GRAY : sel[SEL_CLEAN] == 1 ? ImageClean.BW : ImageClean.OFF;
    }

    private byte[] buildBase(List<Uri> uris) throws Exception {
        boolean land = sel[SEL_ORIENT] == 1;
        srcImages.clear();
        int clean = cleanMode();
        if (uris.size() > 1) {
            List<Bitmap> bmps = new ArrayList<>();
            for (Uri u : uris) {
                byte[] raw = readUri(u);
                if (raw == null) continue;
                String kind = detect(raw);
                if (!"image".equals(kind)) throw new Exception("لو اخترت أكتر من ملف، خليهم صور. " + fileName(u) + " نوعه " + kind);
                Bitmap b = Pdf.decode(raw, 2400);
                if (b == null) continue;
                Bitmap cleaned = ImageClean.clean(b, clean);
                bmps.add(cleaned);
                if (cleaned != b) b.recycle();
            }
            if (bmps.isEmpty()) throw new Exception("مفيش صور مقروءة");
            srcImages.addAll(bmps);
            return Pdf.fromBitmaps(bmps, land);
        }
        Uri u = uris.get(0);
        byte[] raw = readUri(u);
        if (raw == null || raw.length == 0) throw new Exception("الملف فاضي أو مش مقروء");
        String kind = detect(raw);
        appendLog("نوع الملف: " + kind + " (" + raw.length + " بايت)");
        if ("pdf".equals(kind)) return raw;
        if ("docx".equals(kind)) return Office.docxToPdf(raw);
        if ("xlsx".equals(kind)) return Office.xlsxToPdf(raw);
        if ("image".equals(kind)) {
            Bitmap b = Pdf.decode(raw, 2600);
            if (b == null) throw new Exception("الصورة مش مقروءة");
            Bitmap cleaned = ImageClean.clean(b, clean);
            appendLog(clean == ImageClean.OFF ? "تنضيف الصور: متوقف" : "تنضيف الصور: اتعمل");
            srcImages.add(cleaned);
            byte[] out = Pdf.fromImage(cleaned, land);
            if (cleaned != b) b.recycle();
            return out;
        }
        throw new Exception("النوع ده مش مدعوم. اطبعه من تطبيق أوفيس واختار «" + getString(R.string.app_name) + "» في قائمة الطباعة.");
    }

    private void prepare(final List<Uri> uris, final String name) {
        imgRotation = 0;
        srcImages.clear();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بجهّز الملف…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                byte[] base = null;
                String err = null;
                try {
                    base = buildBase(uris);
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final byte[] fbase = base;
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (ferr != null || fbase == null) {
                            showMessage("مقدرتش أجهّز الملف", ferr == null ? "خطأ غير معروف" : ferr);
                            return;
                        }
                        showPagePicker(fbase, name);
                    }
                });
            }
        }).start();
    }

    // ---------- اختيار الصفحات ----------

    private void showPagePicker(final byte[] pdf, final String name) {
        final int n = PageRender.pageCount(this, pdf);
        if (n <= 1) { nextStage(pdf, name, null); return; }

        final boolean[] keep = new boolean[n];
        Arrays.fill(keep, true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(6), dp(10), dp(4));
        box.setBackgroundColor(C_CARD);

        TextView hint = title("اضغط على أي صفحة عشان تحجبها أو ترجعها. المحدد هو اللي هيتطبع.", 11, C_DIM, false);
        hint.setPadding(0, 0, 0, dp(8));
        box.addView(hint);

        final LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        final List<FrameLayout> cells = new ArrayList<>();
        final List<ImageView> thumbs = new ArrayList<>();
        final List<TextView> marks = new ArrayList<>();

        int perRow = 3;
        LinearLayout row = null;
        for (int i = 0; i < n; i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, 0, 0, dp(8));
                grid.addView(row);
            }
            FrameLayout cell = new FrameLayout(this);
            cell.setBackground(round(0xFF0B0B0E, 0x33D4AF37, 10));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(150), 1f);
            clp.setMargins(dp(3), 0, dp(3), 0);
            cell.setLayoutParams(clp);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cell.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView badge = title(String.valueOf(i + 1), 11, C_GOLD, true);
            badge.setBackground(round(0xCC000000, 0, 8));
            badge.setPadding(dp(6), dp(2), dp(6), dp(2));
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            blp.setMargins(dp(4), dp(4), 0, 0);
            cell.addView(badge, blp);

            final TextView mark = title("", 12, 0xFFFF6B6B, true);
            mark.setGravity(Gravity.CENTER);
            cell.addView(mark, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final int index = i;
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    keep[index] = !keep[index];
                    applyKeep(cells.get(index), marks.get(index), thumbs.get(index), keep[index]);
                }
            });

            cells.add(cell);
            thumbs.add(iv);
            marks.add(mark);
            row.addView(cell);
        }

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setPadding(0, dp(4), 0, dp(4));
        Button all = secondary("الكل");
        Button none = secondary("لا شيء");
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (int i = 0; i < n; i++) {
                    keep[i] = true;
                    applyKeep(cells.get(i), marks.get(i), thumbs.get(i), true);
                }
            }
        });
        none.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (int i = 0; i < n; i++) {
                    keep[i] = false;
                    applyKeep(cells.get(i), marks.get(i), thumbs.get(i), false);
                }
            }
        });
        tools.addView(all, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(hgap(8));
        tools.addView(none, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(tools);

        ScrollView sc = new ScrollView(this);
        sc.addView(grid);
        box.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("اختار الصفحات (" + n + ")")
                .setView(box)
                .setPositiveButton("كمّل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) {
                        boolean any = false;
                        for (boolean b : keep) if (b) { any = true; break; }
                        if (!any) { toast("مفيش صفحة مختارة"); return; }
                        nextStage(pdf, name, keep);
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDialog(d);
        d.show();

        final int width = 240;
        new Thread(new Runnable() {
            @Override public void run() {
                for (int i = 0; i < n; i++) {
                    final Bitmap b = PageRender.render(MainActivity.this, pdf, i, width);
                    final int idx = i;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (b != null) thumbs.get(idx).setImageBitmap(b);
                        }
                    });
                }
            }
        }).start();
    }

    private void applyKeep(FrameLayout cell, TextView mark, ImageView iv, boolean kept) {
        mark.setText(kept ? "" : "محجوبة");
        mark.setBackgroundColor(kept ? 0x00000000 : 0xB3000000);
        iv.setAlpha(kept ? 1f : 0.35f);
        cell.setBackground(round(0xFF0B0B0E, kept ? 0x33D4AF37 : 0x33FF6B6B, 10));
    }

    private void nextStage(final byte[] pdf, final String name, final boolean[] keep) {
        final int per = perSheet();
        final boolean land = sel[SEL_ORIENT] == 1;
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بجهّز المعاينة…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                byte[] out = pdf;
                String err = null;
                try {
                    if (keep != null) out = PdfTools.subset(MainActivity.this, pdf, keep);
                    if (per > 1) out = Impose.apply(MainActivity.this, out, per, land);
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final byte[] fout = out;
                final String ferr = err;
                final int pages = ferr == null ? PageRender.pageCount(MainActivity.this, out) : 0;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (ferr != null) {
                            appendLog("تحذير: " + ferr);
                            showPreview(pdf, name, PageRender.pageCount(MainActivity.this, pdf));
                        } else {
                            showPreview(fout, name, pages);
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- المعاينة ----------

    private void showPreview(final byte[] pdf, final String name, final int pages) {
        final PageLayout layout = new PageLayout();
        final int[] idx = {0};
        final SparseArray<Bitmap> cache = new SparseArray<>();
        final byte[][] cur = {pdf};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // المعاينة فوق
        final PreviewView pv = new PreviewView(this, layout);
        root.addView(pv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final TextView pager = title("", 12, C_GOLD, true);
        pager.setGravity(Gravity.CENTER);
        pager.setPadding(0, dp(4), 0, dp(2));
        root.addView(pager);

        TextView tip = title("اسحب المحتوى بإصبعك، وكبّره بإصبعين.", 10, C_DIM, false);
        tip.setGravity(Gravity.CENTER);
        root.addView(tip);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(10), dp(6), dp(10), dp(10));
        root.addView(controls);

        final Runnable renderPage = new Runnable() {
            @Override public void run() {
                pager.setText("صفحة " + (idx[0] + 1) + " من " + Math.max(1, pages));
                Bitmap b = cache.get(idx[0]);
                if (b != null) { pv.setPage(b); return; }
                final int page = idx[0];
                new Thread(new Runnable() {
                    @Override public void run() {
                        final Bitmap nb = PageRender.render(MainActivity.this, cur[0], page, 1100);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (nb != null) {
                                    cache.put(page, nb);
                                    if (idx[0] == page) pv.setPage(nb);
                                }
                            }
                        });
                    }
                }).start();
            }
        };

        Button bFill = secondary("ملء الصفحة");
        Button bFit = secondary("احتواء");
        Button bIn = secondary("تكبير +");
        Button bOut = secondary("تصغير −");
        Button bRight = secondary("يمين");
        Button bLeft = secondary("يسار");
        Button bUp = secondary("فوق");
        Button bDown = secondary("تحت");
        Button bRot = secondary("تدوير 90°");
        Button bPage = secondary("حدود الصفحة");
        Button bDoc = secondary("حدود المستند");
        Button bReset = secondary("رجّع");
        Button bPrev = secondary("السابق");
        Button bNext = secondary("التالي");

        final Runnable refreshButtons = new Runnable() {
            @Override public void run() {
                bFill.setText(layout.fill ? "ملء ✓" : "ملء الصفحة");
                bPage.setText(layout.pageBorder ? "حدود الصفحة ✓" : "حدود الصفحة");
                bDoc.setText(layout.docBorder ? "حدود المستند ✓" : "حدود المستند");
                pv.invalidate();
            }
        };

        bFill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.fill = true; refreshButtons.run(); }
        });
        bFit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.fill = false; layout.zoom = 1f; refreshButtons.run(); }
        });
        bIn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.zoom = Math.min(4f, layout.zoom * 1.12f); refreshButtons.run(); }
        });
        bOut.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.zoom = Math.max(0.2f, layout.zoom / 1.12f); refreshButtons.run(); }
        });
        bRight.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.dx = Math.min(1f, layout.dx + 0.05f); refreshButtons.run(); }
        });
        bLeft.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.dx = Math.max(-1f, layout.dx - 0.05f); refreshButtons.run(); }
        });
        bUp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.dy = Math.max(-1f, layout.dy - 0.05f); refreshButtons.run(); }
        });
        bDown.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.dy = Math.min(1f, layout.dy + 0.05f); refreshButtons.run(); }
        });
        bRot.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (srcImages.isEmpty()) {
                    layout.rotation = (layout.rotation + 90) % 360;
                    refreshButtons.run();
                    return;
                }
                imgRotation = (imgRotation + 90) % 360;
                final ProgressDialog pd2 = new ProgressDialog(MainActivity.this);
                pd2.setMessage("بدوّر الصورة…");
                pd2.setCancelable(false);
                pd2.show();
                new Thread(new Runnable() {
                    @Override public void run() {
                        final List<Bitmap> rotated = new ArrayList<>();
                        for (Bitmap b : srcImages) rotated.add(Pdf.rotate(b, imgRotation));
                        try {
                            final byte[] nb = Pdf.fromBitmaps(rotated, sel[SEL_ORIENT] == 1);
                            final int pages2 = PageRender.pageCount(MainActivity.this, nb);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    try { pd2.dismiss(); } catch (Throwable ignored) { }
                                    cur[0] = nb;
                                    cache.clear();
                                    idx[0] = Math.max(0, Math.min(idx[0], Math.max(0, pages2 - 1)));
                                    renderPage.run();
                                }
                            });
                        } catch (Throwable t) {
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    try { pd2.dismiss(); } catch (Throwable ignored) { }
                                    toast("مقدرتش أدوّر: " + t.getMessage());
                                }
                            });
                        }
                    }
                }).start();
            }
        });
        bPage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.pageBorder = !layout.pageBorder; refreshButtons.run(); }
        });
        bDoc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.docBorder = !layout.docBorder; refreshButtons.run(); }
        });
        bReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { layout.reset(); layout.pageBorder = false; layout.docBorder = false; refreshButtons.run(); }
        });
        bPrev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (idx[0] > 0) { idx[0]--; renderPage.run(); } }
        });
        bNext.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (idx[0] < pages - 1) { idx[0]++; renderPage.run(); } }
        });

        controls.addView(row4(bFill, bFit, bIn, bOut));
        controls.addView(row4(bRight, bLeft, bUp, bDown));
        controls.addView(row4(bRot, bPage, bDoc, bReset));
        controls.addView(row4(bPrev, bNext, null, null));

        Button print = primary("اطبع");
        Button cancel = secondary("إلغاء");
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, dp(6), 0, 0);
        bottom.addView(print, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        bottom.addView(hgap(8));
        bottom.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        controls.addView(bottom);

        final AlertDialog d = new AlertDialog.Builder(this).setView(root).create();
        d.getWindow().setBackgroundDrawable(round(C_BG, 0, 0));
        print.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                printWithLayout(cur[0], name, layout);
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });

        pv.setOnChange(new PreviewView.OnChange() {
            @Override public void changed() { }
        });

        d.show();
        try {
            d.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        } catch (Throwable ignored) { }
        refreshButtons.run();
        renderPage.run();
    }

    private LinearLayout row4(Button a, Button b, Button c, Button d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        Button[] all = {a, b, c, d};
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null) continue;
            if (row.getChildCount() > 0) row.addView(hgap(6));
            row.addView(all[i], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private void printWithLayout(final byte[] pdf, final String name, final PageLayout layout) {
        final Printer p = currentPrinter();
        if (p == null) { toast("اختار طابعة الأول"); return; }
        final PrintOptions o = options();
        o.jobName = name == null ? "Android print" : name;
        final boolean land = sel[SEL_ORIENT] == 1;

        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بجهّز الصفحات وبيبعت…");
        pd.setCancelable(false);
        pd.show();

        new Thread(new Runnable() {
            @Override public void run() {
                final Diag diag = new Diag();
                String err = null;
                Sender.Result r = null;
                try {
                    byte[] finalPdf = LayoutPdf.build(MainActivity.this, pdf, layout, land);
                    diag.add("تخطيط", "تكبير " + String.format("%.2f", layout.zoom)
                            + " · إزاحة " + String.format("%.2f", layout.dx) + "/" + String.format("%.2f", layout.dy)
                            + " · تدوير " + layout.rotation + " · " + (layout.fill ? "ملء" : "احتواء"));
                    r = Sender.send(p, finalPdf, o, diag);
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final Sender.Result fr = r;
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        appendLog(diag.text());
                        if (ferr != null) {
                            showMessage("مقدرتش أجهّز الطباعة", ferr);
                        } else if (fr != null) {
                            showResult(fr, diag.text());
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- الطباعة ----------

    private void doPrint(final byte[] pdf, final String name) {
        final Printer p = currentPrinter();
        if (p == null) { toast("اختار طابعة الأول"); return; }
        final PrintOptions o = options();
        o.jobName = name == null ? "Android print" : name;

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
                        appendLog(diag.text());
                        showResult(r, diag.text());
                    }
                });
            }
        }).start();
    }

    private void showResult(Sender.Result r, final String details) {
        String head = r.ok ? "اتبعت على " + (r.route == null ? "" : r.route) : "مقدرتش أطبع";
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(r.ok ? "تم الإرسال" : "فشل الإرسال")
                .setMessage(head + "\n\n" + r.message)
                .setPositiveButton("تمام", null)
                .setNeutralButton("نسخ التفاصيل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) { copyToClipboard(details); }
                })
                .create();
        styleDialog(d);
        d.show();
    }

    private void printTestPage() {
        srcImages.clear();
        imgRotation = 0;
        Printer p = currentPrinter();
        try {
            byte[] pdf = Pdf.testPage(p == null ? "—" : p.label(), getString(R.string.app_name), sel[SEL_ORIENT] == 1);
            showPagePicker(pdf, "صفحة اختبار");
        } catch (Throwable t) {
            toast("مقدرتش أعمل الصفحة: " + t.getMessage());
        }
    }

    private void inspectPrinter() {
        final Printer p = currentPrinter();
        if (p == null) { toast("اختار طابعة الأول"); return; }
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بفحص " + p.host + "…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                final Diag d = new Diag();
                d.add("الطابعة: " + p.label());
                boolean mono = false;
                Ipp.Resp r = Ipp.probe(p.host, p.ippPort, p.ippPath, 5000);
                if (r != null && r.ok()) {
                    d.add("IPP", r.path + " ← " + r.summary());
                    String model = r.first("printer-make-and-model");
                    if (model != null) d.add("الموديل", model);
                    String state = r.first("printer-state");
                    if (state != null) d.add("الحالة", state);
                    String fmt = Sender.pickFormat(r, d);
                    d.add("هستخدم الصيغة", fmt == null ? "مفيش PDF — لازم تفعّل PDF Direct Print" : fmt);
                    List<String> colors = r.all("print-color-mode-supported");
                    if (!colors.isEmpty()) {
                        d.add("الألوان المدعومة", Sender.join(colors));
                        mono = colors.size() == 1 && colors.get(0).toLowerCase().contains("mono");
                    }
                    List<String> sides = r.all("sides-supported");
                    d.add("الوجهين", sides.isEmpty() ? "مش معلن" : Sender.join(sides));
                    List<String> media = r.all("media-supported");
                    d.add("المقاسات", media.isEmpty() ? "مش معلنة" : Sender.join(media));
                    String reasons = r.first("printer-state-reasons");
                    if (reasons != null) d.add("ملاحظات", reasons);
                } else {
                    d.add("IPP", r == null ? "مفيش رد" : (r.summary() + (r.error.isEmpty() ? "" : " — " + r.error)));
                }
                d.add("631 IPP", portOpen(p.host, p.ippPort) ? "البورت مفتوح" : "البورت مقفول");
                d.add("9100 خام", portOpen(p.host, p.rawPort) ? "البورت مفتوح" : "البورت مقفول");
                d.add("515 LPR", portOpen(p.host, p.lprPort) ? "البورت مفتوح" : "البورت مقفول");

                if (mono && !p.mono) {
                    p.mono = true;
                    PrinterStore.upsert(MainActivity.this, p);
                    d.add("ملاحظة", "الماكينة أبيض وأسود — خليت خيار اللون مقيّد");
                }

                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        appendLog(d.text());
                        refreshPrinters();
                        AlertDialog dd = new AlertDialog.Builder(MainActivity.this)
                                .setTitle("فحص الطابعة")
                                .setMessage(d.text())
                                .setPositiveButton("تمام", null)
                                .setNeutralButton("نسخ", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface dialog, int w) { copyToClipboard(d.text()); }
                                })
                                .create();
                        styleDialog(dd);
                        dd.show();
                    }
                });
            }
        }).start();
    }

    private boolean portOpen(String host, int port) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress(host, port), 1500);
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf", "image/*",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_FILE);
        } catch (Throwable t) {
            toast("مش لاقي مدير الملفات: " + t.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE || resultCode != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData cd = data.getClipData();
            for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        prepare(uris, uris.size() == 1 ? fileName(uris.get(0)) : (uris.size() + " ملفات"));
    }

    private String detect(byte[] raw) {
        if (raw.length > 4 && raw[0] == '%' && raw[1] == 'P' && raw[2] == 'D' && raw[3] == 'F') return "pdf";
        if (raw.length > 4 && raw[0] == 'P' && raw[1] == 'K') {
            try { if (Office.isDocx(raw)) return "docx"; } catch (Throwable ignored) { }
            try { if (Office.isXlsx(raw)) return "xlsx"; } catch (Throwable ignored) { }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try { BitmapFactory.decodeByteArray(raw, 0, raw.length, o); } catch (Throwable ignored) { }
        if (o.outWidth > 0) return "image";
        return "غير معروف";
    }

    private void askText() {
        final EditText et = new EditText(this);
        et.setMinLines(5);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setTextColor(C_SILVER);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("نص للطباعة")
                .setView(et)
                .setPositiveButton("كمّل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) {
                        try {
                            srcImages.clear();
                            imgRotation = 0;
                            byte[] pdf = Pdf.fromText(et.getText().toString(), null, sel[SEL_ORIENT] == 1);
                            showPagePicker(pdf, "نص");
                        } catch (Throwable t) {
                            toast("مقدرتش أجهّز النص: " + t.getMessage());
                        }
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        styleDialog(d);
        d.show();
    }

    // ---------- عن التطبيق ----------

    private void showAbout() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(8));
        box.setBackgroundColor(C_CARD);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout avatar = new FrameLayout(this);
        avatar.setBackground(round(0x1FD4AF37, C_GOLD, 30));
        int size = dp(56);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(size, size);
        alp.leftMargin = dp(12);

        ImageView photo = new ImageView(this);
        photo.setImageResource(R.drawable.dev_photo);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        avatar.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(avatar, alp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        TextView name = title("محمود عادل", 17, C_GOLD, true);
        TextView role = title("مطوّر التطبيق", 12, C_SILVER, false);
        role.setPadding(0, dp(2), 0, 0);
        texts.addView(name);
        texts.addView(role);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        box.addView(row);

        View line = new View(this);
        line.setBackgroundColor(0x33D4AF37);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        llp.topMargin = dp(14);
        llp.bottomMargin = dp(12);
        box.addView(line, llp);

        TextView info = title(getString(R.string.app_name) + "\nطباعة على طابعات ريكو من الموبايل — IPP و LPR و 9100، بدون تعريف خاص.",
                12, C_DIM, false);
        box.addView(info);

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("عن التطبيق")
                .setView(box)
                .setPositiveButton("تمام", null)
                .create();
        styleDialog(d);
        d.show();
    }

    private void showMessage(String title, String body) {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton("تمام", null)
                .setNeutralButton("نسخ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int w) { copyToClipboard(body); }
                })
                .create();
        styleDialog(d);
        d.show();
    }

    // ---------- استقبال المشاركات ----------

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) {
                List<Uri> one = new ArrayList<>();
                one.add(stream);
                prepare(one, fileName(stream));
                return;
            }
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (text != null && text.length() > 0) {
                try {
                    byte[] pdf = Pdf.fromText(text.toString(), null, sel[SEL_ORIENT] == 1);
                    showPagePicker(pdf, "مشاركة نص");
                } catch (Throwable t) {
                    toast("مقدرتش أجهّز النص: " + t.getMessage());
                }
            }
        } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            List<Uri> one = new ArrayList<>();
            one.add(intent.getData());
            prepare(one, fileName(intent.getData()));
        }
    }

    // ---------- أدوات ----------

    private byte[] readUri(Uri uri) {
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) return null;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    private String fileName(Uri uri) {
        String s = uri.getLastPathSegment();
        if (s == null) return "ملف";
        int i = s.lastIndexOf('/');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    private void appendLog(String s) {
        if (s == null || s.isEmpty()) return;
        logBuf.append(s);
        if (!s.endsWith("\n")) logBuf.append('\n');
        if (logBuf.length() > 20000) logBuf.delete(0, logBuf.length() - 20000);
        if (logView != null) logView.setText(logBuf.toString());
    }

    private void copyLog() {
        copyToClipboard(logBuf.length() == 0 ? "السجل فاضي" : logBuf.toString());
    }

    private void copyToClipboard(String s) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ricoh print", s));
                toast("اتنسخ");
            }
        } catch (Throwable t) {
            toast("مقدرتش أنسخ");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
