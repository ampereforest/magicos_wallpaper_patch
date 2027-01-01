package com.dada.clock;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Path;
import android.provider.Settings;

import com.hihonor.android.graphics.material.HnMaterial;
import com.hihonor.android.graphics.material.HnMaterialFactory;
import com.hihonor.android.graphics.material.atomiceffect.BlurParamEx;
import com.hihonor.android.graphics.material.atomiceffect.EdgeLightParamEx;
import com.hihonor.android.graphics.material.atomiceffect.GlassParamEx;
import com.hihonor.android.graphics.material.atomiceffect.ShapeParamEx;
import com.hihonor.android.launcher.transparentmode.params.DecorationConfig;
import com.hihonor.android.launcher.wallpaper.BlurStyle;
import com.hihonor.android.launcher.wallpaper.WallpaperBlurMgr;

/**
 * Tells the launcher that a view is the clock and gets the material of the lock screen's clock. Values: long_clock_config in
 * SystemUI's business_config.json and its ElementConfig. The shape is whatever the view draws, so moving digits cost nothing extra.
 */
public final class GlassPath extends Path {
    private static final int MATERIAL_WITH_BLUR = 2;
    private static final int LIQUID = 2;
    private static final int DEFAULT_DEGREE = 60;
    private static final float LENS = 0.5f;             // Refraction, depth and dispersion.
    private static final float THICKNESS = 2;
    private static final float ERODE = 1.99f;
    private static final float LIVE_WALLPAPER_SCALE = 0.25f;
    private static final int LIGHT_FROM = 225;

    private final int ink;
    private final boolean liquid;
    private final float degree;

    GlassPath(Context context, int ink, int width, int height) {
        ContentResolver settings = context.getContentResolver();
        this.ink = ink | 0xFF000000;
        liquid = Settings.System.getInt(settings, "transparency_material", LIQUID) == LIQUID;
        degree = Settings.System.getInt(settings, "transparency_value", DEFAULT_DEGREE) / 100f;
        addRect(0, 0, width, height, Direction.CW);
    }

    /** Called at the end of WindowBlurUtil.buildBlurParams(). */
    public static HnMaterial refine(DecorationConfig config, HnMaterial material) {
        Path path = config.getShapeConfig().getPath();
        if (!(path instanceof GlassPath)) return material;
        config.setIsLayer(!hasWallpaper());
        return ((GlassPath) path).material();
    }

    /** False with a live wallpaper: then the glass shows what is behind the window. */
    private static boolean hasWallpaper() {
        return WallpaperBlurMgr.instance().isBlurScaledWallpaperExist(BlurStyle.STYLE_WINDOW_BLUR);
    }

    static float opacity(boolean light, float degree) {
        return light ? 0.45f - 0.0117f * degree - 0.2583f * degree * degree : 0.65f + 0.0167f * degree - 0.1667f * degree * degree;
    }

    static boolean isLight(int ink) {
        return Color.luminance(ink) > 0.5f;
    }

    private HnMaterial material() {
        boolean light = isLight(ink);
        HnMaterial material = HnMaterialFactory.createMaterial(MATERIAL_WITH_BLUR);
        GlassParamEx glass = new GlassParamEx(ink, opacity(light, degree), liquid ? LENS : 0);
        glass.setDepth(liquid ? LENS : 0);
        glass.setDispersion(liquid ? LENS : 0);
        glass.setThickness(liquid ? THICKNESS : 0);
        material.setGlassParamEx(glass);
        material.setBlurParamEx(blur(light));
        EdgeLightParamEx edge = new EdgeLightParamEx(LIGHT_FROM, 1);
        edge.setColor(Color.WHITE);
        material.setEdgeLightParamEx(edge);
        ShapeParamEx shape = new ShapeParamEx();
        shape.setShapeType(ShapeParamEx.Shape.Text);
        material.setShapeParamEx(shape);
        return material;
    }

    private BlurParamEx blur(boolean light) {
        float radius = liquid ? 32 - 30.667f * degree + 6.667f * degree * degree : 100 - 76.667f * degree + 16.667f * degree * degree;
        float saturation = light ? 1.7f - 0.35f * degree - 0.25f * degree * degree : 1.5f;
        BlurParamEx blur = new BlurParamEx(radius, saturation, ERODE, MATERIAL_WITH_BLUR);
        float brightness = light ? 0.09f : 0;
        blur.setBrightnessParams(brightness, brightness, brightness, 0);
        if (!hasWallpaper()) {
            blur.setScale(LIVE_WALLPAPER_SCALE);
            blur.setRadius(radius * LIVE_WALLPAPER_SCALE);
        }
        return blur;
    }
}
