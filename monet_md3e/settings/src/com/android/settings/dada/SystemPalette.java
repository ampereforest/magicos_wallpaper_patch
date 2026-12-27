package com.android.settings.dada;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.WeakHashMap;

/**
 * Phase 7.10.1 Zero-Delay, Zero-Loop Material Design 3 Expressive (MD3e) Theme Engine.
 * - ZERO OnGlobalLayoutListener! 100% bind-time (RecyclerView.Adapter.bindViewHolder)
 *   + native draw-time (HnCardDrawable, HwSwitch, HwSeekBar) + one-shot activity pass.
 * - Exact Android 16 / crDroid MD3e semantic tokens (android:color/system_*) & segmented card geometry.
 * - Seamless Monet canvas across toolbar, scrolling lists, and standalone cards in Light & Dark modes.
 * - Instant 100% revert to stock MagicOS when Apply to system apps is OFF.
 */
public final class SystemPalette implements Application.ActivityLifecycleCallbacks {
    static final String KEY = "dada_colors_system_apps";
    private static final int TAG_STYLED_PAL = 0x7F0A5D49;
    private static final WeakHashMap<Activity, Boolean> PAGES = new WeakHashMap<>();
    private static final java.util.HashMap<Class<?>, java.lang.reflect.Method> EXTRA_H_METHODS = new java.util.HashMap<>();
    private static volatile boolean sEnabled;
    private static volatile SystemPalette sLight;
    private static volatile SystemPalette sDark;
    private static volatile int sLastSeedHash;
    private static volatile SystemPalette sCurrentActive;

    private static final ThreadLocal<Paint> CARD_PAINT = ThreadLocal.withInitial(() -> {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        return p;
    });
    private static final ThreadLocal<RectF> CARD_RECT = ThreadLocal.withInitial(RectF::new);
    private static final ThreadLocal<Path> CARD_PATH = ThreadLocal.withInitial(Path::new);

    final boolean dark;
    final float dp;
    final int touch;
    final int page;
    final int card;
    final int searchBg;
    final int primary;
    final int onPrimary;
    final int primaryContainer;
    final int onPrimaryContainer;
    final int secondaryContainer;
    final int onSecondaryContainer;
    final int onSurface;
    final int onSurfaceVariant;
    final int outline;
    final int outlineVariant;
    final int surfaceContainerHigh;
    final int surfaceContainerHighest;
    final int badgeBg;
    final int badgeFg;
    final int stockPage;
    final int stockCard;
    final int stockAccent;
    final float[] radiiSingle;
    final float[] radiiTop;
    final float[] radiiMid;
    final float[] radiiBottom;
    final float halfGap;

    static boolean enabled(Context context) {
        return Settings.Secure.getInt(context.getContentResolver(), KEY, 0) == 1;
    }

    public static boolean isEnabled() {
        return sEnabled;
    }

    static void updateGlobal(Context context) {
        boolean en = enabled(context);
        int hash = sysColor(context, "system_accent1_500", 0) ^ (en ? 1 : 0);
        if (hash != sLastSeedHash) {
            sLastSeedHash = hash;
            sLight = null;
            sDark = null;
            Md3eIcons.clearCache();
        }
        sEnabled = en;
    }

    static SystemPalette forContext(Context context) {
        if (!sEnabled || context == null) return null;
        boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        SystemPalette cached = night ? sDark : sLight;
        if (cached != null) return cached;
        SystemPalette built = new SystemPalette(context);
        if (night) sDark = built; else sLight = built;
        return built;
    }

