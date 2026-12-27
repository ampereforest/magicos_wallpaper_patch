package com.dada.systemui;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;

import com.android.magic.blur.BlurDecisionEngine;
import com.android.magic.blur.ControlCenterViewModel;
import com.android.systemui.doze.HnDozeServiceToggle;
import com.android.systemui.plugins.Dependency;
import com.android.systemui.plugins.statusbar.StatusBarStateController;
import com.android.systemui.qs.HwQsUtils;
import com.android.systemui.qs.QSPressAnimatorUtils;
import com.android.systemui.statusbar.notification.HwNotificationAreaCounter;
import com.hihonor.android.vieweffect.effects.api.HnGlobalLightEffect;
import com.hihonor.android.vieweffect.effects.api.HnShapeOutline;
import com.hihonor.android.vieweffect.effects.api.HnShapeOutlineProvider;
import com.hihonor.android.vieweffect.effects.api.HnVisualEffectFactory;
import com.hihonor.keyguard.fingerprint.FingerprintIconUtil;
import com.hihonor.keyguard.fingerprint.KeyguardFingerPrintView;
import com.hihonor.keyguard.util.KeyguardUtils;
import com.hihonor.systemui.magic.HwDependency;
import com.hihonor.systemui.magic.blur.BlurParametersConfig;
import com.hihonor.systemui.magic.transparentmode.TransparentModeManager;

/**
 * The glass circle behind the lock screen fingerprint icon: the material, the light and the spring of a round Quick
 * Settings tile, over the wallpaper of the lock screen. It follows the transparency mode and its level as a tile does. Settings > Fingerprint style chooses its size.
 */
