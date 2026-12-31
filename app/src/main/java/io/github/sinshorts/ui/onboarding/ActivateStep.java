package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.sinshorts.R;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;

/** Setup step: turning the accessibility service on, unlocking the switch first if need be. */
final class ActivateStep {

    private static final String STATE_SAW_RESTRICTED = "sawRestricted";
    private static final String STATE_TRIED_TOGGLE = "tried";

    private final Activity activity;
    private final Widgets ui;
    private final StepViews views;
    private boolean triedToggle;        // has already tried to turn the switch on
    private boolean sawRestricted;      // we saw the setting locked in this session

    ActivateStep(Activity activity, Widgets ui, StepViews views) {
        this.activity = activity;
        this.ui = ui;
        this.views = views;
    }

    void restore(Bundle savedState) {
        triedToggle = savedState.getBoolean(STATE_TRIED_TOGGLE);
        sawRestricted = savedState.getBoolean(STATE_SAW_RESTRICTED);
    }

    void save(Bundle savedState) {
        savedState.putBoolean(STATE_TRIED_TOGGLE, triedToggle);
        savedState.putBoolean(STATE_SAW_RESTRICTED, sawRestricted);
    }

    /** Fills in the step and returns the label for the Next button. */
    String show() {
        views.title(activity.getString(R.string.setup_turn_on_protection));
        boolean enabled = SystemSettings.serviceEnabled(activity);
        if (enabled) {
            views.status(true, activity.getString(R.string.setup_protection_on),
                    activity.getString(R.string.setup_sin_shorts_can_now));
            return activity.getString(R.string.setup_next);
        }

        views.body(activity.getString(R.string.setup_android_requires_sin_shorts));

        int restricted = SystemSettings.restrictedState(activity);
        boolean newAndroid = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
        boolean justUnlocked = sawRestricted && restricted != SystemSettings.RESTRICTED;

        if (restricted == SystemSettings.RESTRICTED) {
            sawRestricted = true;
            lockedSteps();
        } else {
            turnOnSteps(justUnlocked);
            if (newAndroid && !justUnlocked) {
                unlockHelp();
            }
        }
        return activity.getString(R.string.setup_do_it_later);
    }

    /** The switch is blocked: how to unlock it, with buttons to try it and to open App info. */
    private void lockedSteps() {
        // Android locks the switch for apps installed from outside the Play Store
        LinearLayout unlockSteps = views.numbered(activity.getString(R.string.setup_first_unlock_the_setting),
                activity.getString(R.string.setup_tap_try_the_switch),
                activity.getString(R.string.setup_tap_open_app_info),
                activity.getString(R.string.setup_when_you_return_this));
        TextView explanation = ui.text(activity.getString(R.string.setup_android_does_this_with), StepViews.SMALL_TEXT_SP, ui.fgMuted, false);
        explanation.setPadding(0, ui.dp(StepViews.SPACING_DP), 0, 0);
        unlockSteps.addView(explanation);

        // Once you've tried the switch, the two buttons swap places
        if (triedToggle) {
            views.action(activity.getString(R.string.setup_open_app_info), true, openAppInfo());
            views.action(activity.getString(R.string.setup_try_the_switch_again), false, trySwitch());
        } else {
            views.action(activity.getString(R.string.setup_try_the_switch), true, trySwitch());
            views.action(activity.getString(R.string.setup_open_app_info), false, openAppInfo());
        }
    }

    /** Opens the screen with the switch, and remembers that it has been tried. */
    private View.OnClickListener trySwitch() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                triedToggle = true;
                SystemSettings.openServiceToggle(activity);
            }
        };
    }

    private View.OnClickListener openAppInfo() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                SystemSettings.openAppInfo(activity);
            }
        };
    }

    /** How to turn the switch on. */
    private void turnOnSteps(boolean justUnlocked) {
        views.numbered(justUnlocked ? activity.getString(R.string.setup_setting_unlocked_last_step) : null,
                activity.getString(R.string.setup_tap_turn_on),
                activity.getString(R.string.setup_turn_on_the_use),
                activity.getString(R.string.setup_in_the_dialog_that),
                activity.getString(R.string.setup_come_back_here_with));
        views.action(activity.getString(R.string.setup_turn_on), true, trySwitch());
    }

    /** Extra help for Android 13+, in case the switch is blocked without us being able to tell. */
    private void unlockHelp() {
        // Android 13+ locks this setting for apps installed from outside the Play Store, and it
        // can't always be detected: always show how to unlock it, without hiding it
        LinearLayout help = views.numbered(activity.getString(R.string.setup_if_the_switch_is),
                activity.getString(R.string.setup_close_that_dialog_android),
                activity.getString(R.string.setup_tap_open_app_info_2),
                activity.getString(R.string.setup_tap_the_menu_at),
                activity.getString(R.string.setup_come_back_here_and));
        Button appInfoButton = ui.button(activity.getString(R.string.setup_open_app_info));
        appInfoButton.setOnClickListener(openAppInfo());
        help.addView(appInfoButton);
        TextView note = ui.text(activity.getString(R.string.setup_the_option_only_appears), StepViews.SMALL_TEXT_SP, ui.fgMuted, false);
        help.addView(note);
    }
}
