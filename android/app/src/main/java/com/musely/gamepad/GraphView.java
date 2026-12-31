package com.musely.gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** A small filled line chart. NaN values leave a gap, for readings a host can't provide. */
public final class GraphView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private float[] values = new float[0];
    private float fixedMax;
    private int color = Color.WHITE;

    public GraphView(Context context) {
        super(context);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * getResources().getDisplayMetrics().density);
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setColor(Color.argb(28, 255, 255, 255));
        grid.setStrokeWidth(1f);
    }

    /** @param fixedMax top of the scale, or 0 to fit the data */
    public void setData(float[] data, int lineColor, float fixedMax) {
        this.values = data;
        this.color = lineColor;
        this.fixedMax = fixedMax;
        line.setColor(lineColor);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        for (int i = 1; i < 4; i++) {
            float y = height * i / 4f;
            canvas.drawLine(0, y, width, y, grid);
        }
        if (values.length < 2) {
            return;
        }
        float max = fixedMax;
        if (max <= 0) {
            for (float value : values) {
                if (!Float.isNaN(value)) {
                    max = Math.max(max, value);
                }
            }
            max = Math.max(10f, max * 1.15f);
        }
        float pad = line.getStrokeWidth();
        float step = width / (float) (values.length - 1);
        linePath.reset();
        fillPath.reset();
        boolean open = false;
        float lastX = 0;
        for (int i = 0; i < values.length; i++) {
            if (Float.isNaN(values[i])) {
                if (open) {
                    fillPath.lineTo(lastX, height);
                    fillPath.close();
                    open = false;
                }
                continue;
            }
            float x = i * step;
            float y = height - pad - (height - 2 * pad) * Math.min(1f, values[i] / max);
            if (!open) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, height);
                fillPath.lineTo(x, y);
                open = true;
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            lastX = x;
        }
        if (open) {
            fillPath.lineTo(lastX, height);
            fillPath.close();
        }
        fill.setShader(new LinearGradient(0, 0, 0, height,
                Color.argb(90, Color.red(color), Color.green(color), Color.blue(color)),
                Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)),
                Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fill);
        canvas.drawPath(linePath, line);
    }
}
