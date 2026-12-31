package com.mycar.home;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = Color.rgb(14, 18, 28), CARD = Color.rgb(34, 42, 60), RED = Color.rgb(226, 61, 61), GREY = Color.rgb(160, 170, 190);
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable round(Context c, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, 14));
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
