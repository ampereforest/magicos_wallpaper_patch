package com.android.server.pm;

import com.android.server.pm.pkg.PackageState;

/**
 * Apps rebuilt for this port carry the port's key instead of Honor's. They keep the signature permissions they had
 * as stock apps, but only as preinstalled, not updated apps with exactly that key.
 */
public final class DadaSignerTrust {
    private static final java.util.Set<String> REBUILT_APPS = java.util.Set.of(
            "com.hihonor.dsdscardmanager",
            "com.hihonor.android.thememanager",
            "com.hihonor.screenrecorder");

    private DadaSignerTrust() {
    }

    public static boolean allows(PackageState app) {
        return REBUILT_APPS.contains(app.getPackageName())
                && app.isSystem()
                && !app.isUpdatedSystemApp()
                && app.getAndroidPackage() != null
                && PackageManagerServiceUtils.isDadaSigner(app.getAndroidPackage().getSigningDetails());
    }
}
