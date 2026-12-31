package io.github.sinshorts.ui.onboarding;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.sinshorts.ui.Widgets;

/** The building blocks each step of the setup guide is made from. */
final class StepViews {

    private static final int BADGE_GAP_DP = 12;
    private static final int BADGE_SIZE_DP = 24;
    private static final int BODY_GAP_DP = 16;
    static final int BODY_TEXT_SP = 16;
    private static final int ITEM_TEXT_SP = 15;
    static final int NOTE_TEXT_SP = 14;
    private static final int PARAGRAPH_GAP_DP = 6;
    private static final int PLAIN_BUTTON_MARGIN_DP = 2;
    private static final int PRIMARY_BUTTON_MARGIN_DP = 6;
    private static final int ROW_PADDING_DP = 5;
    static final int SMALL_TEXT_SP = 13;
    static final int SPACING_DP = 8;
    private static final int STATUS_BADGE_SIZE_DP = 28;
    private static final int STATUS_TEXT_SP = 17;
    private static final int TITLE_TEXT_SP = 28;

    private final Activity activity;
    private final Widgets ui;
    private final LinearLayout content;

    StepViews(Activity activity, Widgets ui, LinearLayout content) {
        this.activity = activity;
        this.ui = ui;
        this.content = content;
    }

    void title(String text) {
        TextView label = ui.text(text, TITLE_TEXT_SP, ui.fg, true);
        label.setPadding(0, ui.dp(SPACING_DP), 0, ui.dp(SPACING_DP));
        content.addView(label);
    }

    void body(String text) {
        TextView label = ui.text(text, BODY_TEXT_SP, ui.fgMuted, false);
        label.setPadding(0, 0, 0, ui.dp(BODY_GAP_DP));
        content.addView(label);
    }

    /** A card with a bold heading and a paragraph under it. */
    void infoCard(String heading, String text) {
        LinearLayout card = ui.card(content);
        card.addView(ui.text(heading, BODY_TEXT_SP, ui.fg, true));
        TextView paragraph = ui.text(text, NOTE_TEXT_SP, ui.fgMuted, false);
        paragraph.setPadding(0, ui.dp(PARAGRAPH_GAP_DP), 0, 0);
        card.addView(paragraph);
    }

    /** Numbered list inside a card. */
    LinearLayout numbered(String heading, String... items) {
        LinearLayout card = ui.card(content);
        if (heading != null) {
            TextView headingLabel = ui.text(heading, BODY_TEXT_SP, ui.fg, true);
            headingLabel.setPadding(0, 0, 0, ui.dp(SPACING_DP));
            card.addView(headingLabel);
        }
        for (int i = 0; i < items.length; i++) {
            card.addView(numberedRow(i + 1, items[i]));
        }
        return card;
    }

    /** One list line: the number in a circle, then the text. */
    private LinearLayout numberedRow(int position, String item) {
        TextView number = ui.text(String.valueOf(position), SMALL_TEXT_SP, ui.onAccent, true);
        TextView label = ui.text(item, ITEM_TEXT_SP, ui.fg, false);
        LinearLayout row = badgeRow(number, ui.accent, BADGE_SIZE_DP, label);
        row.setPadding(0, ui.dp(ROW_PADDING_DP), 0, ui.dp(ROW_PADDING_DP));
        return row;
    }

    /** A line with a mark in a coloured circle, then the text. */
    private LinearLayout badgeRow(TextView mark, int circleColour, int sizeDp, TextView label) {
        LinearLayout row = new LinearLayout(activity);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(ui.dot(circleColour));
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp));
        markParams.rightMargin = ui.dp(BADGE_GAP_DP);
        row.addView(mark, markParams);
        row.addView(label, ui.weight());
        return row;
    }

    /** Result card with a coloured dot. */
    void status(boolean good, String headline, String detail) {
        LinearLayout card = ui.card(content);
        TextView mark = ui.text(good ? "✓" : "!", ITEM_TEXT_SP, ui.onAccent, true);
        TextView label = ui.text(headline, STATUS_TEXT_SP, ui.fg, true);
        LinearLayout row = badgeRow(mark, good ? ui.ok : ui.warn, STATUS_BADGE_SIZE_DP, label);
        row.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(row);
        if (detail != null) {
            TextView detailLabel = ui.text(detail, NOTE_TEXT_SP, ui.fgMuted, false);
            detailLabel.setPadding(0, ui.dp(SPACING_DP), 0, 0);
            card.addView(detailLabel);
        }
    }

    Button action(String label, boolean primary, View.OnClickListener listener) {
        Button button = primary ? ui.primary(label) : ui.button(label);
        button.setOnClickListener(listener);
        content.addView(button, ui.fullWidth(primary ? PRIMARY_BUTTON_MARGIN_DP : PLAIN_BUTTON_MARGIN_DP));
        return button;
    }

    void checkRow(LinearLayout parent, boolean good, String label) {
        TextView mark = ui.text(good ? "✓" : "–", NOTE_TEXT_SP, good ? ui.onAccent : ui.fgMuted, true);
        TextView text = ui.text(label, ITEM_TEXT_SP, good ? ui.fg : ui.fgMuted, false);
        LinearLayout row = badgeRow(mark, good ? ui.ok : ui.line, BADGE_SIZE_DP, text);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(ROW_PADDING_DP), 0, ui.dp(ROW_PADDING_DP));
        parent.addView(row);
    }
}
