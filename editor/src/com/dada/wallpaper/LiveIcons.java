package com.dada.wallpaper;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.text.TextUtils;
import com.hihonor.theme.common.data.LauncherIconInfo;
import com.hihonor.theme.feature.home.fragment.HomeEditViewModel;
import hihonor.android.hncube.DadaIconStyle;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The icon styles "Glory (dynamic)", "Transparent Light" and "Transparent Dark" on the page behind Home > pinch > Wallpaper and style > Icons.
 *
 * Honor knows two kinds of icons here: pictures of a style, with themed icons off, and "Color", with themed icons on. These
 * three are styles with themed icons on. Their tile and their Home preview show what Home draws, in the palette of
 * the moment, whatever style is in use.
 */
public final class LiveIcons {
    private static final String THEMED = "themed_icon_enabled", COLOUR_TYPE = "icon_color_type";
    private static final String IN_USE = "/data/themes/";    // The files of the theme in use; its icons can be newer than its name.
    private static final int NO_COLOUR = 1;    // Honor's type for "no colour mode"; 2 is the wallpaper's, more are fixed colours.
    private static final String[] TILE_ICONS = {"com.hihonor.camera", "com.hihonor.photos"};
    /** The glass tiles in Honor's 294 px wide picture. */
    private static final float GLASS_WIDTH = 294f;
    private static final int GLASS_TILE = 126, GLASS_TOP = 7, GLASS_SECOND = 161;

    private LiveIcons() { }

    /** jc.d.c(): the page marks "Color" for every type but 1. A style in use has type 1 in the settings, also with themed icons on. */
    public static int colourType(Context context, int type) {
        ContentResolver resolver = context.getContentResolver();
        boolean style = Settings.Secure.getInt(resolver, COLOUR_TYPE, NO_COLOUR) == NO_COLOUR
                && DadaIconStyle.isDynamic(ed.c.d(context));
        return style ? NO_COLOUR : type;
    }

    /** fd.j: the icons of "Color". The page also asks for them when it opens and after every change of colours. */
    public static LinkedHashMap<String, Drawable> glass(LinkedHashMap<String, Drawable> icons, Context context) {
        LauncherIconInfo info = HomeEditViewModel.y();
        String title = TextUtils.isEmpty(info.getIconStyleTitle()) ? ed.c.d(context) : info.getIconStyleTitle();
        if (info.getIconColorType() > NO_COLOUR || !DadaIconStyle.isGlass(title)) return icons;
        LinkedHashMap<String, Drawable> copy = new LinkedHashMap<>(icons);
        show(copy, title, context);
        return copy;
    }

    /** Before "Apply": Honor changes the switch only if the colour type changes too. */
    public static void apply(Context context) {
        if (HomeEditViewModel.y().getIconColorType() > NO_COLOUR) return;
        String value = isDynamic(context) ? "1" : "0";
        if (!value.equals(Settings.Global.getString(context.getContentResolver(), THEMED))) {
            Settings.Global.putString(context.getContentResolver(), THEMED, value);
        }
    }

    /** Every time Honor's page turns themed icons on or off. */
    public static boolean themed(Context context, boolean enabled) {
        return enabled || isDynamic(context);
    }

    /** The icons of the Home preview, just read from the style's files. */
    public static LinkedHashMap<String, Drawable> replace(LinkedHashMap<String, Drawable> icons, Context context) {
        String title = shown(context);
        if (DadaIconStyle.isDynamic(title)) show(icons, title, context);
        return icons;
    }

    private static void show(Map<String, Drawable> icons, String title, Context context) {
        for (Map.Entry<String, Drawable> entry : icons.entrySet()) {
            Drawable live = DadaIconStyle.preview(context, entry.getKey(), title);
            if (live != null) entry.setValue(live);
        }
    }

    /** Part of the name under which the page keeps those icons: other colours are other icons. */
    public static long stamp(File file) {
        Context context = rb.o.b;
        long colours = context.getColor(android.R.color.system_accent1_100) * 31L + context.getColor(android.R.color.system_neutral1_800);
        return file.lastModified() ^ colours * 31 ^ context.getResources().getConfiguration().uiMode;
    }

    /** The two small icons in the tile of a style. */
    public static Bitmap tile(String path, pb.a style) {
        Bitmap picture = BitmapFactory.decodeFile(path);
        if (picture == null || !DadaIconStyle.isDynamic(style.a)) return picture;
        int size = picture.getHeight(), second = picture.getWidth() - size, top = 0, first = 0;
        if (DadaIconStyle.isGlass(style.a)) {
            float scale = picture.getWidth() / GLASS_WIDTH;
            size = Math.round(GLASS_TILE * scale);
            first = top = Math.round(GLASS_TOP * scale);
            second = Math.round(GLASS_SECOND * scale);
        }
        Rect[] tiles = {new Rect(first, top, first + size, top + size), new Rect(second, top, second + size, top + size)};
        Bitmap live = DadaIconStyle.paint(rb.o.b, picture, style.a, TILE_ICONS, tiles);
        return live != null ? live : picture;
    }

    /** Honor keeps the names of its two glass styles in a list. The page also shows these styles first, in this order. */
    public static String[] glassStyles(String[] titles) {
        String[] own = DadaIconStyle.GLASS, result = Arrays.copyOf(titles, titles.length + own.length);
        System.arraycopy(own, 0, result, titles.length, own.length);
        return result;
    }

    private static boolean isDynamic(Context context) {
        return DadaIconStyle.isDynamic(shown(context));
    }

    /** The title of the style in the preview, null for "Color". */
    private static String shown(Context context) {
        LauncherIconInfo info = HomeEditViewModel.y();
        if (info.getIconColorType() > NO_COLOUR) return null;
        String tapped = info.getIconStyleTitle();
        if (!TextUtils.isEmpty(tapped)) return tapped;
        String saved = info.getIconZipPath();   // A saved home screen, or the theme in use: only the provider knows that one's icons.
        String title = TextUtils.isEmpty(saved) || saved.startsWith(IN_USE) ? null : read(new File(saved, "theme_meta.json"));
        return title != null ? title : ed.c.d(context);
    }

    private static String read(File file) {
        try {
            JSONArray parts = new JSONObject(new String(Files.readAllBytes(file.toPath()), "UTF-8")).getJSONArray("component");
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.getJSONObject(i);
                if ("icon".equals(part.optString("type")) && part.has("title")) return part.getString("title");
            }
        } catch (java.io.IOException | org.json.JSONException error) {
            android.util.Log.i("LiveIcons", "no style name in " + file + ": " + error);
        }
        return null;
    }
}
