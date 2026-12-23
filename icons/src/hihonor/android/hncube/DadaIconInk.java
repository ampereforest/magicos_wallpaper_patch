package hihonor.android.hncube;

import java.util.Arrays;

/**
 * Redraws an arbitrary icon with the two mark colours of the palette on the palette's plate.
 *
 * What counts is how much a pixel differs from the icon's own background, not how bright it is, so logos whose colours
 * are equally bright stay legible. The difference is always stretched to the full range: no icon can come out blank.
 */
final class DadaIconInk {
    private static final int OPAQUE = 128;
    private static final float TILE_FILL = 0.70f;     // A shape that fills this much of its box is a tile with a logo on it.
    private static final float FLAT = 6f;             // Below this difference there is nothing to draw.
    private static final float QUIET = 0.14f;         // Gradients and shadows of the background.
    private static final float FULL = 0.55f;          // From here on a pixel has the full mark colour.

    private final int size;
    private final int plate;
    private final int strong;
    private final int soft;

    DadaIconInk(int size, int plate, int strong, int soft) {
        this.size = size;
        this.plate = plate;
        this.strong = strong;
        this.soft = soft;
    }

    /** True if the shape is a filled tile (circle, squircle, square), false for a free-standing logo. */
    static boolean isTile(int[] pixels, int size) {
        int left = size, top = size, right = -1, bottom = -1, count = 0;
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 < OPAQUE) continue;
            int x = i % size, y = i / size;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
            count++;
        }
        if (count == 0) return false;
        int width = right - left + 1, height = bottom - top + 1;
        boolean square = Math.min(width, height) * 10 >= Math.max(width, height) * 9;
        return square && count >= TILE_FILL * width * height;
    }

    /** Returns the coloured pixels, or null if the icon has nothing to show. */
    int[] draw(int[] pixels, boolean tile) {
        int ground = tile ? edgeColour(pixels) : medianColour(pixels);
        float range = range(pixels, ground);
        if (tile && range < FLAT) return null;
        int ink = tile ? inkColour(pixels, ground, range) : ground;
        int[] result = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            float alpha = (pixels[i] >>> 24) / 255f;
            float away = range < FLAT ? 0 : distance(pixels[i], ground) / range;
            float cover = tile ? ramp(away) * alpha : alpha * (1 - 0.8f * ramp(away));
            float tone = tile ? Math.min(1, distance(pixels[i], ink) / range) : 0;
            result[i] = mix(plate, mix(strong, soft, tone), cover);
        }
        return result;
    }

    private static float ramp(float away) {
        float t = Math.max(0, Math.min(1, (away - QUIET) / (FULL - QUIET)));
        return t * t * (3 - 2 * t);
    }

    /** The usual colour close to the edge of the shape, which is the icon's background. */
    private int edgeColour(int[] pixels) {
        int[] ring = new int[pixels.length];
        int inset = Math.max(2, size / 16);
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            int x = i % size, y = i / size;
            if (solid(pixels, x, y) && !(solid(pixels, x - inset, y) && solid(pixels, x + inset, y)
                    && solid(pixels, x, y - inset) && solid(pixels, x, y + inset))) {
                ring[count++] = pixels[i];
            }
        }
        return median(ring, count);
    }

    private boolean solid(int[] pixels, int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size && pixels[y * size + x] >>> 24 >= 250;
    }

    private static int medianColour(int[] pixels) {
        int[] solid = new int[pixels.length];
        int count = 0;
        for (int pixel : pixels) if (pixel >>> 24 >= OPAQUE) solid[count++] = pixel;
        return median(solid, count);
    }

    private static int inkColour(int[] pixels, int ground, float range) {
        int[] ink = new int[pixels.length];
        int count = 0;
        for (int pixel : pixels) {
            if (pixel >>> 24 >= OPAQUE && distance(pixel, ground) > FULL * range) ink[count++] = pixel;
        }
        return median(ink, count);
    }

    /** Median of each channel. */
    private static int median(int[] colours, int count) {
        if (count == 0) return 0xFFFFFFFF;
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int[] channel = new int[count];
            for (int i = 0; i < count; i++) channel[i] = colours[i] >> shift & 0xFF;
            Arrays.sort(channel);
            result = result << 8 | channel[count / 2];
        }
        return result;
    }

    /** The difference that the clearest 3 % of the shape reach, so a few odd pixels do not decide. */
    private static float range(int[] pixels, int ground) {
        float[] all = new float[pixels.length];
        int count = 0;
        for (int pixel : pixels) if (pixel >>> 24 >= OPAQUE) all[count++] = distance(pixel, ground);
        if (count == 0) return 0;
        Arrays.sort(all, 0, count);
        return all[Math.min(count - 1, (int) (count * 0.97f))];
    }

    private static float distance(int a, int b) {
        float r = (a >> 16 & 0xFF) - (b >> 16 & 0xFF), g = (a >> 8 & 0xFF) - (b >> 8 & 0xFF), l = (a & 0xFF) - (b & 0xFF);
        float s = saturation(a) - saturation(b);   // Red on grey of the same brightness is still easy to read.
        return (float) Math.sqrt(0.30f * r * r + 0.45f * g * g + 0.25f * l * l + 0.8f * s * s);
    }

    private static int saturation(int colour) {
        int r = colour >> 16 & 0xFF, g = colour >> 8 & 0xFF, b = colour & 0xFF;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    private static int mix(int from, int to, float share) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF, b = to >> shift & 0xFF;
            result = result << 8 | Math.round(a + (b - a) * share);
        }
        return result;
    }
}
