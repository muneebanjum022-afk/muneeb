package com.mycar.home;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = Color.rgb(8, 14, 16), CARD = Color.rgb(22, 36, 40), GREY = Color.rgb(140, 170, 172);
    static final String[] THEMES = {"Amber", "Red", "Blue", "Green", "Purple"};
    private static final int[] ACCENTS = {0xFFFFAB2E, 0xFFFF4D4D, 0xFF4DA3FF, 0xFF43D17A, 0xFFB57BFF};
    /** Accent colour of the chosen theme. */
    static int RED = ACCENTS[0];
    /** Draws every screen as if it were 480dp tall, so phones and car screens look alike. */
    static Context scaled(Context base) {
        int theme = base.getSharedPreferences("car", Context.MODE_PRIVATE).getInt("theme", 0);
        RED = ACCENTS[Math.max(0, Math.min(theme, ACCENTS.length - 1))];
        android.util.DisplayMetrics m = base.getResources().getDisplayMetrics();
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.densityDpi = Math.max(80, Math.min(m.widthPixels, m.heightPixels) * 160 / 480);
        c.fontScale = 1f;
        return base.createConfigurationContext(c);
    }
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable round(Context c, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, 22));
        d.setStroke(dp(c, 1), Color.rgb(44, 70, 74));
        return d;
    }
    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    static TextView button(Context c, String s, Runnable r) {
        TextView t = text(c, s, 16, Color.WHITE);
        t.setBackground(round(c, CARD));
        t.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        t.setOnClickListener(v -> r.run());
        return t;
    }
    static LinearLayout box(Context c, int orientation) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(orientation);
        return l;
    }
    /** weight > 0 shares space along the parent's direction. */
    static LinearLayout.LayoutParams lp(Context c, int w, int h, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(dp(c, 5), dp(c, 5), dp(c, 5), dp(c, 5));
        return p;
    }
}
