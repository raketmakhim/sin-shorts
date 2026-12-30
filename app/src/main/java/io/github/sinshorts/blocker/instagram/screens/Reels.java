package io.github.sinshorts.blocker.instagram.screens;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.overlay.ReelsTabCover;

import static io.github.sinshorts.core.Nodes.*;

/** Instagram's Reels: the cover on its tab, and whether a Reel was opened from a chat. */
public final class Reels {

    private static final int MESSAGE_SEARCH_MAX_NODES = 400;  // screen elements searched for a message box

    private static final String[] MESSAGE_BOX_IDS = {"row_thread_composer_edittext", "row_thread_composer_container"};

    private final ReelsTabCover reelsTabCover;
    private boolean hideReelsTab;
    private boolean lastInstagramScreenWasChat;

    public Reels(AccessibilityService service) {
        reelsTabCover = new ReelsTabCover(service);
    }

    public void applySettings(boolean hideReelsTab, boolean blockingIsActive) {
        this.hideReelsTab = hideReelsTab;

        if (!blockingIsActive || !hideReelsTab) {
            reelsTabCover.hide();
        }
    }

    /** Called on every scan of Instagram, before the blocking rules. */
    public void onScreen(AccessibilityNodeInfo root) {
        updateTabCover(root);
        // Are you in a conversation? (so the Reel sent to you there can be watched)
        if (dmThreadVisible(root)) {
            lastInstagramScreenWasChat = true;
        } else {
            boolean reelIsOpen = visible(root, "clips_viewer_view_pager") != null
                    || visible(root, "clips_viewer") != null;

            // Keep remembering the chat while the Reel opened from it is on screen
            if (!reelIsOpen) {
                lastInstagramScreenWasChat = false;
            }
        }
    }

    public boolean lastScreenWasChat() {
        return lastInstagramScreenWasChat;
    }

    public void forgetChat() {
        lastInstagramScreenWasChat = false;
    }

    public boolean tabCoverShowing() {
        return reelsTabCover.showing();
    }

    public void hideTabCover() {
        reelsTabCover.hide();
    }

    private void updateTabCover(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo tab = null;

        if (hideReelsTab) {
            tab = visible(root, "clips_tab");
        }

        if (tab == null) {
            reelsTabCover.hide();
        } else {
            reelsTabCover.show(boundsOf(tab));
        }
    }

    /** A conversation is open in Instagram: the message box is on screen. */
    private boolean dmThreadVisible(AccessibilityNodeInfo root) {
        if (visible(root, "tab_bar") != null) {  // a conversation has no tab bar
            return false;
        }
        for (String id : MESSAGE_BOX_IDS) {
            if (visible(root, id) != null) {
                return true;
            }
        }
        for (AccessibilityNodeInfo n : walk(root, MESSAGE_SEARCH_MAX_NODES)) {
            String id = n.getViewIdResourceName();
            boolean belongsToChat = id != null
                    && (id.contains("thread_composer") || id.contains("direct_thread"));

            if (belongsToChat && n.isVisibleToUser()) {
                return true;
            }
        }
        return false;
    }
}
