package com.android.settings.dada;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;

/**
 * Pixel-accurate Material Design 3 Expressive (MD3e) Switch, Slider & Connected Button Group renderer.
 * - Switch: sleek 48x28 dp track (proportioned cleanly to Settings row height), 21 dp ON thumb with checkmark / 14 dp OFF thumb + 1.8 dp outline.
 * - Slider: 14 dp track, 5.5 dp handle gap, 4x34 dp vertical pill handle, 2 dp inner corners, 4 dp stop dot.
 * - Connected Button Group (Sound | Haptics): 2 connected expressive buttons with 4 dp gutter, shape morphing
 *   (8 dp connected inner corner -> full pill when selected), and damped spring neighbor push-back physics on tap.
 * Returns false immediately when Apply to system apps (BETA) is OFF so stock MagicOS draws untouched.
 */
public final class Md3eControls {
    private static final int TAG_SLIDER_BOUND = 0x7F0A5D3E;
    private static final int TAG_BTN_GROUP = 0x7F0A5D41;
    private static final ThreadLocal<Paint> TL_FILL = ThreadLocal.withInitial(() -> {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        return p;
    });
    private static final ThreadLocal<Paint> TL_STROKE = ThreadLocal.withInitial(() -> {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    });
    private static final ThreadLocal<RectF> TL_RECT = ThreadLocal.withInitial(RectF::new);
    private static final ThreadLocal<Path> TL_PATH = ThreadLocal.withInitial(Path::new);

    private Md3eControls() {}

    /** Hooked at top of HwSwitch.onDraw(Canvas). Uses HwSwitch's live animated thumbPos (0..1). */
    public static boolean drawSwitch(Switch sw, Canvas canvas, float thumbPos) {
        if (sw == null || canvas == null) return false;
        SystemPalette pal = SystemPalette.forContext(sw.getContext());
        if (pal == null) return false;

        int w = sw.getWidth();
        int h = sw.getHeight();
        if (w <= 0 || h <= 0) return false;

        float dp = sw.getResources().getDisplayMetrics().density;
        float t = Float.isNaN(thumbPos) ? (sw.isChecked() ? 1f : 0f) : clamp01(thumbPos);
        boolean rtl = sw.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float visualT = rtl ? (1f - t) : t;
        boolean enabled = sw.isEnabled();

        // Sleek MD3e switch geometry proportioned to Settings row height: 48x28 dp centered inside HwSwitch
        float trackW = Math.min(w - 2f * dp, 48f * dp);
        float trackH = Math.min(h - 2f * dp, 28f * dp);
        if (trackW < trackH * 1.45f) {
            trackH = trackW / 1.714f;
        }
        float left = (w - trackW) * 0.5f;
        float top = (h - trackH) * 0.5f;
        float right = left + trackW;
        float bottom = top + trackH;
        float trackR = trackH * 0.5f;

        Paint fill = TL_FILL.get();
        Paint stroke = TL_STROKE.get();
        RectF rect = TL_RECT.get();

        // Track fill: surfaceContainerHighest (OFF) -> primary (ON)
        int trackOff = pal.surfaceContainerHighest;
        int trackOn = pal.primary;
        int trackColor = lerpColor(trackOff, trackOn, t);
        if (!enabled) {
            trackColor = withAlpha(lerpColor(pal.onSurface, pal.onSurface, t), 0.12f);
        }
        fill.setColor(trackColor);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, trackR, trackR, fill);

        // Outline border (1.8 dp) visible when OFF, fades out smoothly as switch turns ON
        float outlineAlpha = 1f - clamp01(t * 2.2f);
        if (outlineAlpha > 0.01f) {
            float swStroke = 1.8f * dp;
            int outCol = enabled ? pal.outline : withAlpha(pal.onSurface, 0.12f);
            stroke.setColor(scaleAlpha(outCol, outlineAlpha));
            stroke.setStrokeWidth(swStroke);
            float half = swStroke * 0.5f;
            rect.set(left + half, top + half, right - half, bottom - half);
            canvas.drawRoundRect(rect, trackR - half, trackR - half, stroke);
        }

        // Thumb: 14 dp OFF -> 21 dp ON (scaled proportionally to 28 dp track)
        float scale = trackH / (28f * dp);
        float rOff = 7f * dp * scale;
        float rOn = 10.5f * dp * scale;
        float thumbR = rOff + (rOn - rOff) * t;
        float cxMin = left + trackR;
        float cxMax = right - trackR;
        float cx = cxMin + (cxMax - cxMin) * visualT;
        float cy = top + trackR;

        int thumbOff = enabled ? pal.outline : withAlpha(pal.onSurface, 0.38f);
        int thumbOn = enabled ? pal.onPrimary : pal.card;
        fill.setColor(lerpColor(thumbOff, thumbOn, t));
        canvas.drawCircle(cx, cy, thumbR, fill);

