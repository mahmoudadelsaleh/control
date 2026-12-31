package com.mas.ricohprint;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** حفظ الطابعات في إعدادات التطبيق. */
public class PrinterStore {
    private static final String PREF = "ricoh_print";
    private static final String KEY = "printers";
    private static final String KEY_SELECTED = "selected";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<Printer> load(Context c) {
        List<Printer> out = new ArrayList<>();
        try {
            String raw = prefs(c).getString(KEY, "");
            if (raw == null || raw.isEmpty()) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(Printer.fromJson(o));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    public static void save(Context c, List<Printer> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Printer p : list) arr.put(p.toJson());
            prefs(c).edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignored) { }
    }

    public static Printer find(Context c, String id) {
        if (id == null) return null;
        for (Printer p : load(c)) if (id.equals(p.id)) return p;
        return null;
    }

    public static void upsert(Context c, Printer p) {
        if (p == null || p.host == null || p.host.isEmpty()) return;
        List<Printer> list = load(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(p.id)) {
                Printer old = list.get(i);
                p.protocol = old.protocol;
                p.mono = old.mono;
                p.ippPath = old.ippPath;
                p.lprQueue = old.lprQueue;
                if (old.name != null && !old.name.isEmpty() && p.name != null && p.name.startsWith("طابعة عند")) p.name = old.name;
                list.set(i, p);
                save(c, list);
                return;
            }
        }
        list.add(p);
        save(c, list);
    }

    public static void remove(Context c, String id) {
        List<Printer> list = load(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) { list.remove(i); break; }
        }
        save(c, list);
        if (id.equals(selected(c))) prefs(c).edit().remove(KEY_SELECTED).apply();
    }

    public static String selected(Context c) {
        return prefs(c).getString(KEY_SELECTED, "");
    }

    public static void select(Context c, String id) {
        prefs(c).edit().putString(KEY_SELECTED, id == null ? "" : id).apply();
    }
}
