package io.github.sinshorts.blocker;

import android.accessibilityservice.AccessibilityService;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Set;

import io.github.sinshorts.R;
import io.github.sinshorts.blocker.matching.BrowserMatcher;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.core.SharedVideoPass;
import io.github.sinshorts.overlay.PopupMessage;

/**
 * A video someone sent you is allowed if you open it from an Instagram conversation or from
 * another app (WhatsApp, Telegram, a link…), and only that one: swiping to the next, or the
 * address changing in the browser, blocks as usual.
 */
public final class SharedVideos {

    private static final long SHARED_VIDEO_POPUP_TIME = 2600;

    private final AccessibilityService service;
    private final PopupMessage popup;
    private final BrowserMatcher browserMatcher;
    private final Set<String> launcherApps;
    private final SharedVideoPass pass = new SharedVideoPass();
    private long currentAppOpenedAt;
    private String previousApp = "";

    public SharedVideos(AccessibilityService service, PopupMessage popup, BrowserMatcher browserMatcher,
                        Set<String> launcherApps) {
        this.service = service;
        this.popup = popup;
        this.browserMatcher = browserMatcher;
        this.launcherApps = launcherApps;
    }

    /** You moved to another app: remember where you came from. */
    public void onAppSwitched(String fromApp, String toApp) {
        previousApp = fromApp;
        currentAppOpenedAt = SystemClock.uptimeMillis();
        pass.onForeground(toApp); // you left: the permission is over
    }

    /** True if you just swiped from the allowed video to the next one, which ends the permission. */
    public boolean swipedPast(AccessibilityEvent event, String eventApp) {
        boolean scrolled = event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED;
        boolean watchingSharedVideo = scrolled
                && pass.revocableBySwipe(eventApp, SystemClock.uptimeMillis());

        if (watchingSharedVideo && SharedVideoPass.isNextVideoSwipe(eventApp, sourceId(event))) {
            pass.revoke();
            return true;
        }
        return false;
    }

    /** Is the video on screen one someone sent you? */
    public boolean allows(AccessibilityNodeInfo root, String screenApp, Rules.Rule rule,
                          String currentApp, boolean fromInstagramChat, boolean showMessage) {
        // Tabs (Reels, Spotlight) never: only a video opened directly
        boolean isTabOrFeedRule = rule.type == Rules.ID_SELECTED
                || rule.type == Rules.TEXT_SELECTED
                || rule.type == Rules.TEXT;

        if (isTabOrFeedRule) {
            return false;
        }

        // Where did the video come from?
        long now = SystemClock.uptimeMillis();
        boolean fromOtherApp = screenApp.equals(currentApp)
                && SharedVideoPass.openedFromOtherApp(previousApp, now - currentAppOpenedAt, launcherApps,
                        service.getPackageName());
        String url = null;

        if (rule.type == Rules.URL) {
            url = browserMatcher.currentUrl(root, screenApp);
        }

        // Is it allowed? (check "first time" before allows(), which remembers the video)
        boolean firstTimeAllowed = !pass.hasPermissionFor(screenApp);

        if (!pass.allows(screenApp, url, fromOtherApp || fromInstagramChat, now)) {
            return false;
        }

        if (showMessage && firstTimeAllowed) {
            popup.show(Language.text(service, R.string.block_sin_shorts_video_someone), SHARED_VIDEO_POPUP_TIME);
        }
        return true;
    }

    /** You are no longer on the shared video: the permission doesn't carry over to the next one. */
    public void onNoShortVideo(String screenApp) {
        pass.onNoShortVideo(screenApp);
    }

    /** Forgets the shared video, so it can't be reused. */
    public void forget() {
        pass.clear();
    }

    private static String sourceId(AccessibilityEvent event) {
        try {
            AccessibilityNodeInfo source = event.getSource();
            if (source != null) {
                return source.getViewIdResourceName();
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
