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
    }

    /** Programa el aviso de la próxima tarea con hora (solo una a la vez). */
    public static void scheduleNextTask(Context c) {
        try {
            String raw = Store.loadBlob(c, "tareas");
            Intent i = new Intent(c, AlarmReceiver.class);
            i.setAction("com.deyvid.cuerpoespiritual.TAREA");
            long best = Long.MAX_VALUE;
            String text = null;
            if (raw != null) {
                org.json.JSONArray a = new org.json.JSONArray(raw);
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH", java.util.Locale.US);
                long now = System.currentTimeMillis() + 1000;
                for (int k = 0; k < a.length(); k++) {
                    org.json.JSONObject t = a.getJSONObject(k);
                    int h = t.optInt("h", -1);
                    if (h < 0 || t.optBoolean("ok", false)) continue;
                    java.util.Date d = f.parse(t.optString("d", "") + " " + (h < 10 ? "0" : "") + h);
                    if (d == null) continue;
                    long w = d.getTime();
                    if (w > now && w < best) { best = w; text = t.optString("t", "Tarea"); }
                }
            }
            if (text == null) {
                AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
                am.cancel(PendingIntent.getBroadcast(c, 300, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                return;
            }
            i.putExtra("kind", "tarea");
            i.putExtra("texto", text);
            setExact(c, best, PendingIntent.getBroadcast(c, 300, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE), false);
        } catch (Exception ignored) {}
    }

    /** Alarma de prueba que suena en unos segundos. */
    public static void scheduleTest(Context c, int seconds) {
        setExact(c, System.currentTimeMillis() + seconds * 1000L, pi(c, "prueba", 200), false);
    }
}
