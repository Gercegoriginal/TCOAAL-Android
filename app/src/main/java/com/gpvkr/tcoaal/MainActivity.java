package com.gpvkr.tcoaal;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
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
    private ThemeUi ui;
    private boolean embeddedMode, extracting = false;
    private File internalGameDir;
    private TextView statusView;
    private ProgressBar progressBar;
    private Button primaryBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("tcoaal", MODE_PRIVATE);
        ui = new ThemeUi(this, prefs);
        internalGameDir = new File(getFilesDir(), "game");
        embeddedMode = hasEmbeddedZip();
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

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ui.bg);

        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.bg_launcher);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setAlpha(0.65f);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF0080709, 0xC80A090C, 0x450A090C}));
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(ui.dp(26), ui.dp(22), ui.dp(26), ui.dp(22));
        panel.setBackground(ui.roundBox(ui.card, ui.border, 16));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48));
        icLp.setMargins(0, 0, ui.dp(14), 0);
        header.addView(icon, icLp);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = ui.label("THE COFFIN OF\nANDY AND LEYLEY", 18, true, ui.text);
        title.setLineSpacing(0, 1.05f);
        titleBox.addView(title);
        TextView sub = ui.label("Android Port v" + VERSION + "  •  Gerceg (@gpvkr)", 11, false, ui.sub);
        sub.setPadding(0, ui.dp(3), 0, 0);
        titleBox.addView(sub);
        header.addView(titleBox);
        panel.addView(header);

        statusView = ui.label("", 12, false, ui.dimText);
        statusView.setPadding(0, ui.dp(14), 0, ui.dp(6));
        panel.addView(statusView);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(-1, ui.dp(8));
        pbLp.setMargins(0, 0, 0, ui.dp(10));
        panel.addView(progressBar, pbLp);

        primaryBtn = ui.button("ИГРАТЬ", true);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, ui.dp(46));
        pLp.setMargins(0, ui.dp(8), 0, ui.dp(12));
        panel.addView(primaryBtn, pLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button savesBtn = ui.button("Сейвы", false);
        savesBtn.setOnClickListener(v -> showSavesDialog());
        Button setBtn = ui.button("Настройки", false);
        setBtn.setOnClickListener(v -> showSettingsDialog());
        Button aboutBtn = ui.button("О порте", false);
        aboutBtn.setOnClickListener(v -> showAboutDialog());
        addRowBtn(row, savesBtn, 0, ui.dp(6));
        addRowBtn(row, setBtn, ui.dp(3), ui.dp(3));
        addRowBtn(row, aboutBtn, ui.dp(6), 0);
        panel.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button tgBtn = ui.button("Канал @gpvkr", false);
        tgBtn.setOnClickListener(v -> openUrl("https://t.me/gpvkr"));
        Button donBtn = ui.button("Поддержать", false);
        donBtn.setOnClickListener(v -> openUrl("https://pay.cloudtips.ru/p/9e6f6421"));
        addRowBtn(row2, tgBtn, 0, ui.dp(4));
        addRowBtn(row2, donBtn, ui.dp(4), 0);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.setMargins(0, ui.dp(8), 0, 0);
        panel.addView(row2, r2Lp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(ui.dp(420), ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        cardLp.setMargins(ui.dp(34), ui.dp(16), ui.dp(24), ui.dp(16));
        root.addView(panel, cardLp);
        setContentView(root);
    }

    private void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Toast.makeText(this, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show(); }
    }

    private void addRowBtn(LinearLayout row, Button b, int ml, int mr) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        lp.setMargins(ml, 0, mr, 0);
        row.addView(b, lp);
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
        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(ui.label("Тема оформления:", 12, true, ui.dimText));
        Button themeBtn = ui.button(ui.isDuo ? "Энди и Лейли  ↻" : "Кровавая  ↻", false);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        tbLp.setMargins(0, ui.dp(4), 0, ui.dp(10));
        themeBtn.setOnClickListener(v -> {
            prefs.edit().putString("theme", ui.isDuo ? "crimson" : "duo").apply();
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            recreate();
        });
        box.addView(themeBtn, tbLp);

        box.addView(ui.label("Сенсорное управление:", 12, true, ui.dimText));
        final String[] stickMode = {prefs.getString("stick_mode", "floating")};
        Button stickBtn = ui.button("dpad".equals(stickMode[0]) ? "Режим: Крестовина  ↻" : "Режим: Плавающий стик  ↻", false);
        stickBtn.setOnClickListener(v -> {
            stickMode[0] = "dpad".equals(stickMode[0]) ? "floating" : "dpad";
            stickBtn.setText("dpad".equals(stickMode[0]) ? "Режим: Крестовина  ↻" : "Режим: Плавающий стик  ↻");
        });
        box.addView(stickBtn, tbLp);

        CheckBox cbEng = ui.checkBox("Английский логотип в главном меню", prefs.getBoolean("eng_title", true));
        CheckBox cbDt = ui.checkBox("Двойной тап по стику = бег", prefs.getBoolean("double_tap_run", true));
        CheckBox cbOv = ui.checkBox("Показывать сенсорные кнопки", prefs.getBoolean("overlay_enabled", true));
        box.addView(cbEng);
        box.addView(cbDt);
        box.addView(cbOv);

        int initScale = prefs.getInt("overlay_scale", 100);
        TextView lblScale = ui.label("Размер кнопок: " + initScale + "%", 12, false, ui.dimText);
        lblScale.setPadding(0, ui.dp(8), 0, 0);
        box.addView(lblScale);
        SeekBar sbScale = ui.seekBar(60, Math.max(0, Math.min(60, initScale - 70)));
        sbScale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lblScale.setText("Размер кнопок: " + (70 + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbScale);

        int initAlpha = prefs.getInt("overlay_alpha", 70);
        TextView lblAlpha = ui.label("Прозрачность кнопок: " + initAlpha + "%", 12, false, ui.dimText);
        lblAlpha.setPadding(0, ui.dp(8), 0, 0);
        box.addView(lblAlpha);
        SeekBar sbAlpha = ui.seekBar(75, Math.max(0, Math.min(75, initAlpha - 25)));
        sbAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lblAlpha.setText("Прозрачность кнопок: " + (25 + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbAlpha);

        final EditText pathEdit = new EditText(this);
        if (!embeddedMode) {
            TextView lp = ui.label("Папка игры (www):", 12, false, ui.dimText);
            lp.setPadding(0, ui.dp(10), 0, ui.dp(4));
            box.addView(lp);
            pathEdit.setText(prefs.getString("game_path", DEFAULT_PATH));
            pathEdit.setSingleLine(true);
            pathEdit.setTextSize(12);
            pathEdit.setTextColor(ui.text);
            pathEdit.setBackground(ui.roundBox(ui.btnBg, ui.border, 8));
            pathEdit.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            box.addView(pathEdit);
        }

        Button logBtn = ui.button("Лог", false);
        logBtn.setOnClickListener(v -> { dlgRef[0].dismiss(); showCrashLog(); });
        Button cancelBtn = ui.button("Отмена", false);
        cancelBtn.setOnClickListener(v -> dlgRef[0].dismiss());
        Button saveBtn = ui.button("Сохранить", true);
        saveBtn.setOnClickListener(v -> {
            SharedPreferences.Editor ed = prefs.edit()
                    .putString("stick_mode", stickMode[0])
                    .putBoolean("eng_title", cbEng.isChecked())
                    .putBoolean("double_tap_run", cbDt.isChecked())
                    .putBoolean("overlay_enabled", cbOv.isChecked())
                    .putInt("overlay_scale", 70 + sbScale.getProgress())
                    .putInt("overlay_alpha", 25 + sbAlpha.getProgress());
            if (!embeddedMode) ed.putString("game_path", pathEdit.getText().toString().trim());
            ed.apply();
            dlgRef[0].dismiss();
            refreshState();
        });
        dlgRef[0] = ui.showDialog("Настройки", box, logBtn, cancelBtn, saveBtn);
        dlgRef[0].setOnDismissListener(d -> hideSystemUi());
    }

    private void showSavesDialog() {
        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        Button expBtn = ui.button("Экспорт сохранений (.zip)", false);
        expBtn.setOnClickListener(v -> {
            dlgRef[0].dismiss();
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_TITLE, "tcoaal_saves.zip");
            startActivityForResult(i, REQ_EXPORT);
        });
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-1, ui.dp(42));
        bLp.setMargins(0, 0, 0, ui.dp(8));
        box.addView(expBtn, bLp);

        Button impBtn = ui.button("Импорт сохранений (.zip)", false);
        impBtn.setOnClickListener(v -> {
            dlgRef[0].dismiss();
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        });
        box.addView(impBtn, new LinearLayout.LayoutParams(-1, ui.dp(42)));

        Button closeBtn = ui.button("Закрыть", true);
        closeBtn.setOnClickListener(v -> dlgRef[0].dismiss());
        dlgRef[0] = ui.showDialog("Сохранения", box, closeBtn);
        dlgRef[0].setOnDismissListener(d -> hideSystemUi());
    }

    private void showAboutDialog() {
        final Dialog[] dlgRef = new Dialog[1];
        String mode = embeddedMode ? "Автономный (ресурсы в APK)" : "Внешняя папка";
        TextView tv = ui.label("The Coffin of Andy and Leyley\nAndroid Port v" + VERSION
                + "\n\nАвтор порта: Gerceg\nКанал: @gpvkr («Геймпад в кармане»)\nРежим: " + mode
                + "\n\nНативная WebView-обёртка с мостом FS/zlib/crypto и плавающим стиком.", 13, false, ui.text);
        Button okBtn = ui.button("ОК", true);
        okBtn.setOnClickListener(v -> dlgRef[0].dismiss());
        dlgRef[0] = ui.showDialog("О порте", tv, okBtn);
        dlgRef[0].setOnDismissListener(d -> hideSystemUi());
    }

    private void showCrashLog() {
        final Dialog[] dlgRef = new Dialog[1];
        File logFile = new File(getFilesDir(), "crash_log.txt");
        String text = "Лог пуст.";
        if (logFile.exists()) {
            try (FileInputStream fis = new FileInputStream(logFile)) {
                byte[] d = new byte[(int) Math.min(logFile.length(), 65536)];
                int n = fis.read(d);
                text = n > 0 ? new String(d, 0, n, StandardCharsets.UTF_8) : "Лог пуст.";
            } catch (Exception e) { text = "Ошибка чтения: " + e.getMessage(); }
        }
        TextView tv = ui.label(text, 11, false, ui.dimText);
        tv.setTextIsSelectable(true);
        Button clrBtn = ui.button("Очистить", false);
        clrBtn.setOnClickListener(v -> { logFile.delete(); dlgRef[0].dismiss(); });
        Button closeBtn = ui.button("Закрыть", true);
        closeBtn.setOnClickListener(v -> dlgRef[0].dismiss());
        dlgRef[0] = ui.showDialog("Лог WebView", tv, clrBtn, closeBtn);
        dlgRef[0].setOnDismissListener(d -> hideSystemUi());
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

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
}
