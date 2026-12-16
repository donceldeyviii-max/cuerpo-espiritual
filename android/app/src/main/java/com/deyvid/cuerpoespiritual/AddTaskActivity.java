package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Ventana pequeña que se abre desde el "+" del widget para agregar una tarea de hoy. */
public class AddTaskActivity extends Activity {
    private static final String[] COLS = {"#5b8dff", "#3ddc97", "#ffb347", "#ff6b8b", "#b48cff"};
    private static final int H0 = 5, H1 = 23;
    private int colIdx = 0;
    private final List<View> dots = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_add_task);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        Spinner hour = findViewById(R.id.at_hour);
        List<String> labels = new ArrayList<>();
        labels.add("Sin hora");
        for (int h = H0; h <= H1; h++) labels.add(hourTxt(h));
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, R.layout.spin_item, labels);
        ad.setDropDownViewResource(R.layout.spin_item);
        hour.setAdapter(ad);
        int next = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1;
        hour.setSelection(next >= H0 && next <= H1 ? next - H0 + 1 : 0);

        LinearLayout cols = findViewById(R.id.at_cols);
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < COLS.length; i++) {
            View v = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d));
            lp.setMarginEnd(Math.round(10 * d));
            v.setLayoutParams(lp);
            final int idx = i;
            v.setOnClickListener(x -> { colIdx = idx; paintDots(); });
            v.setContentDescription("Color " + (i + 1));
            cols.addView(v);
            dots.add(v);
        }
        paintDots();

        EditText txt = findViewById(R.id.at_text);
        txt.setOnEditorActionListener((v, actionId, e) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) { save(); return true; }
            return false;
        });
        findViewById(R.id.at_cancel).setOnClickListener(v -> finish());
        findViewById(R.id.at_ok).setOnClickListener(v -> save());
        txt.requestFocus();
    }

    private void paintDots() {
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < dots.size(); i++) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(Color.parseColor(COLS[i]));
            if (i == colIdx) g.setStroke(Math.round(3 * d), Color.WHITE);
            dots.get(i).setBackground(g);
            dots.get(i).setSelected(i == colIdx);
        }
    }

    private static String hourTxt(int h) {
        int x = h % 12 == 0 ? 12 : h % 12;
        return x + (h < 12 ? " a. m." : " p. m.");
    }

    private void save() {
        EditText txt = findViewById(R.id.at_text);
        String t = txt.getText().toString().trim();
        if (t.isEmpty()) {
            txt.setError("Escribe la tarea");
            return;
        }
        if (t.length() > 120) t = t.substring(0, 120);
        int sel = ((Spinner) findViewById(R.id.at_hour)).getSelectedItemPosition();
        int h = sel <= 0 ? -1 : H0 + sel - 1;
        try {
            String raw = Store.loadBlob(this, "tareas");
            JSONArray a = new JSONArray(raw == null || raw.trim().isEmpty() ? "[]" : raw);
            JSONObject o = new JSONObject();
            o.put("id", "w" + Long.toString(System.currentTimeMillis(), 36));
            o.put("d", Store.today());
            o.put("h", h);
            o.put("t", t);
            o.put("c", COLS[colIdx]);
            o.put("ok", false);
            a.put(o);
            Store.saveBlob(this, "tareas", a.toString());
            Scheduler.scheduleNextTask(this);
            CuerpoWidget.refreshAll(this);
            Toast.makeText(this, h < 0 ? "Tarea agregada para hoy" : "Tarea agregada a las " + hourTxt(h), Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar la tarea. Intenta otra vez.", Toast.LENGTH_LONG).show();
        }
    }
}
