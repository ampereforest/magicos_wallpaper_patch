package com.dada.icons;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.widget.ImageView;
import com.android.settings.thememanager.adapter.LocalPagerAdapter;
import com.android.settings.thememanager.common.DiyDetailInfo;
import com.android.settings.thememanager.common.ItemInfo;
import com.android.settings.thememanager.utils.OtherUtils;
import hihonor.android.hncube.DadaIconStyle;

/**
 * Icon styles in Settings > Home screen & style > Icons.
 *
 * "Glory (dynamic)", "Transparent Light" and "Transparent Dark" are the styles with themed icons: applying one turns them
 * on, applying any other style turns them off. Their cards and the page behind a card show the icons that Home draws, in the
 * wallpaper's palette of the moment, also while another style is in use. All other styles stay as they are.
 */
public final class IconPreview {
    private static final String[] ICONS = {
        "com.android.contacts.activities.DialtactsActivity", "com.hihonor.mms", "com.hihonor.photos", "com.hihonor.camera",
    };
    /** Position and size of the tiles in Honor's 654 px preview. */
    private static final float CARD = 654f;
    private static final int[] TILE_STARTS = {83, 373};
    private static final int TILE = 196;
    private static final String[][] STYLES = {{"/Glory.hwt", "Glory (dynamic)"}, {"/ac_transparency_light.hwt", "Transparent Light"},
        {"/ad_transparency_dark.hwt", "Transparent Dark"}};

    /** The page behind a card: 3 x 5 icons on a picture 1280 px wide. */
    private static final String[] PAGE_ICONS = {
        "com.android.contacts.activities.DialtactsActivity", "com.hihonor.mms", "com.honor.browser",
        "com.hihonor.camera", "com.hihonor.notepad", "com.hihonor.systemmanager",
        "com.android.settings", "com.hihonor.photos", "com.hihonor.appmarket",
        "com.hihonor.android.thememanager", "com.hihonor.cloudmusic", "com.hihonor.video",
        "com.hihonor.contacts", "com.hihonor.android.totemweather", "com.hihonor.calculator",
    };
    private static final float PAGE = 1280f;
    private static final int PAGE_LEFT = 167, PAGE_COLUMN = 364, PAGE_TOP = 417, PAGE_ROW = 437, PAGE_TILE = 218;

    private IconPreview() {
    }

    /** Loads the picture of the page behind a card. */
    public static void page(LocalPagerAdapter adapter, String path, com.hihonor.android.widget.ImageView view, ItemInfo style) {
        String title = style instanceof DiyDetailInfo ? title(style.packagePath) : null;
        Bitmap original = title == null ? null : BitmapFactory.decodeFile(path);
        if (original == null) {
            adapter.setImageView(path, view);
            return;
        }
        float scale = original.getWidth() / PAGE;
        Rect[] tiles = new Rect[PAGE_ICONS.length];
        for (int i = 0; i < tiles.length; i++) {
            int left = Math.round((PAGE_LEFT + i % 3 * PAGE_COLUMN) * scale), top = Math.round((PAGE_TOP + i / 3 * PAGE_ROW) * scale);
            int size = Math.round(PAGE_TILE * scale);
            tiles[i] = new Rect(left, top, left + size, top + size);
        }
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setImageBitmap(DadaIconStyle.page(view.getContext(), original, title, PAGE_ICONS, tiles));
    }

    /** Called after Honor's own picture was set. */
    public static void show(ImageView view, Bitmap original, DiyDetailInfo style) {
        String title = title(style.packagePath);
        if (original == null || title == null) {
            return;
        }
        float scale = original.getWidth() / CARD;
        Rect[] tiles = new Rect[ICONS.length];
        for (int i = 0; i < tiles.length; i++) {
            int left = Math.round(TILE_STARTS[i % 2] * scale);
            int top = Math.round(TILE_STARTS[i / 2] * scale);
            int size = Math.round(TILE * scale);
            tiles[i] = new Rect(left, top, left + size, top + size);
        }
        Bitmap live = DadaIconStyle.paint(view.getContext(), original, title, ICONS, tiles);
        if (live != null) {
            view.setImageBitmap(live);
        }
    }

    /** Called instead of Honor's setThemeIconEnabled(false) after an icon style or a whole theme was applied. */
    public static void applied(String path) {
        OtherUtils.setThemeIconEnabled(title(path) != null);
    }

    /** Called for every value that Settings stores about the theme: all ways to apply a style or a theme end here. */
    public static void stored(String key, String value) {
        if ("icons".equals(key)) {
            OtherUtils.setThemeIconEnabled(DadaIconStyle.isDynamic(value));
        }
    }

    /** The name of a dynamic style, null for every other one. */
    private static String title(String path) {
        for (String[] style : STYLES) {
            if (path != null && path.endsWith(style[0])) {
                return style[1];
            }
        }
        return null;
    }
}
