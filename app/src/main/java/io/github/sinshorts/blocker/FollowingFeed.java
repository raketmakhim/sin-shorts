package io.github.sinshorts.blocker;

import static io.github.sinshorts.core.Nodes.*;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongConsumer;

import io.github.sinshorts.R;
import io.github.sinshorts.core.DiagnosticLog;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.overlay.PopupMessage;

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

    private static final long MENU_FIRST_CHECK = 120;  // ms: the soonest the menu usually starts to show
    private static final long MENU_CHECK_EVERY = 70;   // ms between checks
    private static final long TAP_RESULT_WAIT = 350;   // ms to see whether the tap closed the menu
    private static final long LOGO_RETRY_AFTER = 1100; // ms with no menu before tapping the logo again
    private static final int MAX_OPTION_TAPS = 3;

    // How wide the logo can be, as a share of the header's width
    private static final double MIN_LOGO_WIDTH_FRACTION = 0.15;
    private static final double MAX_LOGO_WIDTH_FRACTION = 0.75;

    private final AccessibilityService service;
    private final Handler handler;
    private final PopupMessage notice;
    private final LongConsumer pauseCurtain; // hides the curtain for that many ms

    public FollowingFeed(AccessibilityService service, Handler handler, PopupMessage notice, LongConsumer pauseCurtain) {
        this.service = service;
        this.handler = handler;
        this.notice = notice;
        this.pauseCurtain = pauseCurtain;
    }

    public void open() {
        Runnable tapTheLogo = new Runnable() {
            @Override
            public void run() {
                tapLogo(true);
            }
        };

        // The logo's menu opens right over the feed, so take the curtain away first (for 4.5 s)
        pauseCurtain.accept(4500);

        handler.postDelayed(tapTheLogo, 50);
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
        for (AccessibilityNodeInfo element : walk(header, 200)) {
            // The header itself and hidden things can't be the logo
            if (element == header || !element.isVisibleToUser()) continue;

            // Guess 1: it says "Instagram" in its spoken label or visible text (a missing one reads "null")
            String words = element.getContentDescription() + " " + element.getText();
            boolean saysInstagram = words.toLowerCase(Locale.ROOT).contains("instagram");
            if (byName == null && saysInstagram) byName = element;

            // Guess 2: its internal ID has "logo" in it
            String id = element.getViewIdResourceName();
            if (byId == null && id != null && id.contains("logo")) byId = element;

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
        if (byName != null) return byName; // best: it says "Instagram"
        if (byId != null) return byId;     // next best: "logo" in its ID
        return widest;                     // last resort: goes by size (null if nothing fitted)
    }

    /** Finds the Instagram logo on the home feed, taps it, then looks for "Following" in its menu. */
    private void tapLogo(boolean firstTry) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return;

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
                handler.postDelayed(tryAgain, 700);
                return;
            }

            reportFailure(text(R.string.block_header_main_feed_action) + describe(root, 60));
            return;
        }

        // ---- 2. Find the logo in it

        AccessibilityNodeInfo logo = findLogo(header);
        if (logo == null) {
            reportFailure(text(R.string.block_logo_not_found_in) + describe(header, 40));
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

        String headerInfo = text(R.string.block_logo_tapped) + describeElement(logo) + "\n" + describe(header, 30);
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
                if (matches == null) continue;

                for (AccessibilityNodeInfo match : matches) {
                    // Empty or hidden results don't count
                    if (match == null || !match.isVisibleToUser()) continue;

                    if (reads(match, label)) found.add(match);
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
        if (text == null) return false;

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
            boolean tapped = tap(service, bounds.centerX(), bounds.centerY(), 60);
            if (tapped) return true;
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
        String stamp = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        service.getSharedPreferences(DiagnosticLog.PREFS, Context.MODE_PRIVATE).edit()
                .putString(DiagnosticLog.FOLLOWING_DEBUG, stamp + "\n" + details)
                .putLong(DiagnosticLog.FOLLOWING_DEBUG + DiagnosticLog.TIME_SUFFIX, System.currentTimeMillis())
                .apply();
        showHint();
    }

    private void showHint() {
        notice.show(text(R.string.block_tap_the_instagram_logo), 3500);
    }

    private String describeWindows() {
        StringBuilder out = new StringBuilder();
        try {
            for (AccessibilityWindowInfo window : service.getWindows()) {
                AccessibilityNodeInfo root = window.getRoot();

                // The app that owns this window, or "?" if Android won't say
                String pkg = "?";
                if (root != null && root.getPackageName() != null) {
                    pkg = root.getPackageName().toString();
                }

                out.append(text(R.string.block_window_type)).append(window.getType()).append(' ')
                        .append(pkg).append('\n');
                if (Rules.INSTAGRAM.equals(pkg)) out.append(describe(root, 25));
            }
        } catch (Exception e) {
            out.append(text(R.string.block_couldnt_read_the_windows));
        }
        return out.toString();
    }

    private static String describe(AccessibilityNodeInfo root, int max) {
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (AccessibilityNodeInfo element : walk(root, Integer.MAX_VALUE)) {
            if (!element.isVisibleToUser()) continue;
            out.append("  ").append(describeElement(element)).append('\n');
            if (++count >= max) break;
        }
        return out.toString();
    }

    private static String describeElement(AccessibilityNodeInfo element) {
        String id = shortId(element);
        if (id == null) id = "-";

        CharSequence className = element.getClassName();

        // Just the last part of the name: "android.widget.Button" becomes "Button"
        String type = "?";
        if (className != null) {
            String fullName = className.toString();
            type = fullName.substring(fullName.lastIndexOf('.') + 1);
        }

        StringBuilder out = new StringBuilder();
        out.append(id).append(" [").append(type).append("] ");

        // Add whichever details this element has
        if (element.getContentDescription() != null) out.append("desc«").append(element.getContentDescription()).append("» ");
        if (element.getText() != null) out.append("text«").append(element.getText()).append("» ");
        if (element.isClickable()) out.append("clic ");
        if (element.isSelected()) out.append("sel ");

        Rect bounds = boundsOf(element);
        out.append(bounds.left).append(',').append(bounds.top).append('-').append(bounds.right).append(',').append(bounds.bottom);
        return out.toString();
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
                    pauseCurtain.accept(1500);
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

            if (option != null) tapWhenStill(option, now);

            // The menu never opened, so tap the logo again (only once)
            boolean menuNeverOpened = option == null && taps == 0 && now - started > LOGO_RETRY_AFTER;
            if (menuNeverOpened && !logoRetried && !logo.isEmpty()) {
                logoRetried = true;
                tap(service, logo.centerX(), logo.centerY(), 60);
            }

            if (now - started < 3200) {
                handler.postDelayed(this, MENU_CHECK_EVERY);
                return;
            }
            reportFailure(text(R.string.block_following_didnt_open_after) + taps + ").\n"
                    + headerInfo + text(R.string.block_windows) + describeWindows());
        }

        /** The "Following" that appeared after tapping the logo (the one in the menu). */
        private AccessibilityNodeInfo findMenuOption() {
            List<AccessibilityNodeInfo> options = labelled(FOLLOWING_LABELS);
            for (AccessibilityNodeInfo option : options) {
                if (!before.contains(boundsKey(option))) return option;
            }
            // Instagram may reuse the menu from before: if "Favorites" shows too, this is the menu
            if (!options.isEmpty() && !labelled(FAVORITES_LABELS).isEmpty()) return options.get(0);
            return null;
        }

        /** "Following" in the menu that is already open (to retry the tap). */
        private AccessibilityNodeInfo firstOption() {
            List<AccessibilityNodeInfo> options = labelled(FOLLOWING_LABELS);

            if (options.isEmpty()) return null;
            return options.get(0);
        }

        private void tapWhenStill(AccessibilityNodeInfo option, long now) {
            // "Still" means it is in the same place as last time, so the menu has stopped sliding in
            String key = boundsKey(option);
            boolean isStill = key.equals(lastBoundsKey);
            lastBoundsKey = key;

            if (!isStill || taps >= MAX_OPTION_TAPS) return;

            // First try: tap like a finger. Later tries: ask Android to click it first
            boolean done;
            if (taps == 0) done = tapElement(option);
            else done = click(option) || tapElement(option);

            if (done) {
                taps++;
                lastTapAt = now;
            }
        }
    }
}
