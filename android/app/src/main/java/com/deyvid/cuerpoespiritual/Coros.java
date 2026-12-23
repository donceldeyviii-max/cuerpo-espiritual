package com.deyvid.cuerpoespiritual;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Biblioteca de coros: lee la carpeta que eligió la persona. Los archivos no se copian ni se suben. */
final class Coros {
    static final int PICK = 43, ASK = 44, ART = 45;
    private static final String ALBUM = "Coros de Alabanza";
    private static final Pattern NUM = Pattern.compile("^(?:coro\\s*)?(\\d{1,3})(?!\\d)", Pattern.CASE_INSENSITIVE);

    private Coros() {}

    static void pick(Activity a) {
        a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), PICK);
    }

    private static String ext(String n) {
        int i = n.lastIndexOf('.');
        return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static String base(String n) {
        int i = n.lastIndexOf('.');
        return (i < 0 ? n : n.substring(0, i)).toLowerCase(Locale.ROOT).replaceAll("\\.lista$", "").trim();
    }

    private static String num(String n) {
        Matcher m = NUM.matcher(n.trim());
        return m.find() ? "#" + Integer.parseInt(m.group(1)) : null;
    }

    private static void walk(Context c, Uri tree, String doc, int depth, List<String[]> out) {
        List<String> dirs = new ArrayList<>();
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, doc);
        try (Cursor q = c.getContentResolver().query(kids, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            while (q != null && q.moveToNext() && out.size() < 4000) {
                String id = q.getString(0), n = q.getString(1);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(2))) dirs.add(id);
                else if (n != null && !n.startsWith(".")) out.add(new String[]{n, DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()});
            }
        } catch (Exception ignored) {}
        if (depth < 4) for (String d : dirs) walk(c, tree, d, depth + 1, out);
    }

    /** Busca los audios y les empareja la carátula y la letra por nombre o por número. */
    static void scan(Context c, Uri tree) {
        List<String[]> all = new ArrayList<>();
        walk(c, tree, DocumentsContract.getTreeDocumentId(tree), 0, all);
        java.util.Set<String> ready = new java.util.HashSet<>();
        Map<String, String> img = new HashMap<>();
        for (String[] f : all) {
            Map<String, String> m;
            switch (ext(f[0])) {
                case "jpg": case "jpeg": case "png": case "webp": m = img; break;
                default: continue;
            }
            if (m == img && f[0].toLowerCase(Locale.ROOT).contains(".lista.")) ready.add(f[1]); // carátula que ya trae el título
            m.put(base(f[0]), f[1]);
            String k = num(f[0]);
            if (k != null && !m.containsKey(k)) m.put(k, f[1]);
        }
        JSONArray a = new JSONArray();
        for (String[] f : all) {
            if (!ext(f[0]).matches("mp3|m4a|aac|ogg|opus|wav|flac")) continue;
            String b = base(f[0]), k = num(f[0]);
            String i = img.containsKey(b) ? img.get(b) : k == null ? null : img.get(k);
            try { a.put(new JSONObject().put("n", f[0]).put("u", f[1]).put("c", i == null ? "" : i).put("b", i != null ? ready.contains(i) : ours(c, Uri.parse(f[1])))); } catch (Exception ignored) {}
        }
        save(c, a);
    }

    private static void save(Context c, JSONArray a) {
        File[] old = dir(c).listFiles();
        if (old != null) for (File x : old) x.delete();
        write(c, a);
        MusicService.forget(c);
    }

    /** true si el mp3 trae una carátula que ya lleva escrito el número y el título. */
    private static boolean ours(Context c, Uri u) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(c, u); return ALBUM.equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)); }
        catch (Exception e) { return false; }
        finally { try { r.release(); } catch (Exception ignored) {} }
    }

    static String permission() {
        return android.os.Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.READ_MEDIA_AUDIO : android.Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    /** Busca los coros en la música del teléfono, estén en la carpeta que estén. Devuelve cuántos encontró. */
    @SuppressWarnings("deprecation")
    static int find(Context c) {
        Map<String, List<String[]>> dirs = new HashMap<>();
        Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        try (Cursor q = c.getContentResolver().query(base, new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.ALBUM}, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String path = q.getString(1);
                if (path == null) continue;
                int s = path.lastIndexOf('/');
                String d = s < 0 ? "" : path.substring(0, s), n = path.substring(s + 1);
                boolean ours = ALBUM.equals(q.getString(2));
                if (!ours && !d.toLowerCase(Locale.ROOT).matches(".*\\bcoros?\\b.*") && !n.toLowerCase(Locale.ROOT).matches("coro\\b.*")) continue;
                if (!dirs.containsKey(d)) dirs.put(d, new ArrayList<>());
                dirs.get(d).add(new String[]{n, android.content.ContentUris.withAppendedId(base, q.getLong(0)).toString(), ours ? "1" : ""});
            }
        } catch (Exception ignored) {}
        // Si hay varias carpetas, gana la que tiene más coros: así una copia no sale repetida
        List<String[]> best = null;
        for (List<String[]> l : dirs.values()) if (best == null || l.size() > best.size()) best = l;
        if (best == null) return 0;
        JSONArray a = new JSONArray();
        for (String[] f : best) try { a.put(new JSONObject().put("n", f[0]).put("u", f[1]).put("c", "").put("b", !f[2].isEmpty())); } catch (Exception ignored) {}
        save(c, a);
        return a.length();
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "coros.json"); }
    private static File dir(Context c) { File d = new File(c.getCacheDir(), "caratulas2"); d.mkdirs(); return d; }
    private static JSONArray cache;

    private static synchronized void write(Context c, JSONArray a) {
        cache = a;
        try (FileOutputStream o = new FileOutputStream(file(c))) { o.write(a.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {}
    }

    static synchronized JSONArray all(Context c) {
        if (cache == null) {
            try (InputStream i = new FileInputStream(file(c))) { cache = new JSONArray(new String(bytes(i, 4000000), StandardCharsets.UTF_8)); }
            catch (Exception e) { cache = new JSONArray(); }
        }
        return cache;
    }

    static String list(Context c) {
        JSONArray a = all(c), r = new JSONArray();
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                r.put(new JSONObject().put("i", i).put("n", x.getString("n"))
                        .put("b", x.optBoolean("b") || art(c, x.optString("n")) != null).put("img", Integer.toHexString(x.getString("u").hashCode())));
            }
            return new JSONObject().put("l", r).toString();
        } catch (Exception e) { return "{}"; }
    }

    static Uri uri(Context c, int i) {
        JSONObject x = all(c).optJSONObject(i);
        return x == null ? null : Uri.parse(x.optString("u"));
    }

    private static byte[] bytes(InputStream in, int max) throws java.io.IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0 && o.size() < max) o.write(b, 0, n);
        return o.toByteArray();
    }

    private static File artDir(Context c) { File d = new File(c.getFilesDir(), "caratulas"); d.mkdirs(); return d; }

    /** Carátula que la persona cargó desde el archivo zip, por número de coro. */
    private static File art(Context c, String name) {
        String k = num(name);
        File f = k == null ? null : new File(artDir(c), k.substring(1) + ".jpg");
        return f != null && f.exists() ? f : null;
    }

    static void pickArt(Activity a) {
        a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"}), ART);
    }

    /** Guarda en la app las carátulas del zip (001.jpg, 002.jpg…). Devuelve cuántas puso. */
    static int importArt(Context c, Uri u) {
        int n = 0;
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(c.getContentResolver().openInputStream(u))) {
            java.util.zip.ZipEntry e;
            while ((e = z.getNextEntry()) != null && n < 1000) {
                String name = e.getName().substring(e.getName().lastIndexOf('/') + 1), k = num(name);
                if (e.isDirectory() || k == null || !ext(name).matches("jpe?g|png|webp")) continue;
                byte[] b = bytes(z, 5000000);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(b, 0, b.length, o);
                if (o.outWidth <= 0 || o.outWidth > 2000) continue;
                try (FileOutputStream f = new FileOutputStream(new File(artDir(c), k.substring(1) + ".jpg"))) { f.write(b); }
                n++;
            }
        } catch (Exception ignored) {}
        return n;
    }

    /** Lee la imagen directamente del mp3, por si el teléfono no la reconoce. */
    private static byte[] id3(Context c, Uri u) {
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            byte[] b = bytes(in, 400000);
            if (b.length < 20 || b[0] != 'I' || b[1] != 'D' || b[2] != '3') return null;
            for (int p = 10; p + 20 < b.length; p++) {
                if (b[p] != 'A' || b[p + 1] != 'P' || b[p + 2] != 'I' || b[p + 3] != 'C') continue;
                int size = (b[p + 4] & 255) << 24 | (b[p + 5] & 255) << 16 | (b[p + 6] & 255) << 8 | (b[p + 7] & 255), end = Math.min(b.length, p + 10 + size);
                for (int q = p + 10; q + 3 < end; q++)
                    if ((b[q] & 255) == 0xFF && (b[q + 1] & 255) == 0xD8 && (b[q + 2] & 255) == 0xFF) return java.util.Arrays.copyOfRange(b, q, end);
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** Todos los coros en orden, para empezar a tocar desde el widget sin abrir la app. */
    static JSONArray queue(Context c) {
        JSONArray a = all(c);
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String n = a.optJSONObject(i).optString("n"), k = num(n);
            String t = n.replaceAll("\\.[A-Za-z0-9]{2,4}$", "").replaceFirst("(?i)^(?:coro\\s*)?\\d{1,3}\\s*[-–.)]*\\s*", "").trim();
            try { l.add(new JSONObject().put("i", i).put("k", n).put("n", k == null ? 0 : Integer.parseInt(k.substring(1))).put("t", t.isEmpty() ? n : t)); } catch (Exception ignored) {}
        }
        java.util.Collections.sort(l, (x, y) -> (x.optInt("n") == 0 ? 9999 : x.optInt("n")) - (y.optInt("n") == 0 ? 9999 : y.optInt("n")));
        JSONArray r = new JSONArray();
        for (JSONObject o : l) r.put(o);
        return r;
    }

    /** Carátula reducida: imagen de la carpeta o la que trae el propio audio. null si no hay. */
    static byte[] cover(Context c, int i) {
        JSONObject x = all(c).optJSONObject(i);
        if (x == null) return null;
        File own = art(c, x.optString("n"));
        if (own != null) try (InputStream in = new FileInputStream(own)) { return bytes(in, 4000000); } catch (Exception ignored) {}
        File f = new File(dir(c), Integer.toHexString(x.optString("u").hashCode()) + ".jpg");
        try {
            if (f.exists()) {
                if (f.length() == 0) return null;
                try (InputStream in = new FileInputStream(f)) { return bytes(in, 4000000); }
            }
            byte[] raw = null;
            if (!x.optString("c").isEmpty())
                try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(x.optString("c")))) { raw = bytes(in, 20000000); }
            if (raw == null) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try { r.setDataSource(c, Uri.parse(x.optString("u"))); raw = r.getEmbeddedPicture(); } catch (Exception ignored) {} finally { r.release(); }
                if (raw == null) raw = id3(c, Uri.parse(x.optString("u")));
            }
            Bitmap b = null;
            if (raw != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
                int s = 1;
                while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= 480) s *= 2;
                o.inJustDecodeBounds = false;
                o.inSampleSize = s;
                b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            }
            try (FileOutputStream o = new FileOutputStream(f)) { if (b != null) b.compress(Bitmap.CompressFormat.JPEG, 84, o); }
            if (b == null) return null;
            try (InputStream in = new FileInputStream(f)) { return bytes(in, 4000000); }
        } catch (Exception e) { return null; }
    }
}
