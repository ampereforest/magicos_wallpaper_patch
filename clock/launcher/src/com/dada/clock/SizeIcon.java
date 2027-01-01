package com.dada.clock;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** A small widget with a line and a clock: the larger the size, the higher. */
final class SizeIcon extends Drawable {
    private static final int WIDTH = 23;
    private static final int[] HEIGHTS = {0, 10, 15, 20, 25};
    private static final float STROKE = 1.5f;
    private static final float CORNER = 3.5f;
    private static final float LINE_WIDTH = 9;
    private static final float INSET = 4;
    private static final float CLOCK_TOP = 6;
    private static final float CLOCK_CORNER = 1.5f;
    private static final int CLOCK_ALPHA = 90;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int size;
    private final int color;
    private final float dp;

    SizeIcon(int size, int color, float dp) {
        this.size = size;
        this.color = color;
        this.dp = dp;
    }

    @Override
    public void draw(Canvas canvas) {
        float height = HEIGHTS[size];
        canvas.save();
        canvas.translate(getBounds().exactCenterX(), getBounds().exactCenterY());
        canvas.scale(dp, dp);
        canvas.translate(-WIDTH / 2f, -height / 2);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(STROKE);
        canvas.drawRoundRect(0, 0, WIDTH, height, CORNER, CORNER, paint);
        if (size == TallClock.STOCK) {      // Too low for a line above the clock.
            canvas.drawLine(INSET, height / 2, INSET + LINE_WIDTH / 2, height / 2, paint);
            fill(canvas, WIDTH / 2f + 1, INSET - 1, WIDTH - INSET, height - INSET + 1);
        } else {
            canvas.drawLine((WIDTH - LINE_WIDTH) / 2, INSET - 0.5f, (WIDTH + LINE_WIDTH) / 2, INSET - 0.5f, paint);
            fill(canvas, INSET, CLOCK_TOP, WIDTH - INSET, height - INSET + 1);
        }
        canvas.restore();
    }

    private void fill(Canvas canvas, float left, float top, float right, float bottom) {
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(CLOCK_ALPHA);
        canvas.drawRoundRect(left, top, right, bottom, CLOCK_CORNER, CLOCK_CORNER, paint);
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter filter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
