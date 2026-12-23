package com.deyvid.cuerpoespiritual;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Audios de las notas y los recordatorios. Se quedan dentro de la app; nunca salen del teléfono. */
final class Voz {
    static final int ASK = 61, DICTA = 62;
    private static MediaRecorder rec;
    private static MediaPlayer mp;
    private static File file;
    private static long t0;
    private static String id = "";

    private Voz() {}

    private static boolean valid(String k) { return k != null && k.matches("v[a-z0-9]{4,30}"); }

    static File file(Context c, String k) {
        File d = new File(c.getFilesDir(), "audios");
        if (!d.exists()) d.mkdirs();
        return new File(d, k + ".m4a");
    }

    private static final AudioManager.OnAudioFocusChangeListener FOCUS = f -> { if (f < 0) pause(); };

    private static void focus(Context c, boolean on) {
        AudioManager am = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        if (on) am.requestAudioFocus(FOCUS, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        else am.abandonAudioFocus(FOCUS);
    }

    /** "ok", "permiso" (se está pidiendo) o "error". */
    static synchronized String start(Activity a, String k) {
        if (!valid(k)) return "error";
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.runOnUiThread(() -> a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK));
            return "permiso";
        }
        release();
        stopPlayer();
        focus(a, true);
        file = file(a, k);
        try {
            rec = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(a) : new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioChannels(1);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(64000);
            rec.setOutputFile(file.getAbsolutePath());
            rec.prepare();
            rec.start();
            t0 = SystemClock.elapsedRealtime();
            return "ok";
        } catch (Exception e) {
            release();
            file.delete();
            focus(a, false);
            return "error";
        }
    }

    static synchronized int level() {
        try { return rec == null ? 0 : rec.getMaxAmplitude(); } catch (Exception e) { return 0; }
    }

    /** Duración en milisegundos, o -1 si no quedó nada grabado. */
    static synchronized int stop(Context c) {
        if (rec == null) return -1;
        int ms = (int) (SystemClock.elapsedRealtime() - t0);
        boolean ok = true;
        try { rec.stop(); } catch (Exception e) { ok = false; }
        release();
        focus(c, false);
        if (!ok || file == null || file.length() < 400) { if (file != null) file.delete(); return -1; }
        return ms;
    }

    static synchronized void cancel(Context c) {
        if (rec == null) return;
        try { rec.stop(); } catch (Exception ignored) {}
        release();
        if (file != null) file.delete();
        focus(c, false);
    }

    private static void release() {
        if (rec != null) { try { rec.release(); } catch (Exception ignored) {} rec = null; }
    }

    static synchronized boolean play(Context c, String k) {
        if (!valid(k) || rec != null) return false;
        File f = file(c, k);
        if (!f.exists()) return false;
        try {
            if (mp != null && k.equals(id)) { focus(c, true); mp.start(); return true; }
            stopPlayer();
            focus(c, true);
            Context app = c.getApplicationContext();
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(f.getAbsolutePath());
            mp.setOnCompletionListener(m -> focus(app, false));
            mp.prepare();
            mp.start();
            id = k;
            return true;
        } catch (Exception e) {
            stopPlayer();
            focus(c, false);
            return false;
        }
    }

    static synchronized void pause() {
        try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception ignored) {}
    }

    private static void stopPlayer() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
        id = "";
    }

    static synchronized String state() {
        JSONObject o = new JSONObject();
        try {
            if (mp != null) o.put("id", id).put("p", mp.getCurrentPosition() / 1000.0).put("d", mp.getDuration() / 1000.0).put("on", mp.isPlaying());
        } catch (Exception ignored) {}
        return o.toString();
    }

    static synchronized void delete(Context c, String k) {
        if (!valid(k)) return;
        if (k.equals(id)) stopPlayer();
        file(c, k).delete();
    }

    /** Para la copia de seguridad. */
    static String read(Context c, String k) {
        if (!valid(k)) return "";
        File f = file(c, k);
        if (!f.exists() || f.length() > 8_000_000) return "";
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    static void restore(Context c, String k, String b64) {
        if (!valid(k) || b64 == null || b64.isEmpty()) return;
        File f = file(c, k);
        if (f.exists()) return;
        try (OutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
        catch (Exception e) { f.delete(); }
    }

    /** Abre el dictado del teléfono (el mismo de Google). */
    static boolean dictate(Activity a) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla, te escucho");
        try { a.startActivityForResult(i, DICTA); return true; } catch (Exception e) { return false; }
    }
}
