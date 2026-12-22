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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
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
    static final int PICK = 43;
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
        Map<String, String> img = new HashMap<>(), let = new HashMap<>();
        for (String[] f : all) {
            Map<String, String> m;
            switch (ext(f[0])) {
                case "jpg": case "jpeg": case "png": case "webp": m = img; break;
                case "lrc": case "txt": m = let; break;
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
            String i = img.containsKey(b) ? img.get(b) : k == null ? null : img.get(k), l = let.containsKey(b) ? let.get(b) : k == null ? null : let.get(k);
            try { a.put(new JSONObject().put("n", f[0]).put("u", f[1]).put("c", i == null ? "" : i).put("l", l == null ? "" : l).put("b", i != null && ready.contains(i))); } catch (Exception ignored) {}
        }
        File[] old = dir(c).listFiles();
        if (old != null) for (File x : old) x.delete();
        write(c, a);
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "coros.json"); }
    private static File dir(Context c) { File d = new File(c.getCacheDir(), "caratulas"); d.mkdirs(); return d; }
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
                r.put(new JSONObject().put("i", i).put("n", x.getString("n")).put("l", !x.optString("l").isEmpty())
                        .put("b", x.optBoolean("b")).put("img", Integer.toHexString(x.getString("u").hashCode())));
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

    static String lyrics(Context c, int i) {
        JSONObject x = all(c).optJSONObject(i);
        if (x == null || x.optString("l").isEmpty()) return "";
        try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(x.optString("l")))) {
            byte[] b = bytes(in, 200000);
            String s = new String(b, StandardCharsets.UTF_8);
            // Archivos viejos de Windows: las tildes vienen en otra codificación
            return s.indexOf('\uFFFD') >= 0 ? new String(b, Charset.forName("windows-1252")) : s.replace("\uFEFF", "");
        } catch (Exception e) { return ""; }
    }

    /** Carátula reducida: imagen de la carpeta o la que trae el propio audio. null si no hay. */
    static byte[] cover(Context c, int i) {
        JSONObject x = all(c).optJSONObject(i);
        if (x == null) return null;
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
                try { r.setDataSource(c, Uri.parse(x.optString("u"))); raw = r.getEmbeddedPicture(); } finally { r.release(); }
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
