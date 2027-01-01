package com.dada.clock;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHostView;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.dada.home.EvenRows;
import com.hihonor.android.launcher.cardstyle.blur.WindowBlurUtil;

import java.util.function.Consumer;

/**
 * The clock widget's sizes 2 to 4, and size 1 with transparent digits. Lies over the widget's own content, shows its texts
 * and passes taps on to it. Transparent digits are drawn by GlassDigits, which is always there while the user wants them.
 */
@SuppressLint("ViewConstructor")
public final class TallClock extends ViewGroup implements TextWatcher {
    static final int STOCK = 1;
    /** Width of "00:00" and height of the digits, as parts of the widget's width, by size. */
    private static final float[][] SHAPES = {null, null, {0.54f, 0.21f}, {0.64f, 0.40f}, {0.80f, 0.72f}};
    private static final int MORPH_MS = 520;
    private static final float CROSSFADE = 0.3f;
    private static final float LINE_START = 0.5f;
    private static final float FADE_IN = 0.4f;     // After a PIN, when the lock screen's digits are gone already.
    private static final float OWN_START = 0.15f;   // The widget's own font comes while the digits still move.
    private static final float OWN_END = 0.55f;
    private static final int GLASS_MS = 260;
    private static final float GLASS_COPY = 0.45f;
    private static final int NEVER_STARTED_MS = 3000;
    private static final int TEXT_RETRY_MS = 30;
    private static final int TEXT_TRIES = 100;
    private static final int WIDEST_DP = 400;
    private static final int LINE_SP = 15;
    private static final int LINE_GAP_DP = 12;
    private static final int BELOW_DP = 4;     // More than between two rows of icons: the digits are heavy.
    private static final int ICON_DP = 18;
    private static final int SPACE_DP = 4;
    private static final int EDGE_ROOM = 8;     // The edge light and the lens reach a little over the digits.
    private static final TimeInterpolator GLIDE = new PathInterpolator(0.3f, 0f, 0.1f, 1f);
    /** From the lock screen: moves with the icons from the first frame on and does not creep at the end. */
    private static final TimeInterpolator UNLOCK = new PathInterpolator(0.22f, 0.3f, 0.4f, 1f);
    private static TallDigits digits;

    /** Where the digits are. */
    private static final class Shape {
        float centerX;
        float top;
        float width;
        float height;

        Shape(float centerX, float top, float width, float height) {
            this.centerX = centerX;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        Shape to(Shape end, float part) {
            return new Shape(mix(centerX, end.centerX, part), mix(top, end.top, part), mix(width, end.width, part), mix(height, end.height, part));
        }
    }

    private final AppWidgetHostView host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector taps;
    private View content;
    private TextView time;
    private TextView date;
    private int size;
    private Shape shown;
    private Shape target;
    private float presence = 1;     // 0: only the widget's own content is visible, 1: only this view.
    private float digitsAlpha = 1;
    private float lineAlpha = 1;
    private float ownPart;          // Size 1, 1: the digits have the widget's own font already.
    private float lockPart;         // 1: the digits are as light as on the lock screen, 0: as here.
    private ValueAnimator animator;
    private GlassDigits glassDigits;        // Not null while the user wants transparent digits.
    private float glass;                    // 0: solid digits, 1: only glass.
    private ValueAnimator glassAnimator;
    private boolean started;
    private boolean pageClips;
    private int tries;
    private final OnLayoutChangeListener moved = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
        if (size == STOCK) post(this::place);
    };

