package com.hihonor.android.thememanager.offline;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.net.ConnectivityManager;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.lifecycle.e0;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hihonor.android.thememanager.common.WallPaperInfo;
import com.hihonor.android.thememanager.common.themetoolbar.ThemeToolBar;
import com.hihonor.android.thememanager.hitop.mate.Slot;
import com.hihonor.android.thememanager.hitop.mate.SlotList;
import com.hihonor.android.thememanager.logic.recommend.ui.adapter.RecommendTypeAdapter;
import com.hihonor.android.thememanager.settingspersonalization.models.NewSystemSettingWallpaperMutiRecommendModel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Puts the wallpapers stored on the device into Settings > Home screen & style > Wallpapers.
 *
 * Online, two rows are added in front of the server's rows. Offline, the same two rows are shown above the
 * stock "No Internet connection" notice. Both use the page's own row type, so the cards look and scroll alike.
 */
public final class OfflineWallpapers {
    private static final String TAG = "OfflineWallpapers";
    private static final int PAGE_WALLPAPERS = 2301;
    private static final String ROW_9X16 = "9";           // SlotList.TYPE_9X16 as the server spells it
    private static final int HIDE_CARD_TEXT = 3;           // SlotList.DISPLAY_MODE_HIDE_TITLE_PRICE
    private static final String INDEX = "/product_h/etc/wallpaper/offline_index.tsv";
    private static final String MARK = "offline:";
    private static final int ID_NO_NETWORK = 0x7f090669;   // id/viewStubNoNetwork
    private static final int ID_NETWORK_BUTTON = 0x7f09021f;
    private static final int ID_NOTICE_ICON = 0x7f09021e;
    private static final int ID_TOOLBAR = 2131296992;      // id/hwtoolbar
    private static final int TITLE = 2131886427;           // string/list_wallpapers
    private static final int ICON_BACK = 2131231280;       // drawable/back_toolbar
    private static final int NOTICE_MIN_HEIGHT_DP = 170;
    private static final int NOTICE_RAISE_DP = 20;
    private static final int BUTTON_MARGIN_DP = 12;

    private OfflineWallpapers() {
    }

    /** Called with the server's rows just before they are shown; position 0 is the page's own top spacer. */
    public static void addRows(List<SlotList> rows, int page) {
        if (page != PAGE_WALLPAPERS || rows.isEmpty()) {
            return;
        }
        try {
            for (SlotList row : rows) {
                if (String.valueOf(get(row, "slotId")).startsWith(MARK)) {
                    return;
                }
            }
            rows.addAll(1, localRows());
        } catch (IOException | ReflectiveOperationException | RuntimeException e) {
            Log.e(TAG, "Local rows not added", e);
        }
    }

    /**
     * Themes > Me > Customize lists only wallpapers from theme packages and downloads. Adds the stock wallpapers that
     * are plain image files, after the first theme's own.
     */
    public static void addToCustomize(List<WallPaperInfo> wallpapers) {
        try {
            for (String[] field : index()) {
                if (!"stock".equals(field[0]) || !field[2].isEmpty()) {
                    continue;
                }
                WallPaperInfo wallpaper = new WallPaperInfo();
                wallpaper.r0();   // Marks it as preinstalled, so that it cannot be deleted.
                wallpaper.title = wallpaper.cnTitle = "Stock";
                wallpaper.designer = "";
                wallpaper.packagePath = field[1];
                wallpaper.n0(field[1]);
                wallpapers.add(Math.min(1, wallpapers.size()), wallpaper);
            }
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Local wallpapers not listed", e);
        }
    }

