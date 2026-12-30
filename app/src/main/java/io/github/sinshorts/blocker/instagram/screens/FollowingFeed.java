package io.github.sinshorts.blocker.instagram.screens;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongConsumer;

import io.github.sinshorts.R;
import io.github.sinshorts.blocker.ScreenDiagnostics;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.overlay.PopupMessage;

import static io.github.sinshorts.core.Nodes.*;

/** The "Open Following" button: taps the Instagram logo, then "Following" in its menu. */
public final class FollowingFeed {

    /** What the following feed is called in the logo's menu, by language. */
    private static final String[] FOLLOWING_LABELS = {
            "Siguiendo", "Following", "Seguindo", "Abonnements", "Gefolgt", "Seguiti", "Persone che segui", "Volgend",
    };

    /** The other option in that menu: seeing it next to "Following" means the menu is open. */
    private static final String[] FAVORITES_LABELS = {
            "Favoritos", "Favorites", "Favoris", "Favoriten", "Preferiti", "Favorieten",
    };

    private static final int HEADER_DESCRIBE_LIMIT = 30;  // elements listed in a failure report...
    private static final int HEADER_SEARCH_MAX_NODES = 200;  // screen elements searched for the logo
    private static final int LOGO_MISSING_DESCRIBE_LIMIT = 40;  // ...when the logo isn't found
    private static final int MAX_OPTION_TAPS = 3;
    private static final int NO_HEADER_DESCRIBE_LIMIT = 60;  // ...when the header isn't found

    private static final long COVER_PAUSE_TO_OPEN = 4500;  // ms without the cover while the menu is used
    private static final long COVER_PAUSE_WHEN_DONE = 1500;  // ms without the cover while the feed changes
    private static final long HEADER_RETRY_DELAY = 700;  // ms for the header to come back after tapping Home
    private static final long LOGO_HINT_POPUP_TIME = 3500; // ms the "tap the logo" message stays up
    private static final long LOGO_RETRY_AFTER = 1100; // ms with no menu before tapping the logo again
    private static final long LOGO_TAP_DELAY = 50;  // ms for the cover to go before tapping the logo
    private static final long MENU_CHECK_EVERY = 70;   // ms between checks
    private static final long MENU_FIRST_CHECK = 120;  // ms: the soonest the menu usually starts to show
    private static final long MENU_GIVE_UP_AFTER = 3200;  // ms before reporting that it failed
    private static final long TAP_DURATION = 60;  // ms the virtual finger stays down
    private static final long TAP_RESULT_WAIT = 350;   // ms to see whether the tap closed the menu

    // How wide the logo can be, as a share of the header's width
    private static final double MIN_LOGO_WIDTH_FRACTION = 0.15;
    private static final double MAX_LOGO_WIDTH_FRACTION = 0.75;

    private final AccessibilityService service;
    private final Handler handler;
    private final PopupMessage popup;
    private final LongConsumer pauseFeedCover; // hides the cover for that many ms

    public FollowingFeed(AccessibilityService service, Handler handler, PopupMessage popup, LongConsumer pauseFeedCover) {
        this.service = service;
        this.handler = handler;
        this.popup = popup;
        this.pauseFeedCover = pauseFeedCover;
    }

    public void open() {
        Runnable tapTheLogo = new Runnable() {
            @Override
            public void run() {
                tapLogo(true);
            }
        };

        // The logo's menu opens right over the feed, so take the cover away first
        pauseFeedCover.accept(COVER_PAUSE_TO_OPEN);

        handler.postDelayed(tapTheLogo, LOGO_TAP_DELAY);
    }

    /** Is the logo's menu open? Both "Following" and "Favorites" are on screen. */
    public boolean isMenuOpen() {
        return !labelled(FOLLOWING_LABELS).isEmpty() && !labelled(FAVORITES_LABELS).isEmpty();
    }