public final class FpGlass implements View.OnAttachStateChangeListener, StatusBarStateController.StateListener,
        HnShapeOutlineProvider {
    /** 0 is off; 125, 150, 200 and 250 are percent of the circle around the icon. */
    static final String SETTING = "dada_fp_background";
    private static final String TAG = "FpGlass";
    private static final int VISIBLE_ALPHA = 64;
    /** The kinds of glass of BlurParametersConfig. */
    private static final int LIQUID = 2;
    private static final int FROSTED = 4;

    /** Messages to every view of the lock screen: the always-on display starts and stops. */
    private static final int DREAMING_STARTED = 38;
    private static final int DREAMING_STOPPED = 39;
    private static final int FADE_MS = 200;

    private static FpGlass sCurrent;
    /** How far the circle reaches above the highest pixel of the icon; the notifications move up by this. */
    private static int sGrowth;

    private final KeyguardFingerPrintView mParent;
    private final View mIcon;
    private final View mGlass;
    private final ContentObserver mObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
            resize();
        }
    };

    private HnGlobalLightEffect mLight;
    private Drawable mMeasuredIcon;
    private int mMeasuredSize;
    /** Radius of the circle around the visible part of the icon, and its reach upwards from the centre. */
    private float mIconRadius;
    private int mIconTop;
    private int mRadius;
    private boolean mPressed;
    private boolean mAsleep;

    private FpGlass(KeyguardFingerPrintView parent, View icon) {
        mParent = parent;
        mIcon = icon;
        mGlass = new View(parent.getContext());
        mGlass.setVisibility(View.GONE);
        mGlass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        parent.addView(mGlass, 0, new LinearLayout.LayoutParams(0, 0));
        parent.addOnAttachStateChangeListener(this);
    }

    /** Called when the view of the lock screen icon has been inflated. */
    public static void install(KeyguardFingerPrintView parent) {
        if (parent.mFingerPrintInScreenView != null) {
            new FpGlass(parent, parent.mFingerPrintInScreenView);
        }
    }

    /** Called when the icon was changed or gets its colour. */
    public static void iconChanged() {
        if (sCurrent != null) {
            sCurrent.resize();
        }
    }

    /** Called when the look of all glass surfaces is worked out again. */
    public static void restyle() {
        if (sCurrent != null) {
            sCurrent.updateGlass();
        }
    }

    /** What the lock screen treats as the top of the fingerprint area. */
    public static int topMargin() {
        return KeyguardUtils.getFingerTopMargin() - sGrowth;
    }

    /** Called with every message for the view of the lock screen icon. */
    public static void message(Message message) {
        if (sCurrent != null && (message.what == DREAMING_STARTED || message.what == DREAMING_STOPPED)) {
            sCurrent.setAsleep(message.what == DREAMING_STARTED);
        }
    }

    /** Called with every touch on the lower part of the lock screen. */
    public static void touch(MotionEvent event) {
        if (sCurrent != null) {
            sCurrent.onTouch(event);
        }
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        sCurrent = this;
        ContentResolver resolver = view.getContext().getContentResolver();
        resolver.registerContentObserver(Settings.Secure.getUriFor(SETTING), false, mObserver);
        StatusBarStateController state = Dependency.get(StatusBarStateController.class);
        state.addCallback(this);
        mAsleep = !view.getContext().getSystemService(PowerManager.class).isInteractive();
        resize();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        view.getContext().getContentResolver().unregisterContentObserver(mObserver);
        Dependency.get(StatusBarStateController.class).removeCallback(this);
        removeLight();
        if (sCurrent == this) {
            sCurrent = null;
        }
    }

    @Override
    public void onStateChanged(int state) {
        release();
        updateGlass();
    }

    @Override
    public void onDozingChanged(boolean dozing) {
        setAsleep(dozing);
    }

    /**
     * While the screen sleeps the icon can stay lit for a finger, alone or below the clock of the always-on display: these
     * show no circle. The full screen always-on display shows the lock screen with its wallpaper, so the circle stays.
     */
    private void setAsleep(boolean asleep) {
        release();
        boolean wakes = mAsleep && !asleep;
        mAsleep = asleep;
        boolean wasHidden = mGlass.getVisibility() != View.VISIBLE;
        show();
        if (wakes && wasHidden && mGlass.getVisibility() == View.VISIBLE) {
            mGlass.setAlpha(0);
            mGlass.animate().alpha(1).setDuration(FADE_MS);
        }
        updateGlass();
    }

    private void show() {
        boolean shown = mRadius > 0 && (!mAsleep || HnDozeServiceToggle.enableFullScreenAodWithAnimation(mParent.getContext()));
        mGlass.setVisibility(shown ? View.VISIBLE : mRadius > 0 ? View.INVISIBLE : View.GONE);
        Log.i(TAG, (mAsleep ? "asleep" : "awake") + ", circle " + (shown ? "shown" : "hidden"));
    }

    @Override
    public void getOutline(View view, HnShapeOutline outline) {
        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getWidth() / 2f);
    }

    private void resize() {
        int percent = Settings.Secure.getInt(mParent.getContext().getContentResolver(), SETTING, 0);
        int box = KeyguardUtils.getFingerViewHeight();
        if (box <= 0) {
            return;
        }
        measureIcon(box);
        int radius = percent > 0 ? Math.round(mIconRadius * percent / 100f) : 0;
        int growth = radius > 0 ? Math.max(0, radius - mIconTop) : 0;
        if (radius != mRadius) {
            mRadius = radius;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(2 * radius, 2 * radius);
            // The circle takes no space of its own and its centre lies on the centre of the icon below it.
            params.topMargin = box / 2 - radius;
            params.bottomMargin = -box / 2 - radius;
            mGlass.setLayoutParams(params);
            show();
            if (radius > 0) {
                addLight();
                updateGlass();
            } else {
                removeLight();
            }
            Log.i(TAG, percent + " %: icon " + mIconRadius + ", circle " + radius + ", notifications up " + growth);
        }
        if (growth != sGrowth) {
            sGrowth = growth;
            HwNotificationAreaCounter area = (HwNotificationAreaCounter) HwDependency.get(HwNotificationAreaCounter.class);
            if (area != null) {
                area.refreshAreaForClockStyleChange();
            }
        }
    }

    /** Find the visible part of the icon as it is drawn: scaled into a square box, centred. */
    private void measureIcon(int box) {
        Drawable source = FingerprintIconUtil.mFpDrawable;
        if (mMeasuredSize == box && (source == null || source == mMeasuredIcon)) {
            return;
        }
        mMeasuredSize = box;
        mMeasuredIcon = source;
        mIconRadius = mIconTop = box / 2;
        Drawable icon = source == null ? null : FingerprintIconUtil.getFingerprintIcon();
        if (icon == null || icon.getIntrinsicWidth() <= 0 || icon.getIntrinsicHeight() <= 0) {
            return;
        }
        float scale = Math.min((float) box / icon.getIntrinsicWidth(), (float) box / icon.getIntrinsicHeight());
        int width = Math.round(icon.getIntrinsicWidth() * scale);
        int height = Math.round(icon.getIntrinsicHeight() * scale);
        Bitmap bitmap = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888);
        icon.setBounds((box - width) / 2, (box - height) / 2, (box + width) / 2, (box + height) / 2);
        try {
            icon.draw(new Canvas(bitmap));
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "Icon cannot be measured", e);   // a bitmap that only the graphics chip can read
            return;
        }
        int[] pixels = new int[box * box];
        bitmap.getPixels(pixels, 0, box, 0, 0, box, box);
        bitmap.recycle();
        float centre = (box - 1) / 2f;
        float farthest = 0;
        int top = box;
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 >= VISIBLE_ALPHA) {
                float x = i % box - centre;
                float y = i / box - centre;
                farthest = Math.max(farthest, x * x + y * y);
                top = Math.min(top, i / box);
            }
        }
        if (farthest > 0) {
            mIconRadius = (float) Math.sqrt(farthest) + 0.5f;
            mIconTop = box / 2 - top;
        }
    }

    /**
     * Honor gives the tiles a darker material with a fixed lens when the panel lies over the lock screen. Here the tile of
     * the unlocked panel is wanted, whose blur, lens and light follow the level of the transparency mode; only the picture
     * behind the glass is that of the lock screen.
     */
    private void updateGlass() {
        TransparentModeManager mode = TransparentModeManager.getInstance();
        boolean transparent = mode.isTransparentModeOn();
        if (mLight != null) {
            mLight.switchTransparencyMode(transparent);
        }
        if (mRadius == 0 || !mGlass.isAttachedToWindow()) {
            return;
        }
        Context context = mParent.getContext();
        BlurParametersConfig glass = BlurDecisionEngine.getInstance(context).processState();
        if (glass.isNotSelectProvider) {
            return;     // not on the lock screen
        }
        boolean liveWallpaper = glass.isWindowBlur;
        Bitmap behind = glass.blurBitmap;
        float windowBlur = glass.blurRadius;
        if (transparent) {
            glass.initBulrParams(mode.isLiquidBlurType() ? LIQUID : FROSTED, null, false);
            glass.isWindowBlur = liveWallpaper;
            glass.blurBitmap = behind;
            if (liveWallpaper) {
                glass.blurRadius = windowBlur;      // one blur for the whole window, shared with the notifications
            }
        } else {
            HwQsUtils.setCustomRoundOutline(mGlass, context, mRadius);
        }
        glass.controlCornerRadius = mRadius;
        ((ControlCenterViewModel) Dependency.get(com.android.systemui.Dependency.CONTROL_CENTER_CARD_VIEW_MODEL)).turnOnViewBlur(mGlass, glass);
        Log.i(TAG, (transparent ? mode.isLiquidBlurType() ? "liquid" : "frosted" : "plain") + " level " + mode.getTransparentDegree()
                + ": blur " + glass.blurRadius + ", refraction " + glass.refraction + ", light " + glass.controlbrightness
                + ", behind " + (liveWallpaper ? "window" : behind == null ? "nothing" : behind.getWidth() + "x" + behind.getHeight()));
    }

    private void addLight() {
        removeLight();
        Context context = mParent.getContext();
        mLight = (HnGlobalLightEffect) HnVisualEffectFactory.createGlobalLightEffect("fingerprint_background");
        mLight.changeUiMode(context.getResources().getConfiguration().uiMode);
        mLight.applyVisualEffect(mParent);
        mLight.switchTransparencyMode(TransparentModeManager.getInstance().isTransparentModeOn());
        mLight.addLightObject(mGlass, this, false);
    }

    private void removeLight() {
        if (mLight != null) {
            mLight.unApply();
            mLight = null;
        }
    }

    private void onTouch(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            release();
            if (mRadius == 0 || !mGlass.isShown() || mParent.getAlpha() == 0 || !dispatchLight(event)) {
                return;
            }
            mPressed = true;
            animate(true);
        } else if (mPressed && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            dispatchLight(event);
            release();
        }
    }

    /** Pass the touch on in the circle's own coordinates; a first touch outside the circle is not passed on. */
    private boolean dispatchLight(MotionEvent event) {
        int[] corner = new int[2];
        mParent.getLocationOnScreen(corner);
        float x = event.getRawX() - corner[0] - mParent.getWidth() / 2f;
        float y = event.getRawY() - corner[1] - mParent.getHeight() / 2f;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && x * x + y * y > mRadius * mRadius) {
            return false;
        }
        if (mLight != null) {
            MotionEvent local = MotionEvent.obtain(event);
            local.setLocation(x + mRadius, y + mRadius);
            mLight.dispatchTouchEvent(mGlass, local);
            local.recycle();
        }
        return true;
    }

    private void release() {
        if (mPressed) {
            mPressed = false;
            animate(false);
        }
    }

    private void animate(boolean down) {
        QSPressAnimatorUtils.startAnimationWithTag(mGlass, down, true);
        QSPressAnimatorUtils.startAnimationWithTag(mIcon, down, true);
    }
}
