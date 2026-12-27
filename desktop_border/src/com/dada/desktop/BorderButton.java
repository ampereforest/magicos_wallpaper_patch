package com.dada.desktop;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Border button in the status area of the desktop taskbar. Filled: windows have a border. */
public final class BorderButton extends TextView {
    private static final String SETTING = "dada_desktop_border";
    private static final int ON = 0xFF256FFF; // MagicOS blue
    private static final int PRESSED = 0x22000000;

    private BorderButton(Context context, ColorStateList text) {
        super(context);
        setText("Border");
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        setGravity(Gravity.CENTER);
        setIncludeFontPadding(false);
        setPadding(px(10), 0, px(10), 0);
        setOnClickListener(view -> {
            Settings.Global.putInt(context.getContentResolver(), SETTING, isOn() ? 0 : 1);
            show(text);
        });
        show(text);
    }

    /** Puts the button in front of the first item of the row; clock gives the text colour of the taskbar. */
    public static void attach(LinearLayout row, TextView clock) {
        BorderButton button = new BorderButton(row.getContext(), clock.getTextColors());
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, button.px(20));
        layout.gravity = Gravity.CENTER_VERTICAL;
        layout.setMarginEnd(button.px(6));
        row.addView(button, 0, layout);
    }

    private void show(ColorStateList text) {
        boolean on = isOn();
        GradientDrawable chip = new GradientDrawable();
        chip.setCornerRadius(px(10));
        chip.setColor(on ? ON : 0);
        chip.setStroke(px(1), on ? ON : text.getDefaultColor() & 0xFFFFFF | 0x66000000);
        setBackground(new RippleDrawable(ColorStateList.valueOf(PRESSED), chip, null));
        setTextColor(on ? 0xFFFFFFFF : text.getDefaultColor());
        setContentDescription(on ? "Border on" : "Border off");
    }

    private boolean isOn() {
        return Settings.Global.getInt(getContext().getContentResolver(), SETTING, 1) != 0;
    }

    private int px(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
