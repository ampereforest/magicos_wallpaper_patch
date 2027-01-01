package com.dada.clock;

import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.function.Consumer;

/** Finds clock texts and where their digits are on the screen. */
final class Digits {
    /** SystemUI writes, the launcher reads: "left top right bottom width height share text": the drawn digits, the screen, how much of its frame this text fills. */
    static final String SETTING = "dada_lock_clock";

    private Digits() {}

    static void eachText(View view, Consumer<TextView> action) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) action.accept((TextView) view);
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) eachText(group.getChildAt(i), action);
    }

    /** The ink of the text without its paddings, or null before the first layout. */
    static Rect onScreen(TextView text) {
        Layout layout = text.getLayout();
        if (layout == null || layout.getLineCount() != 1) return null;
        Rect ink = new Rect();
        String content = layout.getText().toString();
        text.getPaint().getTextBounds(content, 0, content.length(), ink);
        int[] place = new int[2];
        text.getLocationOnScreen(place);
        // One-line texts can have a layout a million pixels wide, which the scroll position makes up for.
        ink.offset(place[0] + text.getTotalPaddingLeft() - text.getScrollX() + Math.round(layout.getLineLeft(0)),
                place[1] + text.getTotalPaddingTop() - text.getScrollY() + layout.getLineBaseline(0));
        return ink.isEmpty() ? null : ink;
    }
}
