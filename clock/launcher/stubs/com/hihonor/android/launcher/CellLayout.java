package com.hihonor.android.launcher;
import android.view.View;
import com.hihonor.android.launcher.model.bean.GridCellIndex;
public abstract class CellLayout extends android.view.ViewGroup {
    public CellLayout(android.content.Context context) { super(context); }
    public static class LayoutParams extends android.view.ViewGroup.MarginLayoutParams {
        public int cellX, cellY, cellHSpan, cellVSpan;
        public boolean isLockedToGrid;
        public LayoutParams() { super(0, 0); }
    }
    public static class AnimToPosTarget {}
    public ShortcutAndWidgetContainer getShortcutsAndWidgets() { return null; }
    public boolean findCellForSpan(int[] found, int spanX, int spanY) { return false; }
    public boolean isPlusScreen() { return false; }
    public int getCountY() { return 0; }
    public boolean isTransposableLayout() { return false; }
    public void markCellsAsOccupiedForView(View view) {}
    public void markCellsAsUnoccupiedForView(View view) {}
    public GridCellIndex buildGridCellIndex(int x, int y) { return null; }
    public AnimToPosTarget animateChildToPosition(View view, int x, int y, int duration, int delay, boolean permanent, boolean adjustOccupied, boolean start) { return null; }
}
