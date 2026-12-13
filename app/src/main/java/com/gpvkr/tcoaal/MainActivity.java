package com.gpvkr.tcoaal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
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
    private static final String VERSION = "0.0.2";
    private static final String ASSET_ZIP = "tcoaal_game.zip";
    private static final String DEFAULT_PATH = "/storage/emulated/0/Download/Flud/The Coffin of Andy and Leyley/www";
    private static final int REQ_EXPORT = 101;
    private static final int REQ_IMPORT = 102;

    private SharedPreferences prefs;
    private boolean embeddedMode;
    private File internalGameDir;
    private boolean extracting = false;

    private TextView statusView;
    private ProgressBar progressBar;
    private Button primaryBtn;
    private int cBg, cCard, cAccent, cAccentText, cSub, cBorder, cBtnBg, cText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("tcoaal", MODE_PRIVATE);
        internalGameDir = new File(getFilesDir(), "game");
        embeddedMode = hasEmbeddedZip();
        applyPalette();
        buildUi();
        if (embeddedMode) checkAndExtract();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (!extracting) refreshState();
    }

    private boolean hasEmbeddedZip() {
        try (InputStream is = getAssets().open(ASSET_ZIP)) { return true; }
        catch (Exception e) { return false; }
    }

    private void applyPalette() {
        if ("duo".equals(prefs.getString("theme", "crimson"))) {
            cBg = Color.parseColor("#0A0A0F"); cCard = Color.parseColor("#D8101018");
            cAccent = Color.parseColor("#E86FA3"); cAccentText = Color.parseColor("#0D0D12");
            cSub = Color.parseColor("#7CE69B"); cBorder = Color.parseColor("#55E86FA3");
            cBtnBg = Color.parseColor("#CC1B1B26"); cText = Color.parseColor("#F0EEF5");
        } else {
            cBg = Color.parseColor("#09080A"); cCard = Color.parseColor("#DE120E10");
            cAccent = Color.parseColor("#C42838"); cAccentText = Color.parseColor("#FAF5F5");
            cSub = Color.parseColor("#D88C8C"); cBorder = Color.parseColor("#66C42838");
            cBtnBg = Color.parseColor("#CC1E171A"); cText = Color.parseColor("#F2ECEB");
        }
    }

    private File getActiveGameDir() {
        return embeddedMode ? internalGameDir : new File(prefs.getString("game_path", DEFAULT_PATH));
    }

    private boolean hasStoragePerm() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    private void launchGame() {
        Intent i = new Intent(this, GameActivity.class);
        i.putExtra("gameDir", getActiveGameDir().getAbsolutePath());
        startActivity(i);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(cBg);

        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.bg_launcher);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setAlpha(0.62f);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF2080709, 0xCC0A090C, 0x550A090C}));
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(28), dp(22), dp(28), dp(22));
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(cCard);
        panelBg.setCornerRadius(dp(16));
        panelBg.setStroke(dp(1), cBorder);
        panel.setBackground(panelBg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        icLp.setMargins(0, 0, dp(14), 0);
        header.addView(icon, icLp);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("THE COFFIN OF\nANDY AND LEYLEY");
        title.setTextColor(cText);
        title.setTextSize(18);
        title.setLineSpacing(0, 1.05f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleBox.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Android Port v" + VERSION + "  •  Gerceg (@gpvkr)");
        sub.setTextColor(cSub);
        sub.setTextSize(11);
        sub.setPadding(0, dp(3), 0, 0);
        titleBox.addView(sub);

        header.addView(titleBox);
        panel.addView(header);

        statusView = new TextView(this);
        statusView.setTextColor(0xFFB8B4BC);
        statusView.setTextSize(12);
        statusView.setPadding(0, dp(14), 0, dp(6));
        panel.addView(statusView);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(-1, dp(8));
        pbLp.setMargins(0, 0, 0, dp(12));
        panel.addView(progressBar, pbLp);

        primaryBtn = makeBtn("ИГРАТЬ", cAccent, cAccentText, true);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, dp(46));
        pLp.setMargins(0, dp(8), 0, dp(12));
        panel.addView(primaryBtn, pLp);

        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        Button savesBtn = makeBtn("Сейвы", cBtnBg, cText, false);
        savesBtn.setOnClickListener(v -> showSavesDialog());
        Button setBtn = makeBtn("Настройки", cBtnBg, cText, false);
        setBtn.setOnClickListener(v -> showSettingsDialog());
        Button aboutBtn = makeBtn("О порте", cBtnBg, cText, false);
        aboutBtn.setOnClickListener(v -> showAboutDialog());

        addRowBtn(secRow, savesBtn, 0, dp(6));
        addRowBtn(secRow, setBtn, dp(3), dp(3));
        addRowBtn(secRow, aboutBtn, dp(6), 0);
        panel.addView(secRow);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(dp(420), ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        cardLp.setMargins(dp(34), dp(16), dp(24), dp(16));
        root.addView(panel, cardLp);
        setContentView(root);
    }

    private void addRowBtn(LinearLayout row, Button b, int ml, int mr) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        lp.setMargins(ml, 0, mr, 0);
        row.addView(b, lp);
    }

    private Button makeBtn(String text, int bgColor, int fgColor, boolean bold) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fgColor);
        b.setTextSize(bold ? 15 : 13);
        if (bold) b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(10));
        if (!bold) gd.setStroke(dp(1), cBorder);
        b.setBackground(gd);
        b.setPadding(dp(10), 0, dp(10), 0);
        return b;
    }

    private void refreshState() {
        if (embeddedMode) {
            boolean ready = new File(internalGameDir, ".extracted_" + VERSION).exists()
                    && new File(internalGameDir, "index.html").exists();
            progressBar.setVisibility(View.GONE);
            statusView.setText(ready ? "Ресурсы готовы • Автономный режим" : "Требуется распаковка ресурсов");
            primaryBtn.setText(ready ? "ИГРАТЬ" : "РАСПАКОВАТЬ");
            primaryBtn.setEnabled(true);
            primaryBtn.setOnClickListener(v -> { if (ready) launchGame(); else checkAndExtract(); });
            return;
        }
        if (!hasStoragePerm()) {
            statusView.setText("Нужен доступ к файлам для запуска из папки");
            primaryBtn.setText("ДАТЬ ДОСТУП К ФАЙЛАМ");
            primaryBtn.setEnabled(true);
            primaryBtn.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                }
            });
            return;
        }
        boolean found = new File(getActiveGameDir(), "index.html").exists();
        statusView.setText(found ? "Готово к запуску • Внешняя папка" : "Не найден index.html — укажи путь в Настройках");
        primaryBtn.setText(found ? "ИГРАТЬ" : "ОТКРЫТЬ НАСТРОЙКИ");
        primaryBtn.setEnabled(true);
        primaryBtn.setOnClickListener(v -> { if (found) launchGame(); else showSettingsDialog(); });
    }

    private void checkAndExtract() {
        File marker = new File(internalGameDir, ".extracted_" + VERSION);
        if (marker.exists() && new File(internalGameDir, "index.html").exists()) { refreshState(); return; }
        extracting = true;
        primaryBtn.setEnabled(false);
        primaryBtn.setText("РАСПАКОВКА...");
        progressBar.setVisibility(View.VISIBLE);
        statusView.setText("Подготовка файлов игры...");
        new Thread(() -> {
            try (InputStream is = getAssets().open(ASSET_ZIP);
                 ZipInputStream zis = new ZipInputStream(new BufferedInputStream(is))) {
                internalGameDir.mkdirs();
                byte[] buf = new byte[65536];
                int count = 0;
                ZipEntry e;
                while ((e = zis.getNextEntry()) != null) {
                    String name = e.getName();
                    if (name.startsWith("www/")) name = name.substring(4);
                    if (name.isEmpty() || name.contains("..")) continue;
                    File out = new File(internalGameDir, name);
                    if (name.startsWith("save/") && out.exists()) continue;
                    if (e.isDirectory()) { out.mkdirs(); }
                    else {
                        if (out.getParentFile() != null) out.getParentFile().mkdirs();
                        try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(out))) {
                            int n; while ((n = zis.read(buf)) > 0) bos.write(buf, 0, n);
                        }
                        if (++count % 40 == 0) {
                            int c = count;
                            runOnUiThread(() -> statusView.setText("Распаковано файлов: " + c));
                        }
                    }
                    zis.closeEntry();
                }
                marker.createNewFile();
                new File(internalGameDir, "save").mkdirs();
                extracting = false;
                runOnUiThread(this::refreshState);
            } catch (Exception ex) {
                extracting = false;
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    statusView.setText("Ошибка распаковки: " + ex.getMessage());
                    primaryBtn.setEnabled(true);
                    primaryBtn.setText("ПОВТОРИТЬ");
                });
            }
        }).start();
    }

    private void showSettingsDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(10));

        TextView tTheme = new TextView(this);
        tTheme.setText("Тема оформления:");
        tTheme.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(tTheme);

        String curTheme = prefs.getString("theme", "crimson");
        Button themeBtn = new Button(this);
        themeBtn.setAllCaps(false);
        themeBtn.setText("duo".equals(curTheme) ? "Энди и Лейли (нажми для смены)" : "Кровавая (нажми для смены)");
        themeBtn.setOnClickListener(v -> {
            String next = "duo".equals(prefs.getString("theme", "crimson")) ? "crimson" : "duo";
            prefs.edit().putString("theme", next).apply();
            recreate();
        });
        box.addView(themeBtn);

        CheckBox cbEngTitle = new CheckBox(this);
        cbEngTitle.setText("Английский логотип в главном меню");
        cbEngTitle.setChecked(prefs.getBoolean("eng_title", true));
        box.addView(cbEngTitle);

        CheckBox cbOverlay = new CheckBox(this);
        cbOverlay.setText("Показывать сенсорные кнопки");
        cbOverlay.setChecked(prefs.getBoolean("overlay_enabled", true));
        box.addView(cbOverlay);

        int initScale = prefs.getInt("overlay_scale", 100);
        TextView lblScale = new TextView(this);
        lblScale.setText("Размер кнопок: " + initScale + "%");
        lblScale.setPadding(0, dp(8), 0, 0);
        box.addView(lblScale);

        SeekBar sbScale = new SeekBar(this);
        sbScale.setMax(60);
        sbScale.setProgress(Math.max(0, Math.min(60, initScale - 70)));
        sbScale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lblScale.setText("Размер кнопок: " + (70 + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbScale);

        int initAlpha = prefs.getInt("overlay_alpha", 70);
        TextView lblAlpha = new TextView(this);
        lblAlpha.setText("Прозрачность кнопок: " + initAlpha + "%");
        lblAlpha.setPadding(0, dp(8), 0, 0);
        box.addView(lblAlpha);

        SeekBar sbAlpha = new SeekBar(this);
        sbAlpha.setMax(75);
        sbAlpha.setProgress(Math.max(0, Math.min(75, initAlpha - 25)));
        sbAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lblAlpha.setText("Прозрачность кнопок: " + (25 + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbAlpha);

        final EditText pathEdit = new EditText(this);
        if (!embeddedMode) {
            TextView lblPath = new TextView(this);
            lblPath.setText("Папка игры (www):");
            lblPath.setPadding(0, dp(10), 0, 0);
            box.addView(lblPath);
            pathEdit.setText(prefs.getString("game_path", DEFAULT_PATH));
            pathEdit.setSingleLine(true);
            pathEdit.setTextSize(12);
            box.addView(pathEdit);
        }

        sv.addView(box);
        new AlertDialog.Builder(this).setTitle("Настройки").setView(sv)
                .setPositiveButton("Сохранить", (d, w) -> {
                    SharedPreferences.Editor ed = prefs.edit()
                            .putBoolean("eng_title", cbEngTitle.isChecked())
                            .putBoolean("overlay_enabled", cbOverlay.isChecked())
                            .putInt("overlay_scale", 70 + sbScale.getProgress())
                            .putInt("overlay_alpha", 25 + sbAlpha.getProgress());
                    if (!embeddedMode) ed.putString("game_path", pathEdit.getText().toString().trim());
                    ed.apply();
                    refreshState();
                })
                .setNeutralButton("Лог ошибок", (d, w) -> showCrashLog())
                .setNegativeButton("Отмена", null).show();
    }

    private void showSavesDialog() {
        String[] items = {"Экспорт сохранений (.zip)", "Импорт сохранений (.zip)"};
        new AlertDialog.Builder(this).setTitle("Сохранения").setItems(items, (d, which) -> {
            if (which == 0) {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/zip");
                i.putExtra(Intent.EXTRA_TITLE, "tcoaal_saves.zip");
                startActivityForResult(i, REQ_EXPORT);
            } else {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_IMPORT);
            }
        }).setNegativeButton("Закрыть", null).show();
    }

    private void showAboutDialog() {
        String mode = embeddedMode ? "Автономный (ресурсы в APK)" : "Внешняя папка";
        String msg = "The Coffin of Andy and Leyley\nAndroid Port v" + VERSION
                + "\n\nАвтор порта: Gerceg\nКанал: @gpvkr («Геймпад в кармане»)\nРежим: " + mode
                + "\n\nНативная WebView-обёртка с мостом FS/zlib/crypto.";
        new AlertDialog.Builder(this).setTitle("О порте").setMessage(msg).setPositiveButton("ОК", null).show();
    }

    private void showCrashLog() {
        File logFile = new File(getFilesDir(), "crash_log.txt");
        String text = "Лог пуст.";
        if (logFile.exists()) {
            try (FileInputStream fis = new FileInputStream(logFile)) {
                byte[] d = new byte[(int) Math.min(logFile.length(), 65536)];
                int n = fis.read(d);
                text = n > 0 ? new String(d, 0, n, StandardCharsets.UTF_8) : "Лог пуст.";
            } catch (Exception e) { text = "Ошибка чтения: " + e.getMessage(); }
        }
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(18), dp(14), dp(18), dp(14));
        tv.setTextSize(12);
        sv.addView(tv);
        new AlertDialog.Builder(this).setTitle("Лог WebView").setView(sv)
                .setPositiveButton("Закрыть", null)
                .setNeutralButton("Очистить", (d, w) -> logFile.delete()).show();
    }

    private void zipFolder(File base, File dir, ZipOutputStream zos, byte[] buf) throws Exception {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            String rel = base.toURI().relativize(f.toURI()).getPath();
            if (f.isDirectory()) { zipFolder(base, f, zos, buf); }
            else {
                zos.putNextEntry(new ZipEntry(rel));
                try (FileInputStream fis = new FileInputStream(f)) {
                    int n; while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        File saveDir = new File(getActiveGameDir(), "save");
        saveDir.mkdirs();
        byte[] buf = new byte[16384];
        if (req == REQ_EXPORT) {
            try (OutputStream os = getContentResolver().openOutputStream(uri);
                 ZipOutputStream zos = new ZipOutputStream(os)) {
                zipFolder(saveDir, saveDir, zos, buf);
                Toast.makeText(this, "Сохранения экспортированы", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        } else if (req == REQ_IMPORT) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry e; int count = 0;
                while ((e = zis.getNextEntry()) != null) {
                    String name = e.getName();
                    if (name.contains("..")) continue;
                    File out = new File(saveDir, name);
                    if (e.isDirectory()) { out.mkdirs(); }
                    else {
                        if (out.getParentFile() != null) out.getParentFile().mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            int n; while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                        }
                        count++;
                    }
                    zis.closeEntry();
                }
                Toast.makeText(this, "Импортировано файлов: " + count, Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        }
    }
}
