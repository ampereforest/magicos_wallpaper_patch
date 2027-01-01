package com.dada.clock;

import android.content.Context;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.AsyncTask;
import android.provider.Settings;
import android.view.View;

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
            Rect ink = isTime(text.getText()) ? Digits.onScreen(text) : null;
            if (ink != null) digits.union(ink);
        });
        Context context = view.getContext();
        Point screen = new Point();
        context.getDisplay().getRealSize(screen);
        String value = digits.isEmpty() ? "" : digits.left + " " + digits.top + " " + digits.right + " " + digits.bottom + " " + screen.x + " " + screen.y;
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
}
