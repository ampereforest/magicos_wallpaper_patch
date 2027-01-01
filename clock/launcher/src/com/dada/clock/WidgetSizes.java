package com.dada.clock;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.hihonor.android.launcher.Launcher;
import com.hihonor.android.launcher.LauncherAppWidgetInfo;
import com.hihonor.android.launcher.cardstyle.blur.WindowBlurUtil;
import com.hihonor.android.launcher.cardstyle.utils.ResUtils;
import com.hihonor.android.launcher.popup.PopupContainerHeader;

/** The clock widget's menu above "Remove": four sizes and "Enable transparency". Both are kept for every widget over restarts. */
public final class WidgetSizes {
    private static final String PROVIDER = "com.hihonor.android.totemweather.widget.aodwidget.AodWidgetWeatherProvider";
    private static final String SAVED = "dada_clock";
    private static final int SIZES = 4;
    private static final int ROW_DP = 60;
    private static final int ROW_PADDING_DP = 10;
    private static final int BUTTON_DP = 42;
    private static final int BUTTON_CORNER_DP = 12;
    private static final int MARK_SIDE_DP = 8;
    private static final int MARK_TOP_DP = 6;
    private static final int LABEL_ROOM_DP = 12;
    private static final int MENU_CLOSES_MS = 220;
    private static final int PAGE_READY_MS = 400;
    private static final String TRANSPARENCY = "Enable transparency";
    private static final float UNAVAILABLE = 0.4f;

    private WidgetSizes() {}

    /** Called by LauncherAppWidgetHostView when it is attached and when it gets new content. */
    public static void update(AppWidgetHostView host) {
        if (!isClock(host)) return;
        TallClock clock = TallClock.of(host);
        int size = saved(host.getContext()).getInt(key(host), TallClock.STOCK);
        if (size == SIZES) host.postDelayed(() -> keepRow(host), PAGE_READY_MS);
        if (clock != null) {
            clock.follow();
            return;
        }
        boolean transparent = isTransparent(host);
        if (size != TallClock.STOCK || transparent) TallClock.put(host, size, transparent);
    }

    /** After a change of the app grid the largest size needs its third row again. */
    private static void keepRow(AppWidgetHostView host) {
        if (!host.isAttachedToWindow() || !WidgetCells.lostRow(host)) return;
        Launcher launcher = Launcher.getLauncher();
        if (launcher == null || launcher.isWorkspaceLoading()) host.postDelayed(() -> keepRow(host), PAGE_READY_MS);
        else if (saved(host.getContext()).getInt(key(host), TallClock.STOCK) == SIZES) WidgetCells.fit(host, true, saved(host.getContext()), key(host));
    }

