package com.hihonor.android.launcher.wallpaper;
public interface IWallpaperBlurMgr {
    android.graphics.Bitmap getDefaultOrBlurScaledWallpaper(BlurStyle style, boolean transparent, boolean card);
    boolean isBlurScaledWallpaperExist(BlurStyle style);
}
