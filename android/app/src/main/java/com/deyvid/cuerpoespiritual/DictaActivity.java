package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.ArrayList;

/** Se abre con el micrófono del widget: escucha y guarda una nota, un recordatorio o una tarea. */
public class DictaActivity extends Activity {
    private WebView web;
    private String heard;
    private boolean ready;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String u) { ready = true; deliver(); }
        });
        web.addJavascriptInterface(new Puente(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/dicta.html");
        if (b == null) listen();
    }

    private void listen() {
        if (!Voz.dictate(this)) { heard = "!no"; deliver(); }
    }

    private void deliver() {
        if (!ready || heard == null || web == null) return;
        web.evaluateJavascript("oido(" + JSONObject.quote(heard) + ")", null);
        heard = null;
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != Voz.DICTA) return;
        ArrayList<String> r = result == RESULT_OK && data != null ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
        heard = r == null || r.isEmpty() ? "" : r.get(0);
        deliver();
    }

    @Override
    protected void onDestroy() {
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }

    private class Puente {
        @JavascriptInterface public String loadBlob(String k) { return Store.loadBlob(DictaActivity.this, k); }
        @JavascriptInterface public void saveBlob(String k, String json) {
            Store.saveBlob(DictaActivity.this, k, json);
            if (!"notas".equals(k)) Scheduler.scheduleNextTask(DictaActivity.this);
            if ("tareas".equals(k)) CuerpoWidget.refreshAll(DictaActivity.this);
        }
        @JavascriptInterface public void otra() { runOnUiThread(() -> listen()); }
        @JavascriptInterface public void cerrar() { runOnUiThread(() -> finish()); }
    }
}
