package io.github.sinshorts.blocker.instagram.screens;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

import io.github.sinshorts.blocker.instagram.cover.CoverTouches;
import io.github.sinshorts.blocker.instagram.cover.FeedCoverController;
import io.github.sinshorts.blocker.instagram.helpers.ScreenHelpers;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.overlay.FeedCover;
import io.github.sinshorts.overlay.PopupMessage;

import static io.github.sinshorts.core.Nodes.*;

/** Instagram's home feed: its cover, the shield over the stories and the "Following" button. */
public final class HomeFeed {

    private static final float MIN_FEED_HEIGHT_SHARE = 0.4f;  // of the window's height

    private static final int MAX_ANCHOR_STEPS = 4;
    private static final int MAX_LEVELS_UP = 8;  // parents checked when looking for the feed list

    private static final long ANCHOR_STEP_DELAY = 250;  // ms between two scrolls back to the top
    private static final long LOGO_TAP_PAUSE = 700;  // ms without the cover after tapping the logo
    private static final long LONG_PRESS_PAUSE = 1500;  // ms without the cover after a long press
    private static final long SCROLL_SCAN_INTERVAL = 80;  // ms at least between two scroll checks
    private static final long SHIELD_TAP_PAUSE = 1500;  // ms without the cover after tapping the header or stories
    private static final long TAP_DURATION = 60;  // ms the virtual finger stays down

    /** The bottom tabs that stay tappable under the cover: all except Home. */
    private static final String[] EXIT_TAB_IDS = {"search_tab", "clips_tab", "creation_tab", "direct_tab", "profile_tab"};
    /** Rows that only exist inside the home feed: the stories and a post's header. */
    private static final String[] FEED_ROW_IDS = {"reels_tray_container", "row_feed_profile_header"};

    private static final String IG_ID = Rules.INSTAGRAM + ":id/";

    private final AccessibilityService service;
    private final Handler handler;
    private final FeedCoverController controller;
    private final FollowingFeed followingFeed;

    // --- Scrolling the home feed back to the top
    private int anchorSteps;
    private long lastScrollScan;

