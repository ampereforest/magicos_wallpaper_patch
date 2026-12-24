package hihonor.android.hncube;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;

/**
 * Themed icon for an app that brings none and has no drawing in CubeRes.hnp. Called by
 * CubeResourcesAdapter.handleOriginDrawable(); on null the caller goes on with Honor's original icon on a plate.
 */
public final class DadaForcedIcon {
    private static final String TAG = "DadaForcedIcon";
    private static final int PLATE = 0x020502a0;    // magic_appicon_bg_start1
    private static final int STRONG = 0x020502a2;   // magic_appicon_light_fg_color1
    private static final int SOFT = 0x020502a4;     // magic_appicon_light_fg_color3
    private static final float LAYER = 108f / 72f;  // An adaptive layer is larger than the visible icon.
    private static final float LOGO = 0.62f;        // Size of a free-standing logo on the plate.

    private DadaForcedIcon() { }

    /** Returns a full square; the caller cuts the shape. */
    public static Bitmap create(Resources resources, Drawable drawable, Bitmap bitmap, int size) {
        if (size <= 0 || drawable == null && bitmap == null) return null;
        try {
            Resources palette = CubeResources.getAdaptResource(resources, "forced");
            int plate = palette.getColor(PLATE), strong = palette.getColor(STRONG), soft = palette.getColor(SOFT);
            Bitmap icon = create(drawable, bitmap, size, plate, strong, soft);
            if (icon == null || !DadaGlass.active()) return icon;
            int other = DadaGlass.opposite(plate);
            return DadaGlass.thin(icon, create(drawable, bitmap, size, other, strong, soft), plate, other);
        } catch (RuntimeException | OutOfMemoryError error) {
            Log.w(TAG, "keeping the original icon: " + error);
            return null;
        }
    }

    static Bitmap create(Drawable drawable, Bitmap bitmap, int size, int plate, int strong, int soft) {
        boolean adaptive = bitmap == null && drawable instanceof AdaptiveIconDrawable;
        Bitmap canvasBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(canvasBitmap);
        if (adaptive && ownLayer((AdaptiveIconDrawable) drawable, canvas, size, plate, strong)) return canvasBitmap;
        if (adaptive) {
            drawLayers((AdaptiveIconDrawable) drawable, canvas, size);
        } else {
            drawFitted(drawable, bitmap, canvas, size, 1f);
        }
        int[] pixels = pixels(canvasBitmap, size);
        boolean tile = adaptive || DadaIconInk.isTile(pixels, size);
        if (!tile) {
            canvasBitmap.eraseColor(0);
            drawFitted(drawable, bitmap, canvas, size, LOGO);
            pixels = pixels(canvasBitmap, size);
        }
        int[] result = new DadaIconInk(size, plate, strong, soft).draw(pixels, tile);
        if (result == null) return null;
        canvasBitmap.setPixels(result, 0, size, 0, 0, size, size);
        return canvasBitmap;
    }

    /** The app's own themed layer in a form Honor does not accept (it wants a VectorDrawable). */
    private static boolean ownLayer(AdaptiveIconDrawable icon, Canvas canvas, int size, int plate, int strong) {
        Drawable layer = icon.getMonochrome();
        if (layer == null) return false;
        Bitmap mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int extent = Math.round(size * LAYER), start = (size - extent) / 2;
        layer.setTint(strong);
        drawAt(layer, new Canvas(mask), new Rect(start, start, start + extent, start + extent));
        int covered = 0;
        for (int pixel : pixels(mask, size)) if (pixel >>> 24 >= 128) covered++;
        if (covered < 0.02f * size * size || covered > 0.75f * size * size) return false; // Empty or a full tile.
        canvas.drawColor(plate);
        canvas.drawBitmap(mask, 0, 0, null);
        return true;
    }

    private static int[] pixels(Bitmap bitmap, int size) {
        int[] pixels = new int[size * size];
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size);
        return pixels;
    }

    private static void drawLayers(AdaptiveIconDrawable icon, Canvas canvas, int size) {
        int layer = Math.round(size * LAYER);
        int start = (size - layer) / 2;
        for (Drawable part : new Drawable[] {icon.getBackground(), icon.getForeground()}) {
            if (part != null) drawAt(part, canvas, new Rect(start, start, start + layer, start + layer));
        }
    }

    private static void drawAt(Drawable drawable, Canvas canvas, Rect area) {
        Rect before = drawable.copyBounds();
        drawable.setBounds(area);
        drawable.draw(canvas);
        drawable.setBounds(before);
    }

    /** Draws the icon without its empty margin, its longer side being `share` of the plate. */
    private static void drawFitted(Drawable drawable, Bitmap bitmap, Canvas canvas, int size, float share) {
        Bitmap source = bitmap;
        if (source == null) {
            source = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            drawAt(drawable, new Canvas(source), new Rect(0, 0, size, size));
        } else if (source.getConfig() == Bitmap.Config.HARDWARE) {
            source = source.copy(Bitmap.Config.ARGB_8888, false);
        }
        Rect content = content(source);
        if (content == null) return;
        float scale = size * share / Math.max(content.width(), content.height());
        int width = Math.round(content.width() * scale), height = Math.round(content.height() * scale);
        int left = (size - width) / 2, top = (size - height) / 2;
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, content, new Rect(left, top, left + width, top + height), paint);
    }

    private static Rect content(Bitmap bitmap) {
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        Rect area = null;
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 < 128) continue;
            int x = i % width, y = i / width;
            if (area == null) area = new Rect(x, y, x + 1, y + 1);
            else area.union(new Rect(x, y, x + 1, y + 1));
        }
        return area;
    }
}
