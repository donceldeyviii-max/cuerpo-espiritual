package com.deyvid.cuerpoespiritual;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Vuelve a programar los avisos al reiniciar el teléfono, actualizar la app o cambiar la hora. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Notifier.ensureChannels(c);
        Scheduler.scheduleAll(c);
        CuerpoWidget.refreshAll(c);
    }
}
