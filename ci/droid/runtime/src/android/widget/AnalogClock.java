package android.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** The old analogue clock widget: a dial with hour and minute hands, drawn each minute (the app's dial and hand
 *  drawables are not read; Android's own default look is a plain face). */
@Deprecated
public class AnalogClock extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable mTick = new Runnable() { public void run() { invalidate(); postDelayed(this, 60000 - System.currentTimeMillis() % 60000); } };
    public AnalogClock(Context c) { this(c, null); }
    public AnalogClock(Context c, AttributeSet a) { this(c, a, 0); }
    public AnalogClock(Context c, AttributeSet a, int s) { this(c, a, s, 0); }
    public AnalogClock(Context c, AttributeSet a, int s, int r) { super(c, a, s); }
    public void setDial(android.graphics.drawable.Icon i) {}
    public void setHourHand(android.graphics.drawable.Icon i) {}
    public void setMinuteHand(android.graphics.drawable.Icon i) {}
    public void setSecondHand(android.graphics.drawable.Icon i) {}
    public void setTimeZone(String z) { invalidate(); }
    public String getTimeZone() { return java.util.TimeZone.getDefault().getID(); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(mTick); post(mTick); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(mTick); super.onDetachedFromWindow(); }
    @Override protected void onMeasure(int w, int h) {
        int d = (int) (getResources().getDisplayMetrics().density * 120);
        setMeasuredDimension(resolveSize(d, w), resolveSize(d, h));
    }
    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) * 0.92f;
        mPaint.setStyle(Paint.Style.STROKE); mPaint.setStrokeWidth(r * 0.04f); mPaint.setColor(0xFF888888);
        c.drawCircle(cx, cy, r, mPaint);
        java.util.Calendar t = java.util.Calendar.getInstance();
        double m = t.get(java.util.Calendar.MINUTE), h = t.get(java.util.Calendar.HOUR) + m / 60;
        mPaint.setStrokeCap(Paint.Cap.ROUND); mPaint.setColor(0xFF333333);
        mPaint.setStrokeWidth(r * 0.08f); hand(c, cx, cy, r * 0.5f, h / 12);
        mPaint.setStrokeWidth(r * 0.05f); hand(c, cx, cy, r * 0.78f, m / 60);
    }
    private void hand(Canvas c, float cx, float cy, float len, double turn) {
        double a = turn * 2 * Math.PI;
        c.drawLine(cx, cy, cx + (float) (Math.sin(a) * len), cy - (float) (Math.cos(a) * len), mPaint);
    }
}
