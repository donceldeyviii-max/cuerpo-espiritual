package com.deyvid.cuerpoespiritual;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.lang.reflect.Field;
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "es-w400dp-h860dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class VistaTest {
    static void set(Class<?> k, Object o, String n, Object v) throws Exception { Field f = k.getDeclaredField(n); f.setAccessible(true); f.set(o, v); }
    static void calm(View v) { v.clearAnimation(); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) calm(((ViewGroup) v).getChildAt(i)); }
    void shot(Context c, int w, int h, String name) throws Exception {
        float d = c.getResources().getDisplayMetrics().density;
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int id = Shadows.shadowOf(m).createWidget(CuerpoWidget.class, R.layout.widget_cuerpo);
        Bundle o = new Bundle(); o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h); m.updateAppWidgetOptions(id, o);
        FrameLayout p = new FrameLayout(c);
        View v = CuerpoWidget.build(c, m, id, true).apply(c, p);
        p.addView(v, new FrameLayout.LayoutParams(-1, -1)); calm(p);
        int W = Math.round(w * d), H = Math.round(h * d);
        p.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY)); p.layout(0, 0, W, H);
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); p.draw(new Canvas(b));
        new File("/tmp/vista").mkdirs(); try (OutputStream s = new FileOutputStream("/tmp/vista/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, s); }
    }
    @Test public void vista() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US); java.util.Calendar k = java.util.Calendar.getInstance();
        String[] days = {"biblia,orar,coros", "biblia,vivencias,orar,coros", "biblia,vivencias,orar,meditacion,coros", "biblia,vivencias,orar,meditacion,coros,iglesia", "biblia,orar,coros", "biblia,orar,coros,iglesia", "biblia,orar"};
        for (String s : days) { Store.saveDay(c, f.format(k.getTime()), s); k.add(java.util.Calendar.DAY_OF_YEAR, -1); }
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        Store.saveBlob(c, "tareas", new JSONArray().put(new JSONObject().put("id", "a").put("d", Store.today()).put("h", h).put("t", "Leer la Biblia").put("c", "#5b8dff")).put(new JSONObject().put("id", "b").put("d", Store.today()).put("h", h == 23 ? 22 : h).put("t", "Llamar a mi mamá").put("c", "#3dff6e")).toString());
        shot(c, 340, 220, "sin_coros");
        String u = "content://media/external/audio/media/1";
        try (FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), "coros.json"))) { o.write(new JSONArray().put(new JSONObject().put("n", "03 - Alaba, alma mía, a Jehová.mp3").put("u", u).put("c", "").put("b", true)).toString().getBytes("UTF-8")); }
        set(Coros.class, null, "cache", null);
        File dir = new File(c.getCacheDir(), "caratulas2"); dir.mkdirs();
        Bitmap cv = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888); Canvas x = new Canvas(cv); Paint p = new Paint(); p.setShader(new LinearGradient(0, 0, 400, 400, 0xFF19B5C9, 0xFFD02BA8, Shader.TileMode.CLAMP)); x.drawPaint(p);
        try (FileOutputStream o = new FileOutputStream(new File(dir, Integer.toHexString(u.hashCode()) + ".jpg"))) { cv.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        shot(c, 340, 220, "pausa");
        MusicService s = Robolectric.buildService(MusicService.class).create().get(); set(MusicService.class, s, "playing", true);
        shot(c, 340, 220, "normal"); shot(c, 340, 310, "alto"); shot(c, 300, 180, "bajo"); shot(c, 300, 150, "minimo"); shot(c, 320, 200, "medio");
        Store.saveDay(c, Store.today(), "biblia"); shot(c, 340, 220, "rojo");
        Store.saveDay(c, Store.today(), "biblia,vivencias,orar,meditacion,coros,iglesia"); shot(c, 340, 220, "verde");
    }
}
