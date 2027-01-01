package com.dada.clock;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AnimationUtils;

/**
 * The lock screen's window stays until the digits here are on the screen, and the digits here move once it is gone. Both sides
 * only send a notification for an address that has no value.
 */
final class Handover extends ContentObserver {
    private static final Uri READY = Settings.Global.getUriFor("dada_clock_ready");
    private static final Uri GONE = Settings.Global.getUriFor("dada_clock_gone");
    static final int LIMIT_MS = 200;
    private static final int SHOWN_MS = 33;
    private static final Uri FADED = Settings.Global.getUriFor("dada_clock_faded");
    private static final Uri SOLID = Settings.Global.getUriFor("dada_clock_solid");
    private static ContentObserver listener;
    private static boolean faded;

    private final View view;
    private final ContentResolver resolver;
    private long first;
    private long start;
    private boolean gone;

    Handover(View view) {
        super(new Handler(Looper.getMainLooper()));
        this.view = view;
        resolver = view.getContext().getContentResolver();
        resolver.registerContentObserver(GONE, false, this);
    }

    /** SystemUI says when a PIN's swipe has faded the lock screen's digits. Called once, when the launcher first leaves. */
    static void listen(ContentResolver resolver) {
        if (listener != null) return;
        listener = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean self, Uri uri) {
                faded = FADED.equals(uri);
            }
        };
        resolver.registerContentObserver(FADED, false, listener);
        resolver.registerContentObserver(SOLID, false, listener);
    }

    /** True when the digits are not on the lock screen any more. Asked once for each unlock. */
    static boolean takeFaded() {
        boolean was = faded;
        faded = false;
        return was;
    }

    /** With the animation's first frame. The window manager shows this window a moment after its first frame: without the wait one black frame could appear. */
    void begin() {
        view.getViewTreeObserver().registerFrameCommitCallback(() -> view.postDelayed(() -> resolver.notifyChange(READY, null), SHOWN_MS));
        view.invalidate();
    }

    @Override
    public void onChange(boolean self) {
        gone = true;
    }

    /** How far a movement of this length is, 0 to 1. */
    float part(int duration) {
        long now = AnimationUtils.currentAnimationTimeMillis();
        if (first == 0) first = now;
        if (start == 0 && (gone || now - first > LIMIT_MS)) start = now;
        return start == 0 ? 0 : Math.min(1, (float) (now - start) / duration);
    }

    void end() {
        resolver.unregisterContentObserver(this);
    }
}
