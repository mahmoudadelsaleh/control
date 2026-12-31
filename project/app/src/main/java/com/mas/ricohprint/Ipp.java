package com.mas.ricohprint;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * عميل IPP مبسط (IPP/1.1 و 2.0) — بيرسل PDF مباشرة للطابعة
 * ويقرأ خصائصها عشان نعرف تقبل إيه.
 */
public class Ipp {

    static final Charset UTF8 = Charset.forName("UTF-8");

    public static final int OP_PRINT_JOB = 0x0002;
    public static final int OP_VALIDATE_JOB = 0x0004;
    public static final int OP_GET_PRINTER_ATTRIBUTES = 0x000B;

    static final int TAG_OPERATION_ATTRS = 0x01;
    static final int TAG_JOB_ATTRS = 0x02;
    static final int TAG_END = 0x03;

    static final int TAG_INTEGER = 0x21;
    static final int TAG_BOOLEAN = 0x22;
    static final int TAG_ENUM = 0x23;
    static final int TAG_TEXT = 0x33;
    static final int TAG_NAME = 0x42;
    static final int TAG_KEYWORD = 0x44;
    static final int TAG_URI = 0x45;
    static final int TAG_CHARSET = 0x47;
    static final int TAG_LANGUAGE = 0x48;
    static final int TAG_MIME = 0x49;

    /** مسارات IPP المعروفة على ريكو (الأحدث للأقدم). */
    public static final String[] PATHS = {"/ipp/print", "/printer", "/ipp", "/"};

    public static class Resp {
        public int httpCode = -1;
        public int status = -1;
        public String statusText = "";
        public String error = "";
        public String path = "";
        public final Map<String, List<String>> attrs = new LinkedHashMap<>();

        public boolean ok() {
            return httpCode == 200 && status >= 0 && status <= 0x00ff;
        }

        public String first(String name) {
            List<String> l = attrs.get(name);
            return (l == null || l.isEmpty()) ? null : l.get(0);
        }

        public List<String> all(String name) {
            List<String> l = attrs.get(name);
            return l == null ? new ArrayList<String>() : l;
        }

        public String summary() {
            if (httpCode != 200) return error;
            return "IPP " + statusText + " (0x" + String.format("%04x", status) + ")";
        }
    }

    // ---------- بناء الطلب ----------

