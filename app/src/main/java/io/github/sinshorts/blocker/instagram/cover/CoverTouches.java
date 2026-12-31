package io.github.sinshorts.blocker.instagram.cover;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.blocker.instagram.InstagramScreen;
import io.github.sinshorts.blocker.instagram.helpers.ScreenHelpers;
import io.github.sinshorts.overlay.FeedCover;

import static io.github.sinshorts.core.Nodes.*;

/** Your touches on and around the cover: the tabs, the header and stories, and taps inside Instagram. */
public final class CoverTouches implements FeedCover.Actions {

    private static final int CLICKED_ID_LEVELS = 3;  // the tapped view and its two parents
    private static final long HOME_TAB_SCAN_DELAY = 80;  // ms after tapping Home, before repositioning the cover
    private static final long LONG_PRESS_TIME = 500;  // ms held down that counts as a long press
    private static final long MAX_PRESS_TIME = 1500;  // ms, the longest touch repeated on Instagram
    private static final long MIN_PRESS_TIME = 40;  // ms, the shortest touch repeated on Instagram
    private static final long OUTSIDE_TICK = 50;
    private static final long OUTSIDE_WATCH = 700;
    private static final long OVERLAY_FREEZE_MARGIN = 350;  // ms the covers stay frozen after the touch
    private static final long TAB_SWITCH_PAUSE = 350;  // ms without the cover while switching tabs
    private static final long TAP_COVER_PAUSE = 450;  // ms after the touch before the cover may return
    public static final long TAP_REPEAT_DELAY = 40;  // ms before repeating the touch
    private static final long TAP_SCAN_DELAY = 550;  // ms after the touch before scanning

    private final AccessibilityService service;
    private final Handler handler;
    private final InstagramScreen.Host host;
    private final FeedCoverController controller;

    private long outsideWatchUntil;
    private long overlaysFrozenUntil;

    /** After a touch outside the cover: watch Instagram very closely for a moment. */
    private final Runnable outsideTick = new Runnable() {
        @Override
        public void run() {
            outsideCheck();
        }
    };

    CoverTouches(AccessibilityService service, Handler handler, InstagramScreen.Host host,
            FeedCoverController controller) {
        this.service = service;
        this.handler = handler;
        this.host = host;
        this.controller = controller;
    }

    /** Right after a touch outside the cover: check immediately, without waiting. */
    void checkAfterOutsideTouch() {
        if (SystemClock.uptimeMillis() < outsideWatchUntil) {
            handler.removeCallbacks(outsideTick);
            handler.post(outsideTick);
        }
    }

    /** A tap inside Instagram. Returns true if it was dealt with, so no normal scan is needed. */
    boolean onTap(AccessibilityEvent event) {
        return onInstagramTap(clickedId(event));
    }

    private boolean onInstagramTap(String clicked) {
        if (clicked.endsWith(":id/search_tab")) {
            // Entering Explore: check almost instantly, to cover it before it is seen
            if (controller.feedCover.mode() == FeedCover.HOME_FEED) {
                controller.feedCover.hide();
            }
            controller.endPause();
            controller.fastScans();
            return true;
        }

        boolean tappedBackArrow = clicked.endsWith(":id/action_bar_button_back");
        boolean tappedHomeTab = clicked.endsWith(":id/feed_tab") && controller.feedCover.mode() != FeedCover.HOME_FEED;
        boolean backArrowToHome = controller.pages.onTap(tappedBackArrow);
        boolean goingHome = tappedHomeTab || backArrowToHome;

        if (goingHome) {
            controller.feedCover.hide();
            controller.endPause();
            controller.coverHomeNow();
            controller.fastScans();
            return true;
        }

        if (controller.feedCover.mode() == FeedCover.NONE) {
            return false;
        }

        if (clicked.endsWith(":id/feed_tab")) {
            // Tapping "Home" keeps you on home: the cover stays, it is only repositioned
            host.scanAfter(HOME_TAB_SCAN_DELAY);
            return true;
        }

        // Messages, another tab…: remove it for the transition, so it doesn't reappear halfway
        controller.forgetSoftHide();
        controller.pauseFeedCover(TAB_SWITCH_PAUSE);
        return true;
    }

