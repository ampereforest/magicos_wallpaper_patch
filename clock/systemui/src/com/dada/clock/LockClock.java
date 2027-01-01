package com.dada.clock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.AsyncTask;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** Tells the launcher where the lock screen's digits are. Runs once after the clock's text has changed. */
public final class LockClock implements Runnable {
    private static final int SETTLED_MS = 600;
    private static LockClock waiting;
    private static String written;
    /** More than one, because SystemUI makes the clock again after a change of the theme, the time format and so on. */
    private static final List<WeakReference<View>> clocks = new ArrayList<>();

    private final WeakReference<View> clock;

    private LockClock(View clock) {
        this.clock = new WeakReference<>(clock);
    }

    /** Called on the main thread by ClockViewLayout.refreshClockTime(). */
    public static void changed(View clock) {
        if (clocks.isEmpty()) KeepClock.listen(clock.getContext().getApplicationContext());
        clocks.removeIf(known -> known.get() == null || known.get() == clock);
        clocks.add(0, new WeakReference<>(clock));
        if (waiting != null || !clock.isShown()) return;
        waiting = new LockClock(clock);
        clock.postDelayed(waiting, SETTLED_MS);
    }

    /** The clock that is on the lock screen now, or null. */
    static View view() {
        for (WeakReference<View> known : clocks) {
            View clock = known.get();
            if (clock != null && clock.isShown()) return clock;
        }
        return null;
    }

    static boolean isTime(CharSequence text) {
        return text.toString().matches("\\d{1,2}(\\D{1,3}\\d{2})?");
    }

    @Override
    public void run() {
        waiting = null;
        View view = clock.get();
        if (view == null || !atRest(view)) return;
        Rect digits = new Rect();
        Digits.eachText(view, text -> {
            Rect ink = isTime(text.getText()) ? Ink.onScreen(text) : null;
            if (ink != null) digits.union(ink);
        });
        Context context = view.getContext();
        Point screen = new Point();
        context.getDisplay().getRealSize(screen);
        String value = digits.isEmpty() ? "" : digits.left + " " + digits.top + " " + digits.right + " " + digits.bottom + " " + screen.x + " " + screen.y + " " + Ink.share;
        if (value.equals(written)) return;
        written = value;
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> Settings.Global.putString(context.getContentResolver(), Digits.SETTING, value));
    }

    /** False while the clock moves, for example under the PIN pad. */
    private static boolean atRest(View view) {
        if (!view.isShown()) return false;
        for (Object part = view; part instanceof View; part = ((View) part).getParent()) {
            View current = (View) part;
            if (current.getAlpha() < 1 || current.getScaleX() != 1 || current.getScaleY() != 1) return false;
        }
        return true;
    }

    /** What the text really draws, from a picture of it: SystemUI draws the digits lighter and smaller than its paint says. */
    private static final class Ink {
        private static String known;            // Font, size and height that the picture was made for.
        private static final Rect inset = new Rect();
        private static String share = "0 0";    // How much of its frame the text fills, in 1/10000, and the text.

        /** The frame of the drawn digits on the screen. */
        static Rect onScreen(TextView text) {
            Rect ink = Digits.onScreen(text);
            if (ink == null) return null;
            String look = text.getFontVariationSettings() + " " + text.getTextSize() + " " + ink.height() + " " + text.getTextColors().getDefaultColor();
            if (!look.equals(known)) measure(text, ink, look);
            return new Rect(ink.left + inset.left, ink.top + inset.top, ink.right - inset.right, ink.bottom - inset.bottom);
        }

        private static void measure(TextView text, Rect ink, String look) {
            int width = text.getWidth();
            int height = text.getHeight();
            if (width <= 0 || height <= 0) return;
            Bitmap picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(picture);
            canvas.translate(-text.getScrollX(), -text.getScrollY());
            text.draw(canvas);
            int[] pixels = new int[width * height];
            picture.getPixels(pixels, 0, width, 0, 0, width, height);
            picture.recycle();
            Rect drawn = new Rect(width, height, 0, 0);
            int full = 0;       // The text's color may be translucent.
            for (int pixel : pixels) full = Math.max(full, pixel >>> 24);
            long sum = 0;
            for (int y = 0, i = 0; y < height; y++) for (int x = 0; x < width; x++, i++) {
                int alpha = pixels[i] >>> 24;
                sum += alpha;
                if (alpha > full / 2) drawn.union(x, y, x + 1, y + 1);
            }
            if (drawn.isEmpty()) return;
            int[] place = new int[2];
            text.getLocationOnScreen(place);
            drawn.offset(place[0], place[1]);
            inset.set(drawn.left - ink.left, drawn.top - ink.top, ink.right - drawn.right, ink.bottom - drawn.bottom);
            share = Math.round(10000f * sum / full / drawn.width() / drawn.height()) + " " + text.getText().toString().replaceAll("[^\\d:]", "");
            known = look;
        }
    }
}
