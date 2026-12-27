package com.android.settings.dada;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

/** Picture of a round piece of glass on black: behind the icon of the preview frame, or in a tile with a small icon of its own. */
final class GlassCircle extends Drawable {
    private static final int VISIBLE_ALPHA = 64;
    private static final float RIM_DP = 1f;

    private final ImageView mIcon;
    /** The view that this is the foreground of, or null in a tile. */
    private final View mFrame;
    private final float mTileIcon;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mPercent;
    private Drawable mMeasured;
    private Bitmap mPicture;
    /** Radius of the circle around the visible part of the icon, as part of the width of its view. */
    private float mReach = 0.5f;

    GlassCircle(ImageView icon, View frame) {
        this(icon, frame, 0);
    }

    GlassCircle(ImageView icon, float tileIcon) {
        this(icon, null, tileIcon);
    }

    private GlassCircle(ImageView icon, View frame, float tileIcon) {
        mIcon = icon;
        mFrame = frame;
        mTileIcon = tileIcon;
        mRim.setStyle(Paint.Style.STROKE);
        mRim.setStrokeWidth(RIM_DP * icon.getResources().getDisplayMetrics().density);
    }

    void setPercent(int percent) {
        mPercent = percent;
        invalidateSelf();
    }

    boolean iconChanged() {
        return mIcon.getDrawable() != mMeasured;
    }

    @Override
    public void draw(Canvas canvas) {
        if (mPercent == 0 || mIcon.getWidth() == 0) {
            return;
        }
        if (iconChanged()) {
            measure();
        }
        float x = getBounds().exactCenterX();
        float y = getBounds().exactCenterY();
        float box = mTileIcon * getBounds().width();
        if (mFrame != null) {
            box = mIcon.getWidth();
            x = mIcon.getX() + box / 2 - mFrame.getX();
            y = mIcon.getY() + box / 2 - mFrame.getY();
        } else {
            box /= 2 * mReach;    // Every icon gets the same visible size in a tile.
        }
        float radius = mReach * box * mPercent / 100;
        mFill.setShader(new LinearGradient(x - radius, y - radius, x + radius, y + radius,
                new int[] {0x3dffffff, 0x1affffff, 0x24ffffff}, null, Shader.TileMode.CLAMP));
        mRim.setShader(new LinearGradient(x - radius, y - radius, x + radius, y + radius,
                new int[] {0xccffffff, 0x33ffffff, 0x99ffffff}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius, mFill);
        canvas.drawCircle(x, y, radius - mRim.getStrokeWidth() / 2, mRim);
        if (mFrame == null && mPicture != null) {
            canvas.drawBitmap(mPicture, null, new RectF(x - box / 2, y - box / 2, x + box / 2, y + box / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
        }
    }

    /** Draw the icon as its view does (scaled into the square, centred) and find its visible part. */
    private void measure() {
        Drawable icon = mIcon.getDrawable();
        mMeasured = icon;
        int box = mIcon.getWidth();
        if (icon == null || icon.getIntrinsicWidth() <= 0 || icon.getIntrinsicHeight() <= 0) {
            return;
        }
        float scale = Math.min((float) box / icon.getIntrinsicWidth(), (float) box / icon.getIntrinsicHeight());
        mPicture = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(mPicture);
        canvas.translate((box - scale * icon.getIntrinsicWidth()) / 2, (box - scale * icon.getIntrinsicHeight()) / 2);
        canvas.scale(scale, scale);
        icon.draw(canvas);
        float farthest = 0;
        for (int y = 0; y < box; y++) {
            for (int x = 0; x < box; x++) {
                if (Color.alpha(mPicture.getPixel(x, y)) >= VISIBLE_ALPHA) {
                    float fromX = x - (box - 1) / 2f;
                    float fromY = y - (box - 1) / 2f;
                    farthest = Math.max(farthest, fromX * fromX + fromY * fromY);
                }
            }
        }
        if (farthest > 0) {
            mReach = ((float) Math.sqrt(farthest) + 0.5f) / box;
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