    /** Opens the stock apply screen for a wallpaper added by addToCustomize(). Returns false for every other one. */
    public static boolean openFromCustomize(Context context, WallPaperInfo wallpaper) {
        Activity activity = activityOf(context);
        if (activity == null) {
            return false;
        }
        try {
            for (String[] field : index()) {
                if (field[2].isEmpty() && field[1].equals(wallpaper.packagePath)) {
                    apply(activity, field[1], "");
                    return true;
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Local wallpapers not readable", e);
        }
        return false;
    }

    /** Puts the local rows above the notice in every "No Internet connection" view below root. */
    public static void attach(Activity activity, View root, int page) {
        View notice = page == PAGE_WALLPAPERS && root != null ? root.findViewById(ID_NO_NETWORK) : null;
        if (!(notice instanceof ViewGroup) || ((ViewGroup) notice).getChildCount() != 1) {
            return;
        }
        try {
            RecyclerView rows = nativeRows(activity);
            ViewGroup scroller = (ViewGroup) notice;
            View message = scroller.getChildAt(0);
            scroller.removeView(message);
            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.addView(rows, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            float density = activity.getResources().getDisplayMetrics().density;
            message.setMinimumHeight(Math.round(NOTICE_MIN_HEIGHT_DP * density));
            column.addView(message, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            View button = message.findViewById(ID_NETWORK_BUTTON);
            if (button != null) {
                ((ViewGroup.MarginLayoutParams) button.getLayoutParams()).bottomMargin =
                        Math.round(BUTTON_MARGIN_DP * density);
            }
            // The stock layout centres icon and text without regard to the button; keep them apart.
            ((View) message.findViewById(ID_NOTICE_ICON).getParent()).setTranslationY(-NOTICE_RAISE_DP * density);
            scroller.addView(column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            if (isOffline(activity)) {
                notice.setVisibility(View.VISIBLE);   // The page itself first waits up to 5 s for its server list.
                showTitle(activity);
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException e) {
            Log.e(TAG, "Local rows not shown", e);
        }
    }

    /** The page sets its title only after the server answered; offline the toolbar would stay empty. */
    private static void showTitle(Activity activity) {
        View toolbar = activity.findViewById(ID_TOOLBAR);
        if (toolbar instanceof ThemeToolBar) {
            ThemeToolBar bar = (ThemeToolBar) toolbar;
            bar.setTitle(activity.getString(TITLE));
            bar.setNavigationIcon(ICON_BACK);
            bar.setNavigationOnClickListener(view -> activity.finish());
        }
    }

    /** Opens the stock apply screen for a local card. Returns false for every other card. */
    public static boolean open(View card, Object item) {
        if (!(item instanceof Slot)) {
            return false;
        }
        try {
            String id = String.valueOf(get(item, "targetId"));
            Activity activity = activityOf(card.getContext());
            if (!id.startsWith(MARK) || activity == null) {
                return false;
            }
            String[] source = id.substring(MARK.length()).split("\\|", -1);
            new Thread(() -> apply(activity, source[0], source[1]), TAG).start();
            return true;
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "Card not readable", e);
            return false;
        }
    }

    private static void apply(Activity activity, String path, String entry) {
        try {
            String image = entry.isEmpty() ? path : extract(activity, path, entry);
            activity.runOnUiThread(() ->
                    com.hihonor.android.thememanager.wallpaper.b.d(activity, image, "unlock_wallpaper"));
        } catch (IOException e) {
            Log.e(TAG, "Wallpaper not readable: " + path, e);
        }
    }

    private static String extract(Context context, String archive, String entry) throws IOException {
        File folder = new File(context.getCacheDir(), "offline_wallpapers");
        String theme = new File(archive).getName().replace(".hwt", "");
        File image = new File(folder, theme + "_" + new File(entry).getName());
        if (image.length() > 0) {
            return image.getPath();
        }
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("No cache folder");
        }
        File partial = new File(folder, image.getName() + ".part");
        try (ZipFile zip = new ZipFile(archive);
             InputStream in = zip.getInputStream(zip.getEntry(entry));
             FileOutputStream out = new FileOutputStream(partial)) {
            byte[] buffer = new byte[1 << 16];
            for (int count = in.read(buffer); count > 0; count = in.read(buffer)) {
                out.write(buffer, 0, count);
            }
        }
        if (!partial.renameTo(image)) {
            throw new IOException("Cache file not stored");
        }
        return image.getPath();
    }

    private static RecyclerView nativeRows(Activity activity) throws IOException, ReflectiveOperationException {
        e0 models = (e0) firstConstructor(e0.class).newInstance(activity);
        NewSystemSettingWallpaperMutiRecommendModel model =
                (NewSystemSettingWallpaperMutiRecommendModel) models.a(NewSystemSettingWallpaperMutiRecommendModel.class);
        RecommendTypeAdapter adapter = new RecommendTypeAdapter(model.Y(), false);
        adapter.setNewData(localRows());
        RecyclerView rows = new RecyclerView(activity);
        rows.setLayoutManager(new LinearLayoutManager(activity));
        rows.setNestedScrollingEnabled(false);
        rows.setAdapter(adapter);
        return rows;
    }

    private static java.lang.reflect.Constructor<?> firstConstructor(Class<?> type) {
        for (java.lang.reflect.Constructor<?> constructor : type.getConstructors()) {
            if (constructor.getParameterCount() == 1) {
                return constructor;   // ViewModelProvider(ViewModelStoreOwner); its parameter type is obfuscated.
            }
        }
        throw new IllegalStateException("No ViewModelProvider constructor");
    }

    private static List<SlotList> localRows() throws IOException, ReflectiveOperationException {
        List<Slot> stock = new ArrayList<>();
        List<Slot> picks = new ArrayList<>();
        for (String[] field : index()) {
            Slot card = new Slot();
            set(card, "targetId", MARK + field[1] + "|" + field[2]);
            set(card, "preview", field[3]);
            ("stock".equals(field[0]) ? stock : picks).add(card);
        }
        List<SlotList> rows = new ArrayList<>();
        addRow(rows, "Stock", stock);
        addRow(rows, "Taro's Pick", picks);
        return rows;
    }

    /** Lines of kind, path, entry in the theme package, thumbnail. */
    private static List<String[]> index() throws IOException {
        List<String[]> lines = new ArrayList<>();
        for (String line : new String(Files.readAllBytes(new File(INDEX).toPath()), StandardCharsets.UTF_8).split("\n")) {
            String[] field = line.split("\t", -1);
            if (field.length == 4) {
                lines.add(field);
            }
        }
        return lines;
    }

    private static void addRow(List<SlotList> rows, String title, List<Slot> cards) throws ReflectiveOperationException {
        if (cards.isEmpty()) {
            return;
        }
        SlotList row = new SlotList();
        set(row, "slotId", MARK + title);
        set(row, "slotType", ROW_9X16);
        set(row, "title", title);
        set(row, "display", true);
        set(row, "appPage", PAGE_WALLPAPERS);
        set(row, "list", cards);
        set(row, "localRow", 1);
        set(row, "localColumn", cards.size());
        set(row, "localMore", false);
        set(row, "displayMode", HIDE_CARD_TEXT);
        rows.add(row);
    }

    private static boolean isOffline(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        return manager != null && manager.getActiveNetwork() == null;
    }

    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        return field(target, name).get(target);
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        field(target, name).set(target, value);
    }

    private static Field field(Object target, String name) throws NoSuchFieldException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
