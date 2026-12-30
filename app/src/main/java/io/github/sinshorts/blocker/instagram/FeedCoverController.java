package io.github.sinshorts.blocker.instagram;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.blocker.ScreenDiagnostics;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.overlay.FeedCover;
import io.github.sinshorts.overlay.PopupMessage;

import static io.github.sinshorts.core.Nodes.*;

/** The cover over the home feed and Explore: when it goes up and down, and touches on and around it. */
final class FeedCoverController implements FeedCover.Actions {

    private static final long ASSUMED_HOME_TIME = 500;  // ms the cover is trusted before Home is confirmed
    private static final int CLICKED_ID_LEVELS = 3;  // the tapped view and its two parents
    private static final int MAX_SETTLE_RUNS = 3;  // extra looks after Instagram changes
    private static final int MIN_COVER_HEIGHT_DP = 120;  // any shorter and no cover is shown

    /** On returning to Instagram, wait for its opening animation to finish before covering. */
    private static final long ENTER_ANIMATION = 330;
    private static final long ENTER_ANIMATION_MARGIN = 20;  // ms extra, so the animation has surely ended
    private static final long HOME_TAB_SCAN_DELAY = 80;  // ms after tapping Home, before repositioning the cover
    private static final long LONG_PRESS_TIME = 500;  // ms held down that counts as a long press
    private static final long MAX_PRESS_TIME = 1500;  // ms, the longest touch repeated on Instagram
    private static final long MIN_PRESS_TIME = 40;  // ms, the shortest touch repeated on Instagram
    private static final long OUTSIDE_TICK = 50;
    private static final long OUTSIDE_WATCH = 700;
    private static final long OVERLAY_FREEZE_MARGIN = 350;  // ms the covers stay frozen after the touch
    private static final long PAUSE_SCAN_MARGIN = 100;  // ms after a short cover pause before scanning again
    private static final long SETTLE_FIRST_DELAY = 250;
    private static final long SETTLE_LATER_DELAY = 500;
    private static final long SOFT_HIDE_CONFIRM = 300;
    private static final long TAB_SWITCH_PAUSE = 350;  // ms without the cover while switching tabs
    private static final long TAP_COVER_PAUSE = 450;  // ms after the touch before the cover may return
    static final long TAP_REPEAT_DELAY = 40;  // ms before repeating the touch
    private static final long TAP_SCAN_DELAY = 550;  // ms after the touch before scanning

    private static final long[] FAST_SCAN_DELAYS = {40, 100, 170, 260, 380};  // ms from now for each extra look

    private static final String IG = Rules.INSTAGRAM;

    /** IDs of Instagram's story viewer (internally, stories are called "reel"). */
    private static final String[] STORY_VIEWER_IDS = {
            "reel_viewer_root", "reel_viewer_media_container", "story_viewer_container", "reel_viewer_progress_bar",
    };

    private final AccessibilityService service;
    private final Handler handler;
    private final InstagramScreen.Host host;
    final FeedCover feedCover;
    private final HomeFeed homeFeed;
    private final ExplorePage explorePage;
    private final PageTracker pages = new PageTracker();

    // --- Settings
    private boolean coverExplore;
    private boolean coverHomeFeed;

    private long igEnteredAt;
    private int settleRuns;
    private String lastSkipReason = "";

    // --- Covering Home before Instagram has finished drawing it
    private Rect lastHomeCover;  // where the cover sat last time
    private long assumedHomeUntil;

    // --- Cover
    private long feedCoverPausedUntil;
    private long outsideWatchUntil;
    private long overlaysFrozenUntil;
    private long softHideSince;

    /** After a change in Instagram, look again a few times even if no more events arrive. */
    private final Runnable settleTask = new Runnable() {
        @Override
        public void run() {
            host.scan();
        }
    };

    /** After a touch outside the cover: watch Instagram very closely for a moment. */
    private final Runnable outsideTick = new Runnable() {
        @Override
        public void run() {
            outsideCheck();
        }
    };

    /** One check of a quick burst. Once the cover is up, the rest have nothing to do. */
    private final Runnable fastScanTask = new Runnable() {
        @Override
        public void run() {
            boolean notCovered = feedCover.mode() == FeedCover.NONE;
            boolean notConfirmed = SystemClock.uptimeMillis() < assumedHomeUntil;

            if (notCovered || notConfirmed) {
                host.scan();
            }
        }
    };


    FeedCoverController(AccessibilityService service, Handler handler, PopupMessage popup,
            InstagramScreen.Host host) {
        this.service = service;
        this.handler = handler;
        this.host = host;
        feedCover = new FeedCover(service, this);
        homeFeed = new HomeFeed(service, handler, popup, this);
        explorePage = new ExplorePage(service, popup, this);
    }