    /**
     * Anchor without reloading: if the home feed can scroll up (that is, it isn't
     * at the very top), scroll it up the way your finger would. Tapping "Home" made
     * it reload, and that is what caused the constant reloads.
     */
    private final Runnable anchorTask = new Runnable() {
        @Override
        public void run() {
            if (controller.feedCover.mode() != FeedCover.HOME_FEED) {
                return;
            }
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null) {
                return;
            }
            AccessibilityNodeInfo list = feedList(root);
            boolean feedCanScrollBack = list != null && canScrollBack(list);
            boolean underStepLimit = anchorSteps < MAX_ANCHOR_STEPS;
            if (feedCanScrollBack && underStepLimit) {
                anchorSteps++;
                list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                // in case it takes more than one step
                handler.postDelayed(this, ANCHOR_STEP_DELAY);
            } else {
                anchorSteps = 0;
            }
        }
    };

    public HomeFeed(AccessibilityService service, Handler handler, PopupMessage popup, final FeedCoverController controller) {
        this.service = service;
        this.handler = handler;
        this.controller = controller;
        followingFeed = new FollowingFeed(service, handler, popup, new LongConsumer() {
            @Override
            public void accept(long ms) {
                controller.pauseFeedCover(ms);
            }
        });
    }

    /** Covers the feed, leaving the header and stories in view. False if the feed isn't on screen. */
    public boolean cover(AccessibilityNodeInfo root, Rect win, int bottom) {
        AccessibilityNodeInfo header = visible(root, "main_feed_action_bar");
        AccessibilityNodeInfo stories = visible(root, "reels_tray_container");
        boolean feedVisible = header != null || stories != null || visible(root, "row_feed_profile_header") != null;
        if (!feedVisible) {
            return false;
        }

        int top = ScreenHelpers.topLimit(service, win);
        if (header != null) {
            top = Math.max(top, boundsOf(header).bottom);
        }
        if (stories != null) {
            top = Math.max(top, boundsOf(stories).bottom);
        }
        if (controller.showFeedCover(FeedCover.HOME_FEED, new Rect(win.left, top, win.right, bottom))) {
            // Only the bottom tabs get an instant exit zone. The header
            // (+, heart, messages, logo) stays free: one tap and you're in
            if (!controller.touches.overlaysFrozen()) {
                // Shield over the header and stories: with it and the cover, nothing on home
                // can be scrolled; touches become direct presses
                controller.feedCover.setShield(new Rect(win.left, ScreenHelpers.topLimit(service, win), win.right, top));
                controller.feedCover.setHotspots(exitButtons(root));
            }
        }
        return true;
    }

    /** Something scrolled: if it is the feed (not the stories row), send it back to the top. */
    public void scrollBackToTop() {
        long now = SystemClock.uptimeMillis();

        if (now - lastScrollScan > SCROLL_SCAN_INTERVAL) {
            lastScrollScan = now;
            handler.removeCallbacks(anchorTask);
            handler.post(anchorTask);
        }
    }

    public void openFollowingFeed() {
        followingFeed.open();
    }

    public boolean isMenuOpen() {
        return followingFeed.isMenuOpen();
    }

    /** Bottom tabs (except Home). */
    List<Rect> exitButtons(AccessibilityNodeInfo root) {
        List<Rect> out = new ArrayList<Rect>();
        for (String id : EXIT_TAB_IDS) {
            AccessibilityNodeInfo tab = visible(root, id);
            if (tab != null) {
                out.add(boundsOf(tab));
            }
        }
        return out;
    }

    /**
     * Touch on the header or the stories: remove the cover at once and press that
     * button directly (without repeating the touch with a virtual finger).
     */
    public void onShieldTap(float x, float y) {
        AccessibilityNodeInfo node = ScreenHelpers.nodeAt(service, x, y, false);
        if (node == null) {  // empty area: do nothing
            return;
        }
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        AccessibilityNodeInfo logo = null;

        if (root != null) {
            AccessibilityNodeInfo header = visible(root, "main_feed_action_bar");

            if (header != null) {
                logo = FollowingFeed.findLogo(header);
            }
        }

        boolean isLogo = logo != null && Rect.intersects(boundsOf(logo), boundsOf(node));
        // Remove cover and shield now: you're going to another screen (or the logo menu)
        if (isLogo) {
            controller.pauseFeedCover(LOGO_TAP_PAUSE);
        } else {
            controller.pauseFeedCover(SHIELD_TAP_PAUSE);
        }
        if (isLogo || !node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            // The logo doesn't respond to a direct press: real touch (the shield is already gone)
            final float fx = x, fy = y;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tap(service, fx, fy, TAP_DURATION);
                }
            }, CoverTouches.TAP_REPEAT_DELAY);
        }
    }

    public void onShieldLongPress(float x, float y) {
        AccessibilityNodeInfo node = ScreenHelpers.nodeAt(service, x, y, true);
        if (node == null) {
            return;
        }
        controller.pauseFeedCover(LONG_PRESS_PAUSE);
        node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
    }

    /** Swiping sideways over the stories: move the row forward or back. */
    public void onShieldSwipe(float startX, float startY, float sidewaysDistance) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            return;
        }
        AccessibilityNodeInfo tray = visible(root, "reels_tray_container");
        if (tray == null || !boundsOf(tray).contains((int) startX, (int) startY)) {  // on the header: nothing
            return;
        }
        AccessibilityNodeInfo list = horizontalList(tray);
        if (list != null) {
            int scroll = AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;

            if (sidewaysDistance < 0) {  // swiped left
                scroll = AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
            }
            list.performAction(scroll);
        }
    }

    /** The horizontal list of stories (the row itself or a scrollable child). */
    private static AccessibilityNodeInfo horizontalList(AccessibilityNodeInfo tray) {
        if (tray.isScrollable()) {
            return tray;
        }
        for (AccessibilityNodeInfo n : walk(tray, 40)) {
            if (n != tray && n.isScrollable()) {
                return n;
            }
        }
        return null;
    }

    /** The feed's vertical list: first scrollable ancestor, taller than the stories or than a post. */
    private AccessibilityNodeInfo feedList(AccessibilityNodeInfo root) {
        Rect window = boundsOf(root);
        for (String id : FEED_ROW_IDS) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(IG_ID + id);
            if (nodes == null || nodes.isEmpty()) {
                continue;
            }
            AccessibilityNodeInfo ancestor = nodes.get(0).getParent();
            for (int i = 0; i < MAX_LEVELS_UP && ancestor != null; i++) {
                String viewId = ancestor.getViewIdResourceName();
                CharSequence className = ancestor.getClassName();
                // Never the horizontal carousel of screens (camera / home / messages)
                boolean hasPagerId = viewId != null && viewId.toLowerCase(Locale.ROOT).contains("pager");
                boolean isViewPager = className != null && className.toString().contains("ViewPager");
                if (hasPagerId || isViewPager) {
                    return null;
                }
                if (ancestor.isScrollable() && boundsOf(ancestor).height() > window.height() * MIN_FEED_HEIGHT_SHARE) {
                    return ancestor;
                }
                ancestor = ancestor.getParent();
            }
        }
        return null;
    }

    private static boolean canScrollBack(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
            if (a.getId() == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                return true;
            }
        }
        return false;
    }
}
