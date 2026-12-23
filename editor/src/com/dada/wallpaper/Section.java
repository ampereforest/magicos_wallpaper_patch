package com.dada.wallpaper;

import com.hihonor.mcs.intelligence.visionkit.data.BoundingBox;
import com.hihonor.mcs.intelligence.visionkit.data.VisionResult;
import com.hihonor.mcs.intelligence.visionkit.data.processingservice.composition.CompositionRect;
import com.hihonor.mcs.intelligence.visionkit.data.processingservice.composition.CompositionSolutionResult;
import com.hihonor.mcs.intelligence.visionkit.data.processingservice.composition.MultiCompositionResult;

/**
 * A picture that already has the shape of the screen is shown whole.
 *
 * The AI of the wallpaper editor always looks for a better section and enlarged such pictures by 1/0.85, off centre.
 */
public final class Section {
    private static final float SAME_SHAPE = 0.01f;

    private Section() {
    }

    /** result: answer of the AI for the picture request.b, to be shown in the size request.e */
    public static void correct(Object result, z7.d request) {
        if (!(result instanceof VisionResult) || request.b == null || request.e == null || !hasTargetShape(request)) {
            return;
        }
        Object sections = ((VisionResult<?>) result).getResult();
        if (sections instanceof CompositionSolutionResult) {
            showWhole(((CompositionSolutionResult) sections).getBoundingBox(), request);
        } else if (sections instanceof MultiCompositionResult && ((MultiCompositionResult) sections).getCompositionRects() != null) {
            for (CompositionRect section : ((MultiCompositionResult) sections).getCompositionRects()) {
                if (section != null) {
                    showWhole(section.getBoundingBox(), request);
                }
            }
        }
    }

    private static boolean hasTargetShape(z7.d request) {
        float picture = (float) request.b.getWidth() / request.b.getHeight();
        float target = (float) request.e.x / request.e.y;
        return Math.abs(picture / target - 1) < SAME_SHAPE;
    }

    private static void showWhole(BoundingBox section, z7.d request) {
        if (section != null) {
            section.setLeft(0);
            section.setTop(0);
            section.setWidth(request.b.getWidth());
            section.setHeight(request.b.getHeight());
        }
    }
}
