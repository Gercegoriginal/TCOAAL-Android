package com.gpvkr.tcoaal;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;

public class GameActivity extends Activity {
    private static final String VIRTUAL_HOST = "tcoaal.local";
    private WebView webView;
    private TouchOverlayView overlay;
    private File gameDir, logFile;
    private SharedPreferences prefs;
    private ThemeUi ui;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hideSystemUi();
        prefs = getSharedPreferences("tcoaal", MODE_PRIVATE);
        ui = new ThemeUi(this, prefs);

        String ext = getIntent().getStringExtra("gameDir");
        gameDir = (ext != null && !ext.isEmpty()) ? new File(ext) : new File(getFilesDir(), "game");
        logFile = new File(getFilesDir(), "crash_log.txt");
        if (logFile.exists()) logFile.delete();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        webView.addJavascriptInterface(new TcoaalBridge(), "TcoaalBridge");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    appendLog("[JS] " + cm.message() + " (" + cm.sourceId() + ":" + cm.lineNumber() + ")");
                }
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri uri = req.getUrl();
                if (!VIRTUAL_HOST.equals(uri.getHost())) return null;
                String path = uri.getPath();
                if (path == null || path.equals("/")) path = "/index.html";
                if (path.startsWith("/")) path = path.substring(1);
                try {
                    Map<String, String> h = new HashMap<>();
                    h.put("Access-Control-Allow-Origin", "*");
                    if ("__android_shim.js".equals(path)) {
                        return new WebResourceResponse("application/javascript", "UTF-8", 200, "OK", h,
                                getAssets().open("android_shim.js"));
                    }
                    File target = new File(gameDir, path);
                    if (!target.exists() || !target.isFile()) {
                        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", h,
                                new ByteArrayInputStream(new byte[0]));
                    }
                    if ("index.html".equals(path)) {
                        String html = readUtf8(target);
                        boolean engTitle = prefs.getBoolean("eng_title", true);
                        String inj = "<script>window.__TCOAAL_ENG_TITLE__=" + engTitle
                                + ";</script><script src=\"/__android_shim.js\"></script>";
                        html = html.contains("<head>") ? html.replaceFirst("<head>", "<head>\n" + inj) : inj + html;
                        return new WebResourceResponse("text/html", "UTF-8", 200, "OK", h,
                                new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                    }
                    String mime = guessMime(path);
                    String enc = (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")) ? "UTF-8" : null;
                    return new WebResourceResponse(mime, enc, 200, "OK", h, new FileInputStream(target));
                } catch (Exception e) {
                    appendLog("[HTTP] " + path + " -> " + e.getMessage());
                    return null;
                }
            }
        });

        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));

        overlay = new TouchOverlayView(this, prefs, new TouchOverlayView.Listener() {
            @Override public void onKey(String key, String code, int kc, boolean down) { sendKey(key, code, kc, down); }
            @Override public void onMenuClick() { showGameMenu(); }
            @Override public void onEditDone() { hideSystemUi(); }
        });
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
        webView.loadUrl("https://" + VIRTUAL_HOST + "/index.html");
    }

    private void showGameMenu() {
        overlay.releaseAll();
        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        final String[] stickMode = {prefs.getString("stick_mode", "floating")};
        Button stickBtn = ui.button("dpad".equals(stickMode[0]) ? "Режим: Крестовина  ↻" : "Режим: Плавающий стик  ↻", false);
        stickBtn.setOnClickListener(v -> {
            stickMode[0] = "dpad".equals(stickMode[0]) ? "floating" : "dpad";
            stickBtn.setText("dpad".equals(stickMode[0]) ? "Режим: Крестовина  ↻" : "Режим: Плавающий стик  ↻");
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        sbLp.setMargins(0, 0, 0, ui.dp(8));
        box.addView(stickBtn, sbLp);

        CheckBox cbShow = ui.checkBox("Показывать сенсорные кнопки", prefs.getBoolean("overlay_enabled", true));
        CheckBox cbDt = ui.checkBox("Двойной тап по стику = бег", prefs.getBoolean("double_tap_run", true));
        box.addView(cbShow);
        box.addView(cbDt);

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
        TextView lblAlpha = ui.label("Прозрачность: " + initAlpha + "%", 12, false, ui.dimText);
        lblAlpha.setPadding(0, ui.dp(8), 0, 0);
        box.addView(lblAlpha);
        SeekBar sbAlpha = ui.seekBar(75, Math.max(0, Math.min(75, initAlpha - 25)));
        sbAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lblAlpha.setText("Прозрачность: " + (25 + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbAlpha);

        LinearLayout posRow = new LinearLayout(this);
        posRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        prLp.setMargins(0, ui.dp(10), 0, 0);
        Button dragBtn = ui.button("Двигать кнопки", false);
        dragBtn.setOnClickListener(v -> { dlgRef[0].dismiss(); overlay.setEditMode(true); });
        Button resetBtn = ui.button("Сброс позиций", false);
        resetBtn.setOnClickListener(v -> {
            overlay.resetLayout();
            Toast.makeText(this, "Раскладка сброшена", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -1, 1f);
        l1.setMargins(0, 0, ui.dp(4), 0);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -1, 1f);
        l2.setMargins(ui.dp(4), 0, 0, 0);
        posRow.addView(dragBtn, l1);
        posRow.addView(resetBtn, l2);
        box.addView(posRow, prLp);

        Button exitBtn = ui.button("В лаунчер", false);
        exitBtn.setOnClickListener(v -> { dlgRef[0].dismiss(); finish(); });
        Button cancelBtn = ui.button("Отмена", false);
        cancelBtn.setOnClickListener(v -> dlgRef[0].dismiss());
        Button applyBtn = ui.button("Применить", true);
        applyBtn.setOnClickListener(v -> {
            prefs.edit()
                    .putString("stick_mode", stickMode[0])
                    .putBoolean("overlay_enabled", cbShow.isChecked())
                    .putBoolean("double_tap_run", cbDt.isChecked())
                    .putInt("overlay_scale", 70 + sbScale.getProgress())
                    .putInt("overlay_alpha", 25 + sbAlpha.getProgress())
                    .apply();
            overlay.reloadConfig();
            dlgRef[0].dismiss();
        });
        dlgRef[0] = ui.showDialog("Меню управления", box, exitBtn, cancelBtn, applyBtn);
        dlgRef[0].setOnDismissListener(d -> hideSystemUi());
    }

    private void sendKey(String key, String code, int kc, boolean down) {
        String js = String.format(Locale.US, "window.__tcoaalKey&&window.__tcoaalKey('%s','%s',%d,%b);", key, code, kc, down);
        webView.evaluateJavascript(js, null);
    }

    private String guessMime(String path) {
        String p = path.toLowerCase(Locale.US);
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".ogg")) return "audio/ogg";
        if (p.endsWith(".m4a")) return "audio/mp4";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private String readUtf8(File f) throws Exception {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream fis = new FileInputStream(f)) {
            int off = 0, n;
            while (off < b.length && (n = fis.read(b, off, b.length - off)) > 0) off += n;
        }
        return new String(b, StandardCharsets.UTF_8);
    }

    private synchronized void appendLog(String line) {
        try (FileOutputStream fos = new FileOutputStream(logFile, true)) {
            fos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private File resolveGamePath(String raw) {
        String p = raw == null ? "" : raw.replace("\\", "/");
        while (p.startsWith("/")) p = p.substring(1);
        if (p.startsWith("./")) p = p.substring(2);
        if (p.startsWith("www/")) p = p.substring(4);
        if (p.equals("www")) p = "";
        File f = new File(gameDir, p);
        try {
            if (!f.getCanonicalPath().startsWith(gameDir.getCanonicalPath())) return gameDir;
        } catch (Exception ignored) {}
        return f;
    }

    private class TcoaalBridge {
        @JavascriptInterface public boolean existsSync(String p) { return resolveGamePath(p).exists(); }
        @JavascriptInterface public void mkdirSync(String p) { resolveGamePath(p).mkdirs(); }
        @JavascriptInterface public void unlinkSync(String p) { resolveGamePath(p).delete(); }
        @JavascriptInterface public String readdirSync(String p) {
            JSONArray a = new JSONArray();
            File[] fs = resolveGamePath(p).listFiles();
            if (fs != null) for (File f : fs) a.put(f.getName());
            return a.toString();
        }
        @JavascriptInterface public String statSync(String p) {
            File f = resolveGamePath(p);
            JSONObject o = new JSONObject();
            try { o.put("isDir", f.isDirectory()); o.put("isFile", f.isFile()); o.put("size", f.length()); } catch (Exception ignored) {}
            return o.toString();
        }
        @JavascriptInterface public String readFileUtf8(String p) {
            File f = resolveGamePath(p);
            if (!f.exists() || !f.isFile()) return null;
            try { return readUtf8(f); } catch (Exception e) { return null; }
        }
        @JavascriptInterface public String readFileBase64(String p) {
            File f = resolveGamePath(p);
            if (!f.exists() || !f.isFile()) return null;
            try (FileInputStream fis = new FileInputStream(f)) {
                byte[] b = new byte[(int) f.length()];
                int off = 0, n;
                while (off < b.length && (n = fis.read(b, off, b.length - off)) > 0) off += n;
                return Base64.encodeToString(b, Base64.NO_WRAP);
            } catch (Exception e) { return null; }
        }
        @JavascriptInterface public void writeFileUtf8(String p, String c) {
            File f = resolveGamePath(p);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(c.getBytes(StandardCharsets.UTF_8)); }
            catch (Exception e) { appendLog("[WRITE] " + p + ": " + e.getMessage()); }
        }
        @JavascriptInterface public void writeFileBase64(String p, String b64) {
            File f = resolveGamePath(p);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(Base64.decode(b64, Base64.DEFAULT)); }
            catch (Exception e) { appendLog("[WRITE64] " + p + ": " + e.getMessage()); }
        }
        @JavascriptInterface public String zlibProcess(String mode, String b64) {
            try {
                byte[] in = Base64.decode(b64, Base64.DEFAULT);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                boolean isGzip = in.length >= 2 && (in[0] & 0xFF) == 0x1f && (in[1] & 0xFF) == 0x8b;
                if ("gunzip".equals(mode) || ("unzip".equals(mode) && isGzip)) {
                    try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(in))) {
                        int n; while ((n = gis.read(buf)) > 0) out.write(buf, 0, n);
                    }
                } else if ("gzip".equals(mode)) {
                    try (GZIPOutputStream gos = new GZIPOutputStream(out)) { gos.write(in); }
                } else if ("inflate".equals(mode) || "inflateRaw".equals(mode) || "unzip".equals(mode)) {
                    Inflater inf = new Inflater("inflateRaw".equals(mode));
                    inf.setInput(in);
                    while (!inf.finished()) {
                        int n = inf.inflate(buf);
                        if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                        out.write(buf, 0, n);
                    }
                    inf.end();
                } else if ("deflate".equals(mode) || "deflateRaw".equals(mode)) {
                    Deflater def = new Deflater(Deflater.DEFAULT_COMPRESSION, "deflateRaw".equals(mode));
                    def.setInput(in);
                    def.finish();
                    while (!def.finished()) {
                        int n = def.deflate(buf);
                        if (n == 0) break;
                        out.write(buf, 0, n);
                    }
                    def.end();
                }
                return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) {
                appendLog("[ZLIB] " + mode + ": " + e.getMessage());
                return null;
            }
        }
        @JavascriptInterface public String cryptoHash(String alg, String b64) {
            try {
                String a = alg == null ? "SHA-256" : alg.toUpperCase(Locale.US).replace("-", "");
                if ("SHA1".equals(a)) a = "SHA-1";
                else if ("SHA256".equals(a)) a = "SHA-256";
                else if ("SHA384".equals(a)) a = "SHA-384";
                else if ("SHA512".equals(a)) a = "SHA-512";
                MessageDigest md = MessageDigest.getInstance(a);
                return Base64.encodeToString(md.digest(Base64.decode(b64, Base64.DEFAULT)), Base64.NO_WRAP);
            } catch (Exception e) {
                appendLog("[CRYPTO] " + alg + ": " + e.getMessage());
                return null;
            }
        }
        @JavascriptInterface public void log(String msg) { appendLog(msg); }
        @JavascriptInterface public void exitGame() { runOnUiThread(GameActivity.this::finish); }
    }

    @Override public void onBackPressed() {
        sendKey("Escape", "Escape", 27, true);
        webView.postDelayed(() -> sendKey("Escape", "Escape", 27, false), 80);
    }
    @Override protected void onPause() {
        super.onPause();
        if (overlay != null) overlay.releaseAll();
        if (webView != null) webView.onPause();
    }
    @Override protected void onResume() { super.onResume(); hideSystemUi(); if (webView != null) webView.onResume(); }
    @Override protected void onDestroy() { if (webView != null) webView.destroy(); super.onDestroy(); }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
}