    /** Called by PopupContainerWithArrow after it has filled the menu of a widget. */
    public static void addTo(PopupContainerHeader menu, Object info) {
        AppWidgetHostView host = info instanceof LauncherAppWidgetInfo ? ((LauncherAppWidgetInfo) info).getHostView() : null;
        if (menu == null || host == null || !isClock(host) || TallClock.timeOf(host) == null) return;
        LinearLayout actions = menu.getActionsView();
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(row(menu, host), 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(menu, ROW_DP)));
        actions.addView(divider(menu), 1);
        actions.addView(transparency(menu, host), 2);
        actions.addView(divider(menu), 3);
        // The launcher takes the width from here too, but only after it has chosen the menu's place.
        PopupContainerHeader.setTextMaxWidth(Math.max(PopupContainerHeader.getTextMaxWidth(), labelWidth(actions.getChildAt(2))));
        menu.getLayoutParams().width = ResUtils.getFinalItemWidth(menu.getContext(), PopupContainerHeader.getTextMaxWidth());
    }

    /** setPopupTextWidth() measures with a smaller font than the menu has. */
    private static int labelWidth(View row) {
        TextView name = row.findViewById(id(row, "action_name", "id"));
        return (int) Math.ceil(name.getPaint().measureText(TRANSPARENCY)) + dp(row, LABEL_ROOM_DP);
    }

    private static View divider(View menu) {
        View divider = new View(menu.getContext());
        divider.setBackgroundColor(color(menu, "popup_list_divider_color"));
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        line.setMarginStart(dp(menu, 2 * ROW_PADDING_DP));
        line.setMarginEnd(dp(menu, 2 * ROW_PADDING_DP));
        divider.setLayoutParams(line);
        return divider;
    }

    /** Looks like "Remove"; while on, it is filled with the accent color. Without transparent icons there is no material to use. */
    private static View transparency(View menu, AppWidgetHostView host) {
        boolean on = isTransparent(host);
        ViewGroup row = (ViewGroup) Launcher.getLauncher(menu.getContext()).getLayoutInflater()
                .inflate(id(menu, "header_single_item", "layout"), null);
        TextView name = row.findViewById(id(menu, "action_name", "id"));
        ImageView icon = row.findViewById(id(menu, "action_icon", "id"));
        name.setText(TRANSPARENCY);
        name.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        icon.setImageResource(id(menu, on ? "icsvg_public_transparency_filled" : "icsvg_public_transparency", "drawable"));
        int content = on ? onAccent(menu) : color(menu, "deep_shortcut_text_primary_color");
        name.setTextColor(content);
        icon.setImageTintList(ColorStateList.valueOf(content));
        if (on) mark(row);
        row.setSelected(on);
        row.setEnabled(WindowBlurUtil.isGlobalBlurEnable());
        row.setAlpha(row.isEnabled() ? 1 : UNAVAILABLE);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(menu, ROW_DP)));
        row.setOnClickListener(view -> {
            Launcher.getLauncher(menu.getContext()).closeShortcutsContainer(true);
            saved(host.getContext()).edit().putBoolean(transparentKey(host), !on).apply();
            host.postDelayed(() -> TallClock.makeTransparent(host, !on), MENU_CLOSES_MS);
        });
        return row;
    }

    /** An inset background takes the view's padding away: the text must stay in line with "Remove". */
    private static void mark(View row) {
        int[] padding = {row.getPaddingLeft(), row.getPaddingTop(), row.getPaddingRight(), row.getPaddingBottom()};
        int side = dp(row, MARK_SIDE_DP);
        int top = dp(row, MARK_TOP_DP);
        row.setBackground(new InsetDrawable(accent(row), side, top, side, top));
        row.setPadding(padding[0], padding[1], padding[2], padding[3]);
    }

    private static View row(View menu, AppWidgetHostView host) {
        LinearLayout row = new LinearLayout(menu.getContext());
        row.setClickable(true);     // A tap between the buttons must not reach "Remove".
        row.setPadding(dp(menu, ROW_PADDING_DP), 0, dp(menu, ROW_PADDING_DP), 0);
        int current = saved(host.getContext()).getInt(key(host), TallClock.STOCK);
        for (int size = TallClock.STOCK; size <= SIZES; size++) {
            int chosen = size;
            View button = new View(menu.getContext());
            int line = size == current ? onAccent(menu) : color(menu, "deep_shortcut_text_primary_color");
            button.setForeground(new SizeIcon(size, line, dp(menu, 1)));
            button.setContentDescription(size + " / " + SIZES);
            button.setSelected(size == current);
            if (size == current) button.setBackground(accent(menu));
            button.setOnClickListener(view -> {
                Launcher.getLauncher(menu.getContext()).closeShortcutsContainer(true);     // The widget itself has no activity.
                if (chosen != current) resize(host, chosen);
            });
            LinearLayout cell = new LinearLayout(menu.getContext());
            cell.setGravity(android.view.Gravity.CENTER);
            cell.addView(button, new LinearLayout.LayoutParams(dp(menu, BUTTON_DP), dp(menu, BUTTON_DP)));
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        return row;
    }

    private static void resize(AppWidgetHostView host, int size) {
        host.postDelayed(() -> {
            if (!WidgetCells.fit(host, size == SIZES, saved(host.getContext()), key(host))) return;
            saved(host.getContext()).edit().putInt(key(host), size).apply();
            TallClock.morph(host, size);
        }, MENU_CLOSES_MS);
    }

    private static boolean isClock(AppWidgetHostView host) {
        ComponentName provider = host.getAppWidgetInfo() == null ? null : host.getAppWidgetInfo().provider;
        return provider != null && PROVIDER.equals(provider.getClassName());
    }

    private static SharedPreferences saved(Context context) {
        return context.getSharedPreferences(SAVED, Context.MODE_PRIVATE);
    }

    private static String key(AppWidgetHostView host) {
        return "size" + host.getAppWidgetId();
    }

    private static boolean isTransparent(AppWidgetHostView host) {
        return saved(host.getContext()).getBoolean(transparentKey(host), false);
    }

    private static String transparentKey(AppWidgetHostView host) {
        return "transparent" + host.getAppWidgetId();
    }

    /** What is chosen lies on the wallpaper's own accent color. */
    private static Drawable accent(View menu) {
        GradientDrawable mark = new GradientDrawable();
        mark.setCornerRadius(dp(menu, BUTTON_CORNER_DP));
        mark.setColor(menu.getContext().getColor(isDark(menu) ? android.R.color.system_accent1_700 : android.R.color.system_accent1_200));
        return mark;
    }

    private static int onAccent(View menu) {
        return menu.getContext().getColor(isDark(menu) ? android.R.color.system_accent1_100 : android.R.color.system_accent1_900);
    }

    private static boolean isDark(View view) {
        return view.getResources().getConfiguration().isNightModeActive();
    }

    private static int color(View view, String name) {
        return view.getContext().getColor(id(view, name, "color"));
    }

    @SuppressLint("DiscouragedApi")
    private static int id(View view, String name, String type) {
        return view.getResources().getIdentifier(name, type, view.getContext().getPackageName());
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
