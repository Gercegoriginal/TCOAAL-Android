package com.gpvkr.tcoaal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {
    private static final String ASSET_ZIP = "tcoaal_game.zip";
    private static final String MARKER_VERSION = "1.0.0";
    private static final int REQ_EXPORT = 101;
    private static final int REQ_IMPORT = 102;

    private TextView statusView;
    private ProgressBar progressBar;
    private Button playBtn;
    private File gameDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        gameDir = new File(getFilesDir(), "game");
        buildUi();
        checkAndExtract();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#0D0D10"));
        root.setPadding(64, 36, 64, 36);

        TextView title = new TextView(this);
        title.setText("THE COFFIN OF ANDY AND LEYLEY");
        title.setTextColor(Color.parseColor("#E6E6EA"));
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Android Port v" + MARKER_VERSION + " • Gerceg (@gpvkr)");
        sub.setTextColor(Color.parseColor("#7CE69B"));
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 6, 0, 20);
        root.addView(sub);

        statusView = new TextView(this);
        statusView.setText("Проверка файлов...");
        statusView.setTextColor(Color.parseColor("#B0B0BC"));
        statusView.setTextSize(14);
        statusView.setGravity(Gravity.CENTER);
        root.addView(statusView);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(620, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.setMargins(0, 12, 0, 24);
        root.addView(progressBar, pbLp);

        playBtn = makeBtn("ИГРАТЬ", "#E86FA3", "#0D0D10");
        playBtn.setEnabled(false);
        playBtn.setOnClickListener(v -> startActivity(new Intent(this, GameActivity.class)));
        root.addView(playBtn);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.setMargins(0, 16, 0, 0);

        Button expBtn = makeBtn("Экспорт сейвов", "#22222A", "#E6E6EA");
        expBtn.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_TITLE, "tcoaal_saves.zip");
            startActivityForResult(i, REQ_EXPORT);
        });
        Button impBtn = makeBtn("Импорт сейвов", "#22222A", "#E6E6EA");
        impBtn.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        });
        Button logBtn = makeBtn("Лог ошибок", "#22222A", "#E6E6EA");
        logBtn.setOnClickListener(v -> showCrashLog());

        row.addView(expBtn);
        row.addView(impBtn);
        row.addView(logBtn);
        root.addView(row, rLp);
        setContentView(root);
    }

    private Button makeBtn(String text, String bgHex, String fgHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setBackgroundColor(Color.parseColor(bgHex));
        b.setTextColor(Color.parseColor(fgHex));
        b.setPadding(34, 18, 34, 18);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(10, 6, 10, 6);
        b.setLayoutParams(lp);
        return b;
    }

    private void checkAndExtract() {
        File marker = new File(gameDir, ".extracted_" + MARKER_VERSION);
        if (marker.exists() && new File(gameDir, "index.html").exists()) {
            progressBar.setVisibility(View.GONE);
            statusView.setText("Готово к запуску");
            playBtn.setEnabled(true);
            return;
        }
        new Thread(() -> {
            try {
                InputStream is = getAssets().open(ASSET_ZIP);
                runOnUiThread(() -> statusView.setText("Распаковка ресурсов игры..."));
                gameDir.mkdirs();
                byte[] buf = new byte[65536];
                int count = 0;
                try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(is))) {
                    ZipEntry e;
                    while ((e = zis.getNextEntry()) != null) {
                        String name = e.getName();
                        if (name.startsWith("www/")) name = name.substring(4);
                        if (name.isEmpty() || name.contains("..")) continue;
                        if (name.startsWith("save/") && new File(gameDir, name).exists()) continue;
                        File out = new File(gameDir, name);
                        if (e.isDirectory()) {
                            out.mkdirs();
                        } else {
                            if (out.getParentFile() != null) out.getParentFile().mkdirs();
                            try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(out))) {
                                int n;
                                while ((n = zis.read(buf)) > 0) bos.write(buf, 0, n);
                            }
                            if (++count % 50 == 0) {
                                int c = count;
                                runOnUiThread(() -> statusView.setText("Распаковано файлов: " + c));
                            }
                        }
                        zis.closeEntry();
                    }
                }
                marker.createNewFile();
                new File(gameDir, "save").mkdirs();
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    statusView.setText("Распаковка завершена");
                    playBtn.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    statusView.setText("Нет архива " + ASSET_ZIP + " в APK (" + e.getMessage() + ")");
                });
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        File saveDir = new File(gameDir, "save");
        saveDir.mkdirs();
        byte[] buf = new byte[16384];
        if (req == REQ_EXPORT) {
            try (OutputStream os = getContentResolver().openOutputStream(uri);
                 ZipOutputStream zos = new ZipOutputStream(os)) {
                File[] files = saveDir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (!f.isFile()) continue;
                        zos.putNextEntry(new ZipEntry(f.getName()));
                        try (FileInputStream fis = new FileInputStream(f)) {
                            int n;
                            while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                        }
                        zos.closeEntry();
                    }
                }
                Toast.makeText(this, "Сохранения экспортированы", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (req == REQ_IMPORT) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry e;
                int nFiles = 0;
                while ((e = zis.getNextEntry()) != null) {
                    if (e.isDirectory()) continue;
                    File out = new File(saveDir, new File(e.getName()).getName());
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    nFiles++;
                }
                Toast.makeText(this, "Импортировано файлов: " + nFiles, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showCrashLog() {
        File logFile = new File(gameDir, "crash_log.txt");
        String text = "Лог пуст.";
        if (logFile.exists()) {
            try (FileInputStream fis = new FileInputStream(logFile)) {
                byte[] d = new byte[(int) Math.min(logFile.length(), 65536)];
                int n = fis.read(d);
                text = n > 0 ? new String(d, 0, n, StandardCharsets.UTF_8) : "Лог пуст.";
            } catch (Exception e) { text = "Ошибка: " + e.getMessage(); }
        }
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextIsSelectable(true);
        tv.setPadding(24, 24, 24, 24);
        tv.setTextSize(12);
        sv.addView(tv);
        new AlertDialog.Builder(this).setTitle("Лог WebView").setView(sv)
                .setPositiveButton("Закрыть", null)
                .setNeutralButton("Очистить", (d, w) -> logFile.delete()).show();
    }
}
