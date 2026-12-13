package com.gpvkr.tcoaal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String DEFAULT_PATH = "/storage/emulated/0/Download/Flud/The Coffin of Andy and Leyley/www";
    private SharedPreferences prefs;
    private EditText pathInput;
    private TextView statusView;
    private Button permBtn, playBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("tcoaal", MODE_PRIVATE);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#0D0D10"));
        root.setPadding(64, 28, 64, 28);

        TextView title = new TextView(this);
        title.setText("THE COFFIN OF ANDY AND LEYLEY");
        title.setTextColor(Color.parseColor("#E6E6EA"));
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Test Launcher v0.0.1 • Gerceg (@gpvkr)");
        sub.setTextColor(Color.parseColor("#7CE69B"));
        sub.setTextSize(12);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 4, 0, 14);
        root.addView(sub);

        pathInput = new EditText(this);
        pathInput.setText(prefs.getString("game_path", DEFAULT_PATH));
        pathInput.setTextColor(Color.WHITE);
        pathInput.setBackgroundColor(Color.parseColor("#1A1A22"));
        pathInput.setTextSize(12);
        pathInput.setSingleLine(true);
        pathInput.setPadding(18, 12, 18, 12);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        eLp.setMargins(0, 0, 0, 12);
        root.addView(pathInput, eLp);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#B0B0BC"));
        statusView.setTextSize(13);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, 0, 0, 14);
        root.addView(statusView);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        permBtn = makeBtn("Доступ к файлам", "#3A2A4A", "#E6E6EA");
        permBtn.setOnClickListener(v -> requestAllFiles());

        Button checkBtn = makeBtn("Проверить путь", "#22222A", "#E6E6EA");
        checkBtn.setOnClickListener(v -> {
            prefs.edit().putString("game_path", pathInput.getText().toString().trim()).apply();
            refreshState();
        });

        playBtn = makeBtn("ИГРАТЬ", "#E86FA3", "#0D0D10");
        playBtn.setEnabled(false);
        playBtn.setOnClickListener(v -> {
            String dir = pathInput.getText().toString().trim();
            prefs.edit().putString("game_path", dir).apply();
            Intent i = new Intent(this, GameActivity.class);
            i.putExtra("gameDir", dir);
            startActivity(i);
        });

        Button logBtn = makeBtn("Лог ошибок", "#22222A", "#E6E6EA");
        logBtn.setOnClickListener(v -> showCrashLog());

        row.addView(permBtn);
        row.addView(checkBtn);
        row.addView(playBtn);
        row.addView(logBtn);
        root.addView(row);
        setContentView(root);
    }

    private Button makeBtn(String text, String bgHex, String fgHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setBackgroundColor(Color.parseColor(bgHex));
        b.setTextColor(Color.parseColor(fgHex));
        b.setPadding(26, 16, 26, 16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(8, 4, 8, 4);
        b.setLayoutParams(lp);
        return b;
    }

    private boolean hasStoragePerm() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }
    }

    private void refreshState() {
        boolean perm = hasStoragePerm();
        permBtn.setVisibility(perm ? View.GONE : View.VISIBLE);
        if (!perm) {
            statusView.setText("Нужен доступ ко всем файлам (нажми кнопку ниже)");
            playBtn.setEnabled(false);
            return;
        }
        String p = pathInput.getText().toString().trim();
        File idx = new File(p, "index.html");
        if (idx.exists()) {
            statusView.setText("Найдено: " + p);
            playBtn.setEnabled(true);
        } else {
            statusView.setText("Не найден index.html в: " + p);
            playBtn.setEnabled(false);
        }
    }

    private void showCrashLog() {
        File logFile = new File(getFilesDir(), "crash_log.txt");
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
