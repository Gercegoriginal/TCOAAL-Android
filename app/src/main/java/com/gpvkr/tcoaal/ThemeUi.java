package com.gpvkr.tcoaal;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public class ThemeUi {
    private final Context ctx;
    public final boolean isDuo;
    public final int bg, card, dialogBg, accent, accentText, sub, border, btnBg, text, dimText;

    public ThemeUi(Context ctx, SharedPreferences prefs) {
        this.ctx = ctx;
        this.isDuo = "duo".equals(prefs.getString("theme", "crimson"));
        if (isDuo) {
            bg = 0xFF0A0A0F; card = 0xDE101018; dialogBg = 0xF511111A;
            accent = 0xFFE86FA3; accentText = 0xFF0D0D12; sub = 0xFF7CE69B;
            border = 0x88E86FA3; btnBg = 0xCC1B1B26; text = 0xFFF2EEF6; dimText = 0xFFAFAAB8;
        } else {
            bg = 0xFF09080A; card = 0xE0120E10; dialogBg = 0xF5130E10;
            accent = 0xFFC42838; accentText = 0xFFFAF5F5; sub = 0xFFD88C8C;
            border = 0x88C42838; btnBg = 0xCC1E171A; text = 0xFFF2ECEB; dimText = 0xFFB8A8AA;
        }
    }

    public int dp(int v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }

    public GradientDrawable roundBox(int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (stroke != 0) gd.setStroke(dp(1), stroke);
        return gd;
    }

    public TextView label(String s, int sp, boolean bold, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    public Button button(String s, boolean primary) {
        Button b = new Button(ctx);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(primary ? accentText : text);
        b.setTextSize(primary ? 14 : 13);
        if (primary) b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(roundBox(primary ? accent : btnBg, primary ? 0 : border, 10));
        b.setPadding(dp(14), 0, dp(14), 0);
        return b;
    }

    public CheckBox checkBox(String s, boolean checked) {
        CheckBox cb = new CheckBox(ctx);
        cb.setText(s);
        cb.setChecked(checked);
        cb.setTextColor(text);
        cb.setTextSize(13);
        cb.setButtonTintList(ColorStateList.valueOf(accent));
        return cb;
    }

    public SeekBar seekBar(int max, int progress) {
        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setProgress(progress);
        sb.setThumbTintList(ColorStateList.valueOf(accent));
        sb.setProgressTintList(ColorStateList.valueOf(accent));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(border));
        return sb;
    }

    public Dialog showDialog(String title, View body, View... actionBtns) {
        Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundBox(dialogBg, border, 16));
        box.setPadding(dp(20), dp(18), dp(20), dp(16));

        TextView t = label(title, 17, true, text);
        t.setPadding(0, 0, 0, dp(10));
        box.addView(t);

        View div = new View(ctx);
        div.setBackgroundColor(border);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(-1, dp(1));
        dLp.setMargins(0, 0, 0, dp(12));
        box.addView(div, dLp);

        ScrollView sv = new ScrollView(ctx);
        sv.addView(body);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        box.addView(sv, sLp);

        if (actionBtns != null && actionBtns.length > 0) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.END);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, dp(14), 0, 0);
            for (int i = 0; i < actionBtns.length; i++) {
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
                bLp.setMargins(i == 0 ? 0 : dp(6), 0, 0, 0);
                row.addView(actionBtns[i], bLp);
            }
            box.addView(row, rLp);
        }

        dlg.setContentView(box);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.72f);
            int maxW = Math.min(dp(440), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.88f));
            w.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
        return dlg;
    }
}
