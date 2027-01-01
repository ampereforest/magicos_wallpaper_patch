package com.dada.clock;

import android.app.KeyguardManager;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import com.android.systemui.utils.SystemUiUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Unlocking to a home page with a clock: the lock screen's digits stay solid while everything around them fades with the
 * finger, and the lock screen's window stays until the launcher has drawn the same digits at the same place.
 */
public final class KeepClock {
    /** The launcher: "1" while the page it left has a clock that can take over. */
    private static final String HOME = "dada_home_clock";
    /** The launcher's first picture with the digits is on the screen / this window is gone. Only notifications, no values. */
    private static final Uri READY = Settings.Global.getUriFor("dada_clock_ready");
    private static final Uri GONE = Settings.Global.getUriFor("dada_clock_gone");
    /** With a PIN the swipe fades the digits away as well: then the launcher lets them come back softly. */
    private static final Uri FADED = Settings.Global.getUriFor("dada_clock_faded");
    private static final Uri SOLID = Settings.Global.getUriFor("dada_clock_solid");
    private static final int LIMIT_MS = 450;
    private static final float JUMP = 0.5f;
    private static final int LEAVE_MS = 700;
    private static final int GOING_MS = 1500;
    private static final float MIN_SOLID_ALPHA = 0.05f;
    private static KeepClock kept;
    private static boolean decided;     // For this movement of the finger.
    private static boolean passing;
    private static boolean faded;       // What the launcher was told last.
    private static boolean covered;     // The lock screen's window is over the launcher.
    private static boolean asked;       // The launcher waits until it is not.

    private final ViewGroup area;
    private final List<View> others = new ArrayList<>();
    private final List<Float> alphas = new ArrayList<>();
    /** The digits and all that holds them: SystemUI hides some of it as soon as the phone counts as unlocked. */
    private final List<View> holders = new ArrayList<>();
    private final List<Float> solid = new ArrayList<>();
    private final Map<View, Integer> hidden = new HashMap<>();
    private final Map<View, Float> dimmed = new HashMap<>();
    private final ViewTreeObserver.OnPreDrawListener drawing = this::holdDigits;
    private final Runnable limit = this::release;
    private final Runnable left = this::forget;
    private float moved;
    private boolean leaving;
    private View window;                // Not null while it waits for the launcher.

    private KeepClock(ViewGroup area) {
        this.area = area;
    }

    /** HwKeyguardBottomArea.setAnimaAlpha(): 0 is the lock screen at rest, 1 is unlocked. True when this class has done it. */
    public static boolean alpha(ViewGroup area, float moved) {
        if (moved <= 0) {
            if (kept == null || kept.moved < JUMP) {
                if (kept != null) kept.end();
                decided = false;
                if (faded && locked(area)) tell(area, false);
                return false;
            }
            kept.leave();       // Not the finger: SystemUI tidies up behind the unlocked phone.
            return true;
        }
        if (!decided) {
            if (kept == null) kept = create(area);
            if (kept != null) {
                decided = true;
                if (faded) tell(area, false);
            } else if (faded != locked(area)) {
                tell(area, !faded);
            }
        }
        if (kept == null) return false;
        kept.moved = moved;
        kept.fade(Math.max(0, 1 - moved));
        return true;
    }

    /** HwKeyguardBottomArea.setAnimaScale(). */
    public static boolean scale(ViewGroup area, float scale) {
        return kept != null && scale != 1;
    }

    /** NotificationShadeWindowView.setVisibility(): true when the window has to stay for a moment. */
    public static boolean visibility(View window, int visibility) {
        if (passing) return false;
        if (visibility != View.VISIBLE) going();
        covered = visibility == View.VISIBLE || kept != null;
        if (kept == null) {
            if (!covered && asked) answer(window.getContext());
            return false;
        }
        if (visibility == View.VISIBLE) {
            if (kept.window != null) kept.end();
            return false;
        }
        if (kept.window == null) kept.hold(window);
        return true;
    }

    private static boolean locked(View view) {
        return view.getContext().getSystemService(KeyguardManager.class).isDeviceLocked();
    }

    private static void tell(View view, boolean gone) {
        faded = gone;
        view.getContext().getContentResolver().notifyChange(gone ? FADED : SOLID, null);
    }

    /** The phone counts as unlocked without a movement of the finger, for example by fingerprint or fast flick. */
    public static void going() {
        View clock = LockClock.view();
        boolean isSolid = solid(clock);
        if (kept == null && isSolid) kept = create(area(clock));
        if (Log.isLoggable("KeepClock", Log.DEBUG)) Log.d("KeepClock", "going, kept " + (kept != null) + ", solid " + isSolid);
        if (kept != null && kept.window == null) {
            kept.area.removeCallbacks(kept.left);
            kept.area.postDelayed(kept.left, GOING_MS);
        }
    }

    private static boolean solid(View clock) {
        if (clock == null || !clock.isShown()) return false;
        for (ViewParent view = clock.getParent(); view instanceof View; view = view.getParent()) {
            if (((View) view).getAlpha() <= MIN_SOLID_ALPHA) return false;
        }
        return clock.getAlpha() > MIN_SOLID_ALPHA;
    }

