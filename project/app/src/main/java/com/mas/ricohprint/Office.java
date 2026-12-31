package com.mas.ricohprint;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * قراءة docx و xlsx على الموبايل وتحويلهم PDF.
 * النص والجداول والأرقام والتنسيقات الأساسية بتنزل، لكن التخطيط
 * المعقد (صور، أشكال، هوامش دقيقة) مش هيطلع مطابق 100%.
 */
public class Office {

    static final int W = 595;
    static final int H = 842;
    static final int M = 40;

    // ---------- ZIP ----------

    static Map<String, byte[]> unzip(byte[] data) throws Exception {
        Map<String, byte[]> out = new LinkedHashMap<>();
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data));
        try {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                int n;
                while ((n = z.read(buf)) > 0) bos.write(buf, 0, n);
                out.put(e.getName(), bos.toByteArray());
            }
        } finally {
            try { z.close(); } catch (Throwable ignored) { }
        }
        return out;
    }

    public static boolean isDocx(byte[] d) {
        try {
            return unzip(d).containsKey("word/document.xml");
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isXlsx(byte[] d) {
        try {
            Map<String, byte[]> z = unzip(d);
            for (String k : z.keySet()) if (k.startsWith("xl/worksheets/")) return true;
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- DOCX ----------

    static class Para {
        String text = "";
        boolean bold;
        boolean rtl;
        boolean center;
        int sizePt = 11;
    }

    static class Block {
        Para para;
        List<List<String>> table;
    }

    public static byte[] docxToPdf(byte[] data) throws Exception {
        Map<String, byte[]> z = unzip(data);
        byte[] doc = z.get("word/document.xml");
        if (doc == null) throw new Exception("الملف مش docx سليم");
        List<Block> blocks = parseDocx(doc);
        return renderBlocks(blocks);
    }

    static List<Block> parseDocx(byte[] xml) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        List<Block> blocks = new ArrayList<>();

        StringBuilder text = null;
        Para cur = null;
        List<List<String>> table = null;
        List<String> row = null;
        StringBuilder cell = null;

        int ev;
        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("tbl".equals(n)) {
                    table = new ArrayList<>();
                } else if ("tr".equals(n) && table != null) {
                    row = new ArrayList<>();
                } else if ("tc".equals(n) && row != null) {
                    cell = new StringBuilder();
                } else if ("p".equals(n)) {
                    cur = new Para();
                    text = new StringBuilder();
                } else if ("t".equals(n)) {
                    String s = p.nextText();
                    if (text != null) text.append(s);
                    else if (cell != null) cell.append(s);
                } else if ("br".equals(n)) {
                    if (text != null) text.append('\n');
                } else if ("tab".equals(n)) {
                    if (text != null) text.append("   ");
                } else if ("bidi".equals(n)) {
                    if (cur != null) cur.rtl = true;
                } else if ("b".equals(n)) {
                    String v = p.getAttributeValue(null, "val");
                    if (cur != null && !"0".equals(v) && !"false".equals(v)) cur.bold = true;
                } else if ("jc".equals(n)) {
                    String v = p.getAttributeValue(null, "val");
                    if (cur != null && "center".equals(v)) cur.center = true;
                } else if ("sz".equals(n)) {
                    String v = p.getAttributeValue(null, "val");
                    if (cur != null && v != null) {
                        try { cur.sizePt = Math.max(6, Math.min(30, Integer.parseInt(v.trim()) / 2)); } catch (Throwable ignored) { }
                    }
                } else if ("pStyle".equals(n)) {
                    String v = p.getAttributeValue(null, "val");
                    if (cur != null && v != null && v.toLowerCase().startsWith("heading")) {
                        cur.bold = true;
                        cur.sizePt = Math.max(cur.sizePt, 15);
                    }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName();
                if ("p".equals(n)) {
                    if (cur != null) {
                        cur.text = text == null ? "" : text.toString();
                        if (cell != null) {
                            cell.append(cur.text).append('\n');
                        } else if (table == null) {
                            Block b = new Block();
                            b.para = cur;
                            blocks.add(b);
                        }
                    }
                    cur = null;
                    text = null;
                } else if ("tc".equals(n)) {
                    if (row != null) row.add(cell == null ? "" : cell.toString().trim());
                    cell = null;
                } else if ("tr".equals(n)) {
                    if (table != null && row != null) table.add(row);
                    row = null;
                } else if ("tbl".equals(n)) {
                    if (table != null && !table.isEmpty()) {
                        Block b = new Block();
                        b.table = table;
                        blocks.add(b);
                    }
                    table = null;
                }
            }
        }
        return blocks;
    }

    static byte[] renderBlocks(List<Block> blocks) throws Exception {
        PdfDocument doc = new PdfDocument();
        try {
            int pageNo = 1;
            PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
            Canvas c = page.getCanvas();
            c.drawColor(Color.WHITE);
            float y = M;
            int usable = W - 2 * M;

            Paint line = new Paint();
            line.setColor(Color.parseColor("#BBBBBB"));
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(0.6f);

            for (Block b : blocks) {
                if (b.para != null) {
                    String t = b.para.text == null ? "" : b.para.text;
                    if (t.trim().isEmpty()) { y += 6; continue; }
                    TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(Color.BLACK);
                    tp.setTextSize(b.para.sizePt);
                    tp.setFakeBoldText(b.para.bold);
                    StaticLayout sl = StaticLayout.Builder
                            .obtain(t, 0, t.length(), tp, usable)
                            .setAlignment(b.para.center ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_NORMAL)
                            .setTextDirection(b.para.rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.FIRSTSTRONG_RTL)
                            .setLineSpacing(0f, 1.12f)
                            .build();
                    if (y + sl.getHeight() > H - M) {
                        doc.finishPage(page);
                        pageNo++;
                        page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
                        c = page.getCanvas();
                        c.drawColor(Color.WHITE);
                        y = M;
                    }
                    c.save();
                    c.translate(M, y);
                    sl.draw(c);
                    c.restore();
                    y += sl.getHeight() + 6;
                } else if (b.table != null) {
                    int cols = 1;
                    for (List<String> r : b.table) cols = Math.max(cols, r.size());
                    float colW = usable / (float) cols;
                    for (List<String> r : b.table) {
                        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                        tp.setColor(Color.BLACK);
                        tp.setTextSize(9.5f);
                        float rowH = 0;
                        List<StaticLayout> layouts = new ArrayList<>();
                        for (int i = 0; i < cols; i++) {
                            String cellText = i < r.size() ? r.get(i) : "";
                            StaticLayout sl = StaticLayout.Builder
                                    .obtain(cellText, 0, cellText.length(), tp, (int) colW - 8)
                                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                                    .build();
                            layouts.add(sl);
                            rowH = Math.max(rowH, sl.getHeight());
                        }
                        rowH += 8;
                        if (y + rowH > H - M) {
                            doc.finishPage(page);
                            pageNo++;
                            page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
                            c = page.getCanvas();
                            c.drawColor(Color.WHITE);
                            y = M;
                        }
                        float x = M;
                        for (int i = 0; i < cols; i++) {
                            c.drawRect(x, y, x + colW, y + rowH, line);
                            c.save();
                            c.translate(x + 4, y + 4);
                            layouts.get(i).draw(c);
                            c.restore();
                            x += colW;
                        }
                        y += rowH;
                    }
                    y += 8;
                }
            }
            doc.finishPage(page);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    // ---------- XLSX ----------

    public static byte[] xlsxToPdf(byte[] data) throws Exception {
        Map<String, byte[]> z = unzip(data);
        List<String> shared = parseShared(z.get("xl/sharedStrings.xml"));
        Map<Integer, Boolean> dateStyles = parseStyles(z.get("xl/styles.xml"));
        List<String> names = sheetNames(z.get("xl/workbook.xml"));

        List<String> sheetPaths = new ArrayList<>();
        for (String k : z.keySet()) {
            if (k.startsWith("xl/worksheets/") && k.endsWith(".xml")) sheetPaths.add(k);
        }
        java.util.Collections.sort(sheetPaths);

        PdfDocument doc = new PdfDocument();
        try {
            int pageNo = 1;
            PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
            Canvas c = page.getCanvas();
            c.drawColor(Color.WHITE);
            float y = M;
            int usable = W - 2 * M;

            Paint line = new Paint();
            line.setColor(Color.parseColor("#BBBBBB"));
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(0.5f);

            for (int si = 0; si < sheetPaths.size(); si++) {
                TreeMap<Integer, TreeMap<Integer, String>> grid = parseSheet(z.get(sheetPaths.get(si)), shared, dateStyles);
                String title = si < names.size() ? names.get(si) : ("ورقة " + (si + 1));

                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(Color.BLACK);
                tp.setTextSize(12f);
                tp.setFakeBoldText(true);
                if (y + 24 > H - M) {
                    doc.finishPage(page);
                    pageNo++;
                    page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
                    c = page.getCanvas();
                    c.drawColor(Color.WHITE);
                    y = M;
                }
                c.drawText(title, M, y + 12, tp);
                y += 24;

                int maxCol = 0;
                for (TreeMap<Integer, String> r : grid.values()) {
                    if (!r.isEmpty()) maxCol = Math.max(maxCol, r.lastKey() + 1);
                }
                if (maxCol == 0) {
                    c.drawText("(فاضية)", M, y + 10, tp);
                    y += 26;
                    continue;
                }
                float colW = Math.max(34f, Math.min(120f, usable / (float) maxCol));
                int perPage = Math.max(1, (int) ((H - M - y - 20) / 16f));

                TextPaint cellPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                cellPaint.setColor(Color.BLACK);
                cellPaint.setTextSize(9f);

                int count = 0;
                for (Map.Entry<Integer, TreeMap<Integer, String>> e : grid.entrySet()) {
                    if (count >= perPage) {
                        doc.finishPage(page);
                        pageNo++;
                        page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
                        c = page.getCanvas();
                        c.drawColor(Color.WHITE);
                        y = M;
                        count = 0;
                    }
                    float x = M;
                    TreeMap<Integer, String> r = e.getValue();
                    for (int col = 0; col < maxCol; col++) {
                        String v = r.get(col);
                        c.drawRect(x, y, x + colW, y + 15, line);
                        if (v != null && !v.isEmpty()) {
                            String shown = v.length() > 18 ? v.substring(0, 17) + "…" : v;
                            c.drawText(shown, x + 2, y + 11, cellPaint);
                        }
                        x += colW;
                        if (x > W - M) break;
                    }
                    y += 15;
                    count++;
                }
                y += 10;
            }
            doc.finishPage(page);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            doc.writeTo(bos);
            return bos.toByteArray();
        } finally {
            doc.close();
        }
    }

    static List<String> parseShared(byte[] xml) throws Exception {
        List<String> out = new ArrayList<>();
        if (xml == null) return out;
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        StringBuilder cur = null;
        int ev;
        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("si".equals(n)) cur = new StringBuilder();
                else if ("t".equals(n) && cur != null) cur.append(p.nextText());
            } else if (ev == XmlPullParser.END_TAG && "si".equals(p.getName())) {
                out.add(cur == null ? "" : cur.toString());
                cur = null;
            }
        }
        return out;
    }

    static List<String> sheetNames(byte[] xml) throws Exception {
        List<String> out = new ArrayList<>();
        if (xml == null) return out;
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        int ev;
        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && "sheet".equals(p.getName())) {
                String n = p.getAttributeValue(null, "name");
                out.add(n == null ? ("ورقة " + (out.size() + 1)) : n);
            }
        }
        return out;
    }

    /** بيرجّع أي فهارس ستايلات بتاعت تواريخ. */
    static Map<Integer, Boolean> parseStyles(byte[] xml) throws Exception {
        Map<Integer, Boolean> out = new HashMap<>();
        if (xml == null) return out;
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        Map<Integer, String> custom = new HashMap<>();
        int ev;
        boolean inCellXfs = false;
        int index = 0;
        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("numFmt".equals(n)) {
                    try {
                        int id = Integer.parseInt(p.getAttributeValue(null, "numFmtId"));
                        String code = p.getAttributeValue(null, "formatCode");
                        if (code != null) custom.put(id, code);
                    } catch (Throwable ignored) { }
                } else if ("cellXfs".equals(n)) {
                    inCellXfs = true;
                } else if ("xf".equals(n) && inCellXfs) {
                    try {
                        int id = Integer.parseInt(p.getAttributeValue(null, "numFmtId"));
                        out.put(index, isDate(id, custom.get(id)));
                    } catch (Throwable ignored) { }
                    index++;
                }
            } else if (ev == XmlPullParser.END_TAG && "cellXfs".equals(p.getName())) {
                inCellXfs = false;
            }
        }
        return out;
    }

    static boolean isDate(int id, String code) {
        if (id >= 14 && id <= 22) return true;
        if (id >= 45 && id <= 47) return true;
        if (code == null) return false;
        String c = code.toLowerCase();
        if (c.contains("yy") || c.contains("dd") || c.contains("mmm")) return true;
        return false;
    }

    static TreeMap<Integer, TreeMap<Integer, String>> parseSheet(byte[] xml, List<String> shared, Map<Integer, Boolean> dateStyles) throws Exception {
        TreeMap<Integer, TreeMap<Integer, String>> out = new TreeMap<>();
        if (xml == null) return out;
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        int curRow = -1;
        int curCol = -1;
        String type = null;
        int style = -1;
        StringBuilder val = null;
        StringBuilder inline = null;
        int ev;
        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("row".equals(n)) {
                    try { curRow = Integer.parseInt(p.getAttributeValue(null, "r")); } catch (Throwable t) { curRow++; }
                } else if ("c".equals(n)) {
                    String ref = p.getAttributeValue(null, "r");
                    curCol = colIndex(ref);
                    type = p.getAttributeValue(null, "t");
                    try { style = Integer.parseInt(p.getAttributeValue(null, "s")); } catch (Throwable t) { style = -1; }
                    val = new StringBuilder();
                    inline = null;
                } else if ("v".equals(n) && val != null) {
                    val.append(p.nextText());
                } else if ("is".equals(n)) {
                    inline = new StringBuilder();
                } else if ("t".equals(n) && inline != null) {
                    inline.append(p.nextText());
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName();
                if ("c".equals(n)) {
                    String value = "";
                    if ("s".equals(type)) {
                        try {
                            int i = Integer.parseInt(val == null ? "" : val.toString().trim());
                            if (i >= 0 && i < shared.size()) value = shared.get(i);
                        } catch (Throwable ignored) { }
                    } else if ("inlineStr".equals(type)) {
                        value = inline == null ? "" : inline.toString();
                    } else {
                        String raw = val == null ? "" : val.toString().trim();
                        Boolean isDateStyle = style >= 0 ? dateStyles.get(style) : null;
                        if (raw != null && raw.length() > 0) {
                            if (Boolean.TRUE.equals(isDateStyle)) {
                                value = excelDate(raw);
                            } else if (isNumeric(raw)) {
                                value = trimNumber(raw);
                            } else {
                                value = raw;
                            }
                        }
                    }
                    if (value != null && !value.isEmpty() && curRow > 0 && curCol >= 0) {
                        TreeMap<Integer, String> r = out.get(curRow);
                        if (r == null) { r = new TreeMap<>(); out.put(curRow, r); }
                        r.put(curCol, value);
                    }
                    curCol = -1;
                    type = null;
                    style = -1;
                    val = null;
                    inline = null;
                }
            }
        }
        return out;
    }

    static int colIndex(String ref) {
        if (ref == null) return -1;
        int col = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = ref.charAt(i);
            if (ch >= 'A' && ch <= 'Z') col = col * 26 + (ch - 'A' + 1);
            else break;
        }
        return col - 1;
    }

    static boolean isNumeric(String s) {
        try {
            Double.parseDouble(s);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static String trimNumber(String s) {
        try {
            double d = Double.parseDouble(s);
            if (d == Math.floor(d) && Math.abs(d) < 1e12) return String.valueOf((long) d);
            return String.valueOf(Math.round(d * 1000.0) / 1000.0);
        } catch (Throwable t) {
            return s;
        }
    }

    /** رقم إكسل التسلسلي → تاريخ. */
    static String excelDate(String raw) {
        try {
            double d = Double.parseDouble(raw);
            long days = (long) Math.floor(d);
            // 25569 = 1970-01-01 في نظام إكسل
            long millis = (days - 25569L) * 86400000L;
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            return f.format(new java.util.Date(millis));
        } catch (Throwable t) {
            return raw;
        }
    }
}
