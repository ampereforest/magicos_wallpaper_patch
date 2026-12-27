package com.dada.clock;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.appwidget.AppWidgetHostView;
import android.graphics.Point;
import android.graphics.Rect;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Unlocking lets the lock screen's clock become the clock widget: the widget starts with its digits exactly where the lock
 * screen's digits were and glides to its place. Without such a widget on the page the stock animation is unchanged.
 */
public final class ClockMorph extends AnimatorListenerAdapter implements ValueAnimator.AnimatorUpdateListener {
    private static final int DURATION_MS = 480;
    private static final float APPEARED = 0.2f;         // The lock screen's own clock fades out in this part.
    private static final float OTHERS_START = 0.45f;    // Date and weather follow.
    private static final int NEVER_STARTED_MS = 3000;
    private static final TimeInterpolator GLIDE = new PathInterpolator(0.3f, 0f, 0.1f, 1f);

    private final View widget;
    private final List<View> others = new ArrayList<>();
    private final float scale;
    private final float shiftX;
    private final float shiftY;
    private final int layerType;
    private boolean started;

    private ClockMorph(View widget, TextView time, Rect from, Rect to) {
        this.widget = widget;
        int[] place = new int[2];
        widget.getLocationOnScreen(place);
        scale = (float) from.height() / to.height();
        shiftX = from.exactCenterX() - place[0] - scale * (to.exactCenterX() - place[0]);
        shiftY = from.exactCenterY() - place[1] - scale * (to.exactCenterY() - place[1]);
        layerType = widget.getLayerType();
        for (View inner = time; inner != widget; inner = (View) inner.getParent()) {
            ViewGroup parent = (ViewGroup) inner.getParent();
            for (int i = 0; i < parent.getChildCount(); i++) if (parent.getChildAt(i) != inner) others.add(parent.getChildAt(i));
        }
    }

    /** Called by CircularUnlockAnimationManager.playAnimation(); takes the widget out of the stock animation's list. */
    public static void prepare(List<View> views, AnimatorSet unlock) {
        try {
            for (View view : views) {
                if (!(view instanceof AppWidgetHostView)) continue;
                ClockMorph morph = create(view);
                if (morph == null) continue;
                views.remove(view);
                unlock.play(morph.start());
                return;
            }
        } catch (RuntimeException error) {
            Log.w("ClockMorph", "stock animation", error);
        }
    }

    private static ClockMorph create(View widget) {
        TextView[] time = new TextView[1];
        Digits.eachText(widget, text -> {
            boolean clock = text.getText().toString().trim().matches("\\d{1,2}\\D{1,3}\\d{2}");
            if (clock && (time[0] == null || text.getTextSize() > time[0].getTextSize())) time[0] = text;
        });
        if (time[0] == null) return null;
        String setting = Settings.Global.getString(widget.getContext().getContentResolver(), Digits.SETTING);
        String[] numbers = setting == null ? new String[0] : setting.split(" ");
        Rect to = Digits.onScreen(time[0]);
        if (numbers.length != 6 || to == null) return null;
        int[] value = new int[6];
        for (int i = 0; i < 6; i++) value[i] = Integer.parseInt(numbers[i]);
        Point screen = new Point();
        widget.getDisplay().getRealSize(screen);
        Rect from = new Rect(value[0], value[1], value[2], value[3]);
        if (from.isEmpty() || screen.x != value[4] || screen.y != value[5]
                || !new Rect(0, 0, screen.x, screen.y).contains(from) || !similar(from, to)) return null;
        return new ClockMorph(widget, time[0], from, to);
    }

    /** A lock clock with its digits in two rows cannot turn into a widget with one. */
    private static boolean similar(Rect from, Rect to) {
        float shape = (float) from.width() / from.height() * to.height() / to.width();
        float size = (float) from.height() / to.height();
        return shape > 0.6f && shape < 1.6f && size > 0.4f && size < 3f;
    }

    private Animator start() {
        widget.setPivotX(0);
        widget.setPivotY(0);
        widget.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        show(0);
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(DURATION_MS);
        animator.setInterpolator(null);     // Linear: position and transparency have their own curves.
        animator.addUpdateListener(this);
        animator.addListener(this);
        widget.postDelayed(() -> {
            if (!started) restore();
        }, NEVER_STARTED_MS);
        return animator;
    }

    @Override
    public void onAnimationUpdate(ValueAnimator animator) {
        show(animator.getAnimatedFraction());
    }

    @Override
    public void onAnimationStart(Animator animator) {
        started = true;
    }

    @Override
    public void onAnimationEnd(Animator animator) {
        restore();
    }

    private void show(float time) {
        float left = 1 - GLIDE.getInterpolation(time);
        widget.setTranslationX(shiftX * left);
        widget.setTranslationY(shiftY * left);
        widget.setScaleX(1 + (scale - 1) * left);
        widget.setScaleY(1 + (scale - 1) * left);
        widget.setAlpha(Math.min(1, time / APPEARED));
        float follow = Math.max(0, Math.min(1, (time - OTHERS_START) / (1 - OTHERS_START)));
        for (View other : others) other.setAlpha(follow);
    }

    private void restore() {
        widget.setTranslationX(0);
        widget.setTranslationY(0);
        widget.setScaleX(1);
        widget.setScaleY(1);
        widget.setAlpha(1);
        widget.resetPivot();
        widget.setLayerType(layerType, null);
        for (View other : others) other.setAlpha(1);
    }
}
