package com.android.settings.dada;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Zero-artifact, vector-first MD3e icon renderer with O(1) ConstantState LRU caching.
 * - Strictly excludes Search bars, Toolbars, 3D/video illustrations, avatars/photos, arrows, banners.
 * - Preserves exact native layout sizes (never shrinks hero icons like Scene mode header,
 *   and clears any legacy colored squircle backdrop behind hero icons).
 * - Renders crisp circular MD3e tonal badges (primaryContainer + onPrimaryContainer glyph)
 *   matching crDroid AOSP Settings 1:1.
 */
public final class Md3eIcons {
    private static final int TAG_RENDERED_BMP = 0x7F0A5D31;
    private static final int TAG_ORIG_ICON = 0x7F0A5D44;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(160);
    private static final android.util.SparseArray<String> ID_NAME_CACHE = new android.util.SparseArray<>(256);
    private static final java.util.regex.Pattern EXCLUDED_ICON_ID = java.util.regex.Pattern.compile(
            ".*(arrow|chevron|preview|qr_code|qrcode|back_button|signal_level|gear|banner|wallpaper|thumbnail|thumb|right_icon|end_icon|badge|dot|red_point|check|radio|divider|more|video|cover|anim|lottie|haptic|play|guide|illust|poster|picture|photo|card_bg|media).*");

    private Md3eIcons() {}

    static void clearCache() {
        CACHE.evictAll();
    }

