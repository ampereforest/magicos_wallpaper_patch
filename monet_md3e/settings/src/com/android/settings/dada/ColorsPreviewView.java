package com.android.settings.dada;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.provider.Settings;
import android.view.View;

/**
 * Two side-by-side minimalist vector phone previews with ColorOS Colors corner radius
 * and exact centering between the "[<] Colors" header and the bottom sheet:
 * Left = Live Home Screen wallpaper + live icon style (Glory / Transparent Light / Dark).
 * Right = Live Settings preview (MD3e segmented cards & switches when ON, stock MagicOS when OFF).
 */
final class ColorsPreviewView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Path mClip = new Path();
    private final Path mRoundPath = new Path();
    private static final float PROFILE_ASPECT = 586f / 1301f;
    private static final int SOLID = 0, GLASS_LIGHT = 1, GLASS_DARK = 2;
    private static final int GLASS = 0x2D7D7D7D, DARK_TINT = 0x52000000, LIGHT_TINT = 0x73000000;
    private final Paint mPicture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float mDp;
    // Matches coloroscolors.png sleek phone corner proportion (~10.8% of phone width).
    static final float CORNER = 0.108f;
    private SystemPalette theme;
    private boolean themed;
    private Bitmap mWallpaper;
    private ColorsEngine.Palette mPalette;

    ColorsPreviewView(Context context) {
        super(context);
        mDp = context.getResources().getDisplayMetrics().density;
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeCap(Paint.Cap.ROUND);
        mStroke.setStrokeJoin(Paint.Join.ROUND);
    }

    void setTheme(SystemPalette palette, boolean enabled) {
        theme = palette;
        themed = enabled;
        invalidate();
    }

    void setWallpaper(Bitmap wallpaper) {
        mWallpaper = wallpaper;
        invalidate();
    }

    void setPalette(ColorsEngine.Palette palette) {
        mPalette = palette;
        invalidate();
    }

    private int iconStyle() {
        String style = Settings.Secure.getString(getContext().getContentResolver(), "icons");
        return "Transparent Light".equals(style) ? GLASS_LIGHT
                : "Transparent Dark".equals(style) ? GLASS_DARK : SOLID;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Math.round(380f * mDp);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mPalette == null) return;
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int[] tok = dark ? mPalette.dark : mPalette.light;

        float w = getWidth();
        float availTop = getPaddingTop();
        float availBottom = getHeight() - getPaddingBottom();
        float availH = Math.max(1f, availBottom - availTop);

        float padH = 18f * mDp;
        float gap = 16f * mDp;
        float padV = 18f * mDp;
        float maxPhoneW = (w - 2f * padH - gap) / 2f;
        float maxPhoneH = Math.max(1f, availH - 2f * padV);
        float phoneH = Math.min(maxPhoneH, maxPhoneW / PROFILE_ASPECT);
        float phoneW = phoneH * PROFILE_ASPECT;
        float totalW = 2f * phoneW + gap;
        float startX = (w - totalW) * 0.5f;
        float topY = availTop + (availH - phoneH) * 0.5f;

        int borderColor = dark ? 0xFFEAEAEF : 0xFF2B2B2E;
        float strokeW = 2.6f * mDp;
        float outerR = phoneW * CORNER;

        drawPhoneShell(canvas, startX, topY, phoneW, phoneH, outerR, strokeW, borderColor, tok, dark, true);
        drawPhoneShell(canvas, startX + phoneW + gap, topY, phoneW, phoneH, outerR, strokeW, borderColor, tok, dark, false);
    }

    private void drawPhoneShell(Canvas canvas, float x, float y, float w, float h, float radius,
            float strokeW, int borderColor, int[] tok, boolean dark, boolean isHome) {
        float inset = strokeW * 0.5f;
        mRect.set(x + inset, y + inset, x + w - inset, y + h - inset);

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(dark ? 0xFF141416 : 0xFFF7F7FA);
        canvas.drawRoundRect(mRect, radius, radius, mPaint);

        int save = canvas.save();
        mClip.reset();
        mClip.addRoundRect(mRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(mClip);

        if (isHome) {
            drawHomeScreenPreview(canvas, x, y, w, h, dark);
        } else {
            drawSettingsPreview(canvas, x, y, w, h, tok, dark);
        }
        canvas.restoreToCount(save);

        mRect.set(x + inset, y + inset, x + w - inset, y + h - inset);
        mStroke.setColor(borderColor);
        mStroke.setStrokeWidth(strokeW);
        canvas.drawRoundRect(mRect, radius, radius, mStroke);
    }

    private void drawHomeScreenPreview(Canvas canvas, float x, float y, float w, float h, boolean dark) {
        int style = iconStyle();
        int[] tok = style == GLASS_LIGHT || (style == SOLID && dark) ? mPalette.dark : mPalette.light;
        mPaint.setStyle(Paint.Style.FILL);
        if (mWallpaper != null) {
            float scale = Math.max(w / mWallpaper.getWidth(), h / mWallpaper.getHeight());
            float width = mWallpaper.getWidth() * scale, height = mWallpaper.getHeight() * scale;
            mRect.set(x + (w - width) / 2f, y + (h - height) / 2f, x + (w + width) / 2f, y + (h + height) / 2f);
            canvas.drawBitmap(mWallpaper, null, mRect, mPicture);
        } else {
            mPaint.setColor(dark ? 0xFF121214 : 0xFFE9EAEE);
            canvas.drawRect(x, y, x + w, y + h, mPaint);
        }

        mPaint.setColor(0xFF101012);
        canvas.drawCircle(x + w * 0.5f, y + 10f * mDp, 2.2f * mDp, mPaint);

        float pad = w * 0.10f;
        float widgetTop = y + h * 0.10f;
        float widgetH = h * 0.17f;
        mPaint.setColor(0xD9FFFFFF);
        float digitW = w * 0.12f, digitTop = widgetTop + widgetH * 0.12f;
        for (int i = 0; i < 4; i++) {
            float left = x + w * 0.5f + (i - 2) * digitW * 1.25f
                    + (i < 2 ? -1f : 1f) * digitW * 0.18f + digitW * 0.12f;
            mRect.set(left, digitTop, left + digitW, digitTop + widgetH * 0.76f);
            canvas.drawRoundRect(mRect, 4f * mDp, 4f * mDp, mPaint);
        }

        int cols = 4;
        int rows = 3;
        float gridTop = widgetTop + widgetH + h * 0.06f;
        float availW = w - 2f * pad;
        float cellGap = availW * 0.10f;
        float iconSize = (availW - (cols - 1) * cellGap) / cols;
        float iconR = iconSize * 0.28f;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                float ix = x + pad + c * (iconSize + cellGap);
                float iy = gridTop + r * (iconSize + cellGap * 1.35f);
                drawGloryIcon(canvas, ix, iy, iconSize, iconR, tok, idx, style);
            }
        }

        float dockH = iconSize + 10f * mDp;
        float dockBottom = y + h - 13f * mDp;
        float dockTop = dockBottom - dockH;
        mRect.set(x + pad * 0.72f, dockTop, x + w - pad * 0.72f, dockBottom);
        mPaint.setColor(dark ? 0x6628282E : 0x59FFFFFF);
        canvas.drawRoundRect(mRect, 12f * mDp, 12f * mDp, mPaint);

        float dockIconY = dockTop + (dockH - iconSize) * 0.5f;
        for (int c = 0; c < cols; c++) {
            float ix = x + pad + c * (iconSize + cellGap);
            drawGloryIcon(canvas, ix, dockIconY, iconSize, iconR, tok, 12 + c, style);
        }

        mPaint.setColor(dark ? 0x66FFFFFF : 0x44000000);
        float pillW = w * 0.34f;
        mRect.set(x + (w - pillW) * 0.5f, y + h - 6.5f * mDp, x + (w + pillW) * 0.5f, y + h - 4.2f * mDp);
        canvas.drawRoundRect(mRect, 2f * mDp, 2f * mDp, mPaint);
    }

    private void drawGloryIcon(Canvas canvas, float x, float y, float size, float radius,
            int[] tok, int kind, int style) {
        int glyphColor = tok[8];
        mPaint.setStyle(Paint.Style.FILL);
        int plate = tok[9];
        mRect.set(x, y, x + size, y + size);
        if (style != SOLID) {
            mPaint.setColor(GLASS);
            canvas.drawRoundRect(mRect, radius, radius, mPaint);
            plate = (plate & 0xFFFFFF) | (style == GLASS_LIGHT ? DARK_TINT : LIGHT_TINT);
        }
        mPaint.setColor(plate);
        canvas.drawRoundRect(mRect, radius, radius, mPaint);

        float cx = x + size * 0.5f;
        float cy = y + size * 0.5f;
        float r = size * 0.23f;
        mPaint.setColor(glyphColor);
        mStroke.setColor(glyphColor);
        mStroke.setStrokeWidth(Math.max(1.3f * mDp, size * 0.09f));

        switch (kind % 6) {
            case 0:
                canvas.drawCircle(cx, cy, r, mStroke);
                canvas.drawCircle(cx, cy, r * 0.42f, mPaint);
                break;
            case 1:
                mRect.set(cx - r, cy - r * 0.85f, cx + r, cy + r * 0.75f);
                canvas.drawRoundRect(mRect, r * 0.45f, r * 0.45f, mPaint);
                break;
            case 2:
                canvas.drawCircle(cx, cy, r, mStroke);
                canvas.drawLine(cx, cy, cx, cy - r * 0.55f, mStroke);
                canvas.drawLine(cx, cy, cx + r * 0.45f, cy + r * 0.15f, mStroke);
                break;
            case 3:
                float off = r * 0.52f;
                float dot = r * 0.36f;
                canvas.drawCircle(cx - off, cy - off, dot, mPaint);
                canvas.drawCircle(cx + off, cy - off, dot, mPaint);
                canvas.drawCircle(cx - off, cy + off, dot, mPaint);
                canvas.drawCircle(cx + off, cy + off, dot, mPaint);
                break;
            case 4:
                mRect.set(cx - r, cy - r * 0.85f, cx + r, cy + r * 0.85f);
                canvas.drawRoundRect(mRect, r * 0.3f, r * 0.3f, mStroke);
                canvas.drawLine(cx - r * 0.6f, cy - r * 0.2f, cx + r * 0.6f, cy - r * 0.2f, mStroke);
                break;
            default:
                Path p = new Path();
                p.moveTo(cx, cy - r);
                p.lineTo(cx + r * 0.85f, cy);
                p.lineTo(cx, cy + r);
                p.lineTo(cx - r * 0.85f, cy);
                p.close();
                canvas.drawPath(p, mPaint);
                break;
        }
    }

    private void drawSettingsPreview(Canvas canvas, float x, float y, float w, float h, int[] tok, boolean dark) {
        int primary = themed ? tok[0] : (theme != null ? theme.stockAccent : 0xFF007DFF);
        int badgeBg = themed ? tok[1] : (dark ? 0xFF2E3546 : 0xFFE6EEFF);
        int badgeFg = themed ? tok[2] : (theme != null ? theme.stockAccent : 0xFF007DFF);

        int pageBg = themed ? tok[5] : (theme != null ? theme.stockPage : (dark ? 0xFF000000 : 0xFFF1F3F5));
        int cardBg = themed ? (dark ? tok[6] : 0xFFFFFFFF) : (theme != null ? theme.stockCard : (dark ? 0xFF1E1E22 : 0xFFFFFFFF));
        int barMajor = dark ? 0xFF5A5A63 : 0xFFC8CBD3;
        int barMinor = dark ? 0xFF383840 : 0xFFE3E5EB;
        int divColor = dark ? 0xFF2B2B32 : 0xFFF0F1F5;

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(pageBg);
        canvas.drawRect(x, y, x + w, y + h, mPaint);

        mPaint.setColor(dark ? 0xFF2B2B30 : 0xFFD4D4DC);
        canvas.drawCircle(x + w * 0.5f, y + 10f * mDp, 2.2f * mDp, mPaint);

        float pad = w * 0.085f;
        float hdrY = y + h * 0.095f;
        mPaint.setColor(barMajor);
        mRect.set(x + pad, hdrY, x + pad + w * 0.34f, hdrY + 5.5f * mDp);
        canvas.drawRoundRect(mRect, 3f * mDp, 3f * mDp, mPaint);

        float c1Top = hdrY + 12f * mDp;
        float c1H = h * 0.24f;
        drawSettingsCard(canvas, x + pad, c1Top, w - 2f * pad, c1H, cardBg, divColor, barMajor, barMinor,
                primary, badgeBg, badgeFg, true, false);

        float subY = c1Top + c1H + 7.5f * mDp;
        mPaint.setColor(themed ? primary : barMajor);
        mRect.set(x + pad + 4f * mDp, subY, x + pad + w * 0.28f, subY + 4.0f * mDp);
        canvas.drawRoundRect(mRect, 2.0f * mDp, 2.0f * mDp, mPaint);

        float c2Top = subY + 8.5f * mDp;
        float c2H = h * 0.24f;
        drawSettingsCard(canvas, x + pad, c2Top, w - 2f * pad, c2H, cardBg, divColor, barMajor, barMinor,
                primary, badgeBg, badgeFg, false, false);

        float c3Top = c2Top + c2H + 7.5f * mDp;
        float c3H = h * 0.225f;
        drawSettingsCard(canvas, x + pad, c3Top, w - 2f * pad, c3H, cardBg, divColor, barMajor, barMinor,
                primary, badgeBg, badgeFg, true, true);

        mPaint.setColor(dark ? 0x66FFFFFF : 0x44000000);
        float pillW = w * 0.34f;
        mRect.set(x + (w - pillW) * 0.5f, y + h - 6.5f * mDp, x + (w + pillW) * 0.5f, y + h - 4.2f * mDp);
        canvas.drawRoundRect(mRect, 2f * mDp, 2f * mDp, mPaint);
    }

    private void drawSettingsCard(Canvas canvas, float x, float y, float w, float h,
            int cardBg, int divColor, int barMajor, int barMinor,
            int primary, int badgeBg, int badgeFg, boolean sw1, boolean sw2) {
        float rowH = h * 0.5f;
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(cardBg);
        if (themed) {
            // MD3e segmented mini-cards (1:1 crDroid style!)
            float outerR = 11f * mDp;
            float innerR = 2.5f * mDp;
            float gap = 1.6f * mDp;
            mRect.set(x, y, x + w, y + rowH - gap * 0.5f);
            mRoundPath.rewind();
            mRoundPath.addRoundRect(mRect, new float[]{outerR, outerR, outerR, outerR, innerR, innerR, innerR, innerR}, Path.Direction.CW);
            canvas.drawPath(mRoundPath, mPaint);

            mRect.set(x, y + rowH + gap * 0.5f, x + w, y + h);
            mRoundPath.rewind();
            mRoundPath.addRoundRect(mRect, new float[]{innerR, innerR, innerR, innerR, outerR, outerR, outerR, outerR}, Path.Direction.CW);
            canvas.drawPath(mRoundPath, mPaint);
        } else {
            mRect.set(x, y, x + w, y + h);
            canvas.drawRoundRect(mRect, 10f * mDp, 10f * mDp, mPaint);
            mPaint.setColor(divColor);
            canvas.drawRect(x + 10f * mDp, y + rowH - 0.5f * mDp, x + w - 10f * mDp, y + rowH + 0.5f * mDp, mPaint);
        }

        drawSettingsRow(canvas, x, y, w, rowH, primary, badgeBg, badgeFg, barMajor, barMinor, sw1, 0.42f, 0.56f);
        drawSettingsRow(canvas, x, y + rowH, w, rowH, primary, badgeBg, badgeFg, barMajor, barMinor, sw2, 0.34f, 0.48f);
    }

    private void drawSettingsRow(Canvas canvas, float x, float y, float w, float rowH,
            int primary, int badgeBg, int badgeFg, int barMajor, int barMinor,
            boolean hasSwitch, float w1, float w2) {
        float pad = 8f * mDp;
        float iconS = Math.min(rowH * 0.48f, 14f * mDp);
        float cy = y + rowH * 0.5f;
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(badgeBg);
        if (themed) {
            canvas.drawCircle(x + pad + iconS * 0.5f, cy, iconS * 0.5f, mPaint);
        } else {
            mRect.set(x + pad, cy - iconS * 0.5f, x + pad + iconS, cy + iconS * 0.5f);
            canvas.drawRoundRect(mRect, iconS * 0.30f, iconS * 0.30f, mPaint);
        }
        mPaint.setColor(badgeFg);
        canvas.drawCircle(x + pad + iconS * 0.5f, cy, iconS * 0.22f, mPaint);

        float textX = x + pad + iconS + 6f * mDp;
        mPaint.setColor(barMajor);
        mRect.set(textX, cy - 4.2f * mDp, textX + w * w1, cy - 0.4f * mDp);
        canvas.drawRoundRect(mRect, 2f * mDp, 2f * mDp, mPaint);

        mPaint.setColor(barMinor);
        mRect.set(textX, cy + 1.8f * mDp, textX + w * w2, cy + 4.4f * mDp);
        canvas.drawRoundRect(mRect, 1.3f * mDp, 1.3f * mDp, mPaint);

        if (hasSwitch) {
            float swW = 19f * mDp;
            float swH = 10.5f * mDp;
            float swX = x + w - pad - swW;
            mPaint.setColor(primary);
            mRect.set(swX, cy - swH * 0.5f, swX + swW, cy + swH * 0.5f);
            canvas.drawRoundRect(mRect, swH * 0.5f, swH * 0.5f, mPaint);
            mPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(swX + swW - swH * 0.5f, cy, swH * 0.38f, mPaint);
        }
    }
}
