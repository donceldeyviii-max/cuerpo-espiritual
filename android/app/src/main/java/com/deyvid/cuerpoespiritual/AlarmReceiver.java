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
            case "tarea":
                String tx = intent.getStringExtra("texto");
                Notifier.remind(c, "Es hora de tu tarea", tx == null ? "Revisa tus tareas de esta hora." : tx);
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
}
