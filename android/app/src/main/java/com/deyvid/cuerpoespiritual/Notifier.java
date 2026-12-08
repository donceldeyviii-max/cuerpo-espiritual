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
        NotificationChannel r = new NotificationChannel(CH_REMIND, "Recordatorios del día",
                NotificationManager.IMPORTANCE_HIGH);
        r.setDescription("Avisos para leer la Biblia, orar, meditar, escuchar coros e ir a la iglesia");
        r.enableVibration(true);
        nm.createNotificationChannel(r);

        NotificationChannel a = new NotificationChannel(CH_ALARM, "Alarma de mediodía",
                NotificationManager.IMPORTANCE_HIGH);
        a.setDescription("Alarma con sonido cuando llega el mediodía y no has cumplido ningún objetivo");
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

        NotificationChannel soft = new NotificationChannel(CH_ALARM_SOFT, "Alarma de mediodía (suave)",
                NotificationManager.IMPORTANCE_HIGH);
        soft.setDescription("Alarma con un tono tranquilo");
        soft.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        soft.enableVibration(true);
        soft.setVibrationPattern(new long[]{0, 500, 300, 500});
        soft.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(soft);

        NotificationChannel vib = new NotificationChannel(CH_ALARM_VIB, "Alarma de mediodía (solo vibración)",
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

    /** Alarma: notificación a pantalla completa + ventana encima de todas las apps. */
    @SuppressWarnings("deprecation")
    public static void fireAlarm(Context c) {
        ensureChannels(c);
        Intent full = new Intent(c, AlarmActivity.class);
        full.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(c, 2, full,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = "ALERTA: se acerca una derrota y un gran dolor";
        String text = "Es mediodía y no has cumplido ninguno de tus objetivos. Levántate y empieza ahora.";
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
                .setColor(0xFFFF4D5E);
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

    public static void cancelAlarm(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancel(ID_ALARM);
    }
}
