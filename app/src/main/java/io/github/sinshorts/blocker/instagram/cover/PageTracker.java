package io.github.sinshorts.blocker.instagram.cover;

import android.view.accessibility.AccessibilityNodeInfo;

import static io.github.sinshorts.core.Nodes.*;

/** Remembers which kind of Instagram page you're on, and whether its back arrow returns to Home. */
public final class PageTracker {

    private static final int OTHER_PAGE = 0;
    private static final int HOME_PAGE = 1;
    private static final int BACK_ARROW_PAGE = 2;  // any page with a back arrow at the top

    private int page = OTHER_PAGE;
    private boolean backLeadsHome;

    /** Called with every Instagram screen that is scanned. */
    void see(AccessibilityNodeInfo root) {
        if (visible(root, "action_bar_button_back") != null) {
            if (page == HOME_PAGE) {
                backLeadsHome = true;
            }
            page = BACK_ARROW_PAGE;
        } else if (selected(root, "feed_tab")) {
            page = HOME_PAGE;
            backLeadsHome = false;
        } else if (visible(root, "tab_bar") != null) {
            page = OTHER_PAGE;
            backLeadsHome = false;
        }
    }

    /** Call for every tap. True if it was the back arrow and that returns you to Home. */
    boolean onTap(boolean onBackArrow) {
        boolean goesHome = onBackArrow && backLeadsHome;

        // Any other tap on such a page may open one further in, so Back no longer leads Home
        if (page == BACK_ARROW_PAGE) {
            backLeadsHome = false;
        }
        return goesHome;
    }
}
