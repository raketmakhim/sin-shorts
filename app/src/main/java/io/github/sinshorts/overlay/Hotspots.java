package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.WindowManager;

/** Invisible zones over the buttons that lead away from home (tabs, header icons). */
final class Hotspots {

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private final FeedCover.Actions actions;

    private final java.util.List<View> hotspotViews = new java.util.ArrayList<View>();
    private final java.util.List<Rect> hotspotRects = new java.util.ArrayList<Rect>();
    private boolean hotspotTouchActive;

    Hotspots(AccessibilityService service, FeedCover.Actions actions) {
        this.service = service;
        this.actions = actions;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    /** Is your finger on one of them right now? */
    boolean touched() {
        return hotspotTouchActive;
    }

    /** Places (or moves) the touch zones. Does nothing if they haven't changed. */
    void set(java.util.List<Rect> areas) {
        boolean nothingChanged = areas.equals(hotspotRects);

        if (hotspotTouchActive || nothingChanged) {
            return;  // never move them while your finger is on one
        }
        remove();
        for (Rect area : areas) {
            if (area.width() <= 0 || area.height() <= 0) continue;
            View hotspot = new View(service);
            hotspot.setOnTouchListener(new View.OnTouchListener() {
                long touchedDownAt;
                float startX, startY;

                @Override
                public boolean onTouch(View view, android.view.MotionEvent event) {
                    switch (event.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            touchedDownAt = event.getEventTime();
                            startX = event.getRawX();
                            startY = event.getRawY();
                            hotspotTouchActive = true;
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                            hotspotTouchActive = false;
                            // A swipe is not a press: leave the cover where it is
                            boolean swiped = Overlays.movedTooFar(service, startX, startY, event);
                            if (!swiped) {
                                actions.onHotspotUp(event.getRawX(), event.getRawY(), event.getEventTime() - touchedDownAt);
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_CANCEL:
                            hotspotTouchActive = false;
                            remove();
                            return true;
                        default:
                            return true;
                    }
                }
            });
            try {
                windowManager.addView(hotspot, Overlays.params(area));
                hotspotViews.add(hotspot);
                hotspotRects.add(new Rect(area));
            } catch (Exception ignored) {
            }
        }
    }

    void remove() {
        hotspotTouchActive = false;
        for (View hotspot : hotspotViews) {
            try {
                windowManager.removeView(hotspot);
            } catch (Exception ignored) {
            }
        }
        hotspotViews.clear();
        hotspotRects.clear();
    }
}
