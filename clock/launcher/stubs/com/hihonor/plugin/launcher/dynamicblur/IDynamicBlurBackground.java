package com.hihonor.plugin.launcher.dynamicblur;
public interface IDynamicBlurBackground {
    default android.graphics.Path getClipPath() { return null; }
    default int getClipType() { return 1; }
    default android.graphics.drawable.Drawable getStaticBackground() { return null; }
    default boolean isSupportDynamicBlur() { return true; }
    default void setStaticBackground(android.graphics.drawable.Drawable drawable) {}
}
