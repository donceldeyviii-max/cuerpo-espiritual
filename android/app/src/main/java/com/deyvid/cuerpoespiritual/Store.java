package com.deyvid.cuerpoespiritual;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Guarda el progreso de cada día y los horarios de los recordatorios. */
public final class Store {
    public static final String[] IDS = {"biblia", "vivencias", "orar", "meditacion", "coros", "iglesia"};
    public static final String[] NAMES = {"leer la Biblia", "leer el libro de vivencias", "orar", "ver meditaciones o testimonios", "escuchar coros", "ir a la iglesia"};
    public static final String DEFAULT_TIMES = "07:00,11:00,12:00,18:00,21:00";

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("cuerpo", Context.MODE_PRIVATE);
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static void saveDay(Context c, String key, String csv) {
        prefs(c).edit().putString("d_" + key, csv == null ? "" : csv).apply();
    }

    public static List<String> doneOn(Context c, String key) {
        String s = prefs(c).getString("d_" + key, "");
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String id : s.split(",")) {
            for (String known : IDS) {
                if (known.equals(id.trim()) && !out.contains(known)) out.add(known);
            }
        }
        return out;
    }

    public static int countToday(Context c) {
        return doneOn(c, today()).size();
    }

    /** Nombres de los objetivos que faltan hoy, separados por comas. */
    public static String missingToday(Context c) {
        List<String> done = doneOn(c, today());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < IDS.length; i++) {
            if (!done.contains(IDS[i])) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(NAMES[i]);
            }
        }
        return sb.toString();
    }

    public static String allDaysJson(Context c) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
                String k = e.getKey();
                if (!k.startsWith("d_")) continue;
                String day = k.substring(2);
                JSONArray arr = new JSONArray();
                for (String id : doneOn(c, day)) arr.put(id);
                o.put(day, arr);
            }
        } catch (Exception ignored) {}
        return o.toString();
    }

    /** Listas guardadas por la página: "tareas" y "proyectos" (JSON). */
    public static void saveBlob(Context c, String key, String json) {
        if (key == null || !key.matches("^[a-z]{3,20}$") || json == null || json.length() > 400000) return;
        prefs(c).edit().putString("b_" + key, json).apply();
    }

    public static String loadBlob(Context c, String key) {
        if (key == null || !key.matches("^[a-z]{3,20}$")) return null;
        return prefs(c).getString("b_" + key, null);
    }

    /** Tipo de alarma: "vibrar" (por defecto), "suave" o "fuerte". */
    public static String alarmMode(Context c) {
        String m = prefs(c).getString("alarmMode", "vibrar");
        return "suave".equals(m) || "fuerte".equals(m) ? m : "vibrar";
    }

    public static void setAlarmMode(Context c, String m) {
        if ("vibrar".equals(m) || "suave".equals(m) || "fuerte".equals(m)) {
            prefs(c).edit().putString("alarmMode", m).apply();
        }
    }

    public static String times(Context c) {
        String t = prefs(c).getString("times", DEFAULT_TIMES);
        if (t == null) return DEFAULT_TIMES;
        String[] p = t.split(",");
        if (p.length == 4) return p[0] + ",11:00," + p[1] + "," + p[2] + "," + p[3];
        return p.length == 5 ? t : DEFAULT_TIMES;
    }

    public static void setTimes(Context c, String csv) {
        if (csv == null) return;
        String[] parts = csv.split(",");
        if (parts.length != 5) return;
        for (String p : parts) {
            if (!p.trim().matches("^([01]\\d|2[0-3]):[0-5]\\d$")) return;
        }
        prefs(c).edit().putString("times", csv.trim()).apply();
    }
}
