package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.sinshorts.R;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;

/** The progress dots and "step x of y" at the top of the setup guide. */
final class StepHeader {

    private static final int CURRENT_DOT_WIDTH_DP = 22;
    private static final int DOT_CORNER_RADIUS_DP = 4;
    private static final int DOT_GAP_DP = 6;
    private static final int DOT_SIZE_DP = 8;
    private static final int PADDING_BOTTOM_DP = 4;
    private static final int PADDING_TOP_DP = 14;
    private static final int STEPS = 7;
    private static final int UNNUMBERED_STEPS = 2;     // welcome and done have no "step x of y"

    private final Activity activity;
    private final Widgets ui;
    private LinearLayout dots;
    private TextView stepLabel;

    StepHeader(Activity activity, Widgets ui) {
        this.activity = activity;
        this.ui = ui;
    }

    LinearLayout view() {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(ui.dp(OnboardingActivity.SCREEN_PADDING_DP), ui.dp(PADDING_TOP_DP),
                ui.dp(OnboardingActivity.SCREEN_PADDING_DP), ui.dp(PADDING_BOTTOM_DP));
        dots = new LinearLayout(activity);
        header.addView(dots, ui.weight());
        stepLabel = ui.text("", StepViews.SMALL_TEXT_SP, ui.fgMuted, false);
        header.addView(stepLabel);
        return header;
    }

    /** Redraws the dots and the label for the given step. */
    void show(int step) {
        dots.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
            addDot(i, step);
        }
        boolean numbered = step != OnboardingActivity.WELCOME && step != OnboardingActivity.DONE;
        String progress = "";
        if (numbered) {
            progress = activity.getString(R.string.setup_step_of, step, stepCount());
        }
        stepLabel.setText(progress);
    }

    /** One dot: wider for the current step, coloured once reached. */
    private void addDot(int position, int step) {
        int widthDp = DOT_SIZE_DP;
        if (position == step) {
            widthDp = CURRENT_DOT_WIDTH_DP;
        }
        int colour = ui.line;
        if (position <= step) {
            colour = ui.accent;
        }
        View dot = new View(activity);
        dot.setBackground(ui.rounded(colour, DOT_CORNER_RADIUS_DP));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(ui.dp(widthDp), ui.dp(DOT_SIZE_DP));
        dotParams.rightMargin = ui.dp(DOT_GAP_DP);
        dots.addView(dot, dotParams);
    }

    private int stepCount() {
        int numberedSteps = STEPS - UNNUMBERED_STEPS;
        if (SystemSettings.installedFromPlayStore(activity)) {
            return numberedSteps - 1;    // Play Store installs skip PROTECT
        }
        return numberedSteps;
    }
}