    /**
     * The logo in the header: first anything described as "Instagram" or with "logo" in its ID;
     * failing that, the widest element that is not the whole header (the wordmark is much wider
     * than the heart or message icons).
     */
    public static AccessibilityNodeInfo findLogo(AccessibilityNodeInfo header) {
        Rect headerBounds = boundsOf(header);
        AccessibilityNodeInfo byName = null, byId = null, widest = null;
        int widestWidth = 0;
        for (AccessibilityNodeInfo element : walk(header, HEADER_SEARCH_MAX_NODES)) {
            // The header itself and hidden things can't be the logo
            if (element == header || !element.isVisibleToUser()) {
                continue;
            }

            // Guess 1: it says "Instagram" in its spoken label or visible text (a missing one reads "null")
            String words = element.getContentDescription() + " " + element.getText();
            boolean saysInstagram = words.toLowerCase(Locale.ROOT).contains("instagram");
            if (byName == null && saysInstagram) {
                byName = element;
            }

            // Guess 2: its internal ID has "logo" in it
            String id = element.getViewIdResourceName();
            if (byId == null && id != null && id.contains("logo")) {
                byId = element;
            }

            // Guess 3: the widest item that fits in the header without filling it
            Rect bounds = boundsOf(element);
            int width = bounds.width();

            boolean widerThanAnIcon = width >= headerBounds.width() * MIN_LOGO_WIDTH_FRACTION;
            boolean narrowerThanTheHeader = width <= headerBounds.width() * MAX_LOGO_WIDTH_FRACTION;
            boolean fitsInHeight = bounds.height() <= headerBounds.height();
            boolean logoSized = widerThanAnIcon && narrowerThanTheHeader && fitsInHeight;

            if (logoSized && width > widestWidth) {
                widest = element;
                widestWidth = width;
            }
        }
        // Return the most trustworthy guess we found
        if (byName != null) {  // best: it says "Instagram"
            return byName;
        }
        if (byId != null) {  // next best: "logo" in its ID
            return byId;
        }
        return widest;                     // last resort: goes by size (null if nothing fitted)
    }

