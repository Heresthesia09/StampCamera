package com.stampcamera;

import android.Manifest;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.core.Camera;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends ComponentActivity {
    private static final int PILIH_FOTO = 1, PILIH_LOGO = 2;
    private static final int[] TIMER = {0, 3, 10};

    private Stamp stamp;
    private PreviewView pratinjau;
    private View lapisan;
    private FrameLayout bingkai;
    private Camera kamera;
    private ImageCapture jepret;
    private boolean depan, flash, sibuk;
    private int timer;
    private float zoom = 1f;
    private TextView hitung;
    private Button tombolFlash, tombolZoom, tombolTimer, tombolRasio;
    private CountDownTimer mundur;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        stamp = new Stamp(this);

        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        akar.setBackgroundColor(Color.BLACK);
        akar.setFitsSystemWindows(true);

        LinearLayout atas = baris(akar);
        tombol(atas, "Setelan", v -> setelan());
        tombolFlash = tombol(atas, "Flash mati", v -> {
            flash = !flash;
            tombolFlash.setText(flash ? "Flash nyala" : "Flash mati");
            if (jepret != null) jepret.setFlashMode(flash
                    ? ImageCapture.FLASH_MODE_ON : ImageCapture.FLASH_MODE_OFF);
        });
        tombol(atas, "Balik", v -> {
            depan = !depan;
            zoom = 1f;
            mulaiKamera();
        });

        FrameLayout tengah = new FrameLayout(this);
        akar.addView(tengah, new LinearLayout.LayoutParams(-1, 0, 1));
        bingkai = new FrameLayout(this);
        tengah.addView(bingkai, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        pratinjau = new PreviewView(this);
        pratinjau.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        pratinjau.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        bingkai.addView(pratinjau);
        lapisan = new View(this) {
            @Override
            protected void onDraw(Canvas k) {
                if (stamp.p.getBoolean("kisi", false)) {
                    Paint g = new Paint();
                    g.setColor(0x88FFFFFF);
                    g.setStrokeWidth(2);
                    for (int i = 1; i < 3; i++) {
                        k.drawLine(getWidth() * i / 3f, 0, getWidth() * i / 3f, getHeight(), g);
                        k.drawLine(0, getHeight() * i / 3f, getWidth(), getHeight() * i / 3f, g);
                    }
                }
                stamp.gambar(k, getWidth(), getHeight());
                postInvalidateDelayed(1000);
            }
        };
        bingkai.addView(lapisan);
        hitung = new TextView(this);
        hitung.setTextSize(90);
        hitung.setTextColor(Color.WHITE);
        hitung.setGravity(Gravity.CENTER);
        bingkai.addView(hitung, new FrameLayout.LayoutParams(-1, -1));
        tengah.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> aturBingkai());

        LinearLayout alat = baris(akar);
        tombolRasio = tombol(alat, rasio169() ? "9:16" : "3:4", v -> {
            stamp.p.edit().putBoolean("rasio169", !rasio169()).apply();
            tombolRasio.setText(rasio169() ? "9:16" : "3:4");
            aturBingkai();
            mulaiKamera();
        });
        tombolTimer = tombol(alat, "Timer 0", v -> {
            timer = (timer + 1) % TIMER.length;
            tombolTimer.setText("Timer " + TIMER[timer]);
        });
        tombolZoom = tombol(alat, "1x", v -> {
            zoom = zoom == 1f ? 2f : 1f;
            terapkanZoom();
        });

        LinearLayout bawah = baris(akar);
        tombol(bawah, "Foto Lokal", v -> pilihGambar(PILIH_FOTO));
        Button rana = tombol(bawah, "⬤", v -> potretDenganTimer());
        rana.setTextSize(34);
        tombol(bawah, "Templat", v -> templat());
        setContentView(akar);

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            mulaiKamera();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(req, izin, hasil);
        if (hasil.length > 0 && hasil[0] == PackageManager.PERMISSION_GRANTED) mulaiKamera();
        else pesan("Izin kamera ditolak. Foto Lokal tetap bisa dipakai.");
    }

    private LinearLayout baris(LinearLayout induk) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER);
        induk.addView(l, new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    private Button tombol(LinearLayout l, String teks, View.OnClickListener klik) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(teks);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setOnClickListener(klik);
        l.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private boolean rasio169() {
        return stamp.p.getBoolean("rasio169", false);
    }

    private void aturBingkai() {
        View induk = (View) bingkai.getParent();
        int w = induk.getWidth(), h = induk.getHeight();
        if (w == 0 || h == 0) return;
        float r = rasio169() ? 16f / 9 : 4f / 3;
        int bw = Math.min(w, Math.round(h / r));
        int bh = Math.round(bw * r);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bingkai.getLayoutParams();
        if (lp.width == bw && lp.height == bh) return;
        lp.width = bw;
        lp.height = bh;
        bingkai.post(bingkai::requestLayout);
    }

    private void mulaiKamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        var masaDepan = ProcessCameraProvider.getInstance(this);
        masaDepan.addListener(() -> {
            try {
                ProcessCameraProvider penyedia = masaDepan.get();
                int r = rasio169() ? AspectRatio.RATIO_16_9 : AspectRatio.RATIO_4_3;
                Preview lihat = new Preview.Builder().setTargetAspectRatio(r).build();
                lihat.setSurfaceProvider(pratinjau.getSurfaceProvider());
                jepret = new ImageCapture.Builder().setTargetAspectRatio(r)
                        .setFlashMode(flash ? ImageCapture.FLASH_MODE_ON : ImageCapture.FLASH_MODE_OFF)
                        .build();
                penyedia.unbindAll();
                kamera = penyedia.bindToLifecycle(this, depan
                        ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA,
                        lihat, jepret);
                // Pratinjau kamera depan bawaannya seperti cermin
                pratinjau.setScaleX(depan && !stamp.p.getBoolean("cermin", true) ? -1 : 1);
                terapkanZoom();
            } catch (Exception e) {
                pesan("Kamera tidak bisa dibuka");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void terapkanZoom() {
        if (kamera != null) {
            var z = kamera.getCameraInfo().getZoomState().getValue();
            if (z != null) zoom = Math.min(zoom, z.getMaxZoomRatio());
            kamera.getCameraControl().setZoomRatio(zoom);
        }
        tombolZoom.setText(zoom == 1f ? "1x" : "2x");
    }

    private void potretDenganTimer() {
        if (jepret == null || sibuk) return;
        sibuk = true;
        if (TIMER[timer] == 0) {
            potret();
            return;
        }
        mundur = new CountDownTimer(TIMER[timer] * 1000L, 200) {
            @Override
            public void onTick(long sisa) {
                hitung.setText(String.valueOf((sisa + 999) / 1000));
            }

            @Override
            public void onFinish() {
                hitung.setText("");
                potret();
            }
        }.start();
    }

    private void potret() {
        File sementara = new File(getCacheDir(), "jepret.jpg");
        boolean balik = depan && stamp.p.getBoolean("cermin", true);
        jepret.takePicture(new ImageCapture.OutputFileOptions.Builder(sementara).build(),
                ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(ImageCapture.OutputFileResults hasil) {
                        simpan(ImageDecoder.createSource(sementara), balik);
                    }

                    @Override
                    public void onError(ImageCaptureException e) {
                        sibuk = false;
                        pesan("Gagal memotret");
                    }
                });
    }

    /** Tempel stempel ke foto lalu simpan ke galeri (Pictures/StampCamera). */
    private void simpan(ImageDecoder.Source sumber, boolean balik) {
        sibuk = true;
        new Thread(() -> {
            String info = "Tersimpan di galeri (StampCamera)";
            try {
                Bitmap foto = ImageDecoder.decodeBitmap(sumber, (d, i, s) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    d.setMutableRequired(true);
                    int sisi = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
                    if (sisi > 3200) d.setTargetSampleSize((sisi + 3199) / 3200);
                });
                if (balik) {
                    Matrix m = new Matrix();
                    m.setScale(-1, 1);
                    Bitmap cermin = Bitmap.createBitmap(foto, 0, 0, foto.getWidth(), foto.getHeight(), m, true);
                    foto = cermin.copy(Bitmap.Config.ARGB_8888, true);
                }
                stamp.gambar(new Canvas(foto), foto.getWidth(), foto.getHeight());
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, "Stamp_"
                        + new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
                        .format(System.currentTimeMillis()) + ".jpg");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/StampCamera");
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("Galeri menolak");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (!foto.compress(Bitmap.CompressFormat.JPEG, 93, out))
                        throw new IOException("Kompres gagal");
                }
            } catch (IOException e) {
                info = "Gagal menyimpan: " + e.getMessage();
            }
            String akhir = info;
            runOnUiThread(() -> {
                sibuk = false;
                pesan(akhir);
            });
        }).start();
    }

    private void pilihGambar(int kode) {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), kode);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == PILIH_FOTO) {
            simpan(ImageDecoder.createSource(getContentResolver(), data.getData()), false);
        } else if (req == PILIH_LOGO) {
            try (InputStream in = getContentResolver().openInputStream(data.getData());
                 OutputStream out = new FileOutputStream(Stamp.fileLogo(this))) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            } catch (IOException e) {
                pesan("Gagal mengambil logo");
            }
        }
    }

    private LinearLayout dialog(String judul) {
        ScrollView s = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(48, 24, 48, 24);
        s.addView(l);
        new AlertDialog.Builder(this).setTitle(judul).setView(s)
                .setPositiveButton("Selesai", null).show();
        return l;
    }

    private void saklar(LinearLayout l, String teks, String kunci, boolean awal, Runnable lalu) {
        Switch s = new Switch(this);
        s.setText(teks);
        s.setChecked(stamp.p.getBoolean(kunci, awal));
        s.setPadding(0, 20, 0, 20);
        s.setOnCheckedChangeListener((v, nyala) -> {
            stamp.p.edit().putBoolean(kunci, nyala).apply();
            lapisan.invalidate();
            if (lalu != null) lalu.run();
        });
        l.addView(s);
    }

    private void isian(LinearLayout l, String label, String kunci) {
        EditText e = new EditText(this);
        e.setHint(label);
        e.setSingleLine(true);
        e.setText(stamp.p.getString(kunci, ""));
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                stamp.p.edit().putString(kunci, s.toString().trim()).apply();
                lapisan.invalidate();
            }
        });
        l.addView(e);
    }

    private Button biasa(LinearLayout l, String teks, View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(teks);
        b.setAllCaps(false);
        b.setOnClickListener(klik);
        l.addView(b);
        return b;
    }

    private void setelan() {
        LinearLayout l = dialog("Setelan");
        saklar(l, "Garis kisi", "kisi", false, null);
        saklar(l, "Mode cermin (kamera depan)", "cermin", true, this::mulaiKamera);
    }

    private String labelWaktu() {
        boolean manual = stamp.p.getLong("waktu", 0) > 0;
        return (manual ? "Waktu pilihan: " : "Waktu otomatis: ")
                + new SimpleDateFormat("EEEE, d MMMM yyyy HH:mm", new Locale("id", "ID")).format(stamp.waktu());
    }

    private void templat() {
        LinearLayout l = dialog("Edit templat");
        isian(l, "Nama mempelai (mis. Siti & Budi)", "mempelai");
        isian(l, "Tempat acara", "tempat");
        isian(l, "Catatan", "catatan");
        isian(l, "Nama studio / fotografer", "studio");

        Button[] w = new Button[1];
        w[0] = biasa(l, labelWaktu(), v -> {
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(stamp.waktu());
            new DatePickerDialog(this, (dp, y, m, d) -> new TimePickerDialog(this, (tp, jam, menit) -> {
                k.set(y, m, d, jam, menit);
                stamp.p.edit().putLong("waktu", k.getTimeInMillis()).apply();
                w[0].setText(labelWaktu());
                lapisan.invalidate();
            }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), true).show(),
                    k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show();
        });
        biasa(l, "Kembali ke waktu otomatis", v -> {
            stamp.p.edit().remove("waktu").apply();
            w[0].setText(labelWaktu());
            lapisan.invalidate();
        });
        saklar(l, "Tampilkan jam", "jam", true, null);
        saklar(l, "Tampilkan tanggal dan hari", "tanggal", true, null);

        biasa(l, "Warna garis", v -> new AlertDialog.Builder(this)
                .setItems(Stamp.NAMA_WARNA, (d, i) -> {
                    stamp.p.edit().putInt("warna", i).apply();
                    lapisan.invalidate();
                }).show());
        biasa(l, "Tambah / ganti logo", v -> pilihGambar(PILIH_LOGO));
        biasa(l, "Hapus logo", v -> {
            Stamp.fileLogo(this).delete();
            lapisan.invalidate();
        });
    }

    private void pesan(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (mundur != null) mundur.cancel();
        super.onDestroy();
    }
}
