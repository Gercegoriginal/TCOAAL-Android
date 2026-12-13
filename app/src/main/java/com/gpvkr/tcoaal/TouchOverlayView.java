package com.gpvkr.tcoaal;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class TouchOverlayView extends View {
    public interface Listener {
        void onKey(String key, String code, int kc, boolean down);
        void onMenuClick();
        void onEditDone();
    }

    private static class Btn {
        final String id, label, key, code;
        final int kc, radiusDp;
        final boolean accent, isMenu;
        final float defX, defY;
        float nx, ny;
        int ptrId = -1;
        boolean pressed = false;

        Btn(String id, String label, String key, String code, int kc, int rDp, boolean accent, boolean isMenu, float dx, float dy) {
            this.id = id; this.label = label; this.key = key; this.code = code;
            this.kc = kc; this.radiusDp = rDp; this.accent = accent; this.isMenu = isMenu;
            this.defX = dx; this.defY = dy; this.nx = dx; this.ny = dy;
        }
    }

    private final SharedPreferences prefs;
    private final Listener listener;
    private final List<Btn> buttons = new ArrayList<>();
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pDash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    private ThemeUi ui;
    private boolean enabled = true, floating = true, doubleTapRun = true, editMode = false;
    private float scale = 1f, alphaFrac = 0.7f;
    private float padNx = 0.14f, padNy = 0.74f;

    private int stickPtr = -1;
    private boolean stickActive = false, dtRunning = false;
    private float stickOx, stickOy, stickCx, stickCy;
    private int curDir = -1; // 0=U, 1=R, 2=D, 3=L
    private long lastTapMs = 0;
    private float lastTapX = 0, lastTapY = 0;

    private Btn dragBtn = null;
    private boolean dragPad = false;
    private int dragPtr = -1;

    public TouchOverlayView(Context ctx, SharedPreferences prefs, Listener listener) {
        super(ctx);
        this.prefs = prefs;
        this.listener = listener;
        pStroke.setStyle(Paint.Style.STROKE);
        pDash.setStyle(Paint.Style.STROKE);
        pDash.setPathEffect(new DashPathEffect(new float[]{10, 8}, 0));
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTypeface(Typeface.DEFAULT_BOLD);

        buttons.add(new Btn("ok", "OK", "z", "KeyZ", 90, 31, true, false, 0.90f, 0.77f));
        buttons.add(new Btn("esc", "ESC", "Escape", "Escape", 27, 24, false, false, 0.79f, 0.83f));
        buttons.add(new Btn("run", "RUN", "Shift", "ShiftLeft", 16, 24, false, false, 0.91f, 0.54f));
        buttons.add(new Btn("menu", "⚙", "", "", 0, 20, false, true, 0.95f, 0.11f));
        reloadConfig();
    }

    public void reloadConfig() {
        ui = new ThemeUi(getContext(), prefs);
        enabled = prefs.getBoolean("overlay_enabled", true);
        floating = !"dpad".equals(prefs.getString("stick_mode", "floating"));
        doubleTapRun = prefs.getBoolean("double_tap_run", true);
        scale = prefs.getInt("overlay_scale", 100) / 100f;
        alphaFrac = prefs.getInt("overlay_alpha", 70) / 100f;
        padNx = prefs.getFloat("pos_pad_x", 0.14f);
        padNy = prefs.getFloat("pos_pad_y", 0.74f);
        for (Btn b : buttons) {
            b.nx = prefs.getFloat("pos_" + b.id + "_x", b.defX);
            b.ny = prefs.getFloat("pos_" + b.id + "_y", b.defY);
        }
        invalidate();
    }

    public void setEditMode(boolean on) {
        releaseAll();
        editMode = on;
        invalidate();
    }

    public void resetLayout() {
        SharedPreferences.Editor ed = prefs.edit().remove("pos_pad_x").remove("pos_pad_y");
        for (Btn b : buttons) ed.remove("pos_" + b.id + "_x").remove("pos_" + b.id + "_y");
        ed.apply();
        reloadConfig();
    }

    private void saveLayout() {
        SharedPreferences.Editor ed = prefs.edit().putFloat("pos_pad_x", padNx).putFloat("pos_pad_y", padNy);
        for (Btn b : buttons) ed.putFloat("pos_" + b.id + "_x", b.nx).putFloat("pos_" + b.id + "_y", b.ny);
        ed.apply();
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    private int withAlpha(int color, float a) { return (Math.max(0, Math.min(255, Math.round(a * 255))) << 24) | (color & 0x00FFFFFF); }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float a = editMode ? 0.92f : alphaFrac;

        if (enabled || editMode) {
            float padR = dp(56) * scale;
            if (!floating || editMode) {
                drawStickBase(c, padNx * w, padNy * h, padR, a * (floating ? 0.5f : 0.85f));
            }
            if (stickActive && !editMode) {
                drawStickBase(c, stickOx, stickOy, padR, Math.min(1f, a + 0.15f));
                float dx = stickCx - stickOx, dy = stickCy - stickOy;
                float dist = (float) Math.hypot(dx, dy);
                float maxD = padR * 0.62f;
                float kx = dist > maxD ? stickOx + dx / dist * maxD : stickCx;
                float ky = dist > maxD ? stickOy + dy / dist * maxD : stickCy;
                float knobR = dp(21) * scale;
                pFill.setColor(withAlpha(dtRunning ? ui.sub : ui.accent, 0.85f));
                c.drawCircle(kx, ky, knobR, pFill);
                pStroke.setStrokeWidth(dp(2));
                pStroke.setColor(withAlpha(ui.text, 0.9f));
                c.drawCircle(kx, ky, knobR, pStroke);
            }
        }

        for (Btn b : buttons) {
            if (!b.isMenu && !enabled && !editMode) continue;
            float cx = b.nx * w, cy = b.ny * h;
            float r = dp(b.radiusDp) * (b.isMenu ? 1f : scale) * (b.pressed ? 0.92f : 1f);
            float ba = b.isMenu ? (b.pressed ? 0.95f : 0.58f) : (b.pressed ? 1f : a);
            int strokeCol = b.accent ? ui.accent : (ui.isDuo ? ui.sub : ui.accent);
            int fillCol = b.pressed ? strokeCol : (b.accent ? 0xFF28121A : 0xFF141116);

            pFill.setColor(withAlpha(fillCol, ba * (b.pressed ? 0.78f : 0.72f)));
            c.drawCircle(cx, cy, r, pFill);
            pStroke.setStrokeWidth(dp(b.accent ? 2.2f : 1.5f));
            pStroke.setColor(withAlpha(strokeCol, ba));
            c.drawCircle(cx, cy, r, pStroke);

            if (editMode) {
                pDash.setStrokeWidth(dp(1.5f));
                pDash.setColor(withAlpha(ui.text, 0.85f));
                c.drawCircle(cx, cy, r + dp(4), pDash);
            }

            pText.setTextSize(dp(b.isMenu ? 16 : (b.accent ? 13.5f : 11.5f)) * (b.isMenu ? 1f : scale));
            pText.setColor(withAlpha(ui.text, Math.min(1f, ba + 0.2f)));
            float ty = cy - (pText.descent() + pText.ascent()) / 2f;
            c.drawText(b.label, cx, ty, pText);
        }

        if (editMode) {
            float bw = dp(260), bh = dp(38);
            float left = (w - bw) / 2f, top = dp(12);
            pFill.setColor(withAlpha(ui.dialogBg, 0.95f));
            c.drawRoundRect(left, top, left + bw, top + bh, dp(10), dp(10), pFill);
            pStroke.setStrokeWidth(dp(1.5f));
            pStroke.setColor(ui.accent);
            c.drawRoundRect(left, top, left + bw, top + bh, dp(10), dp(10), pStroke);
            pText.setTextSize(dp(12.5f));
            pText.setColor(ui.text);
            c.drawText("ПЕРЕТАСКИВАЙ  •  НАЖМИ «ГОТОВО»", w / 2f, top + bh / 2f - (pText.descent() + pText.ascent()) / 2f, pText);
        }
    }

    private void drawStickBase(Canvas c, float cx, float cy, float r, float a) {
        pFill.setColor(withAlpha(0xFF120F14, a * 0.55f));
        c.drawCircle(cx, cy, r, pFill);
        pStroke.setStrokeWidth(dp(1.8f));
        pStroke.setColor(withAlpha(dtRunning ? ui.sub : ui.accent, a * 0.85f));
        c.drawCircle(cx, cy, r, pStroke);

        if (curDir >= 0 && stickActive) {
            float startDeg = curDir == 0 ? 225 : (curDir == 1 ? 315 : (curDir == 2 ? 45 : 135));
            arcRect.set(cx - r, cy - r, cx + r, cy + r);
            pFill.setColor(withAlpha(dtRunning ? ui.sub : ui.accent, 0.35f));
            c.drawArc(arcRect, startDeg, 90, true, pFill);
        }

        pText.setTextSize(dp(11) * scale);
        pText.setColor(withAlpha(ui.text, a * 0.7f));
        float off = r * 0.68f;
        float dy = -(pText.descent() + pText.ascent()) / 2f;
        c.drawText("▲", cx, cy - off + dy, pText);
        c.drawText("▼", cx, cy + off + dy, pText);
        c.drawText("◀", cx - off, cy + dy, pText);
        c.drawText("▶", cx + off, cy + dy, pText);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        int idx = ev.getActionIndex();
        int pid = ev.getPointerId(idx);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return false;

        if (editMode) return handleEditTouch(ev, act, pid, idx, w, h);

        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            float x = ev.getX(idx), y = ev.getY(idx);
            for (Btn b : buttons) {
                if (!b.isMenu && !enabled) continue;
                float r = dp(b.radiusDp + 8) * (b.isMenu ? 1f : scale);
                if (Math.hypot(x - b.nx * w, y - b.ny * h) <= r) {
                    b.ptrId = pid;
                    b.pressed = true;
                    if (!b.isMenu) listener.onKey(b.key, b.code, b.kc, true);
                    invalidate();
                    return true;
                }
            }
            if (enabled && stickPtr == -1) {
                float padR = dp(56) * scale;
                boolean hit = floating ? (x < w * 0.45f) : (Math.hypot(x - padNx * w, y - padNy * h) <= padR * 1.35f);
                if (hit) {
                    stickPtr = pid;
                    stickActive = true;
                    stickOx = floating ? x : padNx * w;
                    stickOy = floating ? y : padNy * h;
                    stickCx = x; stickCy = y;
                    long now = System.currentTimeMillis();
                    if (doubleTapRun && (now - lastTapMs) < 280 && Math.hypot(x - lastTapX, y - lastTapY) < dp(64)) {
                        dtRunning = true;
                        listener.onKey("Shift", "ShiftLeft", 16, true);
                    }
                    lastTapMs = now; lastTapX = x; lastTapY = y;
                    if (!floating) updateStickDir();
                    invalidate();
                    return true;
                }
            }
            return act == MotionEvent.ACTION_POINTER_DOWN;
        }

        if (act == MotionEvent.ACTION_MOVE) {
            boolean changed = false;
            for (int i = 0; i < ev.getPointerCount(); i++) {
                if (ev.getPointerId(i) == stickPtr) {
                    stickCx = ev.getX(i); stickCy = ev.getY(i);
                    updateStickDir();
                    changed = true;
                }
            }
            if (changed) invalidate();
            return changed || hasAnyActive();
        }

        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
            if (pid == stickPtr) {
                setDir(-1);
                if (dtRunning) {
                    dtRunning = false;
                    if (!isRunBtnHeld()) listener.onKey("Shift", "ShiftLeft", 16, false);
                }
                stickActive = false; stickPtr = -1;
                invalidate();
                return true;
            }
            for (Btn b : buttons) {
                if (b.ptrId == pid) {
                    b.ptrId = -1; b.pressed = false;
                    if (b.isMenu) {
                        if (act != MotionEvent.ACTION_CANCEL) listener.onMenuClick();
                    } else {
                        listener.onKey(b.key, b.code, b.kc, false);
                    }
                    invalidate();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleEditTouch(MotionEvent ev, int act, int pid, int idx, int w, int h) {
        float x = ev.getX(idx), y = ev.getY(idx);
        if (act == MotionEvent.ACTION_DOWN) {
            float bw = dp(260), bh = dp(44);
            if (x >= (w - bw) / 2f && x <= (w + bw) / 2f && y <= dp(12) + bh) {
                saveLayout();
                editMode = false;
                invalidate();
                listener.onEditDone();
                return true;
            }
            for (Btn b : buttons) {
                if (Math.hypot(x - b.nx * w, y - b.ny * h) <= dp(b.radiusDp + 12) * (b.isMenu ? 1f : scale)) {
                    dragBtn = b; dragPtr = pid; return true;
                }
            }
            if (Math.hypot(x - padNx * w, y - padNy * h) <= dp(62) * scale) {
                dragPad = true; dragPtr = pid; return true;
            }
            return true;
        }
        if (act == MotionEvent.ACTION_MOVE && pid == dragPtr) {
            float nx = Math.max(0.05f, Math.min(0.95f, x / w));
            float ny = Math.max(0.08f, Math.min(0.92f, y / h));
            if (dragBtn != null) { dragBtn.nx = nx; dragBtn.ny = ny; }
            else if (dragPad) { padNx = nx; padNy = ny; }
            invalidate();
            return true;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            dragBtn = null; dragPad = false; dragPtr = -1;
            return true;
        }
        return true;
    }

    private void updateStickDir() {
        float dx = stickCx - stickOx, dy = stickCy - stickOy;
        float dz = dp(14) * scale;
        if (Math.hypot(dx, dy) < dz) { setDir(-1); return; }
        if (Math.abs(dx) > Math.abs(dy)) setDir(dx > 0 ? 1 : 3);
        else setDir(dy > 0 ? 2 : 0);
    }

    private void setDir(int next) {
        if (next == curDir) return;
        if (curDir >= 0) emitDir(curDir, false);
        curDir = next;
        if (curDir >= 0) emitDir(curDir, true);
    }

    private void emitDir(int d, boolean down) {
        if (d == 0) listener.onKey("ArrowUp", "ArrowUp", 38, down);
        else if (d == 1) listener.onKey("ArrowRight", "ArrowRight", 39, down);
        else if (d == 2) listener.onKey("ArrowDown", "ArrowDown", 40, down);
        else if (d == 3) listener.onKey("ArrowLeft", "ArrowLeft", 37, down);
    }

    private boolean isRunBtnHeld() {
        for (Btn b : buttons) if ("run".equals(b.id) && b.pressed) return true;
        return false;
    }

    private boolean hasAnyActive() {
        if (stickPtr != -1) return true;
        for (Btn b : buttons) if (b.ptrId != -1) return true;
        return false;
    }

    public void releaseAll() {
        setDir(-1);
        if (dtRunning) { dtRunning = false; listener.onKey("Shift", "ShiftLeft", 16, false); }
        stickActive = false; stickPtr = -1;
        for (Btn b : buttons) {
            if (b.pressed && !b.isMenu) listener.onKey(b.key, b.code, b.kc, false);
            b.pressed = false; b.ptrId = -1;
        }
        invalidate();
    }
}
