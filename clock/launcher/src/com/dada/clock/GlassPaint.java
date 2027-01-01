package com.dada.clock;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import com.hihonor.android.launcher.transparentmode.TransparentModeMgr;
import com.hihonor.android.launcher.wallpaper.BlurStyle;
import com.hihonor.android.launcher.wallpaper.WallpaperBlurMgr;

/** The menu and dragging show a picture of the widget, and a picture has no material: draw the digits like it. */
final class GlassPaint {
    private static final float SATURATION = 1.77f;      // These three give the colors that the material has on the screen.
    private static final float WALLPAPER = 0.65f;
    private static final float WHITE = 110;
    private static final int EDGE_COLOR = 0x5AFFFFFF;
    private static final float EDGE_DP = 0.6f;

    private GlassPaint() {}

    /** False when there is no wallpaper that this canvas can draw. */
    static boolean draw(Canvas canvas, View view, Path digits) {
        Bitmap wallpaper = WallpaperBlurMgr.instance().getDefaultOrBlurScaledWallpaper(BlurStyle.STYLE_WINDOW_BLUR, false, false);
        if (wallpaper == null || wallpaper.isRecycled()) return false;
        if (wallpaper.getConfig() == Bitmap.Config.HARDWARE) wallpaper = wallpaper.copy(Bitmap.Config.ARGB_8888, false);
        int[] screen = new int[2];
        view.getLocationOnScreen(screen);
        float scale = 1 / TransparentModeMgr.instance().getTransparentBlurScale();
        Matrix place = new Matrix();
        place.setScale(scale, scale);
        place.postTranslate(-screen[0], -screen[1]);
        BitmapShader shader = new BitmapShader(wallpaper, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(place);
        ColorMatrix colors = new ColorMatrix();
        colors.setSaturation(SATURATION);
        colors.postConcat(new ColorMatrix(new float[] {
                WALLPAPER, 0, 0, 0, WHITE,
                0, WALLPAPER, 0, 0, WHITE,
                0, 0, WALLPAPER, 0, WHITE,
                0, 0, 0, 1, 0}));
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        fill.setShader(shader);
        fill.setColorFilter(new ColorMatrixColorFilter(colors));
        canvas.drawPath(digits, fill);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(EDGE_DP * view.getResources().getDisplayMetrics().density);
        edge.setColor(EDGE_COLOR);
        canvas.drawPath(digits, edge);
        return true;
    }
}
