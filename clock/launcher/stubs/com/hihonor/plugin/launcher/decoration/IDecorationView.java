package com.hihonor.plugin.launcher.decoration;
public interface IDecorationView extends com.hihonor.plugin.launcher.dynamicblur.IDynamicBlurBackground {
    class DecorationType {
        public static int DYNAMIC_BLUR;
        public static int HIGHLIGHT_EDGE;
    }
    class HighlightEdgeType {
        public static int TYPE_2;
    }
    default int getBlurMaterialType() { return 0; }
    default int getDecorationType() { return 0; }
    default int getGlassType() { return 0; }
    default int getHighlightEdgeType() { return 0; }
}
