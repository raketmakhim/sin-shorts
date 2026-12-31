package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import io.github.sinshorts.core.Language;
import io.github.sinshorts.ui.Widgets;

/** English / Español, at the top of the first step. */
final class LanguagePicker {

    private static final int LANGUAGE_BUTTON_GAP_DP = 6;
    private static final int LANGUAGE_BUTTON_HEIGHT_DP = 38;

    private final Activity activity;
    private final Widgets ui;

    LanguagePicker(Activity activity, Widgets ui) {
        this.activity = activity;
        this.ui = ui;
    }

    void addTo(LinearLayout content) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ui.text("Language · Idioma", StepViews.SMALL_TEXT_SP, ui.fgMuted, false), ui.weight());
        row.addView(langButton("English", Language.ENGLISH));
        row.addView(langButton("Español", Language.SPANISH));
        content.addView(row, ui.fullWidth(0));
    }

    private Button langButton(String label, final Language language) {
        Button button = ui.button(label);
        if (Language.current() == language) {
            button = ui.primary(label);
        }
        button.setTextSize(StepViews.NOTE_TEXT_SP);
        button.setMinHeight(ui.dp(LANGUAGE_BUTTON_HEIGHT_DP));
        button.setMinimumHeight(ui.dp(LANGUAGE_BUTTON_HEIGHT_DP));
        button.setOnClickListener(switchTo(language));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonParams.leftMargin = ui.dp(LANGUAGE_BUTTON_GAP_DP);
        button.setLayoutParams(buttonParams);
        return button;
    }

    private View.OnClickListener switchTo(final Language language) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (Language.current() == language) {
                    return;
                }
                Language.set(activity, language);
                activity.recreate();
            }
        };
    }
}
