package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.sinshorts.MainActivity;
import io.github.sinshorts.R;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;

/**
 * Wizard that opens the first time and walks through every setting that is needed.
 * Each step checks by itself whether it is done when you come back from Android's Settings.
 */
public class OnboardingActivity extends Activity {

    static final int WELCOME = 0, ACTIVATE = 1, BATTERY = 2, CHOOSE = 3, TEST = 4, PROTECT = 5, DONE = 6;
    private static final int BAR_PADDING_BOTTOM_DP = 14;
    private static final int BAR_PADDING_LEFT_DP = 14;
    private static final int BAR_PADDING_RIGHT_DP = 18;
    private static final int BAR_PADDING_TOP_DP = 8;
    private static final int CONTENT_PADDING_BOTTOM_DP = 24;
    private static final int CONTENT_PADDING_TOP_DP = 16;
    private static final int FADE_IN_MS = 220;
    private static final int NEXT_STEP_DELAY_MS = 1400;
    private static final int NOTE_GAP_DP = 14;
    static final int SCREEN_PADDING_DP = 22;
    private static final int SPACER_HEIGHT_PX = 1;
    private static final String STATE_STEP = "step";

    private Widgets ui;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int step = WELCOME;
    private LinearLayout content;
    private ScrollView scroll;
    private Button back, next;

