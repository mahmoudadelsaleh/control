package com.mas.ricohprint;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/** إرسال خام على بورت 9100 (JetDirect) — أبسط مسار. */
public class Raw {

    public static class Resp {
        public boolean ok;
        public String error = "";
        public String detail = "";
    }

    public static Resp send(String host, int port, byte[] data, int timeoutMs) {
        Resp r = new Resp();
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            OutputStream os = s.getOutputStream();
            os.write(data);
            os.flush();
            try { s.shutdownOutput(); } catch (Throwable ignored) { }
            try { s.setSoTimeout(1500); s.getInputStream().read(); } catch (Throwable ignored) { }
            r.ok = true;
            r.detail = "اترسل خام على " + host + ":" + port + "، " + data.length + " بايت";
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : (": " + t.getMessage()));
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
        return r;
    }
}
