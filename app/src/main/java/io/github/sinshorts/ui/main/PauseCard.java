package io.github.sinshorts.ui.main;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.PauseActivity;
import io.github.sinshorts.ui.Widgets;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The card for taking a break, with the count of blocked videos. */
public final class PauseCard {

    private static final double MS_PER_MINUTE = 60_000.0;

    private static final int CHIP_CORNER_RADIUS_DP = 18;
    private static final int CHIP_HIGHLIGHT_DARK = 0x22FF6B6E;
    private static final int CHIP_HIGHLIGHT_LIGHT = 0x14E5383B;
    private static final int COUNT_TOP_DP = 10;
    private static final int PAUSE_BODY_PADDING_DP = 4;
    private static final int PAUSE_BUTTON_TOP_DP = 8;

    private final Activity activity;
    private final Widgets ui;
    private final SharedPreferences prefs;
    private TextView pauseTitle, pauseBody, blockedCountText;
    private LinearLayout durationChips;
    private Button pauseButton;

    public PauseCard(Activity activity, Widgets ui, SharedPreferences prefs) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
    }

    /** Pausing and the blocked count. There is no off switch any more. */
    public void addTo(LinearLayout page) {
        pauseTitle = ui.text("", SettingRows.HEADING_TEXT_SP, ui.fg, true);
        pauseBody = ui.text("", SettingRows.SMALL_TEXT_SP, ui.fgMuted, false);
        pauseButton = ui.primary("");
        blockedCountText = ui.text("", SettingRows.NOTE_TEXT_SP, ui.fgMuted, false);

        pauseBody.setPadding(0, ui.dp(PAUSE_BODY_PADDING_DP), 0, ui.dp(PAUSE_BODY_PADDING_DP));
        blockedCountText.setPadding(0, ui.dp(COUNT_TOP_DP), 0, 0);
        pauseButton.setOnClickListener(pauseOrResume());

        LinearLayout pauseCard = ui.card(page);
        pauseCard.addView(pauseTitle);
        pauseCard.addView(pauseBody);
        addDurationChips(pauseCard);
        pauseCard.addView(pauseButton, ui.fullWidth(PAUSE_BUTTON_TOP_DP));
        pauseCard.addView(blockedCountText);
    }

    /** One button for each length of pause. */
    private void addDurationChips(LinearLayout card) {
        durationChips = new LinearLayout(activity);
        for (int minutes : Pause.OPTIONS) {
            Button chip = ui.button(minutes + " min");
            chip.setTag(minutes);
            chip.setOnClickListener(chooseDuration(minutes));
            durationChips.addView(chip, ui.weight());
        }
        card.addView(durationChips, ui.fullWidth(0));
    }

    private View.OnClickListener chooseDuration(final int minutes) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Pause.setMinutes(activity, minutes);
                refresh();
            }
        };
    }

    private View.OnClickListener pauseOrResume() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (Pause.isPaused(activity)) {
                    Pause.resume(activity); // turning blocking back on: always instant
                    refresh();
                } else {
                    activity.startActivity(PauseActivity.pause(activity));
                }
            }
        };
    }

    public void refresh() {
        long remainingMs = Pause.remainingMs(activity);
        if (remainingMs > 0) {
            showPaused(remainingMs);
        } else {
            showBreakOptions();
        }
    }

    /** While paused: when blocking comes back, and a button to resume now. */
    private void showPaused(long remainingMs) {
        int minutesLeft = (int) Math.ceil(remainingMs / MS_PER_MINUTE);
        String resumeTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(Pause.until(activity)));

        pauseTitle.setText(activity.getString(R.string.main_paused_back_at, resumeTime));
        pauseBody.setText(activity.getResources().getQuantityString(R.plurals.main_minutes_left, minutesLeft, minutesLeft));
        durationChips.setVisibility(View.GONE);
        pauseButton.setText(activity.getString(R.string.main_resume_blocking_now));
    }

    /** While blocking: the pause lengths to choose from, and a button to pause. */
    private void showBreakOptions() {
        int selectedMinutes = Pause.minutes(activity);

        pauseTitle.setText(activity.getString(R.string.main_need_a_break));
        pauseBody.setText(activity.getString(R.string.main_blocking_cant_be_turned));
        durationChips.setVisibility(View.VISIBLE);
        for (int i = 0; i < durationChips.getChildCount(); i++) {
            Button chip = (Button) durationChips.getChildAt(i);
            boolean selected = ((Integer) chip.getTag()) == selectedMinutes;
            highlightChip(chip, selected);
        }
        pauseButton.setText(activity.getString(R.string.pause_for_minutes, selectedMinutes));
    }

    private void highlightChip(Button chip, boolean selected) {
        if (selected) {
            int highlight = CHIP_HIGHLIGHT_LIGHT;
            if (ui.dark) {
                highlight = CHIP_HIGHLIGHT_DARK;
            }
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setTextColor(ui.accent);
            chip.setBackground(ui.rounded(highlight, CHIP_CORNER_RADIUS_DP));
        } else {
            chip.setTypeface(Typeface.DEFAULT);
            chip.setTextColor(ui.fgMuted);
            chip.setBackground(null);
        }
    }

    public void refreshCount() {
        int total = prefs.getInt(Rules.KEY_TOTAL, 0);
        blockedCountText.setText(activity.getString(R.string.main_blocked_counts, blockedToday(), total));
    }

    /** The saved daily count, or 0 if it is left over from an earlier day. */
    private int blockedToday() {
        String today = new SimpleDateFormat(Rules.COUNT_DAY_FORMAT, Locale.ROOT).format(new Date());
        String countedDay = prefs.getString(Rules.KEY_COUNT_DAY, "");
        if (!today.equals(countedDay)) {
            return 0;
        }
        return prefs.getInt(Rules.KEY_COUNT, 0);
    }
}
