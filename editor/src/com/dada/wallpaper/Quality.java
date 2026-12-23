package com.dada.wallpaper;

import android.graphics.Bitmap;
import java.io.OutputStream;

/** The editor stores wallpapers as JPEG 90, which breaks dark gradients into 8x8 blocks. At 98 they stay smooth. */
public final class Quality {
    private static final int EDITOR = 90;
    private static final int SMOOTH = 98;

    private Quality() {
    }

    public static boolean compress(Bitmap picture, Bitmap.CompressFormat format, int quality, OutputStream out) {
        boolean stored = format == Bitmap.CompressFormat.JPEG && quality == EDITOR;
        return picture.compress(format, stored ? SMOOTH : quality, out);
    }
}
