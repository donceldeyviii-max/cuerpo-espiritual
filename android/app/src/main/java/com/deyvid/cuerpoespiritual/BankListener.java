package com.deyvid.cuerpoespiritual;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lee solo los avisos de bancos y billeteras (o SMS que nombran un banco) para anotar los gastos.
 * Guarda el valor, el lugar y el banco; nunca el mensaje. Nada sale del teléfono.
 */
public class BankListener extends NotificationListenerService {
    private static final Object LOCK = new Object();

    @Override
    public void onNotificationPosted(StatusBarNotification n) {
        try {
            String pkg = n.getPackageName();
            Notification x = n.getNotification();
            if (pkg == null || x == null || pkg.equals(getPackageName())) return;
            if ((x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle e = x.extras;
            CharSequence title = e.getCharSequence(Notification.EXTRA_TITLE), text = e.getCharSequence(Notification.EXTRA_TEXT),
                    big = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
            String body = big != null && (text == null || big.length() > text.length()) ? big.toString() : text == null ? "" : text.toString();
            String t = title == null ? "" : title.toString();
            boolean sms = pkg.equals(Telephony.Sms.getDefaultSmsPackage(this));
            String label = "";
            try { label = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception ignored) {}
            if (sms ? !Money.isBank(t + " " + body) : !Money.isBank(label + " " + pkg)) return;
            Money m = Money.parse(t + " " + body);
            if (m == null || m.income) return; // solo lo que descuentan; los ingresos se anotan a mano
            add(this, m, sms ? bankName(t + " " + body) : label.isEmpty() ? "Banco" : label, (pkg + body).hashCode());
        } catch (Exception ignored) {}
    }

    private static String bankName(String s) {
        String q = Money.plain(s);
        for (String b : new String[]{"Bancolombia", "Nequi", "Davivienda", "Daviplata", "Nubank", "RappiCard", "BBVA", "Falabella", "Scotiabank", "Lulo"})
            if (q.contains(b.toLowerCase(Locale.ROOT))) return b;
        return "SMS del banco";
    }

    static void add(Context c, Money m, String bank, int hash) throws Exception {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            // El mismo gasto puede llegar dos veces (app del banco y SMS): se anota una sola
            JSONArray seen = arr(Store.loadBlob(c, "vistos")), keep = new JSONArray();
            for (int i = 0; i < seen.length(); i++) {
                JSONObject s = seen.getJSONObject(i);
                long age = now - s.optLong("at");
                if (age > 600000L) continue;
                keep.put(s);
                if (s.optInt("h") == hash) return;
                if (age < 180000L && s.optLong("v") == m.amount && s.optBoolean("i") == m.income && !bank.equals(s.optString("b"))) return;
            }
            keep.put(new JSONObject().put("at", now).put("h", hash).put("v", m.amount).put("i", m.income).put("b", bank));
            Store.saveBlob(c, "vistos", keep.toString());
            JSONArray q = arr(Store.loadBlob(c, "bancarias"));
            q.put(new JSONObject().put("id", "b" + Long.toString(now, 36)).put("at", now).put("v", m.amount)
                    .put("i", m.income).put("r", m.cash).put("n", m.place).put("b", bank));
            Store.saveBlob(c, "bancarias", q.toString());
        }
        if (!m.income && !m.cash) budget(c, m.amount);
    }

    /** Avisa al llegar al 80 % y al 100 % del tope del mes. */
    private static void budget(Context c, long v) throws Exception {
        String raw = Store.loadBlob(c, "presupuesto");
        if (raw == null) return;
        JSONObject b = new JSONObject(raw);
        String month = new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
        long top = b.optLong("tope"), was = month.equals(b.optString("m")) ? b.optLong("g") : 0, is = was + v;
        Store.saveBlob(c, "presupuesto", b.put("m", month).put("g", is).toString());
        if (top <= 0) return;
        NumberFormat f = NumberFormat.getIntegerInstance(new Locale("es", "CO"));
        if (was <= top && is > top)
            Notifier.pacho(c, "Te pasaste del tope", "Llevas $" + f.format(is) + " este mes y tu tope es $" + f.format(top) + ".", "");
        else if (was < top * .8 && is >= top * .8)
            Notifier.pacho(c, "Cuida tus gastos", "Ya usaste el " + Math.round(is * 100.0 / top) + "% del tope. Te quedan $" + f.format(top - is) + ".", "");
    }

    private static JSONArray arr(String s) {
        try { return new JSONArray(s == null ? "[]" : s); } catch (Exception e) { return new JSONArray(); }
    }

    /** Entrega los movimientos nuevos a la app y vacía la lista. */
    static String take(Context c) {
        synchronized (LOCK) {
            String s = Store.loadBlob(c, "bancarias");
            Store.saveBlob(c, "bancarias", "[]");
            return s == null ? "[]" : s;
        }
    }
}
