package com.mycar.home;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A round gauge with an arc that fills as the value rises. */
class Dial extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String unit;
    private final float max;
    private String text = "--";

    Dial(Context c, String unit, float max) {
        super(c);
        this.unit = unit;
        this.max = max;
    }

    void set(String value) {
        text = value;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) * 0.88f;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        float value = 0;
        try { value = Float.parseFloat(text); } catch (NumberFormatException ignored) {}
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(r * 0.12f);
        paint.setColor(Ui.CARD);
        canvas.drawArc(oval, 135, 270, false, paint);
        paint.setColor(Ui.RED);
        canvas.drawArc(oval, 135, 270 * Math.min(1, value / max), false, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Color.WHITE);
        paint.setTextSize(r * 0.45f);
        canvas.drawText(text, cx, cy + r * 0.12f, paint);
        paint.setColor(Ui.GREY);
        paint.setTextSize(r * 0.18f);
        canvas.drawText(unit, cx, cy + r * 0.45f, paint);
    }
}