        // Crisp MD3e checkmark inside ON thumb
        if (t > 0.5f) {
            float checkAlpha = clamp01((t - 0.5f) * 2f);
            int iconCol = enabled ? pal.primary : withAlpha(pal.onSurface, 0.38f);
            stroke.setColor(scaleAlpha(iconCol, checkAlpha));
            stroke.setStrokeWidth(1.9f * dp * scale);
            float u = thumbR * 0.48f;
            Path p = TL_PATH.get();
            p.rewind();
            p.moveTo(cx - u * 0.95f, cy + u * 0.05f);
            p.lineTo(cx - u * 0.22f, cy + u * 0.78f);
            p.lineTo(cx + u * 1.05f, cy - u * 0.65f);
            canvas.drawPath(p, stroke);
        }
        return true;
    }

    /**
     * Hooked in HnTransparencyRadioGroup.t0()Z (classes4.dex).
     * Returning true suppresses Honor Transparency Engine's white frosted glass blur halo
     * behind Sound & haptics AND ColorsView tabs when Apply to system apps (BETA) is ON,
     * while leaving OFF mode 100% native MagicOS.
     */
    public static boolean isCustomButtonGroup(RadioGroup rg) {
        return rg != null && SystemPalette.isEnabled();
    }

    /**
     * Material Design 3 Expressive Connected Button Group for Sound & haptics (Sound | Haptics)
     * AND Colors (Wallpaper colors | Settings), matching togglescreenshot.png & official
     * M3 Expressive Medium Connected Button Group specs 1:1:
     * - Medium size: 56 dp tall, outer pill radius = 28 dp (h/2), inner adjoining corners = 8 dp, 3 dp gap.
     * - Selected (Filled): primary fill + onPrimary label & leading Material Symbols Rounded icon (20 dp).
     * - Unselected (Tonal): secondaryContainer fill + onSecondaryContainer label & leading icon (20 dp).
     * - Smooth MotionScheme.standard() transitions + subtle press feedback (0 idle loops).
     */
    public static boolean drawButtonGroup(RadioGroup rg, Canvas canvas) {
        if (rg == null || canvas == null || !SystemPalette.isEnabled()) return false;
        SystemPalette pal = SystemPalette.forContext(rg.getContext());
        if (pal == null) return false;
        RadioButton rb0 = null, rb1 = null;
        int rbCount = 0;
        for (int i = 0; i < rg.getChildCount(); i++) {
            View child = rg.getChildAt(i);
            if (child instanceof RadioButton) {
                if (rbCount == 0) rb0 = (RadioButton) child;
                else if (rbCount == 1) rb1 = (RadioButton) child;
                rbCount++;
            } else if (child != null && child.getAlpha() != 0f) {
                child.setAlpha(0f);
            }
        }
        if (rbCount != 2 || rb0 == null || rb1 == null) return false;

        int w = rg.getWidth();
        int h = rg.getHeight();
        if (w <= 8 || h <= 8) return false;

        if (rg.getBackground() != null) rg.setBackground(null);
        if (rb0.getBackground() != null) rb0.setBackground(null);
        if (rb1.getBackground() != null) rb1.setBackground(null);
        BtnGroupState st = ensureButtonGroupState(rg, rb0, rb1, pal);

        int sel = rb1.isChecked() ? 1 : 0;
        if (st.lastSel != sel) {
            int from = st.lastSel;
            st.lastSel = sel;
            if (from != -1) {
                st.animateSelection(rg, rb0, rb1, sel);
            } else {
                st.selectFraction = sel;
                st.pushOffset = 0f;
            }
        }
        if (!st.pressed && (st.anim == null || !st.anim.isRunning()) && Math.abs(st.pushOffset) > 0.002f) {
            st.animateBounceBack(rg);
        }
        st.syncLabels(rb0, rb1, pal);

        boolean colorsTabs = isInsideColorsView(rg);
        float dp = pal.dp;
        float gap = 4f * dp;
        float btnH = Math.min(h, (colorsTabs ? 56f : 48f) * dp);
        float top = (h - btnH) * 0.5f;
        float bottom = top + btnH;
        float outerR = Math.min((colorsTabs ? 28f : 24f) * dp, btnH * 0.5f);
        boolean activePress = st.pressed || rg.isPressed() || rb0.isPressed() || rb1.isPressed();
        float innerR = (activePress ? 4f : 8f) * dp;

        // Clean expressive press/drag/selection split nudge
        float maxPush = w * 0.042f;
        float splitX = w * 0.5f + st.pushOffset * maxPush;
        float l0 = 0f;
        float r0 = Math.max(l0 + outerR, splitX - gap * 0.5f);
        float l1 = Math.min(w - outerR, splitX + gap * 0.5f);
        float r1 = w;

        float t1 = clamp01(st.selectFraction);
        float t0 = 1f - t1;

        // Unselected button uses crisp section card surface (white in Light / surfaceContainerHigh in Dark)
        // on Sound & haptics (canvas = pal.page), and subtle Monet page surface inside ColorsView (sheet = pal.card).
        int inactiveBg = colorsTabs ? pal.page : pal.card;
        int inactiveFg = pal.onSurface;
        int col0 = lerpColor(inactiveBg, pal.primary, t0);
        int col1 = lerpColor(inactiveBg, pal.primary, t1);
        int fg0 = lerpColor(inactiveFg, pal.onPrimary, t0);
        int fg1 = lerpColor(inactiveFg, pal.onPrimary, t1);

        Paint fill = TL_FILL.get();
        RectF rect = TL_RECT.get();
        Path path = TL_PATH.get();

        // Left button ("Sound"): outer corners = 28 dp full pill, inner adjoining corners = 8 dp
        fill.setColor(col0);
        rect.set(l0, top, r0, bottom);
        path.rewind();
        path.addRoundRect(rect,
                new float[]{outerR, outerR, innerR, innerR, innerR, innerR, outerR, outerR},
                Path.Direction.CW);
        canvas.drawPath(path, fill);

        // Right button ("Haptics"): inner adjoining corners = 8 dp, outer corners = 28 dp full pill
        fill.setColor(col1);
        rect.set(l1, top, r1, bottom);
        path.rewind();
        path.addRoundRect(rect,
                new float[]{innerR, innerR, outerR, outerR, outerR, outerR, innerR, innerR},
                Path.Direction.CW);
        canvas.drawPath(path, fill);

        // Draw crisp 20 dp Material Symbols Rounded leading icons centered with each button's text!
        String s0 = rb0.getText() != null ? rb0.getText().toString() : "Sound";
        String s1 = rb1.getText() != null ? rb1.getText().toString() : "Haptics";
        float iconSize = (colorsTabs ? 18.5f : 19.5f) * dp;
        float iconGap = (colorsTabs ? 6.5f : 8f) * dp;
        float shift = (iconSize + iconGap) * 0.5f;
        float textW0 = rb0.getPaint().measureText(s0);
        float textW1 = rb1.getPaint().measureText(s1);

        float center0 = (l0 + r0) * 0.5f;
        float center1 = (l1 + r1) * 0.5f;
        float origCenter0 = (rb0.getLeft() + rb0.getRight()) * 0.5f;
        float origCenter1 = (rb1.getLeft() + rb1.getRight()) * 0.5f;
        rb0.setTranslationX((center0 + shift) - origCenter0);
        rb1.setTranslationX((center1 + shift) - origCenter1);

        float cy = (top + bottom) * 0.5f;
        float icon0Cx = center0 - (textW0 + iconGap) * 0.5f;
        float icon1Cx = center1 - (textW1 + iconGap) * 0.5f;
        if (colorsTabs) {
            drawPaletteSymbol(canvas, icon0Cx, cy, iconSize, fg0, dp);
            drawSettingsSymbol(canvas, icon1Cx, cy, iconSize, fg1, dp);
        } else {
            drawSoundSymbol(canvas, icon0Cx, cy, iconSize, fg0, dp);
            drawHapticsSymbol(canvas, icon1Cx, cy, iconSize, fg1, dp);
        }
        return true;
    }

    /** Material Symbols Rounded: Palette (rounded artist palette with paint dots) */
    private static void drawPaletteSymbol(Canvas c, float cx, float cy, float size, int color, float dp) {
        float r = size * 0.44f;
        Paint stroke = TL_STROKE.get();
        Paint fill = TL_FILL.get();
        stroke.setColor(color);
        stroke.setStrokeWidth(1.75f * dp);
        fill.setColor(color);
        // Clean palette ring with subtle thumb notch arc
        RectF oval = TL_RECT.get();
        oval.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(oval, 100f, 290f, false, stroke);
        // Inner thumb curve at bottom-right
        c.drawLine(cx + r * 0.94f, cy + r * 0.20f, cx + r * 0.25f, cy + r * 0.25f, stroke);
        c.drawLine(cx + r * 0.25f, cy + r * 0.25f, cx - r * 0.14f, cy + r * 0.96f, stroke);
        // 3 paint dots
        float dotR = 1.55f * dp;
        c.drawCircle(cx - r * 0.42f, cy - r * 0.08f, dotR, fill);
        c.drawCircle(cx - r * 0.08f, cy - r * 0.44f, dotR, fill);
        c.drawCircle(cx + r * 0.36f, cy - r * 0.30f, dotR, fill);
    }

    /** Material Symbols Rounded: Tune / Settings (2 horizontal sliders with circles) */
    private static void drawSettingsSymbol(Canvas c, float cx, float cy, float size, int color, float dp) {
        float u = size * 0.44f;
        Paint stroke = TL_STROKE.get();
        Paint fill = TL_FILL.get();
        stroke.setColor(color);
        stroke.setStrokeWidth(1.75f * dp);
        fill.setColor(color);
        float yTop = cy - u * 0.44f;
        float yBot = cy + u * 0.44f;
        c.drawLine(cx - u, yTop, cx + u, yTop, stroke);
        c.drawLine(cx - u, yBot, cx + u, yBot, stroke);
        c.drawCircle(cx - u * 0.35f, yTop, 2.5f * dp, fill);
        c.drawCircle(cx + u * 0.35f, yBot, 2.5f * dp, fill);
    }

    /** Material Symbols Rounded: Volume Up (speaker + 2 arcs) */
    private static void drawSoundSymbol(Canvas c, float cx, float cy, float size, int color, float dp) {
        float u = size * 0.5f;
        Paint fill = TL_FILL.get();
        Paint stroke = TL_STROKE.get();
        fill.setColor(color);
        stroke.setColor(color);
        stroke.setStrokeWidth(1.8f * dp);

        // Rounded speaker cone on left half
        Path p = TL_PATH.get();
        p.rewind();
        p.moveTo(cx - u * 0.85f, cy - u * 0.28f);
        p.lineTo(cx - u * 0.42f, cy - u * 0.28f);
        p.lineTo(cx + u * 0.05f, cy - u * 0.72f);
        p.lineTo(cx + u * 0.05f, cy + u * 0.72f);
        p.lineTo(cx - u * 0.42f, cy + u * 0.28f);
        p.lineTo(cx - u * 0.85f, cy + u * 0.28f);
        p.close();
        c.drawPath(p, fill);

        // Two clean sound wave arcs on right half
        RectF r = TL_RECT.get();
        r.set(cx - u * 0.12f, cy - u * 0.36f, cx + u * 0.46f, cy + u * 0.36f);
        c.drawArc(r, -48f, 96f, false, stroke);
        r.set(cx - u * 0.02f, cy - u * 0.68f, cx + u * 0.84f, cy + u * 0.68f);
        c.drawArc(r, -52f, 104f, false, stroke);
    }

    /** Material Symbols Rounded: Vibration (rounded phone + side vibration lines) */
    private static void drawHapticsSymbol(Canvas c, float cx, float cy, float size, int color, float dp) {
        float u = size * 0.5f;
        Paint stroke = TL_STROKE.get();
        stroke.setColor(color);
        stroke.setStrokeWidth(1.75f * dp);

        // Center rounded phone body
        RectF r = TL_RECT.get();
        r.set(cx - u * 0.34f, cy - u * 0.66f, cx + u * 0.34f, cy + u * 0.66f);
        c.drawRoundRect(r, 2.2f * dp, 2.2f * dp, stroke);

        // Inner vibration bars (left & right)
        c.drawLine(cx - u * 0.62f, cy - u * 0.44f, cx - u * 0.62f, cy + u * 0.44f, stroke);
        c.drawLine(cx + u * 0.62f, cy - u * 0.44f, cx + u * 0.62f, cy + u * 0.44f, stroke);
        // Outer short vibration ticks
        c.drawLine(cx - u * 0.88f, cy - u * 0.24f, cx - u * 0.88f, cy + u * 0.24f, stroke);
        c.drawLine(cx + u * 0.88f, cy - u * 0.24f, cx + u * 0.88f, cy + u * 0.24f, stroke);
    }

    static void bindButtonGroup(RadioGroup rg, SystemPalette pal) {
        if (rg == null || pal == null) return;
        RadioButton rb0 = null, rb1 = null;
        int rbCount = 0;
        for (int i = 0; i < rg.getChildCount(); i++) {
            View child = rg.getChildAt(i);
            if (child instanceof RadioButton) {
                if (rbCount == 0) rb0 = (RadioButton) child;
                else if (rbCount == 1) rb1 = (RadioButton) child;
                rbCount++;
            } else if (child != null) {
                child.setAlpha(0f);
            }
        }
        if (rbCount != 2 || rb0 == null || rb1 == null) return;
        try {
            rg.getClass().getMethod("setSegmentAutoTextColorEnabled", boolean.class).invoke(rg, false);
        } catch (Throwable ignored) {}
        boolean colorsTabs = isInsideColorsView(rg);
        int targetH = Math.round((colorsTabs ? 56f : 48f) * pal.dp);
        boolean resized = false;
        android.view.ViewGroup.LayoutParams rlp = rg.getLayoutParams();
        if (rlp != null && rlp.height != targetH) {
            rlp.height = targetH;
            rg.setLayoutParams(rlp);
            resized = true;
        }
        rg.setPadding(0, 0, 0, 0);
        rg.setBackground(null);
        rg.setElevation(0f);
        rg.setClipToOutline(false);
        rg.setWillNotDraw(false);
        for (RadioButton rb : new RadioButton[]{rb0, rb1}) {
            android.view.ViewGroup.LayoutParams blp = rb.getLayoutParams();
            if (blp != null && blp.height != targetH) {
                blp.height = targetH;
                rb.setLayoutParams(blp);
            }
            rb.setBackground(null);
            rb.setTextSize(colorsTabs ? 13.8f : 14.8f);
            rb.setGravity(android.view.Gravity.CENTER);
        }
        if (resized && !colorsTabs) {
            ViewParent p = rg.getParent();
            for (int d = 0; d < 6 && p instanceof View; d++) {
                View pv = (View) p;
                if (pv.getClass().getSimpleName().contains("HnBlurBasePattern")) {
                    pv.requestLayout();
                    break;
                }
                p = pv.getParent();
            }
        }
        BtnGroupState st = ensureButtonGroupState(rg, rb0, rb1, pal);
        st.syncLabels(rb0, rb1, pal);
        rg.invalidate();
    }

    /** Restores native MagicOS segmented pill tab layout when Apply to system apps (BETA) is turned OFF. */
    static void unbindButtonGroup(RadioGroup rg, boolean dark) {
        if (rg == null) return;
        float dp = rg.getResources().getDisplayMetrics().density;
        int nativeH = Math.round(40f * dp);
        android.view.ViewGroup.LayoutParams rlp = rg.getLayoutParams();
        if (rlp != null) {
            rlp.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
            rg.setLayoutParams(rlp);
        }
        try {
            rg.getClass().getMethod("setSegmentAutoTextColorEnabled", boolean.class).invoke(rg, true);
        } catch (Throwable ignored) {}
        int nativeText = dark ? 0xFFF2F2F5 : 0xFF1A1A1D;
        for (int i = 0; i < rg.getChildCount(); i++) {
            View child = rg.getChildAt(i);
            if (child instanceof RadioButton) {
                RadioButton rb = (RadioButton) child;
                rb.setTranslationX(0f);
                rb.setTextSize(14.5f);
                rb.setTextColor(nativeText);
                android.view.ViewGroup.LayoutParams blp = rb.getLayoutParams();
                if (blp != null) {
                    blp.height = nativeH;
                    rb.setLayoutParams(blp);
                }
            } else if (child != null) {
                // HnTransparencyRadioGroup$f (FrameLayout, child 0) is the active glass pill (alpha=1f);
                // HnTransparencyRadioGroup$d (View, child 1) is the 8dp-expanded spring-drag halo (starts alpha=0f!).
                boolean isDragHalo = !(child instanceof android.view.ViewGroup);
                child.setAlpha(isDragHalo ? 0f : 1f);
            }
        }
        rg.invalidate();
    }

    private static boolean isInsideColorsView(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 8) {
            if (p instanceof ColorsView) return true;
            p = p.getParent();
        }
        return false;
    }

    private static BtnGroupState ensureButtonGroupState(RadioGroup rg, RadioButton rb0, RadioButton rb1, SystemPalette pal) {
        Object tag = rg.getTag(TAG_BTN_GROUP);
        if (tag instanceof BtnGroupState) return (BtnGroupState) tag;
        BtnGroupState st = new BtnGroupState();
        st.touchSlop = Math.max(12f, ViewConfiguration.get(rg.getContext()).getScaledTouchSlop());
        try {
            rg.getClass().getMethod("setSegmentAutoTextColorEnabled", boolean.class).invoke(rg, false);
        } catch (Throwable ignored) {}
        st.lastSel = rb1.isChecked() ? 1 : 0;
        st.selectFraction = st.lastSel;
        rg.setTag(TAG_BTN_GROUP, st);

        View.OnTouchListener pressNudge = (v, ev) -> {
            if (!SystemPalette.isEnabled()) return false;
            boolean fromGroup = (v == rg);
            int idx;
            if (fromGroup) {
                idx = (ev.getX() >= rg.getWidth() * 0.5f) ? 1 : 0;
            } else {
                idx = (v == rb1) ? 1 : 0;
            }
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                st.pressed = true;
                st.dragging = false;
                st.downRawX = ev.getRawX();
                st.downRawY = ev.getRawY();
                st.animatePress(rg, idx);
                return fromGroup; // Consume on rg fallback so MOVE/UP arrive; never consume on rb0/rb1!
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = ev.getRawX() - st.downRawX;
                float dy = ev.getRawY() - st.downRawY;
                if (!st.dragging && Math.abs(dx) > st.touchSlop * 0.45f && Math.abs(dx) >= Math.abs(dy) * 0.7f) {
                    st.dragging = true;
                    ViewParent parent = rg.getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    if (!fromGroup) v.setPressed(false);
                }
                if (st.dragging) {
                    if (st.anim != null) {
                        st.anim.cancel();
                        st.anim = null;
                    }
                    float scale = Math.max(rg.getWidth() * 0.22f, 48f * pal.dp);
                    st.pushOffset = 1.25f * (dx / (Math.abs(dx) + scale));
                    rg.invalidate();
                    return true;
                }
                return fromGroup;
            } else if (act == MotionEvent.ACTION_UP) {
                st.pressed = false;
                ViewParent parent = rg.getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                int currentSel = rb1.isChecked() ? 1 : 0;
                if (st.dragging) {
                    st.dragging = false;
                    rg.getLocationOnScreen(st.loc);
                    float localX = ev.getRawX() - st.loc[0];
                    int targetIdx = (localX >= rg.getWidth() * 0.5f) ? 1 : 0;
                    if (!fromGroup) v.setPressed(false);
                    if (targetIdx != currentSel) {
                        rg.check((targetIdx == 1 ? rb1 : rb0).getId());
                    } else {
                        st.animateBounceBack(rg);
                    }
                    return true;
                }
                if (fromGroup) {
                    rg.getLocationOnScreen(st.loc);
                    float localX = ev.getRawX() - st.loc[0];
                    boolean insideRg = localX >= 0 && localX <= rg.getWidth()
                            && ev.getY() >= 0 && ev.getY() <= rg.getHeight();
                    int targetIdx = (localX >= rg.getWidth() * 0.5f) ? 1 : 0;
                    if (insideRg && targetIdx != currentSel) {
                        rg.check((targetIdx == 1 ? rb1 : rb0).getId());
                    } else {
                        st.animateBounceBack(rg);
                    }
                    return true;
                }
                boolean inside = ev.getX() >= 0 && ev.getX() <= v.getWidth()
                        && ev.getY() >= 0 && ev.getY() <= v.getHeight();
                if (idx == currentSel || !inside) {
                    st.animateBounceBack(rg);
                } else {
                    // Safety bounce-back if native tap did not trigger selection change (e.g. long hold)
                    rg.post(() -> {
                        if (!st.pressed && st.lastSel == currentSel && Math.abs(st.pushOffset) > 0.002f) {
                            st.animateBounceBack(rg);
                        }
                    });
                }
                return false;
            } else if (act == MotionEvent.ACTION_CANCEL) {
                st.pressed = false;
                st.dragging = false;
                ViewParent parent = rg.getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                st.animateBounceBack(rg);
                return false;
            }
            return fromGroup;
        };
        rb0.setOnTouchListener(pressNudge);
        rb1.setOnTouchListener(pressNudge);
        rg.setOnTouchListener(pressNudge);
        return st;
    }

    private static final class BtnGroupState {
        int lastSel = -1;
        float selectFraction = 0f;
        float pushOffset = 0f;
        boolean pressed = false;
        boolean dragging = false;
        float downRawX = 0f;
        float downRawY = 0f;
        float touchSlop = 24f;
        final int[] loc = new int[2];
        ValueAnimator anim;

        void syncLabels(RadioButton rb0, RadioButton rb1, SystemPalette pal) {
            float t1 = clamp01(selectFraction);
            float t0 = 1f - t1;
            int c0 = lerpColor(pal.onSurface, pal.onPrimary, t0);
            int c1 = lerpColor(pal.onSurface, pal.onPrimary, t1);
            rb0.setTextColor(android.content.res.ColorStateList.valueOf(c0));
            rb1.setTextColor(android.content.res.ColorStateList.valueOf(c1));
            rb0.setTypeface(t0 > 0.5f ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            rb1.setTypeface(t1 > 0.5f ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }

        void animatePress(RadioGroup rg, int pressedIdx) {
            if (anim != null) anim.cancel();
            final float startPush = pushOffset;
            final float targetPush = (pressedIdx == 0) ? 0.65f : -0.65f;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(120);
            anim.addUpdateListener(a -> {
                float u = (Float) a.getAnimatedValue();
                pushOffset = startPush + (targetPush - startPush) * u;
                rg.invalidate();
            });
            anim.start();
        }

        void animateBounceBack(RadioGroup rg) {
            if (anim != null) anim.cancel();
            final float startPush = pushOffset;
            if (Math.abs(startPush) < 0.002f) {
                pushOffset = 0f;
                rg.invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(360);
            anim.addUpdateListener(a -> {
                float t = (Float) a.getAnimatedValue();
                // Expressive damped spring rebound back to 0 (slight overshoot then crisp settle)
                float decay = (float) Math.exp(-4.6 * t);
                float spring = (float) Math.cos(Math.PI * 2.15 * t);
                pushOffset = (t >= 0.999f) ? 0f : (startPush * decay * spring);
                rg.invalidate();
            });
            anim.start();
        }

        void animateSelection(RadioGroup rg, RadioButton rb0, RadioButton rb1, int targetSel) {
            if (anim != null) anim.cancel();
            final float startFrac = selectFraction;
            final float endFrac = targetSel;
            final float startPush = pushOffset;
            // Direction: +1 pushes right neighbor when Sound (0) clicked; -1 pushes left neighbor when Haptics (1) clicked
            final float dir = (targetSel == 0) ? 1f : -1f;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(380);
            anim.addUpdateListener(a -> {
                float t = (Float) a.getAnimatedValue();
                // Emphasized decelerate for shape/color morph
                float morph = 1f - (float) Math.pow(1f - t, 2.6);
                selectFraction = startFrac + (endFrac - startFrac) * morph;
                // Continuous damped spring wave from startPush through overshoot to exact 0
                float blend = (float) Math.exp(-6.0 * t);
                float wave = (float) (Math.sin(Math.PI * 1.45 * t) * Math.exp(-2.8 * t) * 1.45);
                pushOffset = (t >= 0.999f) ? 0f : (startPush * blend + dir * wave * (1f - blend * 0.5f));
                rg.invalidate();
            });
            anim.start();
        }
    }

    /** Hooked at top of HwSeekBar.onDraw(Canvas). */
    public static boolean drawSlider(SeekBar sb, Canvas canvas) {
        if (sb == null || canvas == null) return false;
        SystemPalette pal = SystemPalette.forContext(sb.getContext());
        if (pal == null) return false;

        int w = sb.getWidth();
        int h = sb.getHeight();
        int pl = sb.getPaddingLeft();
        int pr = sb.getPaddingRight();
        int pt = sb.getPaddingTop();
        int pb = sb.getPaddingBottom();
        if (w - pl - pr <= 4 || h <= 4) return false;

        int min = sb.getMin();
        int max = sb.getMax();
        int range = Math.max(1, max - min);
        float frac = clamp01((sb.getProgress() - min) / (float) range);
        boolean rtl = sb.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;

        renderSlider(canvas, pl, pt, w - pr, h - pb, frac, sb.isEnabled(), rtl,
                sb.getResources().getDisplayMetrics().density, pal);
        return true;
    }

    /** Attaches MD3e slider drawable synchronously to standard SeekBar / Honor framework SeekBar. */
    static void stylePlainSeekBar(SeekBar sb, SystemPalette pal) {
        if (sb == null || pal == null) return;
        // HwSeekBar already renders directly via drawSlider() hook!
        if (sb.getClass().getName().contains("HwSeekBar")) return;
        float dp = sb.getResources().getDisplayMetrics().density;
        int minH = Math.round(42f * dp);
        if (sb.getMinimumHeight() < minH) {
            sb.setMinimumHeight(minH);
        }
        int pt = Math.max(sb.getPaddingTop(), Math.round(4f * dp));
        int pb = Math.max(sb.getPaddingBottom(), Math.round(6f * dp));
        if (sb.getPaddingTop() != pt || sb.getPaddingBottom() != pb) {
            sb.setPadding(sb.getPaddingLeft(), pt, sb.getPaddingRight(), pb);
        }
        if (sb.getTag(TAG_SLIDER_BOUND) instanceof Md3eSliderDrawable) {
            sb.invalidate();
            return;
        }
        Md3eSliderDrawable d = new Md3eSliderDrawable(sb);
        sb.setTag(TAG_SLIDER_BOUND, d);
        sb.setSplitTrack(false);
        sb.setProgressTintList(null);
        sb.setProgressBackgroundTintList(null);
        sb.setThumbTintList(null);
        sb.setProgressDrawable(d);
        ColorDrawable transparentThumb = new ColorDrawable(0);
        transparentThumb.setBounds(0, 0, 1, 1);
        sb.setThumb(transparentThumb);
        sb.setThumbOffset(0);
    }

    static void renderSlider(Canvas canvas, float left, float top, float right, float bottom,
            float frac, boolean enabled, boolean rtl, float dp, SystemPalette pal) {
        float availW = right - left;
        float availH = bottom - top;
        if (availW <= 8f * dp) return;

        float cy = top + availH * 0.5f;
        float handleW = 4f * dp;
        // Clean balanced handle height so it never crowds card top/bottom borders
        float handleH = Math.min(Math.max(22f * dp, availH - 6f * dp), 34f * dp);
        float trackH = Math.min(14f * dp, Math.max(10f * dp, handleH * 0.44f));
        float outerR = trackH * 0.5f;
        float innerR = 2f * dp;
        float gap = 5.5f * dp;

        float visualFrac = rtl ? (1f - frac) : frac;
        float handleMinX = left + handleW * 0.5f;
        float handleMaxX = right - handleW * 0.5f;
        float handleCx = handleMinX + (handleMaxX - handleMinX) * visualFrac;

        int activeCol = enabled ? pal.primary : withAlpha(pal.onSurface, 0.38f);
        int inactiveCol = enabled
                ? (pal.dark ? pal.surfaceContainerHighest : pal.secondaryContainer)
                : withAlpha(pal.onSurface, 0.12f);

        Paint fill = TL_FILL.get();
        RectF rect = TL_RECT.get();
        Path path = TL_PATH.get();

        float trackTop = cy - trackH * 0.5f;
        float trackBottom = cy + trackH * 0.5f;

        if (!rtl) {
            // Active track on left: [left .. handleCx - handleW/2 - gap]
            float actRight = handleCx - handleW * 0.5f - gap;
            if (actRight - left > 2f * dp) {
                fill.setColor(activeCol);
                rect.set(left, trackTop, actRight, trackBottom);
                path.rewind();
                path.addRoundRect(rect,
                        new float[]{outerR, outerR, innerR, innerR, innerR, innerR, outerR, outerR},
                        Path.Direction.CW);
                canvas.drawPath(path, fill);
            }
            // Inactive track on right: [handleCx + handleW/2 + gap .. right]
            float inactLeft = handleCx + handleW * 0.5f + gap;
            if (right - inactLeft > 2f * dp) {
                fill.setColor(inactiveCol);
                rect.set(inactLeft, trackTop, right, trackBottom);
                path.rewind();
                path.addRoundRect(rect,
                        new float[]{innerR, innerR, outerR, outerR, outerR, outerR, innerR, innerR},
                        Path.Direction.CW);
                canvas.drawPath(path, fill);

                // Stop indicator dot (4 dp diameter) near far right of inactive track
                float stopCx = right - outerR;
                if (stopCx - inactLeft > 4f * dp) {
                    fill.setColor(activeCol);
                    canvas.drawCircle(stopCx, cy, 2f * dp, fill);
                }
            }
        } else {
            // RTL mirrored
            float inactRight = handleCx - handleW * 0.5f - gap;
            if (inactRight - left > 2f * dp) {
                fill.setColor(inactiveCol);
                rect.set(left, trackTop, inactRight, trackBottom);
                path.rewind();
                path.addRoundRect(rect,
                        new float[]{outerR, outerR, innerR, innerR, innerR, innerR, outerR, outerR},
                        Path.Direction.CW);
                canvas.drawPath(path, fill);
                float stopCx = left + outerR;
                if (inactRight - stopCx > 4f * dp) {
                    fill.setColor(activeCol);
                    canvas.drawCircle(stopCx, cy, 2f * dp, fill);
                }
            }
            float actLeft = handleCx + handleW * 0.5f + gap;
            if (right - actLeft > 2f * dp) {
                fill.setColor(activeCol);
                rect.set(actLeft, trackTop, right, trackBottom);
                path.rewind();
                path.addRoundRect(rect,
                        new float[]{innerR, innerR, outerR, outerR, outerR, outerR, innerR, innerR},
                        Path.Direction.CW);
                canvas.drawPath(path, fill);
            }
        }

        // Tall vertical pill handle (4 x 44 dp)
        fill.setColor(activeCol);
        rect.set(handleCx - handleW * 0.5f, cy - handleH * 0.5f,
                handleCx + handleW * 0.5f, cy + handleH * 0.5f);
        canvas.drawRoundRect(rect, handleW * 0.5f, handleW * 0.5f, fill);
    }

    private static final class Md3eSliderDrawable extends Drawable {
        private final SeekBar sb;

        Md3eSliderDrawable(SeekBar sb) {
            this.sb = sb;
        }

        @Override
        public void draw(Canvas canvas) {
            SystemPalette pal = SystemPalette.forContext(sb.getContext());
            if (pal == null) return;
            Rect b = getBounds();
            if (b.width() <= 0) return;
            int min = sb.getMin();
            int max = sb.getMax();
            int range = Math.max(1, max - min);
            float frac = clamp01((sb.getProgress() - min) / (float) range);
            boolean rtl = sb.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float dp = sb.getResources().getDisplayMetrics().density;
            // Expand vertically to use SeekBar's full inner height for the 44 dp handle
            float viewH = Math.max(b.height(), sb.getHeight() - sb.getPaddingTop() - sb.getPaddingBottom());
            float cy = b.exactCenterY();
            renderSlider(canvas, b.left, cy - viewH * 0.5f, b.right, cy + viewH * 0.5f,
                    frac, sb.isEnabled(), rtl, dp, pal);
        }

        @Override
        protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static int lerpColor(int a, int b, float t) {
        float inv = 1f - t;
        int aa = Math.round(Color.alpha(a) * inv + Color.alpha(b) * t);
        int rr = Math.round(Color.red(a) * inv + Color.red(b) * t);
        int gg = Math.round(Color.green(a) * inv + Color.green(b) * t);
        int bb = Math.round(Color.blue(a) * inv + Color.blue(b) * t);
        return Color.argb(aa, rr, gg, bb);
    }

    private static int withAlpha(int color, float alphaFrac) {
        return (color & 0x00FFFFFF) | (Math.round(255f * clamp01(alphaFrac)) << 24);
    }

    private static int scaleAlpha(int color, float scale) {
        int a = Math.round(Color.alpha(color) * clamp01(scale));
        return (color & 0x00FFFFFF) | (a << 24);
    }
}
