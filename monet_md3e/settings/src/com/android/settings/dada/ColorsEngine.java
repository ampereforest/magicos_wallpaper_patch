package com.android.settings.dada;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.util.Log;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** JNI bridge to Rust libdada_colors.so + rootless WallpaperManager/Settings.Secure palette engine. */
final class ColorsEngine {
    private static final String TAG = "DadaColors";
    private static final String SECURE_KEY = "theme_customization_overlay_packages";
    private static final int SAMPLE_SIDE = 96;
    private static final boolean LOADED;

    static {
        boolean ok = false;
        try {
            System.loadLibrary("dada_colors");
            ok = true;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to load libdada_colors.so", t);
        }
        LOADED = ok;
    }

    static final class Palette {
        final int index;
        final int seedArgb;
        final String seedHex;
        final String style;
        final String source;
        final int[] swatch; // 4 ARGB: [top, bottomLeft, bottomRight, ring]
        final int[] light;  // 10 ARGB preview tokens
        final int[] dark;   // 10 ARGB preview tokens

        Palette(int index, int seedArgb, String seedHex, String style, String source,
                int[] swatch, int[] light, int[] dark) {
            this.index = index;
            this.seedArgb = seedArgb;
            this.seedHex = seedHex;
            this.style = style;
            this.source = source;
            this.swatch = swatch;
            this.light = light;
            this.dark = dark;
        }

        boolean isMonochrome() {
            return "MONOCHROMATIC".equals(style);
        }
    }

    private ColorsEngine() {}

    private static native String nativeExtractPalettes(
            int[] colors, int[] counts, int currentSeed, String currentStyle);

    private static native String nativeBuildOverlayJson(
            String existing, int seedArgb, String style, String source, long timestampMs);