    /** Takes the new settings and hides the cover if it no longer applies. */
    void applySettings(boolean coverHomeFeed, boolean coverExplore) {
        this.coverHomeFeed = coverHomeFeed;
        this.coverExplore = coverExplore;

        boolean feedCoverNotWanted = !host.active() || !(coverHomeFeed || coverExplore);
        
        if (feedCoverNotWanted) {
            feedCover.hide();
        }
    }

    /** Instagram has just come to the front. */
    void onInstagramOpened() {
        igEnteredAt = SystemClock.uptimeMillis();
    }

    /** Returns true if the event was a tap already dealt with, so no normal scan is needed. */
    boolean onEvent(AccessibilityEvent event) {
        settleRuns = 0;
        boolean scrolled = event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED;

        if (scrolled && feedCover.mode() == FeedCover.HOME_FEED) {
            homeFeed.scrollBackToTop();
        }
        checkAfterOutsideTouch();

        boolean tapped = event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED;

        return tapped && onInstagramTap(clickedId(event));
    }

    boolean showing() {
        return feedCover.mode() != FeedCover.NONE;
    }

    /** No cover is up, and no pause is keeping it down. */
    boolean missing() {
        boolean coverIsOff = feedCover.mode() == FeedCover.NONE;
        boolean pauseIsOver = SystemClock.uptimeMillis() >= feedCoverPausedUntil;

        return coverIsOff && pauseIsOver;
    }

    void hide() {
        assumedHomeUntil = 0;
        feedCover.hide();
    }

    /** Right after a touch outside the cover: check immediately, without waiting. */
    private void checkAfterOutsideTouch() {
        if (SystemClock.uptimeMillis() < outsideWatchUntil) {
            handler.removeCallbacks(outsideTick);
            handler.post(outsideTick);
        }
    }

