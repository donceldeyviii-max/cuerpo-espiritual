package com.deyvid.cuerpoespiritual;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/** Programa los 5 avisos diarios: mañana, antes del mediodía, mediodía (alarma), tarde y noche. */
public final class Scheduler {
    public static final String[] KINDS = {"manana", "antes", "mediodia", "tarde", "noche"};
    private Scheduler() {}

    public static boolean canExact(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 31) return am.canScheduleExactAlarms();
        return true;
    }

    private static PendingIntent pi(Context c, String kind, int code) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.deyvid.cuerpoespiritual.AVISO." + kind);
        i.putExtra("kind", kind);
        return PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void setExact(Context c, long when, PendingIntent p, boolean alarmClock) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        try {
            if (canExact(c)) {
                if (alarmClock) {
                    Intent open = new Intent(c, MainActivity.class);
                    PendingIntent show = PendingIntent.getActivity(c, 99, open,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), p);
                } else if (Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, when, p);
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, when, p);
            }
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, when, p);
        }
    }

    public static void scheduleAll(Context c) {
        String[] t = Store.times(c).split(",");
        for (int k = 0; k < KINDS.length; k++) {
            String[] hm = t[k].trim().split(":");
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm[0]));
            cal.set(Calendar.MINUTE, Integer.parseInt(hm[1]));
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis() + 1000) cal.add(Calendar.DAY_OF_YEAR, 1);
            setExact(c, cal.getTimeInMillis(), pi(c, KINDS[k], 100 + k), k == 2);
        }
        scheduleNextTask(c);
        scheduleMorning(c);
    }

    /** Programa mi foto de la mañana a la hora elegida. */
    static void scheduleMorning(Context c) {
        org.json.JSONObject o = MorningActivity.config(c);
        PendingIntent p = pi(c, "despertar", 400);
        if (!o.optBoolean("on")) { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(p); return; }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, o.optInt("h", 4));
        cal.set(Calendar.MINUTE, o.optInt("m"));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 1000) cal.add(Calendar.DAY_OF_YEAR, 1);
        setExact(c, cal.getTimeInMillis(), p, false);
    }

    static void focus(Context c, long end, String label) {
        Store.saveBlob(c, "concentracion", label);
        setExact(c, end, pi(c, "foco", 401), false);
        Notifier.focus(c, end, label);
    }

    static void stopFocus(Context c) {
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c, "foco", 401));
        Notifier.cancel(c, Notifier.ID_FOCUS);
    }

    private static void addEvent(java.util.TreeMap<Long, org.json.JSONArray> map, long now, long when,
                                 String title, String text, boolean alarm, String taskId) throws org.json.JSONException {
        if (when <= now) return;
        org.json.JSONArray a = map.get(when);
        if (a == null) { a = new org.json.JSONArray(); map.put(when, a); }
        a.put(new org.json.JSONObject().put("t", title).put("x", text).put("a", alarm).put("id", taskId == null ? "" : taskId));
    }

    private static PendingIntent eventPi(Context c, String data) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.deyvid.cuerpoespiritual.TAREA");
        i.putExtra("kind", "eventos");
        i.putExtra("datos", data);
        return PendingIntent.getBroadcast(c, 300, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Programa el próximo aviso de Pacho: tareas (y 10 minutos antes), recordatorios y alarmas. */
    public static synchronized void scheduleNextTask(Context c) {
        long now = System.currentTimeMillis() + 1000;
        long pend = Store.pendingAt(c);
        if (pend > 0 && pend <= now && now - pend < 2 * 3600 * 1000L && Store.pendingData(c) != null) {
            // Ya era la hora pero el teléfono lo retrasó: que salga ahora mismo
            setExact(c, System.currentTimeMillis() + 1500, eventPi(c, Store.pendingData(c)), false);
            return;
        }
        java.util.TreeMap<Long, org.json.JSONArray> map = new java.util.TreeMap<>();
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US);
        boolean before = Store.pacho(c, "antes", true), loud = Store.pacho(c, "alarma", false);
        if (Store.pacho(c, "tareas", true)) {
            try {
                String raw = Store.loadBlob(c, "tareas");
                org.json.JSONArray a = new org.json.JSONArray(raw == null ? "[]" : raw);
                for (int k = 0; k < a.length(); k++) {
                    org.json.JSONObject t = a.optJSONObject(k);
                    if (t == null || t.optBoolean("ok", false) || t.optInt("h", -1) < 0) continue;
                    try {
                        long w = f.parse(t.optString("d") + " " + t.optInt("h") + ":00").getTime();
                        String x = t.optString("t", "Tarea"), id = t.optString("id", "");
                        addEvent(map, now, w, "Es hora de tu tarea", x, loud, id);
                        if (before) addEvent(map, now, w - 600000L, "En 10 minutos", x, false, id);
                    } catch (java.text.ParseException ignored) {}
                }
            } catch (Exception ignored) {}
        }
        try {
            String raw = Store.loadBlob(c, "recordatorios");
            org.json.JSONArray a = new org.json.JSONArray(raw == null ? "[]" : raw);
            for (int k = 0; k < a.length(); k++) {
                org.json.JSONObject r = a.optJSONObject(k);
                if (r == null || !r.optBoolean("on", true)) continue;
                boolean al = "alarma".equals(r.optString("k"));
                String title = al ? "Alarma" : "Recordatorio", x = r.optString("t", "");
                org.json.JSONArray days = r.optJSONArray("w");
                if (days == null || days.length() == 0) {
                    try {
                        addEvent(map, now, f.parse(r.optString("d") + " " + r.optInt("h") + ":" + r.optInt("m")).getTime(), title, x, al, null);
                    } catch (java.text.ParseException ignored) {}
                } else {
                    for (int n = 0; n < 8; n++) {
                        Calendar cal = Calendar.getInstance();
                        cal.add(Calendar.DAY_OF_YEAR, n);
                        cal.set(Calendar.HOUR_OF_DAY, r.optInt("h"));
                        cal.set(Calendar.MINUTE, r.optInt("m"));
                        cal.set(Calendar.SECOND, 0);
                        cal.set(Calendar.MILLISECOND, 0);
                        boolean match = false;
                        for (int q = 0; q < days.length(); q++)
                            if (days.optInt(q, -1) == cal.get(Calendar.DAY_OF_WEEK) - 1) match = true;
                        if (match && cal.getTimeInMillis() > now) {
                            addEvent(map, now, cal.getTimeInMillis(), title, x, al, null);
                            break;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        if (map.isEmpty()) {
            Store.setPending(c, 0, null);
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(eventPi(c, ""));
            return;
        }
        long at = map.firstKey();
        String data = map.get(at).toString();
        boolean anyAlarm = data.contains("\"a\":true");
        Store.setPending(c, at, data);
        setExact(c, at, eventPi(c, data), anyAlarm);
    }

    /** Repite un aviso dentro de 10 minutos. */
    public static void snooze(Context c, String title, String text, boolean alarm, String taskId) {
        try {
            String data = new org.json.JSONArray().put(new org.json.JSONObject().put("t", title).put("x", text)
                    .put("a", alarm).put("id", taskId == null ? "" : taskId)).toString();
            Intent i = new Intent(c, AlarmReceiver.class);
            int code = 5000 + ((title + text).hashCode() & 0xFFFF);
            i.setAction("com.deyvid.cuerpoespiritual.POSPUESTO." + code);
            i.putExtra("kind", "pospuesto");
            i.putExtra("datos", data);
            setExact(c, System.currentTimeMillis() + 600000L, PendingIntent.getBroadcast(c, code, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE), alarm);
        } catch (Exception ignored) {}
    }

    /** Alarma de prueba que suena en unos segundos. */
    public static void scheduleTest(Context c, int seconds) {
        setExact(c, System.currentTimeMillis() + seconds * 1000L, pi(c, "prueba", 200), false);
    }
}
