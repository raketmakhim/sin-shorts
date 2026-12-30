package io.github.sinshorts.blocker.instagram;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.blocker.instagram.cover.FeedCoverController;
import io.github.sinshorts.blocker.instagram.screens.Reels;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.core.SharedVideoPass;
import io.github.sinshorts.overlay.PopupMessage;

/** Everything specific to Instagram: takes what the service sends and passes it on. */
public final class InstagramScreen {

    /** What this class needs from the blocker service. */
    public interface Host {
        boolean active();
        boolean launcherVisible();
        String currentApp();
        void scan();
        void scanAfter(long delayMillis);
    }

    private static final long SCAN_DELAY = 60;  // ms after a new Instagram screen, before scanning it
    private static final long WATCHDOG = 1500;

    private static final String IG = Rules.INSTAGRAM;

    private final AccessibilityService service;
    private final Handler handler;
    private final Host host;
    private final FeedCoverController cover;
    private final Reels reels;

    /** While Instagram is in front, check now and then that the cover is still where it should be. */
    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!IG.equals(host.currentApp()) || !host.active()) {
                return;
            }
            if (cover.missing()) {
                host.scan();
            }
            handler.postDelayed(this, WATCHDOG);
        }
    };

    public InstagramScreen(AccessibilityService service, Handler handler, PopupMessage popup, Host host) {
        this.service = service;
        this.handler = handler;
        this.host = host;
        cover = new FeedCoverController(service, handler, popup, host);
        reels = new Reels(service);
    }

    /** Takes the new settings and hides the covers that no longer apply. */
    public void applySettings(boolean coverHomeFeed, boolean coverExplore, boolean hideReelsTab) {
        cover.applySettings(coverHomeFeed, coverExplore);
        reels.applySettings(hideReelsTab, host.active());
    }

    /** Instagram has just come to the front. */
    private void onOpened() {
        cover.onInstagramOpened();
        handler.removeCallbacks(watchdog);
        handler.postDelayed(watchdog, WATCHDOG);
    }

    /** Returns true if the event was a tap already dealt with, so no normal scan is needed. */
    public boolean onEvent(String appPackage, AccessibilityEvent event) {
        if (!appPackage.equals(IG)) {
            return false;
        }
        return cover.onEvent(event);
    }

    /** The screen in front belongs to an app that isn't watched. */
    public void onUnwatchedScreen(String appPackage, String currentApp) {
        // A notification or the keyboard on top of Instagram: that is not leaving the app
        boolean onTopOfInstagram = IG.equals(currentApp)
                && SharedVideoPass.isTransient(appPackage, service.getPackageName());

        if (onTopOfInstagram || appPackage.equals(service.getPackageName())) {
            return;
        }
        if (host.launcherVisible()) {
            hideCovers();
            return;
        }
        // It may be one instant of an animation: confirm before removing the cover
        cover.softHide();
        reels.hideTabCover();
    }

    public boolean feedCoverShowing() {
        return cover.showing();
    }

    /** Called on every scan of Instagram, before the blocking rules. */
    public void onScreen(String appPackage, AccessibilityNodeInfo root) {
        if (appPackage.equals(IG)) {
            reels.onScreen(root);
        }
    }

    /** Is this Instagram, and was its last screen a chat? */
    public boolean fromChat(String appPackage) {
        return appPackage.equals(IG) && reels.lastScreenWasChat();
    }

    /** How long to wait before scanning a new screen. Instagram is checked sooner than other apps. */
    public long scanDelay(String appPackage, long otherAppsDelay) {
        if (appPackage.equals(IG)) {
            return SCAN_DELAY;
        }
        return otherAppsDelay;
    }

    /** A new screen is in front, in Instagram or in another app. */
    public void onNewScreen(String appPackage, boolean switchedApp) {
        if (!appPackage.equals(IG)) {
            forgetChat();
            hideCovers();
            return;
        }
        if (switchedApp) {
            onOpened();
        }
        cover.fastScans();
    }

    /** No rule found a short video here: keep the feed cover in step with the screen. */
    public void onNoShortVideo(String appPackage, AccessibilityNodeInfo root) {
        if (appPackage.equals(IG)) {
            cover.update(root);
        } else {
            hideFeedCover();
        }
    }

    public void forgetChat() {
        reels.forgetChat();
    }

    public boolean tabCoverShowing() {
        return reels.tabCoverShowing();
    }

    public void hideTabCover() {
        reels.hideTabCover();
    }

    public void hideFeedCover() {
        cover.hide();
    }

    public void hideCovers() {
        cover.hide();
        reels.hideTabCover();
    }
}
