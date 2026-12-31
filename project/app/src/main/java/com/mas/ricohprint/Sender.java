package com.mas.ricohprint;

import java.util.List;

/**
 * بيختار الطريق اللي بيشتغل على الماكينة ويبعت الـ PDF.
 * الترتيب في الوضع التلقائي: IPP ← 9100 خام ← LPR.
 */
public class Sender {

    public static class Result {
        public boolean ok;
        public String message = "";
        public String route = "";
    }

    public static Result send(Printer p, byte[] pdf, PrintOptions opt, Diag diag) {
        Result res = new Result();
        if (p == null) {
            res.message = "مفيش طابعة مختارة";
            return res;
        }
        if (pdf == null || pdf.length == 0) {
            res.message = "مفيش محتوى للطباعة";
            return res;
        }
        diag.add("الطابعة: " + p.label());
        diag.add("الملف: " + pdf.length + " بايت PDF، نسخ " + opt.copies
                + "، " + (opt.color ? "ألوان" : "أبيض وأسود")
                + "، " + opt.sides + "، " + opt.media);

        String proto = p.protocol == null ? "auto" : p.protocol;
        if ("ipp".equals(proto)) return ippOnly(p, pdf, opt, diag, res);
        if ("lpr".equals(proto)) return lprOnly(p, pdf, opt, diag, res);
        if ("raw".equals(proto)) return rawOnly(p, pdf, opt, diag, res);

        // تلقائي
        Ipp.Resp probe = Ipp.probe(p.host, p.ippPort, p.ippPath, 2500);
        if (probe != null && probe.ok()) {
            diag.add("IPP", probe.path + " ← " + probe.summary());
            String model = probe.first("printer-make-and-model");
            if (model != null) diag.add("الموديل", model);
            String fmt = pickFormat(probe, diag);
            if (fmt != null) {
                opt.documentFormat = fmt;
                Ipp.Resp jr = Ipp.printJob(p.host, p.ippPort, probe.path, opt, pdf, 6000);
                diag.add("IPP طباعة", jr.summary() + (jr.error.isEmpty() ? "" : " — " + jr.error));
                if (jr.ok()) {
                    res.ok = true;
                    res.route = "IPP";
                    res.message = "اتبعت عن طريق IPP على " + probe.path;
                    return res;
                }
            } else {
                diag.add("IPP", "الماكينة مش بتعلن PDF في document-format-supported");
            }
        } else {
            diag.add("IPP", probe == null ? "مفيش رد" : ("مفيش رد — " + probe.summary()));
        }

        Raw.Resp rr = Raw.send(p.host, p.rawPort, pdf, 8000);
        diag.add("9100", rr.ok ? rr.detail : rr.error);
        if (rr.ok) {
            res.ok = true;
            res.route = "9100";
            res.message = "اترسل على البورت 9100 (من غير تأكيد من الطابعة)";
            return res;
        }

        Lpr.Resp lr = Lpr.send(p.host, p.lprPort, p.lprQueue, opt.jobName, pdf, 8000);
        diag.add("LPR", lr.ok ? lr.detail : lr.error);
        if (lr.ok) {
            res.ok = true;
            res.route = "LPR";
            res.message = "اتسلم على LPR (" + p.lprQueue + ")";
            return res;
        }

        res.message = "التلات مسارات فشلت. لو الماكينة MP/Aficio قديمة: اتأكد إن PDF Direct Print أو AirPrint مفعّلين من إعدادات الطابعة، أو جرّب تحدد البروتوكول يدوي.";
        return res;
    }

    /** بيختار صيغة الإرسال من اللي الماكينة بتعلنه. */
    public static String pickFormat(Ipp.Resp probe, Diag diag) {
        List<String> formats = probe.all("document-format-supported");
        if (diag != null) diag.add("الصيغ المدعومة", formats.isEmpty() ? "مش معلنة" : join(formats));
        for (String f : formats) {
            if ("application/pdf".equalsIgnoreCase(f)) return "application/pdf";
        }
        for (String f : formats) {
            if ("application/octet-stream".equalsIgnoreCase(f)) return "application/octet-stream";
        }
        // مفيش إعلان خالص: كثير من ماكينات ريكو بتقبل PDF بدون إعلان
        if (formats.isEmpty()) return "application/pdf";
        return null;
    }

    private static Result ippOnly(Printer p, byte[] pdf, PrintOptions opt, Diag diag, Result res) {
        Ipp.Resp probe = Ipp.probe(p.host, p.ippPort, p.ippPath, 5000);
        String path = (probe != null && probe.ok()) ? probe.path : (p.ippPath == null || p.ippPath.isEmpty() ? "/ipp/print" : p.ippPath);
        if (probe != null && probe.ok()) {
            diag.add("IPP", path + " ← " + probe.summary());
            String fmt = pickFormat(probe, diag);
            if (fmt != null) opt.documentFormat = fmt;
        } else {
            diag.add("IPP", probe == null ? "مفيش رد على الخصائص، هجرب الطباعة على " + path : probe.summary());
        }
        Ipp.Resp jr = Ipp.printJob(p.host, p.ippPort, path, opt, pdf, 8000);
        diag.add("IPP طباعة", jr.summary() + (jr.error.isEmpty() ? "" : " — " + jr.error));
        if (jr.ok()) {
            res.ok = true;
            res.route = "IPP";
            res.message = "اتبعت عن طريق IPP على " + path;
        } else {
            res.message = "IPP رفض: " + jr.summary();
        }
        return res;
    }

    private static Result rawOnly(Printer p, byte[] pdf, PrintOptions opt, Diag diag, Result res) {
        Raw.Resp rr = Raw.send(p.host, p.rawPort, pdf, 10000);
        diag.add("9100", rr.ok ? rr.detail : rr.error);
        res.ok = rr.ok;
        res.route = "9100";
        res.message = rr.ok ? "اترسل على 9100" : rr.error;
        return res;
    }

    private static Result lprOnly(Printer p, byte[] pdf, PrintOptions opt, Diag diag, Result res) {
        Lpr.Resp lr = Lpr.send(p.host, p.lprPort, p.lprQueue, opt.jobName, pdf, 10000);
        diag.add("LPR", lr.ok ? lr.detail : lr.error);
        res.ok = lr.ok;
        res.route = "LPR";
        res.message = lr.ok ? lr.detail : lr.error;
        return res;
    }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(s);
        }
        return sb.toString();
    }
}
