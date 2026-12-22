package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Explica para qué se usan los datos de salud (lo exige Health Connect). */
public class PrivacyActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        int p = Math.round(24 * getResources().getDisplayMetrics().density);
        t.setPadding(p, p * 2, p, p);
        t.setTextSize(17);
        t.setTextColor(0xFFEAF2FF);
        t.setBackgroundColor(0xFF061130);
        t.setText("Mi cuerpo espiritual lee tu ritmo cardíaco, tu oxígeno en la sangre y tus ejercicios solo para mostrártelos en la app.\n\nLos datos se quedan en este teléfono: no se envían ni se comparten con nadie. Puedes quitar el permiso cuando quieras en Health Connect.\n\nEs una guía personal, no un control médico.");
        setContentView(t);
    }
}
