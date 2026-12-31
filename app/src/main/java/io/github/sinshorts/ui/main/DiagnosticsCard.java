package io.github.sinshorts.ui.main;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.sinshorts.R;
import io.github.sinshorts.core.DiagnosticLog;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.Widgets;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The card that lists the screen ids captured in diagnostic mode. */
public final class DiagnosticsCard {

    private static final int DIAGNOSTIC_ENTRIES_SHOWN = 5;
    private static final int DIAGNOSTICS_TEXT_SP = 12;
    private static final int TEXT_ABOVE_GAP_DP = 8;

    private static final Map<String, String> FRIENDLY_APP_NAMES = new HashMap<String, String>();

    static {
        FRIENDLY_APP_NAMES.put("com.google.android.youtube", "YouTube");
        FRIENDLY_APP_NAMES.put("com.instagram.android", "Instagram");
        FRIENDLY_APP_NAMES.put("com.facebook.katana", "Facebook");
        FRIENDLY_APP_NAMES.put("com.snapchat.android", "Snapchat");
        FRIENDLY_APP_NAMES.put("com.android.chrome", "Chrome");
        FRIENDLY_APP_NAMES.put("org.mozilla.firefox", "Firefox");
        FRIENDLY_APP_NAMES.put("com.zhiliaoapp.musically", "TikTok");
    }

    private final Activity activity;
    private final Widgets ui;
    private final SharedPreferences prefs;
    private final SettingRows rows;
    private TextView diagnosticsOutput;

    public DiagnosticsCard(Activity activity, Widgets ui, SharedPreferences prefs, SettingRows rows) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.rows = rows;
    }

    public void addTo(LinearLayout page) {
        rows.section(page, activity.getString(R.string.main_diagnostic_mode));
        LinearLayout diagnosticsCard = ui.card(page);
        TextView explanation = ui.text(activity.getString(R.string.main_turn_it_on_open), SettingRows.NOTE_TEXT_SP, ui.fgMuted, false);
        diagnosticsCard.addView(explanation);
        rows.toggle(diagnosticsCard, activity.getString(R.string.main_capture_screen_ids), null, Rules.KEY_DIAG, false);
        addDiagnosticsButtons(diagnosticsCard);
        diagnosticsOutput = createDiagnosticsOutput();
        diagnosticsCard.addView(diagnosticsOutput);
    }

    /** Refresh, Copy and Clear, side by side. */
    private void addDiagnosticsButtons(LinearLayout card) {
        Button refresh = ui.button(activity.getString(R.string.main_refresh));
        Button copy = ui.button(activity.getString(R.string.main_copy));
        Button clear = ui.button(activity.getString(R.string.main_clear));

        refresh.setOnClickListener(showCaptures());
        copy.setOnClickListener(copyCaptures());
        clear.setOnClickListener(clearCaptures());

        LinearLayout buttonRow = new LinearLayout(activity);
        buttonRow.addView(refresh, ui.weight());
        buttonRow.addView(copy, ui.weight());
        buttonRow.addView(clear, ui.weight());

        card.addView(buttonRow);
    }

    private View.OnClickListener showCaptures() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                refresh();
            }
        };
    }

    private View.OnClickListener copyCaptures() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Sin Shorts diagnostics", diagnosticsOutput.getText()));
                Toast.makeText(activity, activity.getString(R.string.main_copied), Toast.LENGTH_SHORT).show();
            }
        };
    }

    private View.OnClickListener clearCaptures() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DiagnosticLog.clear(activity);
                refresh();
            }
        };
    }

    /** Where the captured screens are listed. The text can be selected. */
    private TextView createDiagnosticsOutput() {
        TextView output = ui.text("", DIAGNOSTICS_TEXT_SP, ui.fg, false);

        output.setTypeface(Typeface.MONOSPACE);
        output.setTextIsSelectable(true);
        output.setPadding(0, ui.dp(TEXT_ABOVE_GAP_DP), 0, 0);
        return output;
    }

    public void refresh() {
        List<DiagnosticLog.Entry> captures = DiagnosticLog.recent(activity, DIAGNOSTIC_ENTRIES_SHOWN);
        if (captures.isEmpty()) {
            diagnosticsOutput.setText(noCapturesMessage());
        } else {
            diagnosticsOutput.setText(report(captures));
        }
    }

    /** What to show when nothing has been captured, depending on whether capturing is on. */
    private String noCapturesMessage() {
        if (prefs.getBoolean(Rules.KEY_DIAG, false)) {
            return activity.getString(R.string.main_no_captures_yet_open);
        }
        return activity.getString(R.string.main_no_captures);
    }

    /** Each capture under a heading with the app's name. */
    private String report(List<DiagnosticLog.Entry> captures) {
        StringBuilder report = new StringBuilder();
        for (DiagnosticLog.Entry capture : captures) {
            String name = captureName(capture.appPackage);
            report.append("━━ ").append(name).append('\n').append(capture.text).append('\n');
        }
        return report.toString().trim();
    }

    private String captureName(String appPackage) {
        if (DiagnosticLog.FOLLOWING_DEBUG.equals(appPackage)) {
            return activity.getString(R.string.main_sin_shorts_open_following);
        }
        if (FRIENDLY_APP_NAMES.containsKey(appPackage)) {
            return FRIENDLY_APP_NAMES.get(appPackage) + " (" + appPackage + ")";
        }
        return appPackage;
    }
}
