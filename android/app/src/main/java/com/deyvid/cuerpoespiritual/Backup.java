package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Guarda y abre la copia de seguridad en el lugar que elija la persona (Drive, Descargas...). */
final class Backup {
    static final int SAVE = 41, OPEN = 42;
    private static final int RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private Backup() {}

    static void askSave(Activity a, String name) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, name)
                .addFlags(RW | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        a.startActivityForResult(i, SAVE);
    }

    static void askOpen(Activity a) {
        // Todos los tipos: algunos exploradores no reconocen los .json
        a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN);
    }

    static void keep(Context c, Uri u) {
        try { c.getContentResolver().takePersistableUriPermission(u, RW); } catch (Exception ignored) {}
    }

    static boolean write(Context c, Uri u, String json) {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        for (String mode : new String[]{"wt", "rwt", "w"}) {
            try (OutputStream o = c.getContentResolver().openOutputStream(u, mode)) {
                if (o == null) continue;
                o.write(b);
                o.flush();
                Store.setBackup(c, u.toString(), System.currentTimeMillis());
                return true;
            } catch (Exception ignored) {}
        }
        return false;
    }

    static String read(Context c, Uri u) {
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 40000000) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }
}
