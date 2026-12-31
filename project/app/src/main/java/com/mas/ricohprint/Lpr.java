package com.mas.ricohprint;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.Charset;

/** إرسال ببروتوكول LPR/LPD (RFC 1179) — موجود في كل طابعات ريكو تقريبا. */
public class Lpr {

    static final Charset UTF8 = Charset.forName("UTF-8");

    public static class Resp {
        public boolean ok;
        public String error = "";
        public String detail = "";
    }

    public static Resp send(String host, int port, String queue, String jobName, byte[] data, int timeoutMs) {
        Resp r = new Resp();
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            OutputStream os = s.getOutputStream();
            InputStream is = s.getInputStream();

            String safeQueue = (queue == null || queue.trim().isEmpty()) ? "lp" : queue.trim();
            String tag = "A" + String.format("%03d", (int) (Math.random() * 999));
            String cfName = "cf" + tag + "mas";
            String dfName = "df" + tag + "mas";

            command(os, is, 0x02, safeQueue);              // اختيار الطابور
            command(os, is, 0x02, cfName);                 // استلام ملف التحكم
            String control = "H" + host + "\n" +
                    "Pandroid\n" +
                    "J" + (jobName == null ? "android" : jobName) + "\n";
            os.write(control.getBytes(UTF8));
            os.write(0);
            os.flush();
            check(is, "ملف التحكم");

            command(os, is, 0x03, dfName + " " + data.length); // استلام البيانات
            os.write(data);
            os.write(0);
            os.flush();
            check(is, "بيانات الجوب");

            r.ok = true;
            r.detail = "اتسلم على LPR، طابور " + safeQueue + "، " + data.length + " بايت";
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : (": " + t.getMessage()));
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
        return r;
    }

    private static void command(OutputStream os, InputStream is, int code, String arg) throws Exception {
        os.write(code);
        os.write(arg.getBytes(UTF8));
        os.write('\n');
        os.flush();
        int a = is.read();
        if (a != 0) throw new Exception("الطابعة رفضت الأمر " + code + " (رد " + a + ")");
    }

    private static void check(InputStream is, String what) throws Exception {
        int a = is.read();
        if (a != 0) throw new Exception("الطابعة رفضت " + what + " (رد " + a + ")");
    }
}
