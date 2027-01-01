package com.dada.clock;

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
    private static final int WEIGHT = 500;
    private static final int FLAT = 61;         // At 60, the font's end, some digits have one line less and cannot be mixed.
    private static final int TALL = 282;
    private static final float EM = 1000;

    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Character, Path[]> outlines = new HashMap<>();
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

    /** The text's outline around centerX, below y. */
    Path path(String text, float centerX, float y, float fullWidth, float height) {
        float size = fullWidth / widest / EM;
        float wanted = height / size;
        float natural = Math.max(flatHeight, Math.min(tallHeight, wanted));
        float mix = (natural - flatHeight) / (tallHeight - flatHeight);
        float x = centerX - textWidth(text, fullWidth) / 2;
        Path result = new Path();
        for (int i = 0; i < text.length(); i++) {
            Path[] ends = outline(text.charAt(i));
            place.setTranslate(0, -top);
            place.postScale(size, size * wanted / natural);
            place.postTranslate(x, y);
            if (ends[1].interpolate(ends[0], mix, shape)) result.addPath(shape, place);     // The factor is the first path's share.
            x += width(text.substring(i, i + 1)) * EM * size;
        }
        return result;
    }

    private Path[] outline(char digit) {
        return outlines.computeIfAbsent(digit, key -> new Path[] {outline(key, FLAT), outline(key, TALL)});
    }

    private Path outline(char digit, int height) {
        font.setFontVariationSettings("'wght' " + WEIGHT + ", 'HGHT' " + height);
        Path path = new Path();
        font.getTextPath(String.valueOf(digit), 0, 1, 0, 0, path);
        return path;
    }
}