    private static int sysColor(Context c, String name, int fallback) {
        try {
            int id = c.getResources().getIdentifier(name, "color", "android");
            if (id != 0) return c.getColor(id);
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static int attr(Context context, int id, int fallback) {
        TypedValue value = new TypedValue();
        if (!context.getTheme().resolveAttribute(id, value, true)) return fallback;
        if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    SystemPalette(Context c) {
        dark = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dp = c.getResources().getDisplayMetrics().density;
        // Roomier crDroid/AOSP MD3e row height (~64 dp, matching 10_home_light.png!)
        touch = Math.round(64f * dp);

        stockPage = attr(c, android.R.attr.colorBackground,
                c.getColor(dark ? android.R.color.background_dark : android.R.color.background_light));
        stockCard = attr(c, android.R.attr.colorBackgroundFloating,
                c.getColor(dark ? android.R.color.background_dark : android.R.color.white));
        stockAccent = attr(c, android.R.attr.colorAccent, 0xFF007DFF);

        String mode = dark ? "_dark" : "_light";
        page = dark
                ? sysColor(c, "system_surface_dark", c.getColor(android.R.color.system_neutral1_900))
                : sysColor(c, "system_surface_container_light", c.getColor(android.R.color.system_neutral1_50));
        card = dark
                ? sysColor(c, "system_surface_container_high_dark", c.getColor(android.R.color.system_neutral1_800))
                : sysColor(c, "system_surface_container_lowest_light", c.getColor(android.R.color.system_neutral1_0));
        searchBg = dark
                ? sysColor(c, "system_surface_container_high_dark", card)
                : sysColor(c, "system_surface_container_lowest_light", card);

        primary = sysColor(c, "system_primary" + mode,
                c.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600));
        onPrimary = sysColor(c, "system_on_primary" + mode,
                c.getColor(dark ? android.R.color.system_accent1_800 : android.R.color.system_neutral1_0));
        primaryContainer = sysColor(c, "system_primary_container" + mode,
                c.getColor(dark ? android.R.color.system_accent1_700 : android.R.color.system_accent1_100));
        onPrimaryContainer = sysColor(c, "system_on_primary_container" + mode,
                c.getColor(dark ? android.R.color.system_accent1_100 : android.R.color.system_accent1_900));
        secondaryContainer = sysColor(c, "system_secondary_container" + mode,
                c.getColor(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100));
        onSecondaryContainer = sysColor(c, "system_on_secondary_container" + mode,
                c.getColor(dark ? android.R.color.system_accent2_100 : android.R.color.system_accent2_900));
        onSurface = sysColor(c, "system_on_surface" + mode,
                c.getColor(dark ? android.R.color.system_neutral1_100 : android.R.color.system_neutral1_900));
        onSurfaceVariant = sysColor(c, "system_on_surface_variant" + mode,
                c.getColor(dark ? android.R.color.system_neutral2_200 : android.R.color.system_neutral2_700));
        outline = sysColor(c, "system_outline" + mode,
                c.getColor(dark ? android.R.color.system_neutral2_400 : android.R.color.system_neutral2_500));
        outlineVariant = sysColor(c, "system_outline_variant" + mode,
                c.getColor(dark ? android.R.color.system_neutral2_700 : android.R.color.system_neutral2_200));
        surfaceContainerHigh = sysColor(c, "system_surface_container_high" + mode,
                c.getColor(dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral2_100));
        surfaceContainerHighest = sysColor(c, "system_surface_container_highest" + mode,
                c.getColor(dark ? android.R.color.system_neutral1_700 : android.R.color.system_neutral2_100));

        badgeBg = c.getColor(android.R.color.system_accent1_100);
        badgeFg = c.getColor(android.R.color.system_accent1_900);

        float outerR = 26f * dp;
        float innerR = 4f * dp;
        halfGap = 1.25f * dp;
        radiiSingle = new float[]{outerR, outerR, outerR, outerR, outerR, outerR, outerR, outerR};
        radiiTop = new float[]{outerR, outerR, outerR, outerR, innerR, innerR, innerR, innerR};
        radiiMid = new float[]{innerR, innerR, innerR, innerR, innerR, innerR, innerR, innerR};
        radiiBottom = new float[]{innerR, innerR, innerR, innerR, outerR, outerR, outerR, outerR};
    }

    public static void install(Application app) {
        updateGlobal(app);
        app.registerActivityLifecycleCallbacks(new SystemPalette(app));
    }

    static void refresh() {
        sLight = null;
        sDark = null;
        Md3eIcons.clearCache();
        for (Activity a : PAGES.keySet().toArray(new Activity[0])) {
            if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                a.recreate();
            }
        }
    }

    /**
     * Hooked directly in HnCardDrawable.draw(Canvas) (classes4.dex).
     * Draws exact crDroid / Android 16 MD3e segmented mini-cards (26 dp outer, 4 dp inner, 2.5 dp gap).
     */
    public static boolean drawCard(Drawable cardDrawable, Canvas canvas, int cardType, Drawable inner) {
        if (!sEnabled || canvas == null) return false;
        SystemPalette pal = sCurrentActive;
        if (pal == null) return false;

        Rect b = (inner != null && !inner.getBounds().isEmpty()) ? inner.getBounds() : cardDrawable.getBounds();
        if (b == null || b.width() <= 0 || b.height() <= 0) return false;

        float top = b.top;
        float bottom = b.bottom;
        float[] radii;
        switch (cardType) {
            case 1:
                bottom -= pal.halfGap;
                radii = pal.radiiTop;
                break;
            case 2:
                top += pal.halfGap;
                bottom -= pal.halfGap;
                radii = pal.radiiMid;
                break;
            case 3:
                top += pal.halfGap;
                radii = pal.radiiBottom;
                break;
            case 0:
            default:
                radii = pal.radiiSingle;
                break;
        }
        if (bottom <= top + 1f) return false;

        Paint p = CARD_PAINT.get();
        p.setColor(pal.card);
        RectF r = CARD_RECT.get();
        r.set(b.left, top, b.right, bottom);
        Path path = CARD_PATH.get();
        path.rewind();
        path.addRoundRect(r, radii, Path.Direction.CW);
        canvas.drawPath(path, p);
        return true;
    }

    /** Hooked synchronously at end of HnTopCardConfigAdapter.updateSelectionVisual()V (classes4.dex). */
    @SuppressWarnings("unchecked")
    public static void onTopCardSelectionUpdated(Object adapter) {
        if (!sEnabled || adapter == null) return;
        try {
            java.lang.reflect.Field fItems = adapter.getClass().getDeclaredField("mItemViews");
            fItems.setAccessible(true);
            java.util.List<View> items = (java.util.List<View>) fItems.get(adapter);
            if (items == null || items.isEmpty()) return;
            java.lang.reflect.Field fSel = adapter.getClass().getDeclaredField("mSelectedPosition");
            fSel.setAccessible(true);
            int sel = fSel.getInt(adapter);
            SystemPalette pal = forContext(items.get(0).getContext());
            if (pal == null) return;
            sCurrentActive = pal;
            for (int i = 0; i < items.size(); i++) {
                View tile = items.get(i);
                if (tile != null) {
                    applySoundModeTile(tile, i == sel, pal);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void applySoundModeTile(View v, boolean selected, SystemPalette pal) {
        if (v == null) return;
        if (Md3eIcons.isPreview(v)) {
            ImageView preview = (ImageView) v;
            preview.setImageTintList(null);
            preview.clearColorFilter();
            View frame = (View) preview.getParent();
            // Tint only the selected state of the stock outline drawable.
            frame.setBackgroundTintList(new ColorStateList(
                    new int[][] { {android.R.attr.state_selected}, {} },
                    new int[] {pal.primary, Color.TRANSPARENT}));
            return;
        }
        if (v instanceof ImageView) {
            Md3eIcons.styleSoundModeIcon((ImageView) v, selected, pal);
            return;
        }
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(selected ? pal.primary : pal.onSurfaceVariant);
            tv.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            String id = Md3eIcons.safeIdName(vg, vg.getId());
            if (id.contains("icon") || id.contains("frame") || id.contains("bg")) {
                for (int i = 0; i < vg.getChildCount(); i++) {
                    if (Md3eIcons.isPreview(vg.getChildAt(i))) {
                        applySoundModeTile(vg.getChildAt(i), selected, pal);
                        return;
                    }
                }
                vg.setBackground(null);
                vg.setBackgroundTintList(null);
                vg.setOutlineProvider(null);
                vg.setClipToOutline(false);
            }
            for (int i = 0; i < vg.getChildCount(); i++) {
                applySoundModeTile(vg.getChildAt(i), selected, pal);
            }
        }
    }

    /** Hooked synchronously in RecyclerView$Adapter.bindViewHolder (classes.dex). */
    public static void onBindItemView(View itemView) {
        if (!sEnabled || itemView == null) return;
        SystemPalette pal = forContext(itemView.getContext());
        if (pal == null) return;
        sCurrentActive = pal;
        if (itemView.getTag(TAG_STYLED_PAL) == pal) {
            // Fast path for recycled rows during scroll: only refresh dynamic icons/texts/seekbars (zero layout/drawable churn)
            refreshDynamicRowChildren(itemView, pal);
            return;
        }
        if (containsSearchView(itemView)) {
            itemView.setBackground(null);
            itemView.setElevation(0f);
        }
        styleSubtree(itemView, pal, true);
        itemView.setTag(TAG_STYLED_PAL, pal);
    }

    private static void refreshDynamicRowChildren(View v, SystemPalette pal) {
        if (v == null || v instanceof ColorsView || v.getVisibility() == View.GONE) return;
        if (v instanceof ImageView) {
            Md3eIcons.styleIconIfApplicable((ImageView) v, Md3eIcons.safeIdName(v, v.getId()), pal);
            return;
        }
        if (v instanceof SeekBar) {
            Md3eControls.stylePlainSeekBar((SeekBar) v, pal);
            return;
        }
        if (v instanceof TextView && !(v instanceof CompoundButton)) {
            styleTextView((TextView) v, Md3eIcons.safeIdName(v, v.getId()), v.getClass().getSimpleName(), pal);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                refreshDynamicRowChildren(vg.getChildAt(i), pal);
            }
        }
    }

    private static boolean containsSearchView(View v) {
        if (v == null) return false;
        String id = Md3eIcons.safeIdName(v, v.getId());
        String cls = v.getClass().getSimpleName();
        if (id.equals("search_view_container") || id.equals("search_view") || cls.equals("SearchView")) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsSearchView(vg.getChildAt(i))) return true;
            }
        }
        return false;
    }

