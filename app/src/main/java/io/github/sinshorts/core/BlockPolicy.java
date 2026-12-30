package io.github.sinshorts.core;

/** What to do on spotting a short video: wait, "Back" or go to the home screen. Pure logic, no Android. */
public final class BlockPolicy {

    public static final long COOLDOWN = 700;        // minimum ms between two "Back" presses
    private static final long RETRY_WINDOW = 4000;  // window for counting retries
    private static final int BACKS_BEFORE_HOME = 3;

    public enum Action { WAIT, BACK, HOME }

    private long lastAction, retryStart;
    private int retries;

    public Action next(boolean wholeApp, long now) {
        if (now - lastAction < COOLDOWN) return Action.WAIT;
        if (now - retryStart > RETRY_WINDOW) {
            retryStart = now;
            retries = 0;
        }
        retries++;
        lastAction = now;
        if (!wholeApp && retries < BACKS_BEFORE_HOME) return Action.BACK;
        retries = 0;
        return Action.HOME;
    }

    /** Something else has already acted (the swipe warning): respect the cooldown. */
    public void acted(long now) {
        lastAction = now;
    }
}
