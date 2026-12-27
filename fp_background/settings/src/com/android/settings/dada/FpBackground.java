package com.android.settings.dada;

import android.content.Context;
import android.content.res.Resources;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Lock screen fingerprint background", the first section of the page Fingerprint style. SystemUI draws the circle (FpGlass). */
public final class FpBackground implements View.OnClickListener {
    private static final String SETTING = "dada_fp_background";
    private static final int[] PERCENT = {0, 125, 150, 200, 250};
    private static final int LAYOUT_NONE_TILE = 0x7f0d0205;
    private static final int LAYOUT_TILE = 0x7f0d0206;
    private static final int LAYOUT_PAGE = 0x7f0d0207;
    private static final int ID_TOP = 0x7f0a0577;
    private static final int ID_TILE_ICON = 0x7f0a07d8;
    private static final int ID_PREVIEW_ICON = 0x7f0a07fa;
    private static final int DIMEN_GAP = 0x7f07098a;
    private static final int DIMEN_START = 0x7f07031c;
    /** Size of the icon in a tile, as part of the tile: the 250 % circle must fit. */
    private static final float TILE_ICON = 0.34f;

    private static int sChosen;

    private final View[] mTiles = new View[PERCENT.length];
    private final GlassCircle mPreview;

    private FpBackground(View page) {
        Context context = page.getContext();
        ViewGroup top = page.findViewById(ID_TOP);
        ViewGroup column = (ViewGroup) top.getParent();
        ImageView icon = page.findViewById(ID_PREVIEW_ICON);
        sChosen = Settings.Secure.getInt(context.getContentResolver(), SETTING, 0);

        View frame = ((ViewGroup) icon.getParent()).getChildAt(0);
        mPreview = new GlassCircle(icon, frame);
        mPreview.setPercent(sChosen);
        frame.setForeground(mPreview);

        View row = createRow(context, icon);
        int index = column.indexOfChild(top) + 1;
        // The section below now follows a row of tiles, as the last one does: give it the same distance.
        View next = column.getChildAt(index);
        View last = column.getChildAt(index + 2);
        ((ViewGroup.MarginLayoutParams) next.getLayoutParams()).topMargin = ((ViewGroup.MarginLayoutParams) last.getLayoutParams()).topMargin;
        column.addView(row, index);
        column.addView(createTitle(context), index);
        select(sChosen);
        // Icons are chosen on the same page: draw the circles again when the icon in the frame is another one.
        icon.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (mPreview.iconChanged()) {
                frame.invalidate();
                for (View tile : mTiles) {
                    tile.findViewById(ID_TILE_ICON).invalidate();
                }
            }
            return true;
        });
    }

    /** Called with the inflated page. */
    public static void install(View page) {
        new FpBackground(page);
    }

    /** Called when Apply was pressed. */
    public static void apply(View button) {
        if (button.getId() == 0x7f0a01fd) {
            Settings.Secure.putInt(button.getContext().getContentResolver(), SETTING, sChosen);
        }
    }

    @Override
    public void onClick(View tile) {
        select((Integer) tile.getTag());
    }

    private void select(int percent) {
        sChosen = percent;
        for (int i = 0; i < PERCENT.length; i++) {
            mTiles[i].setSelected(PERCENT[i] == percent);
        }
        mPreview.setPercent(percent);
    }

    /** The titles of this page come from its layout; a second copy of the layout gives one more title in the same style. */
    private static View createTitle(Context context) {
        View copy = LayoutInflater.from(context).inflate(LAYOUT_PAGE, new FrameLayout(context), false);
        TextView text = findTitle(copy.findViewById(ID_TOP));
        View container = (View) text.getParent();
        ((ViewGroup) container.getParent()).removeView(container);
        text.setId(View.generateViewId());
        text.setText("Lock screen fingerprint background");
        return container;
    }

    private static TextView findTitle(View top) {
        ViewGroup column = (ViewGroup) top.getParent();
        return (TextView) ((ViewGroup) column.getChildAt(column.indexOfChild(top) + 1)).getChildAt(0);
    }

    private View createRow(Context context, ImageView icon) {
        Resources resources = context.getResources();
        int gap = resources.getDimensionPixelSize(DIMEN_GAP);
        LinearLayout row = new LinearLayout(context);
        int start = resources.getDimensionPixelSize(DIMEN_START);
        row.setPaddingRelative(start, 0, start, 0);
        for (int i = 0; i < PERCENT.length; i++) {
            View tile = LayoutInflater.from(context).inflate(PERCENT[i] == 0 ? LAYOUT_NONE_TILE : LAYOUT_TILE, row, false);
            tile.setId(View.generateViewId());
            tile.setTag(PERCENT[i]);
            tile.setOnClickListener(this);
            tile.setContentDescription(PERCENT[i] == 0 ? "Off" : PERCENT[i] + "%");
            ((ViewGroup.MarginLayoutParams) tile.getLayoutParams()).setMarginStart(i == 0 ? 0 : gap);
            if (PERCENT[i] > 0) {
                ImageView picture = tile.findViewById(ID_TILE_ICON);
                picture.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
                GlassCircle circle = new GlassCircle(icon, TILE_ICON);
                circle.setPercent(PERCENT[i]);
                picture.setImageDrawable(circle);
            }
            mTiles[i] = tile;
            row.addView(tile);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        return scroll;
    }
}
