package com.deyvid.cuerpoespiritual;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.ExerciseSessionType;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.OxygenSaturationRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.os.OutcomeReceiver;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;

/** Lee pulso y ejercicios de hoy desde Health Connect (Android 14 o superior). Solo lectura. */
@TargetApi(34)
final class Health {
    static final String[] PERMS = {
            "android.permission.health.READ_HEART_RATE",
            "android.permission.health.READ_RESTING_HEART_RATE",
            "android.permission.health.READ_EXERCISE",
            "android.permission.health.READ_OXYGEN_SATURATION"};

    private Health() {}

    private static boolean has(Activity a, int i) {
        return a.checkSelfPermission(PERMS[i]) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean connected(Activity a) { return has(a, 0) || has(a, 2) || has(a, 3); }

    static boolean oxygen(Activity a) { return has(a, 3); }

    static void connect(Activity a) {
        // Si ya se negó antes, Android no vuelve a preguntar: se abren los ajustes de Health Connect
        boolean asked = Store.flag(a, "saludPedida2");
        if (asked && !a.shouldShowRequestPermissionRationale(PERMS[0])) {
            // Directo a los permisos de esta app
            try {
                a.startActivity(new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, a.getPackageName()));
                return;
            } catch (Exception ignored) {}
            try {
                a.startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"));
                return;
            } catch (Exception ignored) {}
        }
        Store.setFlag(a, "saludPedida2");
        a.requestPermissions(PERMS, 7);
    }

    /** Las lecturas se procesan aparte para no trabar la pantalla. */
    private static final java.util.concurrent.ExecutorService BG = java.util.concurrent.Executors.newFixedThreadPool(3);

