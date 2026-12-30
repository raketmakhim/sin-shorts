package io.github.sinshorts.core;

import java.util.Set;

/**
 * Videos people send you: that one is allowed, and only that one. Pure logic, no Android (tested on the PC);
 * the service gives it the data and the time.
 */
public final class SharedVideoPass {

    private static final long ENTRY_WINDOW = 4000; // ms after arriving from another app that still count as opening it
    private static final long GRACE = 1200;        // ms at the start when scrolls don't count

    private static final String INSTAGRAM = "com.instagram.android";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String YOUTUBE = "com.google.android.youtube";

    private boolean revoked;
    private long grantedAt;
    private String allowedApp;
    private String allowedUrl;

    /** Packages that appear on top without you having switched apps. */
    public static boolean isTransient(String appPackage, String ownPackage) {
        boolean isOwnApp = appPackage.equals(ownPackage);
        boolean isSystemUi = appPackage.equals(SYSTEM_UI);
        boolean isKeyboard = appPackage.contains("inputmethod") || appPackage.contains("keyboard");

        return isOwnApp || isSystemUi || isKeyboard;
    }

    /** Have you just arrived from another app (not from the home screen)? */
    public static boolean openedFromOtherApp(String previousApp, long msSinceEntry, Set<String> launchers,
            String ownPackage) {
        boolean justArrived = msSinceEntry < ENTRY_WINDOW;
        boolean cameFromAnApp = previousApp.length() > 0
                && !launchers.contains(previousApp)
                && !isTransient(previousApp, ownPackage);

        return justArrived && cameFromAnApp;
    }

    /** Is this scroll moving on to the next video (and not, say, opening the comments)? */
    public static boolean isNextVideoSwipe(String appPackage, String viewId) {
        switch (appPackage) {
            case INSTAGRAM:
                return viewId != null && viewId.contains("clips");
            case YOUTUBE:
                return viewId != null && viewId.contains("reel");
            default:
                return true; // TikTok and others: any scroll moves on to the next one
        }
    }

    /**
     * There is a short video on screen: may it be watched? {@code url} is only for browsers (otherwise null).
     * {@code invited}: you come from a chat or another app.
     */
    public boolean allows(String appPackage, String url, boolean invited, long now) {
        if (hasPermissionFor(appPackage)) {
            boolean sameVideo = allowedUrl == null || allowedUrl.equals(url);
            return !revoked && sameVideo;
        }
        if (!invited) {
            return false;
        }
        allowedApp = appPackage;
        allowedUrl = url;
        grantedAt = now;
        revoked = false;
        return true;
    }

    /** Is there a permission that a swipe can use up? (In browsers the address decides.) */
    public boolean revocableBySwipe(String appPackage, long now) {
        boolean canBeRevoked = hasPermissionFor(appPackage) && allowedUrl == null && !revoked;
        boolean graceIsOver = now - grantedAt > GRACE;

        return canBeRevoked && graceIsOver;
    }

    public boolean hasPermissionFor(String appPackage) {
        return appPackage.equals(allowedApp);
    }

    public void revoke() {
        revoked = true;
    }

    /** You have moved to another app. */
    public void onForeground(String appPackage) {
        if (!hasPermissionFor(appPackage)) {
            clear();
        }
    }

    /** There is no short video in {@code appPackage} any more: the permission isn't valid for the next one. */
    public void onNoShortVideo(String appPackage) {
        if (hasPermissionFor(appPackage)) {
            clear();
        }
    }

    public void clear() {
        allowedApp = null;
    }
}
