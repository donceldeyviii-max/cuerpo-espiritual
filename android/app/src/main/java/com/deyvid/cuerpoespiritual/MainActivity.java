package com.deyvid.cuerpoespiritual;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.Locale;

/** Muestra la app (HTML) y le da acceso a alarmas, notificaciones y permisos. */
public class MainActivity extends Activity {
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    void jsTts(String state) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.onAndroidTts&&window.onAndroidTts('" + state + "')", null); });
    }

    void speak(String text) {
        if (tts == null || !ttsReady || text == null) { jsTts("done"); return; }
        tts.speak(text.length() > 3900 ? text.substring(0, 3900) : text, TextToSpeech.QUEUE_FLUSH, null, "resumen");
    }

    void stopSpeak() { if (tts != null) tts.stop(); jsTts("done"); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#06131f"));
        getWindow().setNavigationBarColor(Color.parseColor("#06131f"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#06131f"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(this), "Android");
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("es", "CO"));
            if (r < 0) r = tts.setLanguage(new Locale("es"));
            ttsReady = r >= 0;
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { jsTts("start"); }
                @Override public void onDone(String id) { jsTts("done"); }
                @Override public void onError(String id) { jsTts("done"); }
            });
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        Notifier.ensureChannels(this);
        Scheduler.scheduleAll(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.scheduleAll(this);
        if (web != null) web.evaluateJavascript("window.onAndroidResume&&window.onAndroidResume()", null);
    }

    private String pendingBackup;

    void js(String call) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(call, null); });
    }

    void saveBackup(Uri u, String json, String ok) {
        new Thread(() -> js("window.onBackup&&window.onBackup('" + (Backup.write(this, u, json) ? ok : "error") + "')")).start();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        Uri u = result == RESULT_OK && data != null ? data.getData() : null;
        if (code == Backup.SAVE) {
            String json = pendingBackup;
            pendingBackup = null;
            if (u == null || json == null) { js("window.onBackup&&window.onBackup('cancel')"); return; }
            Backup.keep(this, u);
            saveBackup(u, json, "saved");
        } else if (code == Voz.DICTA) {
            java.util.ArrayList<String> r = result == RESULT_OK && data != null ? data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS) : null;
            js("window.onDictado&&window.onDictado(" + JSONObject.quote(r == null || r.isEmpty() ? "" : r.get(0)) + ")");
        } else if (code == MorningActivity.PICK) {
            if (u != null) new Thread(() -> js("window.onFoto&&window.onFoto(" + MorningActivity.savePhoto(this, u) + ")")).start();
        } else if (code == Coros.ART) {
            if (u != null) new Thread(() -> { int n = Coros.importArt(this, u); CuerpoWidget.refreshAll(this); js("window.onCoros&&window.onCoros('tapas'," + n + ")"); }).start();
        } else if (code == Coros.PICK) {
            if (u == null) { js("window.onCoros&&window.onCoros('cancel')"); return; }
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            new Thread(() -> { Coros.scan(this, u); js("window.onCoros&&window.onCoros('ok')"); }).start();
        } else if (code == Backup.OPEN && u != null) {
            new Thread(() -> js("window.onBackupFile&&window.onBackupFile(" + JSONObject.quote(Backup.read(this, u)) + ")")).start();
        }
    }

    static boolean visible;

    @Override
    protected void onStop() {
        super.onStop();
        visible = false;
        js("window.onVozFin&&window.onVozFin()");
        Pulso.stop();
        js("window.onPulso&&window.onPulso('fin',0)");
    }

    /** Si el teléfono no dejó salir la foto sobre el bloqueo, aparece al abrir la app. */
    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        if (MorningActivity.due(this)) startActivity(new Intent(this, MorningActivity.class));
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("!!(window.onAndroidBack&&window.onAndroidBack())", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    /** Al cerrar la cortina de notificaciones, recarga lo que se marcó desde allí. */
    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && web != null) web.evaluateJavascript("window.onAndroidResume&&window.onAndroidResume(true)", null);
    }

    void pulso() {
        Pulso.start(this, (st, v) -> js("window.onPulso&&window.onPulso('" + st + "'," + v + ")"));
    }

    void findCoros() {
        if (checkSelfPermission(Coros.permission()) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Coros.permission()}, Coros.ASK);
            return;
        }
        new Thread(() -> { int n = Coros.find(this); js("window.onCoros&&window.onCoros('" + (n > 0 ? "ok" : "none") + "')"); }).start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == Pulso.ASK) {
            if (Pulso.allowed(this)) pulso(); else js("window.onPulso&&window.onPulso('permiso',0)");
            return;
        }
        if (code == Voz.ASK) {
            js("window.onVozPermiso&&window.onVozPermiso(" + (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) + ")");
            return;
        }
        if (code == Coros.ASK) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) findCoros(); else js("window.onCoros&&window.onCoros('nop')");
            return;
        }
        if (web != null) web.evaluateJavascript("window.onAndroidResume&&window.onAndroidResume()", null);
    }

    /** Funciones que la página puede llamar con window.Android.* */
    public static class Bridge {
        private final Activity a;
        Bridge(Activity a) { this.a = a; }

        @JavascriptInterface public void saveDay(String key, String csv) {
            if (key != null && key.matches("^\\d{4}-\\d{2}-\\d{2}$")) { Store.saveDay(a, key, csv); CuerpoWidget.refreshAll(a); }
        }
        @JavascriptInterface public String loadDays() { return Store.allDaysJson(a); }
        @JavascriptInterface public String getTimes() { return Store.times(a); }
        @JavascriptInterface public void setTimes(String csv) { Store.setTimes(a, csv); Scheduler.scheduleAll(a); }
        @JavascriptInterface public void testAlarm() { Scheduler.scheduleTest(a, 10); }
        @JavascriptInterface public void saveBlob(String key, String json) { Store.saveBlob(a, key, json); if ("tareas".equals(key) || "recordatorios".equals(key) || "pacho".equals(key)) Scheduler.scheduleNextTask(a); if ("tareas".equals(key)) CuerpoWidget.refreshAll(a); if ("despertar".equals(key)) Scheduler.scheduleMorning(a); }
        @JavascriptInterface public void fotoPick() {
            a.runOnUiThread(() -> { try { a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), MorningActivity.PICK); } catch (Exception ignored) {} });
        }
        @JavascriptInterface public String fotoMini() { return MorningActivity.mini(a); }
        @JavascriptInterface public void fotoVer() { open(new Intent(a, MorningActivity.class).putExtra("prueba", true)); }
        @JavascriptInterface public void focoStart(double end, String label) { Scheduler.focus(a, (long) end, label == null ? "" : label); }
        @JavascriptInterface public void focoStop() { Scheduler.stopFocus(a); }
        @JavascriptInterface public void keepOn(boolean on) {
            a.runOnUiThread(() -> {
                if (on) a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
        @JavascriptInterface public String loadBlob(String key) { return Store.loadBlob(a, key); }
        /** Abre el menú de compartir para guardar la copia de seguridad (Drive, WhatsApp, notas...). */
        @JavascriptInterface public void shareText(String text) {
            a.runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "Copia de seguridad - Mi cuerpo espiritual");
                i.putExtra(Intent.EXTRA_TEXT, text);
                a.startActivity(Intent.createChooser(i, "Guardar copia de seguridad"));
            });
        }
        @JavascriptInterface public void speak(String text) { if (a instanceof MainActivity) ((MainActivity) a).speak(text); }
        @JavascriptInterface public void stopSpeak() { if (a instanceof MainActivity) ((MainActivity) a).stopSpeak(); }
        @JavascriptInterface public String getAlarmMode() { return Store.alarmMode(a); }
        @JavascriptInterface public void setAlarmMode(String m) { Store.setAlarmMode(a, m); }

        @JavascriptInterface public String bankStatus() { return "off"; } // esta versión no lee notificaciones
        @JavascriptInterface public void openBank() { open(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
        @JavascriptInterface public void openAppInfo() {
            open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
        }
        @JavascriptInterface public String takeBank() { String s = Store.loadBlob(a, "bancarias"); Store.saveBlob(a, "bancarias", "[]"); return s == null ? "[]" : s; }

        @JavascriptInterface public String coroList() { return Coros.list(a); }
        @JavascriptInterface public String coroCover(int i) {
            byte[] b = Coros.cover(a, i);
            return b == null ? "" : android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
        }
        @JavascriptInterface public String coroState() { return MusicService.state(a); }
        @JavascriptInterface public void coroFind() { a.runOnUiThread(() -> { if (a instanceof MainActivity) ((MainActivity) a).findCoros(); }); }
        @JavascriptInterface public void coroTapas() {
            a.runOnUiThread(() -> { try { Coros.pickArt(a); } catch (Exception ignored) {} });
        }
        @JavascriptInterface public void coroPick() {
            a.runOnUiThread(() -> { try { Coros.pick(a); } catch (Exception ignored) {} });
        }
        @JavascriptInterface public void coroPlay(String json) {
            a.runOnUiThread(() -> {
                try {
                    JSONObject o = new JSONObject(json);
                    MusicService.play(a, o.getJSONArray("q"), o.getInt("at"), o.optBoolean("rep"));
                } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public void coroQueue(String json, int at) {
            a.runOnUiThread(() -> { try { MusicService.reorder(new org.json.JSONArray(json), at); } catch (Exception ignored) {} });
        }
        @JavascriptInterface public void coroCmd(String k, int v) { a.runOnUiThread(() -> MusicService.cmd(k, v)); }

        @JavascriptInterface public String vozInicia(String id) { return Voz.start(a, id); }
        @JavascriptInterface public int vozNivel() { return Voz.level(); }
        @JavascriptInterface public int vozPara() { return Voz.stop(a); }
        @JavascriptInterface public void vozCancela() { Voz.cancel(a); }
        @JavascriptInterface public boolean vozToca(String id) { return Voz.play(a, id); }
        @JavascriptInterface public void vozPausa() { Voz.pause(); }
        @JavascriptInterface public String vozEstado() { return Voz.state(); }
        @JavascriptInterface public void vozBorra(String id) { Voz.delete(a, id); }
        @JavascriptInterface public String vozLee(String id) { return Voz.read(a, id); }
        @JavascriptInterface public void vozGuarda(String id, String b64) { Voz.restore(a, id, b64); }
        @JavascriptInterface public void vozDicta() {
            a.runOnUiThread(() -> { if (!Voz.dictate(a)) ((MainActivity) a).js("window.onDictado&&window.onDictado('!no')"); });
        }

        @JavascriptInterface public String backupInfo() {
            JSONObject o = new JSONObject();
            try { o.put("auto", Store.backupUri(a) != null).put("at", Store.backupAt(a)); } catch (Exception ignored) {}
            return o.toString();
        }
        @JavascriptInterface public void backupSave(String json, String name) {
            a.runOnUiThread(() -> {
                ((MainActivity) a).pendingBackup = json;
                try { Backup.askSave(a, name); }
                catch (Exception e) { ((MainActivity) a).js("window.onBackup&&window.onBackup('error')"); }
            });
        }
        @JavascriptInterface public void backupOpen() {
            a.runOnUiThread(() -> { try { Backup.askOpen(a); } catch (Exception ignored) {} });
        }
        /** Vuelve a escribir la copia en el mismo archivo. Si ya no se puede, se olvida ese archivo. */
        @JavascriptInterface public void backupAuto(String json, boolean asked) {
            String u = Store.backupUri(a);
            if (u == null || json == null) return;
            new Thread(() -> {
                boolean ok = Backup.write(a, Uri.parse(u), json);
                if (!ok) Store.setBackup(a, null, Store.backupAt(a));
                ((MainActivity) a).js("window.onBackup&&window.onBackup('" + (ok ? (asked ? "saved" : "auto") : "error") + "')");
            }).start();
        }

        /** "no" (Android menor a 14), "conectar" u "ok". */
        @JavascriptInterface public String healthStatus() {
            if (Build.VERSION.SDK_INT < 34) return "no";
            return !Health.connected(a) ? "conectar" : Health.oxygen(a) ? "ok" : "falta";
        }
        @JavascriptInterface public void healthConnect() {
            if (Build.VERSION.SDK_INT >= 34) a.runOnUiThread(() -> Health.connect(a));
        }
        @JavascriptInterface public void openWatch() {
            a.runOnUiThread(() -> {
                boolean ok = false;
                try { ok = Build.VERSION.SDK_INT >= 34 && Health.openSource(a); } catch (Exception ignored) {}
                if (!ok) android.widget.Toast.makeText(a, "Abre la app de tu reloj y espera a que sincronice", android.widget.Toast.LENGTH_LONG).show();
            });
        }
        @JavascriptInterface public void healthRead() {
            if (Build.VERSION.SDK_INT >= 34) Health.read(a, json -> ((MainActivity) a).js("window.onSalud&&window.onSalud(" + json + ")"));
        }
        /** Solo el último pulso, para mirar seguido sin gastar batería. */
        @JavascriptInterface public void healthLast() {
            if (Build.VERSION.SDK_INT >= 34) Health.last(a, json -> ((MainActivity) a).js("window.onSalud&&window.onSalud(" + json + ")"));
        }
        @JavascriptInterface public void pulsoVivo() { a.runOnUiThread(() -> ((MainActivity) a).pulso()); }
        @JavascriptInterface public void pulsoPara() { a.runOnUiThread(Pulso::stop); }
        @JavascriptInterface public void openBluetooth() { open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }

        @JavascriptInterface public String status() {
            JSONObject o = new JSONObject();
            try {
                NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
                o.put("notif", nm.areNotificationsEnabled());
                o.put("overlay", Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(a));
                o.put("exact", Scheduler.canExact(a));
                o.put("fullscreen", Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
                PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
                o.put("battery", Build.VERSION.SDK_INT < 23 || pm.isIgnoringBatteryOptimizations(a.getPackageName()));
            } catch (Exception ignored) {}
            return o.toString();
        }

        private void open(Intent i) {
            try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); a.startActivity(i); }
            catch (Exception e) {
                Intent d = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()));
                d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { a.startActivity(d); } catch (Exception ignored) {}
            }
        }
        @JavascriptInterface public void openNotif() {
            if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                a.runOnUiThread(() -> a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1));
                return;
            }
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
            open(i);
        }
        @JavascriptInterface public void openOverlay() {
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())));
        }
        @JavascriptInterface public void openExact() {
            if (Build.VERSION.SDK_INT >= 31)
                open(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + a.getPackageName())));
        }
        @JavascriptInterface public void openFullScreen() {
            if (Build.VERSION.SDK_INT >= 34)
                open(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + a.getPackageName())));
        }
        @JavascriptInterface public void openBattery() {
            if (Build.VERSION.SDK_INT >= 23)
                open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName())));
        }
    }
}
