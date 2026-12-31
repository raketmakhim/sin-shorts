package io.github.sinshorts;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.blocker.Blocker;
import io.github.sinshorts.blocker.Launcher;
import io.github.sinshorts.blocker.ScreenDiagnostics;
import io.github.sinshorts.blocker.ScrollTrap;
import io.github.sinshorts.blocker.Settings;
import io.github.sinshorts.blocker.SharedVideos;
import io.github.sinshorts.blocker.instagram.InstagramScreen;
import io.github.sinshorts.blocker.matching.AppScreenMatcher;
import io.github.sinshorts.blocker.matching.BrowserMatcher;
import io.github.sinshorts.blocker.matching.ScreenMatcher;
import io.github.sinshorts.core.BlockPolicy;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.core.SharedVideoPass;
import io.github.sinshorts.overlay.PopupMessage;

import static io.github.sinshorts.core.Nodes.*;

/**
 * Accessibility service that watches the configured apps and, when it recognises
 * a short-video section, presses "Back" for you. If the app insists on showing
 * it again, it sends you to the home screen.
 *
 * On Instagram it can also cover the home feed (endless suggestions) and
 * Explore with a "cover", leaving stories, messages and search usable.
 */
public class BlockerService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener, InstagramScreen.Host {

    private static final long PAUSE_END_MARGIN = 200;  // ms extra, so the pause has surely ended
    private static final long PAUSE_OVER_POPUP_TIME = 2200;
    private static final long RECHECK_MARGIN = 100;  // ms after the block cooldown before checking again
    private static final long SCAN_DELAY_AFTER_WARNING = 100;  // ms after the swipe warning closes
    private static final long SCAN_DELAY_CONTENT = 300;  // ms of slack while things keep changing
    private static final long SCAN_DELAY_STATE = 120;    // ms after a screen change

    // --- The parts that do the work
    private Blocker blocker;
    private InstagramScreen instagram;
    private Launcher launcher;
    private PopupMessage popup;
    private ScreenDiagnostics diagnostics;
    private ScrollTrap scrollTrap;
    private SharedVideos sharedVideos;

    // --- Matching the screen against the rules
    private final BrowserMatcher browserMatcher = new BrowserMatcher();
    private final ScreenMatcher appMatcher = new AppScreenMatcher();

    // --- Settings
    private volatile Settings settings = new Settings();
    private SharedPreferences prefs;

    // --- App tracking
    private String currentApp = "";

    // --- Scanning
    private boolean scanPending;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** End of the pause: blocking comes back by itself. */
    private final Runnable pauseOver = new Runnable() {
        @Override
        public void run() {
            if (active() && settings.watched.contains(currentApp)) {
                popup.show(text(R.string.block_sin_shorts_blocking_is), PAUSE_OVER_POPUP_TIME);
                scan();
            }
        }
    };

    private final Runnable scanTask = new Runnable() {
        @Override
        public void run() {
            scanPending = false;
            scan();
        }
    };

    // ------------------------------------------------------- setup and settings

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();

        prefs = getSharedPreferences(Rules.PREFS, MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(this);

        launcher = new Launcher(this);
        popup = new PopupMessage(this);
        blocker = new Blocker(this, popup, prefs);
        scrollTrap = new ScrollTrap(this, handler, new Runnable() {
            @Override
            public void run() {
                onScrollTrapEnd();
            }
        });
        instagram = new InstagramScreen(this, handler, popup, this);

        diagnostics = new ScreenDiagnostics(this, launcher.packages());
        sharedVideos = new SharedVideos(this, popup, browserMatcher, launcher.packages());

        reload();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        boolean onlyACounterChanged = Rules.KEY_COUNT.equals(key)
                || Rules.KEY_TOTAL.equals(key)
                || Rules.KEY_COUNT_DAY.equals(key);

        if (onlyACounterChanged) {
            return;
        }
        reload();
    }

    private void reload() {
        Language.init(this);

        settings = Settings.load(this, prefs);

        if (instagram != null) {
            instagram.applySettings(settings.coverHomeFeed, settings.coverExplore, settings.hideReelsTab);
        }

        // Check again when the pause ends
        handler.removeCallbacks(pauseOver);
        long pauseTimeLeft = settings.pausedUntil - System.currentTimeMillis();
        if (pauseTimeLeft > 0) {
            handler.postDelayed(pauseOver, pauseTimeLeft + PAUSE_END_MARGIN);
        }
    }

