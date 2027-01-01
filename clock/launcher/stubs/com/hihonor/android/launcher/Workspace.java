package com.hihonor.android.launcher;
import com.hihonor.android.launcher.model.bean.GridCell;
public abstract class Workspace extends android.view.ViewGroup {
    public Workspace(android.content.Context context) { super(context); }
    public boolean addInScreen(GridCell cell) { return false; }
    public CellLayout getScreenByIndex(int index) { return null; }
    public int getCurrentScreen() { return 0; }
    public void addNewScreen() {}
    public CellLayout getScreenById(long id) { return null; }
    public long getScreenIdByCellLayout(CellLayout page) { return 0; }
    public void removeBlankScreensExceptMain() {}
}
