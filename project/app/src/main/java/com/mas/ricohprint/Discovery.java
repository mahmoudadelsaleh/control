package com.mas.ricohprint;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * اكتشاف الطابعات: mDNS (AirPrint/IPP و LPD و 9100) + مسح للشبكة المحلية
 * على أي واجهة (واي فاي أو إيثرنت).
 */
public class Discovery {

    public interface Listener {
        void onFound(Printer p);
        void onStatus(String msg);
        void onDone();
    }

    private static final String[] TYPES = {"_ipp._tcp", "_pdl-datastream._tcp", "_printer._tcp"};

    private final Context ctx;
    private final Set<String> seen = Collections.synchronizedSet(new LinkedHashSet<String>());
    private final List<NsdManager.DiscoveryListener> listeners = new ArrayList<>();
    private NsdManager nsd;
    private WifiManager.MulticastLock lock;
    private ExecutorService resolver;
    private ExecutorService pool;
    private volatile boolean running;
    private Listener listener;

    public Discovery(Context c) {
        this.ctx = c.getApplicationContext();
    }

    public void start(Listener l) {
        if (running) return;
        running = true;
        listener = l;
        resolver = Executors.newSingleThreadExecutor();
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                lock = wm.createMulticastLock("ricohprint");
                lock.setReferenceCounted(false);
                lock.acquire();
            }
        } catch (Throwable ignored) { }

        status("ببدأ البحث التلقائي…");
        startMdns();
        scanLan();
    }

    public void stop() {
        running = false;
        if (nsd != null) {
            for (NsdManager.DiscoveryListener l : listeners) {
                try { nsd.stopServiceDiscovery(l); } catch (Throwable ignored) { }
            }
        }
        listeners.clear();
        if (resolver != null) resolver.shutdownNow();
        if (pool != null) pool.shutdownNow();
        if (lock != null) {
            try { lock.release(); } catch (Throwable ignored) { }
            lock = null;
        }
    }

    // ---------- mDNS ----------

    private void startMdns() {
        try {
            nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
            if (nsd == null) { status("خدمة الاكتشاف مش موجودة على الجهاز"); return; }
            for (final String type : TYPES) {
                NsdManager.DiscoveryListener dl = new NsdManager.DiscoveryListener() {
                    @Override public void onStartDiscoveryFailed(String s, int e) { status("mDNS " + s + " فشل (" + e + ")"); }
                    @Override public void onStopDiscoveryFailed(String s, int e) { }
                    @Override public void onDiscoveryStarted(String s) { status("mDNS شغال على " + s); }
                    @Override public void onDiscoveryStopped(String s) { }
                    @Override public void onServiceFound(NsdServiceInfo info) { resolve(type, info); }
                    @Override public void onServiceLost(NsdServiceInfo info) { }
                };
                listeners.add(dl);
                nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, dl);
            }
        } catch (Throwable t) {
            status("mDNS مش شغال: " + t.getMessage());
        }
    }

    private void resolve(final String type, final NsdServiceInfo info) {
        if (resolver == null || !running) return;
        try {
            resolver.execute(new Runnable() {
                @Override public void run() {
                    try {
                        nsd.resolveService(info, new NsdManager.ResolveListener() {
                            @Override public void onResolveFailed(NsdServiceInfo i, int e) { }
                            @Override public void onServiceResolved(NsdServiceInfo i) {
                                try {
                                    InetAddress a = i.getHost();
                                    if (a == null) return;
                                    String ip = a.getHostAddress();
                                    if (ip == null || ip.contains(":")) return;
                                    String name = i.getServiceName();
                                    if (name != null && name.contains(" @")) name = name.substring(0, name.indexOf(" @"));
                                    Printer p = new Printer(name, ip);
                                    if (type.startsWith("_ipp")) {
                                        p.ippPort = i.getPort() > 0 ? i.getPort() : 631;
                                    } else if (type.startsWith("_pdl")) {
                                        p.rawPort = i.getPort() > 0 ? i.getPort() : 9100;
                                    } else {
                                        p.lprPort = i.getPort() > 0 ? i.getPort() : 515;
                                    }
                                    emit(p, "mDNS " + type + " → " + name + " (" + ip + ")");
                                } catch (Throwable ignored) { }
                            }
                        });
                    } catch (Throwable ignored) { }
                    try { Thread.sleep(150); } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    // ---------- مسح الشبكة ----------

    private void scanLan() {
        final List<String> prefixes = prefixes();
        if (prefixes.isEmpty()) { status("مش لاقي شبكة على الجهاز"); finish(); return; }
        status("بمسح الشبكة: " + prefixes.size() + " نطاق");
        pool = Executors.newFixedThreadPool(32);
        final AtomicInteger counter = new AtomicInteger();
        final int total = prefixes.size() * 254;
        for (final String prefix : prefixes) {
            for (int i = 1; i <= 254; i++) {
                final String ip = prefix + i;
                try {
                    pool.execute(new Runnable() {
                        @Override public void run() {
                            if (!running) return;
                            int port = probe(ip);
                            if (port > 0) {
                                Printer p = new Printer("طابعة عند " + ip, ip);
                                if (port == 631) p.ippPort = 631;
                                if (port == 515) p.lprPort = 515;
                                if (port == 9100) p.rawPort = 9100;
                                emit(p, "مسح الشبكة → " + ip + " (بورت " + port + ")");
                            }
                            counter.incrementAndGet();
                        }
                    });
                } catch (Throwable ignored) { }
            }
        }
        try { pool.shutdown(); } catch (Throwable ignored) { }
        new Thread(new Runnable() {
            @Override public void run() {
                while (running && pool != null && !pool.isTerminated()) {
                    try { Thread.sleep(300); } catch (Throwable ignored) { }
                }
                if (running) finish();
            }
        }).start();
    }

    private int probe(String ip) {
        int[] ports = {9100, 631, 515};
        for (int port : ports) {
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(ip, port), 280);
                return port;
            } catch (Throwable ignored) {
            } finally {
                try { s.close(); } catch (Throwable ignored) { }
            }
        }
        return 0;
    }

    private List<String> prefixes() {
        Set<String> out = new LinkedHashSet<>();
        // الطريقة الرسمية: عناوين الشبكة الحالية من ConnectivityManager
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                for (Network n : cm.getAllNetworks()) {
                    LinkProperties lp = cm.getLinkProperties(n);
                    if (lp == null) continue;
                    for (LinkAddress la : lp.getLinkAddresses()) {
                        InetAddress a = la.getAddress();
                        if (!(a instanceof Inet4Address)) continue;
                        String h = a.getHostAddress();
                        if (h == null) continue;
                        String[] parts = h.split("\\.");
                        if (parts.length == 4) out.add(parts[0] + "." + parts[1] + "." + parts[2] + ".");
                    }
                }
            }
        } catch (Throwable ignored) { }
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (!(a instanceof Inet4Address)) continue;
                    String h = a.getHostAddress();
                    if (h == null) continue;
                    String[] parts = h.split("\\.");
                    if (parts.length != 4) continue;
                    out.add(parts[0] + "." + parts[1] + "." + parts[2] + ".");
                }
            }
        } catch (Throwable ignored) { }
        return new ArrayList<>(out);
    }

    private void emit(Printer p, String why) {
        if (p == null || p.host == null || p.host.isEmpty()) return;
        if (!seen.add(p.host)) return;
        if (listener != null) {
            status(why);
            listener.onFound(p);
        }
    }

    private void status(String s) {
        if (listener != null) listener.onStatus(s);
    }

    private void finish() {
        if (listener != null) listener.onDone();
    }
}
