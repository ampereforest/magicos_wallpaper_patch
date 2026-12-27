package com.dada.wallpaper;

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
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Phase 7.10.1 Zero-Delay, Zero-Loop MD3e Theme Engine for HnWallpaperEditor (Home screen & style + sub-pages).
 * Shares the exact Settings.Secure "dada_colors_system_apps" switch and Android 16 / crDroid MD3e tokens.
 * Strictly scopes to Settings-style activities (ThemeSettingsActivity, ThemeMoreCustomActivity,
 * ThemeLockSettingsActivity, SettingsActivity, AboutActivity, etc.) so full-screen wallpaper/theme
 * editors and live previews stay 100% untouched.
 */
public final class EditorPalette implements Application.ActivityLifecycleCallbacks {
    static final String KEY = "dada_colors_system_apps";
    private static final int TAG_STYLED_PAL = 0x7F0A5D4A;
    private static final java.util.HashMap<Class<?>, java.lang.reflect.Method> EXTRA_H_METHODS = new java.util.HashMap<>();
    private static volatile boolean sEnabled;
    private static volatile EditorPalette sLight;
    private static volatile EditorPalette sDark;
    private static volatile int sLastSeedHash;
    private static volatile EditorPalette sCurrentActive;
    private static volatile boolean sActiveActivityThemeable;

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
    final int surfaceContainerHighest;
    final int badgeBg;
    final int badgeFg;
    final int stockPage;
    final int stockCard;
    final float[] radiiSingle;
    final float[] radiiTop;
    final float[] radiiMid;
    final float[] radiiBottom;
    final float halfGap;

    public static boolean isEnabled() {
        return sEnabled && sActiveActivityThemeable;
    }

    static boolean enabled(Context context) {
        return Settings.Secure.getInt(context.getContentResolver(), KEY, 0) == 1;
    }

    static boolean isThemeableActivity(Activity a) {
        if (a == null) return false;
        String name = a.getClass().getName();
        if (name.contains("Editor") || name.contains("Preview") || name.contains("Crop")
                || name.contains("Picker") || name.contains("Magazine") || name.contains("WallpaperDialog")
                || name.contains("Welcome") || name.contains("Widget")
                || name.endsWith(".Wallpaper")) {
            return false;
        }
        return name.contains("Settings") || name.contains("MoreCustom") || name.contains("About")
                || name.contains("ExpandBusiness") || name.contains("Agreement")
                || name.contains("Transparency") || name.contains("Style");
    }

    static void updateGlobal(Context context) {
        boolean en = enabled(context);
        int hash = sysColor(context, "system_accent1_500", 0) ^ (en ? 1 : 0);
        if (hash != sLastSeedHash) {
            sLastSeedHash = hash;
            sLight = null;
            sDark = null;
            EditorMd3eIcons.clearCache();
        }
        sEnabled = en;
    }

