package com.deyvid.cuerpoespiritual;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/** Canales, recordatorios normales y la alarma fuerte de mediodía. */
public final class Notifier {
    public static final String CH_REMIND = "recordatorios";
    public static final String CH_ALARM = "alarma_derrota";
    public static final String CH_ALARM_SOFT = "alarma_suave";
    public static final String CH_ALARM_VIB = "alarma_vibrar";
    public static final int ID_REMIND = 10;
    public static final int ID_ALARM = 20;

    private Notifier() {}

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel r = new NotificationChannel(CH_REMIND, "Avisos de Pacho",
                NotificationManager.IMPORTANCE_HIGH);
        r.setDescription("Tareas, recordatorios y objetivos del día");
        r.enableVibration(true);
        nm.createNotificationChannel(r);

        NotificationChannel a = new NotificationChannel(CH_ALARM, "Alarmas con sonido",
                NotificationManager.IMPORTANCE_HIGH);
        a.setDescription("Tus alarmas y la de mediodía, con sonido");
        Uri alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (alarm == null) alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        a.setSound(alarm, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        a.enableVibration(true);
        a.setVibrationPattern(new long[]{0, 800, 400, 800, 400, 800});
        a.setBypassDnd(true);
        a.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(a);

        NotificationChannel soft = new NotificationChannel(CH_ALARM_SOFT, "Alarmas suaves",
                NotificationManager.IMPORTANCE_HIGH);
        soft.setDescription("Alarma con un tono tranquilo");
        soft.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        soft.enableVibration(true);
        soft.setVibrationPattern(new long[]{0, 500, 300, 500});
        soft.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(soft);

        NotificationChannel vib = new NotificationChannel(CH_ALARM_VIB, "Alarmas solo con vibración",
                NotificationManager.IMPORTANCE_HIGH);
        vib.setDescription("Alarma sin sonido, solo vibración");
        vib.setSound(null, null);
        vib.enableVibration(true);
        vib.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 600});
        vib.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(vib);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder builder(Context c, String channel) {
        if (Build.VERSION.SDK_INT >= 26) return new Notification.Builder(c, channel);
        return new Notification.Builder(c);
    }

    @SuppressWarnings("deprecation")
    public static void remind(Context c, String title, String text) {
        ensureChannels(c);
        Notification.Builder b = builder(c, CH_REMIND)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openApp(c))
                .setAutoCancel(true)
                .setColor(0xFF7FE3FF);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try { nm.notify(ID_REMIND, b.build()); } catch (SecurityException ignored) {}
    }

    private static PendingIntent action(Context c, String kind, int nid, String t, String x, String id) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.deyvid.cuerpoespiritual." + kind + "." + nid);
        i.putExtra("kind", kind).putExtra("nid", nid).putExtra("t", t).putExtra("x", x).putExtra("id", id);
        return PendingIntent.getBroadcast(c, nid, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Aviso de Pacho con botones: "Hecha" (si es una tarea) y "En 10 minutos". */
    @SuppressWarnings("deprecation")
    public static void pacho(Context c, String title, String text, String taskId) {
        ensureChannels(c);
        String key = taskId == null || taskId.isEmpty() ? text : taskId;
        int nid = 1000 + (key.hashCode() & 0xFFFFF);
        Notification.Builder b = builder(c, CH_REMIND)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Pacho · " + title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp(c))
                .setAutoCancel(true)
                .setColor(0xFF5BB8FF);
        if (taskId != null && !taskId.isEmpty())
            b.addAction(new Notification.Action.Builder(null, "Hecha", action(c, "hecha", nid, title, text, taskId)).build());
        if (!title.startsWith("En "))
            b.addAction(new Notification.Action.Builder(null, "En 10 minutos", action(c, "luego", nid, title, text, taskId)).build());
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        cancel(c, nid);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try { nm.notify(nid, b.build()); } catch (SecurityException ignored) {}
    }

    public static void cancel(Context c, int id) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id);
    }

    /** Alarma: notificación a pantalla completa + ventana encima de todas las apps. */
    @SuppressWarnings("deprecation")
    public static void fireAlarm(Context c) { fireAlarm(c, null, null, null); }

    /** Con titulo == null es la alarma de mediodía; si no, una alarma de Pacho. */
    @SuppressWarnings("deprecation")
    public static void fireAlarm(Context c, String pTitle, String pText, String taskId) {
        boolean own = pTitle != null;
        ensureChannels(c);
        Intent full = new Intent(c, AlarmActivity.class);
        full.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        if (own) full.putExtra("t", pTitle).putExtra("x", pText).putExtra("id", taskId);
        PendingIntent fullPi = PendingIntent.getActivity(c, own ? 3 : 2, full,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = own ? "Pacho · " + pTitle : "ALERTA: se acerca una derrota y un gran dolor";
        String text = own ? pText : "Es mediodía y no has cumplido ninguno de tus objetivos. Levántate y empieza ahora.";
        String mode = Store.alarmMode(c);
        String ch = "fuerte".equals(mode) ? CH_ALARM : "suave".equals(mode) ? CH_ALARM_SOFT : CH_ALARM_VIB;
        Notification.Builder b = builder(c, ch)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(fullPi, true)
                .setContentIntent(fullPi)
                .setAutoCancel(true)
                .setColor(own ? 0xFF5BB8FF : 0xFFFF4D5E);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_MAX)
                    .setDefaults("vibrar".equals(mode) ? Notification.DEFAULT_VIBRATE : Notification.DEFAULT_ALL);
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try { nm.notify(ID_ALARM, b.build()); } catch (SecurityException ignored) {}

        // Si el permiso "Mostrar sobre otras apps" está activo, la alerta salta encima de cualquier app.
        boolean overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
        if (overlay) {
            try { c.startActivity(full); } catch (Exception ignored) {}
        }
    }

    public static final int ID_MORNING = 30, ID_FOCUS = 31;
    private static final String CH_MORNING = "despertar", CH_FOCUS = "concentracion";

    /** Deja mi foto lista para cuando se encienda la pantalla. No suena, no vibra. */
    @SuppressWarnings("deprecation")
    static void morning(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH_MORNING, "Mi foto al despertar", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        Intent i = new Intent(c, MorningActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent p = PendingIntent.getActivity(c, 4, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String t = MorningActivity.config(c).optString("txt", "Buenos días");
        Notification.Builder b = builder(c, CH_MORNING).setSmallIcon(R.drawable.ic_stat).setContentTitle("Buenos días").setContentText(t)
                .setStyle(new Notification.BigTextStyle().bigText(t)).setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(p, true).setContentIntent(p).setAutoCancel(true).setColor(0xFF2D6CF0);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MAX);
        try { nm.notify(ID_MORNING, b.build()); } catch (SecurityException ignored) {}
        if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)) try { c.startActivity(i); } catch (Exception ignored) {}
    }

    /** Contador en la barra de notificaciones mientras dura la concentración. */
    @SuppressWarnings("deprecation")
    static void focus(Context c, long end, String label) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CH_FOCUS, "Modo concentración", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = builder(c, CH_FOCUS).setSmallIcon(R.drawable.ic_stat).setContentTitle("Modo concentración").setContentText(label)
                .setContentIntent(openApp(c)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(true).setWhen(end).setUsesChronometer(true).setColor(0xFF2D6CF0);
        if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(true);
        if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(Math.max(1000, end - System.currentTimeMillis() + 60000));
        try { nm.notify(ID_FOCUS, b.build()); } catch (SecurityException ignored) {}
    }

    public static void cancelAlarm(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancel(ID_ALARM);
    }
}