    // ------------------------------------------------------- events

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }

        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            onWindowsChanged();
            return;
        }
        if (event.getPackageName() == null) {
            return;
        }
        String eventApp = event.getPackageName().toString();

        trackCurrentApp(event, eventApp);

        if (settings.captureScreenIds) {
            diagnostics.capture(eventApp);
        }

        if (!active() || !settings.watched.contains(eventApp) || scrollTrap.showing()) {
            return;
        }

        // Shared video: swiping to the next one ends the permission
        if (sharedVideos.swipedPast(event, eventApp)) {
            startScrollTrap(eventApp);
            return;
        }

        boolean tapDealtWith = instagram.onEvent(eventApp, event);

        if (tapDealtWith) {
            return;
        }

        scheduleScan(event, eventApp);
    }

    /** The window list changed: if the home screen appears (exit gesture), remove the covers now. */
    private void onWindowsChanged() {
        boolean feedCoverShowing = instagram != null && instagram.feedCoverShowing();
        boolean reelsCoverShowing = instagram != null
                && (instagram.tabCoverShowing() || scrollTrap.showing());

        if (feedCoverShowing && launcherVisible()) {
            instagram.hideFeedCover();
        }

        if (reelsCoverShowing && launcherVisible()) {
            instagram.hideTabCover();

            if (scrollTrap.showing()) {
                scrollTrap.end();
            }
        }
    }

    /** Keeps track of which app is in front, and hides Instagram's covers when you leave it. */
    private void trackCurrentApp(AccessibilityEvent event, String eventApp) {
        boolean windowStateChanged = event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        // Transient: pop-ups such as the keyboard, which don't mean you went anywhere. Pulling down the
        // notification shade starts with a touch outside the cover, which already removes it
        boolean openedNewScreen = windowStateChanged && !isTransient(eventApp);

        if (!openedNewScreen) {
            return;
        }

        boolean switchedApp = !eventApp.equals(currentApp);

        if (switchedApp) {
            sharedVideos.onAppSwitched(currentApp, eventApp);
        }

        instagram.onNewScreen(eventApp, switchedApp);
        currentApp = eventApp;
    }

    // ------------------------------------------------------- scanning

    /** Checks the screen shortly: sooner for a new screen than for changes within one. */
    private void scheduleScan(AccessibilityEvent event, String eventApp) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            scanAfter(instagram.scanDelay(eventApp, SCAN_DELAY_STATE));
        } else if (!scanPending) {
            scanPending = true;
            handler.postDelayed(scanTask, SCAN_DELAY_CONTENT);
        }
    }

    /** Replaces any scan already waiting. */
    @Override
    public void scanAfter(long delayMillis) {
        handler.removeCallbacks(scanTask);
        scanPending = true;
        handler.postDelayed(scanTask, delayMillis);
    }

    @Override
    public void scan() {
        if (scrollTrap.showing()) {
            return;
        }

        AccessibilityNodeInfo root = readScreen();
        if (root == null) {
            return;
        }

        try {
            CharSequence screenPackage = root.getPackageName();
            if (screenPackage == null) {
                return;
            }
            String screenApp = screenPackage.toString();

            if (!active()) {
                instagram.hideCovers();
                return;
            }

            if (!settings.watched.contains(screenApp)) {
                instagram.onUnwatchedScreen(screenApp, currentApp);
                return;
            }

            instagram.onScreen(screenApp, root);

            Rules.Rule match = findMatch(root, screenApp);

            if (match != null) {
                onShortVideo(root, screenApp, match);
            } else {
                onNoShortVideo(root, screenApp);
            }
        } catch (Exception ignored) {
            // The screen changed while we were reading it; the next event will retry.
        }
    }

    /** The screen in front, or null if it can't be read. */
    private AccessibilityNodeInfo readScreen() {
        try {
            return getRootInActiveWindow();
        } catch (Exception e) {
            return null;
        }
    }

    /** The first rule that recognises a short video on this screen, or null. */
    private Rules.Rule findMatch(AccessibilityNodeInfo root, String screenApp) {
        for (Rules.Rule rule : settings.rules) {
            if (!rule.packages.contains(screenApp)) {
                continue;
            }
            if (matcherFor(rule).matches(root, screenApp, rule)) {
                return rule;
            }
        }
        return null;
    }

    private void onShortVideo(AccessibilityNodeInfo root, String screenApp, Rules.Rule rule) {
        instagram.hideFeedCover();

        if (sharedPass(root, screenApp, rule)) {
            return;
        }
        blocker.block(rule, settings.showBlockMessage);
        // Check again shortly afterwards in case "Back" wasn't enough
        scanAfter(BlockPolicy.COOLDOWN + RECHECK_MARGIN);
    }

    private void onNoShortVideo(AccessibilityNodeInfo root, String screenApp) {
        sharedVideos.onNoShortVideo(screenApp);

        instagram.onNoShortVideo(screenApp, root);
    }

    private ScreenMatcher matcherFor(Rules.Rule rule) {
        if (rule.type == Rules.URL) {
            return browserMatcher;
        }
        return appMatcher;
    }

    /** Is it a video someone sent you, which you are allowed to watch? */
    private boolean sharedPass(AccessibilityNodeInfo root, String screenApp, Rules.Rule rule) {
        if (!settings.allowSharedVideos) {
            return false;
        }

        boolean fromInstagramChat = instagram.fromChat(screenApp);
        return sharedVideos.allows(root, screenApp, rule, currentApp, fromInstagramChat, settings.showBlockMessage);
    }

    // ------------------------------------------------------- scroll trap

    /** You swiped past the video you were sent: tell you off, then land on the home tab. */
    private void startScrollTrap(String screenApp) {
        // Stop scanning and clear the covers
        handler.removeCallbacks(scanTask);
        scanPending = false;
        instagram.hideCovers();

        scrollTrap.start(screenApp);
        blocker.recordSwipe();
    }

    private void onScrollTrapEnd() {
        sharedVideos.forget();
        instagram.forgetChat();

        scanAfter(SCAN_DELAY_AFTER_WARNING);
    }

    // ------------------------------------------------------- helpers

    /** Blocking is running: not paused. */
    @Override
    public boolean active() {
        return settings.active();
    }

    @Override
    public String currentApp() {
        return currentApp;
    }

    /** Packages that appear on top without you having switched apps. */
    private boolean isTransient(String appPackage) {
        return SharedVideoPass.isTransient(appPackage, getPackageName());
    }

    @Override
    public boolean launcherVisible() {
        return launcher.visible();
    }

    /** Text in the language chosen in the app, not the phone's. */
    private String text(int id) {
        return Language.text(this, id);
    }

    // ------------------------------------------------------- shutdown

    @Override
    public void onInterrupt() {
        hideExtras();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        hideExtras();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        hideExtras();
        if (popup != null) {
            popup.destroy();
        }
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
        }
        super.onDestroy();
    }

    private void hideExtras() {
        if (scrollTrap != null) {
            scrollTrap.hide();
        }
        if (instagram != null) {
            instagram.hideCovers();
        }
    }
}
