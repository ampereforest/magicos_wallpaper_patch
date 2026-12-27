package com.dada.wallpaper;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.m;
import com.hihonor.uikit.hwrecyclerview.card.preference.HnCardPreference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import y5.l;

/** Injects the native MagicOS "Colors" entry below "Icons" in Settings > Home screen & style. */
public final class ColorsEntry {
    private static final String TAG = "DadaColorsEntry";
    private static final String KEY = "dada_colors_settings";
    private static final int LAYOUT_ROW = 0x7f0c009b;
    private static final int WIDGET_ARROW = 0x7f0c018b;
    private static final int MAGENTA = 0xFFEC407A;

    private ColorsEntry() {}

    /** Called at the end of y5.l.X0() after stock Home screen & style rows are populated. */
    public static void add(l fragment) {
        try {
            Preference groupPref = fragment.Q0("home_function_group1");
            if (!(groupPref instanceof PreferenceGroup)) {
                return;
            }
            PreferenceGroup group = (PreferenceGroup) groupPref;
            if (group.F(KEY) != null) {
                return;
            }
            Context context = fragment.I0();
            Preference icons = fragment.Q0("icon_settings");
            HnCardPreference row = new HnCardPreference(context);
            row.H = LAYOUT_ROW;
            setFinalField(row, "I", Integer.valueOf(WIDGET_ARROW));
            setFinalField(row, "l", KEY);
            row.h = "Colors";
            row.k = createMagentaIcon(context, icons);
            if (icons instanceof HnCardPreference) {
                HnCardPreference iconCard = (HnCardPreference) icons;
                if (iconCard.Q != null && row.Q != null) {
                    row.Q.d = iconCard.Q.d;
                    row.Q.e = iconCard.Q.e;
                }
            }
            row.f = new m() {
                @Override
                public boolean c(Preference preference) {
                    openColors(context);
                    return true;
                }
            };
            row.L = group;
            if (group.b != null) {
                row.p(group.b);
            }
            ArrayList list = group.S;
            int insertAt = list.size();
            if (icons != null) {
                int idx = list.indexOf(icons);
                if (idx >= 0) {
                    insertAt = idx + 1;
                }
            }
            list.add(insertAt, row);
            for (int i = 0; i < list.size(); i++) {
                ((Preference) list.get(i)).g = i;
            }
            group.n();
        } catch (Throwable t) {
            Log.e(TAG, "Failed to inject Colors row", t);
        }
    }

    private static void openColors(Context context) {
        try {
            Intent intent = new Intent("com.android.settings.dada.COLORS")
                    .setClassName("com.android.settings", "com.android.settings.Settings$WallpaperSettingsActivity");
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to open ColorsFragment", t);
        }
    }

    private static void setFinalField(Object target, String name, Object value) {
        try {
            Field f = Preference.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Throwable t) {
            Log.w(TAG, "Could not set field " + name, t);
        }
    }

    /** Native MagicOS flat Magenta (#EC407A) rounded-square icon with crisp white color droplet symbol. */
    private static Drawable createMagentaIcon(Context context, Preference icons) {
        // The preference adapter may not have loaded the XML icon yet.
        Drawable reference = icons == null ? null : icons.k;
        if (reference == null && icons != null && icons.j != 0) {
            reference = icons.a.getDrawable(icons.j);
        }
        int size = reference != null && reference.getIntrinsicWidth() > 0
                ? reference.getIntrinsicWidth()
                : Math.round(28f * context.getResources().getDisplayMetrics().density);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Preserve the stock Icons silhouette, including its antialiased edge.
        if (reference != null) {
            Rect bounds = reference.copyBounds();
            try {
                reference.setBounds(0, 0, size, size);
                reference.draw(c);
            } finally {
                reference.setBounds(bounds);
            }
            c.drawColor(MAGENTA, android.graphics.PorterDuff.Mode.SRC_IN);
        } else {
            float radius = size * 0.30f;
            p.setColor(MAGENTA);
            c.drawRoundRect(new RectF(0, 0, size, size), radius, radius, p);
        }

        // Crisp white color droplet symbol centered inside
        float cx = size * 0.50f;
        float topY = size * 0.21f;
        float botY = size * 0.78f;
        float dropR = size * 0.21f;
        float circleCy = botY - dropR;
        Path drop = new Path();
        drop.moveTo(cx, topY);
        drop.cubicTo(cx + dropR * 0.35f, topY + size * 0.14f,
                cx + dropR * 1.10f, circleCy - dropR * 0.65f,
                cx + dropR, circleCy);
        drop.arcTo(new RectF(cx - dropR, circleCy - dropR, cx + dropR, circleCy + dropR), 0f, 180f, false);
        drop.cubicTo(cx - dropR * 1.10f, circleCy - dropR * 0.65f,
                cx - dropR * 0.35f, topY + size * 0.14f,
                cx, topY);
        drop.close();

        p.setColor(0xFFFFFFFF);
        c.drawPath(drop, p);

        // Subtle magenta inner highlight arc inside droplet for crisp visual depth
        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        inner.setStyle(Paint.Style.STROKE);
        inner.setStrokeCap(Paint.Cap.ROUND);
        inner.setStrokeWidth(Math.max(1.5f, size * 0.055f));
        inner.setColor(MAGENTA);
        float hr = dropR * 0.56f;
        c.drawArc(new RectF(cx - hr, circleCy - hr, cx + hr, circleCy + hr), 25f, 70f, false, inner);

        BitmapDrawable drawable = new BitmapDrawable(context.getResources(), bmp);
        drawable.setBounds(0, 0, size, size);
        return drawable;
    }
}
