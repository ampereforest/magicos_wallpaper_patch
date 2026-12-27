package com.android.settings.dada;

import android.content.Context;
import android.os.Bundle;
import androidx.preference.PreferenceScreen;
import com.hihonor.settingslib.SettingsPreferenceFragment;
import java.util.List;

/** Native MagicOS "[<] Colors" Settings fragment (rootless Material You coloring system). */
public class ColorsFragment extends SettingsPreferenceFragment {
    private static final int PREVIEW_WALLPAPER = 400;
    private ColorsView mColorsView;

    @Override
    public int getMetricsCategory() {
        return KenasPatchPages.METRICS_CATEGORY;
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (getActivity() != null) {
            getActivity().setTitle("Colors");
        }
        PreferenceScreen screen = getPreferenceManager().a(getPrefContext());
        screen.setTitle("Colors");
        setPreferenceScreen(screen);
    }

    @Override
    public android.view.View onCreateView(android.view.LayoutInflater inflater,
            android.view.ViewGroup container, Bundle state) {
        android.view.View stock = super.onCreateView(inflater, container, state);
        getListView().setVisibility(android.view.View.GONE);
        android.widget.FrameLayout host = new android.widget.FrameLayout(getActivity());
        host.addView(stock, -1, -1);
        mColorsView = new ColorsView(getActivity());
        host.addView(mColorsView, -1, -1);
        return host;
    }

    @Override
    public void onDestroyView() {
        mColorsView = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshFromWallpaper();
    }

    private void refreshFromWallpaper() {
        Context context = getActivity();
        if (context == null || mColorsView == null) return;
        List<ColorsEngine.Palette> palettes = ColorsEngine.loadPalettes(context);
        int active = ColorsEngine.findActiveIndex(context, palettes);
        mColorsView.bind(palettes, active);
        Context app = context.getApplicationContext();
        ColorsView view = mColorsView;
        new Thread(() -> {
            android.graphics.Bitmap wallpaper = ColorsEngine.homeWallpaper(app, PREVIEW_WALLPAPER);
            view.post(() -> {
                if (mColorsView == view) view.setWallpaper(wallpaper);
            });
        }, "dada-colors-wallpaper").start();
    }
}