    /** Returns true if the tap was dealt with, so no normal scan is needed. */
    private boolean onInstagramTap(String clicked) {
        if (clicked.endsWith(":id/search_tab")) {
            // Entering Explore: check almost instantly, to cover it before it is seen
            if (feedCover.mode() == FeedCover.HOME_FEED) {
                feedCover.hide();
            }
            feedCoverPausedUntil = 0;
            fastScans();
            return true;
        }

        boolean tappedBackArrow = clicked.endsWith(":id/action_bar_button_back");
        boolean tappedHomeTab = clicked.endsWith(":id/feed_tab") && feedCover.mode() != FeedCover.HOME_FEED;
        boolean backArrowToHome = pages.onTap(tappedBackArrow);
        boolean goingHome = tappedHomeTab || backArrowToHome;

        if (goingHome) {
            feedCover.hide();
            feedCoverPausedUntil = 0;
            coverHomeNow();
            fastScans();
            return true;
        }

        if (feedCover.mode() == FeedCover.NONE) {
            return false;
        }

        if (clicked.endsWith(":id/feed_tab")) {
            // Tapping "Home" keeps you on home: the cover stays, it is only repositioned
            host.scanAfter(HOME_TAB_SCAN_DELAY);
            return true;
        }

        // Messages, another tab…: remove it for the transition, so it doesn't reappear halfway
        softHideSince = 0;
        pauseFeedCover(TAB_SWITCH_PAUSE);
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

    /** Keeps the cover in step with the screen, looking again shortly in case it is still changing. */
    void update(AccessibilityNodeInfo root) {
        if (settleRuns < MAX_SETTLE_RUNS) {
            settleRuns++;
            handler.removeCallbacks(settleTask);

            if (settleRuns == 1) {
                handler.postDelayed(settleTask, SETTLE_FIRST_DELAY);
            } else {
                handler.postDelayed(settleTask, SETTLE_LATER_DELAY);
            }
        }
        updateFeedCoverNow(root);
    }

    private void updateFeedCoverNow(AccessibilityNodeInfo root) {
        pages.see(root);

        if (SystemClock.uptimeMillis() < feedCoverPausedUntil) {
            // If your finger is on profile/messages, keep that zone until you lift it
            feedCover.hideKeepingHotspots();
            noteSkipped("paused after a touch");
            return;
        }
        // With the logo menu (Following / Favorites) open, don't cover it
        if (coverHomeFeed && homeFeed.isMenuOpen()) {
            feedCover.hide();
            noteSkipped("logo menu seen as open");
            return;
        }
        Rect win = new Rect();
        root.getBoundsInScreen(win);

        // Home was covered in advance: leave it up until Instagram has drawn the page
        if (SystemClock.uptimeMillis() < assumedHomeUntil) {
            confirmHome(root, win);
            return;
        }

        // Story viewer open: never cover it
        if (storyViewerOpen()) {
            feedCover.hide();
            noteSkipped("story viewer seen");
            return;
        }
        // With the home cover up, if the tab bar disappears then something is
        // opening full screen (a story): remove it now, without waiting for the viewer
        boolean homeCoverIsUp = feedCover.mode() == FeedCover.HOME_FEED;
        boolean tabBarDisappeared = homeCoverIsUp
                && visible(root, "tab_bar") == null
                && visible(root, "feed_tab") == null;

        if (tabBarDisappeared) {
            feedCover.hide();
            noteSkipped("tab bar disappeared");
            return;
        }

        // A screen with a "Back" button (Following feed, a post, messages…) is never covered
        if (visible(root, "action_bar_button_back") != null) {
            feedCover.hide();
            softHideSince = 0;
            noteSkipped("Back button seen");
            return;
        }
        int bottom = coverBottom(root, win);

        boolean onHomeTab = coverHomeFeed && selected(root, "feed_tab");
        if (onHomeTab && homeFeed.cover(root, win, bottom)) {
            return;
        }
        if (onHomeTab) {
            noteSkipped("on the Home tab, but no header, stories or post found");
        } else if (visible(root, "row_feed_profile_header") != null) {
            noteSkipped("posts on screen, but the Home tab is not seen as selected");
        }

        boolean onExploreTab = coverExplore && selected(root, "search_tab");
        if (onExploreTab && explorePage.cover(root, win, bottom)) {
            return;
        }
        // Neither Home nor Explore (stories, messages, another tab…): remove it at once
        feedCover.hide();
        softHideSince = 0;
    }

    boolean showFeedCover(int mode, Rect r) {
        if (r.height() < ScreenHelpers.dp(service, MIN_COVER_HEIGHT_DP)) {
            feedCover.hide();
            return false;
        }
        // Leaving Instagram: it keeps sending events from the background for a while; don't cover the home screen
        boolean inAnotherApp = !host.currentApp().isEmpty() && !IG.equals(host.currentApp());
        boolean onHomeScreen = feedCover.mode() == FeedCover.NONE && host.launcherVisible();

        if (inAnotherApp || onHomeScreen) {
            feedCover.hide();
            noteSkipped("thinks you left Instagram: app=" + host.currentApp() + " homeScreen=" + onHomeScreen);
            return false;
        }
        // You have just returned to Instagram: don't cover over its zoom animation
        long sinceEnter = SystemClock.uptimeMillis() - igEnteredAt;
        if (feedCover.mode() == FeedCover.NONE && sinceEnter < ENTER_ANIMATION) {
            handler.removeCallbacks(settleTask);
            handler.postDelayed(settleTask, ENTER_ANIMATION - sinceEnter + ENTER_ANIMATION_MARGIN);
            noteSkipped("waiting for Instagram's opening animation");
            return false;
        }
        softHideSince = 0;
        lastSkipReason = "";
        if (mode == FeedCover.HOME_FEED) {
            lastHomeCover = new Rect(r);
        }
        feedCover.show(mode, r);
        return true;
    }

    /** Puts the cover where it sat last time, without waiting to see the feed. */
    private void coverHomeNow() {
        boolean canCover = coverHomeFeed && host.active() && lastHomeCover != null;

        if (!canCover) {
            return;
        }
        softHideSince = 0;
        assumedHomeUntil = SystemClock.uptimeMillis() + ASSUMED_HOME_TIME;
        feedCover.show(FeedCover.HOME_FEED, lastHomeCover);
        // Once the time is up, a normal check removes the cover if this wasn't Home after all
        host.scanAfter(ASSUMED_HOME_TIME + PAUSE_SCAN_MARGIN);
    }

    private void confirmHome(AccessibilityNodeInfo root, Rect win) {
        boolean homeIsShowing = selected(root, "feed_tab")
                && visible(root, "action_bar_button_back") == null;

        if (homeIsShowing && homeFeed.cover(root, win, coverBottom(root, win))) {
            assumedHomeUntil = 0;
        }
    }

    /** The cover stops where the tab bar starts. */
    private int coverBottom(AccessibilityNodeInfo root, Rect win) {
        AccessibilityNodeInfo tabBar = visible(root, "tab_bar");

        if (tabBar != null) {
            return boundsOf(tabBar).top;
        }
        return win.bottom;
    }

    /** For the diagnostics log: why the home feed was left uncovered. Repeats are not noted again. */
    private void noteSkipped(String reason) {
        if (!coverHomeFeed || reason.equals(lastSkipReason)) {
            return;
        }
        lastSkipReason = reason;
        ScreenDiagnostics.saveCoverSkipped(service, reason);
    }

    /**
     * Remove the cover only if the doubtful situation (middle of an animation,
     * screen not drawn yet…) lasts more than an instant. Avoids flicker.
     */

    void softHide() {
        if (feedCover.mode() == FeedCover.NONE) {
            softHideSince = 0;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (softHideSince == 0) {
            softHideSince = now;
            handler.removeCallbacks(settleTask);
            handler.postDelayed(settleTask, SOFT_HIDE_CONFIRM + 20);
        } else if (now - softHideSince >= SOFT_HIDE_CONFIRM) {
            softHideSince = 0;
            feedCover.hide();
        }
    }

    /** Removes the cover for a moment and checks the screen again when done. */
    void pauseFeedCover(long pauseMillis) {
        assumedHomeUntil = 0;
        // Never shorten a longer pause already running (e.g. the button's)
        feedCoverPausedUntil = Math.max(feedCoverPausedUntil, SystemClock.uptimeMillis() + pauseMillis);
        feedCover.hide();
        host.scanAfter(pauseMillis + PAUSE_SCAN_MARGIN);
    }

    private boolean storyViewerOpen() {
        for (AccessibilityNodeInfo r : instagramRoots(service)) {
            for (String id : STORY_VIEWER_IDS) {
                if (visible(r, id) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    /** You touched outside the cover: remove it that instant and check shortly after. */
    @Override
    public void onOutsideTouch() {
        // Don't remove the cover for a touch: only if Instagram really changes screens
        settleRuns = 0;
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
        if (feedCover.mode() == FeedCover.NONE) {
            return;
        }
        if (host.launcherVisible()) {
            feedCover.hide();
            return;
        }
        host.scan();
        boolean coverIsUp = feedCover.mode() != FeedCover.NONE;
        boolean stillWatching = SystemClock.uptimeMillis() < outsideWatchUntil;

        if (coverIsUp && stillWatching) {
            handler.postDelayed(outsideTick, OUTSIDE_TICK);
        }
    }

    /** A button was pressed: remove the cover and repeat the touch (with the same duration) on Instagram. */
    @Override
    public void onHotspotUp(final float x, final float y, long pressMs) {
        handler.removeCallbacks(settleTask);
        feedCover.hide();
        final long d = Math.max(MIN_PRESS_TIME, Math.min(MAX_PRESS_TIME, pressMs));
        overlaysFrozenUntil = SystemClock.uptimeMillis() + d + OVERLAY_FREEZE_MARGIN;
        // Press the tab under the finger directly (the touch repeated with a
        // virtual finger sometimes got lost and you had to tap twice)
        boolean longPress = pressMs >= LONG_PRESS_TIME;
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
                    tap(service, x, y, d);
                }
            }, TAP_REPEAT_DELAY);
        }
        String id = null;

        if (node != null) {
            id = node.getViewIdResourceName();
        }
        if (id != null && id.endsWith(":id/search_tab")) {
            // The magnifier: here we do want the Explore cover as soon as possible, no pause
            feedCoverPausedUntil = 0;
            overlaysFrozenUntil = 0;
            fastScans();
            return;
        }
        // The cover doesn't come back until Instagram has changed screens
        feedCoverPausedUntil = SystemClock.uptimeMillis() + d + TAP_COVER_PAUSE;
        host.scanAfter(d + TAP_SCAN_DELAY);
    }

    /** The touch-blocking overlays stay as they are while a tap is being repeated. */
    boolean overlaysFrozen() {
        return SystemClock.uptimeMillis() < overlaysFrozenUntil;
    }

    @Override
    public void openFollowingFeed() {
        homeFeed.openFollowingFeed();
    }

    @Override
    public void openSearch() {
        explorePage.openSearch();
    }

    @Override
    public void onShieldTap(float x, float y) {
        homeFeed.onShieldTap(x, y);
    }

    @Override
    public void onShieldLongPress(float x, float y) {
        homeFeed.onShieldLongPress(x, y);
    }

    @Override
    public void onShieldSwipe(float x0, float y0, float dx) {
        homeFeed.onShieldSwipe(x0, y0, dx);
    }

    /** Check the screen several times in a row, to cover Home or Explore as soon as it appears. */
    void fastScans() {
        settleRuns = 0;
        handler.removeCallbacks(fastScanTask);  // a new burst replaces one still running

        for (long t : FAST_SCAN_DELAYS) {
            handler.postDelayed(fastScanTask, t);
        }
    }
}
