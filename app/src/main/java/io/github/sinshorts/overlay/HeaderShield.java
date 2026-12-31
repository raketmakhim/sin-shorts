package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.WindowManager;

/** Invisible shield over the header and stories on home: nothing scrolls underneath. */
final class HeaderShield {

    private static final float SIDEWAYS_RATIO = 1.5f;  // how much more sideways than vertical a swipe must be
    private static final int MIN_SWIPE_DP = 40;  // the shortest sideways movement that counts as a swipe

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private final FeedCover.Actions actions;
    private final Hotspots hotspots;

    private View shieldView;
    private final Rect shieldRect = new Rect();

    HeaderShield(AccessibilityService service, FeedCover.Actions actions, Hotspots hotspots) {
        this.service = service;
        this.actions = actions;
        this.hotspots = hotspots;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    void set(Rect shieldArea) {
        if (hotspots.touched()) {
            return;  // leave it alone while your finger is down
        }
        boolean nothingToShield = shieldArea == null || shieldArea.height() <= 0;

        if (nothingToShield) {
            remove();
        } else if (shieldView == null) {
            add(shieldArea);
        } else if (!shieldRect.equals(shieldArea)) {
            move(shieldArea);
        }
    }

    private void add(Rect shieldArea) {
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        View shield = new View(service);
        shield.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY;
            boolean moved, longDone;
            final Runnable longPress = new Runnable() {
                @Override
                public void run() {
                    longDone = true;
                    actions.onShieldLongPress(startX, startY);
                }
            };

            @Override
            public boolean onTouch(View view, android.view.MotionEvent event) {
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        startX = event.getRawX();
                        startY = event.getRawY();
                        moved = false;
                        longDone = false;
                        handler.postDelayed(longPress, 500);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!moved && Overlays.movedTooFar(service, startX, startY, event)) {
                            moved = true;
                            handler.removeCallbacks(longPress);
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        handler.removeCallbacks(longPress);

                        if (!longDone) {
                            onShieldFingerLifted(startX, startY, moved, event);
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        handler.removeCallbacks(longPress);
                        return true;
                    default:
                        return true;
                }
            }
        });
        try {
            windowManager.addView(shield, Overlays.params(shieldArea));
            shieldView = shield;
            shieldRect.set(shieldArea);
        } catch (Exception ignored) {
        }
    }

    /** A finger left the shield without a long press: pass on a tap or a sideways swipe. */
    private void onShieldFingerLifted(float startX, float startY, boolean moved, android.view.MotionEvent event) {
        float sidewaysDistance = event.getRawX() - startX;
        float verticalDistance = event.getRawY() - startY;

        boolean farEnough = Math.abs(sidewaysDistance) > Overlays.dp(service, MIN_SWIPE_DP);
        boolean mostlySideways = Math.abs(sidewaysDistance) > SIDEWAYS_RATIO * Math.abs(verticalDistance);

        if (!moved) {
            actions.onShieldTap(startX, startY);
        } else if (farEnough && mostlySideways) {
            actions.onShieldSwipe(startX, startY, sidewaysDistance);
        }
        // vertical swipes do nothing
    }

    private void move(Rect shieldArea) {
        shieldRect.set(shieldArea);
        try {
            windowManager.updateViewLayout(shieldView, Overlays.params(shieldArea));
        } catch (Exception ignored) {
        }
    }

    void remove() {
        if (shieldView != null) {
            try {
                windowManager.removeView(shieldView);
            } catch (Exception ignored) {
            }
        }
        shieldView = null;
        shieldRect.setEmpty();
    }
}