    static boolean isInsideSearchOrToolbar(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 8) {
            View pv = (View) p;
            String cls = pv.getClass().getSimpleName();
            if (cls.contains("Search") || cls.contains("Toolbar") || cls.equals("ActionBarContainer")) {
                return true;
            }
            int pid = pv.getId();
            if (pid > 0) {
                String name = safeIdName(pv, pid);
                if (name.contains("search") || name.contains("toolbar") || name.contains("action_bar")) {
                    return true;
                }
            }
            p = pv.getParent();
        }
        return false;
    }

    static String safeIdName(View v, int id) {
        if (id <= 0) return "";
        synchronized (ID_NAME_CACHE) {
            String cached = ID_NAME_CACHE.get(id);
            if (cached != null) return cached;
        }
        String name;
        try {
            name = v.getResources().getResourceEntryName(id);
        } catch (Throwable ignored) {
            name = "";
        }
        synchronized (ID_NAME_CACHE) {
            if (ID_NAME_CACHE.size() < 512) ID_NAME_CACHE.put(id, name);
        }
        return name;
    }

    static void styleSearchIcon(ImageView iv, SystemPalette pal) {
        iv.setBackground(null);
        iv.setColorFilter(pal.onSurfaceVariant, PorterDuff.Mode.SRC_IN);
    }

    private static final int TAG_PREVIEW = 0x7f0a5d46;
    private static final int TAG_WIFI = 0x7f0a5d47;

    // These illustrations use the same top-card adapter as the small Sound icons.
    public static void markPreview(ImageView image, int resId) {
        boolean preview = resId >= 0x7f0801ad && resId <= 0x7f0801b0
                || resId >= 0x7f081041 && resId <= 0x7f081044;
        image.setTag(TAG_PREVIEW, preview ? Boolean.TRUE : null);
    }

    static boolean isPreview(View view) {
        return view.getTag(TAG_PREVIEW) == Boolean.TRUE;
    }

    public static void bindWifi(ImageView image, android.net.NetworkInfo.DetailedState state) {
        if (image == null) return;
        image.setTag(TAG_WIFI, state == android.net.NetworkInfo.DetailedState.CONNECTED);
    }

    private static final float NORMAL_GLYPH_FRACTION = 0.54f;

    private static void styleWifi(ImageView image, boolean connected, SystemPalette pal) {
        // The Wi-Fi template uses a 20 dp signal view. The reference row has
        // a 36 dp badge, a 12 dp text gap and a 54% optical glyph. Keep its level list live.
        sizeLeadingBadge(image, pal.dp);
        int bg = connected ? pal.primaryContainer : pal.secondaryContainer;
        int fg = connected ? pal.onPrimaryContainer : pal.onSecondaryContainer;
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(bg);
        image.setBackground(circle);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(fg));
        image.setColorFilter(fg, PorterDuff.Mode.SRC_IN);
        // The stock WLAN asset paints 74 of 77 px across at this density.
        // Fit its strongest level to the same 54% span as main Settings.
        int side = Math.round(36f * pal.dp);
        int pad = Math.round(side * (1f - NORMAL_GLYPH_FRACTION * 77f / 74f) / 2f);
        image.setPadding(pad, pad, pad, pad);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    }

    private static void sizeLeadingBadge(ImageView image, float density) {
        ViewGroup.LayoutParams lp = image.getLayoutParams();
        int side = Math.round(36f * density);
        if (lp != null && (lp.width != side || lp.height != side)) {
            lp.width = side;
            lp.height = side;
            image.setLayoutParams(lp);
        }
    }

    static void styleIconIfApplicable(ImageView iv, String id, SystemPalette pal) {
        if (isPreview(iv)) return;
        Object wifi = iv.getTag(TAG_WIFI);
        if (wifi instanceof Boolean || id.equals("signal")) {
            styleWifi(iv, Boolean.TRUE.equals(wifi), pal);
            return;
        }
        Drawable d = iv.getDrawable();
        if (d == null) return;

        Object prevTag = iv.getTag(TAG_RENDERED_BMP);
        if (prevTag instanceof Bitmap && d instanceof BitmapDrawable
                && ((BitmapDrawable) d).getBitmap() == prevTag) {
            return;
        }

        // 1. Never put a badge behind SearchView / Toolbar icons!
        if (isInsideSearchOrToolbar(iv) || id.contains("search")) {
            if (id.contains("search") || id.contains("mag")) {
                styleSearchIcon(iv, pal);
            }
            return;
        }

        // 1b. Big top-card banner hero icons (WLAN, Bluetooth, Scene mode, System & updates, Privacy):
        //     Honor places a 56 dp blue/purple squircle background on FrameLayout `hntopcard_layout_area_icon`
        //     around a smaller inner HwImageView (`hntopcard_default_icon`, sometimes Animatable!).
        //     Clear the parent squircle completely and expand the circular MD3e badge to full 56 dp size!
        boolean topCardHero = isTopCardHeroIcon(iv, id);
        if (!topCardHero && d instanceof Animatable) return;

        if (topCardHero) {
            float dp = iv.getResources().getDisplayMetrics().density;
            int intrW = d.getIntrinsicWidth();
            int intrH = d.getIntrinsicHeight();
            if (intrW > 0 && intrH > 0) {
                float ratio = (float) Math.max(intrW, intrH) / (float) Math.min(intrW, intrH);
                if (ratio > 1.35f) return;
            }
            if (renderAndAttach(iv, d, pal, true)) {
                clearTopCardHeroContainer(iv, dp);
            } else {
                // Fallback for AnimatedVectorDrawable/Lottie hero icons (e.g. System & updates)
                // that render 0 software-canvas pixels at frame 0: style container as 56 dp MD3e circle + tint glyph!
                styleLiveHeroFallback(iv, pal, dp);
            }
            return;
        }

        // 2. Strictly exclude illustrations, videos, banners, arrows, previews, QR, thumbnails, etc.
        if (!id.isEmpty() && EXCLUDED_ICON_ID.matcher(id).matches()) {
            if (id.contains("arrow") || id.contains("chevron") || id.contains("more")) {
                iv.setColorFilter(pal.onSurfaceVariant, PorterDuff.Mode.SRC_IN);
            }
            return;
        }

        // 3. Reject large/full-width images (such as Magic embodied haptics 3D spring illustration!)
        //    Check VIEW bounds & aspect ratio rather than raw bitmap px so high-DPI 512px app icons (AI Call Assistant) still theme!
        float dp = iv.getResources().getDisplayMetrics().density;
        int maxIconPx = Math.round(76f * dp);
        ViewGroup.LayoutParams lp = iv.getLayoutParams();
        int lpW = lp != null ? lp.width : 0;
        int lpH = lp != null ? lp.height : 0;
        if (lpW == ViewGroup.LayoutParams.MATCH_PARENT || lpH == ViewGroup.LayoutParams.MATCH_PARENT) {
            return;
        }
        if (iv.getWidth() > maxIconPx || iv.getHeight() > maxIconPx || lpW > maxIconPx || lpH > maxIconPx) {
            return;
        }
        int intrW = d.getIntrinsicWidth();
        int intrH = d.getIntrinsicHeight();
        if (intrW > 0 && intrH > 0) {
            float ratio = (float) Math.max(intrW, intrH) / (float) Math.min(intrW, intrH);
            if (ratio > 1.35f) return; // Non-square illustration / banner
        }

        // 4. Special clean handling for Honor ID & Owner account silhouette avatars, and Honor AI & YOYO
        if (isHonorIdTileIcon(iv, id)) {
            applyHonorIdIcon(iv, d, pal);
            return;
        }
        if (isHonorAiYoyoTileIcon(iv)) {
            if (lp != null && lp.width > 0 && lp.width <= Math.round(30f * dp)
                    && lp.height > 0 && lp.height <= Math.round(30f * dp)
                    && iv.getId() == android.R.id.icon) {
                sizeLeadingBadge(iv, dp);
            }
            applyHonorAiYoyoIcon(iv, pal);
            return;
        }

        // 4b. Keep real third-party account app icons (Telegram, WhatsApp, etc.) clean & undistorted in Users & accounts
        if (isThirdPartyAccountAppIcon(iv)) {
            return;
        }

        // 5. Sound | Vibration | Silent top card: handled cleanly with original drawable preservation
        if (isInsideSoundModeCard(iv)) {
            styleSoundModeIcon(iv, isSoundModeSelected(iv), pal);
            return;
        }

        // 6. Verify leading preference / tile / header icon slot (also catch top-card hero icons on WLAN/BT/System/Scene)
        int dim = Math.max(Math.max(lpW, lpH), Math.max(iv.getWidth(), iv.getHeight()));
        boolean isHero = dim >= Math.round(44f * dp);
        boolean isStandardIconId = iv.getId() == android.R.id.icon
                || id.equals("icon") || id.equals("app_icon")
                || id.equals("mode_icon") || id.equals("scene_icon")
                || id.equals("header_icon") || id.equals("entity_header_icon");
        if (!isStandardIconId && !isHero) {
            if (!id.contains("icon") && !id.contains("img") && !id.contains("image")
                    && !id.contains("iv") && !id.contains("logo") && !id.contains("pic")) return;
        }

        // 7. Small utility icons alongside sliders (Ringtone / Alarms / Brightness sun): clean monochrome tint
        if (isSliderRowIcon(iv)) {
            iv.setBackground(null);
            iv.setColorFilter(pal.onSurfaceVariant, PorterDuff.Mode.SRC_IN);
            return;
        }

        // 8. Upgrade tight 28 dp Main Settings leading icons to crDroid/MD3e 36 dp circular badges
        if (!isHero && lp != null && lp.width > 0 && lp.width <= Math.round(30f * dp)
                && lp.height > 0 && lp.height <= Math.round(30f * dp)
                && iv.getId() == android.R.id.icon) {
            sizeLeadingBadge(iv, dp);
        }

        // 9. Render crisp circular MD3e tonal badge; for hero icons, preserve FULL native size & clear colored parent plate!
        renderAndAttach(iv, d, pal, isHero);
        if (isHero) {
            clearHeroParentPlate(iv, dp);
        }
    }

    static void styleSoundModeIcon(ImageView iv, boolean selected, SystemPalette pal) {
        if (iv == null || pal == null) return;
        Drawable cur = iv.getDrawable();
        Object origObj = iv.getTag(TAG_ORIG_ICON);
        Drawable orig = (origObj instanceof Drawable) ? (Drawable) origObj : null;
        if (orig == null && cur != null) {
            Object renderedTag = iv.getTag(TAG_RENDERED_BMP);
            boolean isRendered = (renderedTag instanceof Bitmap && cur instanceof BitmapDrawable
                    && ((BitmapDrawable) cur).getBitmap() == renderedTag);
            if (!isRendered) {
                orig = cur.getConstantState() != null ? cur.getConstantState().newDrawable().mutate() : cur;
                iv.setTag(TAG_ORIG_ICON, orig);
            }
        }
        Drawable src = orig != null ? orig : cur;
        if (src == null) return;

        // Clear any Honor blue circle/squircle frame behind the Sound / Vibration / Silent icon!
        iv.setBackground(null);
        iv.setBackgroundTintList(null);
        iv.setOutlineProvider(null);
        iv.setClipToOutline(false);
        ViewParent p = iv.getParent();
        if (p instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) p;
            vg.setBackground(null);
            vg.setBackgroundTintList(null);
            vg.setOutlineProvider(null);
            vg.setClipToOutline(false);
        }

        if (selected) {
            renderAndAttach(iv, src, pal, false);
        } else {
            renderAndAttachMonochrome(iv, src, pal.onSurfaceVariant);
        }
    }

    private static boolean renderAndAttachMonochrome(ImageView iv, Drawable d, int fgColor) {
        int side = 112;
        Drawable.ConstantState cs = d.getConstantState();
        String key = cs == null ? null : ("mono_" + System.identityHashCode(cs) + "_" + fgColor);
        Bitmap rendered = key == null ? null : CACHE.get(key);
        if (rendered == null) {
            rendered = renderMd3eGlyphBitmap(d, 0, fgColor, side, false, false);
            if (rendered == null) return false;
            if (key != null) CACHE.put(key, rendered);
        }
        iv.setTag(TAG_RENDERED_BMP, rendered);
        iv.setBackground(null);
        iv.setImageTintList(null);
        iv.clearColorFilter();
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(rendered);
        return true;
    }

    private static boolean renderAndAttach(ImageView iv, Drawable d, SystemPalette pal, boolean isHero) {
        int renderSide = isHero ? 160 : 112;
        Drawable.ConstantState cs = d.getConstantState();
        String key = cs == null ? null
                : (System.identityHashCode(cs) + "_" + pal.badgeBg + "_" + pal.badgeFg + "_" + renderSide);
        Bitmap rendered = key == null ? null : CACHE.get(key);
        if (rendered == null) {
            rendered = renderMd3eCircularBadge(d, pal.badgeBg, pal.badgeFg, renderSide, isHero);
            if (rendered == null) return false;
            if (key != null) CACHE.put(key, rendered);
        }
        iv.setTag(TAG_RENDERED_BMP, rendered);
        iv.setBackground(null);
        iv.setImageTintList(null);
        iv.clearColorFilter();
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(rendered);
        return true;
    }

    private static void styleLiveHeroFallback(ImageView iv, SystemPalette pal, float dp) {
        ViewParent p = iv.getParent();
        if (p instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) p;
            vg.setClipToOutline(false);
            android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
            circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            circle.setColor(pal.badgeBg);
            vg.setBackground(circle);
        }
        iv.setBackground(null);
        iv.setColorFilter(pal.badgeFg, PorterDuff.Mode.SRC_IN);
    }

    private static boolean isTopCardHeroIcon(ImageView iv, String id) {
        if (id.equals("hntopcard_default_icon") || id.equals("hntopcard_default_icon_full")) {
            return true;
        }
        ViewParent p = iv.getParent();
        if (p instanceof View) {
            String pid = safeIdName((View) p, ((View) p).getId());
            if (pid.equals("hntopcard_layout_area_icon") || pid.equals("hntopcard_layout_area_privacy_icon")) {
                return true;
            }
        }
        return false;
    }

    private static void clearTopCardHeroContainer(ImageView iv, float dp) {
        iv.setPadding(0, 0, 0, 0);
        iv.setForeground(null);
        iv.setOutlineProvider(null);
        iv.setClipToOutline(false);
        ViewParent p = iv.getParent();
        int targetPx = Math.round(56f * dp);
        if (p instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) p;
            vg.setBackground(null);
            vg.setForeground(null);
            vg.setPadding(0, 0, 0, 0);
            vg.setOutlineProvider(null);
            vg.setClipToOutline(false);
            vg.setClipChildren(false);
            ViewGroup.LayoutParams vlp = vg.getLayoutParams();
            int pw = vlp != null && vlp.width > 0 ? vlp.width : vg.getWidth();
            int ph = vlp != null && vlp.height > 0 ? vlp.height : vg.getHeight();
            if (pw > 0 && ph > 0) {
                targetPx = Math.max(Math.min(pw, ph), Math.round(52f * dp));
            }
        }
        ViewGroup.LayoutParams lp = iv.getLayoutParams();
        if (lp != null) {
            lp.width = targetPx;
            lp.height = targetPx;
            iv.setLayoutParams(lp);
        }
        clearHeroParentPlate(iv, dp);
    }

    private static void clearHeroParentPlate(ImageView iv, float dp) {
        int maxBox = Math.round(88f * dp);
        ViewParent p = iv.getParent();
        for (int level = 0; level < 3 && p instanceof ViewGroup; level++) {
            ViewGroup vg = (ViewGroup) p;
            ViewGroup.LayoutParams lp = vg.getLayoutParams();
            int pw = lp != null && lp.width > 0 ? lp.width : vg.getWidth();
            int ph = lp != null && lp.height > 0 ? lp.height : vg.getHeight();
            boolean compactSquare = (pw > 0 && ph > 0 && pw <= maxBox && ph <= maxBox)
                    || (vg.getChildCount() == 1 && (lp == null || lp.width == ViewGroup.LayoutParams.WRAP_CONTENT));
            if (compactSquare) {
                if (vg.getBackground() != null) {
                    vg.setBackground(null);
                    vg.setPadding(0, 0, 0, 0);
                }
                vg.setOutlineProvider(null);
                vg.setClipToOutline(false);
                vg.setClipChildren(false);
                if (vg.getClass().getSimpleName().contains("CardView")) {
                    try {
                        vg.getClass().getMethod("setCardBackgroundColor", int.class).invoke(vg, 0);
                        vg.getClass().getMethod("setCardElevation", float.class).invoke(vg, 0f);
                    } catch (Throwable ignored) {}
                }
                // Hide any solid colored background sibling View sitting directly behind the hero icon
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View sib = vg.getChildAt(i);
                    if (sib != iv && !(sib instanceof TextView) && !(sib instanceof ViewGroup)
                            && sib.getWidth() <= maxBox && sib.getHeight() <= maxBox) {
                        sib.setBackground(null);
                        if (sib instanceof ImageView) ((ImageView) sib).setImageDrawable(null);
                    }
                }
            }
            p = vg.getParent();
        }
    }

    private static boolean isInsideSoundModeCard(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 10) {
            View pv = (View) p;
            String pid = safeIdName(pv, pv.getId());
            if (pid.contains("sound_settings_top_card") || pid.contains("ringer_mode")) {
                return true;
            }
            if (pv instanceof ViewGroup && pv.getClass().getSimpleName().contains("HnTopCardViewLayout")) {
                return hasChildText((ViewGroup) pv, "Vibration") || hasChildText((ViewGroup) pv, "Silent");
            }
            p = pv.getParent();
        }
        return false;
    }

    private static boolean isSoundModeSelected(ImageView iv) {
        if (iv.isSelected()) return true;
        ViewParent p = iv.getParent();
        if (p instanceof View) {
            View pv = (View) p;
            if (pv.isSelected()) return true;
            if (pv instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) pv;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View c = vg.getChildAt(i);
                    if (c instanceof TextView) {
                        int tc = ((TextView) c).getCurrentTextColor();
                        if (SystemPalette.isHonorBlue(tc)) return true;
                        SystemPalette cur = SystemPalette.forContext(iv.getContext());
                        if (cur != null && tc == cur.primary) return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isThirdPartyAccountAppIcon(ImageView iv) {
        if (iv.getId() != android.R.id.icon) return false;
        // Walk to root DecorView, ONLY match inside Users & accounts subpage (which has "Add account"),
        // NEVER on Main Settings (where the "Users & accounts" tile itself must get MD3e theming!).
        ViewParent p = iv.getParent();
        View root = iv;
        ViewGroup row = null;
        int depth = 0;
        while (p instanceof View && depth++ < 14) {
            if (depth <= 3 && p instanceof ViewGroup && row == null) {
                row = (ViewGroup) p;
            }
            root = (View) p;
            p = p.getParent();
        }
        boolean inAccounts = false;
        android.content.Context ctx = iv.getContext();
        String cls = ctx != null ? ctx.getClass().getName() : "";
        if (cls.contains("Account") || cls.contains("Sync")) {
            inAccounts = true;
        } else if (ctx instanceof android.app.Activity) {
            CharSequence title = ((android.app.Activity) ctx).getTitle();
            if (title != null && title.toString().contains("Users & accounts")) {
                inAccounts = true;
            }
        }
        if (!inAccounts && root instanceof ViewGroup) {
            inAccounts = hasChildText((ViewGroup) root, "Add account");
        }
        if (!inAccounts) return false;
        // Never skip Owner / Users / Add account system tiles inside Users & accounts!
        if (row != null && (hasChildText(row, "Owner") || hasChildText(row, "Users") || hasChildText(row, "Add account"))) {
            return false;
        }
        // Keep real third-party account app icons (Telegram, WhatsApp, Google, etc.) crisp & undistorted!
        return true;
    }

    private static boolean isHonorIdTileIcon(ImageView iv, String id) {
        if (id.contains("avatar") || id.contains("profile") || id.contains("hwid") || id.contains("user_photo")) {
            return true;
        }
        ViewParent p = iv.getParent();
        for (int depth = 0; depth < 3 && p instanceof ViewGroup; depth++) {
            ViewGroup vg = (ViewGroup) p;
            String pid = safeIdName(vg, vg.getId());
            if (pid.equals("dashboard_tile") && iv.getId() == android.R.id.icon) {
                float dp = iv.getResources().getDisplayMetrics().density;
                int lpW = iv.getLayoutParams() != null ? iv.getLayoutParams().width : 0;
                int dim = Math.max(lpW, iv.getWidth());
                if (dim >= Math.round(42f * dp)) return true;
                if (hasChildText(vg, "Honor ID")) return true;
            }
            if (hasChildText(vg, "Owner") && hasChildText(vg, "Admin")) return true;
            p = vg.getParent();
        }
        return false;
    }

    private static boolean hasChildText(ViewGroup vg, String needle) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof TextView && needle.equals(((TextView) c).getText().toString())) return true;
            if (c instanceof ViewGroup && hasChildText((ViewGroup) c, needle)) return true;
        }
        return false;
    }

    private static boolean hasChildTextContaining(ViewGroup vg, String needleLower) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof TextView) {
                CharSequence cs = ((TextView) c).getText();
                if (cs != null && cs.toString().toLowerCase(java.util.Locale.ROOT).contains(needleLower)) {
                    return true;
                }
            } else if (c instanceof ViewGroup && hasChildTextContaining((ViewGroup) c, needleLower)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHonorAiYoyoTileIcon(ImageView iv) {
        if (iv.getId() != android.R.id.icon) return false;
        ViewParent p = iv.getParent();
        for (int depth = 0; depth < 3 && p instanceof ViewGroup; depth++) {
            ViewGroup vg = (ViewGroup) p;
            if (hasChildTextContaining(vg, "yoyo") || hasChildTextContaining(vg, "honor ai")) {
                return true;
            }
            p = vg.getParent();
        }
        return false;
    }

    /** Crisp Material Symbols Rounded AI Sparkle emblem (auto_awesome) for Honor AI & YOYO tile. */
    private static void applyHonorAiYoyoIcon(ImageView iv, SystemPalette pal) {
        String key = "yoyo_ai_" + pal.badgeBg + "_" + pal.badgeFg;
        Bitmap bmp = CACHE.get(key);
        if (bmp == null) {
            int s = 112;
            bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            p.setColor(pal.badgeBg);
            c.drawCircle(s * 0.5f, s * 0.5f, s * 0.5f, p);

            p.setColor(pal.badgeFg);
            // Primary 4-point MD3 AI sparkle centered slightly left-lower, paired with upper-right accent sparkle
            drawFourPointStar(c, p, s * 0.44f, s * 0.53f, s * 0.255f, s * 0.068f);
            drawFourPointStar(c, p, s * 0.70f, s * 0.31f, s * 0.115f, s * 0.032f);
            CACHE.put(key, bmp);
        }
        iv.setTag(TAG_RENDERED_BMP, bmp);
        iv.setBackground(null);
        iv.setImageTintList(null);
        iv.clearColorFilter();
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(bmp);
    }

    private static void drawFourPointStar(Canvas c, Paint p, float cx, float cy, float outerR, float innerR) {
        Path path = new Path();
        path.moveTo(cx, cy - outerR);
        path.quadTo(cx + innerR * 0.35f, cy - innerR * 0.35f, cx + outerR, cy);
        path.quadTo(cx + innerR * 0.35f, cy + innerR * 0.35f, cx, cy + outerR);
        path.quadTo(cx - innerR * 0.35f, cy + innerR * 0.35f, cx - outerR, cy);
        path.quadTo(cx - innerR * 0.35f, cy - innerR * 0.35f, cx, cy - outerR);
        path.close();
        c.drawPath(path, p);
    }

    private static void applyHonorIdIcon(ImageView iv, Drawable d, SystemPalette pal) {
        Bitmap probe = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        Drawable copy = d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
        Rect old = copy.copyBounds();
        try {
            copy.setBounds(0, 0, 32, 32);
            copy.draw(new Canvas(probe));
        } finally {
            copy.setBounds(old);
        }
        // Count distinct coarse 3-bit/channel RGB buckets: flat/2-tone placeholder silhouettes
        // (gray Honor ID Light/Dark OR Honor blue-gray Owner) have <= 14 buckets,
        // whereas real photographic user avatars have > 24 distinct buckets!
        java.util.HashSet<Integer> palette = new java.util.HashSet<>();
        for (int y = 4; y < 28; y += 2) {
            for (int x = 4; x < 28; x += 2) {
                int c = probe.getPixel(x, y);
                if (Color.alpha(c) < 128) continue;
                int q = ((Color.red(c) >> 5) << 6) | ((Color.green(c) >> 5) << 3) | (Color.blue(c) >> 5);
                palette.add(q);
            }
        }
        probe.recycle();
        if (palette.size() > 24) return;

        String key = "hwid_" + pal.badgeBg + "_" + pal.badgeFg;
        Bitmap avatar = CACHE.get(key);
        if (avatar == null) {
            int s = 144;
            avatar = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(avatar);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(pal.badgeBg);
            c.drawCircle(s * 0.5f, s * 0.5f, s * 0.5f, p);

            Path clip = new Path();
            clip.addCircle(s * 0.5f, s * 0.5f, s * 0.5f, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            p.setColor(pal.badgeFg);
            c.drawCircle(s * 0.5f, s * 0.37f, s * 0.165f, p);
            RectF sh = new RectF(s * 0.17f, s * 0.60f, s * 0.83f, s * 1.12f);
            c.drawOval(sh, p);
            c.restore();
            CACHE.put(key, avatar);
        }
        iv.setTag(TAG_RENDERED_BMP, avatar);
        iv.setBackground(null);
        iv.setForeground(null);
        iv.setImageTintList(null);
        iv.clearColorFilter();
        iv.setOutlineProvider(null);
        iv.setClipToOutline(false);
        ViewParent ap = iv.getParent();
        if (ap instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) ap;
            vg.setForeground(null);
            vg.setOutlineProvider(null);
            vg.setClipToOutline(false);
            vg.setClipChildren(false);
        }
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(avatar);
    }

    private static boolean isSliderRowIcon(ImageView iv) {
        ViewParent p = iv.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 3) {
            View pv = (View) p;
            if (pv instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) pv;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    if (vg.getChildAt(i) instanceof android.widget.SeekBar) return true;
                }
            }
            p = pv.getParent();
        }
        return false;
    }

    private static Bitmap renderMd3eCircularBadge(Drawable source, int badgeBg, int badgeFg, int side, boolean isHero) {
        return renderMd3eGlyphBitmap(source, badgeBg, badgeFg, side, isHero, true);
    }

    private static Bitmap renderMd3eGlyphBitmap(Drawable source, int badgeBg, int badgeFg, int side, boolean isHero, boolean drawCircle) {
        Drawable d = source.getConstantState() != null ? source.getConstantState().newDrawable().mutate() : source;
        if (d == null) return null;

        if (d instanceof android.graphics.drawable.StateListDrawable) {
            Drawable cur = d.getCurrent();
            if (cur != null) d = cur;
        }
        boolean peeled = false;
        while (d instanceof LayerDrawable && ((LayerDrawable) d).getNumberOfLayers() > 1) {
            LayerDrawable ld = (LayerDrawable) d;
            Drawable top = ld.getDrawable(ld.getNumberOfLayers() - 1);
            if (top == null) break;
            d = top;
            peeled = true;
        }
        if (d instanceof AdaptiveIconDrawable) {
            Drawable fg = ((AdaptiveIconDrawable) d).getForeground();
            if (fg != null) {
                d = fg;
                peeled = true;
            }
        }
        d.clearColorFilter();
        d.setTintList(null);

        Bitmap work = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Rect old = d.copyBounds();
        try {
            d.setBounds(0, 0, side, side);
            d.draw(new Canvas(work));
        } finally {
            d.setBounds(old);
        }

        int[] px = new int[side * side];
        work.getPixels(px, 0, side, 0, 0, side, side);

        boolean hasPlate = !peeled && detectOpaquePlate(px, side);
        Rect glyphBounds = new Rect();
        int fgR = Color.red(badgeFg), fgG = Color.green(badgeFg), fgB = Color.blue(badgeFg);

        if (!hasPlate) {
            int opaqueCount = 0;
            int minLum = 255, maxLum = 0;
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) {
                    int idx = y * side + x;
                    int c = px[idx];
                    int a = c >>> 24;
                    if (a >= 24) {
                        glyphBounds.union(x, y, x + 1, y + 1);
                        if (a >= 120) {
                            opaqueCount++;
                            int lum = (((c >> 16) & 0xFF) * 30 + ((c >> 8) & 0xFF) * 59 + (c & 0xFF) * 11) / 100;
                            if (lum < minLum) minLum = lum;
                            if (lum > maxLum) maxLum = lum;
                        }
                    }
                    px[idx] = (a << 24) | (fgR << 16) | (fgG << 8) | fgB;
                }
            }
            if (!glyphBounds.isEmpty() && (maxLum - minLum) > 45
                    && opaqueCount > glyphBounds.width() * glyphBounds.height() * 0.85f) {
                work.getPixels(px, 0, side, 0, 0, side, side);
                glyphBounds.setEmpty();
                hasPlate = true;
            }
        }

        if (hasPlate) {
            if (!extractPlatedGlyph(px, side, fgR, fgG, fgB, glyphBounds)) {
                work.recycle();
                return null;
            }
        }

        if (glyphBounds.isEmpty()) {
            work.recycle();
            return null;
        }

        work.setPixels(px, 0, side, 0, 0, side, side);

        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (drawCircle) {
            p.setColor(badgeBg);
            canvas.drawCircle(side * 0.5f, side * 0.5f, side * 0.5f, p);
        }

        float targetGlyph = side * (drawCircle ? (isHero ? 0.58f : NORMAL_GLYPH_FRACTION) : 0.58f);
        float maxDim = Math.max(glyphBounds.width(), glyphBounds.height());
        float scale = targetGlyph / Math.max(1f, maxDim);
        canvas.save();
        canvas.translate(side * 0.5f, side * 0.5f);
        canvas.scale(scale, scale);
        canvas.translate(-glyphBounds.exactCenterX(), -glyphBounds.exactCenterY());
        canvas.drawBitmap(work, glyphBounds, glyphBounds, p);
        canvas.restore();
        work.recycle();
        return out;
    }

    private static boolean detectOpaquePlate(int[] px, int side) {
        int ring = Math.round(side * 0.18f);
        int end = side - 1 - ring;
        int opaque = 0;
        int total = 0;
        for (int i = ring; i <= end; i += 2) {
            total += 4;
            if ((px[ring * side + i] >>> 24) > 200) opaque++;
            if ((px[end * side + i] >>> 24) > 200) opaque++;
            if ((px[i * side + ring] >>> 24) > 200) opaque++;
            if ((px[i * side + end] >>> 24) > 200) opaque++;
        }
        return total > 0 && opaque >= total * 0.70f;
    }

    private static boolean extractPlatedGlyph(int[] px, int side, int fgR, int fgG, int fgB, Rect outBounds) {
        // Sample inside the circle/squircle plate safely (21% inset works for both circles and squircles)
        int m = Math.round(side * 0.21f);
        int[] tl = samplePatch(px, side, m, m);
        int[] tr = samplePatch(px, side, side - 1 - m, m);
        int[] bl = samplePatch(px, side, m, side - 1 - m);
        int[] br = samplePatch(px, side, side - 1 - m, side - 1 - m);

        int margin = Math.round(side * 0.14f);
        float[] scores = new float[side * side];
        float maxScore = 0f;

        for (int y = 0; y < side; y++) {
            float fy = (float) (y - m) / Math.max(1, side - 1 - 2 * m);
            fy = fy < 0f ? 0f : (fy > 1f ? 1f : fy);
            for (int x = 0; x < side; x++) {
                int idx = y * side + x;
                if (x < margin || y < margin || x >= side - margin || y >= side - margin) continue;
                int c = px[idx];
                if ((c >>> 24) < 180) continue;

                float fx = (float) (x - m) / Math.max(1, side - 1 - 2 * m);
                fx = fx < 0f ? 0f : (fx > 1f ? 1f : fx);

                float bgR = bilerp(tl[0], tr[0], bl[0], br[0], fx, fy);
                float bgG = bilerp(tl[1], tr[1], bl[1], br[1], fx, fy);
                float bgB = bilerp(tl[2], tr[2], bl[2], br[2], fx, fy);
                float bgLum = 0.299f * bgR + 0.587f * bgG + 0.114f * bgB;

                int r = (c >> 16) & 0xFF;
                int g = (c >> 8) & 0xFF;
                int b = c & 0xFF;
                float lum = 0.299f * r + 0.587f * g + 0.114f * b;

                float dr = r - bgR, dg = g - bgG, db = b - bgB;
                float dist = (float) Math.sqrt(dr * dr + dg * dg + db * db);
                float lumLift = lum - bgLum;
                float score = (bgLum > 210f) ? Math.max(dist, -lumLift * 1.4f)
                        : (lumLift > 14f ? dist : 0f);

                if (score > 26f) {
                    float s = score - 26f;
                    scores[idx] = s;
                    if (s > maxScore) maxScore = s;
                }
            }
        }

        if (maxScore < 20f) return false;

        int filled = 0;
        float invMax = 1f / maxScore;
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                int idx = y * side + x;
                float t = scores[idx] * invMax;
                float smooth = t <= 0f ? 0f : (t >= 1f ? 1f : t * t * (3f - 2f * t));
                int alpha = Math.round(smooth * 255f);
                if (alpha >= 96) {
                    outBounds.union(x, y, x + 1, y + 1);
                    filled++;
                }
                px[idx] = (alpha << 24) | (fgR << 16) | (fgG << 8) | fgB;
            }
        }
        if (outBounds.isEmpty()) return false;
        if (filled > outBounds.width() * outBounds.height() * 0.86f) return false;
        return true;
    }

    private static int[] samplePatch(int[] px, int side, int cx, int cy) {
        int rSum = 0, gSum = 0, bSum = 0, cnt = 0;
        for (int dy = -3; dy <= 3; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                int x = Math.max(0, Math.min(side - 1, cx + dx));
                int y = Math.max(0, Math.min(side - 1, cy + dy));
                int c = px[y * side + x];
                if ((c >>> 24) > 235) {
                    rSum += (c >> 16) & 0xFF;
                    gSum += (c >> 8) & 0xFF;
                    bSum += c & 0xFF;
                    cnt++;
                }
            }
        }
        if (cnt == 0) return new int[]{128, 128, 128};
        return new int[]{rSum / cnt, gSum / cnt, bSum / cnt};
    }

    private static float bilerp(float tl, float tr, float bl, float br, float fx, float fy) {
        float top = tl + (tr - tl) * fx;
        float bot = bl + (br - bl) * fx;
        return top + (bot - top) * fy;
    }
}
