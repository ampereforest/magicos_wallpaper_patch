package com.dada.clock;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import com.hihonor.android.launcher.CellLayout;
import com.hihonor.android.launcher.ItemInfo;
import com.hihonor.android.launcher.Launcher;
import com.hihonor.android.launcher.Workspace;
import com.hihonor.android.launcher.model.ModelWriter;
import com.hihonor.android.launcher.model.bean.GridCell;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The largest size needs one more row. What is below moves down one row; what has no place there goes to the first free
 * cells of the next pages. All of it comes back when the widget shrinks.
 */
final class WidgetCells {
    private static final int ROWS = 2;
    private static final int MOVE_MS = 300;
    private static final int DESKTOP = -100;

    private final View widget;
    private final CellLayout page;
    private final ViewGroup cells;
    private final Context context;

    private WidgetCells(View widget) {
        this.widget = widget;
        cells = (ViewGroup) widget.getParent();
        page = (CellLayout) cells.getParent();
        context = page.getContext();
    }

    /** On a page with rows that this class can change. */
    static boolean isOnPage(View widget) {
        return widget.getParent() instanceof ViewGroup && widget.getParent().getParent() instanceof CellLayout
                && !((CellLayout) widget.getParent().getParent()).isTransposableLayout();     // Rows and columns swap there.
    }

    /** A new grid gives the widget its first height again. */
    static boolean lostRow(View widget) {
        return isOnPage(widget) && params(widget).cellVSpan == ROWS;
    }

    /** False when there is no room; the user is told so. */
    static boolean fit(View widget, boolean large, SharedPreferences saved, String key) {
        if (!isOnPage(widget)) return true;
        WidgetCells cells = new WidgetCells(widget);
        String pushedKey = key + "pushed";
        String awayKey = key + "away";
        Set<String> pushed = saved.getStringSet(pushedKey, null);
        int rows = params(widget).cellVSpan;
        if (large && rows == ROWS) {
            List<View> below = new ArrayList<>();
            List<View> leaving = new ArrayList<>();
            Set<String> away = new HashSet<>();
            if (!cells.below(below, leaving) || !cells.sendAway(leaving, away)) {
                Toast.makeText(widget.getContext(), text(widget, "out_of_space_screen"), Toast.LENGTH_SHORT).show();
                return false;
            }
            cells.move(below, 1, rows + 1);
            Set<String> ids = new HashSet<>();
            for (View view : below) ids.add(id(view));
            saved.edit().putStringSet(pushedKey, ids).putStringSet(awayKey, away).apply();
        } else if (!large && pushed != null) {
            if (rows == ROWS + 1) {
                cells.move(cells.returning(pushed), -1, ROWS);
                cells.bringBack(saved.getStringSet(awayKey, Set.of()));
            }
            saved.edit().remove(pushedKey).remove(awayKey).apply();
        }
        return true;
    }

    /** Finds what moves down for one more row and what has to leave the page. False when the widget itself has no room. */
    private boolean below(List<View> moving, List<View> leaving) {
        Rect grown = place(widget);
        grown.bottom++;
        if (grown.bottom > page.getCountY()) return false;
        List<Rect> taken = new ArrayList<>(List.of(grown));
        for (int i = 0; i < taken.size(); i++) {
            for (int j = 0; j < cells.getChildCount(); j++) {
                View view = cells.getChildAt(j);
                Rect place = place(view);
                if (view == widget || moving.contains(view) || leaving.contains(view) || !Rect.intersects(place, taken.get(i))) continue;
                place.offset(0, 1);
                if (place.bottom > page.getCountY()) {
                    leaving.add(view);
                    continue;
                }
                moving.add(view);
                taken.add(place);
            }
        }
        return true;
    }

    /** To the first free cells of the pages after this one; a new page comes last. Remembers where each one was. */
    private boolean sendAway(List<View> views, Set<String> away) {
        Workspace workspace = Launcher.getLauncher().getWorkspace();
        for (View view : views) {
            CellLayout.LayoutParams place = params(view);
            int[] cell = new int[2];
            CellLayout target = pageWithRoom(workspace, place.cellHSpan, place.cellVSpan, cell);
            if (target == null) {
                int pages = workspace.getChildCount();
                workspace.addNewScreen();
                if (workspace.getChildCount() > pages) target = pageWithRoom(workspace, place.cellHSpan, place.cellVSpan, cell);
            }
            if (target == null) {
                bringBack(away);
                away.clear();
                return false;
            }
            away.add(id(view) + ":" + place.cellX + ":" + place.cellY);
            transfer(workspace, view, page, target, cell[0], cell[1]);
        }
        return true;
    }

