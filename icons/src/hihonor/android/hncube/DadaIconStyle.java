package hihonor.android.hncube;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import hihonor.android.hwutil.IconBitmapUtils;

/** The icon styles that are drawn in the wallpaper's colours ("dynamic"), for the launcher and all pages that offer styles. */
public final class DadaIconStyle {
    /** Light symbols on a dark tint, dark symbols on a light tint. */
    public static final String[] GLASS = {"Transparent Light", "Transparent Dark"};
    private static final String SOLID = "Glory (dynamic)";
    private static final String HONOR_CAMERA = "com.hihonor.camera", CAMERA = "com.android.camera";
    private static final int PLATE = 0x020502a0;                         // magic_appicon_bg_start1
    private static final int GLASS_COLOUR = 0x2d7d7d7d;                  // Glass in Honor's preview pictures.
    private static final float GLASS_TO_SOLID = 255f / (GLASS_COLOUR >>> 24);
    private static final int CARD_TINT = 0x80;                           // On a plain card there is no wallpaper that gives contrast.

    private static final float SHAPE_MARGIN = 0.058f;                    // Empty edge around Honor's icon shape.

    private DadaIconStyle() { }

    /** A style with themed icons. */
    public static boolean isDynamic(String title) {
        return SOLID.equals(title) || isGlass(title);
    }

    public static boolean isGlass(String title) {
        return kind(title) != DadaGlass.SOLID;
    }

    private static int kind(String title) {
        return GLASS[0].equals(title) ? DadaGlass.LIGHT : GLASS[1].equals(title) ? DadaGlass.DARK : DadaGlass.SOLID;
    }

    /** An icon of a picture of Home. Home itself adds glass and shape; here they are part of the icon, as in Honor's own glass pictures. */
    public static Drawable preview(Context context, String name, String title) {
        Drawable icon = icon(context, name, title);
        return icon == null || !isGlass(title) ? icon : rounded(context, icon, GLASS_COLOUR);
    }

    /**
     * Draws the icons as they look now into the tiles of a style's card. Null if one of them is missing.
     * The tiles' shape and, for glass, their bright edge come from the picture.
     */
    public static Bitmap paint(Context context, Bitmap picture, String title, String[] names, Rect[] tiles) {
        Bitmap icons = Bitmap.createBitmap(picture.getWidth(), picture.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(icons);
        Paint under = new Paint();
        under.setColor(cardTint(context, title));
        for (int i = 0; i < tiles.length; i++) {
            Drawable icon = icon(context, names[i], title);
            if (icon == null) return null;
            canvas.drawRect(tiles[i], under);
            icon.setBounds(tiles[i]);
            icon.draw(canvas);
        }
        Paint shape = new Paint();
        shape.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        if (isGlass(title)) {
            ColorMatrix solid = new ColorMatrix();
            solid.setScale(1, 1, 1, GLASS_TO_SOLID);
            shape.setColorFilter(new ColorMatrixColorFilter(solid));
        }
        canvas.drawBitmap(picture, 0, 0, shape);
        Bitmap result = picture.copy(Bitmap.Config.ARGB_8888, true);
        new Canvas(result).drawBitmap(icons, 0, 0, null);
        return result;
    }

    /** The same for the full-screen picture of a style, which has no transparent parts. Icons that are missing leave an empty place. */
    public static Bitmap page(Context context, Bitmap picture, String title, String[] names, Rect[] tiles) {
        Bitmap result = picture.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(result);
        for (int i = 0; i < tiles.length; i++) {
            Drawable icon = icon(context, names[i], title);
            if (!isGlass(title)) erase(result, tiles[i]);      // Honor's coloured icon; the picture of a glass style has empty glass.
            if (icon == null) continue;
            icon = rounded(context, icon, cardTint(context, title));
            Rect whole = new Rect(tiles[i]);
            int margin = Math.round(whole.width() * SHAPE_MARGIN);
            whole.inset(-margin, -margin);
            icon.setBounds(whole);
            icon.draw(canvas);
        }
        return result;
    }

    /** The icon that Home shows for an app while the style is in use. Null if the app is neither installed nor drawn by Honor. */
    private static Drawable icon(Context context, String name, String title) {
        return DadaGlass.with(kind(title), () -> {
            Drawable own = HONOR_CAMERA.equals(name) ? installed(context, CAMERA) : null;
            if (own != null) return own;
            Drawable drawing = CubeResourcesAdapter.getVectorDrawable(context.getResources(), name);
            return drawing != null ? drawing : installed(context, name);
        });
    }

    private static int cardTint(Context context, String title) {
        if (!isGlass(title)) return 0;
        int plate = DadaGlass.with(kind(title), () -> CubeResources.getAdaptResource(context.getResources(), "card").getColor(PLATE));
        return CARD_TINT << 24 | plate & 0xFFFFFF;
    }

    /** In the icon shape that is chosen now. */
    private static Drawable rounded(Context context, Drawable icon, int under) {
        int size = CubeResources.sStandardBgSize;
        Bitmap plate = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(plate);
        canvas.drawColor(under);
        icon.setBounds(0, 0, size, size);
        icon.draw(canvas);
        return new BitmapDrawable(context.getResources(), CubeResourcesAdapter.handleRoundCorner(context.getResources(), plate, size));
    }

    /** Fills a tile from the colours around it. */
    private static void erase(Bitmap picture, Rect tile) {
        int margin = Math.max(3, tile.width() / 24), left = tile.left - margin, top = tile.top - margin;
        int width = tile.width() + 2 * margin, height = tile.height() + 2 * margin;
        int[] pixels = new int[width * height];
        picture.getPixels(pixels, 0, width, left, top, width, height);
        int lastRow = (height - 1) * width;
        for (int y = 1; y < height - 1; y++) {
            float down = (float) y / (height - 1);
            for (int x = 1; x < width - 1; x++) {
                float across = (float) x / (width - 1);
                int colour = 0xFF;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    float sides = mix(pixels[y * width], pixels[y * width + width - 1], shift, across) + mix(pixels[x], pixels[lastRow + x], shift, down);
                    float corners = (1 - down) * mix(pixels[0], pixels[width - 1], shift, across) + down * mix(pixels[lastRow], pixels[lastRow + width - 1], shift, across);
                    colour = colour << 8 | Math.max(0, Math.min(255, Math.round(sides - corners)));
                }
                pixels[y * width + x] = colour;
            }
        }
        picture.setPixels(pixels, 0, width, left, top, width, height);
    }

    private static float mix(int from, int to, int shift, float share) {
        return (from >> shift & 0xFF) * (1 - share) + (to >> shift & 0xFF) * share;
    }

    /** Honor keeps one mask per process, made for the first size. Another size than the framework's own gives wrong proportions. */
    private static Drawable installed(Context context, String name) {
        try {
            PackageManager manager = context.getPackageManager();
            ApplicationInfo app = manager.getApplicationInfo(name, 0);
            Resources resources = manager.getResourcesForApplication(app);
            BitmapDrawable icon = CubeResourcesAdapter.getCubedAppIcon(null, resources, name, null, app.icon, CubeResources.sStandardBgSize);
            Rect plate = icon == null ? null : IconBitmapUtils.getIconInfo(icon.getBitmap());
            // Without the empty edge it is as large as Honor's drawings.
            return plate == null ? icon
                    : new BitmapDrawable(resources, Bitmap.createBitmap(icon.getBitmap(), plate.left, plate.top, plate.width() + 1, plate.height() + 1));
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            Log.i("DadaIconStyle", "no icon for " + name + ": " + error);
            return null;
        }
    }
}
