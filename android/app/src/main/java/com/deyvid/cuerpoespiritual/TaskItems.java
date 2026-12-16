package com.deyvid.cuerpoespiritual;

import android.content.Context;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** Tareas de hoy en el orden del cronograma, empezando por la de ahora (para el widget). */
final class TaskItems {
    private TaskItems() {}

    static final class Item {
        String when = "", title = "";
        int color = 0xFF5B8DFF, hour = -1;
        boolean done;
    }

    static List<Item> load(Context c) {
        List<Item> items = new ArrayList<>();
        String today = Store.today();
        int nowH = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        List<Item> tasks = new ArrayList<>();
        try {
            String raw = Store.loadBlob(c, "tareas");
            JSONArray a = new JSONArray(raw == null || raw.trim().isEmpty() ? "[]" : raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject t = a.optJSONObject(i);
                if (t == null || !today.equals(t.optString("d"))) continue;
                Item it = new Item();
                it.hour = t.optInt("h", -1);
                it.title = t.optString("t", "Tarea");
                it.done = t.optBoolean("ok", false);
                it.color = parse(t.optString("c", "#5b8dff"));
                tasks.add(it);
            }
        } catch (Exception ignored) {}

        Collections.sort(tasks, (x, y) -> Integer.compare(x.hour < 0 ? 99 : x.hour, y.hour < 0 ? 99 : y.hour));
        int start = 0;
        for (int i = 0; i < tasks.size(); i++) {
            Item t = tasks.get(i);
            if (!t.done && (t.hour < 0 || t.hour >= nowH)) { start = i; break; }
        }
        for (int i = 0; i < tasks.size(); i++) items.add(tasks.get((start + i) % tasks.size()));
        for (Item t : items) t.when = label(t, nowH);

        if (items.isEmpty()) {
            List<String> done = Store.doneOn(c, today);
            for (int i = 0; i < Store.IDS.length; i++) {
                if (done.contains(Store.IDS[i])) continue;
                Item it = new Item();
                it.title = cap(Store.NAMES[i]);
                it.when = "Te falta hoy";
                it.color = 0xFFFF6B7A;
                items.add(it);
            }
            if (items.isEmpty()) {
                Item it = new Item();
                it.title = "Cumpliste todo hoy";
                it.when = "Seguro";
                it.color = 0xFF3DFF6E;
                it.done = true;
                items.add(it);
            }
        }
        return items;
    }

    private static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static int parse(String hex) {
        try { return Color.parseColor(hex); } catch (Exception e) { return 0xFF5B8DFF; }
    }

    static String hourTxt(int h) {
        int x = h % 12 == 0 ? 12 : h % 12;
        return x + (h < 12 ? " a. m." : " p. m.");
    }

    private static String label(Item t, int nowH) {
        String base;
        if (t.hour < 0) base = "Sin hora";
        else if (t.hour == nowH) base = "Ahora · " + hourTxt(t.hour);
        else base = hourTxt(t.hour);
        if (t.done) return base + " · Hecha ✓";
        if (t.hour >= 0 && t.hour < nowH) return base + " · Atrasada";
        return base;
    }
}
