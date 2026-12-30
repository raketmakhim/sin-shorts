package io.github.sinshorts.blocker.instagram.screens;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.R;
import io.github.sinshorts.blocker.instagram.cover.FeedCoverController;
import io.github.sinshorts.blocker.instagram.helpers.ScreenHelpers;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.overlay.FeedCover;
import io.github.sinshorts.overlay.PopupMessage;

import static io.github.sinshorts.core.Nodes.*;

/** Instagram's Explore page: its cover and the "Search" button on it. */
public final class ExplorePage {

    private static final long SEARCH_HINT_POPUP_TIME = 2500;
    private static final long SEARCH_OPEN_PAUSE = 1500;  // ms without the cover while the search bar opens

    private static final String SEARCH_BAR_FALLBACK_ID = "explore_action_bar";
    private static final String SEARCH_BAR_ID = "action_bar_search_edit_text";

    private final AccessibilityService service;
    private final PopupMessage popup;
    private final FeedCoverController controller;

    public ExplorePage(AccessibilityService service, PopupMessage popup, FeedCoverController controller) {
        this.service = service;
        this.popup = popup;
        this.controller = controller;
    }

    /** Covers the Explore grid, unless you are typing a search. False if there is nothing to cover. */
    public boolean cover(AccessibilityNodeInfo root, Rect win, int bottom) {
        AccessibilityNodeInfo field = visible(root, SEARCH_BAR_ID);
        boolean typing = field != null && (field.isFocused() || hasTypedText(field));
        AccessibilityNodeInfo bar = visible(root, SEARCH_BAR_FALLBACK_ID);
        boolean grid = visible(root, "grid_card_layout_container") != null;
        // Cover as soon as the Explore header appears (without waiting for the grid
        // to load) and keep it while you stay there without typing: no flicker
        boolean exploreIsShowing = grid
                || bar != null
                || controller.feedCover.mode() == FeedCover.EXPLORE;

        if (typing || !exploreIsShowing) {
            return false;
        }

        int top = ScreenHelpers.topLimit(service, win);
        if (bar != null) {
            top = Math.max(top, boundsOf(bar).bottom);
        } else if (field != null) {
            top = Math.max(top, boundsOf(field).bottom);
        }
        controller.showFeedCover(FeedCover.EXPLORE, new Rect(win.left, top, win.right, bottom));
        return true;
    }

    /** "Search" button on the Explore cover: opens the search bar. */
    public void openSearch() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            return;
        }

        AccessibilityNodeInfo searchBar = visible(root, SEARCH_BAR_ID);
        if (searchBar == null) {
            searchBar = visible(root, SEARCH_BAR_FALLBACK_ID);
        }

        controller.pauseFeedCover(SEARCH_OPEN_PAUSE);
        boolean opened = searchBar != null && click(searchBar);

        if (!opened) {
            popup.show(text(R.string.block_tap_the_search_bar), SEARCH_HINT_POPUP_TIME);
        }
    }

    /** The search box has typed text (not just the "Search" hint). */
    private static boolean hasTypedText(AccessibilityNodeInfo field) {
        CharSequence t = field.getText();
        if (t == null || t.length() == 0) {
            return false;
        }
        return !field.isShowingHintText();
    }

    /** Text in the language chosen in the app, not the phone's. */
    private String text(int id) {
        return Language.text(service, id);
    }
}
