package com.dada.clock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;

/** The lock screen's long digits in any height. The font has them from flat to very tall; each frame draws a shape between. */
final class TallDigits {
    private static final String FONT = "/system/fonts/HonorDigits_Long.ttf";
    static final int WEIGHT = 500;
    private static final int LIGHT = 300;       // Two samples tell where a weight between or beside them is.
    private static final int LIGHTEST = 100;
    private static final int HEAVIEST = 900;
    private static final int SAMPLE = 240;
    private static final int FLAT = 61;         // At 60, the font's end, some digits have one line less and cannot be mixed.
    private static final int TALL = 282;
    private static final float EM = 1000;

    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Character, Path[]> outlines = new HashMap<>();
    private final Map<Character, Path[]> lockOutlines = new HashMap<>();     // In the lock screen's weight.
    private int lockWeight = WEIGHT;
    private final Path flat = new Path();
    private final Path tall = new Path();
    private final Path shape = new Path();
    private final Matrix place = new Matrix();
    private final float top;
    private final float flatHeight;
    private final float tallHeight;
    private final float widest;

    TallDigits() {
        font.setTypeface(Typeface.createFromFile(FONT));
        font.setTextSize(EM);
        RectF flat = new RectF();
        RectF tall = new RectF();
        Path[] zero = outline('0');
        zero[0].computeBounds(flat, true);
        zero[1].computeBounds(tall, true);
        top = tall.top;
        flatHeight = flat.height();
        tallHeight = tall.height();
        widest = width("00:00");
    }

    /** Text width per unit of size. */
    private float width(String text) {
        return font.measureText(text) / EM;
    }

    /** How wide "00:00" is when this text is this wide. */
    float fullWidth(String text, float width) {
        return width / width(text) * widest;
    }

    float textWidth(String text, float fullWidth) {
        return width(text) * fullWidth / widest;
    }

    private String measured;

    /** share: how much of its frame this text fills on the lock screen, in 1/10000. It tells the weight that SystemUI draws with. */
    void setLockWeight(String text, int share) {
        String known = text + share;
        if (known.equals(measured)) return;
        measured = known;
        int weight = WEIGHT;
        if (share > 0) {
            float light = share(text, LIGHT);
            float normal = share(text, WEIGHT);
            weight = Math.round(LIGHT + (WEIGHT - LIGHT) * (share - light) / (normal - light));
            weight = Math.max(LIGHTEST, Math.min(HEAVIEST, weight));
        }
        lockWeight = weight;
        lockOutlines.clear();
    }

    private float share(String text, int weight) {
        lockWeight = weight;
        lockOutlines.clear();
        float height = SAMPLE * 1.03f;
        RectF ink = new RectF();
        Path path = path(text, 0, 0, SAMPLE, height, 1);
        path.computeBounds(ink, true);
        int columns = Math.round(ink.width());
        int rows = Math.round(ink.height());
        Bitmap picture = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.translate(-ink.left, -ink.top);
        canvas.drawPath(path, new Paint(Paint.ANTI_ALIAS_FLAG));
        int[] pixels = new int[columns * rows];
        picture.getPixels(pixels, 0, columns, 0, 0, columns, rows);
        long sum = 0;
        for (int pixel : pixels) sum += pixel >>> 24;
        return sum / 255f / pixels.length * 10000;
    }

    /** centerX, y, fullWidth and height for path() that put the text's ink exactly into this frame. */
    float[] fit(String text, RectF frame, float lock) {
        RectF ink = new RectF();
        path(text, 0, 0, frame.width(), frame.height(), lock).computeBounds(ink, true);
        float wide = frame.width() / ink.width();
        float high = frame.height() / ink.height();
        return new float[] {frame.centerX() - ink.centerX() * wide, frame.top - ink.top * high, frame.width() * wide, frame.height() * high};
    }

    /** The text's outline around centerX, below y. lock: 1 is the lock screen's weight, 0 the home screen's. */
    Path path(String text, float centerX, float y, float fullWidth, float height, float lock) {
        float size = fullWidth / widest / EM;
        float wanted = height / size;
        float natural = Math.max(flatHeight, Math.min(tallHeight, wanted));
        float mix = (natural - flatHeight) / (tallHeight - flatHeight);
        float x = centerX - textWidth(text, fullWidth) / 2;
        Path result = new Path();
        for (int i = 0; i < text.length(); i++) {
            Path[] ends = outline(text.charAt(i), lock);
            place.setTranslate(0, -top);
            place.postScale(size, size * wanted / natural);
            place.postTranslate(x, y);
            if (ends[1].interpolate(ends[0], mix, shape)) result.addPath(shape, place);     // The factor is the first path's share.
            x += width(text.substring(i, i + 1)) * EM * size;
        }
        return result;
    }

    private Path[] outline(char digit) {
        return outlines.computeIfAbsent(digit, key -> new Path[] {outline(key, WEIGHT, FLAT), outline(key, WEIGHT, TALL)});
    }

    private Path[] outline(char digit, float lock) {
        Path[] home = outline(digit);
        if (lock <= 0 || lockWeight == WEIGHT) return home;
        Path[] away = lockOutlines.computeIfAbsent(digit, key -> new Path[] {outline(key, lockWeight, FLAT), outline(key, lockWeight, TALL)});
        boolean mixed = away[0].interpolate(home[0], lock, flat) && away[1].interpolate(home[1], lock, tall);
        return mixed ? new Path[] {flat, tall} : home;
    }

    private Path outline(char digit, int weight, int height) {
        font.setFontVariationSettings("'wght' " + weight + ", 'HGHT' " + height);
        Path path = new Path();
        font.getTextPath(String.valueOf(digit), 0, 1, 0, 0, path);
        return path;
    }
}
