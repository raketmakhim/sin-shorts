package io.github.sinshorts.blocker.instagram.helpers;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.core.Nodes;

import static io.github.sinshorts.core.Nodes.*;

/** Screen measuring and searching shared by the Instagram classes. */
public final class ScreenHelpers {

    private static final int DEFAULT_STATUS_BAR_DP = 24;  // if Android doesn't say how tall it is
    private static final int TAP_SEARCH_MAX_NODES = 1500;  // screen elements searched for what you tapped

    private static final String STATUS_BAR_NAME = "status_bar_height";
    private static final String STATUS_BAR_PACKAGE = "android";
    private static final String STATUS_BAR_TYPE = "dimen";

    private ScreenHelpers() {
    }

    /** The smallest clickable element under the point (x, y) in Instagram. */
    public static AccessibilityNodeInfo nodeAt(AccessibilityService service, float x, float y, boolean longClick) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            return null;
        }
        AccessibilityNodeInfo best = null;
        long bestArea = Long.MAX_VALUE;
        Nodes.Walk walk = walk(root, TAP_SEARCH_MAX_NODES);
        for (AccessibilityNodeInfo n : walk) {
            Rect b = boundsOf(n);
            if (!b.contains((int) x, (int) y)) {
                walk.skipChildren(); // neither this one nor its children
                continue;
            }
            boolean acceptsClick;

            if (longClick) {
                acceptsClick = n.isLongClickable();
            } else {
                acceptsClick = n.isClickable();
            }

            if (n.isVisibleToUser() && acceptsClick) {
                long area = (long) b.width() * b.height();
                if (area < bestArea) {
                    best = n;
                    bestArea = area;
                }
            }
        }
        return best;
    }

    /** Never cover the status bar. */
    public static int topLimit(Context context, Rect window) {
        int resourceId = context.getResources().getIdentifier(STATUS_BAR_NAME, STATUS_BAR_TYPE, STATUS_BAR_PACKAGE);
        int statusBarHeight;

        if (resourceId > 0) {
            statusBarHeight = context.getResources().getDimensionPixelSize(resourceId);
        } else {
            statusBarHeight = dp(context, DEFAULT_STATUS_BAR_DP);
        }

        return Math.max(window.top, statusBarHeight);
    }

    public static int dp(Context context, int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }
}
