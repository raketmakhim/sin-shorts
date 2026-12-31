package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.SystemSettings;

/** Setup step: opening a short video to see that it gets blocked. */
final class TestStep {

    private static final String STATE_TEST_PASSED = "passed";
    private static final int NOT_TESTED = -1;
    private static final String INSTAGRAM_REELS_URL = "https://www.instagram.com/reels/";
    private static final String YOUTUBE_SHORTS_URL = "https://www.youtube.com/shorts";

    private final Activity activity;
    private final SharedPreferences prefs;
    private final StepViews views;
    private final View.OnClickListener goToActivate;
    private boolean testRunning;
    private boolean testPassed;
    private int totalBeforeTest = NOT_TESTED;

    TestStep(Activity activity, SharedPreferences prefs, StepViews views, View.OnClickListener goToActivate) {
        this.activity = activity;
        this.prefs = prefs;
        this.views = views;
        this.goToActivate = goToActivate;
    }

    boolean passed() {
        return testPassed;
    }

    /** Back from the video: it passed if the block counter went up. */
    void onReturn() {
        if (!testRunning) {
            return;
        }
        testRunning = false;
        if (prefs.getInt(Rules.KEY_TOTAL, 0) > totalBeforeTest) {
            testPassed = true;
        }
    }

    void restore(Bundle savedState) {
        testPassed = savedState.getBoolean(STATE_TEST_PASSED);
    }

    void save(Bundle savedState) {
        savedState.putBoolean(STATE_TEST_PASSED, testPassed);
    }

    /** Fills in the step and returns the label for the Next button. */
    String show() {
        views.title(activity.getString(R.string.setup_try_it));

        if (!SystemSettings.serviceEnabled(activity)) {
            protectionOffSteps();
            return activity.getString(R.string.setup_skip_the_test);
        }
        turnBlockingOn();
        views.body(activity.getString(R.string.setup_tap_a_button_a));
        testResult();

        testButton(activity.getString(R.string.setup_open_youtube_shorts), !testPassed, YOUTUBE_SHORTS_URL);
        testButton(activity.getString(R.string.setup_open_instagram_reels), false, INSTAGRAM_REELS_URL);

        String nextLabel = activity.getString(R.string.setup_skip_the_test);
        if (testPassed) {
            nextLabel = activity.getString(R.string.setup_next);
        }
        return nextLabel;
    }

    /** Nothing can be tested yet: say so and offer the way back to step 1. */
    private void protectionOffSteps() {
        views.status(false, activity.getString(R.string.setup_protection_is_off),
                activity.getString(R.string.setup_nothing_can_be_blocked));
        views.action(activity.getString(R.string.setup_go_to_step_1), true, goToActivate);
    }

    /** Blocking has to be running for the test. */
    private void turnBlockingOn() {
        boolean active = prefs.getBoolean(Rules.KEY_ENABLED, true);
        if (!active || Pause.isPaused(activity)) {
            prefs.edit().putBoolean(Rules.KEY_ENABLED, true).apply();
            Pause.resume(activity);
        }
    }

    /** Whether the last try worked. Shows nothing before the first one. */
    private void testResult() {
        if (testPassed) {
            views.status(true, activity.getString(R.string.setup_it_works), activity.getString(R.string.setup_sin_shorts_took_you));
        } else if (totalBeforeTest != NOT_TESTED) {
            views.status(false, activity.getString(R.string.setup_it_didnt_take_you),
                    activity.getString(R.string.setup_try_opening_the_shorts));
        }
    }

    private void testButton(String label, boolean primary, final String url) {
        views.action(label, primary, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startTest(url);
            }
        });
    }

    private void startTest(String url) {
        totalBeforeTest = prefs.getInt(Rules.KEY_TOTAL, 0);
        testRunning = true;
        if (!SystemSettings.openLink(activity, url)) {
            testRunning = false;
            Toast.makeText(activity, activity.getString(R.string.setup_couldnt_open_the_link), Toast.LENGTH_SHORT).show();
        }
    }
}
