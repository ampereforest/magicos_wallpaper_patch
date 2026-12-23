package hihonor.android.hncube;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import java.io.FileOutputStream;

/** Test app: draws original | light | dark for every app with a launcher entry into its files folder. */
public final class IconSheet extends android.app.Activity {
    private static final int SIZE = 150, PAD = 12, COLUMNS = 5;

    @Override
    protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        new Thread(() -> {
            try { draw(this, getExternalFilesDir(null) + "/sheet.png"); } catch (Exception e) { android.util.Log.e("IconSheet", "failed", e); }
            finish();
        }).start();
    }

    /** The icon as the app ships it: Honor's Resources would return its own drawing. */
    private static Drawable raw(Resources resources, int id) throws Exception {
        android.util.TypedValue file = new android.util.TypedValue();
        resources.getValueForDensity(id, 640, file, true);
        if (file.string.toString().endsWith(".xml")) return Drawable.createFromXml(resources, resources.getAssets().openXmlResourceParser(file.assetCookie, file.string.toString()));
        try (java.io.InputStream in = resources.openRawResource(id)) { return new android.graphics.drawable.BitmapDrawable(resources, in); }
    }

    private static void draw(Context context, String target) throws Exception {
        PackageManager manager = context.getPackageManager();
        java.util.List<ResolveInfo> apps = manager.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        java.util.TreeMap<String, Drawable> icons = new java.util.TreeMap<>();
        for (ResolveInfo app : apps) {
            Resources resources = manager.getResourcesForApplication(app.activityInfo.applicationInfo);
            int id = app.getIconResource();
            if (id == 0) continue;
            try { icons.put(app.activityInfo.packageName, raw(resources, id)); } catch (Exception e) { android.util.Log.i("IconSheet", "" + e + " <- " + e.getCause()); }
        }
        int cell = 3 * SIZE + PAD * 3, row = SIZE + 34, rows = (icons.size() + COLUMNS - 1) / COLUMNS;
        Bitmap sheet = Bitmap.createBitmap(COLUMNS * cell, rows * row, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sheet);
        canvas.drawColor(0xFF777777);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTextSize(17);
        text.setColor(-1);
        int[][] schemes = {{0xFFC8EBC9, 0xFF2D4F33, 0xFF5C8062}, {0xFF2B322B, 0xFFC8EBC9, 0xFF91B493}};
        int i = 0;
        for (java.util.Map.Entry<String, Drawable> app : icons.entrySet()) {
            int x = i % COLUMNS * cell, y = i / COLUMNS * row;
            Drawable icon = app.getValue();
            boolean mono = icon instanceof AdaptiveIconDrawable && ((AdaptiveIconDrawable) icon).getMonochrome() != null;
            icon.setBounds(x, y, x + SIZE, y + SIZE);
            icon.draw(canvas);
            for (int s = 0; s < 2; s++) {
                long start = System.nanoTime();
                Bitmap made = DadaForcedIcon.create(icon, null, SIZE, schemes[s][0], schemes[s][1], schemes[s][2]);
                if (s == 0) android.util.Log.i("IconSheet", "" + app.getKey() + (mono ? " MONO" : "") + (made == null ? " NOTHING" : "") + " " + (System.nanoTime() - start) / 1000000 + " ms");
                if (made == null) continue;
                Path shape = new Path();
                int left = x + (s + 1) * (SIZE + PAD / 2);
                shape.addRoundRect(left, y, left + SIZE, y + SIZE, 40, 40, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(shape);
                canvas.drawBitmap(made, left, y, null);
                canvas.restore();
            }
            canvas.drawText((mono ? "*" : "") + app.getKey(), x, y + SIZE + 20, text);
            i++;
        }
        try (FileOutputStream out = new FileOutputStream(target)) { sheet.compress(Bitmap.CompressFormat.PNG, 100, out); }
    }
}
