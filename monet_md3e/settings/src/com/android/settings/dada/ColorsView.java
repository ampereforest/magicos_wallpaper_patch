package com.android.settings.dada;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Revamped Phase 7.10.1 Colors UI:
 * - transparency329.png bottom sheet card (28 dp top corners, drag-handle pill, solid white Light / native dark Dark)
 * - Native MagicOS segmented pill tabs copied directly from Sound & haptics (HnTransparencyRadioGroup)
 * - MagicOS native font & medium weight (HwChinese-medium) matching the "[<] Colors" header
 * - Strictly centered phone preview with coloroscolors.png corner radius & live wallpaper/icon style
 */
final class ColorsView extends LinearLayout {
    private final SheetPager pager;
    private final HorizontalScrollView scroll;
    private final RadioGroup segmentedTabs;
    private final RadioButton colorsTab;
    private final RadioButton settingsTab;
    private final View handlePill;
    private final TextView applyLabel;
    private final Switch toggle;
    private final LinearLayout card;
    private final Activity owner;
    private final Typeface magicFont;
    private final float mDp;
    private final ColorsPreviewView mPreview;
    private final LinearLayout mRowsContainer;
    private final List<SwatchView> mSwatches = new ArrayList<>(11);
    private List<ColorsEngine.Palette> mPalettes;
    private int mSelected = 0;
    private int oldNav;
    private boolean oldContrast;
    private boolean syncingTab;
    private final int colorsTabId;
    private final int settingsTabId;
    private boolean md3eTabsBound;

