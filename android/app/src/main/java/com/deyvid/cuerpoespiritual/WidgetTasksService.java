package com.deyvid.cuerpoespiritual;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** Entrega al widget las tareas de hoy en el orden del cronograma, empezando por la de ahora. */
public class WidgetTasksService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    static final class Item {
        String when, title;
        int color, hour;
        boolean done;
    }

    static final class Factory implements RemoteViewsFactory {
        private final Context c;
        private final List<Item> items = new ArrayList<>();

        Factory(Context c) { this.c = c; }

        @Override public void onCreate() {}
        @Override public void onDestroy() { items.clear(); }

        @Override
        public void onDataSetChanged() {
            items.clear();
            String today = Store.today();
            int nowH = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            List<Item> tasks = new ArrayList<>();
            try {
                String raw = Store.loadBlob(c, "tareas");
                JSONArray a = new JSONArray(raw == null || raw.isEmpty() ? "[]" : raw);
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

            // Orden del cronograma: por hora; las que no tienen hora al final
            Collections.sort(tasks, (x, y) -> Integer.compare(x.hour < 0 ? 99 : x.hour, y.hour < 0 ? 99 : y.hour));
            // Empezar por la tarea pendiente de ahora (o la siguiente)
            int start = 0;
            for (int i = 0; i < tasks.size(); i++) {
                Item t = tasks.get(i);
                if (!t.done && (t.hour < 0 || t.hour >= nowH)) { start = i; break; }
            }
            for (int i = 0; i < tasks.size(); i++) items.add(tasks.get((start + i) % tasks.size()));
            for (Item t : items) t.when = label(t, nowH);

            // Sin tareas: mostrar los objetivos espirituales que faltan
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
        }

        private static String cap(String s) {
            return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
        }

        private static int parse(String hex) {
            try { return Color.parseColor(hex); } catch (Exception e) { return 0xFF5B8DFF; }
        }

        private static String hourTxt(int h) {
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

        @Override public int getCount() { return items.size(); }

        @Override
        public RemoteViews getViewAt(int pos) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_task);
            if (pos < 0 || pos >= items.size()) return v;
            Item t = items.get(pos);
            v.setTextViewText(R.id.t_when, t.when);
            v.setTextViewText(R.id.t_title, t.title);
            v.setTextColor(R.id.t_dot, t.color);
            v.setTextColor(R.id.t_when, t.done ? 0xFF3DFF6E : (t.when.contains("Atrasada") ? 0xFFFF8A95 : 0xFF8FB2FF));
            v.setTextColor(R.id.t_title, t.done ? 0xFF9FB3DA : Color.WHITE);
            v.setTextViewText(R.id.t_num, (pos + 1) + "/" + items.size());
            v.setOnClickFillInIntent(R.id.t_root, new Intent());
            return v;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
