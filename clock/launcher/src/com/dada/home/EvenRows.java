package com.dada.home;

import com.hihonor.android.launcher.Launcher;
import com.hihonor.android.launcher.layout.LayoutConfig;
import com.hihonor.android.launcher.layout.model.IconLayoutInfo;
import com.hihonor.android.launcher.layout.model.LauncherLayoutInfo;
import com.hihonor.android.launcher.layout.policy.layoutcalcstrategy.Layout4x7Strategy;
import com.hihonor.android.launcher.layout.policy.layoutcalcstrategy.LayoutAdjustmentResult;

/**
 * Home screen with 4 columns: the same gap between two rows of icons, between the last row and "Search", and between
 * "Search" and the dock. Honor's grid leaves the rest of the height above "Search". The gap follows from the space there is.
 */
public final class EvenRows {
    private static final int COLUMNS = 4;
    private static final int FEWEST_ROWS = 6;
    private static final int MOST_ROWS = 7;
    private static final float ROUNDING = 0.1f;
    private static final float LETTERS = 1.29f;     // From the top of a label to the end of its lowest letters, of the size of the font.

    private static float belowWidget;

    private EvenRows() {}

    /** Free height that a widget keeps in its last row, so that it is not closer to the icons below than they are to each other. */
    public static float belowWidget() {
        return belowWidget;
    }

    /** Called by Layout4x7Strategy after the first calculation of the layout. Null leaves the layout as it is. */
    public static LayoutAdjustmentResult adjust(LauncherLayoutInfo layout, LayoutConfig config) {
        belowWidget = 0;
        Launcher launcher = Launcher.getLauncher();
        int rows = layout.getWorkspace().getCellNumY();
        if (launcher == null || launcher.isInMultiWindowMode() || config.isLand() || config.getCellNumX() != COLUMNS
                || rows < FEWEST_ROWS || rows > MOST_ROWS) return null;
        Layout4x7Strategy honor = new Layout4x7Strategy();
        Layout4x7Strategy.Layout4x7Params place = honor.collectLayoutParams(launcher, layout, config);
        float dockTop = place.screenHeight - place.quickNaviBottomMargin + honor.calculateSpacing(place).searchToDockA;
        float firstRow = layout.getWorkspace().getFirstLineTop();
        float height = layout.getWorkspace().getCellHeight();
        IconLayoutInfo icon = layout.getIcon();
        float iconTop = icon.getPaddingTop() + (icon.getIconSize() - icon.getIconVisibleSize()) / 2;
        float content = icon.getPaddingTop() + icon.getIconSize() + icon.getIconToTitlePadding() + LETTERS * icon.getFontSize() - iconTop;
        // Icons stand in the middle of a cell or at its top, so they move down by half of what the cell grows, or not at all.
        float moves = Math.abs(icon.getPaddingTop() - (height - icon.getRealHeight()) / 2) < 1 ? 0.5f : 0;
        // dock = firstRow + iconTop + rows * content + searchHeight + (rows + 1) * gap, and a cell is content + gap high.
        // The launcher uses whole pixels, so the two gaps around "Search" share what is left.
        float cell = (float) Math.floor((dockTop - firstRow - iconTop + moves * height + content - place.userSearchEnterHeight) / (rows + 1 + moves));
        float lastLabel = firstRow + iconTop + moves * (cell - height) + (rows - 1) * cell + content;
        float gap = (dockTop - lastLabel - place.userSearchEnterHeight) / 2;
        if (cell <= content || gap <= 0) return null;
        belowWidget = cell - content - (iconTop + moves * (cell - height));
        LayoutAdjustmentResult result = new LayoutAdjustmentResult();
        result.setNewCellHeightRatio((cell + ROUNDING) / layout.getWorkspace().getCellWidth());
        result.setNewUserSearchBottom(Math.round(place.screenHeight - dockTop + gap));
        return result;
    }
}