    ColorsView(Context context) {
        super(context);
        mDp = context.getResources().getDisplayMetrics().density;
        magicFont = Typeface.create("HwChinese-medium", Typeface.NORMAL);
        setOrientation(VERTICAL);
        owner = (Activity) context;
        setClickable(true);

        // Top area: strictly centered dual phone preview
        mPreview = new ColorsPreviewView(context);
        mPreview.setClickable(true);
        addView(mPreview, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        // Bottom sheet card matching transparency329.png geometry (solid white Light / native dark Dark)
        card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setPadding(0, dp(10), 0, dp(22));
        card.setElevation(dp(6));
        card.setClipChildren(false);
        card.setClipToPadding(false);
        addView(card, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // Subtle centered top grabber handle pill (exact transparency329.png polish)
        handlePill = new View(context);
        LayoutParams handleLp = new LayoutParams(dp(38), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        card.addView(handlePill, handleLp);

        // Exact 1:1 native MagicOS glass segmented pill copied directly from Settings > Sound & haptics
        // (res/layout/sound_and_vibration_header_settings.xml = 0x7f0d0712, rg_viewpager = 0x7f0a0c6d).
        RadioGroup inflatedGroup = null;
        RadioButton leftBtn = null;
        RadioButton rightBtn = null;
        try {
            View header = android.view.LayoutInflater.from(context).inflate(0x7f0d0712, null);
            View rgView = header != null ? header.findViewById(0x7f0a0c6d) : null;
            if (rgView instanceof RadioGroup) {
                ViewGroup oldParent = (ViewGroup) rgView.getParent();
                if (oldParent != null) oldParent.removeView(rgView);
                RadioGroup rg = (RadioGroup) rgView;
                View b0 = rg.findViewById(0x7f0a0c09);
                View b1 = rg.findViewById(0x7f0a0c0a);
                if (b0 instanceof RadioButton && b1 instanceof RadioButton) {
                    inflatedGroup = rg;
                    leftBtn = (RadioButton) b0;
                    rightBtn = (RadioButton) b1;
                }
            }
        } catch (Throwable ignored) {}

        if (inflatedGroup != null) {
            segmentedTabs = inflatedGroup;
            colorsTab = leftBtn;
            settingsTab = rightBtn;
            colorsTabId = colorsTab.getId();
            settingsTabId = settingsTab.getId();
            // Ensure drag-halo child ($d, non-ViewGroup) stays at alpha=0f on cold start (zero doubling!)
            for (int i = 0; i < segmentedTabs.getChildCount(); i++) {
                View ch = segmentedTabs.getChildAt(i);
                if (ch != null && !(ch instanceof RadioButton) && !(ch instanceof ViewGroup)) {
                    ch.setAlpha(0f);
                }
            }
        } else {
            colorsTabId = View.generateViewId();
            settingsTabId = View.generateViewId();
            segmentedTabs = new RadioGroup(context) {
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    if (!Md3eControls.drawButtonGroup(this, canvas)) super.onDraw(canvas);
                }
            };
            segmentedTabs.setOrientation(HORIZONTAL);
            colorsTab = tab(context, colorsTabId);
            settingsTab = tab(context, settingsTabId);
        }
        colorsTab.setText("Wallpaper colors");
        settingsTab.setText("Settings");
        colorsTab.setSingleLine(true);
        settingsTab.setSingleLine(true);

        LayoutParams tabLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tabLp.setMarginStart(dp(16));
        tabLp.setMarginEnd(dp(16));
        tabLp.bottomMargin = dp(12);
        card.addView(segmentedTabs, tabLp);

        pager = new SheetPager(context);
        card.addView(pager, new LayoutParams(LayoutParams.MATCH_PARENT, dp(96)));

        scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(14), 0, dp(14), 0);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        pager.addView(scroll);

        mRowsContainer = new LinearLayout(context);
        mRowsContainer.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(mRowsContainer, new android.widget.FrameLayout.LayoutParams(-2, -1));

        LinearLayout row = new LinearLayout(context);
        row.setPaddingRelative(dp(24), 0, dp(24), 0);
        row.setGravity(Gravity.CENTER_VERTICAL);
        applyLabel = new TextView(context);
        applyLabel.setText("Apply to system apps (BETA)");
        applyLabel.setTextSize(16);
        applyLabel.setTypeface(magicFont);
        row.addView(applyLabel, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        toggle = new com.hihonor.uikit.phone.hwswitch.widget.HwSwitch(context);
        toggle.setContentDescription(applyLabel.getText());
        toggle.setChecked(SystemPalette.enabled(context));
        toggle.setOnClickListener(v -> {
            boolean want = toggle.isChecked();
            if (!Settings.Secure.putInt(context.getContentResolver(), SystemPalette.KEY, want ? 1 : 0)) {
                toggle.setChecked(SystemPalette.enabled(context));
                return;
            }
            SystemPalette.updateGlobal(context);
            updateTheme();
            SystemPalette.refresh();
        });
        row.setOnClickListener(v -> toggle.performClick());
        row.addView(toggle);
        pager.addView(row);

        boolean initialSettings = owner.getIntent().getBooleanExtra(SystemPalette.KEY, false);
        // Set initial checked radio button BEFORE attaching listener (matches SoundSettings.smali 1:1
        // so HnTransparencyRadioGroup.onLayout lays out the frosted glass pill cleanly on cold start).
        colorsTab.setChecked(!initialSettings);
        settingsTab.setChecked(initialSettings);
        pager.setPage(initialSettings, false);

        segmentedTabs.setOnCheckedChangeListener((group, checkedId) -> {
            if (syncingTab) return;
            showSettings(checkedId == settingsTabId, true);
        });

        updateTheme();
    }

    private RadioButton tab(Context context, int id) {
        RadioButton button = new RadioButton(context);
        button.setId(id);
        button.setButtonDrawable(null);
        button.setGravity(Gravity.CENTER);
        segmentedTabs.addView(button, new RadioGroup.LayoutParams(0, dp(40), 1));
        return button;
    }

    private void showSettings(boolean settings, boolean animate) {
        owner.getIntent().putExtra(SystemPalette.KEY, settings);
        syncingTab = true;
        RadioButton target = settings ? settingsTab : colorsTab;
        if (!target.isChecked()) {
            target.setChecked(true);
        }
        syncingTab = false;
        pager.setPage(settings, animate);
    }

    void updateTheme() {
        Context ctx = getContext();
        boolean dark = isDark(ctx);
        boolean on = toggle.isChecked();
        SystemPalette theme = new SystemPalette(ctx);

        int sheetSurface = on ? theme.card : (dark ? 0xFF1E1E22 : 0xFFFFFFFF);
        colorsTab.setText(on ? "Colors" : "Wallpaper colors");
        int pageSurface = on ? theme.page : (dark ? 0xFF000000 : 0xFFF1F3F5);
        int textColor = on ? theme.onSurface : (dark ? 0xFFF2F2F5 : 0xFF1A1A1D);

        GradientDrawable bg = new GradientDrawable();
        float r = dp(28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setColor(sheetSurface);
        card.setBackground(bg);

        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(2));
        pill.setColor(on
                ? ((theme.outline & 0x00FFFFFF) | 0x73000000)
                : (dark ? 0x40FFFFFF : 0x26000000));
        handlePill.setBackground(pill);

        if (on) {
            Md3eControls.bindButtonGroup(segmentedTabs, theme);
            md3eTabsBound = true;
        } else if (md3eTabsBound) {
            Md3eControls.unbindButtonGroup(segmentedTabs, dark);
            md3eTabsBound = false;
        }

        applyLabel.setTextColor(textColor);
        setBackgroundColor(pageSurface);
        mPreview.setTheme(theme, on);
        if (isAttachedToWindow()) {
            SystemPalette.applyWindowChrome(owner, pageSurface, sheetSurface, pageSurface);
            paintToolbar(owner.getWindow().getDecorView(), pageSurface);
        }
    }

    private void paintToolbar(View v, int color) {
        if (v == null || v == this) return;
        String cls = v.getClass().getSimpleName();
        if (cls.contains("HnBlurBasePattern") || cls.contains("HnBlurTopContainer")
                || cls.equals("HwToolbar") || cls.equals("Toolbar") || cls.equals("ActionBarContainer")
                || cls.contains("AppBarLayout") || cls.contains("CollapsingToolbar")) {
            SystemPalette.disableHonorBlur(v, color);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                paintToolbar(vg.getChildAt(i), color);
            }
        }
    }

    private void syncHeaderInset() {
        View decor = owner.getWindow().getDecorView();
        int[] myLoc = new int[2];
        getLocationInWindow(myLoc);
        int headerBottom = findHeaderBottom(decor);
        int topPad = Math.max(0, headerBottom - myLoc[1]);
        if (mPreview.getPaddingTop() != topPad) {
            mPreview.setPadding(0, topPad, 0, 0);
        }
    }

    private int findHeaderBottom(View v) {
        if (v == null || v == this || v.getVisibility() != VISIBLE) return 0;
        String cls = v.getClass().getSimpleName();
        if (cls.contains("Toolbar") || cls.equals("ActionBarContainer")) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            if (bottom > 0 && bottom < getResources().getDisplayMetrics().heightPixels / 3) {
                return bottom;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            int best = 0;
            for (int i = 0; i < vg.getChildCount(); i++) {
                best = Math.max(best, findHeaderBottom(vg.getChildAt(i)));
            }
            return best;
        }
        return 0;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Window window = owner.getWindow();
        oldNav = window.getNavigationBarColor();
        oldContrast = window.isNavigationBarContrastEnforced();
        window.setNavigationBarContrastEnforced(false);
        SystemPalette.updateGlobal(getContext());
        updateTheme();
        requestApplyInsets();
        post(this::syncHeaderInset);
    }

    @Override
    protected void onDetachedFromWindow() {
        pager.stop();
        owner.getWindow().setNavigationBarColor(oldNav);
        owner.getWindow().setNavigationBarContrastEnforced(oldContrast);
        super.onDetachedFromWindow();
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
        card.setPadding(0, dp(10), 0, dp(20) + bottom);
        post(this::syncHeaderInset);
        return insets;
    }

    private boolean pageSwipe;

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            pageSwipe = event.getY() < card.getTop() + pager.getTop();
        }
        return pageSwipe && pager.intercept(event, false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return pageSwipe ? pager.onTouchEvent(event) : super.onTouchEvent(event);
    }