    private static void u16(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xff);
        o.write(v & 0xff);
    }

    private static void attr(ByteArrayOutputStream o, int tag, String name, String value) {
        byte[] n = name == null ? new byte[0] : name.getBytes(UTF8);
        byte[] v = value == null ? new byte[0] : value.getBytes(UTF8);
        o.write(tag);
        u16(o, n.length);
        o.write(n, 0, n.length);
        u16(o, v.length);
        o.write(v, 0, v.length);
    }

    private static void attrInt(ByteArrayOutputStream o, int tag, String name, int value) {
        byte[] n = name.getBytes(UTF8);
        o.write(tag);
        u16(o, n.length);
        o.write(n, 0, n.length);
        u16(o, 4);
        o.write((value >> 24) & 0xff);
        o.write((value >> 16) & 0xff);
        o.write((value >> 8) & 0xff);
        o.write(value & 0xff);
    }

    private static void header(ByteArrayOutputStream o, int op, int requestId) {
        o.write(0x02);          // IPP 2.0 — مقبول عند 1.1 كمان
        o.write(0x00);
        u16(o, op);
        o.write((requestId >> 24) & 0xff);
        o.write((requestId >> 16) & 0xff);
        o.write((requestId >> 8) & 0xff);
        o.write(requestId & 0xff);
    }

    private static void baseAttrs(ByteArrayOutputStream o, String printerUri, String user) {
        attr(o, TAG_CHARSET, "attributes-charset", "utf-8");
        attr(o, TAG_LANGUAGE, "attributes-natural-language", "en");
        attr(o, TAG_URI, "printer-uri", printerUri);
        attr(o, TAG_NAME, "requesting-user-name", user == null ? "android" : user);
    }

    public static String uri(String host, int port, String path) {
        return "ipp://" + host + ":" + port + path;
    }

    public static byte[] buildGetAttributes(String host, int port, String path) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        header(o, OP_GET_PRINTER_ATTRIBUTES, 1);
        o.write(TAG_OPERATION_ATTRS);
        baseAttrs(o, uri(host, port, path), "android");
        attr(o, TAG_KEYWORD, "requested-attributes", "printer-name");
        attr(o, TAG_KEYWORD, "", "printer-make-and-model");
        attr(o, TAG_KEYWORD, "", "document-format-supported");
        attr(o, TAG_KEYWORD, "", "printer-state");
        attr(o, TAG_KEYWORD, "", "printer-state-reasons");
        attr(o, TAG_KEYWORD, "", "media-supported");
        attr(o, TAG_KEYWORD, "", "sides-supported");
        attr(o, TAG_KEYWORD, "", "print-color-mode-supported");
        o.write(TAG_END);
        return o.toByteArray();
    }

    public static byte[] buildPrintJob(String host, int port, String path, PrintOptions opt, byte[] doc) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        header(o, OP_PRINT_JOB, 2);
        o.write(TAG_OPERATION_ATTRS);
        baseAttrs(o, uri(host, port, path), "android");
        attr(o, TAG_NAME, "job-name", opt.jobName == null ? "Android print" : opt.jobName);
        attr(o, TAG_MIME, "document-format", opt.documentFormat == null ? "application/pdf" : opt.documentFormat);
        o.write(TAG_JOB_ATTRS);
        attrInt(o, TAG_INTEGER, "copies", Math.max(1, opt.copies));
        attr(o, TAG_KEYWORD, "sides", opt.sides == null ? "one-sided" : opt.sides);
        attr(o, TAG_KEYWORD, "print-color-mode", opt.color ? "color" : "monochrome");
        attr(o, TAG_KEYWORD, "media", opt.media == null ? "iso_a4_210x297mm" : opt.media);
        o.write(TAG_END);
        if (doc != null && doc.length > 0) o.write(doc, 0, doc.length);
        return o.toByteArray();
    }

    // ---------- الإرسال ----------

    public static Resp post(String host, int port, String path, byte[] body, int connectTimeoutMs) {
        Resp r = new Resp();
        r.path = path;
        HttpURLConnection c = null;
        try {
            URL u = new URL("http://" + host + ":" + port + path);
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(connectTimeoutMs);
            c.setReadTimeout(Math.max(connectTimeoutMs, 20000));
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setUseCaches(false);
            c.setFixedLengthStreamingMode(body.length);
            c.setRequestProperty("Content-Type", "application/ipp");
            c.setRequestProperty("Accept", "application/ipp");
            c.setRequestProperty("User-Agent", "MAS-RicohPrint/1.0");
            OutputStream os = c.getOutputStream();
            os.write(body);
            os.flush();
            os.close();
            r.httpCode = c.getResponseCode();
            InputStream in = r.httpCode >= 400 ? c.getErrorStream() : c.getInputStream();
            byte[] data = readAll(in);
            if (r.httpCode == 200 && data != null && data.length >= 8) {
                Resp p = parse(data);
                p.httpCode = 200;
                p.path = path;
                return p;
            }
            r.status = -1;
            r.error = "HTTP " + r.httpCode + " على " + host + ":" + port + path
                    + (data != null && data.length > 0 ? " — " + snippet(data) : "");
            return r;
        } catch (Throwable t) {
            r.status = -1;
            r.error = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : (": " + t.getMessage()))
                    + " — " + host + ":" + port + path;
            return r;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static Resp getAttributes(String host, int port, String path, int connectTimeoutMs) {
        return post(host, port, path, buildGetAttributes(host, port, path), connectTimeoutMs);
    }

    public static Resp printJob(String host, int port, String path, PrintOptions opt, byte[] doc, int connectTimeoutMs) {
        return post(host, port, path, buildPrintJob(host, port, path, opt, doc), connectTimeoutMs);
    }

    /** بيجرب المسارات المعروفة لحد ما واحد يرد. */
    public static Resp probe(String host, int port, String preferredPath, int connectTimeoutMs) {
        Resp last = null;
        List<String> paths = new ArrayList<>();
        if (preferredPath != null && !preferredPath.isEmpty()) paths.add(preferredPath);
        for (String p : PATHS) if (!paths.contains(p)) paths.add(p);
        for (String p : paths) {
            Resp r = getAttributes(host, port, p, connectTimeoutMs);
            if (r.ok()) return r;
            last = r;
        }
        return last == null ? new Resp() : last;
    }

    // ---------- قراءة الرد ----------

    public static Resp parse(byte[] d) {
        Resp r = new Resp();
        r.status = ((d[2] & 0xff) << 8) | (d[3] & 0xff);
        r.statusText = statusName(r.status);
        int pos = 8;
        String lastName = "";
        while (pos < d.length) {
            int tag = d[pos++] & 0xff;
            if (tag == TAG_END) break;
            if (tag < 0x10) { lastName = ""; continue; }
            if (pos + 2 > d.length) break;
            int nameLen = ((d[pos] & 0xff) << 8) | (d[pos + 1] & 0xff);
            pos += 2;
            String name;
            if (nameLen == 0) {
                name = lastName;
            } else {
                if (pos + nameLen > d.length) break;
                name = new String(d, pos, nameLen, UTF8);
                pos += nameLen;
                lastName = name;
            }
            if (pos + 2 > d.length) break;
            int valLen = ((d[pos] & 0xff) << 8) | (d[pos + 1] & 0xff);
            pos += 2;
            if (pos + valLen > d.length) break;
            String val;
            if (tag == TAG_INTEGER || tag == TAG_ENUM) {
                int v = 0;
                for (int i = 0; i < valLen && i < 4; i++) v = (v << 8) | (d[pos + i] & 0xff);
                val = String.valueOf(v);
            } else if (tag == TAG_BOOLEAN) {
                val = (valLen > 0 && d[pos] != 0) ? "true" : "false";
            } else {
                val = new String(d, pos, valLen, UTF8);
            }
            pos += valLen;
            if (name == null || name.isEmpty()) continue;
            List<String> l = r.attrs.get(name);
            if (l == null) {
                l = new ArrayList<>();
                r.attrs.put(name, l);
            }
            l.add(val);
        }
        return r;
    }

    public static String statusName(int s) {
        switch (s) {
            case 0x0000: return "تم بنجاح";
            case 0x0001: return "تم مع تجاهل بعض الخصائص";
            case 0x0002: return "تم مع تعويض بعض الخصائص";
            case 0x0400: return "طلب غير سليم";
            case 0x0401: return "غير مسموح";
            case 0x0403: return "غير مسموح (منع من الطابعة)";
            case 0x0404: return "غير موجود";
            case 0x0405: return "غير مدعوم";
            case 0x0406: return "نسخة غير مدعومة";
            case 0x0407: return "نوع الملف غير مدعوم";
            case 0x0408: return "الجوب مرفوض";
            case 0x040A: return "قيمة غير مقبولة";
            case 0x040B: return "جوب ملغي";
            case 0x040C: return "تعديل غير مسموح";
            case 0x040D: return "التوثيق مطلوب";
            case 0x0500: return "خطأ داخلي في الطابعة";
            case 0x0501: return "غير متاح حاليا";
            case 0x0503: return "الطابعة مشغولة";
            case 0x0504: return "رفضت الجوب";
            case 0x0505: return "الجوب غير مدعوم";
            default: return "كود غير معروف";
        }
    }

    static byte[] readAll(InputStream in) {
        if (in == null) return new byte[0];
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
    }

    static String snippet(byte[] d) {
        int n = Math.min(d.length, 200);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int c = d[i] & 0xff;
            sb.append(c >= 32 && c < 127 ? (char) c : '.');
        }
        return sb.toString();
    }
}
