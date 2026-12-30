package io.github.sinshorts.blocker;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import io.github.sinshorts.R;
import io.github.sinshorts.core.DiagnosticLog;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;

import static io.github.sinshorts.core.Nodes.*;

/** Diagnostic mode: records what is on other apps' screens, to help write new rules. */
public final class ScreenDiagnostics {

    private static final int MAX_LABEL_LENGTH = 40;  // characters of a tab's name kept
    private static final int MAX_NODES = 2500;
    private static final int MAX_COVER_NOTES = 20;
    private static final long CAPTURE_INTERVAL = 1000;  // ms at least between two captures
    private static final String TIME_FORMAT = "HH:mm:ss";

    private final AccessibilityService service;
    private final Set<String> ignoredApps = new HashSet<String>();
    private long lastCapture;

    public ScreenDiagnostics(AccessibilityService service, Collection<String> launcherApps) {
        this.service = service;
        // Never capture screen IDs from ourselves, the system, Settings or the home screen
        ignoredApps.add(service.getPackageName());
        ignoredApps.add("com.android.systemui");
        ignoredApps.add("com.android.settings");
        ignoredApps.addAll(launcherApps);
    }

    /**
     * Saves the view IDs of the current screen so you can create new rules
     * when an app changes its design. Only runs with diagnostic mode on,
     * and the data stays on the phone.
     */
    public void capture(String eventApp) {
        if (ignoredApps.contains(eventApp)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastCapture <= CAPTURE_INTERVAL) {
            return;
        }
        lastCapture = now;

        AccessibilityNodeInfo root;
        try {
            root = service.getRootInActiveWindow();
        } catch (Exception e) {
            return;
        }
        if (root == null || root.getPackageName() == null) {
            return;
        }
        String screenApp = root.getPackageName().toString();
        if (ignoredApps.contains(screenApp)) {
            return;
        }

        Set<String> visibleIds = new LinkedHashSet<String>();
        Set<String> selectedTabs = new LinkedHashSet<String>();
        try {
            for (AccessibilityNodeInfo node : walk(root, MAX_NODES)) {
                String shortId = shortId(node);
                if (shortId != null && node.isVisibleToUser()) {
                    visibleIds.add(shortId);
                }
                if (node.isSelected()) {
                    selectedTabs.add(describeTab(node, shortId));
                }
            }
        } catch (Exception ignored) {
        }

        StringBuilder report = new StringBuilder();
        String time = new SimpleDateFormat(TIME_FORMAT, Locale.ROOT).format(new Date());
        report.append(time).append("  ·  ").append(visibleIds.size()).append(" IDs\n");

        if (!selectedTabs.isEmpty()) {
            report.append(Language.text(service, R.string.block_selected_active_tab));
            for (String tab : selectedTabs) {
                report.append("  ").append(tab).append('\n');
            }
        }

        report.append(Language.text(service, R.string.block_visible_ids));
        for (String id : visibleIds) {
            report.append("  ").append(id).append('\n');
        }

        service.getSharedPreferences(DiagnosticLog.PREFS, Context.MODE_PRIVATE).edit()
                .putString(screenApp, report.toString())
                .putLong(screenApp + DiagnosticLog.TIME_SUFFIX, System.currentTimeMillis())
                .apply();
    }

    /** One diagnostics line for a selected tab: its ID, then its name if it has one. */
    private String describeTab(AccessibilityNodeInfo node, String shortId) {
        CharSequence name = node.getContentDescription();
        if (name == null) {
            name = node.getText();
        }

        String label = "";
        if (name != null) {
            label = name.toString();
        }
        if (label.length() > MAX_LABEL_LENGTH) {
            label = label.substring(0, MAX_LABEL_LENGTH) + "…";
        }

        String line = shortId;
        if (line == null) {
            line = Language.text(service, R.string.block_no_id);
        }
        if (!label.isEmpty()) {
            line += "  «" + label + "»";
        }
        return line;
    }

    /** Keeps what was on screen when the "Following" button failed. */
    public static void saveFollowingFailure(Context context, String details) {
        String time = new SimpleDateFormat(TIME_FORMAT, Locale.ROOT).format(new Date());
        context.getSharedPreferences(DiagnosticLog.PREFS, Context.MODE_PRIVATE).edit()
                .putString(DiagnosticLog.FOLLOWING_DEBUG, time + "\n" + details)
                .putLong(DiagnosticLog.FOLLOWING_DEBUG + DiagnosticLog.TIME_SUFFIX, System.currentTimeMillis())
                .apply();
    }

    /** Adds why the home feed wasn't covered to the last few reasons, newest first. */
    public static void saveCoverSkipped(Context context, String reason) {
        SharedPreferences log = context.getSharedPreferences(DiagnosticLog.PREFS, Context.MODE_PRIVATE);
        String time = new SimpleDateFormat(TIME_FORMAT, Locale.ROOT).format(new Date());
        String[] older = log.getString(DiagnosticLog.COVER_DEBUG, "").split("\n");

        StringBuilder notes = new StringBuilder();
        notes.append(time).append("  ").append(reason).append('\n');

        for (int i = 0; i < older.length && i < MAX_COVER_NOTES - 1; i++) {
            notes.append(older[i]).append('\n');
        }
        log.edit()
                .putString(DiagnosticLog.COVER_DEBUG, notes.toString())
                .putLong(DiagnosticLog.COVER_DEBUG + DiagnosticLog.TIME_SUFFIX, System.currentTimeMillis())
                .apply();
    }

    /** Every window on screen, with a few of Instagram's elements. */
    public static String describeWindows(AccessibilityService service) {
        StringBuilder out = new StringBuilder();
        try {
            for (AccessibilityWindowInfo window : service.getWindows()) {
                AccessibilityNodeInfo root = window.getRoot();

                // The app that owns this window, or "?" if Android won't say
                String windowApp = "?";
                if (root != null && root.getPackageName() != null) {
                    windowApp = root.getPackageName().toString();
                }

                out.append(Language.text(service, R.string.block_window_type)).append(window.getType()).append(' ')
                        .append(windowApp).append('\n');
                if (Rules.INSTAGRAM.equals(windowApp)) {
                    out.append(describe(root, 25));
                }
            }
        } catch (Exception e) {
            out.append(Language.text(service, R.string.block_couldnt_read_the_windows));
        }
        return out.toString();
    }

    public static String describe(AccessibilityNodeInfo root, int max) {
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (AccessibilityNodeInfo element : walk(root, Integer.MAX_VALUE)) {
            if (!element.isVisibleToUser()) {
                continue;
            }
            out.append("  ").append(describeElement(element)).append('\n');
            if (++count >= max) {
                break;
            }
        }
        return out.toString();
    }

    public static String describeElement(AccessibilityNodeInfo element) {
        String id = shortId(element);
        if (id == null) {
            id = "-";
        }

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
        if (element.getContentDescription() != null) {
            out.append("desc«").append(element.getContentDescription()).append("» ");
        }
        if (element.getText() != null) {
            out.append("text«").append(element.getText()).append("» ");
        }
        if (element.isClickable()) {
            out.append("clic ");
        }
        if (element.isSelected()) {
            out.append("sel ");
        }

        Rect bounds = boundsOf(element);
        out.append(bounds.left).append(',').append(bounds.top).append('-').append(bounds.right).append(',').append(bounds.bottom);
        return out.toString();
    }
}