    private final class SheetPager extends ViewGroup {
        private final int slop;
        private float startX, startY, origin, position;
        private long downTime;
        private boolean dragging;
        private android.animation.ValueAnimator motion;

        SheetPager(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, height);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l;
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).layout(0, 0, width, b - t);
            }
            translate(position);
        }

        void translate(float fraction) {
            position = Math.max(0f, Math.min(1f, fraction));
            int direction = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1;
            float distance = getWidth() * direction;
            getChildAt(0).setTranslationX(-distance * position);
            getChildAt(1).setTranslationX(distance * (1f - position));
        }

        void stop() {
            if (motion != null) motion.cancel();
        }

        void setPage(boolean settings, boolean animate) {
            stop();
            float end = settings ? 1f : 0f;
            getChildAt(0).setImportantForAccessibility(settings
                    ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            getChildAt(1).setImportantForAccessibility(settings
                    ? IMPORTANT_FOR_ACCESSIBILITY_AUTO : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if (!animate || getWidth() == 0 || position == end) {
                translate(end);
                return;
            }
            motion = android.animation.ValueAnimator.ofFloat(position, end);
            motion.setDuration(240);
            motion.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
            motion.addUpdateListener(a -> translate((Float) a.getAnimatedValue()));
            motion.start();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            return intercept(event, true);
        }

        boolean intercept(MotionEvent event, boolean fromRow) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = false;
                    startX = event.getX();
                    startY = event.getY();
                    downTime = event.getEventTime();
                    origin = position;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = startX - event.getX();
                    if (Math.abs(dx) <= slop || Math.abs(dx) <= Math.abs(startY - event.getY())) break;
                    if (fromRow && origin == 0f && scroll.canScrollHorizontally(dx > 0 ? 1 : -1)) break;
                    stop();
                    dragging = true;
                    return true;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!dragging) return true;
            float dx = (startX - event.getX()) * (getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1);
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                translate(origin + dx / Math.max(1, getWidth()));
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                boolean next = origin >= 0.5f;
                long elapsed = event.getEventTime() - downTime;
                if (event.getActionMasked() == MotionEvent.ACTION_UP
                        && (Math.abs(dx) > getWidth() * 0.25f || (elapsed < 300 && Math.abs(dx) > dp(42)))) {
                    next = dx > 0;
                }
                dragging = false;
                showSettings(next, true);
            }
            return true;
        }
    }

    void setWallpaper(android.graphics.Bitmap wallpaper) {
        mPreview.setWallpaper(wallpaper);
    }

    void bind(List<ColorsEngine.Palette> palettes, int selectedIndex) {
        int count = palettes.size() - 1;
        mPalettes = palettes;
        mSelected = selectedIndex;
        mPreview.setPalette(palettes.get(selectedIndex < 0 ? count : selectedIndex));
        mRowsContainer.removeAllViews();
        mSwatches.clear();

        Context ctx = getContext();
        for (int i = 0; i < count; i++) {
            final int pick = i;
            ColorsEngine.Palette palette = palettes.get(i);
            SwatchView swatch = new SwatchView(ctx, palette);
            swatch.setChecked(i == mSelected);
            swatch.setContentDescription(palette.isMonochrome() ? "Monochrome" : "Palette " + (i + 1));
            swatch.setOnClickListener(v -> select(pick));
            mSwatches.add(swatch);
            mRowsContainer.addView(swatch, new LayoutParams(dp(80), dp(80)));
        }
        if (selectedIndex >= 0 && selectedIndex < count) {
            scroll.post(() -> scroll.scrollTo(mSwatches.get(selectedIndex).getLeft()
                    - (scroll.getWidth() - dp(80)) / 2, 0));
        }
    }

    private void select(int index) {
        if (mPalettes == null || index < 0 || index >= mPalettes.size()) return;
        ColorsEngine.Palette chosen = mPalettes.get(index);
        if (!ColorsEngine.applyPalette(getContext(), chosen)) return;
        mSelected = index;
        mPreview.setPalette(chosen);
        for (int i = 0; i < mSwatches.size(); i++) {
            mSwatches.get(i).setChecked(i == index);
        }
    }

    private int dp(int v) {
        return Math.round(v * mDp);
    }

    private static boolean isDark(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Rounded square 3-sector multi-tone swatch matching phone preview corner proportion. */
    private static final class SwatchView extends View {
        private final ColorsEngine.Palette mPalette;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF mOval = new RectF();
        private final float mDp;
        private boolean mChecked;

        SwatchView(Context context, ColorsEngine.Palette palette) {
            super(context);
            mPalette = palette;
            mDp = context.getResources().getDisplayMetrics().density;
            mRing.setStyle(Paint.Style.STROKE);
            mRing.setStrokeCap(Paint.Cap.ROUND);
            mRing.setStrokeJoin(Paint.Join.ROUND);
            setClickable(true);
            setFocusable(true);
        }

        void setChecked(boolean checked) {
            if (mChecked != checked) {
                mChecked = checked;
                setSelected(checked);
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float outerR = Math.min(cx, cy) - 7f * mDp;
            if (outerR <= 0f) return;
            float innerR = mChecked ? outerR - 5f * mDp : outerR - 2.5f * mDp;
            boolean dark = isDark(getContext());
            mPaint.setStyle(Paint.Style.FILL);

            // Crisp rounded square matching ColorOS Colors & revised phone preview proportion
            float radius = outerR * 0.36f;
            float innerRadius = Math.max(4f * mDp, radius - 3f * mDp);
            mOval.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
            clip.rewind();
            clip.addRoundRect(mOval, innerRadius, innerRadius, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clip);
            mPaint.setColor(mPalette.swatch[0]);
            canvas.drawRect(mOval, mPaint);
            mPaint.setColor(mPalette.swatch[1]);
            canvas.drawRect(mOval.left, cy, cx, mOval.bottom, mPaint);
            mPaint.setColor(mPalette.swatch[2]);
            canvas.drawRect(cx, cy, mOval.right, mOval.bottom, mPaint);
            canvas.restoreToCount(save);

            if (mChecked) {
                int ringColor = mPalette.isMonochrome()
                        ? (dark ? 0xFFEAEAEA : 0xFF222222)
                        : mPalette.swatch[3];
                mRing.setColor(ringColor);
                mRing.setStrokeWidth(2.4f * mDp);
                canvas.drawRoundRect(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                        radius, radius, mRing);

                float badgeR = 10f * mDp;
                mPaint.setColor(dark ? 0xFF1F1F23 : 0xFFFFFFFF);
                canvas.drawCircle(cx, cy, badgeR, mPaint);

                mRing.setColor(ringColor);
                mRing.setStrokeWidth(2.2f * mDp);
                canvas.drawLine(cx - 4.2f * mDp, cy + 0.2f * mDp, cx - 1.2f * mDp, cy + 3.4f * mDp, mRing);
                canvas.drawLine(cx - 1.2f * mDp, cy + 3.4f * mDp, cx + 4.6f * mDp, cy - 3.2f * mDp, mRing);
            }
        }
    }
}