    @Override
    public void onActivityCreated(Activity a, Bundle state) {
        PAGES.put(a, Boolean.TRUE);
        updateGlobal(a);
        SystemPalette pal = forContext(a);
        if (pal == null) return;
        sCurrentActive = pal;
        applyWindowChrome(a, pal);
    }

    @Override
    public void onActivityStarted(Activity a) {
        updateGlobal(a);
        SystemPalette pal = forContext(a);
        if (pal == null) return;
        sCurrentActive = pal;
        applyWindowChrome(a, pal);
        View decor = a.getWindow().getDecorView();
        styleSubtree(decor, pal, false);
        Runnable pass = () -> {
            if (!a.isFinishing() && !a.isDestroyed()) {
                SystemPalette p = forContext(a);
                if (p != null) {
                    sCurrentActive = p;
                    styleSubtree(decor, p, false);
                }
            }
        };
        decor.post(pass);
        // Single one-shot delayed pass (0 idle loop) for async-loaded Honor ID avatar & Sound mode caption
        decor.postDelayed(pass, 380L);
    }

    @Override
    public void onActivityResumed(Activity a) {
        updateGlobal(a);
        SystemPalette pal = forContext(a);
        if (pal != null) {
            sCurrentActive = pal;
            applyWindowChrome(a, pal);
        }
    }

