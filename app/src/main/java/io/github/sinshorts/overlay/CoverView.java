package io.github.sinshorts.overlay;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Language;
import android.accessibilityservice.AccessibilityService;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** What the cover looks like. */
final class CoverView {

    private static final float LINE_SPACING = 1.15f;
    private static final float SMALL_CAPS_LETTER_SPACING = 0.1f;

    // Colours
    private static final int CORAL = 0xFFFF6B6E;
    private static final int DARK_GREY = 0xFF666666;
    private static final int MAROON = 0xFF1A0505;
    private static final int MID_GREY = 0xFFA8A8A8;
    private static final int NEAR_BLACK = 0xFF0F0F0F;
    private static final int OFF_WHITE = 0xFFFAFAFA;
    private static final int WHITE = 0xFFFFFFFF;

    // Sizes: DP for spacing, SP for text
    private static final int BRAND_TEXT_SP = 12;
    private static final int BUTTON_CORNER_DP = 24;
    private static final int BUTTON_HEIGHT_DP = 50;
    private static final int BUTTON_TEXT_SP = 16;
    private static final int BUTTON_TOP_MARGIN_DP = 20;
    private static final int BODY_TEXT_SP = 15;
    private static final int HINT_GAP_DP = 16;
    private static final int HINT_TEXT_SP = 13;
    private static final int SIDE_PADDING_DP = 28;
    private static final int TITLE_GAP_DP = 8;
    private static final int TITLE_TEXT_SP = 22;
    private static final int TOP_PADDING_DP = 16;

    private final AccessibilityService service;
    private final FeedCover.Actions actions;

    CoverView(AccessibilityService service, FeedCover.Actions actions) {
        this.service = service;
        this.actions = actions;
    }

    /** The cover itself: brand name, title, explanation and a button, centred on a plain background. */
    View build(int coverMode) {
        boolean lightTheme = !Overlays.isDarkTheme(service);

        // Dark theme colours, swapped below for the light theme
        int accentColor = CORAL;
        int backgroundColor = NEAR_BLACK;
        int buttonTextColor = MAROON;
        int mutedTextColor = MID_GREY;
        int textColor = Overlays.LIGHT_GREY;

        if (lightTheme) {
            accentColor = Overlays.RED;
            backgroundColor = OFF_WHITE;
            buttonTextColor = WHITE;
            mutedTextColor = DARK_GREY;
            textColor = Overlays.CHARCOAL;
        }

        LinearLayout panel = coverPanel(backgroundColor);

        final boolean isHomeFeed = coverMode == FeedCover.HOME_FEED;
        int bodyId;
        int buttonId;
        int titleId;

        if (isHomeFeed) {
            bodyId = R.string.cover_home_mixes_in_endless;
            buttonId = R.string.cover_open_following;
            titleId = R.string.cover_only_people_you_follow;
        } else {
            bodyId = R.string.cover_this_is_only_content;
            buttonId = R.string.cover_search;
            titleId = R.string.cover_explore_is_covered;
        }

        panel.addView(label("SIN SHORTS", BRAND_TEXT_SP, accentColor, true));

        TextView title = label(Language.text(service, titleId), TITLE_TEXT_SP, textColor, true);
        title.setPadding(0, dp(TITLE_GAP_DP), 0, dp(TITLE_GAP_DP));
        panel.addView(title);
        panel.addView(label(Language.text(service, bodyId), BODY_TEXT_SP, mutedTextColor, false));

        Button button = coverButton(Language.text(service, buttonId), accentColor, buttonTextColor, isHomeFeed);
        panel.addView(button, buttonLayout());

        if (isHomeFeed) {
            TextView hint = label(Language.text(service, R.string.cover_or_tap_the_instagram),
                    HINT_TEXT_SP, mutedTextColor, false);
            hint.setPadding(0, dp(HINT_GAP_DP), 0, 0);
            panel.addView(hint);
        }
        return panel;
    }

    /** The plain background the cover's text and button sit on. It takes every touch. */
    private LinearLayout coverPanel(int backgroundColor) {
        LinearLayout panel = new LinearLayout(service);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setBackgroundColor(backgroundColor);
        panel.setPadding(dp(SIDE_PADDING_DP), dp(TOP_PADDING_DP), dp(SIDE_PADDING_DP), dp(TOP_PADDING_DP));
        // Swallow the touches, so the feed underneath can't be scrolled
        panel.setClickable(true);
        panel.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, android.view.MotionEvent event) {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_OUTSIDE) {
                    actions.onOutsideTouch();
                }
                // Everything else (scrolls, swipes) is swallowed: the feed underneath doesn't move
                return true;
            }
        });
        return panel;
    }

    /** The rounded button on the cover: opens the Following feed on home, or search on Explore. */
    private Button coverButton(String text, int fillColor, int textColor, final boolean isHomeFeed) {
        Button button = new Button(service, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, BUTTON_TEXT_SP);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(textColor);

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fillColor);
        shape.setCornerRadius(dp(BUTTON_CORNER_DP));
        button.setBackground(shape);

        button.setPadding(dp(SIDE_PADDING_DP), 0, dp(SIDE_PADDING_DP), 0);
        button.setMinHeight(dp(BUTTON_HEIGHT_DP));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (isHomeFeed) {
                    actions.openFollowingFeed();
                } else {
                    actions.openSearch();
                }
            }
        });
        return button;
    }

    /** As wide as its text, with a gap above. */
    private LinearLayout.LayoutParams buttonLayout() {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        layout.topMargin = dp(BUTTON_TOP_MARGIN_DP);
        return layout;
    }

    /** A centred line of text. */
    private TextView label(String text, int textSizeSp, int color, boolean bold) {
        TextView label = new TextView(service);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER);
        label.setLineSpacing(0, LINE_SPACING);

        if (bold) {
            label.setTypeface(Typeface.DEFAULT_BOLD);
        }
        boolean smallBold = bold && textSizeSp <= BRAND_TEXT_SP;

        if (smallBold) {
            label.setLetterSpacing(SMALL_CAPS_LETTER_SPACING);
        }
        return label;
    }

    private int dp(int value) {
        return Overlays.dp(service, value);
    }
}