    /** Finds the Instagram logo on the home feed, taps it, then looks for "Following" in its menu. */
    private void tapLogo(boolean firstTry) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            return;
        }

        // ---- 1. Find the header

        AccessibilityNodeInfo header = visible(root, "main_feed_action_bar");
        if (header == null) {
            // Scrolling down hides it. Tapping Home scrolls back up, so do that once and try again
            AccessibilityNodeInfo homeTab = visible(root, "feed_tab");

            if (firstTry && homeTab != null && tapElement(homeTab)) {
                Runnable tryAgain = new Runnable() {
                    @Override
                    public void run() {
                        tapLogo(false);
                    }
                };
                handler.postDelayed(tryAgain, HEADER_RETRY_DELAY);
                return;
            }

            reportFailure(text(R.string.block_header_main_feed_action) + ScreenDiagnostics.describe(root, NO_HEADER_DESCRIBE_LIMIT));
            return;
        }

        // ---- 2. Find the logo in it

        AccessibilityNodeInfo logo = findLogo(header);
        if (logo == null) {
            reportFailure(text(R.string.block_logo_not_found_in) + ScreenDiagnostics.describe(header, LOGO_MISSING_DESCRIBE_LIMIT));
            return;
        }

        // ---- 3. Tap it

        // Anything that already reads "Following" before the tap is not the menu, so never tap it
        Set<String> before = new HashSet<String>();
        for (AccessibilityNodeInfo element : labelled(FOLLOWING_LABELS)) {
            before.add(boundsKey(element));
        }

        if (!tapElement(logo)) {
            showHint();
            return;
        }

        // ---- 4. Look for "Following" in the menu that opens

        String headerInfo = text(R.string.block_logo_tapped) + ScreenDiagnostics.describeElement(logo) + "\n" + ScreenDiagnostics.describe(header, HEADER_DESCRIBE_LIMIT);
        MenuAttempt attempt = new MenuAttempt(before, headerInfo, boundsOf(logo));
        handler.postDelayed(attempt, MENU_FIRST_CHECK);
    }

    /** Visible elements whose text is one of the labels ("Following" on its own, not "Following you"). */
    private List<AccessibilityNodeInfo> labelled(String[] labels) {
        List<AccessibilityNodeInfo> found = new ArrayList<AccessibilityNodeInfo>();

        // Every Instagram window, searched once for each language's word
        for (AccessibilityNodeInfo root : instagramRoots(service)) {
            for (String label : labels) {

                // Android's search also returns partial matches, so each result is checked below
                List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(label);
                if (matches == null) {
                    continue;
                }

                for (AccessibilityNodeInfo match : matches) {
                    // Empty or hidden results don't count
                    if (match == null || !match.isVisibleToUser()) {
                        continue;
                    }

                    if (reads(match, label)) {
                        found.add(match);
                    }
                }
            }
        }

        return found;
    }

    private static boolean reads(AccessibilityNodeInfo element, String label) {
        // The visible text, or the spoken label when there is none
        CharSequence text = element.getText();
        if (text == null) {
            text = element.getContentDescription();
        }
        if (text == null) {
            return false;
        }

        String actual = text.toString().trim().toLowerCase(Locale.ROOT);
        String wanted = label.toLowerCase(Locale.ROOT);
        return actual.equals(wanted) || actual.startsWith(wanted + ",");
    }

    private static String boundsKey(AccessibilityNodeInfo element) {
        return boundsOf(element).flattenToString();
    }

    /** Taps an element like a finger would; if that fails, asks Android to click it. */
    private boolean tapElement(AccessibilityNodeInfo element) {
        Rect bounds = boundsOf(element);

        // First: tap the middle of it like a finger, if it takes up any space on screen
        if (!bounds.isEmpty()) {
            boolean tapped = tap(service, bounds.centerX(), bounds.centerY(), TAP_DURATION);
            if (tapped) {
                return true;
            }
        }

        // Otherwise: ask Android to click it
        return click(element);
    }

    private String text(int id) {
        return Language.text(service, id);
    }

    // ------------------------------------------- when it fails: tell the user, keep notes

    /** Saves what was on screen, to show in the app's diagnostics, and asks you to do it by hand. */
    private void reportFailure(String details) {
        ScreenDiagnostics.saveFollowingFailure(service, details);
        showHint();
    }

    private void showHint() {
        popup.show(text(R.string.block_tap_the_instagram_logo), LOGO_HINT_POPUP_TIME);
    }

    /**
     * One attempt at opening "Following". Waits for the logo's menu to be open and STILL (same
     * place in two checks running, so it has finished sliding in), taps "Following", then checks
     * the menu closed; if not, tries again.
     */
    private final class MenuAttempt implements Runnable {
        private final Set<String> before;
        private final String headerInfo;
        private final Rect logo;
        private final long started = SystemClock.uptimeMillis();
        private long lastTapAt;
        private String lastBoundsKey; // where "Following" was at the last check
        private int taps;
        private boolean logoRetried;

        MenuAttempt(Set<String> before, String headerInfo, Rect logo) {
            this.before = before;
            this.headerInfo = headerInfo;
            this.logo = logo;
        }

        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();

            if (taps > 0) {
                // Already tapped "Following": has the menu closed?
                if (!isMenuOpen()) {
                    pauseFeedCover.accept(COVER_PAUSE_WHEN_DONE);
                    return;
                }
                if (now - lastTapAt < TAP_RESULT_WAIT) {
                    handler.postDelayed(this, MENU_CHECK_EVERY);
                    return;
                }
            }

            // Before the first tap, be careful to pick the menu's "Following". After it, the menu is known
            AccessibilityNodeInfo option;
            if (taps == 0) {
                option = findMenuOption();
            } else {
                option = firstOption();
            }

            if (option != null) {
                tapWhenStill(option, now);
            }

            // The menu never opened, so tap the logo again (only once)
            boolean menuNeverOpened = option == null && taps == 0 && now - started > LOGO_RETRY_AFTER;
            if (menuNeverOpened && !logoRetried && !logo.isEmpty()) {
                logoRetried = true;
                tap(service, logo.centerX(), logo.centerY(), TAP_DURATION);
            }

            if (now - started < MENU_GIVE_UP_AFTER) {
                handler.postDelayed(this, MENU_CHECK_EVERY);
                return;
            }
            reportFailure(text(R.string.block_following_didnt_open_after) + taps + ").\n"
                    + headerInfo + text(R.string.block_windows) + ScreenDiagnostics.describeWindows(service));
        }

        /** The "Following" that appeared after tapping the logo (the one in the menu). */
        private AccessibilityNodeInfo findMenuOption() {
            List<AccessibilityNodeInfo> options = labelled(FOLLOWING_LABELS);
            for (AccessibilityNodeInfo option : options) {
                if (!before.contains(boundsKey(option))) {
                    return option;
                }
            }
            // Instagram may reuse the menu from before: if "Favorites" shows too, this is the menu
            if (!options.isEmpty() && !labelled(FAVORITES_LABELS).isEmpty()) {
                return options.get(0);
            }
            return null;
        }

        /** "Following" in the menu that is already open (to retry the tap). */
        private AccessibilityNodeInfo firstOption() {
            List<AccessibilityNodeInfo> options = labelled(FOLLOWING_LABELS);

            if (options.isEmpty()) {
                return null;
            }
            return options.get(0);
        }

        private void tapWhenStill(AccessibilityNodeInfo option, long now) {
            // "Still" means it is in the same place as last time, so the menu has stopped sliding in
            String key = boundsKey(option);
            boolean isStill = key.equals(lastBoundsKey);
            lastBoundsKey = key;

            if (!isStill || taps >= MAX_OPTION_TAPS) {
                return;
            }

            // First try: tap like a finger. Later tries: ask Android to click it first
            boolean done;
            if (taps == 0) {
                done = tapElement(option);
            } else {
                done = click(option) || tapElement(option);
            }

            if (done) {
                taps++;
                lastTapAt = now;
            }
        }
    }
}