    private static void applyWindowChrome(Activity a, SystemPalette pal) {
        applyWindowChrome(a, pal.page, pal.page, pal.page);
    }

    static void applyWindowChrome(Activity a, int statusColor, int navColor, int bgColor) {
        Window w = a.getWindow();
        if (w == null) return;
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarContrastEnforced(false);
        w.setNavigationBarContrastEnforced(false);
        w.setStatusBarColor(statusColor);
        w.setNavigationBarColor(navColor);
        w.setBackgroundDrawable(new ColorDrawable(bgColor));
    }

    private static int getTopExtraHeight(View view) {
        if (view == null) return 0;
        Class<?> cls = view.getClass();
        java.lang.reflect.Method m;
        synchronized (EXTRA_H_METHODS) {
            if (!EXTRA_H_METHODS.containsKey(cls)) {
                java.lang.reflect.Method found = null;
                for (Class<?> c = cls; c != null && c != View.class; c = c.getSuperclass()) {
                    try {
                        found = c.getDeclaredMethod("getExtraHeight");
                        found.setAccessible(true);
                        break;
                    } catch (Throwable ignored) {}
                }
                EXTRA_H_METHODS.put(cls, found);
            }
            m = EXTRA_H_METHODS.get(cls);
        }
        if (m == null) return 0;
        try {
            Object val = m.invoke(view);
            return val instanceof Integer ? Math.max(0, (Integer) val) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // Preserve HnGradientBlurTopContainer's extra bottom skirt (getExtraHeight()) as transparent inset
    // so the solid Monet toolbar NEVER clips the top of the first card on any sub-page!
    public static Drawable topBackground(View view, Drawable stock) {
        if (!sEnabled || view == null) return null;
        SystemPalette pal = forContext(view.getContext());
        if (pal == null) return null;
        int extra = getTopExtraHeight(view);
        if (extra > 0) {
            return new android.graphics.drawable.InsetDrawable(new ColorDrawable(pal.page), 0, 0, 0, extra);
        }
        if (stock instanceof ColorDrawable && ((ColorDrawable) stock).getColor() == pal.page) return stock;
        return new ColorDrawable(pal.page);
    }

    public static int topMask(int stock) {
        SystemPalette pal = sCurrentActive;
        return sEnabled && pal != null ? pal.page : stock;
    }

    static void disableHonorBlur(View v, int solidBg) {
        if (v == null) return;
        String cls = v.getClass().getSimpleName();
        if ((cls.contains("HnBlurBasePattern") || cls.contains("HnBlurTopPattern"))) {
            try { v.getClass().getMethod("setTopBlurEnabled", boolean.class).invoke(v, false); } catch (Throwable ignored) {}
            try { v.getClass().getMethod("setTopBlurMaskColor", int.class).invoke(v, solidBg); } catch (Throwable ignored) {}
            try { v.getClass().getMethod("setTopOriginalBackground", Drawable.class).invoke(v, new ColorDrawable(solidBg)); } catch (Throwable ignored) {}
            v.setBackgroundColor(solidBg);
        } else if (cls.contains("BlurTopContainer")) {
            int extra = getTopExtraHeight(v);
            Drawable bg = extra > 0
                    ? new android.graphics.drawable.InsetDrawable(new ColorDrawable(solidBg), 0, 0, 0, extra)
                    : new ColorDrawable(solidBg);
            v.setBackground(bg);
            v.setElevation(0f);
            v.setTranslationZ(0f);
            v.setForeground(null);
        } else if (cls.equals("HwToolbar")) {
            try { v.getClass().getMethod("setViewBlurEnable", boolean.class).invoke(v, false); } catch (Throwable ignored) {}
            v.setBackgroundColor(solidBg);
            v.setElevation(0f);
        } else if (cls.equals("Toolbar") || cls.equals("ActionBarContainer")
                || cls.contains("AppBarLayout") || cls.contains("CollapsingToolbar")) {
            v.setBackgroundColor(solidBg);
            v.setElevation(0f);
        }
    }

    private static void styleSubtree(View v, SystemPalette pal, boolean insideRow) {
        if (v == null || v instanceof ColorsView || v.getVisibility() == View.GONE) return;

        String id = Md3eIcons.safeIdName(v, v.getId());
        String cls = v.getClass().getSimpleName();

        // The fixed app bar overlaps the first preference when its tab strip is taller.
        if (id.equals("sound_settings_top_card") || id.equals("sound_settings_top_card_land")) {
            int inset = Math.round(16f * pal.dp);
            if (v.getPaddingTop() < inset) {
                v.setPaddingRelative(v.getPaddingStart(), inset, v.getPaddingEnd(), v.getPaddingBottom());
            }
        }

        // 1. Search bar: NEVER draw a full-width background on SearchView or its outer wrapper!
        //    Put ONE SINGLE crisp MD3e 28 dp pill ONLY on the inner search plate (exact 16 dp margins)!
        if (id.equals("search_view_container") || id.equals("search_layout")) {
            v.setBackground(null);
            v.setElevation(0f);
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    styleSubtree(vg.getChildAt(i), pal, insideRow);
                }
            }
            return;
        }
        if (id.equals("search_view") || cls.equals("SearchView") || id.contains("hwsearchview_search_bar")) {
            styleSearchCapsule(v, pal);
            return;
        }

        // 2. Roomy crDroid/AOSP MD3e row height (~64 dp) & consistent vertical padding on list rows
        if (insideRow && v.isClickable() && !(v instanceof Button) && !(v instanceof CompoundButton)
                && !(v instanceof ImageView) && !(v instanceof TextView)) {
            if (v.getMinimumHeight() < pal.touch) {
                v.setMinimumHeight(pal.touch);
            }
        }

        // 3. Seamless Monet canvas on Toolbars, AppBars, Honor Blur containers, status bar scrims, RecyclerViews & ScrollViews
        //    (NEVER overwrite ImageButton / back button / action icon backgrounds!)
        if (!(v instanceof ImageButton) && !(v instanceof ImageView) && !(v instanceof Button)) {
            if ((cls.contains("HnBlurBasePattern") || cls.contains("HnBlurTopPattern")) || cls.contains("BlurTopContainer") || id.equals("content_header_container")
                    || cls.equals("HwToolbar") || cls.equals("Toolbar") || cls.equals("ActionBarContainer")
                    || cls.contains("AppBarLayout") || cls.contains("CollapsingToolbar")) {
                disableHonorBlur(v, pal.page);
            } else if (id.equals("hn_blur_top_view") || id.equals("hn_blur_top_container")
                    || id.contains("status_bar") || id.contains("statusbar") || cls.contains("StatusBar")
                    || cls.contains("RecyclerView") || cls.contains("ScrollView")
                    || cls.equals("CoordinatorLayout") || cls.contains("ViewPager")
                    || id.equals("action_bar_container") || id.equals("content_parent")
                    || id.equals("main_content") || id.equals("settings_homepage_container")
                    || id.equals("list_container")) {
                v.setBackgroundColor(pal.page);
            }
        }

        // 4. Sound & haptics segmented tabs (HnTransparencyRadioGroup) -> Authentic MD3e Connected Button Group
        //    (ColorsView is skipped at top of styleSubtree, so Colors keeps its native soundhaptics291.png pill!)
        if (v instanceof RadioGroup) {
            if (v.getParent() instanceof View) {
                View parent = (View) v.getParent();
                if (!parent.getClass().getSimpleName().contains("ColorsView")) {
                    parent.setBackgroundColor(pal.page);
                }
            }
            Md3eControls.bindButtonGroup((RadioGroup) v, pal);
        }

        // 5. Standalone non-HnCardDrawable rounded cards (HwCardView inside HnTopCardViewLayout,
        //    AI Call Assistant rec_card, Sound/Display/Users/WLAN/Bluetooth/Scene mode top cards)
        if (v instanceof ViewGroup && !(v instanceof RadioGroup) && !Md3eIcons.isInsideSearchOrToolbar(v)) {
            Drawable bg = v.getBackground();
            if (cls.contains("HnTopCardViewLayout")) {
                // Unify HnTopCardViewLayout's mCornerRadius to exact 26 dp MD3e card geometry & disable
                // dynamic squircle/octagon icon clipping (fixes Scene mode big card & hero icon corners!).
                v.setBackground(null);
                try {
                    java.lang.reflect.Field fR = v.getClass().getDeclaredField("mCornerRadius");
                    fR.setAccessible(true);
                    fR.setFloat(v, 26f * pal.dp);
                    java.lang.reflect.Field fDyn = v.getClass().getDeclaredField("mIsIconNeedDynamicCorner");
                    fDyn.setAccessible(true);
                    fDyn.setBoolean(v, false);
                    java.lang.reflect.Method mClip = v.getClass().getDeclaredMethod("applyCornerRadiusClip");
                    mClip.setAccessible(true);
                    mClip.invoke(v);
                } catch (Throwable ignored) {}
                try {
                    java.lang.reflect.Field fCfg = v.getClass().getDeclaredField("mConfigAdapter");
                    fCfg.setAccessible(true);
                    Object cfg = fCfg.get(v);
                    if (cfg != null) onTopCardSelectionUpdated(cfg);
                } catch (Throwable ignored) {}
            } else if (id.contains("rec_card") || hasDirectRecCardChild((ViewGroup) v)) {
                // AI Call Assistant uses magic_rec_card_background (LayerDrawable with smaller ~16 dp radius).
                // Replace with our exact 26 dp single-card MD3e radius + warm Monet card fill!
                if (bg != null && !bg.getClass().getSimpleName().equals("HnCardDrawable")) {
                    GradientDrawable cardBg = new GradientDrawable();
                    cardBg.setCornerRadius(26f * pal.dp);
                    cardBg.setColor(pal.card);
                    v.setBackground(cardBg);
                }
            } else if (cls.contains("CardView")) {
                int w = v.getWidth();
                int lpW = v.getLayoutParams() != null ? v.getLayoutParams().width : 0;
                if (w == 0 || w > Math.round(120f * pal.dp) || lpW == ViewGroup.LayoutParams.MATCH_PARENT) {
                    try {
                        v.getClass().getMethod("setCardBackgroundColor", int.class).invoke(v, pal.card);
                    } catch (Throwable ignored) {}
                    try {
                        v.getClass().getMethod("setRadius", float.class).invoke(v, 26f * pal.dp);
                    } catch (Throwable ignored) {}
                }
            } else if (id.equals("sound_settings_top_card") || id.equals("sound_settings_top_card_land")) {
                GradientDrawable cardBg = new GradientDrawable();
                cardBg.setCornerRadius(26f * pal.dp);
                cardBg.setColor(pal.card);
                int insetH = Math.round(16f * pal.dp);
                v.setBackground(new android.graphics.drawable.InsetDrawable(cardBg, insetH, 0, insetH, 0));
            } else if (id.contains("header_card") || id.contains("scene_header")) {
                GradientDrawable cardBg = new GradientDrawable();
                cardBg.setCornerRadius(26f * pal.dp);
                cardBg.setColor(pal.card);
                v.setBackground(cardBg);
            } else if (bg != null && !bg.getClass().getSimpleName().equals("HnCardDrawable")
                    && !(bg instanceof ColorDrawable)) {
                if (bg instanceof GradientDrawable) {
                    int w = v.getWidth();
                    int lpW = v.getLayoutParams() != null ? v.getLayoutParams().width : 0;
                    if (w > Math.round(180f * pal.dp) || lpW == ViewGroup.LayoutParams.MATCH_PARENT) {
                        v.setBackgroundTintList(ColorStateList.valueOf(pal.card));
                    }
                } else if (bg instanceof android.graphics.drawable.LayerDrawable && insideRow) {
                    int w = v.getWidth();
                    int lpW = v.getLayoutParams() != null ? v.getLayoutParams().width : 0;
                    if (w > Math.round(180f * pal.dp) || lpW == ViewGroup.LayoutParams.MATCH_PARENT) {
                        GradientDrawable cardBg = new GradientDrawable();
                        cardBg.setCornerRadius(26f * pal.dp);
                        cardBg.setColor(pal.card);
                        v.setBackground(cardBg);
                    }
                }
            }
        }

        // 6. Controls, text, icons, dividers, and neutral gray canvas ColorDrawables
        if (v instanceof SeekBar) {
            Md3eControls.stylePlainSeekBar((SeekBar) v, pal);
        } else if (v instanceof Button && !(v instanceof CompoundButton)) {
            stylePrimaryButton((Button) v, pal);
        } else if (v instanceof TextView && !(v instanceof CompoundButton)) {
            styleTextView((TextView) v, id, cls, pal);
        } else if (v instanceof ImageView) {
            Md3eIcons.styleIconIfApplicable((ImageView) v, id, pal);
        } else if (id.contains("divider") || id.contains("separator") || id.equals("line")) {
            int h = v.getHeight();
            int lpH = v.getLayoutParams() != null ? v.getLayoutParams().height : 0;
            int effH = h > 0 ? h : lpH;
            // ONLY color genuine 1-3 dp hairlines that already had a visible background;
            // NEVER paint tall 16 dp transparent spacer views (fixes Language & region brown bands!)
            if (effH > 0 && effH <= Math.round(3f * pal.dp) && v.getBackground() != null) {
                v.setBackgroundColor(pal.outlineVariant);
            }
        } else if (!insideRow && !(v instanceof RadioGroup)) {
            Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable) {
                int col = ((ColorDrawable) bg).getColor();
                if (Color.alpha(col) == 255) {
                    if (isStockCanvasColor(col, pal)) {
                        v.setBackgroundColor(pal.page);
                    } else if (col == pal.stockCard && !isWindowDecorRoot(v)) {
                        v.setBackgroundColor(pal.card);
                    }
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleSubtree(vg.getChildAt(i), pal, insideRow);
            }
        }
    }

