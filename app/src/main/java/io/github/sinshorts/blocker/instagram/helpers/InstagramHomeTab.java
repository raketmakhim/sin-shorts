package io.github.sinshorts.blocker.instagram.helpers;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import io.github.sinshorts.core.Rules;

import static io.github.sinshorts.core.Nodes.*;

/** The way back to Instagram's home tab, used after the swipe warning. */
public final class InstagramHomeTab {

    private InstagramHomeTab() {
    }

    /** Presses the home tab if it can. True when there is nothing left to do. */
    public static boolean reached(AccessibilityService service) {
        AccessibilityNodeInfo root = instagramWindow(service);
        // Left the app (the video came from a link elsewhere)
        if (root == null) {
            return true;
        }

        AccessibilityNodeInfo home = visible(root, "feed_tab");
        return home != null && click(home);
    }

    /** Instagram's own window, even while our overlay is on top of it. */
    private static AccessibilityNodeInfo instagramWindow(AccessibilityService service) {
        try {
            for (AccessibilityWindowInfo window : service.getWindows()) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                    continue;
                }
                AccessibilityNodeInfo windowRoot = window.getRoot();
                if (windowRoot == null || windowRoot.getPackageName() == null) {
                    continue;
                }

                boolean isInstagram = Rules.INSTAGRAM.equals(windowRoot.getPackageName().toString());

                if (isInstagram) {
                    return windowRoot;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