    private CellLayout pageWithRoom(Workspace workspace, int spanX, int spanY, int[] cell) {
        int step = workspace.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
        for (int i = workspace.indexOfChild(page) + step; i >= 0 && i < workspace.getChildCount(); i += step) {
            CellLayout candidate = workspace.getChildAt(i) instanceof CellLayout ? (CellLayout) workspace.getChildAt(i) : null;
            if (candidate != null && !candidate.isPlusScreen() && candidate.findCellForSpan(cell, spanX, spanY)) return candidate;
        }
        return null;
    }

    /** What left the page and still has its cells free here. */
    private void bringBack(Set<String> away) {
        Workspace workspace = Launcher.getLauncher().getWorkspace();
        for (String entry : away) {
            String[] parts = entry.split(":");
            for (int i = 0; i < workspace.getChildCount(); i++) {
                CellLayout other = workspace.getChildAt(i) instanceof CellLayout ? (CellLayout) workspace.getChildAt(i) : null;
                View view = other == null || other == page ? null : withId(other.getShortcutsAndWidgets(), parts[0]);
                if (view == null) continue;
                Rect place = place(view);
                place.offsetTo(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                if (isFree(place)) transfer(workspace, view, other, page, place.left, place.top);
                break;
            }
        }
        if (!away.isEmpty()) workspace.removeBlankScreensExceptMain();
    }

    private boolean isFree(Rect place) {
        if (place.bottom > page.getCountY()) return false;
        for (int i = 0; i < cells.getChildCount(); i++) if (Rect.intersects(place(cells.getChildAt(i)), place)) return false;
        return true;
    }

    private void transfer(Workspace workspace, View view, CellLayout from, CellLayout to, int x, int y) {
        CellLayout.LayoutParams place = params(view);
        from.removeView(view);
        GridCell cell = new GridCell(to.buildGridCellIndex(x, y).setScreenId(workspace.getScreenIdByCellLayout(to)).setContainer(DESKTOP),
                view, place.cellHSpan, place.cellVSpan);
        workspace.addInScreen(cell);
        ModelWriter.updateItemInDatabase(context, (ItemInfo) view.getTag(), cell);
    }

    private static View withId(ViewGroup cells, String id) {
        for (int i = 0; i < cells.getChildCount(); i++) if (id(cells.getChildAt(i)).equals(id)) return cells.getChildAt(i);
        return null;
    }

    /** What moved down and has free cells above it. */
    private List<View> returning(Set<String> pushed) {
        List<View> moving = new ArrayList<>();
        for (int i = 0; i < cells.getChildCount(); i++) if (pushed.contains(id(cells.getChildAt(i)))) moving.add(cells.getChildAt(i));
        boolean changed = true;
        while (changed) changed = moving.removeIf(view -> !free(view, moving));
        return moving;
    }

    private boolean free(View view, List<View> moving) {
        Rect above = place(view);
        above.offset(0, -1);
        for (int i = 0; i < cells.getChildCount(); i++) {
            View other = cells.getChildAt(i);
            Rect place = place(other);
            if (other == widget) place.bottom--;
            else if (moving.contains(other)) place.offset(0, -1);
            if (other != view && Rect.intersects(place, above)) return false;
        }
        return above.top >= 0;
    }

    private void move(List<View> views, int down, int widgetRows) {
        page.markCellsAsUnoccupiedForView(widget);
        for (View view : views) page.markCellsAsUnoccupiedForView(view);
        CellLayout.LayoutParams own = params(widget);
        own.cellVSpan = widgetRows;
        own.isLockedToGrid = true;
        page.markCellsAsOccupiedForView(widget);
        save(widget);
        widget.requestLayout();
        for (View view : views) {
            CellLayout.LayoutParams place = params(view);
            page.animateChildToPosition(view, place.cellX, place.cellY + down, MOVE_MS, 0, true, false, true);
            page.markCellsAsOccupiedForView(view);
            save(view);
        }
    }

    private void save(View view) {
        ItemInfo item = (ItemInfo) view.getTag();
        CellLayout.LayoutParams place = params(view);
        ModelWriter.updateItemInDatabase(context, item, new GridCell(page.buildGridCellIndex(place.cellX, place.cellY)
                .setScreenId(item.getScreenId()).setContainer(item.getContainer()), null, place.cellHSpan, place.cellVSpan));
    }

    private static Rect place(View view) {
        CellLayout.LayoutParams place = params(view);
        return new Rect(place.cellX, place.cellY, place.cellX + place.cellHSpan, place.cellY + place.cellVSpan);
    }

    private static CellLayout.LayoutParams params(View view) {
        return (CellLayout.LayoutParams) view.getLayoutParams();
    }

    private static String id(View view) {
        return view.getTag() instanceof ItemInfo ? String.valueOf(((ItemInfo) view.getTag()).getId()) : "";
    }

    private static String text(View view, String name) {
        return view.getResources().getString(view.getResources().getIdentifier(name, "string", view.getContext().getPackageName()));
    }
}