    /** The 11 palettes, then the one that is applied now (it can come from an earlier wallpaper). */
    static List<Palette> loadPalettes(Context context) {
        if (!LOADED) {
            return fallbackPalettes();
        }
        int[][] colors = wallpaperColors(context);
        String stored = Settings.Secure.getString(context.getContentResolver(), SECURE_KEY);
        String seedNow = storedSeed(stored);
        String raw = nativeExtractPalettes(colors[0], colors[1],
                seedNow == null ? 0 : (int) (0xFF000000L | Long.parseLong(seedNow, 16)), storedStyle(stored));
        if (raw == null || raw.isEmpty()) {
            return fallbackPalettes();
        }
        List<Palette> list = new ArrayList<>(12);
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String[] parts = lines[i].split("\\|");
            if (parts.length != 6) continue;
            String hex = parts[0].toUpperCase(Locale.ROOT);
            int seed = (int) (0xFF000000L | Long.parseLong(hex, 16));
            int[] sw = parseHexList(parts[3], 4);
            int[] lt = parseHexList(parts[4], 10);
            int[] dk = parseHexList(parts[5], 10);
            list.add(new Palette(i, seed, hex, parts[1], parts[2], sw, lt, dk));
        }
        return list.size() == 12 ? list : fallbackPalettes();
    }

    /** Index of the applied palette, or -1 when it is none of the 11. */
    static int findActiveIndex(Context context, List<Palette> palettes) {
        String stored = Settings.Secure.getString(context.getContentResolver(), SECURE_KEY);
        String seed = storedSeed(stored);
        String style = storedStyle(stored);
        if (seed == null) {
            return 0; // Android follows the wallpaper, which is palette 1.
        }
        for (int i = 0; i < palettes.size(); i++) {
            Palette p = palettes.get(i);
            if (p.isMonochrome() ? p.style.equals(style) : seed.equals(p.seedHex) && p.style.equals(style)) {
                return i;
            }
        }
        return -1;
    }

    /** RRGGBB of the stored palette, or null when Android follows the wallpaper. */
    private static String storedSeed(String stored) {
        String seed = stored == null ? null : extractJsonString(stored, "android.theme.customization.system_palette");
        if (seed == null) return null;
        seed = seed.replace("#", "").toUpperCase(Locale.ROOT);
        if (seed.length() == 8) seed = seed.substring(2);
        return seed.matches("[0-9A-F]{6}") ? seed : null;
    }

    private static String storedStyle(String stored) {
        String style = stored == null ? null : extractJsonString(stored, "android.theme.customization.theme_style");
        return style == null ? "TONAL_SPOT" : style;
    }

    static boolean applyPalette(Context context, Palette palette) {
        ContentResolver cr = context.getContentResolver();
        String existing = Settings.Secure.getString(cr, SECURE_KEY);
        if (existing == null) existing = "";
        long now = System.currentTimeMillis();
        String json = LOADED
                ? nativeBuildOverlayJson(existing, palette.seedArgb, palette.style, palette.source, now)
                : "{\"android.theme.customization.system_palette\":\"" + palette.seedHex
                  + "\",\"android.theme.customization.accent_color\":\"" + palette.seedHex
                  + "\",\"android.theme.customization.theme_style\":\"" + palette.style
                  + "\",\"android.theme.customization.color_source\":\"" + palette.source
                  + "\",\"android.theme.customization.color_both\":\"1\""
                  + ",\"_applied_timestamp\":" + now + "}";
        boolean ok = Settings.Secure.putString(cr, SECURE_KEY, json);
        Log.i(TAG, "Applied palette #" + (palette.index + 1) + " seed=" + palette.seedHex
                + " style=" + palette.style + " ok=" + ok);
        return ok;
    }

    /** {colors, counts}: the same quantized colours SystemUI takes its own seed from. */
    private static int[][] wallpaperColors(Context context) {
        try {
            WallpaperColors found = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            Map<?, ?> all = found == null ? null
                    : (Map<?, ?>) WallpaperColors.class.getMethod("getAllColors").invoke(found);
            if (all != null && !all.isEmpty()) {
                int[][] out = new int[2][all.size()];
                int i = 0;
                for (Map.Entry<?, ?> entry : all.entrySet()) {
                    out[0][i] = (Integer) entry.getKey();
                    out[1][i++] = (Integer) entry.getValue();
                }
                return out;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "No wallpaper colors, reading its pixels", e);
        }
        int[] pixels = readWallpaperPixels(context);
        int[] counts = new int[pixels.length];
        Arrays.fill(counts, 1);
        return new int[][] {pixels, counts};
    }

    private static int[] readWallpaperPixels(Context context) {
        Bitmap bmp = decodeWallpaper(context, SAMPLE_SIDE);
        if (bmp == null) {
            return new int[0];
        }
        Bitmap scaled = null;
        try {
            if (bmp.getWidth() > SAMPLE_SIDE || bmp.getHeight() > SAMPLE_SIDE) {
                scaled = Bitmap.createScaledBitmap(bmp, SAMPLE_SIDE, SAMPLE_SIDE, true);
            } else {
                scaled = bmp;
            }
            if (scaled.getConfig() == Bitmap.Config.HARDWARE) {
                Bitmap soft = scaled.copy(Bitmap.Config.ARGB_8888, false);
                if (scaled != bmp) scaled.recycle();
                scaled = soft;
            }
            int w = scaled.getWidth();
            int h = scaled.getHeight();
            int[] pixels = new int[w * h];
            scaled.getPixels(pixels, 0, w, 0, 0, w, h);
            return pixels;
        } catch (Throwable t) {
            Log.w(TAG, "Wallpaper pixel read failed", t);
            return new int[0];
        } finally {
            if (scaled != null && scaled != bmp) scaled.recycle();
            bmp.recycle();
        }
    }

    /** The picture of the Home screen, at least `side` pixels wide and high, for the preview. */
    static Bitmap homeWallpaper(Context context, int side) {
        Bitmap picture = decodeWallpaper(context, side);
        return picture == null || picture.getConfig() != Bitmap.Config.HARDWARE ? picture : picture.copy(Bitmap.Config.ARGB_8888, false);
    }

    private static Bitmap decodeWallpaper(Context context, int side) {
        WallpaperManager wm = WallpaperManager.getInstance(context);
        if (wm == null) return null;
        // 1. Prefer direct system wallpaper FD with subsampling (fast, low memory, always fresh).
        try (ParcelFileDescriptor pfd = wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)) {
            if (pfd != null) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor(), null, bounds);
                int sample = 1;
                int minDim = Math.min(bounds.outWidth, bounds.outHeight);
                while (minDim / (sample * 2) >= side) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap decoded = BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor(), null, opts);
                if (decoded != null) return decoded;
            }
        } catch (Throwable t) {
            Log.w(TAG, "getWallpaperFile failed, falling back to drawable", t);
        }
        // 2. Fallback: peekDrawable / getDrawable.
        try {
            Drawable d = wm.peekDrawable();
            if (d == null) d = wm.getDrawable();
            if (d instanceof BitmapDrawable) {
                Bitmap src = ((BitmapDrawable) d).getBitmap();
                if (src != null) {
                    return Bitmap.createScaledBitmap(src, side, side * src.getHeight() / src.getWidth(), true);
                }
            }
            if (d != null) {
                Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(out);
                d.setBounds(0, 0, side, side);
                d.draw(c);
                return out;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Drawable wallpaper fallback failed", t);
        }
        return null;
    }

    private static int[] parseHexList(String csv, int expected) {
        String[] items = csv.split(",");
        int[] out = new int[expected];
        for (int i = 0; i < expected && i < items.length; i++) {
            out[i] = (int) Long.parseLong(items[i].trim(), 16);
        }
        return out;
    }

    private static String extractJsonString(String json, String key) {
        String needle = "\"" + key + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + needle.length());
        if (colon < 0) return null;
        int q1 = json.indexOf('"', colon + 1);
        if (q1 < 0) return null;
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return null;
        return json.substring(q1 + 1, q2);
    }

    private static List<Palette> fallbackPalettes() {
        List<Palette> list = new ArrayList<>(11);
        int[] seeds = {
            0xFFD97736, 0xFFEA580C, 0xFF0EA5E9, 0xFFB48C72,
            0xFF2563EB, 0xFF7C3AED, 0xFF059669, 0xFFDB2777,
            0xFF0891B2, 0xFFCA8A04, 0xFF808080
        };
        String[] styles = {
            "TONAL_SPOT", "VIBRANT", "EXPRESSIVE", "RAINBOW",
            "TONAL_SPOT", "VIBRANT", "TONAL_SPOT", "EXPRESSIVE",
            "TONAL_SPOT", "FRUIT_SALAD", "MONOCHROMATIC"
        };
        for (int i = 0; i < 11; i++) {
            int s = seeds[i];
            String hex = String.format(Locale.ROOT, "%06X", s & 0xFFFFFF);
            boolean mono = i == 10;
            int[] sw = mono ? new int[]{0xFF2E2E2E, 0xFF9A9A9A, 0xFFDADADA, 0xFF444444}
                            : new int[]{s, 0xFFD0D0D0, 0xFFE6E6E6, s};
            int[] lt = {s, 0xFFE8E8E8, 0xFF1A1A1A, 0xFFEFEFEF, 0xFFE0E0E0, 0xFFF9F9F9, 0xFFF0F0F0, 0xFFC8C8C8,
                    0xFF474747, 0xFFE2E2E2};
            int[] dk = {s, 0xFF333333, 0xFFF0F0F0, 0xFF2B2B2B, 0xFF3C3C3C, 0xFF121212, 0xFF1E1E1E, 0xFF555555,
                    0xFFC6C6C6, 0xFF303030};
            list.add(new Palette(i, s, hex, styles[i], i == 0 ? "home_wallpaper" : "preset", sw, lt, dk));
        }
        list.add(list.get(0));
        return list;
    }
}
