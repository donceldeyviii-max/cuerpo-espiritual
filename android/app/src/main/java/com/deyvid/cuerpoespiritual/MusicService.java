package com.deyvid.cuerpoespiritual;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

/** Toca los coros aunque la pantalla esté apagada, con controles en la notificación. */
public class MusicService extends Service implements AudioManager.OnAudioFocusChangeListener {
    private static final String CH = "coros";
    private static final int NID = 60;
    private static MusicService me;
    private static JSONArray queue = new JSONArray();
    private static int at = 0;
    private static boolean repeat;

    private MediaPlayer mp;
    private MediaSession session;
    private AudioManager am;
    private boolean ready, playing, resumeOnGain;
    private int errors = 0;
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); } // se desconectaron los audífonos
    };

    /* ---- órdenes desde la app ---- */
    static void play(Context c, JSONArray q, int i, boolean rep) {
        queue = q;
        at = i;
        repeat = rep;
        Intent s = new Intent(c, MusicService.class).setAction("play");
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
    }

    static void reorder(JSONArray q, int i) { queue = q; at = i; }

    static void cmd(String k, int v) {
        if ("rep".equals(k)) { repeat = v == 1; return; }
        if (me != null) me.run(k, v);
    }

    static String state(Context c) {
        JSONObject o = new JSONObject();
        try {
            JSONArray done = new JSONArray(orEmpty(Store.loadBlob(c, "oidos")));
            if (done.length() > 0) { o.put("done", done); Store.saveBlob(c, "oidos", "[]"); }
            if (me != null) {
                JSONObject x = queue.optJSONObject(at);
                o.put("act", true).put("k", x == null ? "" : x.optString("k")).put("on", me.playing);
                if (me.ready) o.put("p", me.mp.getCurrentPosition()).put("d", me.mp.getDuration());
            }
        } catch (Exception ignored) {}
        return o.toString();
    }

    private static String orEmpty(String s) { return s == null ? "[]" : s; }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        me = this;
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "Coros de alabanza", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        session = new MediaSession(this, "Coros");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { go(1); }
            @Override public void onSkipToPrevious() { go(-1); }
            @Override public void onSeekTo(long p) { run("seek", (int) p); }
            @Override public void onStop() { quit(); }
        });
        session.setActive(true);
        IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(noisy, f);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        front();
        if ("play".equals(a)) { errors = 0; load(); }
        else if (a == null || "stop".equals(a)) quit();
        else if (mp == null) { // desde el widget, con el reproductor cerrado
            errors = 0;
            restore(this);
            if ("next".equals(a)) go(1); else if ("prev".equals(a)) go(-1); else load();
        }
        else run(a, 0);
        return START_NOT_STICKY;
    }

    /** Recupera la última lista que sonó; si no hay, usa todos los coros. */
    private static void restore(Context c) {
        if (queue.length() > 0) return;
        try {
            JSONObject o = new JSONObject(Store.loadBlob(c, "cola"));
            queue = o.getJSONArray("q");
            at = o.getInt("at");
        } catch (Exception e) { queue = new JSONArray(); }
        JSONObject x = queue.optJSONObject(at), f = x == null ? null : Coros.all(c).optJSONObject(x.optInt("i", -1));
        // Si volvió a buscar los coros, los números de la lista vieja ya no sirven
        if (f == null || !f.optString("n").equals(x.optString("k"))) { queue = Coros.queue(c); at = 0; }
    }

    /** Lo que muestra el widget: null si todavía no hay coros en el teléfono. */
    static JSONObject now(Context c) {
        restore(c);
        return queue.optJSONObject(at);
    }

    static void forget(Context c) {
        if (isPlaying()) return;
        queue = new JSONArray();
        at = 0;
        Store.saveBlob(c, "cola", "");
        CuerpoWidget.refreshAll(c);
    }

    static boolean isPlaying() { return me != null && me.playing; }

    static PendingIntent button(Context c, String a, int code) {
        Intent i = new Intent(c, MusicService.class).setAction(a);
        int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return Build.VERSION.SDK_INT >= 26 ? PendingIntent.getForegroundService(c, code, i, f) : PendingIntent.getService(c, code, i, f);
    }

    private static String shown = "";

    /** Solo redibuja el widget cuando cambia el coro o la pausa, para no cortar el texto deslizante. */
    private static void widget(Context c) {
        String s = at + "|" + queue.length() + "|" + isPlaying();
        if (s.equals(shown)) return;
        shown = s;
        CuerpoWidget.refreshAll(c);
    }

    private void run(String k, int v) {
        switch (k) {
            case "toggle": if (playing) pause(); else resume(); break;
            case "next": go(1); break;
            case "prev": go(-1); break;
            case "stop": quit(); break;
            case "seek": if (ready) { mp.seekTo(v); show(); } break;
        }
    }

    private void go(int d) {
        if (queue.length() == 0) return;
        at = (at + d + queue.length()) % queue.length();
        load();
    }

    @SuppressWarnings("deprecation")
    private void load() {
        JSONObject x = queue.optJSONObject(at);
        Uri u = x == null ? null : Coros.uri(this, x.optInt("i", -1));
        if (u == null) { quit(); return; }
        try { Store.saveBlob(this, "cola", new JSONObject().put("q", queue).put("at", at).toString()); } catch (Exception ignored) {}
        ready = false;
        if (mp != null) mp.release();
        mp = new MediaPlayer();
        mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        playing = am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        mp.setOnPreparedListener(m -> { ready = true; errors = 0; if (playing) m.start(); show(); });
        mp.setOnCompletionListener(m -> {
            if (!ready) return;
            heard();
            if (repeat) { m.seekTo(0); m.start(); show(); } else go(1);
        });
        mp.setOnErrorListener((m, w, e) -> { fail(); return true; });
        show();
        try { mp.setDataSource(this, u); mp.prepareAsync(); } catch (Exception e) { fail(); }
    }

    /** Si un archivo está dañado pasa al siguiente; si fallan varios (se borró la carpeta), se detiene. */
    private void fail() {
        ready = false;
        if (++errors >= Math.min(4, queue.length())) quit(); else go(1);
    }

    private void heard() {
        try {
            JSONArray a = new JSONArray(orEmpty(Store.loadBlob(this, "oidos")));
            Store.saveBlob(this, "oidos", a.put(queue.getJSONObject(at).optString("k")).toString());
        } catch (Exception ignored) {}
    }

    private void pause() {
        playing = false;
        if (ready && mp.isPlaying()) mp.pause();
        show();
    }

    @SuppressWarnings("deprecation")
    private void resume() {
        if (mp == null) return;
        if (am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        playing = true;
        if (ready) mp.start();
        front();
        show();
    }

    @Override
    public void onAudioFocusChange(int f) {
        if (f == AudioManager.AUDIOFOCUS_GAIN) {
            if (ready) mp.setVolume(1f, 1f);
            if (resumeOnGain) { resumeOnGain = false; resume(); }
        } else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            if (ready) mp.setVolume(.25f, .25f);
        } else {
            resumeOnGain = playing && f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT; // llamada o alarma
            pause();
        }
    }

    private PendingIntent act(String a, int code) {
        return PendingIntent.getService(this, code, new Intent(this, MusicService.class).setAction(a),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification.Action button(int icon, String name, String a, int code) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), name, act(a, code)).build();
    }

    @SuppressWarnings("deprecation")
    private Notification build() {
        JSONObject x = queue.optJSONObject(at);
        String t = x == null ? "Coros" : x.optString("t"), s = x != null && x.optInt("n") > 0 ? "Coro " + x.optInt("n") : "Coros de alabanza";
        byte[] art = x == null ? null : Coros.cover(this, x.optInt("i", -1));
        Bitmap b = art == null ? null : BitmapFactory.decodeByteArray(art, 0, art.length);
        MediaMetadata.Builder m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t).putString(MediaMetadata.METADATA_KEY_ARTIST, s);
        if (ready) m.putLong(MediaMetadata.METADATA_KEY_DURATION, mp.getDuration());
        if (b != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b);
        session.setMetadata(m.build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, ready ? mp.getCurrentPosition() : 0, playing ? 1f : 0f).build());
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        n.setSmallIcon(R.drawable.ic_stat).setContentTitle(t).setContentText(s).setOngoing(playing).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setColor(0xFF8A2BB0)
                .setContentIntent(PendingIntent.getActivity(this, 61, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setDeleteIntent(act("stop", 64))
                .addAction(button(android.R.drawable.ic_media_previous, "Anterior", "prev", 62))
                .addAction(button(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "Pausar" : "Reproducir", "toggle", 63))
                .addAction(button(android.R.drawable.ic_media_next, "Siguiente", "next", 65))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (b != null) n.setLargeIcon(b);
        return n.build();
    }

    private void front() {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NID, build());
        } catch (Exception ignored) {}
    }

    private void show() {
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NID, build()); } catch (Exception ignored) {}
        if (!playing && Build.VERSION.SDK_INT >= 24) stopForeground(Service.STOP_FOREGROUND_DETACH);
        widget(this);
    }

    private void quit() {
        playing = false;
        ready = false;
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(NID);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent i) { if (!playing) quit(); }

    @SuppressWarnings("deprecation")
    @Override
    public void onDestroy() {
        me = null;
        try { unregisterReceiver(noisy); } catch (Exception ignored) {}
        if (mp != null) mp.release();
        mp = null;
        ready = false;
        am.abandonAudioFocus(this);
        session.release();
        widget(this);
        super.onDestroy();
    }
}
