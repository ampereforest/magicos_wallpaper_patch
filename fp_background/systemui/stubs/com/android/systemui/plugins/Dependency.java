package com.android.systemui.plugins;
public abstract class Dependency {
    public static final class DependencyKey<V> { }
    public static <T> T get(Class<T> type) { return null; }
    public static <T> T get(DependencyKey<T> key) { return null; }
}
