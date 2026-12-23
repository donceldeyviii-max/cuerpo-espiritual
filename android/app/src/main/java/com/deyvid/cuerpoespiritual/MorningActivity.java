package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Lo primero que se ve en la mañana: mi foto y mi mensaje. Espera detrás de la pantalla apagada, sin sonar ni encenderla. */
public class MorningActivity extends Activity {
    static final int PICK = 46;
    private static final String TEXT = "No sigas así. Pídele a Dios un cambio drástico.";

    static JSONObject config(Context c) {
        try { return new JSONObject(Store.loadBlob(c, "despertar")); } catch (Exception e) { return new JSONObject(); }
    }

    static File photo(Context c) { return new File(c.getFilesDir(), "despertar.jpg"); }

    static boolean seenToday(Context c) { return Store.today().equals(Store.loadBlob(c, "despertado")); }

    /** true si ya pasó la hora de hoy y todavía no se ha visto. */
    static boolean due(Context c) {
        JSONObject o = config(c);
        java.util.Calendar n = java.util.Calendar.getInstance();
        int now = n.get(java.util.Calendar.HOUR_OF_DAY) * 60 + n.get(java.util.Calendar.MINUTE), at = o.optInt("h", 4) * 60 + o.optInt("m");
        // Solo cuenta como mañana durante las 8 horas siguientes
        return o.optBoolean("on") && !seenToday(c) && now >= at && now < at + 480;
    }

    /** Guarda una copia reducida y ya enderezada de la foto elegida, dentro de la app. */
    @SuppressWarnings("deprecation")
    static boolean savePhoto(Context c, Uri u) {
        try {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            try (InputStream in = c.getContentResolver().openInputStream(u)) {
                byte[] k = new byte[65536];
                int n;
                while ((n = in.read(k)) > 0 && all.size() < 60000000) all.write(k, 0, n);
            }
            byte[] raw = all.toByteArray();
            Bitmap b = null;
            if (Build.VERSION.SDK_INT >= 28) try { // endereza la foto según cómo se tomó
                b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(raw)), (d, info, s) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    float k = 1600f / Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    if (k < 1) d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)), Math.max(1, Math.round(info.getSize().getHeight() * k)));
                });
            } catch (Exception ignored) {}
            if (b == null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1200) s *= 2;
                o.inJustDecodeBounds = false;
                o.inSampleSize = s;
                b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            }
            if (b == null) return false;
            try (FileOutputStream o = new FileOutputStream(photo(c))) { return b.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        } catch (Exception e) { return false; }
    }

    static String mini(Context c) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        Bitmap b = BitmapFactory.decodeFile(photo(c).getPath(), o);
        if (b == null) return "";
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 82, s);
        return android.util.Base64.encodeToString(s.toByteArray(), android.util.Base64.NO_WRAP);
    }

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(0xFF040A22);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        setContentView(view());
    }

    View view() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A669F, 0xFF050E15}));
        Bitmap b = BitmapFactory.decodeFile(photo(this).getPath());
        if (b != null) {
            ImageView img = new ImageView(this);
            img.setImageBitmap(b);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setContentDescription("Mi foto");
            root.addView(img, new FrameLayout.LayoutParams(-1, -1));
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(26), dp(150), dp(26), dp(34));
        box.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xFA040A22, 0xE0040A22, 0x00040A22}));

        TextView t = new TextView(this);
        t.setText(config(this).optString("txt", TEXT));
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setLetterSpacing(-0.02f);
        t.setLineSpacing(0, 1.04f);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(60));
        p.topMargin = dp(26);
        box.addView(button("Voy a orar", Color.WHITE, 0xFF0B1C44, v -> {
            if (Build.VERSION.SDK_INT >= 26) {
                KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                if (k != null && k.isKeyguardLocked()) k.requestDismissKeyguard(this, null);
            }
            done();
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        }), p);
        LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, dp(52));
        q.topMargin = dp(8);
        box.addView(button("Cerrar", 0x26FFFFFF, Color.WHITE, v -> { done(); finish(); }), q);
        root.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        return root;
    }

    private TextView button(String s, int bg, int ink, View.OnClickListener l) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(ink);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(20));
        v.setBackground(g);
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(l);
        return v;
    }

    /** Probarla desde la app no cuenta como la de la mañana. */
    private void done() {
        if (!getIntent().getBooleanExtra("prueba", false)) Store.saveBlob(this, "despertado", Store.today());
        Notifier.cancel(this, Notifier.ID_MORNING);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isInteractive()) { done(); finish(); }
    }

    @Override
    public void onBackPressed() { done(); finish(); }
}
