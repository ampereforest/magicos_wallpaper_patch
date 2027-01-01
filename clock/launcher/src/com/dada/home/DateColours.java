package com.dada.home;

import android.content.Context;
import android.content.res.Configuration;
import hihonor.android.hncube.DadaGlass;

/** Weekday and date in the themed calendar icon. */
public final class DateColours {
    private DateColours() { }

    /**
     * colours: tile, weekday, date. They are all zero (nothing visible) if the launcher finds no colour set for its
     * stored colour type; a blank date then stayed until midnight. A glass style keeps its half of the palette in both modes.
     */
    public static int[] complete(Context context, int[] colours) {
        boolean night = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        Boolean style = DadaGlass.night();
        if (style != null && style != night) {
            night = style;
            colours[1] = colours[2] = 0;
        }
        if (colours[1] == 0) colours[1] = context.getColor(night ? android.R.color.system_accent1_100 : android.R.color.system_accent1_700);
        if (colours[2] == 0) colours[2] = context.getColor(night ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        return colours;
    }
}
