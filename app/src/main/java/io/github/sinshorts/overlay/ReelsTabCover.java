package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Opaque patch over Instagram's Reels tab button, so there is nothing to see or tap. */
public final class ReelsTabCover {

    // The background of Instagram's tab bar, in each theme
    private static final int DARK_BAR_COLOR = 0xFF202125;
    private static final int LIGHT_BAR_COLOR = 0xFFFFFFFF;

    private final AccessibilityService service;
    private final WindowManager wm;
    private View view;
    private Rect shown;

    public ReelsTabCover(AccessibilityService service) {
        this.service = service;
        this.wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean showing() {
        return view != null;
    }

    public void show(Rect r) {
        if (r.isEmpty()) {
            hide();
            return;
        }
        if (view != null && r.equals(shown)) return;
        hide();
        boolean dark = (service.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        View v = new View(service);
        int barColor = LIGHT_BAR_COLOR;
        if (dark) {
            barColor = DARK_BAR_COLOR;
        }
        v.setBackgroundColor(barColor);
        v.setClickable(true);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(r.width(), r.height(), r.left, r.top,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        // Bounds are screen coordinates: don't let the system shift the patch around a cutout
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            p.setFitInsetsTypes(0);
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        try {
            wm.addView(v, p);
            view = v;
            shown = new Rect(r);
        } catch (Exception ignored) {
        }
    }

    public void hide() {
        if (view == null) return;
        try {
            wm.removeView(view);
        } catch (Exception ignored) {
        }
        view = null;
        shown = null;
    }
}
