package com.dada.clock;

import android.animation.AnimatorSet;
import android.content.ContentResolver;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;

/**
 * The lock screen's window stays until the digits here are on the screen. The whole unlock animation waits for that moment, so
 * the digits and the icons move from the same frame on. Both sides only send a notification for an address that has no value.
 */
final class Handover extends ContentObserver {
    private static final Uri READY = Settings.Global.getUriFor("dada_clock_ready");
    private static final Uri GONE = Settings.Global.getUriFor("dada_clock_gone");
    private static final int LIMIT_MS = 200;
    private static final int SHOWN_MS = 33;
    private static final Uri FADED = Settings.Global.getUriFor("dada_clock_faded");
    private static final Uri SOLID = Settings.Global.getUriFor("dada_clock_solid");
    private static ContentObserver listener;
    private static boolean faded;

    private final View view;
    private final AnimatorSet unlock;
    private final ContentResolver resolver;
    private final Runnable limit = this::go;
    private boolean waiting;

    Handover(View view, AnimatorSet unlock) {
        super(new Handler(Looper.getMainLooper()));
        this.view = view;
        this.unlock = unlock;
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

    static boolean isFaded() {
        return faded;
    }

    /** True when the digits are not on the lock screen any more. Asked once for each unlock. */
    static boolean takeFaded() {
        boolean was = faded;
        faded = false;
        return was;
    }

    /** With the animation's first frame. The window manager shows this window a moment after its first frame: without the wait one black frame could appear. */
    void begin() {
        waiting = true;
        unlock.pause();
        view.postDelayed(limit, LIMIT_MS);
        view.getViewTreeObserver().registerFrameCommitCallback(() -> view.postDelayed(() -> resolver.notifyChange(READY, null), SHOWN_MS));
        view.invalidate();
    }

    @Override
    public void onChange(boolean self) {
        go();
    }

    private void go() {
        if (!waiting) return;
        waiting = false;
        view.removeCallbacks(limit);
        unlock.resume();
    }

    void end() {
        waiting = false;
        view.removeCallbacks(limit);
        resolver.unregisterContentObserver(this);
    }
}
