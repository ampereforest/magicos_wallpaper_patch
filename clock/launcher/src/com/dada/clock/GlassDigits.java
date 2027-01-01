package com.dada.clock;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.hihonor.android.launcher.transparentmode.DecorationMgr;
import com.hihonor.plugin.launcher.decoration.IDecorationView;

/** The clock's digits as glass. The launcher treats this view like a transparent icon and keeps its material up to date. */
@SuppressLint("ViewConstructor")
public final class GlassDigits extends View implements IDecorationView {
    private static final int SHAPE_IS_PATH = 3;
    private static final int LIKE_ICONS = 1;

    private final TallClock clock;

    GlassDigits(TallClock clock) {
        super(clock.getContext());
        this.clock = clock;
    }

    /** Only the clock knows the place: it has to hold the digits during the whole movement. */
    void place(Rect place) {
        if (place.left == getLeft() && place.top == getTop() && place.right == getRight() && place.bottom == getBottom()) return;
        layout(place.left, place.top, place.right, place.bottom);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.translate(-getLeft(), -getTop());
        clock.drawGlass(canvas);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        DecorationMgr.getInstance().addDecorationView(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        DecorationMgr.getInstance().removeDecorationView(this);
        super.onDetachedFromWindow();
    }

    @Override
    public int getDecorationType() {
        return DecorationType.DYNAMIC_BLUR | DecorationType.HIGHLIGHT_EDGE;
    }

    @Override
    public int getBlurMaterialType() {
        return LIKE_ICONS;
    }

    @Override
    public int getGlassType() {
        return LIKE_ICONS;
    }

    @Override
    public int getHighlightEdgeType() {
        return HighlightEdgeType.TYPE_2;
    }

    @Override
    public int getClipType() {
        return SHAPE_IS_PATH;
    }

    @Override
    public Path getClipPath() {
        return new GlassPath(getContext(), clock.ink(), getWidth(), getHeight());
    }

    /** The launcher asks for it whenever it gives this view another material or takes it away. */
    @Override
    public Drawable getStaticBackground() {
        clock.materialChanged();
        return null;
    }

    @Override
    public void setStaticBackground(Drawable drawable) {}
}
