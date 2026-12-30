package io.github.sinshorts.blocker;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.HashSet;
import java.util.Set;

/** The phone's home screen apps: which they are, and whether one is showing. */
public class Launcher {

    private final Set<String> packages = new HashSet<String>();
    private final AccessibilityService service;

    public Launcher(AccessibilityService service) {
        this.service = service;
        findPackages();
    }

    public Set<String> packages() {
        return packages;
    }

    /** Is the home screen or the recent apps view showing? (gesture for leaving Instagram) */
    public boolean visible() {
        if (packages.isEmpty()) {
            return false;
        }
        try {
            for (AccessibilityWindowInfo window : service.getWindows()) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                    continue;
                }
                AccessibilityNodeInfo root = window.getRoot();
                boolean isLauncher = root != null && root.getPackageName() != null
                        && packages.contains(root.getPackageName().toString());
                if (isLauncher) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void findPackages() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo ri : service.getPackageManager().queryIntentActivities(home, 0)) {
                packages.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignored) {
        }
    }
}
