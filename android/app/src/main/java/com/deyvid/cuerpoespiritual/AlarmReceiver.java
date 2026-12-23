package com.deyvid.cuerpoespiritual;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Recibe cada aviso programado y decide qué mostrar según lo que llevas hoy. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String kind = intent.getStringExtra("kind");
        if (kind == null) kind = "";
        int done = Store.countToday(c);
        int total = Store.IDS.length;
        String missing = Store.missingToday(c);

        switch (kind) {
            case "prueba":
                Notifier.fireAlarm(c);
                break;
            case "eventos":
                Store.setPending(c, 0, null);
                deliver(c, intent.getStringExtra("datos"));
                break;
            case "pospuesto":
                deliver(c, intent.getStringExtra("datos"));
                break;
            case "hecha":
                Store.markTaskDone(c, intent.getStringExtra("id"));
                Notifier.cancel(c, intent.getIntExtra("nid", 0));
                CuerpoWidget.refreshAll(c);
                break;
            case "luego":
                Notifier.cancel(c, intent.getIntExtra("nid", 0));
                Scheduler.snooze(c, intent.getStringExtra("t"), intent.getStringExtra("x"), false, intent.getStringExtra("id"));
                break;
            case "despertar":
                if (!MorningActivity.seenToday(c)) Notifier.morning(c);
                break;
            case "foco":
                Notifier.cancel(c, Notifier.ID_FOCUS);
                // Con la app abierta el aviso lo da la misma pantalla del contador
                if (!MainActivity.visible) {
                    String f = Store.loadBlob(c, "concentracion");
                    Notifier.fireAlarm(c, "Terminó tu tiempo", f == null || f.isEmpty() ? "Concentración" : f, "");
                }
                break;
            case "manana":
                if (done < total) {
                    Notifier.remind(c, "Empieza el día con Dios",
                            "Hoy te espera: " + missing + ". Cada objetivo llena tu cuerpo de luz.");
                }
                break;
            case "antes":
                if (done == 0) {
                    Notifier.remind(c, "Falta poco para el mediodía",
                            "Aún no has cumplido ninguno de tus objetivos. Si llega el mediodía así, sonará la alarma: se acerca una derrota y un gran dolor.");
                }
                break;
            case "mediodia":
                if (done == 0) {
                    Notifier.fireAlarm(c);
                } else if (done < total) {
                    Notifier.remind(c, "Mediodía: vas " + done + " de " + total,
                            "Aún no estás protegido. Te falta: " + missing + ".");
                }
                break;
            case "tarde":
                if (done < total) {
                    Notifier.remind(c, "Alerta: estado débil",
                            "Llevas " + done + " de " + total + ". Te falta: " + missing + ".");
                }
                break;
            case "noche":
                if (done < total) {
                    Notifier.remind(c, done * 2 < total ? "Alerta: posible fracaso" : "Alerta: estado débil",
                            "Quedan pocas horas del día. Te falta: " + missing + ".");
                }
                break;
            default:
                break;
        }
        if (!"prueba".equals(kind)) Scheduler.scheduleAll(c);
    }

    private static void deliver(Context c, String data) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(data == null ? "[]" : data);
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject e = a.getJSONObject(i);
                String t = e.optString("t"), x = e.optString("x"), id = e.optString("id");
                if (!id.isEmpty() && Store.taskDone(c, id)) continue;
                if (e.optBoolean("a")) Notifier.fireAlarm(c, t, x, id);
                else Notifier.pacho(c, t, x, id);
            }
        } catch (Exception ignored) {}
    }
}
