package com.gpvkr.tcoaal;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.security.MessageDigest;
import java.util.zip.Inflater;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class GameActivity extends Activity {
    private static final String VIRTUAL_HOST = "tcoaal.local";
    private WebView webView;
    private File gameDir, logFile;
    private FrameLayout overlayLayer;
    private boolean overlayVisible = true;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hideSystemUi();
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
                        appendLog("[404] " + path);
                        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", h,
                                new ByteArrayInputStream(new byte[0]));
                    }
                    if ("index.html".equals(path)) {
                        String html = readUtf8(target);
                        String inj = "<script src=\"/__android_shim.js\"></script>";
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
        overlayLayer = new FrameLayout(this);
        buildOverlay(overlayLayer);
        root.addView(overlayLayer, new FrameLayout.LayoutParams(-1, -1));

        TextView toggleBtn = makeBtn("PAD", 0x55FFFFFF);
        toggleBtn.setOnClickListener(v -> {
            overlayVisible = !overlayVisible;
            overlayLayer.setVisibility(overlayVisible ? View.VISIBLE : View.GONE);
        });
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(dp(44), dp(32));
        tLp.gravity = Gravity.TOP | Gravity.END;
        tLp.setMargins(0, dp(10), dp(12), 0);
        root.addView(toggleBtn, tLp);
        TextView exitBtn = makeBtn("X", 0x55AA2233);
        exitBtn.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(dp(36), dp(32));
        eLp.gravity = Gravity.TOP | Gravity.END;
        eLp.setMargins(0, dp(10), dp(64), 0);
        root.addView(exitBtn, eLp);

        setContentView(root);
        webView.loadUrl("https://" + VIRTUAL_HOST + "/index.html");
    }

    @SuppressLint("ClickableViewAccessibility")
    private void buildOverlay(FrameLayout layer) {
        int s = dp(52), gap = dp(6), bx = dp(22), by = dp(22);
        addKey(layer, "▲", "ArrowUp", "ArrowUp", 38, Gravity.BOTTOM | Gravity.START, bx + s + gap, by + (s + gap) * 2, s);
        addKey(layer, "▼", "ArrowDown", "ArrowDown", 40, Gravity.BOTTOM | Gravity.START, bx + s + gap, by, s);
        addKey(layer, "◀", "ArrowLeft", "ArrowLeft", 37, Gravity.BOTTOM | Gravity.START, bx, by + s + gap, s);
        addKey(layer, "▶", "ArrowRight", "ArrowRight", 39, Gravity.BOTTOM | Gravity.START, bx + (s + gap) * 2, by + s + gap, s);
        addKey(layer, "OK", "z", "KeyZ", 90, Gravity.BOTTOM | Gravity.END, dp(22), dp(22), dp(62));
        addKey(layer, "ESC", "Escape", "Escape", 27, Gravity.BOTTOM | Gravity.END, dp(96), dp(22), dp(54));
        addKey(layer, "RUN", "Shift", "ShiftLeft", 16, Gravity.BOTTOM | Gravity.END, dp(22), dp(96), dp(54));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void addKey(FrameLayout layer, String label, String key, String code, int kc, int grav, int mx, int my, int size) {
        TextView btn = makeBtn(label, 0x5522222A);
        btn.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) { v.setAlpha(1f); sendKey(key, code, kc, true); return true; }
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) { v.setAlpha(0.65f); sendKey(key, code, kc, false); return true; }
            return false;
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
        lp.gravity = grav;
        if ((grav & Gravity.END) == Gravity.END) lp.setMargins(0, 0, mx, my);
        else lp.setMargins(mx, 0, 0, my);
        layer.addView(btn, lp);
    }

    private TextView makeBtn(String text, int bgColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(13);
        tv.setGravity(Gravity.CENTER);
        tv.setAlpha(0.65f);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(12));
        gd.setStroke(dp(1), 0x88FFFFFF);
        tv.setBackground(gd);
        return tv;
    }

    private void sendKey(String key, String code, int kc, boolean down) {
        String js = String.format(Locale.US, "window.__tcoaalKey&&window.__tcoaalKey('%s','%s',%d,%b);", key, code, kc, down);
        webView.evaluateJavascript(js, null);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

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
                        int n;
                        while ((n = gis.read(buf)) > 0) out.write(buf, 0, n);
                    }
                } else if ("gzip".equals(mode)) {
                    try (GZIPOutputStream gos = new GZIPOutputStream(out)) {
                        gos.write(in);
                    }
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
                byte[] res = md.digest(Base64.decode(b64, Base64.DEFAULT));
                return Base64.encodeToString(res, Base64.NO_WRAP);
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
    @Override protected void onPause() { super.onPause(); if (webView != null) webView.onPause(); }
    @Override protected void onResume() { super.onResume(); hideSystemUi(); if (webView != null) webView.onResume(); }
    @Override protected void onDestroy() { if (webView != null) webView.destroy(); super.onDestroy(); }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
}