    private static <T extends Record> void read(Activity a, int perm, Class<T> k, Instant from, int page, Consumer<List<T>> use, Consumer<String> emit) {
        if (!has(a, perm)) return;
        try {
            HealthConnectManager hc = a.getSystemService(HealthConnectManager.class);
            if (hc == null) return;
            ReadRecordsRequestUsingFilters<T> q = new ReadRecordsRequestUsingFilters.Builder<>(k)
                    .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(Instant.now()).build())
                    .setAscending(false).setPageSize(page).build();
            hc.readRecords(q, BG, new OutcomeReceiver<ReadRecordsResponse<T>, HealthConnectException>() {
                @Override public void onResult(ReadRecordsResponse<T> r) {
                    try { use.accept(r.getRecords()); } catch (Exception ignored) {}
                }
                @Override public void onError(HealthConnectException e) { emit.accept("{\"error\":true}"); }
            });
        } catch (Exception e) { emit.accept("{\"error\":true}"); }
    }

    /** Solo el último pulso: pide pocas lecturas y responde casi de inmediato. */
    static void last(Activity a, Consumer<String> emit) {
        read(a, 0, HeartRateRecord.class, Instant.now().minus(Duration.ofHours(24)), 15, list -> {
            long last = 0, at = 0;
            for (HeartRateRecord r : list) for (HeartRateRecord.HeartRateSample s : r.getSamples()) {
                long t = s.getTime().toEpochMilli();
                if (s.getBeatsPerMinute() > 0 && t > at) { at = t; last = s.getBeatsPerMinute(); }
            }
            JSONObject o = put(new JSONObject(), "rapido", true);
            if (at > 0) {
                Store.setSource(a, list.get(0).getMetadata().getDataOrigin().getPackageName());
                put(o, "hr", put(put(new JSONObject(), "last", last), "at", at));
            }
            emit.accept(o.toString());
        }, emit);
    }

    /** Todo lo de hoy. Cada dato llega apenas está listo, sin esperar a los demás. */
    static void read(Activity a, Consumer<String> emit) {
        final Instant day = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
        last(a, emit);
        read(a, 0, HeartRateRecord.class, day, 3000, list -> {
            final double[][] hh = new double[24][4];
            final JSONObject hr = new JSONObject();
            long last = 0, at = 0, min = 999, max = 0;
            java.util.ArrayList<long[]> all = new java.util.ArrayList<>();
            for (HeartRateRecord r : list) for (HeartRateRecord.HeartRateSample s : r.getSamples()) {
                long b = s.getBeatsPerMinute(), t = s.getTime().toEpochMilli();
                if (b <= 0) continue;
                all.add(new long[]{t, b});
                hour(hh, t, b);
                if (t > at) { at = t; last = b; }
                if (b < min) min = b;
                if (b > max) max = b;
            }
            if (at > 0) {
                // Promedio de la última media hora y pulso bajo del día, para aproximar el estrés
                long sum = 0, n = 0;
                java.util.ArrayList<Long> v = new java.util.ArrayList<>();
                for (long[] q : all) { v.add(q[1]); if (q[0] > at - 1800000L) { sum += q[1]; n++; } }
                java.util.Collections.sort(v);
                put(hr, "rec", Math.round(sum / (double) n));
                put(hr, "low", v.get(v.size() / 20));
                put(hr, "h", hours(hh));
                put(put(put(put(hr, "last", last), "at", at), "min", min), "max", max);
            }
            emit.accept(put(new JSONObject(), "hr", hr).toString());
        }, emit);
        read(a, 1, RestingHeartRateRecord.class, day.minus(Duration.ofDays(3)), 5, list -> {
            if (!list.isEmpty()) emit.accept(put(new JSONObject(), "hr", put(new JSONObject(), "rest", list.get(0).getBeatsPerMinute())).toString());
        }, emit);
        read(a, 2, ExerciseSessionRecord.class, day, 100, list -> {
            JSONArray x = new JSONArray();
            for (ExerciseSessionRecord e : list)
                x.put(put(put(put(new JSONObject(), "t", name(e)), "fin", e.getEndTime().toEpochMilli()), "min", Math.max(1, Duration.between(e.getStartTime(), e.getEndTime()).toMinutes())));
            emit.accept(put(new JSONObject(), "ex", x).toString());
        }, emit);
        read(a, 3, OxygenSaturationRecord.class, day.minus(Duration.ofHours(12)), 1000, list -> {
            final double[][] ho = new double[24][4];
            OxygenSaturationRecord best = null;
            for (OxygenSaturationRecord r : list) hour(ho, r.getTime().toEpochMilli(), r.getPercentage().getValue());
            for (OxygenSaturationRecord r : list) if (best == null || r.getTime().isAfter(best.getTime())) best = r;
            if (best != null) emit.accept(put(new JSONObject(), "ox", put(put(put(new JSONObject(), "h", hours(ho)), "v", best.getPercentage().getValue()), "at", best.getTime().toEpochMilli())).toString());
        }, emit);
    }

    /** Suma cada lectura en su hora del día: [suma, cantidad, mínimo, máximo]. */
    private static void hour(double[][] h, long at, double v) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        int today = c.get(java.util.Calendar.DAY_OF_YEAR);
        c.setTimeInMillis(at);
        if (c.get(java.util.Calendar.DAY_OF_YEAR) != today) return;
        double[] x = h[c.get(java.util.Calendar.HOUR_OF_DAY)];
        x[2] = x[1] == 0 ? v : Math.min(x[2], v);
        x[3] = Math.max(x[3], v);
        x[0] += v;
        x[1]++;
    }

    private static JSONArray hours(double[][] h) {
        JSONArray a = new JSONArray();
        for (double[] x : h) {
            JSONArray r = new JSONArray();
            if (x[1] > 0) r.put(Math.round(x[0] / x[1])).put(Math.round(x[2])).put(Math.round(x[3]));
            a.put(r);
        }
        return a;
    }

    /** Abre la app que mandó los datos (la del reloj) para que sincronice. */
    static boolean openSource(Activity a) {
        String p = Store.source(a);
        Intent i = p == null ? null : a.getPackageManager().getLaunchIntentForPackage(p);
        if (i == null) return false;
        a.startActivity(i);
        return true;
    }

    private static JSONObject put(JSONObject o, String k, Object v) {
        try { o.put(k, v); } catch (Exception ignored) {}
        return o;
    }

    private static String name(ExerciseSessionRecord e) {
        switch (e.getExerciseType()) {
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING: return "Correr";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING: return "Caminar";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING: return "Bicicleta";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING: return "Senderismo";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_YOGA: return "Yoga";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING: return "Fuerza";
            default: return e.getTitle() != null && e.getTitle().length() > 0 ? e.getTitle().toString() : "Ejercicio";
        }
    }
}
