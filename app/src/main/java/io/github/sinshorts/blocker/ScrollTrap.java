package io.github.sinshorts.blocker;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;

import io.github.sinshorts.blocker.instagram.helpers.InstagramHomeTab;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.overlay.SwipeWarning;

/** After you swipe past a shared video: shows a warning and, behind it, goes back to the home tab. */
public final class ScrollTrap {

    private static final int MAX_BACK_PRESSES = 4;
    private static final long NAV_STEP = 450;  // ms for a screen to settle after Back

    private final AccessibilityService service;
    private final Handler handler;
    private final SwipeWarning swipeWarning;
    private final Runnable onEnd;
    private int backPressCount;
    private String swipedApp = "";

    /** Behind the overlay: Back out of the video (and the chat) until the Home tab can be pressed. */
    private final Runnable navigateHome = new Runnable() {
        @Override
        public void run() {
            // The first Back always happens: it is what closes the video
            if (backPressCount > 0) {
                // Only Instagram needs more than that: keep going until its home tab is pressed
                if (!swipedApp.equals(Rules.INSTAGRAM)) {
                    return;
                }
                if (InstagramHomeTab.reached(service)) {
                    return;
                }
                if (backPressCount >= MAX_BACK_PRESSES) {
                    return;
                }
            }
            backPressCount++;
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
            handler.postDelayed(this, NAV_STEP);
        }
    };

    public ScrollTrap(AccessibilityService service, Handler handler, Runnable onEnd) {
        this.service = service;
        this.handler = handler;
        this.onEnd = onEnd;
        swipeWarning = new SwipeWarning(service);
    }

    /** Shows the warning, remembering where the swipe happened, and starts going back. */
    public void start(String screenApp) {
        swipedApp = screenApp;
        backPressCount = 0;
        swipeWarning.show(new Runnable() {
            @Override
            public void run() {
                end();
            }
        });

        handler.removeCallbacks(navigateHome);
        handler.post(navigateHome);
    }

    public void end() {
        hide();
        onEnd.run();
    }

    /** Stops going back and removes the warning. */
    public void hide() {
        handler.removeCallbacks(navigateHome);
        swipeWarning.hide();
    }

    public boolean showing() {
        return swipeWarning.showing();
    }
}
