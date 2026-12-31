package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.content.SharedPreferences;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.PauseActivity;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;

/** Setup step: a switch for each category that can be blocked. */
final class ChooseStep {

    private static final int SWITCH_WIDTH_DP = 56;      // room left beside the text for the switch

    private final Activity activity;
    private final Widgets ui;
    private final SharedPreferences prefs;
    private final StepViews views;
    private final LinearLayout content;

    ChooseStep(Activity activity, Widgets ui, SharedPreferences prefs, StepViews views, LinearLayout content) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.views = views;
        this.content = content;
    }

    /** Fills in the step and returns the label for the Next button. */
    String show() {
        views.title(activity.getString(R.string.setup_choose_what_to_block_2));
        views.body(activity.getString(R.string.setup_you_can_change_this));

        LinearLayout categoriesCard = ui.card(content);
        for (int i = 0; i < Rules.CATEGORIES.length; i++) {
            if (i > 0) {
                ui.divider(categoriesCard);
            }
            addCategory(categoriesCard, Rules.CATEGORIES[i]);
        }
        return activity.getString(R.string.setup_next);
    }

    /** A category's switch, with its description under it. */
    private void addCategory(LinearLayout card, Rules.Category category) {
        Switch toggle = new Switch(activity);
        toggle.setText(category.title(activity));
        toggle.setTextSize(StepViews.BODY_TEXT_SP);
        toggle.setTextColor(ui.fg);
        toggle.setChecked(prefs.getBoolean(category.key, category.defaultOn));
        toggle.setOnCheckedChangeListener(onToggle(category));
        card.addView(toggle, ui.fullWidth(0));

        TextView subtitle = ui.text(category.subtitle(activity), StepViews.SMALL_TEXT_SP, ui.fgMuted, false);
        subtitle.setPadding(0, 0, ui.dp(SWITCH_WIDTH_DP), 0);
        card.addView(subtitle);
    }

    private CompoundButton.OnCheckedChangeListener onToggle(final Rules.Category category) {
        return new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                boolean setUpBefore = prefs.getBoolean(SystemSettings.KEY_ONBOARDING_DONE, false);
                if (!checked && setUpBefore) {
                    // Going through the guide again is no way to skip the 30 s wait
                    button.setOnCheckedChangeListener(null);
                    button.setChecked(true);
                    button.setOnCheckedChangeListener(this);
                    activity.startActivity(PauseActivity.setting(activity, category.key, false,
                            category.title(activity)));
                    return;
                }
                prefs.edit().putBoolean(category.key, checked).apply();
            }
        };
    }
}
