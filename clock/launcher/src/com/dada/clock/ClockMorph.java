package com.dada.clock;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.appwidget.AppWidgetHostView;
import android.content.ContentResolver;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.AsyncTask;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hihonor.android.launcher.Launcher;
import com.hihonor.android.launcher.Workspace;

import java.util.List;

/**
 * Unlocking lets the lock screen's clock become the clock widget: the widget's digits start solid exactly where the lock
 * screen's digits are and change their place, size and shape. Without such a widget on the page the stock animation is unchanged.
 */
public final class ClockMorph {
    private static final int DURATION_MS = 400;
    private static final float OTHERS_START = 0.45f;    // Date and weather follow.
    /** For SystemUI: "1" while the page has a clock that can take over the lock screen's digits. */
    private static final String HOME = "dada_home_clock";
    private static String written;
    private static final int STOCK_WAIT_MS = 50;

    private ClockMorph() {}

    /** Called by CircularUnlockAnimationManager.playAnimation(); takes the widget out of the stock animation's list. */
    public static void prepare(List<View> views, AnimatorSet unlock) {
        try {
            for (View view : views) {
                Rect from = clockFrom(view);
                if (from == null) continue;
                TallClock clock = TallClock.forUnlock((AppWidgetHostView) view);
                if (!clock.ready()) return;
                Animator morph = clock.fromLockScreen(from, lockClock(view), unlock, DURATION_MS, OTHERS_START);
                views.remove(view);
                unlock.play(morph);
                return;
            }
        } catch (RuntimeException error) {
            Log.w("ClockMorph", "stock animation", error);
        }
    }

    /** The stock wait before the unlock animation is made. With a clock the lock screen's window stays anyway: that time is for the handover. */
    public static long waitTime() {
        return "1".equals(written) && !Handover.isFaded() ? 0 : STOCK_WAIT_MS;
    }

    /** Called by CircularUnlockAnimationManager.onPause(): the page that the next unlock comes back to. */
    public static void leaving(Launcher launcher, boolean enabled) {
        Handover.listen(launcher.getContentResolver());
        String value = enabled && hasClock(launcher) ? "1" : "0";
        if (value.equals(written)) return;
        written = value;
        ContentResolver resolver = launcher.getContentResolver();
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> Settings.Global.putString(resolver, HOME, value));
    }

    private static boolean hasClock(Launcher launcher) {
        try {
            Workspace workspace = launcher.getWorkspace();
            ViewGroup page = workspace.getScreenByIndex(workspace.getCurrentScreen()).getShortcutsAndWidgets();
            for (int i = 0; i < page.getChildCount(); i++) if (clockFrom(page.getChildAt(i)) != null) return true;
        } catch (RuntimeException error) {
            Log.w("ClockMorph", "no page", error);
        }
        return false;
    }

    /** The lock screen's digits, if this view is a clock that they can turn into. */
    private static Rect clockFrom(View view) {
        if (!(view instanceof AppWidgetHostView) || TallClock.timeOf(view) == null) return null;
        Rect digits = lockDigits(view);
        return digits == null || !inOneRow(digits) ? null : digits;
    }

    private static String[] lockClock(View widget) {
        String setting = Settings.Global.getString(widget.getContext().getContentResolver(), Digits.SETTING);
        return setting == null ? new String[0] : setting.split(" ");
    }

    /** Where SystemUI drew them, if that was on this screen. */
    private static Rect lockDigits(View widget) {
        String[] numbers = lockClock(widget);
        if (numbers.length < 6) return null;
        int[] value = new int[6];
        for (int i = 0; i < 6; i++) value[i] = Integer.parseInt(numbers[i]);
        Point screen = new Point();
        widget.getDisplay().getRealSize(screen);
        Rect digits = new Rect(value[0], value[1], value[2], value[3]);
        boolean fits = screen.x == value[4] && screen.y == value[5] && new Rect(0, 0, screen.x, screen.y).contains(digits);
        return digits.isEmpty() || !fits ? null : digits;
    }

    /** The font's tallest shape in one row is a little less wide than high. Digits in two rows cannot turn into one. */
    private static boolean inOneRow(Rect digits) {
        return digits.width() > 0.65f * digits.height();
    }
}