    /** HwKeyguardBottomArea, the lock screen's whole lower layer. */
    private static ViewGroup area(View clock) {
        if (clock == null) return null;
        for (ViewParent view = clock.getParent(); view instanceof ViewGroup; view = view.getParent()) {
            if (view.getClass().getName().endsWith(".HwKeyguardBottomArea")) return (ViewGroup) view;
        }
        return null;
    }

    private static KeepClock create(ViewGroup area) {
        if (area == null) {
            dbg("create: area=null");
            return null;
        }
        View clock = LockClock.view();
        Context context = area.getContext();
        String home = Settings.Global.getString(context.getContentResolver(), HOME);
        if (clock == null || !clock.isShown() || !"1".equals(home)) {
            dbg("create: clock=" + (clock != null) + " shown=" + (clock != null && clock.isShown()) + " home=" + home);
            return null;
        }
        boolean locked = context.getSystemService(KeyguardManager.class).isDeviceLocked();
        boolean top = SystemUiUtil.isLauncherTop(context);
        if (locked || !top) {
            dbg("create: locked=" + locked + " launcherTop=" + top);
            return null;
        }
        KeepClock keep = new KeepClock(area);
        if (!keep.collect(clock)) {
            dbg("create: collect=false");
            return null;
        }
        area.getViewTreeObserver().addOnPreDrawListener(keep.drawing);
        dbg("create: OK holders=" + keep.holders.size() + " others=" + keep.others.size());
        return keep;
    }

    private static void dbg(String msg) {
        if (Log.isLoggable("KeepClock", Log.DEBUG)) Log.d("KeepClock", msg);
    }

    /** Everything beside the digits, up to the lock screen's whole lower layer. */
    private boolean collect(View clock) {
        Set<View> path = new HashSet<>();
        Digits.eachText(clock, text -> {
            if (!LockClock.isTime(text.getText())) return;
            for (ViewParent view = text.getParent(); view instanceof View; view = view.getParent()) {
                path.add((View) view);
                if (view == area) break;
            }
            path.add(text);
        });
        if (!path.contains(area)) return false;
        for (View view : path) {
            if (!(view instanceof ViewGroup)) continue;
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                // A wallpaper's subject in front of the clock stays as well.
                if (path.contains(child) || child.getClass().getName().contains("MagazineSwitchViewPagerForeground")) continue;
                others.add(child);
                alphas.add(child.getAlpha());
            }
        }
        for (ViewParent view = area.getParent(); view instanceof View && view.getParent() instanceof View; view = view.getParent()) path.add((View) view);
        for (View view : path) {
            holders.add(view);
            solid.add(1f);
        }
        return true;
    }

    /** With each picture that is drawn anyway: what was hidden or faded since the last one is kept for end(). */
    private boolean holdDigits() {
        for (int i = 0; i < holders.size(); i++) {
            View view = holders.get(i);
            if (view.getVisibility() != View.VISIBLE) {
                hidden.put(view, view.getVisibility());
                view.setTransitionVisibility(View.VISIBLE);     // Without a new layout.
            }
            if (view.getAlpha() != solid.get(i)) {
                dimmed.put(view, view.getAlpha());
                view.setAlpha(solid.get(i));
            }
        }
        return true;
    }

    private void fade(float part) {
        for (int i = 0; i < others.size(); i++) others.get(i).setAlpha(alphas.get(i) * part);
    }

    /** Until the window is asked to go, which comes next. */
    private void leave() {
        if (leaving) return;
        leaving = true;
        area.postDelayed(left, LEAVE_MS);
    }

    private void forget() {
        if (kept == this && window == null) end();
    }

    private void hold(View window) {
        this.window = window;
        fade(0);
        if (asked) window.post(limit);
        else window.postDelayed(limit, LIMIT_MS);
    }

    /** Called once, with the first clock. */
    static void listen(Context context) {
        context.getContentResolver().registerContentObserver(READY, false, new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean self) {
                asked = true;
                if (kept != null && kept.window == null && !context.getSystemService(KeyguardManager.class).isKeyguardLocked()) kept.window = kept.area.getRootView();
                if (kept != null && kept.window != null) kept.release();
                else if (!covered) answer(context);
            }
        });
    }

    /** The window goes with the next frame. */
    private static void answer(Context context) {
        asked = false;
        Handler main = new Handler(Looper.getMainLooper());
        Choreographer.getInstance().postFrameCallback(time -> main.post(() -> context.getContentResolver().notifyChange(GONE, null)));
    }

    private void release() {
        View hidden = window;
        if (hidden == null || kept != this) return;
        end();
        passing = true;
        hidden.setVisibility(View.INVISIBLE);
        passing = false;
        covered = false;
        if (asked) answer(hidden.getContext());
    }

    private void end() {
        if (window != null) {
            window.removeCallbacks(limit);
            window = null;
        }
        area.removeCallbacks(left);
        area.getViewTreeObserver().removeOnPreDrawListener(drawing);
        fade(1);
        hidden.forEach(View::setTransitionVisibility);
        dimmed.forEach(View::setAlpha);
        kept = null;
        decided = false;
    }
}
