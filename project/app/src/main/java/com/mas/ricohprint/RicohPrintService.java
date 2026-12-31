package com.mas.ricohprint;

import android.print.PrintAttributes;
import android.os.ParcelFileDescriptor;
import android.printservice.PrintDocument;
import android.print.PrintJobInfo;
import android.print.PrinterId;
import android.print.PrinterInfo;
import android.printservice.PrintJob;
import android.printservice.PrintService;
import android.printservice.PrinterDiscoverySession;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * خدمة الطباعة اللي بتظهر في قائمة الطباعة بتاعة أندرويد،
 * فأي تطبيق تاني يقدر يطبع على ريكو من غير ما يفتح تطبيقنا.
 */
public class RicohPrintService extends PrintService {

    static final String TAG = "RicohPrint";
    private Session session;
    private Discovery discovery;

    @Override
    public PrinterDiscoverySession onCreatePrinterDiscoverySession() {
        session = new Session();
        return session;
    }

    private PrinterInfo info(Printer p) {
        PrinterId id = generatePrinterId(p.id == null || p.id.isEmpty() ? p.host : p.id);
        return new PrinterInfo.Builder(id, p.label(), PrinterInfo.STATUS_IDLE).build();
    }

    private class Session extends PrinterDiscoverySession {
        @Override
        public void onStartPrinterDiscovery(List<PrinterId> priorityList) {
            List<PrinterInfo> saved = new ArrayList<>();
            for (Printer p : PrinterStore.load(RicohPrintService.this)) saved.add(info(p));
            if (!saved.isEmpty()) addPrinters(saved);

            stopDiscovery();
            try {
                discovery = new Discovery(RicohPrintService.this);
                discovery.start(new Discovery.Listener() {
                    @Override public void onFound(Printer p) {
                        try {
                            PrinterStore.upsert(RicohPrintService.this, p);
                            if (isDestroyed()) return;
                            List<PrinterInfo> one = new ArrayList<>();
                            one.add(info(p));
                            addPrinters(one);
                        } catch (Throwable ignored) { }
                    }
                    @Override public void onStatus(String msg) { }
                    @Override public void onDone() { }
                });
            } catch (Throwable t) {
                Log.w(TAG, "discovery", t);
            }
        }

        @Override
        public void onStopPrinterDiscovery() {
            stopDiscovery();
        }

        @Override
        public void onStartPrinterStateTracking(PrinterId printerId) { }

        @Override
        public void onStopPrinterStateTracking(PrinterId printerId) { }

        @Override
        public void onValidatePrinters(List<PrinterId> printerIds) { }

        @Override
        public void onDestroy() {
            stopDiscovery();
        }
    }

    private void stopDiscovery() {
        if (discovery != null) {
            try { discovery.stop(); } catch (Throwable ignored) { }
            discovery = null;
        }
    }

    @Override
    protected void onPrintJobQueued(final PrintJob job) {
        final PrintJobInfo info = job.getInfo();
        new Thread(new Runnable() {
            @Override public void run() {
                Diag diag = new Diag();
                try {
                    String localId = null;
                    if (info.getPrinterId() != null) localId = info.getPrinterId().getLocalId();
                    Printer p = PrinterStore.find(RicohPrintService.this, localId);
                    if (p == null) {
                        job.fail("الطابعة مش معروفة للتطبيق");
                        return;
                    }
                    PrintDocument doc = job.getDocument();
                    if (doc == null) {
                        job.fail("مفيش مستند في الجوب");
                        return;
                    }
                    ParcelFileDescriptor pfd = doc.getData();
                    if (pfd == null) {
                        job.fail("مفيش بيانات في المستند");
                        return;
                    }
                    byte[] data;
                    try {
                        data = readAll(new java.io.FileInputStream(pfd.getFileDescriptor()));
                    } finally {
                        try { pfd.close(); } catch (Throwable ignored) { }
                    }
                    if (data == null || data.length == 0) {
                        job.fail("المستند فاضي");
                        return;
                    }

                    PrintOptions o = new PrintOptions();
                    o.jobName = info.getLabel() == null ? "Android print" : info.getLabel();
                    try { o.copies = info.getCopies() > 0 ? info.getCopies() : 1; } catch (Throwable ignored) { }
                    PrintAttributes a = info.getAttributes();
                    if (a != null) {
                        if (a.getColorMode() == PrintAttributes.COLOR_MODE_MONOCHROME) o.color = false;
                        if (a.getDuplexMode() == PrintAttributes.DUPLEX_MODE_LONG_EDGE) o.sides = "two-sided-long-edge";
                        if (a.getDuplexMode() == PrintAttributes.DUPLEX_MODE_SHORT_EDGE) o.sides = "two-sided-short-edge";
                        if (a.getMediaSize() != null) o.media = mediaName(a.getMediaSize());
                    }

                    job.start();
                    Sender.Result r = Sender.send(p, data, o, diag);
                    Log.i(TAG, diag.text());
                    if (r.ok) job.complete();
                    else job.fail(r.message);
                } catch (Throwable t) {
                    Log.e(TAG, diag.text(), t);
                    try { job.fail(t.getClass().getSimpleName() + ": " + t.getMessage()); } catch (Throwable ignored) { }
                }
            }
        }).start();
    }

    @Override
    protected void onRequestCancelPrintJob(PrintJob job) {
        try { job.cancel(); } catch (Throwable ignored) { }
    }

    static String mediaName(PrintAttributes.MediaSize ms) {
        int w = ms.getWidthMils();
        int h = ms.getHeightMils();
        int lo = Math.min(w, h);
        int hi = Math.max(w, h);
        String[][] table = {
                {"iso_a4_210x297mm", "8268", "11693"},
                {"iso_a5_148x210mm", "5827", "8268"},
                {"na_letter_8.5x11in", "8500", "11000"},
                {"na_legal_8.5x14in", "8500", "14000"},
                {"iso_b5_176x250mm", "6929", "9843"},
                {"iso_a3_297x420mm", "11693", "16535"},
                {"iso_a6_105x148mm", "4134", "5827"},
                {"na_executive_7.25x10.5in", "7250", "10500"},
                {"na_tabloid_11x17in", "11000", "17000"}
        };
        String best = "iso_a4_210x297mm";
        int bestDiff = Integer.MAX_VALUE;
        for (String[] row : table) {
            int tw = Integer.parseInt(row[1]);
            int th = Integer.parseInt(row[2]);
            int diff = Math.abs(tw - lo) + Math.abs(th - hi);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = row[0];
            }
        }
        return bestDiff <= 400 ? best : "iso_a4_210x297mm";
    }

    static byte[] readAll(InputStream in) {
        if (in == null) return new byte[0];
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
    }
}
