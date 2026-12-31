package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Short message at the bottom of the screen ("short video blocked", hints…).
 * Drawn on the accessibility overlay layer instead of a Toast, because recent
 * Android versions may hide Toasts posted by apps running in the background.
 */
public final class PopupMessage {

    private static final float TEXT_SIZE_SP = 14;
    private static final int BOTTOM_OFFSET_DP = 110;
    /** The background colours are slightly see-through (alpha F2). */
    private static final int DARK_BACKGROUND_COLOUR = 0xF21A1A1A;
    private static final int DOT_GAP_DP = 10;
    private static final int DOT_SIZE_DP = 8;
    private static final int FADE_IN_MS = 150;
    private static final int FADE_OUT_MS = 200;
    private static final int LIGHT_BACKGROUND_COLOUR = 0xF2F2F2F2;
    private static final int PILL_CORNER_RADIUS_DP = 24;
    private static final int PILL_PADDING_LEFT_DP = 16;
    private static final int PILL_PADDING_RIGHT_DP = 20;
    private static final int PILL_PADDING_VERTICAL_DP = 11;
    private static final int SCREEN_MARGIN_DP = 80;

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private View view;

    private final Runnable hideTask = new Runnable() {
        @Override
        public void run() {
            fadeOut();
        }
    };

    public PopupMessage(AccessibilityService service) {
        this.service = service;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    public void show(String text, long durationMs) {
        handler.removeCallbacks(hideTask);
        removeNow();
        boolean dark = Overlays.isDarkTheme(service);
        // The pill is the opposite of the phone's theme, so that it stands out.
        int backgroundColour = DARK_BACKGROUND_COLOUR;
        int textColour = Overlays.LIGHT_GREY;
        if (dark) {
            backgroundColour = LIGHT_BACKGROUND_COLOUR;
            textColour = Overlays.CHARCOAL;
        }

        LinearLayout pill = pill(backgroundColour);
        addDot(pill);
        pill.addView(label(text, textColour));
        display(pill, durationMs);
    }

    /** The rounded box that holds the dot and the message. */
    private LinearLayout pill(int backgroundColour) {
        LinearLayout pill = new LinearLayout(service);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(PILL_PADDING_LEFT_DP), dp(PILL_PADDING_VERTICAL_DP),
                dp(PILL_PADDING_RIGHT_DP), dp(PILL_PADDING_VERTICAL_DP));
        GradientDrawable pillShape = new GradientDrawable();
        pillShape.setColor(backgroundColour);
        pillShape.setCornerRadius(dp(PILL_CORNER_RADIUS_DP));
        pill.setBackground(pillShape);
        return pill;
    }

    private void addDot(LinearLayout pill) {
        View dot = new View(service);
        GradientDrawable dotShape = new GradientDrawable();
        dotShape.setShape(GradientDrawable.OVAL);
        dotShape.setColor(Overlays.RED);
        dot.setBackground(dotShape);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(DOT_SIZE_DP), dp(DOT_SIZE_DP));
        dotParams.rightMargin = dp(DOT_GAP_DP);
        pill.addView(dot, dotParams);
    }

    private TextView label(String text, int textColour) {
        TextView label = new TextView(service);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SIZE_SP);
        label.setTextColor(textColour);
        label.setMaxWidth(service.getResources().getDisplayMetrics().widthPixels - dp(SCREEN_MARGIN_DP));
        return label;
    }

    /** Puts the pill on screen, fades it in and schedules hiding it. */
    private void display(LinearLayout pill, long durationMs) {
        int flags = LayoutParams.FLAG_NOT_FOCUSABLE     // never takes the keyboard
                | LayoutParams.FLAG_NOT_TOUCHABLE       // touches go through to the app
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN;   // placed against the whole screen
        LayoutParams windowParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        windowParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        windowParams.y = dp(BOTTOM_OFFSET_DP);
        try {
            pill.setAlpha(0f);
            windowManager.addView(pill, windowParams);
            view = pill;
            pill.animate().alpha(1f).setDuration(FADE_IN_MS).start();
            handler.postDelayed(hideTask, durationMs);
        } catch (Exception ignored) {
            view = null;
        }
    }

    private void fadeOut() {
        final View fadingView = view;
        if (fadingView == null) {
            return;
        }
        view = null;
        fadingView.animate().alpha(0f).setDuration(FADE_OUT_MS).withEndAction(new Runnable() {
            @Override
            public void run() {
                try {
                    windowManager.removeView(fadingView);
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    private void removeNow() {
        if (view != null) {
            try {
                view.animate().cancel();
                windowManager.removeView(view);
            } catch (Exception ignored) {
            }
            view = null;
        }
    }

    public void destroy() {
        handler.removeCallbacksAndMessages(null);
        removeNow();
    }

    private int dp(int value) {
        return Math.round(value * service.getResources().getDisplayMetrics().density);
    }
}
