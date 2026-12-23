package com.deyvid.cuerpoespiritual;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Widget de la pantalla de inicio: nivel de hoy, gráfica de 7 días y tareas una por una. */
public class CuerpoWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.deyvid.cuerpoespiritual.WIDGET_REFRESH";
    private static final String[] LETTERS = {"D", "L", "M", "X", "J", "V", "S"};

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
        try { scheduleNext(c); } catch (Throwable ignored) {}
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        update(c, m, id);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (ACTION_REFRESH.equals(i.getAction())) refreshAll(c);
    }

    @Override
    public void onDisabled(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(refreshIntent(c));
    }

    /** La app lo llama cuando cambian los objetivos o las tareas. */
    public static void refreshAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, CuerpoWidget.class));
            if (ids == null || ids.length == 0) return;
            for (int id : ids) update(c, m, id);
            scheduleNext(c);
        } catch (Exception ignored) {}
    }

    private static PendingIntent refreshIntent(Context c) {
        Intent i = new Intent(c, CuerpoWidget.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Se actualiza al empezar cada hora para que la tarea actual quede de primera. */
    private static void scheduleNext(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Calendar n = Calendar.getInstance();
        n.add(Calendar.HOUR_OF_DAY, 1);
        n.set(Calendar.MINUTE, 0);
        n.set(Calendar.SECOND, 5);
        n.set(Calendar.MILLISECOND, 0);
        am.set(AlarmManager.RTC, n.getTimeInMillis(), refreshIntent(c));
    }

    static int levelColor(int count) {
        if (count >= Store.IDS.length) return 0xFF3DFF6E;
        if (count * 2 >= Store.IDS.length) return 0xFFFFD23F;
        return 0xFFFF3B4E;
    }

    /** Nunca deja el widget roto: si algo falla, lo muestra sin la gráfica. */
    static void update(Context c, AppWidgetManager m, int id) {
        try {
            m.updateAppWidget(id, build(c, m, id, true));
        } catch (Throwable t) {
            try { m.updateAppWidget(id, build(c, m, id, false)); } catch (Throwable ignored) {}
        }
    }

    private static final int[] BODY = {R.drawable.cuerpo_0, R.drawable.cuerpo_1, R.drawable.cuerpo_2, R.drawable.cuerpo_3,
            R.drawable.cuerpo_4, R.drawable.cuerpo_5, R.drawable.cuerpo_6};

    /** Días seguidos con todos los objetivos cumplidos (hoy cuenta si ya está completo). */
    private static int streak(Context c) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar d = Calendar.getInstance();
        if (Store.doneOn(c, f.format(d.getTime())).size() < Store.IDS.length) d.add(Calendar.DAY_OF_YEAR, -1);
        int n = 0;
        while (n < 999 && Store.doneOn(c, f.format(d.getTime())).size() >= Store.IDS.length) { n++; d.add(Calendar.DAY_OF_YEAR, -1); }
        return n;
    }

    private static final int[] CHECK = {R.id.k_0, R.id.k_1, R.id.k_2, R.id.k_3, R.id.k_4, R.id.k_5};
    private static final int[] TILE = {R.drawable.tile_biblia, R.drawable.tile_vivencias, R.drawable.tile_orar, R.drawable.tile_meditacion, R.drawable.tile_coros, R.drawable.tile_iglesia};
    private static final int[] ICON = {R.drawable.g_biblia, R.drawable.g_vivencias, R.drawable.g_orar, R.drawable.g_meditacion, R.drawable.g_coros, R.drawable.g_iglesia};
    private static final int[] DEEP = {0xFF3F72F0, 0xFFF0802F, 0xFF1F9BD0, 0xFFE8476F, 0xFFCB3BB4, 0xFF16A899};
    private static final int[] SOFT = {0xFF8DBBFF, 0xFFFFC48A, 0xFF9BE4FA, 0xFFFFA3B4, 0xFFFFA5E8, 0xFF7FEAD6};
    private static final String[] WORDS = {"biblia", "vivencia", "\\bora(r|cion)\\b", "meditac|testimoni", "\\bcoros?\\b|alabanza", "iglesia|culto"};

    /** Objetivo al que se parece una tarea por su nombre, o -1. */
    private static int kind(String title) {
        String q = java.text.Normalizer.normalize(title == null ? "" : title, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        for (int i = 0; i < WORDS.length; i++) if (java.util.regex.Pattern.compile(WORDS[i]).matcher(q).find()) return i;
        return -1;
    }

    private static final int[] GOAL = {R.id.g_0, R.id.g_1, R.id.g_2, R.id.g_3, R.id.g_4, R.id.g_5};

    static RemoteViews build(Context c, AppWidgetManager m, int id, boolean withChart) {
        int count = Store.countToday(c);
        int total = Store.IDS.length;
        int pct = Math.round(count * 100f / total);
        int col = levelColor(count);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_cuerpo);
        v.setTextViewText(R.id.w_pct, pct + "%");
        v.setImageViewResource(R.id.w_body, BODY[Math.min(count, BODY.length - 1)]);
        int st = streak(c);
        v.setTextViewText(R.id.w_streak, st == 0 ? count + " de " + total + " objetivos" : st == 1 ? "1 día seguro" : st + " días seguros seguidos");
        String chip = count >= total ? "Seguro" : count * 2 >= total ? "Estado débil" : "Posible fracaso";
        boolean blink = count * 2 < total;
        v.setTextViewText(R.id.w_chip, chip);
        v.setTextViewText(R.id.w_chip2, chip);
        int ink = blink ? 0xFFFF8593 : col; // rojo más claro para que se lea sobre el fondo
        v.setTextColor(R.id.w_chip, ink);
        // Si no hay peligro las dos caras son iguales y no parpadea
        v.setTextColor(R.id.w_chip2, blink ? (ink & 0x00FFFFFF) | 0x59000000 : ink);
        v.setImageViewResource(R.id.w_glow, count >= total ? R.drawable.glow_verde : blink ? R.drawable.glow_rojo : R.drawable.glow_amarillo);
        java.util.List<String> done = Store.doneOn(c, Store.today());
        for (int i = 0; i < total; i++) {
            boolean ok = done.contains(Store.IDS[i]);
            v.setInt(GOAL[i], "setBackgroundResource", ok ? TILE[i] : R.drawable.goal_no);
            v.setInt(GOAL[i], "setColorFilter", ok ? Color.WHITE : SOFT[i]);
            v.setViewVisibility(CHECK[i], ok ? android.view.View.VISIBLE : android.view.View.GONE);
        }

        // Tamaño real del widget para dibujar la gráfica nítida
        Bundle o = m.getAppWidgetOptions(id);
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int hDp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (wDp <= 0) wDp = 300;
        if (hDp <= 0) hDp = 200;
        int chartWdp = Math.max(70, wDp - 24 - 86 - 12 - 98 - 6);
        boolean music = player(c, v);
        // La gráfica va siempre; si falta alto se quita primero la tarea y después los objetivos
        int room = hDp - 24 - (music ? 50 : 0);
        boolean tasks = room >= (music ? 46 + 36 + 46 : 118), goals = room >= 46 + 36;
        int chartHdp = Math.max(40, room - (tasks ? 46 : 0) - (goals ? 36 : 0));
        v.setViewVisibility(R.id.w_tasks, tasks ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setViewVisibility(R.id.w_goals, goals ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setViewVisibility(R.id.w_streak, chartHdp >= 78 ? android.view.View.VISIBLE : android.view.View.GONE);
        // Imagen pequeña (máx. ~100 mil píxeles) para no pasar el límite de memoria de los widgets
        chartHdp = Math.min(chartHdp, 260);
        float scale = (float) Math.min(d, Math.sqrt(100000.0 / (chartWdp * (double) chartHdp)));
        if (withChart) {
            Bitmap chart = drawChart(c, Math.round(chartWdp * scale), Math.round(chartHdp * scale), scale, col);
            v.setImageViewBitmap(R.id.w_chart, chart);
        }

        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pOpen = PendingIntent.getActivity(c, 11, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_root, pOpen);
        v.setOnClickPendingIntent(R.id.w_chart, pOpen);
        v.setOnClickPendingIntent(R.id.w_empty, pOpen);
        v.setOnClickPendingIntent(R.id.m_text, pOpen);
        // Tareas una por una: se agregan dentro del ViewFlipper (sin servicio, funciona en Xiaomi)
        v.removeAllViews(R.id.w_flip);
        java.util.List<TaskItems.Item> items = TaskItems.load(c);
        int n = Math.min(items.size(), 10);
        for (int i = 0; i < n; i++) {
            TaskItems.Item t = items.get(i);
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_task);
            r.setTextViewText(R.id.t_when, t.when);
            r.setTextViewText(R.id.t_title, t.title);
            int kind = kind(t.title);
            r.setInt(R.id.t_dot, "setColorFilter", kind < 0 ? t.color : DEEP[kind]);
            r.setImageViewResource(R.id.t_ic, kind < 0 ? R.drawable.g_tarea : ICON[kind]);
            if (kind < 0 && Color.luminance(t.color) > .5f) r.setInt(R.id.t_ic, "setColorFilter", 0xFF1B1036);
            r.setTextColor(R.id.t_when, t.done ? 0xFF3DFF6E : (t.when.contains("Atrasada") ? 0xFFFF8A95 : 0xFFB9CBFF));
            r.setTextColor(R.id.t_title, t.done ? 0xFF9FB3DA : Color.WHITE);
            r.setTextViewText(R.id.t_num, (i + 1) + "/" + n);
            r.setOnClickPendingIntent(R.id.t_root, pOpen);
            v.addView(R.id.w_flip, r);
        }
        v.setViewVisibility(R.id.w_empty, n == 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        Intent add = new Intent(c, AddTaskActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        // Micrófono: abre el dictado para crear una nota, un recordatorio o una tarea
        Intent mic = new Intent(c, DictaActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pMic = PendingIntent.getActivity(c, 14, mic, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_mic, pMic);
        v.setOnClickPendingIntent(R.id.w_mic2, pMic);
        // Va al lado del reproductor; sin coros, al lado del +
        v.setViewVisibility(R.id.w_mic2, music || !tasks ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setViewVisibility(R.id.w_mic, music ? android.view.View.GONE : android.view.View.VISIBLE);
        v.setViewVisibility(R.id.w_add, !music && wDp < 290 ? android.view.View.GONE : android.view.View.VISIBLE); // angosto: queda el micrófono, que también deja escribir
        v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 13, add, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        return v;
    }

    /** Carátula con esquinas redondeadas. */
    private static Bitmap round(Bitmap b) {
        int s = 108;
        Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        android.graphics.BitmapShader sh = new android.graphics.BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        float k = s / (float) Math.min(b.getWidth(), b.getHeight());
        m.setScale(k, k);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        new Canvas(o).drawRoundRect(0, 0, s, s, 36, 36, p);
        return o;
    }

    /** Fila del reproductor. Devuelve false (y queda oculta) si no hay coros en el teléfono. */
    private static boolean player(Context c, RemoteViews v) {
        org.json.JSONObject x = null;
        try { x = MusicService.now(c); } catch (Exception ignored) {}
        v.setViewVisibility(R.id.m_row, x == null ? android.view.View.GONE : android.view.View.VISIBLE);
        if (x == null) return false;
        boolean on = MusicService.isPlaying();
        String t = x.optString("t"), one = t + "      ♪      ";
        StringBuilder s = new StringBuilder(one);
        while (s.length() < 90) s.append(one); // llena la cinta para que no quede un hueco
        v.setTextViewText(R.id.m_t1, s);
        v.setTextViewText(R.id.m_t2, s);
        v.setTextViewText(R.id.m_still, t);
        v.setTextViewText(R.id.m_sub, (x.optInt("n") > 0 ? "Coro " + x.optInt("n") + " · " : "") + (on ? "Sonando" : "En pausa"));
        v.setViewVisibility(R.id.m_flip, on ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setViewVisibility(R.id.m_still, on ? android.view.View.GONE : android.view.View.VISIBLE);
        if (on) v.setDisplayedChild(R.id.m_flip, 1); // arranca a deslizar de una vez
        v.setImageViewResource(R.id.m_play, on ? R.drawable.m_pause : R.drawable.m_play);
        Bitmap b = null;
        try {
            byte[] art = Coros.cover(c, x.optInt("i", -1));
            if (art != null) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 2;
                b = android.graphics.BitmapFactory.decodeByteArray(art, 0, art.length, o);
            }
        } catch (Exception ignored) {}
        v.setViewVisibility(R.id.m_cover, b == null ? android.view.View.GONE : android.view.View.VISIBLE);
        if (b != null) v.setImageViewBitmap(R.id.m_cover, round(b));
        v.setOnClickPendingIntent(R.id.m_prev, MusicService.button(c, "prev", 71));
        v.setOnClickPendingIntent(R.id.m_play, MusicService.button(c, "toggle", 72));
        v.setOnClickPendingIntent(R.id.m_next, MusicService.button(c, "next", 73));
        return true;
    }

    /** Gráfica de pico de los últimos 7 días, con el estilo azul de la app. */
    static Bitmap drawChart(Context c, int w, int h, float s, int levelCol) {
        Bitmap b = Bitmap.createBitmap(Math.max(w, 10), Math.max(h, 10), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        float[] val = new float[7];
        String[] lab = new String[7];
        Calendar day = Calendar.getInstance();
        day.add(Calendar.DAY_OF_MONTH, -6);
        for (int i = 0; i < 7; i++) {
            val[i] = Store.doneOn(c, f.format(day.getTime())).size() / (float) Store.IDS.length;
            lab[i] = LETTERS[day.get(Calendar.DAY_OF_WEEK) - 1];
            day.add(Calendar.DAY_OF_MONTH, 1);
        }

        float left = 8 * s, right = w - 11 * s, top = 11 * s, bottom = h - 17 * s;
        if (bottom - top < 20 * s) top = Math.max(4 * s, bottom - 20 * s);

        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setColor(0x22A9C4FF);
        grid.setStrokeWidth(1 * s);
        for (int g = 0; g <= 2; g++) {
            float y = bottom - (bottom - top) * g / 2f;
            cv.drawLine(left, y, right, y, grid);
        }

        float[] xs = new float[7], ys = new float[7];
        for (int i = 0; i < 7; i++) {
            xs[i] = left + (right - left) * i / 6f;
            ys[i] = bottom - (bottom - top) * val[i];
        }
        Path line = new Path();
        line.moveTo(xs[0], ys[0]);
        for (int i = 1; i < 7; i++) line.lineTo(xs[i], ys[i]);
        Path area = new Path(line);
        area.lineTo(xs[6], bottom);
        area.lineTo(xs[0], bottom);
        area.close();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0, top, 0, bottom, 0x736FB0FF, 0x006FB0FF, Shader.TileMode.CLAMP));
        cv.drawPath(area, fill);

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeJoin(Paint.Join.ROUND);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeWidth(7 * s);
        glow.setColor(0x406FB0FF);
        cv.drawPath(line, glow);
        Paint ln = new Paint(glow);
        ln.setStrokeWidth(2.2f * s);
        ln.setColor(0xFFD3E4FF);
        cv.drawPath(line, ln);

        Paint dotF = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotF.setColor(0xFF17205A);
        Paint dotS = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotS.setStyle(Paint.Style.STROKE);
        dotS.setStrokeWidth(1.8f * s);
        dotS.setColor(0xFFD3E4FF);
        for (int i = 0; i < 6; i++) {
            cv.drawCircle(xs[i], ys[i], 3.2f * s, dotF);
            cv.drawCircle(xs[i], ys[i], 3.2f * s, dotS);
        }
        // Hoy: punto grande con el color del nivel
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setColor((levelCol & 0x00FFFFFF) | 0x40000000);
        cv.drawCircle(xs[6], ys[6], 9 * s, halo);
        Paint today = new Paint(Paint.ANTI_ALIAS_FLAG);
        today.setColor(levelCol);
        cv.drawCircle(xs[6], ys[6], 4.6f * s, today);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.6f * s);
        ring.setColor(Color.WHITE);
        cv.drawCircle(xs[6], ys[6], 4.6f * s, ring);

        Paint dl = new Paint(Paint.ANTI_ALIAS_FLAG);
        dl.setTextSize(10 * s);
        dl.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            dl.setColor(i == 6 ? Color.WHITE : 0xFF8FA6D8);
            dl.setTypeface(i == 6 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            cv.drawText(lab[i], xs[i], h - 5 * s, dl);
        }
        return b;
    }
}
