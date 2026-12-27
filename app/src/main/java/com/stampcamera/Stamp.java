package com.stampcamera;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Locale;

/** Isi stempel dan cara menggambarnya. Dipakai untuk pratinjau dan hasil foto. */
final class Stamp {
    static final int[] WARNA = {0xFFFFC107, 0xFFFFFFFF, 0xFFD4A017, 0xFFF48FB1, 0xFF81D4FA};
    static final String[] NAMA_WARNA = {"Kuning", "Putih", "Emas", "Merah muda", "Biru muda"};

    final SharedPreferences p;
    private final Context c;
    private Bitmap logo;
    private String logoDimuat = "";

    Stamp(Context c) {
        this.c = c;
        p = c.getSharedPreferences("stamp", 0);
    }

    long waktu() {
        long manual = p.getLong("waktu", 0);
        return manual > 0 ? manual : System.currentTimeMillis();
    }

    static File fileLogo(Context c) {
        return new File(c.getFilesDir(), "logo");
    }

    private Bitmap logo() {
        File f = fileLogo(c);
        String kunci = f.exists() ? String.valueOf(f.lastModified()) : "";
        if (!kunci.equals(logoDimuat)) {
            logoDimuat = kunci;
            logo = null;
            if (f.exists()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getPath(), o);
                o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 600);
                o.inJustDecodeBounds = false;
                logo = BitmapFactory.decodeFile(f.getPath(), o);
            }
        }
        return logo;
    }

    void gambar(Canvas k, int w, int h) {
        float u = Math.min(w, h) / 100f; // satuan ukuran mengikuti lebar foto
        Locale id = new Locale("id", "ID");
        long t = waktu();
        int warna = WARNA[p.getInt("warna", 0)];

        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setShadowLayer(u * 0.8f, 0, u * 0.3f, 0xCC000000);

        float x = 3 * u, bawah = h - 4 * u;
        // Baris teks di bawah jam, digambar dari bawah ke atas
        String[] baris = {
                p.getString("mempelai", ""),
                p.getString("tempat", ""),
                p.getString("catatan", ""),
                p.getString("studio", "")};
        cat.setColor(Color.WHITE);
        cat.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
        float y = bawah;
        for (int i = baris.length - 1; i >= 0; i--) {
            if (baris[i].isEmpty()) continue;
            cat.setTextSize((i == 0 ? 6.2f : 4.2f) * u);
            float lebar = cat.measureText(baris[i]);
            if (lebar > w - 2 * x) cat.setTextSize(cat.getTextSize() * (w - 2 * x) / lebar);
            k.drawText(baris[i], x, y, cat);
            y -= cat.getTextSize() * 1.3f;
        }

        String jam = new SimpleDateFormat("HH:mm", id).format(t);
        cat.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
        cat.setTextSize(13 * u);
        float yJam = y - u;
        float kanan = x;
        if (p.getBoolean("jam", true)) {
            k.drawText(jam, x, yJam, cat);
            kanan = x + cat.measureText(jam) + 2.5f * u;
            cat.setColor(warna);
            k.drawRect(kanan, yJam - 10 * u, kanan + 0.6f * u, yJam + 0.5f * u, cat);
            kanan += 2.8f * u;
        }
        if (p.getBoolean("tanggal", true)) {
            cat.setColor(Color.WHITE);
            cat.setTextSize(4.3f * u);
            k.drawText(new SimpleDateFormat("d MMMM yyyy", id).format(t), kanan, yJam - 5.8f * u, cat);
            k.drawText(new SimpleDateFormat("EEEE", id).format(t), kanan, yJam - 0.4f * u, cat);
        }

        Bitmap l = logo();
        if (l != null) {
            float lw = 22 * u, lh = lw * l.getHeight() / l.getWidth();
            if (lh > 22 * u) {
                lw = lw * 22 * u / lh;
                lh = 22 * u;
            }
            k.drawBitmap(l, null, new RectF(w - x - lw, 3 * u, w - x, 3 * u + lh),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
        }
    }
}
