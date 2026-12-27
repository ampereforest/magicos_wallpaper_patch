package com.dada.wallpaper;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Pixel-accurate MD3e Switch & Slider renderer for HnWallpaperEditor (Home screen & style + sub-pages).
 * Identical geometry & Monet token mapping as com.android.settings.dada.Md3eControls.
 */
public final class EditorMd3eControls {
    private static final int TAG_SLIDER_BOUND = 0x7F0A5D3F;
    private static final int TAG_HWBTN_STATE = 0x7F0A5D49;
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

    private EditorMd3eControls() {}

    /**
     * Hooked at top of HwButton.onDraw(Canvas) (classes2.dex).
     * Renders MagicUI primary CTA pills ("All themes", etc.) as authentic M3 Expressive
     * Monet-colored pill buttons with expressive corner morph (pill -> 14 dp rounded rect on press)
     * + spring press-scale feedback, while keeping wallpaper-overlay "Customize" pills untouched!
     */
    public static boolean drawHwButton(TextView btn, Canvas canvas) {
        if (btn == null || canvas == null) return false;
        EditorPalette pal = EditorPalette.forContext(btn.getContext());
        if (pal == null) return false;
        CharSequence txt = btn.getText();
        if (txt == null || txt.length() == 0) return false;
        String label = txt.toString();
        // Keep translucent glass "Customize" buttons sitting directly on lockscreen wallpaper previews untouched!
        if (label.equalsIgnoreCase("Customize")) return false;
        int w = btn.getWidth();
        int h = btn.getHeight();
        if (w <= 8 || h <= 8) return false;

        float dp = btn.getResources().getDisplayMetrics().density;
        HwBtnState st = ensureHwBtnState(btn);
        boolean primaryCta = label.equalsIgnoreCase("All themes") || label.equalsIgnoreCase("Apply")
                || Color.red(btn.getCurrentTextColor()) > 220;
        int bgCol = primaryCta ? pal.primary : pal.secondaryContainer;
        int fgCol = primaryCta ? pal.onPrimary : pal.onSecondaryContainer;
        if (st.press > 0.01f) {
            bgCol = lerpColor(bgCol, fgCol, st.press * 0.12f);
        }
        if (btn.getBackground() != null) {
            btn.setBackground(null);
        }
        if (btn.getCurrentTextColor() != fgCol) {
            btn.setTextColor(fgCol);
        }

        // Authentic M3 Expressive shape morph: full pill (h/2) -> 14 dp expressive rounded-rect when pressed!
        float pillR = h * 0.5f;
        float pressedR = Math.min(pillR, 14f * dp);
        float radius = pillR + (pressedR - pillR) * st.press;

        Paint fill = TL_FILL.get();
        fill.setColor(bgCol);
        RectF r = TL_RECT.get();
        r.set(0f, 0f, w, h);
        canvas.drawRoundRect(r, radius, radius, fill);
        return true;
    }

    private static HwBtnState ensureHwBtnState(TextView btn) {
        Object tag = btn.getTag(TAG_HWBTN_STATE);
        if (tag instanceof HwBtnState) return (HwBtnState) tag;
        HwBtnState st = new HwBtnState();
        btn.setTag(TAG_HWBTN_STATE, st);
        btn.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                st.animateTo(v, 1f, 120);
                v.animate().scaleX(0.955f).scaleY(0.955f).setDuration(120).start();
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                st.animateTo(v, 0f, 220);
                v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(new OvershootInterpolator(1.6f)).start();
            }
            return false;
        });
        return st;
    }

    private static final class HwBtnState {
        float press = 0f;
        ValueAnimator anim;

        void animateTo(View v, float target, long ms) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(press, target);
            anim.setDuration(ms);
            anim.addUpdateListener(a -> {
                press = (Float) a.getAnimatedValue();
                v.invalidate();
            });
            anim.start();
        }
    }

    public static boolean drawSwitch(Switch sw, Canvas canvas, float thumbPos) {
        if (sw == null || canvas == null) return false;
        EditorPalette pal = EditorPalette.forContext(sw.getContext());
        if (pal == null) return false;

        int w = sw.getWidth();
        int h = sw.getHeight();
        if (w <= 0 || h <= 0) return false;

        float dp = sw.getResources().getDisplayMetrics().density;
        float t = Float.isNaN(thumbPos) ? (sw.isChecked() ? 1f : 0f) : clamp01(thumbPos);
        boolean rtl = sw.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float visualT = rtl ? (1f - t) : t;
        boolean enabled = sw.isEnabled();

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

        int trackColor = lerpColor(pal.surfaceContainerHighest, pal.primary, t);
        if (!enabled) {
            trackColor = withAlpha(pal.onSurface, 0.12f);
        }
        fill.setColor(trackColor);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, trackR, trackR, fill);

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

    public static boolean drawSlider(SeekBar sb, Canvas canvas) {
        if (sb == null || canvas == null) return false;
        EditorPalette pal = EditorPalette.forContext(sb.getContext());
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

    static void stylePlainSeekBar(SeekBar sb, EditorPalette pal) {
        if (sb == null || pal == null) return;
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
            float frac, boolean enabled, boolean rtl, float dp, EditorPalette pal) {
        float availW = right - left;
        float availH = bottom - top;
        if (availW <= 8f * dp) return;

        float cy = top + availH * 0.5f;
        float handleW = 4f * dp;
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
            float inactLeft = handleCx + handleW * 0.5f + gap;
            if (right - inactLeft > 2f * dp) {
                fill.setColor(inactiveCol);
                rect.set(inactLeft, trackTop, right, trackBottom);
                path.rewind();
                path.addRoundRect(rect,
                        new float[]{innerR, innerR, outerR, outerR, outerR, outerR, innerR, innerR},
                        Path.Direction.CW);
                canvas.drawPath(path, fill);

                float stopCx = right - outerR;
                if (stopCx - inactLeft > 4f * dp) {
                    fill.setColor(activeCol);
                    canvas.drawCircle(stopCx, cy, 2f * dp, fill);
                }
            }
        } else {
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
            EditorPalette pal = EditorPalette.forContext(sb.getContext());
            if (pal == null) return;
            Rect b = getBounds();
            if (b.width() <= 0) return;
            int min = sb.getMin();
            int max = sb.getMax();
            int range = Math.max(1, max - min);
            float frac = clamp01((sb.getProgress() - min) / (float) range);
            boolean rtl = sb.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float dp = sb.getResources().getDisplayMetrics().density;
            float viewH = Math.max(b.height(), sb.getHeight() - sb.getPaddingTop() - sb.getPaddingBottom());
            float cy = b.exactCenterY();
            renderSlider(canvas, b.left, cy - viewH * 0.5f, b.right, cy + viewH * 0.5f,
                    frac, sb.isEnabled(), rtl, dp, pal);
        }

        @Override protected boolean onLevelChange(int level) { invalidateSelf(); return true; }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    private static int lerpColor(int a, int b, float t) {
        float inv = 1f - t;
        return Color.argb(
                Math.round(Color.alpha(a) * inv + Color.alpha(b) * t),
                Math.round(Color.red(a) * inv + Color.red(b) * t),
                Math.round(Color.green(a) * inv + Color.green(b) * t),
                Math.round(Color.blue(a) * inv + Color.blue(b) * t));
    }

    private static int withAlpha(int color, float alphaFrac) {
        return (color & 0x00FFFFFF) | (Math.round(255f * clamp01(alphaFrac)) << 24);
    }

    private static int scaleAlpha(int color, float scale) {
        return (color & 0x00FFFFFF) | (Math.round(Color.alpha(color) * clamp01(scale)) << 24);
    }
}
