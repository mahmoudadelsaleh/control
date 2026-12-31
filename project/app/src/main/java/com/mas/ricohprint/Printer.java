package com.mas.ricohprint;

import org.json.JSONException;
import org.json.JSONObject;

/** طابعة واحدة محفوظة عند المستخدم. */
public class Printer {
    public String id = "";
    public String name = "";
    public String host = "";
    public int rawPort = 9100;
    public int ippPort = 631;
    public int lprPort = 515;
    public String lprQueue = "lp";
    public String ippPath = "";        // فاضي = جرّب المسارات المعروفة
    public String protocol = "auto";   // auto | ipp | lpr | raw
    public boolean mono = false;       // ماكينة أبيض وأسود

    public Printer() { }

    public Printer(String name, String host) {
        this.name = (name == null || name.trim().isEmpty()) ? host : name.trim();
        this.host = host == null ? "" : host.trim();
        this.id = this.host;
    }

    public String label() {
        return name + " — " + host;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("host", host);
        o.put("rawPort", rawPort);
        o.put("ippPort", ippPort);
        o.put("lprPort", lprPort);
        o.put("lprQueue", lprQueue);
        o.put("ippPath", ippPath);
        o.put("protocol", protocol);
        o.put("mono", mono);
        return o;
    }

    public static Printer fromJson(JSONObject o) {
        Printer p = new Printer();
        p.id = o.optString("id", o.optString("host", ""));
        p.name = o.optString("name", p.id);
        p.host = o.optString("host", "");
        p.rawPort = o.optInt("rawPort", 9100);
        p.ippPort = o.optInt("ippPort", 631);
        p.lprPort = o.optInt("lprPort", 515);
        p.lprQueue = o.optString("lprQueue", "lp");
        p.ippPath = o.optString("ippPath", "");
        p.protocol = o.optString("protocol", "auto");
        p.mono = o.optBoolean("mono", false);
        if (p.id == null || p.id.isEmpty()) p.id = p.host;
        return p;
    }
}
