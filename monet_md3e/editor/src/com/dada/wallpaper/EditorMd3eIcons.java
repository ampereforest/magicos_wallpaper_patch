package com.dada.wallpaper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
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

/**
 * Crisp circular MD3e icon badge renderer for HnWallpaperEditor (Home screen & style + sub-pages).
 * Strictly excludes wallpaper/lockscreen/theme previews, toolbars, arrows, and non-square thumbnails.
 * Upgrades 28 dp preference leading icons to 36 dp circular MD3e tonal badges matching Settings 1:1.
 */
final class EditorMd3eIcons {
    private static final int TAG_RENDERED_BMP = 0x7F0A5D32;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(96);
    private static final android.util.SparseArray<String> ID_NAME_CACHE = new android.util.SparseArray<>(128);
    private static final java.util.regex.Pattern EXCLUDED_ICON_ID = java.util.regex.Pattern.compile(
            ".*(arrow|chevron|preview|back_button|banner|wallpaper|thumbnail|thumb|right_icon|end_icon|badge|dot|red_point|check|radio|divider|more|video|cover|anim|lottie|play|guide|illust|poster|picture|photo|card_bg|media|lock|home_bg|theme_img).*");

    private EditorMd3eIcons() {}

    static void clearCache() {
        CACHE.evictAll();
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
            if (ID_NAME_CACHE.size() < 256) ID_NAME_CACHE.put(id, name);
        }
        return name;
    }

    static boolean isInsideToolbar(View v) {
        ViewParent p = v.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 8) {
            View pv = (View) p;
            String cls = pv.getClass().getSimpleName();
            if (cls.contains("Toolbar") || cls.equals("ActionBarContainer")) return true;
            String name = safeIdName(pv, pv.getId());
            if (name.contains("toolbar") || name.contains("action_bar")) return true;
            p = pv.getParent();
        }
        return false;
    }

    static void styleIconIfApplicable(ImageView iv, String id, EditorPalette pal) {
        Drawable d = iv.getDrawable();
        if (d == null || d instanceof Animatable) return;

        Object prevTag = iv.getTag(TAG_RENDERED_BMP);
        if (prevTag instanceof Bitmap && d instanceof BitmapDrawable
                && ((BitmapDrawable) d).getBitmap() == prevTag) {
            return;
        }

        if (isInsideToolbar(iv)) return;

        // Strictly exclude previews, wallpapers, lockscreens, arrows, banners, covers, photos
        if (!id.isEmpty() && EXCLUDED_ICON_ID.matcher(id).matches()) {
            if (id.contains("arrow") || id.contains("chevron")) {
                iv.setColorFilter(pal.onSurfaceVariant, PorterDuff.Mode.SRC_IN);
            }
            return;
        }

        // Only theme small preference leading icons (android:id/icon or <= 48 dp square icon slot)
        if (iv.getId() != android.R.id.icon && !id.equals("icon")) {
            return;
        }

        float dp = iv.getResources().getDisplayMetrics().density;
        int maxIconPx = Math.round(56f * dp);
        ViewGroup.LayoutParams lp = iv.getLayoutParams();
        int lpW = lp != null ? lp.width : 0;
        int lpH = lp != null ? lp.height : 0;
        if (lpW == ViewGroup.LayoutParams.MATCH_PARENT || lpH == ViewGroup.LayoutParams.MATCH_PARENT) return;
        if (iv.getWidth() > maxIconPx || iv.getHeight() > maxIconPx || lpW > maxIconPx || lpH > maxIconPx) return;

        int intrW = d.getIntrinsicWidth();
        int intrH = d.getIntrinsicHeight();
        if (intrW > 0 && intrH > 0) {
            float ratio = (float) Math.max(intrW, intrH) / (float) Math.min(intrW, intrH);
            if (ratio > 1.30f) return;
        }

        // Upgrade tight 28 dp icons to crDroid/MD3e 36 dp circular badges
        if (lp != null && lp.width > 0 && lp.width <= Math.round(32f * dp)
                && lp.height > 0 && lp.height <= Math.round(32f * dp)) {
            int md3Px = Math.round(36f * dp);
            lp.width = md3Px;
            lp.height = md3Px;
            iv.setLayoutParams(lp);
        }

        int side = 112;
        Drawable.ConstantState cs = d.getConstantState();
        String key = cs == null ? null
                : (System.identityHashCode(cs) + "_" + pal.badgeBg + "_" + pal.badgeFg);
        Bitmap rendered = key == null ? null : CACHE.get(key);
        if (rendered == null) {
            rendered = renderMd3eCircularBadge(d, pal.badgeBg, pal.badgeFg, side);
            if (rendered == null) return;
            if (key != null) CACHE.put(key, rendered);
        }
        iv.setTag(TAG_RENDERED_BMP, rendered);
        iv.setBackground(null);
        iv.setImageTintList(null);
        iv.clearColorFilter();
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(rendered);
    }

    private static Bitmap renderMd3eCircularBadge(Drawable source, int badgeBg, int badgeFg, int side) {
        Drawable d = source.getConstantState() != null ? source.getConstantState().newDrawable().mutate() : source;
        if (d == null) return null;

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
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) {
                    int idx = y * side + x;
                    int a = px[idx] >>> 24;
                    if (a >= 24) {
                        glyphBounds.union(x, y, x + 1, y + 1);
                        if (a >= 120) opaqueCount++;
                    }
                    px[idx] = (a << 24) | (fgR << 16) | (fgG << 8) | fgB;
                }
            }
            if (!glyphBounds.isEmpty() && opaqueCount > glyphBounds.width() * glyphBounds.height() * 0.85f) {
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
        p.setColor(badgeBg);
        canvas.drawCircle(side * 0.5f, side * 0.5f, side * 0.5f, p);

        float targetGlyph = side * 0.54f;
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
        int opaque = 0, total = 0;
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
        return filled <= outBounds.width() * outBounds.height() * 0.86f;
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
