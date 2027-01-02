package com.musely.gamepad;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.HashSet;
import java.util.Set;

/** Draws the explored-map grid streamed from the bridge, with the live player arrow. */
public class MapView extends View {
    private final Set<Long> cells = new HashSet<>();
    private final Set<Long> layout = new HashSet<>();
    private final Paint layoutPaint = new Paint();
    private float layoutCm = 200f;
    private final Paint cellPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final Paint shotPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Matrix shotMatrix = new Matrix();
    private Bitmap shot;
    private double[] shotTransform;
    private final ScaleGestureDetector scaler;

    private float cellCm = 100f;
    private float metersPerScreenHeight = 120f;
    private double playerX;
    private double playerY;
    private double heading;
    private boolean hasPlayer;
    private double cameraX;
    private double cameraY;
    private boolean follow = true;
    private int rotation;
    private String message = "";
    private float lastTouchX;
    private float lastTouchY;

    public MapView(Context context) {
        super(context);
        cellPaint.setStyle(Paint.Style.FILL);
        layoutPaint.setStyle(Paint.Style.FILL);
        gridPaint.setStrokeWidth(1f);
        arrowPaint.setStyle(Paint.Style.FILL);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        scaler = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        metersPerScreenHeight = Math.max(20f, Math.min(800f,
                                metersPerScreenHeight / detector.getScaleFactor()));
                        invalidate();
                        return true;
                    }
                });
    }

    public void setColors(int floor, int grid, int trail, int marker) {
        setBackgroundColor(floor);
        gridPaint.setColor(grid);
        cellPaint.setColor(trail);
        layoutPaint.setColor(Color.argb(140, 120, 170, 210));
        arrowPaint.setColor(marker);
        ringPaint.setColor(marker);
        textPaint.setColor(marker);
    }

    public void setCellSize(float cm) {
        cellCm = cm;
    }

    public void reset() {
        cells.clear();
        layout.clear();
        invalidate();
    }

    public void addCells(int[] flat, int count) {
        for (int index = 0; index + 1 < count; index += 2) {
            cells.add(key(flat[index], flat[index + 1]));
        }
    }

    public void setLayoutCellSize(float cm) {
        layoutCm = cm;
    }

    public void addLayout(int[] flat, int count) {
        for (int index = 0; index + 1 < count; index += 2) {
            layout.add(key(flat[index], flat[index + 1]));
        }
    }

    public int cellCount() {
        return cells.size();
    }

    /** Picture of the game's own map plus its world-to-pixel transform {ar, ai, br, bi}. */
    public void setShot(Bitmap bitmap, double[] transform) {
        shot = bitmap;
        shotTransform = transform;
        invalidate();
    }

    /** Pixel of the captured map picture for a world position (x, y in cm). */
    public static double[] toPixels(double[] t, double x, double y) {
        double wr = y;
        double wi = -x;
        return new double[]{t[0] * wr - t[1] * wi + t[2], t[0] * wi + t[1] * wr + t[3]};
    }

    private double[] pixelToWorld(double px, double py) {
        double dr = px - shotTransform[2];
        double di = py - shotTransform[3];
        double norm = shotTransform[0] * shotTransform[0] + shotTransform[1] * shotTransform[1];
        double wr = (dr * shotTransform[0] + di * shotTransform[1]) / norm;
        double wi = (di * shotTransform[0] - dr * shotTransform[1]) / norm;
        return new double[]{-wi, wr};
    }

    private void drawShot(Canvas canvas, float scale) {
        if (shot == null || shotTransform == null) {
            return;
        }
        float w = shot.getWidth();
        float h = shot.getHeight();
        double[][] corners = {{0, 0}, {w, 0}, {0, h}};
        float[] dst = new float[6];
        for (int i = 0; i < 3; i++) {
            double[] world = pixelToWorld(corners[i][0], corners[i][1]);
            float[] at = toScreen(world[0], world[1], scale);
            dst[i * 2] = at[0];
            dst[i * 2 + 1] = at[1];
        }
        shotMatrix.setPolyToPoly(new float[]{0, 0, w, 0, 0, h}, 0, dst, 0, 3);
        canvas.drawBitmap(shot, shotMatrix, shotPaint);
    }

    public void setPlayer(boolean present, double x, double y, double headingDegrees) {
        hasPlayer = present;
        if (present) {
            playerX = x;
            playerY = y;
            heading = headingDegrees;
            if (follow) {
                cameraX = x;
                cameraY = y;
            }
        }
        invalidate();
    }

    public void setMessage(String text) {
        message = text == null ? "" : text;
        invalidate();
    }

    public void recenter() {
        follow = true;
        if (hasPlayer) {
            cameraX = playerX;
            cameraY = playerY;
        }
        invalidate();
    }

    public void zoom(float factor) {
        metersPerScreenHeight = Math.max(20f, Math.min(800f, metersPerScreenHeight / factor));
        invalidate();
    }

    public void rotate() {
        rotation = (rotation + 1) % 4;
        invalidate();
    }

    public int getRotation90() {
        return rotation;
    }

    public void setRotation90(int value) {
        rotation = ((value % 4) + 4) % 4;
        invalidate();
    }

    private static long key(int cx, int cy) {
        return ((long) cx << 32) | (cy & 0xffffffffL);
    }

    // World (cm) to screen pixels. Screen up is world +X, screen right is world +Y, then
    // rotated in 90 degree steps so the user can match the game's own map orientation.
    private float[] toScreen(double wx, double wy, float scale) {
        double dx = (wx - cameraX) * scale;
        double dy = (wy - cameraY) * scale;
        double sx, sy;
        switch (rotation) {
            case 1: sx = -dx; sy = dy; break;
            case 2: sx = -dy; sy = -dx; break;
            case 3: sx = dx; sy = -dy; break;
            default: sx = dy; sy = -dx; break;
        }
        return new float[] {(float) (getWidth() / 2f + sx), (float) (getHeight() / 2f + sy)};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float scale = height / (metersPerScreenHeight * 100f);

        float gridStep = 1000f * scale;
        if (gridStep > 12f) {
            float[] origin = toScreen(Math.floor(cameraX / 1000.0) * 1000.0,
                    Math.floor(cameraY / 1000.0) * 1000.0, scale);
            float startX = origin[0] % gridStep;
            float startY = origin[1] % gridStep;
            for (float x = startX; x < width; x += gridStep) {
                canvas.drawLine(x, 0, x, height, gridPaint);
            }
            for (float y = startY; y < height; y += gridStep) {
                canvas.drawLine(0, y, width, y, gridPaint);
            }
        }

        drawShot(canvas, scale);
        drawLayer(canvas, layout, layoutCm, layoutPaint, scale);
        drawLayer(canvas, cells, cellCm, cellPaint, scale);
        drawOverlay(canvas, width, height, scale);
    }

    private void drawLayer(Canvas canvas, Set<Long> set, float cm, Paint paint, float scale) {
        int width = getWidth();
        int height = getHeight();
        float half = Math.max(1f, cm * scale / 2f);
        // Only cells near the screen are worth drawing.
        double reachCm = Math.hypot(width, height) / scale / 2.0 + cm * 2;
        int minX = (int) Math.floor((cameraX - reachCm) / cm);
        int maxX = (int) Math.floor((cameraX + reachCm) / cm);
        int minY = (int) Math.floor((cameraY - reachCm) / cm);
        int maxY = (int) Math.floor((cameraY + reachCm) / cm);
        if ((long) (maxX - minX + 1) * (maxY - minY + 1) <= set.size() * 2L) {
            for (int cx = minX; cx <= maxX; cx++) {
                for (int cy = minY; cy <= maxY; cy++) {
                    if (set.contains(key(cx, cy))) {
                        drawCell(canvas, cx, cy, cm, paint, scale, half);
                    }
                }
            }
        } else {
            for (long packed : set) {
                int cx = (int) (packed >> 32);
                int cy = (int) packed;
                if (cx >= minX && cx <= maxX && cy >= minY && cy <= maxY) {
                    drawCell(canvas, cx, cy, cm, paint, scale, half);
                }
            }
        }
    }

    private void drawOverlay(Canvas canvas, int width, int height, float scale) {
        if (hasPlayer) {
            float[] at = toScreen(playerX, playerY, scale);
            float unit = Math.max(getHeight() / 28f, 10f);
            // Heading is atan2(dy, dx) in world space; map it onto the rotated screen axes.
            double rad = Math.toRadians(heading);
            float[] ahead = toScreen(playerX + Math.cos(rad) * 100, playerY + Math.sin(rad) * 100, scale);
            double angle = Math.atan2(ahead[1] - at[1], ahead[0] - at[0]);
            canvas.save();
            canvas.translate(at[0], at[1]);
            canvas.rotate((float) Math.toDegrees(angle) + 90f);
            arrow.reset();
            arrow.moveTo(0, -unit);
            arrow.lineTo(unit * 0.7f, unit * 0.8f);
            arrow.lineTo(0, unit * 0.4f);
            arrow.lineTo(-unit * 0.7f, unit * 0.8f);
            arrow.close();
            canvas.drawPath(arrow, arrowPaint);
            canvas.restore();
            canvas.drawCircle(at[0], at[1], unit * 1.5f, ringPaint);
        }

        if (!message.isEmpty()) {
            textPaint.setTextSize(Math.max(getHeight() / 22f, 14f));
            canvas.drawText(message, width / 2f, height - textPaint.getTextSize(), textPaint);
        }
    }

    private void drawCell(Canvas canvas, int cx, int cy, float cm, Paint paint, float scale,
                          float half) {
        float[] at = toScreen((cx + 0.5) * cm, (cy + 0.5) * cm, scale);
        canvas.drawRect(at[0] - half, at[1] - half, at[0] + half, at[1] + half, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaler.onTouchEvent(event);
        if (scaler.isInProgress()) {
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1) {
                    float dx = event.getX() - lastTouchX;
                    float dy = event.getY() - lastTouchY;
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    float scale = getHeight() / (metersPerScreenHeight * 100f);
                    // Inverse of toScreen for the current rotation.
                    double wx, wy;
                    switch (rotation) {
                        case 1: wx = dx; wy = -dy; break;
                        case 2: wx = dy; wy = dx; break;
                        case 3: wx = -dx; wy = dy; break;
                        default: wx = dy; wy = -dx; break;
                    }
                    cameraX += wx / scale;
                    cameraY += wy / scale;
                    follow = false;
                    invalidate();
                }
                return true;
            default:
                return true;
        }
    }
}
