package hihonor.android.hncube;

import android.app.ActivityThread;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

/**
 * The two glass styles keep the light or the dark half of the wallpaper's palette, whatever mode the phone is in.
 * CubeResources asks here for the colours and for Honor's drawings; without a glass style everything stays as it was.
 */
final class DadaPalette {
    private static final int PLATE = 0x020502a0;    // magic_appicon_bg_start1
    private static final Resources[] COLOURS = new Resources[2], DRAWINGS = new Resources[2];
    private static final int[] PLATES = new int[2];

    private DadaPalette() { }

    /** CubeResources.getAdaptResource(): the app's resources, in the mode of the style. */
    static Resources colours(Resources app) {
        Boolean night = DadaGlass.night();
        return night == null || app == null || isNight(app) == night ? app : forced(app, night);
    }

    /** CubeResources.getCubeResources(): Honor's drawings with these colours, or null without a glass style. */
    static Resources drawings() {
        Boolean night = DadaGlass.night();
        Resources colours = night == null ? null : colours(CubeResources.getCurrentAppResource());
        if (colours == null) return null;
        int slot = night ? 1 : 0, plate = colours.getColor(PLATE);
        synchronized (DadaPalette.class) {
            if (DRAWINGS[slot] == null || PLATES[slot] != plate) {
                DRAWINGS[slot] = CubeResources.dadaBuild(colours);
                PLATES[slot] = plate;
            }
            return DRAWINGS[slot];
        }
    }

    /** CubeResources.clearCache() */
    static void clear() {
        synchronized (DadaPalette.class) {
            DRAWINGS[0] = DRAWINGS[1] = null;
        }
    }

    private static Resources forced(Resources app, boolean night) {
        Context context = ActivityThread.currentApplication();
        if (context == null) return app;
        int slot = night ? 1 : 0;
        synchronized (DadaPalette.class) {
            if (COLOURS[slot] == null) {
                Configuration mode = new Configuration();
                mode.uiMode = night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
                COLOURS[slot] = context.createConfigurationContext(mode).getResources();   // Android keeps its palette up to date.
            }
            return COLOURS[slot];
        }
    }

    private static boolean isNight(Resources resources) {
        return (resources.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
