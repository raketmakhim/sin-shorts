package io.github.sinshorts.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/**
 * The "cover": a layer that hides one area of another app (Instagram's home feed or
 * Explore) and blocks scrolling there, leaving the rest of the screen free.
 * It uses the accessibility services' own layer, so it needs no extra permissions.
 */
public final class FeedCover {

    public static final int NONE = 0, HOME_FEED = 1, EXPLORE = 2;
    public interface Actions {
        /** You lifted your finger off that button: repeat the touch on Instagram. */
        void onHotspotUp(float x, float y, long heldMillis);

        /** You touched the screen outside the cover (stories, messages, tabs…). */
        void onOutsideTouch();

        /** Shield over the top of the home screen: long press, sideways swipe and tap. */
        void onShieldLongPress(float x, float y);

        void onShieldSwipe(float startX, float startY, float sidewaysDistance);

        void onShieldTap(float x, float y);

        void openFollowingFeed();

        void openSearch();
    }

    private final WindowManager windowManager;
    private final CoverView coverView;
    private final HeaderShield shield;
    private final Hotspots hotspots;

    private View view;
    private int mode = NONE;
    private final Rect bounds = new Rect();

    public FeedCover(AccessibilityService service, Actions actions) {
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        this.coverView = new CoverView(service, actions);
        this.hotspots = new Hotspots(service, actions);
        this.shield = new HeaderShield(service, actions, hotspots);
    }

    public int mode() {
        return mode;
    }

    public void show(int newMode, Rect coverArea) {
        if (view != null && mode == newMode) {
            if (!bounds.equals(coverArea)) {
                bounds.set(coverArea);
                try {
                    windowManager.updateViewLayout(view, coverParams(coverArea));
                } catch (Exception e) {
                    hide();
                }
            }
            return;
        }
        hide();
        view = coverView.build(newMode);
        mode = newMode;
        bounds.set(coverArea);
        try {
            windowManager.addView(view, coverParams(coverArea));
        } catch (Exception e) {
            view = null;
            mode = NONE;
        }
    }

    public void setShield(Rect shieldArea) {
        shield.set(shieldArea);
    }

    /** Places (or moves) the touch zones. */
    public void setHotspots(java.util.List<Rect> areas) {
        hotspots.set(areas);
    }

    /** Removes only the visible cover; the touch zones stay until you lift your finger. */
    public void hideKeepingHotspots() {
        boolean keep = hotspots.touched();
        shield.remove();
        removeCover();

        if (!keep) {
            hotspots.remove();
        }
    }

    public void hide() {
        shield.remove();
        hotspots.remove();
        removeCover();
    }

    private void removeCover() {
        if (view != null) {
            try {
                windowManager.removeView(view);
            } catch (Exception ignored) {
            }
        }
        view = null;
        mode = NONE;
        bounds.setEmpty();
    }

    /** Window settings for the visible cover, which also reports touches outside it. */
    private LayoutParams coverParams(Rect area) {
        LayoutParams layoutParams = Overlays.params(area);
        layoutParams.flags |= LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        layoutParams.format = PixelFormat.TRANSLUCENT;
        return layoutParams;
    }
}
