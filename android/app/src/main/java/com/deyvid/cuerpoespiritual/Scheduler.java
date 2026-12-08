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
    }

    /** Alarma de prueba que suena en unos segundos. */
    public static void scheduleTest(Context c, int seconds) {
        setExact(c, System.currentTimeMillis() + seconds * 1000L, pi(c, "prueba", 200), false);
    }
}