    private boolean wasEnabled;         // to notice the moment it gets turned on
    private StepViews views;
    private ActivateStep activateStep;
    private TestStep testStep;
    private ChooseStep chooseStep;
    private StepHeader stepHeader;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Language.localize(base));
    }

    @Override
    protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        ui = new Widgets(this);
        prefs = getSharedPreferences(Rules.PREFS, MODE_PRIVATE);
        wasEnabled = SystemSettings.serviceEnabled(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        stepHeader = new StepHeader(this, ui);
        root.addView(stepHeader.view());
        root.addView(stepContent(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(bottomBar());

        views = new StepViews(this, ui, content);
        activateStep = new ActivateStep(this, ui, views);
        testStep = new TestStep(this, prefs, views, goToActivate());
        chooseStep = new ChooseStep(this, ui, prefs, views, content);
        restoreState(savedState);

        // The header at the top and the bar at the bottom must keep clear of the system bars
        ui.edgeToEdge(root, root, 0, 0, 0, 0);
        setContentView(root);
        render();
    }

    /** Brings back the step and its flags after the screen is recreated. */
    private void restoreState(Bundle savedState) {
        if (savedState != null) {
            step = savedState.getInt(STATE_STEP, WELCOME);
            activateStep.restore(savedState);
            testStep.restore(savedState);
        }
    }

    /** The scrolling area that each step fills in. */
    private ScrollView stepContent() {
        scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(SCREEN_PADDING_DP), ui.dp(CONTENT_PADDING_TOP_DP),
                ui.dp(SCREEN_PADDING_DP), ui.dp(CONTENT_PADDING_BOTTOM_DP));
        scroll.addView(content);
        return scroll;
    }

    /** The Back and Next buttons. */
    private LinearLayout bottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(BAR_PADDING_LEFT_DP), ui.dp(BAR_PADDING_TOP_DP),
                ui.dp(BAR_PADDING_RIGHT_DP), ui.dp(BAR_PADDING_BOTTOM_DP));
        back = ui.button(getString(R.string.setup_back));
        back.setTextColor(ui.fgMuted);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                go(step - 1);
            }
        });
        bar.addView(back);
        // Horizontal spacer: fixed 1 px height (with wrap_content it took up the whole screen)
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, SPACER_HEIGHT_PX, 1f));
        next = ui.primary(getString(R.string.setup_next));
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (step == DONE) finishOnboarding();
                else go(step + 1);
            }
        });
        bar.addView(next);
        return bar;
    }

    @Override
    protected void onSaveInstanceState(Bundle savedState) {
        super.onSaveInstanceState(savedState);
        savedState.putInt(STATE_STEP, step);
        activateStep.save(savedState);
        testStep.save(savedState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean enabled = SystemSettings.serviceEnabled(this);

        if (step == TEST) {
            testStep.onReturn();
        }
        render();

        // Just turned on: show it, then move on to the next step by itself
        if (step == ACTIVATE && enabled && !wasEnabled) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (step == ACTIVATE) go(BATTERY);
                }
            }, NEXT_STEP_DELAY_MS);
        }
        wasEnabled = enabled;
    }

    @Override
    public void onBackPressed() {
        if (step > WELCOME) go(step - 1);
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void go(int target) {
        handler.removeCallbacksAndMessages(null);
        if (target == PROTECT && SystemSettings.installedFromPlayStore(this)) target = target > step ? DONE : TEST;
        step = Math.max(WELCOME, Math.min(DONE, target));
        render();
        scroll.scrollTo(0, 0);
        content.setAlpha(0f);
        content.animate().alpha(1f).setDuration(FADE_IN_MS).start();
    }

    private void finishOnboarding() {
        prefs.edit().putBoolean(SystemSettings.KEY_ONBOARDING_DONE, true).apply();
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    // ------------------------------------------------------------------ drawing

    private void render() {
        content.removeAllViews();
        stepHeader.show(step);
        back.setText(getString(R.string.setup_back));
        back.setVisibility(step == WELCOME ? View.INVISIBLE : View.VISIBLE);
        next.setEnabled(true);
        next.setAlpha(1f);

        switch (step) {
            case WELCOME: renderWelcome(); break;
            case ACTIVATE: setNext(activateStep.show()); break;
            case BATTERY: renderBattery(); break;
            case CHOOSE: setNext(chooseStep.show()); break;
            case TEST: setNext(testStep.show()); break;
            case PROTECT: renderProtect(); break;
            default: renderDone(); break;
        }
    }

    private void setNext(String label) {
        next.setText(label);
    }

    // ------------------------------------------------------------------ steps

    private void renderWelcome() {
        new LanguagePicker(this, ui).addTo(content);
        views.title(getString(R.string.setup_lets_get_it_running));
        views.body(getString(R.string.setup_sin_shorts_automatically_takes));

        views.numbered(
                getString(R.string.setup_what_well_do),
                // the steps
                getString(R.string.setup_turn_on_protection_in),
                getString(R.string.setup_stop_android_from_pausing),
                getString(R.string.setup_choose_what_to_block),
                getString(R.string.setup_test_that_it_works));

        if (!SystemSettings.installedFromPlayStore(this)) {
            views.infoCard(
                    getString(R.string.setup_installed_from_an_apk),
                    getString(R.string.setup_you_probably_paused_play));
        }

        views.infoCard(
                getString(R.string.setup_your_privacy),
                getString(R.string.setup_the_app_has_no));

        setNext(getString(R.string.setup_start));
    }

    private void renderBattery() {
        views.title(getString(R.string.setup_keep_it_running));

        if (SystemSettings.batteryUnrestricted(this)) {
            views.status(true, getString(R.string.setup_done), getString(R.string.setup_android_wont_stop_sin));
            setNext(getString(R.string.setup_next));
            return;
        }

        views.body(getString(R.string.setup_recommended_so_android_doesnt));
        views.numbered(null,
                getString(R.string.setup_tap_allow),
                getString(R.string.setup_in_the_let_app));
        views.action(getString(R.string.setup_allow), true, allowBattery());
        setNext(getString(R.string.setup_skip));
    }

    private View.OnClickListener allowBattery() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                SystemSettings.requestBatteryUnrestricted(OnboardingActivity.this);
            }
        };
    }

    private View.OnClickListener goToActivate() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                go(ACTIVATE);
            }
        };
    }

    private void renderProtect() {
        views.title(getString(R.string.setup_turn_play_protect_back));
        views.body(getString(R.string.setup_to_install_sin_shorts));
        views.numbered(null,
                getString(R.string.setup_tap_open_play_protect),
                getString(R.string.setup_tap_the_gear_at),
                getString(R.string.setup_turn_on_scan_apps),
                getString(R.string.setup_come_back_here_with));
        views.action(getString(R.string.setup_open_play_protect), true, openPlayProtect());
        TextView note = ui.text(getString(R.string.setup_if_play_protect_later), StepViews.SMALL_TEXT_SP, ui.fgMuted, false);
        note.setPadding(0, ui.dp(NOTE_GAP_DP), 0, 0);
        content.addView(note);
        setNext(getString(R.string.setup_done_next));
    }

    private View.OnClickListener openPlayProtect() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!SystemSettings.openPlayProtect(OnboardingActivity.this)) {
                    Toast.makeText(OnboardingActivity.this, getString(R.string.setup_open_the_play_store),
                            Toast.LENGTH_LONG).show();
                }
            }
        };
    }

    private void renderDone() {
        boolean enabled = SystemSettings.serviceEnabled(this);
        String heading = getString(R.string.setup_almost_there);
        String explanation = getString(R.string.setup_protection_still_needs_to);
        if (enabled) {
            heading = getString(R.string.setup_all_set);
            explanation = getString(R.string.setup_sin_shorts_is_already);
        }
        views.title(heading);
        views.body(explanation);

        checklist(enabled);

        if (!enabled) {
            views.action(getString(R.string.setup_turn_on_now), true, goToActivate());
        }

        views.infoCard(getString(R.string.setup_good_to_know),
                getString(R.string.setup_you_can_pause_blocking));
        setNext(getString(R.string.setup_go_to_sin_shorts));
    }

    /** What has been set up so far, ticked or not. */
    private void checklist(boolean enabled) {
        LinearLayout card = ui.card(content);
        views.checkRow(card, enabled, getString(R.string.setup_protection_on));
        views.checkRow(card, SystemSettings.batteryUnrestricted(this),
                getString(R.string.setup_no_battery_restrictions_recommended));
        views.checkRow(card, testStep.passed(), getString(R.string.setup_test_passed));
    }
}