    private static boolean hasDirectRecCardChild(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (Md3eIcons.safeIdName(c, c.getId()).contains("rec_card")) return true;
        }
        return false;
    }

    private static boolean isWindowDecorRoot(View v) {
        String cls = v.getClass().getSimpleName();
        return cls.equals("DecorView") || cls.equals("FitWindowsLinearLayout") || v.getId() == android.R.id.content;
    }

    /** Matches MagicOS's stock page canvas colors (#F1F3F5/#F2F3F5/#F5F5F5 Light, #000000/#0D0D0F Dark). */
    private static boolean isStockCanvasColor(int col, SystemPalette pal) {
        if (col == pal.stockPage) return true;
        int r = Color.red(col), g = Color.green(col), b = Color.blue(col);
        int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
        if (chroma > 14) return false;
        if (!pal.dark) {
            // Neutral off-white / MagicOS gray canvas (#E8E8E8 .. #F9F9F9, excluding pure #FFFFFF cards)
            return r >= 230 && g >= 230 && b >= 230 && !(r == 255 && g == 255 && b == 255);
        } else {
            // Pure black / near-black canvas (#000000 .. #161618)
            return r <= 22 && g <= 22 && b <= 22;
        }
    }

    private static void styleSearchCapsule(View searchRoot, SystemPalette pal) {
        // Clear outer SearchView background & elevation so ZERO wide overlay ever appears behind the pill!
        searchRoot.setBackground(null);
        searchRoot.setElevation(0f);
        View targetPlate = findSearchPlate(searchRoot);
        styleSearchChildren(searchRoot, pal, targetPlate);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(28f * pal.dp);
        pill.setColor(pal.searchBg);
        if (targetPlate != null) {
            targetPlate.setBackground(pill);
            targetPlate.setElevation(0f);
        } else {
            // Fallback: inset 16 dp horizontally so it still aligns flush with all cards below
            int insetH = Math.round(16f * pal.dp);
            searchRoot.setBackground(new android.graphics.drawable.InsetDrawable(pill, insetH, 0, insetH, 0));
        }
    }

    private static View findSearchPlate(View v) {
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup vg = (ViewGroup) v;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            String cid = Md3eIcons.safeIdName(c, c.getId());
            if (cid.equals("search_plate") || cid.equals("search_edit_frame") || cid.equals("hwsearchview_search_plate")) {
                return c;
            }
            View deeper = findSearchPlate(c);
            if (deeper != null) return deeper;
        }
        return null;
    }

    private static void styleSearchChildren(View v, SystemPalette pal, View keepPlate) {
        if (v instanceof ImageView) {
            Md3eIcons.styleSearchIcon((ImageView) v, pal);
        } else if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(pal.onSurface);
            tv.setHintTextColor(pal.onSurfaceVariant);
            tv.setBackground(null);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child != keepPlate) {
                    child.setBackground(null);
                    child.setElevation(0f);
                }
                styleSearchChildren(child, pal, keepPlate);
            }
        }
    }

    private static void stylePrimaryButton(Button btn, SystemPalette pal) {
        Drawable bg = btn.getBackground();
        if (bg == null) return;
        if (isHonorBlue(btn.getCurrentTextColor())) {
            btn.setTextColor(pal.primary);
            return;
        }
        int tc = btn.getCurrentTextColor();
        if (Color.red(tc) > 220 && Color.green(tc) > 220 && Color.blue(tc) > 220) {
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(24f * pal.dp);
            pill.setColor(pal.primary);
            btn.setBackground(pill);
            btn.setTextColor(pal.onPrimary);
        }
    }

    private static void styleTextView(TextView tv, String id, String cls, SystemPalette pal) {
        if (id.contains("category") || cls.contains("Category")) {
            tv.setTextColor(pal.primary);
            return;
        }
        if (isHonorBlue(tv.getCurrentTextColor())) {
            tv.setTextColor(pal.primary);
        }
    }

    static boolean isHonorBlue(int color) {
        int a = Color.alpha(color);
        if (a < 120) return false;
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        return b > 190 && b - r > 80 && g < 185;
    }

    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
    @Override public void onActivityDestroyed(Activity a) { PAGES.remove(a); }
}
