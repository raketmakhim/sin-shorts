package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/** Opaque patch over Instagram's Reels tab button, so there is nothing to see or tap. */
public final class ReelsTabCover {

    // The background of Instagram's tab bar, in each theme
    private static final int DARK_BAR_COLOR = 0xFF202125;
    private static final int LIGHT_BAR_COLOR = 0xFFFFFFFF;

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private Rect shownArea;
    private View view;

    public ReelsTabCover(AccessibilityService service) {
        this.service = service;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean showing() {
        return view != null;
    }

    public void show(Rect area) {
        if (area.isEmpty()) {
            hide();
            return;
        }
        boolean alreadyThere = view != null && area.equals(shownArea);
        if (alreadyThere) {
            return;
        }
        hide();

        View patch = patch();
        try {
            windowManager.addView(patch, windowParams(area));
            view = patch;
            shownArea = new Rect(area);
        } catch (Exception ignored) {
        }
    }

    public void hide() {
        if (view == null) {
            return;
        }
        try {
            windowManager.removeView(view);
        } catch (Exception ignored) {
        }
        view = null;
        shownArea = null;
    }

    /** A plain block the colour of the tab bar, which swallows taps. */
    private View patch() {
        int barColor = LIGHT_BAR_COLOR;
        if (Overlays.isDarkTheme(service)) {
            barColor = DARK_BAR_COLOR;
        }
        View patch = new View(service);
        patch.setBackgroundColor(barColor);
        patch.setClickable(true);
        return patch;
    }

    private LayoutParams windowParams(Rect area) {
        LayoutParams windowParams = Overlays.params(area);
        windowParams.format = PixelFormat.OPAQUE;
        // Bounds are screen coordinates: don't let the system shift the patch around a cutout
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowParams.setFitInsetsTypes(0);
        }
        return windowParams;
    }
}
