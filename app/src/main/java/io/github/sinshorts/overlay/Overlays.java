package io.github.sinshorts.overlay;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager.LayoutParams;

/** What the layers drawn over other apps have in common. */
public final class Overlays {

    static final int CHARCOAL = 0xFF1A1A1A;
    static final int LIGHT_GREY = 0xFFF2F2F2;
    static final int RED = 0xFFE5383B;

    private static final int MAX_TAP_MOVEMENT_DP = 12;  // a finger that moves further is swiping

    private Overlays() {
    }

    /** Window settings for a see-through layer over another app, at the given spot on the screen. */
    static LayoutParams params(Rect area) {
        int flags = LayoutParams.FLAG_NOT_FOCUSABLE     // never takes the keyboard
                | LayoutParams.FLAG_NOT_TOUCH_MODAL     // outside touches reach the app
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN    // placed against the whole screen
                | LayoutParams.FLAG_LAYOUT_NO_LIMITS;   // may extend past the edges

        LayoutParams layoutParams = new LayoutParams(area.width(), area.height(),
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSPARENT);
        layoutParams.gravity = Gravity.TOP | Gravity.LEFT;
        layoutParams.x = area.left;
        layoutParams.y = area.top;
        try {
            // Android 9+: place the layer at exact screen coordinates
            LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(layoutParams, 3);
        } catch (Exception ignored) {
        }
        return layoutParams;
    }

    /** Has the finger moved too far from where it touched down to count as a tap? */
    static boolean movedTooFar(Context context, float startX, float startY, MotionEvent event) {
        boolean movedSideways = Math.abs(event.getRawX() - startX) > dp(context, MAX_TAP_MOVEMENT_DP);
        boolean movedUpOrDown = Math.abs(event.getRawY() - startY) > dp(context, MAX_TAP_MOVEMENT_DP);

        return movedSideways || movedUpOrDown;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static boolean isDarkTheme(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode;
        int nightSetting = uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightSetting == Configuration.UI_MODE_NIGHT_YES;
    }
}
