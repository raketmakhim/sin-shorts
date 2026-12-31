package io.github.sinshorts.ui.main;

import android.app.Activity;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.PauseActivity;
import io.github.sinshorts.ui.Widgets;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Section headings and the on/off switches of the main screen. */
public final class SettingRows {

    public static final int HEADING_TEXT_SP = 16;
    public static final int NOTE_TEXT_SP = 14;
    public static final int SMALL_TEXT_SP = 13;

    private static final float SECTION_LETTER_SPACING = 0.08f;

    private static final int SECTION_PADDING_BOTTOM_DP = 8;
    private static final int SECTION_PADDING_LEFT_DP = 4;
    private static final int SECTION_PADDING_TOP_DP = 14;
    private static final int SECTION_TEXT_SP = 12;
    private static final int SWITCH_PADDING_BOTTOM_DP = 2;
    private static final int SWITCH_PADDING_TOP_DP = 6;
    private static final int SWITCH_WIDTH_DP = 56;      // room left beside the text for the switch

    private final Activity activity;
    private final Widgets ui;
    private final SharedPreferences prefs;
    private final Map<String, Switch> switches = new HashMap<String, Switch>();
    private boolean syncingSwitches;

    public SettingRows(Activity activity, Widgets ui, SharedPreferences prefs) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
    }

    public void section(LinearLayout parent, String title) {
        TextView heading = ui.text(title.toUpperCase(Locale.getDefault()), SECTION_TEXT_SP, ui.accent, true);
        heading.setLetterSpacing(SECTION_LETTER_SPACING);
        heading.setPadding(ui.dp(SECTION_PADDING_LEFT_DP), ui.dp(SECTION_PADDING_TOP_DP), 0, ui.dp(SECTION_PADDING_BOTTOM_DP));
        parent.addView(heading);
    }

    public void toggle(LinearLayout parent, String title, String subtitle, String key, boolean defaultOn) {
        Switch toggle = new Switch(activity);

        toggle.setText(title);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, HEADING_TEXT_SP);
        toggle.setTextColor(ui.fg);
        toggle.setPadding(0, ui.dp(SWITCH_PADDING_TOP_DP), 0, ui.dp(SWITCH_PADDING_BOTTOM_DP));
        toggle.setChecked(prefs.getBoolean(key, defaultOn));

        // After setChecked, so that setting up the switch does not count as a change
        toggle.setOnCheckedChangeListener(onToggle(key, title));
        if (looseValue(key) != null) {
            switches.put(key, toggle);
        }

        parent.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null) {
            addDescription(parent, subtitle);
        }
    }

    /** The small text under a switch. */
    private void addDescription(LinearLayout parent, String subtitle) {
        TextView description = ui.text(subtitle, SMALL_TEXT_SP, ui.fgMuted, false);
        description.setPadding(0, 0, ui.dp(SWITCH_WIDTH_DP), 0);
        parent.addView(description);
    }

    private CompoundButton.OnCheckedChangeListener onToggle(final String key, final String label) {
        final Boolean loosening = looseValue(key);
        return new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                if (syncingSwitches) return;
                if (loosening != null && checked == loosening) {
                    askBeforeLoosening(button, key, checked, label);
                    return;
                }
                prefs.edit().putBoolean(key, checked).apply();
            }
        };
    }

    /** Settings that loosen the blocking: changing them takes the 30 s wait. */
    private static Boolean looseValue(String key) {
        if (key.startsWith("cat_")) return false;          // turning a category off
        if (Rules.KEY_SHARED.equals(key)) return true;     // allowing shared videos
        return null;
    }

    /** Loosening the blocking: undo the switch and go through the 30 s wait. */
    private void askBeforeLoosening(CompoundButton button, String key, boolean value, String label) {
        syncingSwitches = true;
        button.setChecked(!value);
        syncingSwitches = false;
        activity.startActivity(PauseActivity.setting(activity, key, value, label));
    }

    /** Puts the loosening switches back in line with the saved settings. */
    public void sync() {
        syncingSwitches = true;
        for (Map.Entry<String, Switch> entry : switches.entrySet()) {
            String key = entry.getKey();
            Switch toggle = entry.getValue();
            toggle.setChecked(prefs.getBoolean(key, isOnByDefault(key)));
        }
        syncingSwitches = false;
    }

    /** Whether this setting has a switch that {@link #sync} looks after. */
    public boolean has(String key) {
        return switches.containsKey(key);
    }

    /** A category says its own default. The other switch here, shared videos, starts on. */
    private static boolean isOnByDefault(String key) {
        for (Rules.Category category : Rules.CATEGORIES) {
            if (category.key.equals(key)) {
                return category.defaultOn;
            }
        }
        return Rules.KEY_SHARED.equals(key);
    }
}