    static EditorPalette forContext(Context context) {
        if (!sEnabled || !sActiveActivityThemeable || context == null) return null;
        boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        EditorPalette cached = night ? sDark : sLight;
        if (cached != null) return cached;
        EditorPalette built = new EditorPalette(context);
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

    EditorPalette(Context c) {
        dark = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dp = c.getResources().getDisplayMetrics().density;
        touch = Math.round(64f * dp);

        stockPage = attr(c, android.R.attr.colorBackground,
                c.getColor(dark ? android.R.color.background_dark : android.R.color.background_light));
        stockCard = attr(c, android.R.attr.colorBackgroundFloating,
                c.getColor(dark ? android.R.color.background_dark : android.R.color.white));

        String mode = dark ? "_dark" : "_light";
        page = dark
                ? sysColor(c, "system_surface_dark", c.getColor(android.R.color.system_neutral1_900))
                : sysColor(c, "system_surface_container_light", c.getColor(android.R.color.system_neutral1_50));
        card = dark
                ? sysColor(c, "system_surface_container_high_dark", c.getColor(android.R.color.system_neutral1_800))
                : sysColor(c, "system_surface_container_lowest_light", c.getColor(android.R.color.system_neutral1_0));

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
        app.registerActivityLifecycleCallbacks(new EditorPalette(app));
    }

    /** Hooked in HnCardDrawable.draw(Canvas) (classes2.dex): exact crDroid 26/4/2.5 dp segmented cards. */
    public static boolean drawCard(Drawable cardDrawable, Canvas canvas, int cardType, Drawable inner) {
        if (!sEnabled || !sActiveActivityThemeable || canvas == null) return false;
        EditorPalette pal = sCurrentActive;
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

    /** Hooked synchronously in RecyclerView bind (classes.dex g1.smali) for ZERO scroll delay. */
    public static void onBindItemView(View itemView) {
        if (!sEnabled || !sActiveActivityThemeable || itemView == null) return;
        EditorPalette pal = forContext(itemView.getContext());
        if (pal == null) return;
        sCurrentActive = pal;
        if (itemView.getTag(TAG_STYLED_PAL) == pal) return;
        styleSubtree(itemView, pal, true);
        itemView.setTag(TAG_STYLED_PAL, pal);
    }

    @Override
    public void onActivityCreated(Activity a, Bundle state) {
        updateGlobal(a);
        sActiveActivityThemeable = isThemeableActivity(a);
        EditorPalette pal = forContext(a);
        if (pal == null) return;
        sCurrentActive = pal;
        applyWindowChrome(a, pal);
    }

    @Override
    public void onActivityStarted(Activity a) {
        updateGlobal(a);
        sActiveActivityThemeable = isThemeableActivity(a);
        EditorPalette pal = forContext(a);
        if (pal == null) return;
        sCurrentActive = pal;
        applyWindowChrome(a, pal);
        View decor = a.getWindow().getDecorView();
        styleSubtree(decor, pal, false);
        decor.post(() -> {
            if (!a.isFinishing() && !a.isDestroyed()) {
                EditorPalette p = forContext(a);
                if (p != null) {
                    sCurrentActive = p;
                    styleSubtree(decor, p, false);
                }
            }
        });
    }

    @Override
    public void onActivityResumed(Activity a) {
        boolean prevEn = sEnabled;
        updateGlobal(a);
        if (prevEn != sEnabled && isThemeableActivity(a)) {
            a.recreate();
            return;
        }
        sActiveActivityThemeable = isThemeableActivity(a);
        EditorPalette pal = forContext(a);
        if (pal != null) {
            sCurrentActive = pal;
            applyWindowChrome(a, pal);
            View decor = a.getWindow().getDecorView();
            decor.post(() -> {
                if (!a.isFinishing() && !a.isDestroyed()) {
                    EditorPalette p = forContext(a);
                    if (p != null) {
                        sCurrentActive = p;
                        styleSubtree(decor, p, false);
                    }
                }
            });
        }
    }

    private static void applyWindowChrome(Activity a, EditorPalette pal) {
        Window w = a.getWindow();
        if (w == null) return;
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarContrastEnforced(false);
        w.setNavigationBarContrastEnforced(false);
        w.setStatusBarColor(pal.page);
        w.setNavigationBarColor(pal.page);
        w.setBackgroundDrawable(new ColorDrawable(pal.page));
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

    public static Drawable topBackground(View view, Drawable stock) {
        if (!sEnabled || !sActiveActivityThemeable || view == null) return null;
        EditorPalette pal = forContext(view.getContext());
        if (pal == null) return null;
        int extra = getTopExtraHeight(view);
        if (extra > 0) {
            return new android.graphics.drawable.InsetDrawable(new ColorDrawable(pal.page), 0, 0, 0, extra);
        }
        if (stock instanceof ColorDrawable && ((ColorDrawable) stock).getColor() == pal.page) return stock;
        return new ColorDrawable(pal.page);
    }

    public static int topMask(int stock) {
        EditorPalette pal = sCurrentActive;
        return sEnabled && sActiveActivityThemeable && pal != null ? pal.page : stock;
    }

    private static void disableHonorBlur(View v, int solidBg) {
        String cls = v.getClass().getSimpleName();
        if (cls.contains("HnBlurBasePattern") || cls.contains("HnBlurTopPattern")) {
            try { v.getClass().getMethod("setBlurEnabled", boolean.class).invoke(v, false); } catch (Throwable ignored) {}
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

    private static void styleSubtree(View v, EditorPalette pal, boolean insideRow) {
        if (v == null || v.getVisibility() == View.GONE) return;

        String id = EditorMd3eIcons.safeIdName(v, v.getId());
        String cls = v.getClass().getSimpleName();

        // 1. Roomy crDroid/AOSP MD3e row height (~64 dp) on list preference rows
        if (insideRow && v.isClickable() && !(v instanceof Button) && !(v instanceof CompoundButton)
                && !(v instanceof ImageView) && !(v instanceof TextView)) {
            if (v.getMinimumHeight() < pal.touch) {
                v.setMinimumHeight(pal.touch);
            }
        }

        // 2. Seamless Monet canvas on Toolbars, AppBars, Honor Blur containers, RecyclerViews, ScrollViews
        if (!(v instanceof ImageButton) && !(v instanceof ImageView) && !(v instanceof Button)) {
            if (cls.contains("HnBlurBasePattern") || cls.contains("HnBlurTopPattern") || cls.contains("BlurTopContainer")
                    || cls.equals("HwToolbar") || cls.equals("Toolbar") || cls.equals("ActionBarContainer")
                    || cls.contains("AppBarLayout") || cls.contains("CollapsingToolbar")) {
                disableHonorBlur(v, pal.page);
            } else if (id.contains("status_bar") || id.contains("statusbar")
                    || cls.contains("RecyclerView") || cls.contains("ScrollView")
                    || cls.equals("CoordinatorLayout")
                    || id.equals("action_bar_container") || id.equals("content_parent")
                    || id.equals("list_container")) {
                v.setBackgroundColor(pal.page);
            }
        }

        // 3. Standalone cards (HwCardView, etc.) — never touch small wallpaper/theme preview cards!
        if (v instanceof ViewGroup && !(v instanceof RadioGroup)) {
            if (cls.contains("HnTopCardViewLayout")) {
                v.setBackground(null);
            } else if (cls.contains("CardView")) {
                int w = v.getWidth();
                int h = v.getHeight();
                // Skip tall wallpaper/lockscreen preview cards (height > 260 dp)
                if ((w == 0 || w > Math.round(240f * pal.dp)) && h < Math.round(260f * pal.dp)) {
                    try {
                        v.getClass().getMethod("setCardBackgroundColor", int.class).invoke(v, pal.card);
                    } catch (Throwable ignored) {}
                    try {
                        v.getClass().getMethod("setRadius", float.class).invoke(v, 26f * pal.dp);
                    } catch (Throwable ignored) {}
                }
            }
        }

        // 4. Controls, pill buttons ("All themes"), text, icons, dividers, neutral canvas backgrounds
        if (v instanceof SeekBar) {
            EditorMd3eControls.stylePlainSeekBar((SeekBar) v, pal);
        } else if (v instanceof Button && !(v instanceof CompoundButton)) {
            stylePrimaryButton((Button) v, pal);
        } else if (v instanceof TextView && !(v instanceof CompoundButton)) {
            styleTextView((TextView) v, id, cls, pal);
        } else if (v instanceof ImageView) {
            EditorMd3eIcons.styleIconIfApplicable((ImageView) v, id, pal);
        } else if (id.contains("divider") || id.contains("separator") || id.equals("line")) {
            int h = v.getHeight();
            int lpH = v.getLayoutParams() != null ? v.getLayoutParams().height : 0;
            int effH = h > 0 ? h : lpH;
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

    private static boolean isWindowDecorRoot(View v) {
        String cls = v.getClass().getSimpleName();
        return cls.equals("DecorView") || cls.equals("FitWindowsLinearLayout") || v.getId() == android.R.id.content;
    }

    private static boolean isStockCanvasColor(int col, EditorPalette pal) {
        if (col == pal.stockPage) return true;
        int r = Color.red(col), g = Color.green(col), b = Color.blue(col);
        int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
        if (chroma > 14) return false;
        if (!pal.dark) {
            return r >= 230 && g >= 230 && b >= 230 && !(r == 255 && g == 255 && b == 255);
        } else {
            return r <= 22 && g <= 22 && b <= 22;
        }
    }

    private static final int TAG_MD3_BTN_ANIM = 0x7F0A6D3E;

    private static void applyMd3ePillButton(View target, TextView label, EditorPalette pal, boolean filledPrimary) {
        int bgCol = filledPrimary ? pal.primary : pal.secondaryContainer;
        int fgCol = filledPrimary ? pal.onPrimary : pal.onSecondaryContainer;
        int rippleCol = (fgCol & 0x00FFFFFF) | 0x33000000;

        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(28f * pal.dp);
        pill.setColor(bgCol);
        target.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleCol), pill, null));
        target.setBackgroundTintList(null);
        target.setElevation(0f);
        target.setStateListAnimator(null);
        if (label != null) {
            label.setTextColor(fgCol);
            if (target != label) {
                label.setBackground(null);
            }
        }

        // Tactile MD3e Expressive press-scale spring feedback (0 idle loops, never consumes clicks!)
        if (!Boolean.TRUE.equals(target.getTag(TAG_MD3_BTN_ANIM))) {
            target.setTag(TAG_MD3_BTN_ANIM, Boolean.TRUE);
            target.setOnTouchListener((v, ev) -> {
                int act = ev.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(110).start();
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(200)
                            .setInterpolator(new OvershootInterpolator(1.5f)).start();
                }
                return false;
            });
        }
    }

    private static void stylePrimaryButton(Button btn, EditorPalette pal) {
        Drawable bg = btn.getBackground();
        if (bg == null) return;
        CharSequence txt = btn.getText();
        int tc = btn.getCurrentTextColor();
        boolean isPrimaryCta = (Color.red(tc) > 220 && Color.green(tc) > 220 && Color.blue(tc) > 220)
                || (txt != null && (txt.toString().equalsIgnoreCase("All themes")
                || txt.toString().equalsIgnoreCase("Apply")));
        if (isPrimaryCta) {
            applyMd3ePillButton(btn, btn, pal, true);
        } else if (isHonorBlue(tc)) {
            // MagicUI secondary blue pill buttons (e.g. light blue pill + blue text) -> MD3e Filled Tonal Pill!
            applyMd3ePillButton(btn, btn, pal, false);
        }
    }

    private static void styleTextView(TextView tv, String id, String cls, EditorPalette pal) {
        if (cls.contains("HwButton")) {
            // HwButton renders directly via hooked HwButton.onDraw -> EditorMd3eControls.drawHwButton()!
            tv.invalidate();
            return;
        }
        if (id.contains("category") || cls.contains("Category")) {
            tv.setTextColor(pal.primary);
            return;
        }
        if (isHonorBlue(tv.getCurrentTextColor())) {
            if (tv.getBackground() != null && tv.isClickable()) {
                applyMd3ePillButton(tv, tv, pal, false);
            } else {
                tv.setTextColor(pal.primary);
            }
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
    @Override public void onActivityDestroyed(Activity a) {}
}
