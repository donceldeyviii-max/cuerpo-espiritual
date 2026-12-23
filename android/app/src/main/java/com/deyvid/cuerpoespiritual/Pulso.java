package com.deyvid.cuerpoespiritual;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;

import java.util.Collections;
import java.util.UUID;

/** Pulso en vivo: lee el reloj directo por Bluetooth cuando transmite su frecuencia cardíaca (servicio estándar 180D). */
@SuppressLint("MissingPermission")
final class Pulso {
    static final int ASK = 63;
    private static final UUID HR = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb");
    private static final UUID MED = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final Handler H = new Handler(Looper.getMainLooper());

    interface Out { void send(String state, int v); }

    private static Out out;
    private static BluetoothLeScanner scanner;
    private static ScanCallback scan;
    private static BluetoothGatt gatt;
    private static boolean on;
    private static int tries;
    private static final Runnable TIMEOUT = () -> { if (on && gatt == null) { say("nada", 0); stop(); } };

    private Pulso() {}

    private static void say(String s, int v) { Out o = out; if (o != null) o.send(s, v); }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    /** Se llama en el hilo principal. */
    static void start(Activity a, Out o) {
        out = o;
        if (Build.VERSION.SDK_INT < 31) { say("viejo", 0); return; }
        if (!allowed(a)) {
            a.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, ASK);
            return;
        }
        stop();
        out = o;
        BluetoothManager m = (BluetoothManager) a.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = m == null ? null : m.getAdapter();
        if (ad == null || !ad.isEnabled()) { say("apagado", 0); return; }
        scanner = ad.getBluetoothLeScanner();
        if (scanner == null) { say("apagado", 0); return; }
        on = true;
        tries = 0;
        say("buscando", 0);
        final Context app = a.getApplicationContext();
        scan = new ScanCallback() {
            @Override public void onScanResult(int t, ScanResult r) { H.post(() -> { if (on && gatt == null) connect(app, r.getDevice()); }); }
            @Override public void onScanFailed(int e) { H.post(() -> { if (on && gatt == null) { say("nada", 0); stop(); } }); }
        };
        try {
            scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(HR)).build()),
                    new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan);
        } catch (Exception e) { say("nada", 0); stop(); return; }
        H.postDelayed(TIMEOUT, 30000);
    }

    private static void endScan() {
        H.removeCallbacks(TIMEOUT);
        if (scanner != null && scan != null) { try { scanner.stopScan(scan); } catch (Exception ignored) {} }
        scan = null;
    }

    private static void connect(Context c, BluetoothDevice d) {
        endScan();
        say("conectando", 0);
        gatt = d.connectGatt(c, false, new BluetoothGattCallback() {
            @Override public void onConnectionStateChange(BluetoothGatt g, int status, int st) {
                if (st == BluetoothProfile.STATE_CONNECTED) { g.discoverServices(); return; }
                if (st != BluetoothProfile.STATE_DISCONNECTED) return;
                H.post(() -> {
                    try { g.close(); } catch (Exception ignored) {}
                    if (g != gatt) return;
                    gatt = null;
                    if (!on) return;
                    if (tries++ < 3) H.postDelayed(() -> { if (on && gatt == null) connect(c, d); }, 1200);
                    else { say("perdido", 0); stop(); }
                });
            }
            @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
                BluetoothGattService s = g.getService(HR);
                BluetoothGattCharacteristic x = s == null ? null : s.getCharacteristic(MED);
                BluetoothGattDescriptor q = x == null ? null : x.getDescriptor(CCC);
                if (q == null) { H.post(() -> { say("nada", 0); stop(); }); return; }
                g.setCharacteristicNotification(x, true);
                q.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                g.writeDescriptor(q);
            }
            @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic x) {
                int v = parse(x.getValue());
                if (v > 0) { tries = 0; say("vivo", v); }
            }
        }, BluetoothDevice.TRANSPORT_LE);
    }

    /** Medida estándar: el primer bit dice si el pulso ocupa uno o dos bytes. */
    static int parse(byte[] b) {
        if (b == null || b.length < 2) return 0;
        int v = (b[0] & 1) == 0 ? b[1] & 0xFF : b.length < 3 ? 0 : (b[1] & 0xFF) | ((b[2] & 0xFF) << 8);
        return v >= 25 && v <= 240 ? v : 0;
    }

    static void stop() {
        on = false;
        endScan();
        BluetoothGatt g = gatt;
        gatt = null;
        if (g != null) { try { g.disconnect(); g.close(); } catch (Exception ignored) {} }
    }
}
