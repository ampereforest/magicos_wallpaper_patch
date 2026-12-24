package hihonor.android.hncube;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.util.Log;
import hihonor.android.resources.HnResourcesCacheUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Supplier;

/**
 * Icon styles "Transparent Light" and "Transparent Dark" (transparent_config.xml of the style: transparent, dynamic and, for the
 * light one, light): themed icons whose plate is a thin tint on the launcher's glass. DadaPalette gives them their colours.
 *
 * An icon is drawn twice, with two different plate colours. Where the two pictures differ, there is plate, and the size of
 * the difference says how much. Only that part gets see-through: marks stay solid, and what a drawing cuts out of them in
 * the plate's colour stays visible, with clean edges.
 */
public final class DadaGlass {
    /** Share of the plate's colour on the glass. Glass alone gives too little contrast on wallpapers with bright and black parts. */
    private static final float DARK_TINT = 0.32f, LIGHT_TINT = 0.45f;
    /** Kinds of themed icons: Honor's solid plates, light symbols on a dark tint, dark symbols on a light tint. */
    static final int SOLID = 0, LIGHT = 1, DARK = 2;
    private static final String TAG = "DadaGlass";
    private static final int PLATE = 0x020502a0;    // magic_appicon_bg_start1; the palette gives all plates this colour.
    private static final float LAYER = 108f / 72f;
    private static final ThreadLocal<Integer> PREVIEW = new ThreadLocal<>();

    private DadaGlass() { }

    /** True for a glass style in use, or if a preview asks for one. */
    public static boolean active() {
        return kind() != SOLID;
    }

    /** True or false for the mode whose colours a glass style always has, null if the phone's mode decides. */
    public static Boolean night() {
        int kind = kind();
        return kind == SOLID ? null : (Boolean) (kind == LIGHT);
    }

    private static int kind() {
        Integer preview = PREVIEW.get();
        if (preview != null) return preview;
        if (!HnResourcesCacheUtils.getConfigBoolean("dynamic") || !HnResourcesCacheUtils.getConfigBoolean("transparent")) return SOLID;
        return HnResourcesCacheUtils.getConfigBoolean("light") ? LIGHT : DARK;
    }

    /** Draws one kind, whatever style is in use. */
    static <T> T with(int kind, Supplier<T> drawing) {
        PREVIEW.set(kind);
        try {
            return drawing.get();
        } finally {
            PREVIEW.remove();
        }
    }

    /** For a drawing of CubeRes.hnp; also for the plates of calendar, clock and weather. */
    static Drawable drawing(Resources resources, Drawable drawable) {
        if (!(drawable instanceof VectorDrawable) || !active()) return drawable;
        try {
            int plate = CubeResources.getAdaptResource(resources, "glass").getColor(PLATE), other = opposite(plate);
            VectorDrawable vector = (VectorDrawable) drawable.mutate();
            Bitmap first = render(vector);
            if (recolour(rootOf(vector), plate, other) == 0) return drawable;
            Bitmap second = render(vector);
            return new BitmapDrawable(resources, thin(first, second, plate, other));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "keeping the solid plate: " + error);
            return drawable;
        }
    }

    /** For an app with its own themed layer. AdaptiveIconDrawable itself always draws on black. */
    static Drawable layer(Resources resources, Drawable icon, Drawable monochrome, int[] colours, int size) {
        if (icon == null || size <= 0 || !active()) return icon;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(thin(colours[0]));
        int extent = Math.round(size * LAYER), start = (size - extent) / 2;
        Rect before = monochrome.copyBounds();
        monochrome.setBounds(start, start, start + extent, start + extent);
        monochrome.draw(canvas);
        monochrome.setBounds(before);
        return new BitmapDrawable(resources, bitmap);
    }

    static int thin(int plate) {
        return Math.round(255 * tint()) << 24 | plate & 0xFFFFFF;
    }

    private static float tint() {
        return kind() == DARK ? LIGHT_TINT : DARK_TINT;
    }

    /** A colour that is far from the given one in every channel. */
    static int opposite(int colour) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) result = result << 8 | ((colour >> shift & 0xFF) < 128 ? 0xFF : 0);
        return result;
    }

    /** The first picture with its plate made see-through. */
    static Bitmap thin(Bitmap first, Bitmap second, int plate, int other) {
        if (first == null || second == null) return first;
        int width = first.getWidth(), height = first.getHeight(), full = difference(plate, other);
        float tint = tint();
        int[] pixels = new int[width * height], compare = new int[width * height];
        first.getPixels(pixels, 0, width, 0, 0, width, height);
        second.getPixels(compare, 0, width, 0, 0, width, height);
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 == 0 || pixels[i] == compare[i]) continue;
            pixels[i] = pixel(pixels[i], plate, tint, Math.min(1f, (float) difference(pixels[i], compare[i]) / full));
        }
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        result.setDensity(first.getDensity());
        result.setPixels(pixels, 0, width, 0, 0, width, height);
        return result;
    }

    /** share: how much of the pixel is plate. */
    private static int pixel(int colour, int plate, float tint, float share) {
        float cover = 1 - share * (1 - tint);
        int result = Math.round((colour >>> 24) * cover);
        for (int shift = 16; shift >= 0; shift -= 8) {
            float channel = ((colour >> shift & 0xFF) - share * (1 - tint) * (plate >> shift & 0xFF)) / cover;
            result = result << 8 | Math.max(0, Math.min(255, Math.round(channel)));
        }
        return result;
    }

    private static int difference(int a, int b) {
        int sum = 0;
        for (int shift = 16; shift >= 0; shift -= 8) sum += Math.abs((a >> shift & 0xFF) - (b >> shift & 0xFF));
        return sum;
    }

    private static Bitmap render(VectorDrawable vector) {
        int width = vector.getIntrinsicWidth(), height = vector.getIntrinsicHeight();
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        vector.setBounds(0, 0, width, height);
        vector.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static Object rootOf(VectorDrawable vector) throws ReflectiveOperationException {
        return field(field(vector, VectorDrawable.class, "mVectorState"), null, "mRootGroup");
    }

    private static Object field(Object owner, Class<?> type, String name) throws ReflectiveOperationException {
        Field field = (type != null ? type : owner.getClass()).getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    /** Gives all parts in the plate's colour the other colour and returns their number. */
    private static int recolour(Object group, int from, int to) throws ReflectiveOperationException {
        int count = 0;
        for (Object part : (List<?>) field(group, null, "mChildren")) {
            String kind = part.getClass().getSimpleName();
            if (kind.equals("VGroup")) count += recolour(part, from, to);
            if (!kind.equals("VFullPath")) continue;
            for (String property : new String[] {"FillColor", "StrokeColor"}) {
                Method get = part.getClass().getDeclaredMethod("get" + property);
                get.setAccessible(true);
                if ((int) get.invoke(part) != from) continue;
                Method set = part.getClass().getDeclaredMethod("set" + property, int.class);
                set.setAccessible(true);
                set.invoke(part, to);
                count++;
            }
        }
        return count;
    }
}
