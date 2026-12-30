package io.github.sinshorts.blocker.matching;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

import io.github.sinshorts.core.Rules;

import static io.github.sinshorts.core.Nodes.*;

/** Rules for apps (YouTube, TikTok…): a whole app, or a view ID or text on its screen. */
public final class AppScreenMatcher implements ScreenMatcher {

    private static final float DOMINANT_WIDTH_SHARE = 0.6f;  // of the window's width

    @Override
    public boolean matches(AccessibilityNodeInfo root, String screenApp, Rules.Rule rule) {
        switch (rule.type) {
            case Rules.APP:
                return true;

            case Rules.ID:
            case Rules.ID_SELECTED: {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(fullId(screenApp, rule.value));
                if (nodes == null) {
                    return false;
                }
                for (AccessibilityNodeInfo node : nodes) {
                    if (node == null || !node.isVisibleToUser()) {
                        continue;
                    }
                    boolean found;

                    if (rule.type == Rules.ID_SELECTED) {
                        found = isSelected(node);
                    } else {
                        found = dominant(root, node);
                    }

                    if (found) {
                        return true;
                    }
                }
                return false;
            }

            case Rules.TEXT:
            case Rules.TEXT_SELECTED: {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(rule.value);
                if (nodes == null) {
                    return false;
                }
                for (AccessibilityNodeInfo node : nodes) {
                    if (node == null || !node.isVisibleToUser()) {
                        continue;
                    }
                    if (rule.type == Rules.TEXT || isSelected(node)) {
                        return true;
                    }
                }
                return false;
            }
        }
        return false;
    }

    private static String fullId(String screenApp, String value) {
        if (value.contains(":id/")) {
            return value;
        }
        return screenApp + ":id/" + value;
    }

    /**
     * The view takes up most of the screen width. Avoids acting on a slice of
     * Reels or Shorts peeking in from the edge during a swipe animation (that
     * caused two "Back" presses in a row and closed Instagram).
     */
    private static boolean dominant(AccessibilityNodeInfo root, AccessibilityNodeInfo node) {
        Rect view = boundsOf(node);
        Rect window = boundsOf(root);

        boolean wideEnough = view.width() >= window.width() * DOMINANT_WIDTH_SHARE;
        boolean windowSizeUnknown = window.width() <= 0;

        return windowSizeUnknown || wideEnough;
    }
}