    private static String clickedId(AccessibilityEvent event) {
        try {
            AccessibilityNodeInfo src = event.getSource();
            for (int i = 0; i < CLICKED_ID_LEVELS && src != null; i++) {
                String id = src.getViewIdResourceName();
                boolean isWantedTab = id != null
                        && (id.endsWith(":id/feed_tab") || id.endsWith(":id/search_tab")
                        || id.endsWith(":id/action_bar_button_back"));

                if (isWantedTab) {
                    return id;
                }
                src = src.getParent();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /** A button was pressed: remove the cover and repeat the touch (with the same duration) on Instagram. */
    @Override
    public void onHotspotUp(final float x, final float y, long heldMillis) {
        controller.cancelSettling();
        controller.feedCover.hide();
        final long repeatMillis = Math.max(MIN_PRESS_TIME, Math.min(MAX_PRESS_TIME, heldMillis));
        overlaysFrozenUntil = SystemClock.uptimeMillis() + repeatMillis + OVERLAY_FREEZE_MARGIN;
        // Press the tab under the finger directly (the touch repeated with a
        // virtual finger sometimes got lost and you had to tap twice)
        boolean longPress = heldMillis >= LONG_PRESS_TIME;
        AccessibilityNodeInfo node = ScreenHelpers.nodeAt(service, x, y, longPress);
        int click = AccessibilityNodeInfo.ACTION_CLICK;

        if (longPress) {
            click = AccessibilityNodeInfo.ACTION_LONG_CLICK;
        }
        boolean done = node != null && node.performAction(click);
        if (!done) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tap(service, x, y, repeatMillis);
                }
            }, TAP_REPEAT_DELAY);
        }
        String id = null;

        if (node != null) {
            id = node.getViewIdResourceName();
        }
        if (id != null && id.endsWith(":id/search_tab")) {
            // The magnifier: here we do want the Explore cover as soon as possible, no pause
            controller.endPause();
            overlaysFrozenUntil = 0;
            controller.fastScans();
            return;
        }
        // The cover doesn't come back until Instagram has changed screens
        controller.keepHiddenFor(repeatMillis + TAP_COVER_PAUSE);
        host.scanAfter(repeatMillis + TAP_SCAN_DELAY);
    }

    /** You touched outside the cover: remove it that instant and check shortly after. */
    @Override
    public void onOutsideTouch() {
        // Don't remove the cover for a touch: only if Instagram really changes screens
        controller.restartSettling();
        outsideWatchUntil = SystemClock.uptimeMillis() + OUTSIDE_WATCH;
        handler.removeCallbacks(outsideTick);
        handler.post(outsideTick);
    }

    /**
     * Quick check after a touch outside the cover. scan() removes the cover if you are
     * no longer on home or Explore (story, messages, another tab, logo menu)
     * and leaves it alone if nothing changed (accidental touch, scrolling the stories).
     */
    private void outsideCheck() {
        handler.removeCallbacks(outsideTick);
        if (controller.feedCover.mode() == FeedCover.NONE) {
            return;
        }
        if (host.launcherVisible()) {
            controller.feedCover.hide();
            return;
        }
        host.scan();
        boolean coverIsUp = controller.feedCover.mode() != FeedCover.NONE;
        boolean stillWatching = SystemClock.uptimeMillis() < outsideWatchUntil;

        if (coverIsUp && stillWatching) {
            handler.postDelayed(outsideTick, OUTSIDE_TICK);
        }
    }

    @Override
    public void onShieldLongPress(float x, float y) {
        controller.homeFeed.onShieldLongPress(x, y);
    }

    @Override
    public void onShieldSwipe(float startX, float startY, float sidewaysDistance) {
        controller.homeFeed.onShieldSwipe(startX, startY, sidewaysDistance);
    }

    @Override
    public void onShieldTap(float x, float y) {
        controller.homeFeed.onShieldTap(x, y);
    }

    @Override
    public void openFollowingFeed() {
        controller.homeFeed.openFollowingFeed();
    }

    @Override
    public void openSearch() {
        controller.explorePage.openSearch();
    }

    /** The touch-blocking overlays stay as they are while a tap is being repeated. */
    public boolean overlaysFrozen() {
        return SystemClock.uptimeMillis() < overlaysFrozenUntil;
    }
}
