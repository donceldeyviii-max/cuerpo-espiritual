package com.deyvid.cuerpoespiritual;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pantalla roja que salta encima de todo con sonido de alarma y vibración. */
public class AlarmActivity extends Activity {
    private MediaPlayer player;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String pT = getIntent().getStringExtra("t"), pX = getIntent().getStringExtra("x"), pId = getIntent().getStringExtra("id");
        final boolean own = pT != null;
        final int accent = Color.parseColor(own ? "#7fd0ff" : "#ff4d5e"), soft = Color.parseColor(own ? "#a9dcff" : "#ff9aa4");
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.setStatusBarColor(Color.parseColor(own ? "#0d4a9e" : "#2a0610"));
        w.setNavigationBarColor(Color.parseColor(own ? "#030a1e" : "#12030a"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(40), dp(28), dp(40));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                own ? new int[]{Color.parseColor("#0d4a9e"), Color.parseColor("#061a4a"), Color.parseColor("#030a1e")}
                        : new int[]{Color.parseColor("#5a0b1a"), Color.parseColor("#2a0610"), Color.parseColor("#12030a")});
        root.setBackground(bg);

        TextView icon = new TextView(this);
        icon.setText("!");
        icon.setTextColor(Color.parseColor("#12030a"));
        icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 64);
        icon.setTypeface(Typeface.DEFAULT_BOLD);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(accent);
        icon.setBackground(circle);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(120), dp(120));
        ip.bottomMargin = dp(28);
        root.addView(icon, ip);

        TextView label = new TextView(this);
        label.setText(own ? "PACHO TE AVISA" : "ALERTA DE MEDIODÍA");
        label.setTextColor(soft);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setLetterSpacing(0.12f);
        label.setGravity(Gravity.CENTER);
        root.addView(label);

        TextView title = new TextView(this);
        title.setText(own ? pX : "Se acerca una derrota\ny un gran dolor");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        title.setLineSpacing(0, 1.05f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(12);
        root.addView(title, tp);

        TextView msg = new TextView(this);
        msg.setText(own ? pT + " · " + android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date()) : "Es mediodía y no has cumplido ninguno de tus objetivos: leer la Biblia, leer el libro de vivencias, orar, ver meditaciones o testimonios, escuchar coros e ir a la iglesia.");
        msg.setTextColor(Color.parseColor(own ? "#d5ebff" : "#ffd5da"));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        msg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = dp(18);
        mp.bottomMargin = dp(40);
        root.addView(msg, mp);

        Button go = new Button(this);
        go.setText(own ? "Listo" : "Empezar ahora");
        go.setAllCaps(false);
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setTextColor(Color.parseColor("#12030a"));
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(accent);
        gb.setCornerRadius(dp(18));
        go.setBackground(gb);
        root.addView(go, new LinearLayout.LayoutParams(-1, dp(60)));

        Button mute = new Button(this);
        mute.setText(own ? "En 10 minutos" : "Silenciar");
        mute.setAllCaps(false);
        mute.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mute.setTextColor(soft);
        GradientDrawable mb = new GradientDrawable();
        mb.setColor(Color.TRANSPARENT);
        mb.setStroke(dp(1), accent);
        mb.setCornerRadius(dp(18));
        mute.setBackground(mb);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(56));
        sp.topMargin = dp(12);
        root.addView(mute, sp);

        setContentView(root);

        ObjectAnimator pulse = ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0.35f);
        pulse.setDuration(650);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.start();

        go.setOnClickListener(v -> {
            stopAll();
            if (own) {
                if (pId != null && !pId.isEmpty()) {
                    Store.markTaskDone(this, pId);
                    Scheduler.scheduleNextTask(this);
                    CuerpoWidget.refreshAll(this);
                }
                finish();
                return;
            }
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
            finish();
        });
        mute.setOnClickListener(v -> {
            stopAll();
            if (own) Scheduler.snooze(this, pT, pX, true, pId);
            finish();
        });

        startSound();
        handler.postDelayed(this::stopAll, 2 * 60 * 1000L);
    }

    @SuppressWarnings("deprecation")
    private void startSound() {
        String mode = Store.alarmMode(this);
        if (!"vibrar".equals(mode)) try {
            boolean strong = "fuerte".equals(mode);
            Uri uri = RingtoneManager.getDefaultUri(strong ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(strong ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            if (!strong) player.setVolume(0.35f, 0.35f);
            player.prepare();
            player.start();
        } catch (Exception e) {
            player = null;
        }
        try {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            long[] pattern = "vibrar".equals(Store.alarmMode(this)) ? new long[]{0, 700, 400, 700, 1600} : new long[]{0, 900, 500, 900, 500};
            if (vibrator != null) {
                if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                else vibrator.vibrate(pattern, 0);
            }
        } catch (Exception ignored) {}
        setVolumeControlStream(AudioManager.STREAM_ALARM);
    }

    private void stopAll() {
        handler.removeCallbacksAndMessages(null);
        try { if (player != null) { player.stop(); player.release(); } } catch (Exception ignored) {}
        player = null;
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception ignored) {}
        Notifier.cancelAlarm(this);
    }

    /** Si llega otra alarma con esta pantalla abierta, muestra la nueva. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        stopAll();
        recreate();
    }

    @Override
    protected void onDestroy() {
        stopAll();
        super.onDestroy();
    }
}
