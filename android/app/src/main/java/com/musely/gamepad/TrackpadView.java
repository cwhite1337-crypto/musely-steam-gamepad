package com.musely.gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Touch surface styled after a Steam Controller trackpad: drags and taps only. */
final class TrackpadView extends View {
    interface Listener {
        void onDrag(float dx, float dy);

        void onTap();

        default void onHoldStart() {
        }

        default void onHoldEnd() {
        }
    }

    private static final long TAP_MS = 250;
    private static final long DOUBLE_TAP_MS = 320;
    private static final int TRAIL = 14;

    private final Path clip = new Path();
    private final float[] trailX = new float[TRAIL];
    private final float[] trailY = new float[TRAIL];
    private final long[] trailTime = new long[TRAIL];
    private int trailHead;
    private float glow;

    private final Listener listener;
    private final String label;
    private final String hint;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final float density;
    private final float slop;
    private float startX;
    private float startY;
    private float lastX;
    private float lastY;
    private float touchX;
    private float touchY;
    private long downAt;
    private boolean moved;
    private boolean touching;
    private boolean holding;
    private boolean holdEnabled;
    private long lastTapAt;
    private float lastTapX;
    private float lastTapY;

    TrackpadView enableTapHold() {
        holdEnabled = true;
        return this;
    }

    TrackpadView(Context context, String label, String hint, Listener listener) {
        super(context);
        this.label = label;
        this.hint = hint;
        this.listener = listener;
        density = context.getResources().getDisplayMetrics().density;
        slop = 6 * density;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = lastX = touchX = event.getX();
                startY = lastY = touchY = event.getY();
                downAt = event.getEventTime();
                moved = false;
                touching = true;
                if (holdEnabled && downAt - lastTapAt < DOUBLE_TAP_MS
                        && Math.hypot(touchX - lastTapX, touchY - lastTapY) < 60 * density) {
                    holding = true;
                    lastTapAt = 0;
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    listener.onHoldStart();
                }
                addTrail(touchX, touchY);
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                touchX = event.getX();
                touchY = event.getY();
                addTrail(touchX, touchY);
                if (!moved && Math.hypot(touchX - startX, touchY - startY) > slop) {
                    moved = true;
                    lastX = touchX;
                    lastY = touchY;
                }
                if (moved) {
                    listener.onDrag((touchX - lastX) / density, (touchY - lastY) / density);
                    lastX = touchX;
                    lastY = touchY;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (holding) {
                    holding = false;
                    listener.onHoldEnd();
                } else if (!moved && event.getEventTime() - downAt < TAP_MS) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    listener.onTap();
                    lastTapAt = event.getEventTime();
                    lastTapX = touchX;
                    lastTapY = touchY;
                }
                touching = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (holding) {
                    holding = false;
                    listener.onHoldEnd();
                }
                touching = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        long now = SystemClock.uptimeMillis();
        float target = touching ? 1f : 0f;
        glow += (target - glow) * 0.2f;
        boolean animating = Math.abs(target - glow) > 0.01f;

        float corner = 20 * density;
        bounds.set(0, 0, width, height);
        paint.setShader(new LinearGradient(0, 0, 0, height,
                Color.rgb(40, 58, 80), Color.rgb(22, 33, 48), Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(bounds, corner, corner, paint);
        paint.setShader(null);

        canvas.save();
        clip.reset();
        clip.addRoundRect(bounds, corner, corner, Path.Direction.CW);
        canvas.clipPath(clip);

        paint.setColor(Color.argb(34, 160, 190, 220));
        float spacing = 22 * density;
        for (float y = spacing / 2; y < height; y += spacing) {
            for (float x = spacing / 2; x < width; x += spacing) {
                canvas.drawCircle(x, y, density, paint);
            }
        }

        float cx = width / 2f;
        float cy = height / 2f;
        float radius = Math.min(width, height) * 0.34f;
        int ringAlpha = (int) (45 + 110 * glow);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(Color.argb(ringAlpha, 102, 192, 244));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setColor(Color.argb(ringAlpha / 2, 102, 192, 244));
        canvas.drawCircle(cx, cy, radius * 0.45f, paint);
        paint.setStrokeWidth(2 * density);
        paint.setColor(Color.argb(ringAlpha + 40, 102, 192, 244));
        float tick = 7 * density;
        canvas.drawLine(cx, cy - radius - tick, cx, cy - radius + tick, paint);
        canvas.drawLine(cx, cy + radius - tick, cx, cy + radius + tick, paint);
        canvas.drawLine(cx - radius - tick, cy, cx - radius + tick, cy, paint);
        canvas.drawLine(cx + radius - tick, cy, cx + radius + tick, cy, paint);

        for (int index = 0; index < TRAIL; index++) {
            float age = (now - trailTime[index]) / 320f;
            if (trailTime[index] == 0 || age >= 1f) {
                continue;
            }
            animating = true;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb((int) (150 * (1f - age)), 102, 192, 244));
            canvas.drawCircle(trailX[index], trailY[index], (14 * (1f - age) + 3) * density, paint);
        }

        if (glow > 0.02f) {
            float glowRadius = 80 * density;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(touchX, touchY, glowRadius,
                    Color.argb((int) (130 * glow), 102, 192, 244), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(touchX, touchY, glowRadius, paint);
            paint.setShader(null);
            paint.setColor(Color.argb((int) (235 * glow), 220, 240, 255));
            canvas.drawCircle(touchX, touchY, 9 * density, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(Color.argb((int) (60 + 150 * glow), 102, 192, 244));
        canvas.drawRoundRect(bounds, corner, corner, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setLetterSpacing(0.18f);
        paint.setFakeBoldText(true);
        paint.setColor(Color.argb(200, 199, 213, 224));
        paint.setTextSize(11 * density);
        canvas.drawText(label, cx, 26 * density, paint);
        paint.setFakeBoldText(false);
        paint.setLetterSpacing(0.04f);
        paint.setTextSize(9 * density);
        paint.setColor(Color.argb(130, 139, 155, 170));
        canvas.drawText(hint, cx, height - 16 * density, paint);
        paint.setLetterSpacing(0f);

        if (animating) {
            postInvalidateOnAnimation();
        }
    }

    private void addTrail(float x, float y) {
        trailX[trailHead] = x;
        trailY[trailHead] = y;
        trailTime[trailHead] = SystemClock.uptimeMillis();
        trailHead = (trailHead + 1) % TRAIL;
    }
}
