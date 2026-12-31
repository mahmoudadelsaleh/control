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
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** الشاشة الرئيسية: الطابعات، الاكتشاف، الإعدادات، المعاينة، والطباعة. */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 1001;

    private LinearLayout printerList;
    private TextView selectedText;
    private TextView logView;
    private Spinner spColor, spPaper, spDuplex, spProto, spPerSheet;
    private EditText etCopies;

    private Discovery discovery;
    private final StringBuilder logBuf = new StringBuilder();
    private String selectedId = "";
    private byte[] pendingPdf;
    private String pendingName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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

    // ---------- الواجهة ----------

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F7F8FA"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(14);
        root.setPadding(pad, pad, pad, dp(28));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("ريكو طباعة");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#0B3D91"));
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("طباعة على طابعات Ricoh Aficio و MP على الشبكة المحلية — بدون تعريف خاص.");
        sub.setTextSize(13);
        sub.setTextColor(Color.parseColor("#555555"));
        sub.setPadding(0, dp(2), 0, dp(10));
        root.addView(sub);

        root.addView(section("1) الطابعة"));

        printerList = new LinearLayout(this);
        printerList.setOrientation(LinearLayout.VERTICAL);
        root.addView(printerList);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(6), 0, dp(4));
        Button bFind = button("بحث تلقائي في الشبكة");
        bFind.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startDiscovery(); }
        });
        Button bIp = button("إضافة بعنوان IP");
        bIp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addByIp(); }
        });
        row1.addView(bFind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row1.addView(space(8));
        row1.addView(bIp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row1);

        selectedText = new TextView(this);
        selectedText.setTextSize(13);
        selectedText.setPadding(0, dp(6), 0, dp(2));
        root.addView(selectedText);

        root.addView(section("2) إعدادات الطباعة"));

        etCopies = new EditText(this);
        etCopies.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCopies.setText("1");
        addRow(root, "عدد النسخ", etCopies);

        spColor = spinner(new String[]{"ألوان", "أبيض وأسود"});
        addRow(root, "اللون", spColor);

        spPaper = spinner(new String[]{"A4", "A5", "Letter", "Legal", "B5"});
        addRow(root, "مقاس الورق", spPaper);

        spDuplex = spinner(new String[]{"وجه واحد", "وجهين (قلب طويل)"});
        addRow(root, "الوجهين", spDuplex);

        spPerSheet = spinner(new String[]{"1 (صفحة لكل ورقة)", "2 في الورقة", "4 في الورقة", "6 في الورقة", "9 في الورقة"});
        addRow(root, "صفحات في الورقة", spPerSheet);

        spProto = spinner(new String[]{"تلقائي", "IPP", "LPR", "9100"});
        spProto.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { saveProtocol(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        addRow(root, "البروتوكول", spProto);

        root.addView(section("3) اطبع"));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button bFile = button("ملف: PDF / صورة / وورد / إكسل");
        bFile.setTextSize(11);
        bFile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickFile(); }
        });
        Button bText = button("نص");
        bText.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askText(); }
        });
        row2.addView(bFile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        row2.addView(space(8));
        row2.addView(bText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row2);

        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        row3.setPadding(0, dp(6), 0, 0);
        Button bTest = button("صفحة اختبار");
        bTest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { printTestPage(); }
        });
        Button bInfo = button("فحص الطابعة");
        bInfo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inspectPrinter(); }
        });
        row3.addView(bTest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row3.addView(space(8));
        row3.addView(bInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row3);

        root.addView(section("السجل"));

        LinearLayout logHead = new LinearLayout(this);
        logHead.setOrientation(LinearLayout.HORIZONTAL);
        Button bCopy = button("نسخ السجل");
        bCopy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyLog(); }
        });
        Button bClear = button("مسح");
        bClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                logBuf.setLength(0);
                if (logView != null) logView.setText("");
            }
        });
        logHead.addView(bCopy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        logHead.addView(space(8));
        logHead.addView(bClear, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(logHead);

        logView = new TextView(this);
        logView.setTextSize(11);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextColor(Color.parseColor("#222222"));
        logView.setBackgroundColor(Color.parseColor("#FFFFFF"));
        logView.setPadding(dp(8), dp(8), dp(8), dp(8));
        logView.setTextIsSelectable(true);
        logView.setText("");
        root.addView(logView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));

        return scroll;
    }

    private TextView section(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#0B3D91"));
        t.setPadding(0, dp(14), 0, dp(6));
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(13);
        return b;
    }

    private View space(int px) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(px, 1));
        return v;
    }

    private Spinner spinner(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        return s;
    }

    private void addRow(LinearLayout root, String label, View field) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setWidth(dp(110));
        row.addView(t);
        row.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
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
            TextView t = new TextView(this);
            t.setText("مفيش طابعات محفوظة. اضغط «بحث تلقائي في الشبكة» أو «إضافة بعنوان IP».");
            t.setTextSize(12);
            t.setTextColor(Color.parseColor("#777777"));
            t.setPadding(0, dp(4), 0, dp(4));
            printerList.addView(t);
        }
        for (final Printer p : list) {
            final boolean sel = p.id.equals(selectedId);
            TextView row = new TextView(this);
            row.setText((sel ? "● " : "○ ") + p.label());
            row.setTextSize(14);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setBackgroundColor(sel ? Color.parseColor("#DCE7FB") : Color.WHITE);
            row.setTextColor(sel ? Color.parseColor("#0B3D91") : Color.parseColor("#222222"));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedId = p.id;
                    PrinterStore.select(MainActivity.this, p.id);
                    refreshPrinters();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("مسح الطابعة")
                            .setMessage("أمسح " + p.label() + " من القائمة؟")
                            .setPositiveButton("امسح", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    PrinterStore.remove(MainActivity.this, p.id);
                                    if (p.id.equals(selectedId)) selectedId = "";
                                    refreshPrinters();
                                }
                            })
                            .setNegativeButton("إلغاء", null)
                            .show();
                    return true;
                }
            });
            printerList.addView(row);
            View line = new View(this);
            line.setBackgroundColor(Color.parseColor("#E2E5EA"));
            printerList.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }

        Printer cur = currentPrinter();
        if (cur == null && !list.isEmpty()) {
            cur = list.get(0);
            selectedId = cur.id;
            PrinterStore.select(this, cur.id);
        }
        if (cur == null) {
            selectedText.setText("الطابعة المختارة: — ");
        } else {
            selectedText.setText("الطابعة المختارة: " + cur.label()
                    + "\nIPP " + cur.ippPort + " · LPR " + cur.lprPort + " (" + cur.lprQueue + ") · خام " + cur.rawPort);
            int pos = "ipp".equals(cur.protocol) ? 1 : "lpr".equals(cur.protocol) ? 2 : "raw".equals(cur.protocol) ? 3 : 0;
            if (spProto.getSelectedItemPosition() != pos) spProto.setSelection(pos);
        }
    }

    private void saveProtocol() {
        Printer p = currentPrinter();
        if (p == null) return;
        int pos = spProto.getSelectedItemPosition();
        String v = pos == 1 ? "ipp" : pos == 2 ? "lpr" : pos == 3 ? "raw" : "auto";
        if (v.equals(p.protocol)) return;
        p.protocol = v;
        PrinterStore.upsert(this, p);
    }

    private void addByIp() {
        final EditText et = new EditText(this);
        et.setHint("192.168.1.50");
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
                .setTitle("عنوان الطابعة")
                .setMessage("اكتب IP الطابعة على الشبكة (مثال 192.168.1.50).")
                .setView(et)
                .setPositiveButton("إضافة", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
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
                .show();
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

    // ---------- الإعدادات ----------

    private PrintOptions options() {
        PrintOptions o = new PrintOptions();
        try {
            o.copies = Math.max(1, Integer.parseInt(etCopies.getText().toString().trim()));
        } catch (Throwable t) {
            o.copies = 1;
        }
        o.color = spColor.getSelectedItemPosition() == 0;
        String[] media = {"iso_a4_210x297mm", "iso_a5_148x210mm", "na_letter_8.5x11in", "na_legal_8.5x14in", "iso_b5_176x250mm"};
        int mi = spPaper.getSelectedItemPosition();
        o.media = media[Math.max(0, Math.min(mi, media.length - 1))];
        o.sides = spDuplex.getSelectedItemPosition() == 0 ? "one-sided" : "two-sided-long-edge";
        return o;
    }

    private int perSheet() {
        int[] vals = {1, 2, 4, 6, 9};
        int pos = spPerSheet.getSelectedItemPosition();
        return vals[Math.max(0, Math.min(pos, vals.length - 1))];
    }

    private String summary() {
        PrintOptions o = options();
        String paper = spPaper.getSelectedItem().toString();
        return o.copies + " نسخة · " + (o.color ? "ألوان" : "أبيض وأسود") + " · " + paper
                + " · " + (o.sides.startsWith("two") ? "وجهين" : "وجه واحد")
                + " · " + perSheet() + " في الورقة";
    }

    // ---------- تجهيز المستند + المعاينة ----------

    private void prepareAndPreview(final byte[] basePdf, final String name) {
        final int per = perSheet();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بجهّز الصفحات…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                byte[] out = basePdf;
                String error = null;
                try {
                    if (per > 1) out = Impose.apply(MainActivity.this, basePdf, per);
                } catch (Throwable t) {
                    error = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final byte[] fout = out;
                final String ferr = error;
                final int pages = error == null ? PageRender.pageCount(MainActivity.this, out) : 0;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (ferr != null) {
                            toast("مقدرتش أجهّز الصفحات: " + ferr + " — هبعت الملف زي ما هو");
                            showPreview(basePdf, name, PageRender.pageCount(MainActivity.this, basePdf));
                        } else {
                            showPreview(fout, name, pages);
                        }
                    }
                });
            }
        }).start();
    }

    private void showPreview(final byte[] pdf, final String name, final int pages) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(4));

        final TextView info = new TextView(this);
        info.setTextSize(12);
        info.setText(summary());
        box.addView(info);

        final ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setBackgroundColor(Color.WHITE);
        box.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));

        final int[] idx = {0};
        final TextView pager = new TextView(this);
        pager.setTextSize(12);
        pager.setGravity(Gravity.CENTER);
        box.addView(pager);

        final Runnable renderPage = new Runnable() {
            @Override public void run() {
                pager.setText("صفحة " + (idx[0] + 1) + " من " + Math.max(1, pages));
                final int page = idx[0];
                new Thread(new Runnable() {
                    @Override public void run() {
                        final Bitmap b = PageRender.render(MainActivity.this, pdf, page, 820);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (b != null) iv.setImageBitmap(b);
                                else iv.setImageDrawable(null);
                            }
                        });
                    }
                }).start();
            }
        };

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = button("السابق");
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (idx[0] > 0) { idx[0]--; renderPage.run(); }
            }
        });
        Button next = button("التالي");
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (idx[0] < pages - 1) { idx[0]++; renderPage.run(); }
            }
        });
        nav.addView(prev, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(space(8));
        nav.addView(next, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(nav);

        ScrollView wrap = new ScrollView(this);
        wrap.addView(box);

        new AlertDialog.Builder(this)
                .setTitle("معاينة قبل الطباعة")
                .setView(wrap)
                .setPositiveButton("اطبع", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { doPrint(pdf, name); }
                })
                .setNegativeButton("إلغاء", null)
                .show();

        renderPage.run();
    }

    // ---------- الطباعة ----------

    private void doPrint(final byte[] pdf, final String name) {
        final Printer p = currentPrinter();
        if (p == null) {
            pendingPdf = pdf;
            pendingName = name;
            toast("اختار طابعة الأول، وبعدين اضغط اطبع تاني");
            return;
        }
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

    private void showResult(Sender.Result r, String details) {
        String head = r.ok ? "اتبعت على " + (r.route == null ? "" : r.route) : "مقدرتش أطبع";
        String msg = head + "\n\n" + r.message;
        new AlertDialog.Builder(this)
                .setTitle(r.ok ? "تم الإرسال" : "فشل الإرسال")
                .setMessage(msg)
                .setPositiveButton("تمام", null)
                .setNeutralButton("نسخ التفاصيل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { copyToClipboard(details); }
                })
                .show();
    }

    private void printTestPage() {
        Printer p = currentPrinter();
        try {
            byte[] pdf = Pdf.testPage(p == null ? "—" : p.label(), getString(R.string.app_name));
            prepareAndPreview(pdf, "صفحة اختبار");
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
                Ipp.Resp r = Ipp.probe(p.host, p.ippPort, p.ippPath, 5000);
                if (r != null && r.ok()) {
                    d.add("IPP", r.path + " ← " + r.summary());
                    String model = r.first("printer-make-and-model");
                    if (model != null) d.add("الموديل", model);
                    String state = r.first("printer-state");
                    if (state != null) d.add("الحالة", state);
                    String fmt = Sender.pickFormat(r, d);
                    d.add("هستخدم الصيغة", fmt == null ? "مفيش PDF — لازم تفعّل PDF Direct Print" : fmt);
                    String reasons = r.first("printer-state-reasons");
                    if (reasons != null) d.add("ملاحظات", reasons);
                } else {
                    d.add("IPP", r == null ? "مفيش رد" : (r.summary() + (r.error.isEmpty() ? "" : " — " + r.error)));
                }
                Raw.Resp raw = Raw.send(p.host, p.rawPort, new byte[0], 3000);
                d.add("9100", raw.ok ? "البورت مفتوح" : raw.error);
                Lpr.Resp lpr = Lpr.send(p.host, p.lprPort, p.lprQueue, "probe", new byte[0], 4000);
                d.add("LPR", lpr.ok ? "الطابور " + p.lprQueue + " بيقبل" : lpr.error);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        appendLog(d.text());
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("فحص الطابعة")
                                .setMessage(d.text())
                                .setPositiveButton("تمام", null)
                                .setNeutralButton("نسخ", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface dd, int w) { copyToClipboard(d.text()); }
                                })
                                .show();
                    }
                });
            }
        }).start();
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf",
                "image/*",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/octet-stream"
        });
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

        try {
            byte[] pdf = buildPdf(uris);
            if (pdf == null || pdf.length == 0) { toast("مقدرتش أجهّز الملف"); return; }
            prepareAndPreview(pdf, uris.size() == 1 ? fileName(uris.get(0)) : (uris.size() + " ملفات"));
        } catch (Throwable t) {
            toast("مقدرتش أجهّز الملف: " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    private byte[] buildPdf(List<Uri> uris) throws Exception {
        if (uris.size() > 1) {
            List<byte[]> images = new ArrayList<>();
            for (Uri u : uris) {
                byte[] raw = readUri(u);
                if (raw == null) continue;
                String kind = detect(raw);
                if (!"image".equals(kind)) {
                    throw new Exception("لو اخترت أكتر من ملف، خليهم صور. الملف " + fileName(u) + " نوعه " + kind);
                }
                images.add(raw);
            }
            if (images.isEmpty()) throw new Exception("مفيش صور مقروءة");
            return Impose.fromImages(images);
        }

        Uri u = uris.get(0);
        byte[] raw = readUri(u);
        if (raw == null || raw.length == 0) throw new Exception("الملف فاضي أو مش مقروء");
        String kind = detect(raw);
        appendLog("نوع الملف: " + kind + " (" + raw.length + " بايت)");
        if ("pdf".equals(kind)) return raw;
        if ("docx".equals(kind)) return Office.docxToPdf(raw);
        if ("xlsx".equals(kind)) return Office.xlsxToPdf(raw);
        if ("image".equals(kind)) return Impose.fromImages(java.util.Collections.singletonList(raw));
        throw new Exception("النوع ده مش مدعوم. اطبعه من تطبيق أوفيس نفسه واختار «ريكو طباعة» في قائمة الطباعة.");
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
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("نص للطباعة")
                .setView(et)
                .setPositiveButton("كمّل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            byte[] pdf = Pdf.fromText(et.getText().toString(), null);
                            prepareAndPreview(pdf, "نص");
                        } catch (Throwable t) {
                            toast("مقدرتش أجهّز النص: " + t.getMessage());
                        }
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // ---------- استقبال الملفات من تطبيقات تانية ----------

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) { printUri(stream); return; }
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (text != null && text.length() > 0) {
                try {
                    byte[] pdf = Pdf.fromText(text.toString(), null);
                    prepareAndPreview(pdf, "مشاركة نص");
                } catch (Throwable t) {
                    toast("مقدرتش أجهّز النص: " + t.getMessage());
                }
            }
        } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            printUri(intent.getData());
        }
    }

    private void printUri(Uri uri) {
        try {
            byte[] pdf = buildPdf(java.util.Collections.singletonList(uri));
            prepareAndPreview(pdf, fileName(uri));
        } catch (Throwable t) {
            toast("مقدرتش أجهّز الملف: " + t.getMessage());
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
