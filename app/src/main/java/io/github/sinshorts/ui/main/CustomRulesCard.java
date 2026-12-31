package io.github.sinshorts.ui.main;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.Widgets;

/** The card where extra blocking rules are typed in and saved. */
public final class CustomRulesCard {

    private static final int RULES_MIN_LINES = 4;
    private static final int TEXT_ABOVE_GAP_DP = 8;

    private final Activity activity;
    private final Widgets ui;
    private final SharedPreferences prefs;
    private final SettingRows rows;
    private EditText customRulesInput;
    private TextView customRulesFeedback;

    public CustomRulesCard(Activity activity, Widgets ui, SharedPreferences prefs, SettingRows rows) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.rows = rows;
    }

    public void addTo(LinearLayout page) {
        rows.section(page, activity.getString(R.string.main_custom_rules));
        TextView explanation = ui.text(activity.getString(R.string.main_if_an_app_changes), SettingRows.NOTE_TEXT_SP, ui.fgMuted, false);
        customRulesInput = createRulesInput();
        customRulesFeedback = ui.text("", SettingRows.SMALL_TEXT_SP, ui.fgMuted, false);
        Button save = ui.button(activity.getString(R.string.main_save_rules));

        save.setOnClickListener(saveRules());

        LinearLayout rulesCard = ui.card(page);
        rulesCard.addView(explanation);
        rulesCard.addView(customRulesInput, ui.fullWidth(TEXT_ABOVE_GAP_DP));
        rulesCard.addView(customRulesFeedback);
        rulesCard.addView(save);
    }

    /** The box where the rules are typed: one rule per line, in a fixed-width font. */
    private EditText createRulesInput() {
        EditText input = new EditText(activity);

        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingRows.SMALL_TEXT_SP);
        input.setTextColor(ui.fg);
        input.setHintTextColor(ui.fgMuted);
        // Input type first: it can reset the line settings below
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHorizontallyScrolling(false);
        input.setMinLines(RULES_MIN_LINES);
        input.setGravity(Gravity.TOP | Gravity.START);

        input.setHint("com.google.android.youtube | id:reel_recycler");
        String text = prefs.getString(Rules.KEY_CUSTOM, "");
        if (text.length() == 0) {
            text = Rules.customHelp(activity);
        }
        input.setText(text);
        return input;
    }

    /** Saves the custom rules and says how many lines could not be read. */
    private View.OnClickListener saveRules() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String rulesText = customRulesInput.getText().toString();
                prefs.edit().putString(Rules.KEY_CUSTOM, rulesText).apply();
                showSaveResult(Rules.countInvalid(rulesText));
            }
        };
    }

    private void showSaveResult(int badLines) {
        if (badLines == 0) {
            customRulesFeedback.setTextColor(ui.ok);
            customRulesFeedback.setText(activity.getString(R.string.main_saved));
        } else {
            customRulesFeedback.setTextColor(ui.warn);
            customRulesFeedback.setText(activity.getResources().getQuantityString(R.plurals.main_bad_lines, badLines, badLines));
        }
    }
}
