package io.github.sinshorts.core;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/** Helpers for reading and clicking the elements another app has on screen. */
public final class Nodes {

    /** Android writes a full view ID as package + this + name. */
    private static final String ID_MARKER = ":id/";

    private Nodes() {
    }

    /** The element and everything inside it, nearest first, stopping after max elements. */
    public static Walk walk(AccessibilityNodeInfo root, int max) {
        return new Walk(root, max);
    }

    /** Usable in one for loop. Children are only read when the loop moves on. */
    public static final class Walk implements Iterable<AccessibilityNodeInfo>, Iterator<AccessibilityNodeInfo> {
        private final ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        private AccessibilityNodeInfo unopened;
        private int left;

        private Walk(AccessibilityNodeInfo root, int max) {
            queue.add(root);
            left = max;
        }

        /** Do not look inside the element just returned. */
        public void skipChildren() {
            unopened = null;
        }

        @Override
        public Iterator<AccessibilityNodeInfo> iterator() {
            return this;
        }

        @Override
        public boolean hasNext() {
            queueChildren();
            return left > 0 && !queue.isEmpty();
        }

        /** Adds the children of the element just returned, unless the loop skipped them. */
        private void queueChildren() {
            if (unopened == null) return;
            for (int i = 0; i < unopened.getChildCount(); i++) {
                AccessibilityNodeInfo child = unopened.getChild(i);
                if (child != null) queue.add(child);
            }
            unopened = null;
        }

        @Override
        public AccessibilityNodeInfo next() {
            if (!hasNext()) throw new NoSuchElementException();
            left--;
            unopened = queue.poll();
            return unopened;
        }
    }

    public static Rect boundsOf(AccessibilityNodeInfo element) {
        Rect bounds = new Rect();
        element.getBoundsInScreen(bounds);
        return bounds;
    }

    /** The element's view ID without the app's package name ("feed_tab"), or null if it has none. */
    public static String shortId(AccessibilityNodeInfo element) {
        String id = element.getViewIdResourceName();
        if (id == null) return null;

        int marker = id.indexOf(ID_MARKER);
        if (marker < 0) return id;
        return id.substring(marker + ID_MARKER.length());
    }

    /** The first visible Instagram element with this view ID, or null. */
    public static AccessibilityNodeInfo visible(AccessibilityNodeInfo root, String id) {
        List<AccessibilityNodeInfo> found = allVisible(root, id);
        return found.isEmpty() ? null : found.get(0);
    }

    /** Is a visible Instagram element with this view ID selected (the current tab)? */
    public static boolean selected(AccessibilityNodeInfo root, String id) {
        for (AccessibilityNodeInfo element : allVisible(root, id)) {
            if (isSelected(element)) return true;
        }
        return false;
    }

    /** Every visible Instagram element with this view ID; an empty list if there are none. */
    private static List<AccessibilityNodeInfo> allVisible(AccessibilityNodeInfo root, String id) {
        List<AccessibilityNodeInfo> found = new ArrayList<AccessibilityNodeInfo>();
        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByViewId(Rules.INSTAGRAM + ID_MARKER + id);
        if (matches == null) return found;
        for (AccessibilityNodeInfo match : matches) {
            if (match != null && match.isVisibleToUser()) found.add(match);
        }
        return found;
    }

    /** A tab usually marks itself, its container, a child or a grandchild as selected. */
    public static boolean isSelected(AccessibilityNodeInfo tab) {
        AccessibilityNodeInfo parent = tab.getParent();
        return (parent != null && parent.isSelected()) || selectedWithin(tab, 2);
    }

    private static boolean selectedWithin(AccessibilityNodeInfo element, int levelsDown) {
        if (element.isSelected()) return true;
        for (int i = 0; levelsDown > 0 && i < element.getChildCount(); i++) {
            AccessibilityNodeInfo child = element.getChild(i);
            if (child != null && selectedWithin(child, levelsDown - 1)) return true;
        }
        return false;
    }

    /** Clicks the element or, if it is not clickable, the first container that is. */
    public static boolean click(AccessibilityNodeInfo element) {
        AccessibilityNodeInfo target = element;
        for (int i = 0; i < 5 && target != null; i++) {
            if (target.isClickable()) return target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            target = target.getParent();
        }
        return false;
    }

    /** Instagram's windows on screen (its logo menu can be a separate one), the active one first. */
    public static List<AccessibilityNodeInfo> instagramRoots(AccessibilityService service) {
        List<AccessibilityNodeInfo> roots = new ArrayList<AccessibilityNodeInfo>();

        AccessibilityNodeInfo active = service.getRootInActiveWindow();
        if (isInstagram(active)) roots.add(active);

        try {
            for (AccessibilityWindowInfo window : service.getWindows()) {
                AccessibilityNodeInfo root = window.getRoot();
                if (isInstagram(root) && !root.equals(active)) roots.add(root);
            }
        } catch (Exception ignored) {
            // The screen changed while we were reading it: keep what we already found.
        }

        return roots;
    }

    private static boolean isInstagram(AccessibilityNodeInfo root) {
        if (root == null || root.getPackageName() == null) return false;
        return Rules.INSTAGRAM.equals(root.getPackageName().toString());
    }

    /** Touches the screen at (x, y) with a virtual finger for that many ms. False if Android refused. */
    public static boolean tap(AccessibilityService service, float x, float y, long ms) {
        try {
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, ms))
                    .build();
            return service.dispatchGesture(gesture, null, null);
        } catch (Exception e) {
            return false;
        }
    }
}
