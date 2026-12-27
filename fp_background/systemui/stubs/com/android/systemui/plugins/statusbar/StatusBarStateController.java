package com.android.systemui.plugins.statusbar;
public interface StatusBarStateController {
    interface StateListener {
        default void onDozeAmountChanged(float linear, float eased) { }
        default void onDozingChanged(boolean dozing) { }
        default void onStateChanged(int state) { }
    }
    void addCallback(StateListener listener);
    void removeCallback(StateListener listener);
    float getDozeAmount();
}
