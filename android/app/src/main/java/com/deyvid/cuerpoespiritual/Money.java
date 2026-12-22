package com.deyvid.cuerpoespiritual;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Entiende los avisos del banco: cuánto fue, si entró o salió y dónde. No guarda el mensaje. */
final class Money {
    long amount;
    boolean income;
    /** Retiro en cajero: la plata pasa del banco a efectivo. */
    boolean cash;
    String place = "";

    private static final Pattern BANK = Pattern.compile("nequi|bancolombia|davivienda|daviplata|nubank|\\bnu\\b|com\\.nu\\.|rappi|lulo|bbva|banco|scotiabank|colpatria|itau|falabella|uala|movii|\\bdale\\b|powwi|av ?villas|caja social|coopcentral|wallet|tarjeta|bold");
    private static final Pattern VALUE = Pattern.compile("(?:\\$|\\bcop\\b)\\s?(\\d[\\d.,]*)|(\\d[\\d.,]*)\\s?(?:cop|pesos)\\b");
    private static final Pattern OUT = Pattern.compile("compraste|compra\\b|pagaste|\\bpago\\b|gastaste|transferiste|transferencia (?:a|enviada|realizada|exitosa)|enviaste|envio de|retiraste|retiro|sacaste|debito|cobro");
    private static final Pattern IN = Pattern.compile("recibiste|recibido|recibida|te envi|te transfiri|te lleg|te consign|consignacion|abono|deposito|nomina|te pag|ingreso de|devolucion|reembolso");
    private static final Pattern NOT = Pattern.compile("rechaz|declin|no fue (?:exitos|posible|aprob)|no se pudo|fallid|preaprob|pre-aprob|cupo|descuento|cashback|gana(?:r|te)?\\b|sorteo|oferta|promo|solicita|pide tu|clave|codigo|vence|proximo pago|recuerda|paga tu|por pagar|pago minimo|pendiente de pago|extracto|factura (?:lista|disponible)|hasta \\$|desde \\$|te presta|prestamo de|quiere cobrarte|te esta cobrando|solicitud de");

    static String plain(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    static boolean isBank(String s) { return BANK.matcher(plain(s)).find(); }

    /** "$25.000", "$25,000.00", "$25.000,50" y "25000" dan el mismo valor en pesos. */
    static long value(String raw) {
        String s = raw.replaceAll("[.,]+$", "");
        Matcher m = Pattern.compile("^(.*\\d)[.,](\\d{1,2})$").matcher(s);
        if (m.find()) s = m.group(1);
        s = s.replaceAll("[.,]", "");
        if (s.isEmpty() || s.length() > 10) return 0;
        return Long.parseLong(s);
    }

    static Money parse(String text) {
        String src = text == null ? "" : text.replaceAll("\\s+", " ").trim(), q = plain(src);
        if (NOT.matcher(q).find()) return null;
        Matcher v = VALUE.matcher(q);
        if (!v.find()) return null;
        long n = value(v.group(1) != null ? v.group(1) : v.group(2));
        if (n < 100) return null;
        Matcher o = OUT.matcher(q), i = IN.matcher(q);
        int po = o.find() ? o.start() : -1, pi = i.find() ? i.start() : -1;
        if (po < 0 && pi < 0) return null;
        Money r = new Money();
        r.amount = n;
        r.cash = Pattern.compile("\\bretir|sacaste").matcher(q).find();
        r.income = pi >= 0 && (po < 0 || pi < po || q.contains("pago recibido"));
        Matcher p = Pattern.compile(r.income ? "\\bde ([a-z0-9][a-z0-9 .&*'-]{2,40})" : "\\b(?:en|a) (?!la\\b|las\\b|el\\b|tu\\b|traves\\b|nombre\\b)([a-z0-9][a-z0-9 .&*'-]{2,40})").matcher(q);
        int from = r.income ? Math.max(pi, 0) : v.end();
        while (p.find(from)) {
            String x = p.group(1).split(" (?:el|con|desde|por|hoy|a las|en|tu|su|fue|de tu|t\\.|tarj)\\b|\\. |\\.$|\\*\\d")[0].replaceAll("( aprobada| exitosa| \\d{1,2})$", "").trim();
            if (x.length() >= 3 && !x.matches("[\\d .,-]+.*")) { r.place = title(x); break; }
            from = p.end();
            if (from >= q.length()) break;
        }
        return r;
    }

    private static String title(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.length() > 30 ? b.substring(0, 30).trim() : b.toString();
    }
}