    TallClock(AppWidgetHostView host) {
        super(host.getContext());
        this.host = host;
        if (digits == null) digits = new TallDigits();
        taps = new GestureDetector(getContext(), new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                click(tapped(event));
                return true;
            }
        });
        setWillNotDraw(false);
        setClipChildren(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    static TallClock of(View host) {
        for (int i = 0; host instanceof AppWidgetHostView && i < ((ViewGroup) host).getChildCount(); i++) {
            View child = ((ViewGroup) host).getChildAt(i);
            if (child instanceof TallClock) return (TallClock) child;
        }
        return null;
    }

    /** The time in the widget's own content, or null when it shows something else. */
    static TextView timeOf(View host) {
        TextView[] time = new TextView[1];
        for (int i = 0; i < ((ViewGroup) host).getChildCount(); i++) Digits.eachText(((ViewGroup) host).getChildAt(i), text -> {
            boolean clock = text.getText().toString().trim().matches("\\d{1,2}\\D{1,3}\\d{2}");
            if (clock && (time[0] == null || text.getTextSize() > time[0].getTextSize())) time[0] = text;
        });
        return time[0];
    }

    /** Show the widget in this size at once. */
    static void put(AppWidgetHostView host, int size, boolean transparent) {
        TallClock clock = of(host);
        if (size == STOCK && !transparent) {
            if (clock != null) clock.leave();
            return;
        }
        if (clock == null) {
            clock = new TallClock(host);
            if (transparent) clock.setGlass(true);
            clock.glass = transparent ? 1 : 0;
            host.addView(clock, -1, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        clock.size = size;
        clock.follow();
        clock.settle();
    }

    /** Let the digits turn into glass, or back. */
    static void makeTransparent(AppWidgetHostView host, boolean transparent) {
        TallClock clock = of(host);
        if (clock == null) {
            put(host, STOCK, transparent);
            clock = of(host);
            if (clock == null) return;
            clock.fill();
            clock.glass = 0;
        }
        clock.turn(transparent);
    }

    private void turn(boolean on) {
        if (on) setGlass(true);
        if (glassAnimator != null) glassAnimator.cancel();
        ValueAnimator turn = ValueAnimator.ofFloat(glass, on ? 1 : 0).setDuration(GLASS_MS);
        turn.addUpdateListener(animation -> {
            glass = (float) animation.getAnimatedValue();
            showDigits();
        });
        turn.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (glassAnimator != turn) return;
                glassAnimator = null;
                if (on) return;
                setGlass(false);
                if (size == STOCK && animator == null) leave();
                else if (animator == null) settle();
            }
        });
        glassAnimator = turn;
        setLayerType(LAYER_TYPE_NONE, null);
        turn.start();
    }

    private void setGlass(boolean on) {
        if (on == (glassDigits != null)) return;
        if (on) {
            glassDigits = new GlassDigits(this);
            addView(glassDigits);
            placeGlass(shown, shown);
        } else {
            removeView(glassDigits);
            glassDigits = null;
        }
    }

    /**
     * Where the glass digits can be on the way from one place to the other. The material's edge, lens and light are as large as
     * these bounds make them, so the bounds only grow: smaller ones at the end of a movement would light the digits anew.
     */
    private void placeGlass(Shape start, Shape end) {
        if (glassDigits == null || start == null || end == null) return;
        Rect place = bounds(start);
        place.union(bounds(end));
        place.union(glassDigits.getLeft(), glassDigits.getTop(), glassDigits.getRight(), glassDigits.getBottom());
        glassDigits.place(place);
    }

    /** The same from the lock screen. What the digits needed before does not count any more. */
    private void placeGlassAnew(Shape start, Shape end) {
        if (glassDigits == null || start == null || end == null) return;
        Rect place = bounds(start);
        place.union(bounds(end));
        glassDigits.place(place);
    }

    private Rect bounds(Shape shape) {
        int half = Math.round(shape.width / 2) + EDGE_ROOM;
        int middle = Math.round(shape.centerX);
        int top = Math.round(shape.top);
        return new Rect(middle - half, top - EDGE_ROOM, middle + half, top + Math.round(shape.height) + EDGE_ROOM);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {}

    /** Transparent icons are on in the launcher, so it gives the digits a material. */
    private boolean isGlass() {
        return glassDigits != null && isAttachedToWindow() && WindowBlurUtil.isGlobalBlurEnable();
    }

    void materialChanged() {
        post(this::showDigits);
    }

    int ink() {
        return time == null ? Color.WHITE : time.getCurrentTextColor();
    }

    void drawGlass(Canvas canvas) {
        if (shown == null || time == null) return;
        if (!canvas.isHardwareAccelerated() && GlassPath.isLight(ink()) && GlassPaint.draw(canvas, this, outline())) return;
        paint.setColor(ink());
        if (!canvas.isHardwareAccelerated()) paint.setAlpha(Math.round(paint.getAlpha() * GLASS_COPY));
        drawDigits(canvas);
    }

    /** Let the widget grow or shrink into this size. */
    static void morph(AppWidgetHostView host, int size) {
        TallClock clock = of(host);
        if (clock == null) {
            if (size == STOCK) return;
            put(host, size, false);
            clock = of(host);
            clock.fill();
            clock.shown = clock.stockShape();
            clock.presence = 0;
        }
        TallClock moving = clock;
        moving.size = size;
        moving.layoutTarget();
        if (moving.shown == null || moving.target == null) {
            put(host, size, moving.glassDigits != null);
            return;
        }
        moving.run(moving.size == STOCK ? 0 : 1, MORPH_MS, () -> {
            if (moving.size == STOCK && moving.glassDigits == null) moving.leave();
        });
    }

    /** Take the place in the widget now instead of at the next layout. */
    private void fill() {
        int width = host.getWidth() - host.getPaddingLeft() - host.getPaddingRight();
        int height = host.getHeight() - host.getPaddingTop() - host.getPaddingBottom();
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        layout(host.getPaddingLeft(), host.getPaddingTop(), host.getPaddingLeft() + width, host.getPaddingTop() + height);
    }

    /** The digits come from this place on the screen; date and weather follow. */
    Animator fromLockScreen(Rect lockDigits, String[] lock, AnimatorSet all, int duration, float othersStart) {
        if (lock.length == 8) digits.setLockWeight(lock[7], Integer.parseInt(lock[6]));
        int[] place = new int[2];
        getLocationOnScreen(place);
        RectF from = new RectF(lockDigits);
        from.offset(-place[0], -place[1]);
        Shape start = fit(from, 1);
        RectF stock = size == STOCK ? stockInk() : null;
        ValueAnimator unlock = ValueAnimator.ofFloat(0, 1).setDuration(duration);
        unlock.setInterpolator(null);
        boolean faded = Handover.takeFaded();
        Consumer<Float> show = at -> {
            if (faded) digitsAlpha = clamp(at / FADE_IN);
            float way = UNLOCK.getInterpolation(at);
            shown = start.to(stock == null ? target : fit(stock, 0), way);
            ownPart = stock == null ? 0 : clamp((at - OWN_START) / (OWN_END - OWN_START));
            lockPart = 1 - way;
            float others = clamp((at - othersStart) / (1 - othersStart));
            if (size == STOCK) content.setAlpha(others);
            else lineAlpha = others;
            showDigits();
        };
        begin();
        placeGlassAnew(start, target);
        if (size == STOCK) presence = 1;    // The lock screen's kind of digits on the way.
        host.setAlpha(1);       // The launcher has just made everything on the page invisible.
        animator = unlock;
        show.accept(0f);
        Handover handover = new Handover(this, all);
        unlock.addUpdateListener(animation -> show.accept(animation.getAnimatedFraction()));
        unlock.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                started = true;
                handover.begin();
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                handover.end();
                settle();
                if (size == STOCK && glassDigits == null) post(TallClock.this::leave);
            }
        });
        started = false;
        postDelayed(() -> {
            if (started || animator != unlock) return;
            handover.end();
            settle();
        }, NEVER_STARTED_MS);
        return unlock;
    }

    /** Size 1 with its own digits has no view like this one: put it there for the way from the lock screen. */
    static TallClock forUnlock(AppWidgetHostView host) {
        TallClock clock = of(host);
        if (clock != null) return clock;
        put(host, SHAPES.length - 1, false);
        clock = of(host);
        clock.fill();
        clock.size = STOCK;
        clock.layoutTarget();
        return clock;
    }

    boolean ready() {
        return target != null && time != null && isShown();
    }

    /** False when the widget's own digits are visible: size 1 while transparent icons are off in the launcher. */
    boolean drawsDigits() {
        return size != STOCK || animator != null || isGlass();
    }

    boolean isStock() {
        return size == STOCK;
    }

    private void run(float presenceEnd, int duration, Runnable end) {
        Shape start = shown;
        float presenceStart = presence;
        begin();
        placeGlass(start, target);
        ValueAnimator morph = ValueAnimator.ofFloat(0, 1).setDuration(duration);
        morph.setInterpolator(null);
        morph.addUpdateListener(animation -> {
            float at = animation.getAnimatedFraction();
            shown = start.to(target, GLIDE.getInterpolation(at));
            fade(mix(presenceStart, presenceEnd, at));
            followDigits();
            showDigits();
        });
        morph.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator != morph) return;
                settle();
                end.run();
            }
        });
        animator = morph;
        morph.start();
    }

    /** While moving, digits may be larger than the widget. */
    private void begin() {
        if (animator != null) {
            Animator old = animator;
            animator = null;
            old.cancel();
        }
        setLayerType(LAYER_TYPE_NONE, null);
        clipAround(false);
    }

    private void settle() {
        animator = null;
        presence = size == STOCK ? 0 : 1;
        layoutTarget();
        shown = target;
        digitsAlpha = 1;
        lockPart = 0;
        ownPart = 0;
        fade(presence);
        moveContent(0, 0);
        clipAround(true);
        placeGlass(shown, shown);
        setLayerType(glassDigits != null ? LAYER_TYPE_NONE : LAYER_TYPE_HARDWARE, null);
        showDigits();
    }

    /** The widget's own date and weather stay at the digits until they have disappeared. */
    private void followDigits() {
        Shape own = stockShape();
        if (own != null) moveContent(shown.centerX - own.centerX, shown.top - own.top);
    }

    private void moveContent(float x, float y) {
        if (content == null) return;
        content.setTranslationX(x);
        content.setTranslationY(y);
    }

    private void showDigits() {
        if (time != null) time.setAlpha(drawsDigits() ? 0 : 1);
        if (glassDigits != null) {
            glassDigits.setAlpha(isGlass() ? digitsAlpha * glass : 0);
            glassDigits.invalidate();
        }
        invalidate();
    }

    private Shape fit(RectF frame, float lock) {
        float[] shape = digits.fit(text(), frame, lock);
        return new Shape(shape[0], shape[1], shape[2], shape[3]);
    }

    /** On the way to size 1 both fonts are there for a moment, one in the place of the other. */
    private void drawDigits(Canvas canvas) {
        Path path = outline();
        if (ownPart <= 0) {
            canvas.drawPath(path, paint);
            return;
        }
        int alpha = paint.getAlpha();
        if (ownPart < 1) {
            paint.setAlpha(Math.round(alpha * (1 - ownPart)));
            canvas.drawPath(path, paint);
        }
        RectF place = new RectF();
        path.computeBounds(place, true);
        Path own = new Path();
        RectF ink = new RectF();
        String content = time.getText().toString();
        time.getPaint().getTextPath(content, 0, content.length(), 0, 0, own);
        own.computeBounds(ink, true);
        Matrix move = new Matrix();
        move.setRectToRect(ink, place, Matrix.ScaleToFit.FILL);
        own.transform(move);
        paint.setAlpha(Math.round(alpha * ownPart));
        canvas.drawPath(own, paint);
        paint.setAlpha(alpha);
    }

    /** Size 1 keeps the widget's own font. */
    private Path outline() {
        if (size != STOCK || animator != null && presence > 0) return digits.path(text(), shown.centerX, shown.top, shown.width, shown.height, lockPart);
        Path path = new Path();
        Rect ink = new Rect();
        String content = time.getText().toString();
        time.getPaint().getTextPath(content, 0, content.length(), 0, 0, path);
        time.getPaint().getTextBounds(content, 0, content.length(), ink);
        Matrix place = new Matrix();
        place.setTranslate(-ink.exactCenterX(), -ink.top);
        place.postScale(target == null ? scale() : scale() * shown.width / target.width, shown.height / ink.height());
        place.postTranslate(shown.centerX, shown.top);
        path.transform(place);
        return path;
    }

    private void clipAround(boolean clip) {
        host.setClipChildren(clip);
        host.setClipToPadding(clip);
        if (!(host.getParent() instanceof ViewGroup)) return;
        ViewGroup page = (ViewGroup) host.getParent();      // It cuts the widget off at its cells, also while the widget shrinks.
        if (!clip && page.getClipChildren()) {
            page.setClipChildren(false);
            pageClips = true;
        } else if (clip && pageClips) {
            page.setClipChildren(true);
            pageClips = false;
        }
    }

    private void leave() {
        if (animator != null) animator.cancel();
        release();
        clipAround(true);
        host.removeView(this);
    }

    /** From the widget's own date and weather to the ones here. The digits are the same all the time. */
    private void fade(float value) {
        presence = value;
        lineAlpha = clamp((value - LINE_START) / (1 - LINE_START));
        if (content != null) content.setAlpha(1 - Math.min(1, value / CROSSFADE));
    }

    /** Leave the widget's own content as it was. */
    private void release() {
        if (time != null) {
            time.removeTextChangedListener(this);
            time.removeOnLayoutChangeListener(moved);
            time.setAlpha(1);
        }
        if (content != null) content.setAlpha(1);
        moveContent(0, 0);
    }

    /** The widget has new content: read the texts from there. Without a clock in it the content itself stays visible. */
    void follow() {
        TextView found = timeOf(host);
        release();
        time = found;
        if (found != null) {
            found.addTextChangedListener(this);
            found.addOnLayoutChangeListener(moved);
        }
        content = null;
        for (View view = found; view != null && view != host; view = (View) view.getParent()) content = view;
        date = (TextView) part("widget_city_date");
        setVisibility(found == null ? INVISIBLE : VISIBLE);
        if (found != null) tries = 0;
        else if (tries++ < TEXT_TRIES) postDelayed(this::follow, TEXT_RETRY_MS);     // The clock sets its text by itself.
        bringToFront();
        fade(presence);
        describe();
        showDigits();
    }

    private View part(String name) {
        if (time == null) return null;
        int id = time.getResources().getIdentifier(name, "id", "com.hihonor.android.totemweather");
        View view = id == 0 ? null : host.findViewById(id);
        for (View inner = view; inner != null && inner != host; inner = (View) inner.getParent()) if (inner.getVisibility() != VISIBLE) return null;
        return view;
    }

    private String text() {
        return time.getText().toString().replaceAll("[^\\d:]", "");
    }

    private void describe() {
        if (time != null) setContentDescription(time.getText() + (date == null ? "" : ", " + date.getText()));
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        place();
    }

    private void place() {
        layoutTarget();
        if (animator != null) {
            placeGlass(shown, target);      // The widget gets its new cells after the movement has begun.
            return;
        }
        shown = target;
        placeGlass(shown, shown);
        showDigits();
    }

    private void layoutTarget() {
        if (getWidth() == 0 || getHeight() == 0) return;
        if (size == STOCK) {
            Shape stock = stockShape();
            if (stock != null) target = stock;
            return;
        }
        float unit = Math.min(getWidth(), dp(WIDEST_DP));
        float line = lineHeight() + dp(LINE_GAP_DP);
        float bottom = getHeight() - Math.max(0, EvenRows.belowWidget() + dp(BELOW_DP));
        float height = Math.min(SHAPES[size][1] * unit, bottom - line);
        float top = Math.min((getHeight() + line - height) / 2, bottom - height);
        target = new Shape(getWidth() / 2f, top, SHAPES[size][0] * unit, height);
    }

    /** The digits of the widget's own content where it belongs. */
    private Shape stockShape() {
        RectF ink = stockInk();
        return ink == null ? null : new Shape(ink.centerX(), ink.top, digits.fullWidth(text(), ink.width()), ink.height());
    }

    private RectF stockInk() {
        Rect ink = time == null ? null : Digits.onScreen(time, scale());
        if (ink == null) return null;
        int[] place = new int[2];
        host.getLocationOnScreen(place);
        RectF frame = new RectF(ink);
        frame.offset(-place[0] - getLeft() - content.getTranslationX(), -place[1] - getTop() - content.getTranslationY());
        return frame;
    }

    /** The launcher draws the widget's own content smaller in the grid with 7 rows. */
    private float scale() {
        return content == null ? 1 : content.getScaleX();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shown == null || time == null) return;
        float solid = isGlass() ? 1 - glass : 1;
        paint.setColor(time.getCurrentTextColor());
        paint.setAlpha(Math.round(paint.getAlpha() * digitsAlpha * solid));
        if (drawsDigits() && solid > 0) drawDigits(canvas);
        if (lineAlpha > 0) drawLine(canvas);
    }

    private float lineHeight() {
        return LINE_SP * getResources().getDisplayMetrics().scaledDensity;
    }

    /** "Thu, Dec 24 (weather) 21°" above the digits. */
    private void drawLine(Canvas canvas) {
        if (date == null) return;
        String day = date.getText().toString();
        TextView degrees = (TextView) part("widget_current_temperature");
        TextView unit = (TextView) part("widget_current_temperature_unit");
        View icon = part("widget_currentweather_smallicon");
        Drawable weather = degrees != null && icon instanceof ImageView ? ((ImageView) icon).getDrawable() : null;
        String warm = degrees == null ? "" : degrees.getText().toString() + (unit == null ? "" : unit.getText());
        paint.setTypeface(date.getTypeface());
        paint.setTextSize(lineHeight());
        paint.setColor(date.getCurrentTextColor());
        paint.setAlpha(Math.round(paint.getAlpha() * lineAlpha));
        float space = dp(SPACE_DP);
        float iconSize = weather == null ? 0 : dp(ICON_DP);
        float dayWidth = paint.measureText(day);
        float x = shown.centerX - (dayWidth + (weather == null ? 0 : 2 * space + iconSize) + paint.measureText(warm)) / 2;
        float baseline = shown.top - dp(LINE_GAP_DP);
        canvas.drawText(day, x, baseline, paint);
        x += dayWidth + space;
        if (weather == null) return;
        Rect bounds = weather.copyBounds();
        float middle = baseline + (paint.ascent() + paint.descent()) / 2;
        canvas.save();
        canvas.translate(x, middle - iconSize / 2);
        canvas.scale(iconSize / Math.max(1, bounds.width()), iconSize / Math.max(1, bounds.height()));
        canvas.translate(-bounds.left, -bounds.top);
        int alpha = weather.getAlpha();
        weather.setAlpha(Math.round(alpha * lineAlpha));
        weather.draw(canvas);
        weather.setAlpha(alpha);
        canvas.restore();
        canvas.drawText(warm, x + iconSize + space, baseline, paint);
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && tapped(event) == null) return false;
        return taps.onTouchEvent(event) || super.onTouchEvent(event);
    }

    /** The part of the widget's own content that the finger is on. */
    private View tapped(MotionEvent event) {
        if (shown == null || time == null) return null;
        float half = digits.textWidth(text(), shown.width) / 2;
        float x = event.getX() - shown.centerX;
        float y = event.getY() - shown.top;
        if (Math.abs(x) > half + dp(LINE_GAP_DP) || y > shown.height || y < -lineHeight() - 2 * dp(LINE_GAP_DP)) return null;
        if (y >= 0) return time;
        View weather = part("widget_app_temperature_icon");
        return x > half / 2 && weather != null || date == null ? weather : date;
    }

    private void click(View view) {
        while (view != null && view != host && !view.hasOnClickListeners()) view = (View) view.getParent();
        if (view != null && view != host) view.performClick();
    }

    @Override
    public void afterTextChanged(Editable text) {
        describe();
        if (size == STOCK) place();
        else showDigits();
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {}

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static float mix(float start, float end, float part) {
        return start + (end - start) * part;
    }
}
