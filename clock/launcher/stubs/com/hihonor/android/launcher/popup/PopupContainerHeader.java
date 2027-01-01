package com.hihonor.android.launcher.popup;
public abstract class PopupContainerHeader extends android.widget.FrameLayout {
    public PopupContainerHeader(android.content.Context context) { super(context); }
    public android.widget.LinearLayout getActionsView() { return null; }
    public static int getTextMaxWidth() { return 0; }
    public static void setTextMaxWidth(int width) {}
}
