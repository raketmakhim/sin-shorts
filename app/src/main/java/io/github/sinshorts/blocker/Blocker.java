package io.github.sinshorts.blocker;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import io.github.sinshorts.R;
import io.github.sinshorts.core.BlockPolicy;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.overlay.PopupMessage;

/** Presses Back or Home on a short video, and counts the blocks. */
public final class Blocker {

    private static final long BLOCKED_POPUP_TIME = 1800;

    private final AccessibilityService service;
    private final PopupMessage popup;
    private final SharedPreferences prefs;
    private final BlockPolicy policy = new BlockPolicy();

    public Blocker(AccessibilityService service, PopupMessage popup, SharedPreferences prefs) {
        this.service = service;
        this.popup = popup;
        this.prefs = prefs;
    }

    public void block(Rules.Rule rule, boolean showMessage) {
        BlockPolicy.Action action = policy.next(rule.type == Rules.APP, SystemClock.uptimeMillis());
        if (action == BlockPolicy.Action.WAIT) {
            return;
        }

        boolean goHome = action == BlockPolicy.Action.HOME;

        if (goHome) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        }
        countBlock();

        if (showMessage) {
            boolean wholeAppBlocked = goHome && rule.type == Rules.APP;
            String message;

            if (wholeAppBlocked) {
                message = Language.text(service, R.string.block_sin_shorts_app_blocked);
            } else {
                message = Language.text(service, R.string.block_sin_shorts_short_video);
            }
            popup.show(message, BLOCKED_POPUP_TIME);
        }
    }

    /** A swipe past a shared video counts as a block too. */
    public void recordSwipe() {
        policy.acted(SystemClock.uptimeMillis());
        countBlock();
    }

    private void countBlock() {
        String today = new SimpleDateFormat(Rules.COUNT_DAY_FORMAT, Locale.ROOT).format(new Date());
        String lastCountedDay = prefs.getString(Rules.KEY_COUNT_DAY, "");
        boolean alreadyCountedToday = today.equals(lastCountedDay);
        int count = 0;  // a new day starts from zero

        if (alreadyCountedToday) {
            count = prefs.getInt(Rules.KEY_COUNT, 0);
        }
        prefs.edit()
                .putString(Rules.KEY_COUNT_DAY, today)
                .putInt(Rules.KEY_COUNT, count + 1)
                .putInt(Rules.KEY_TOTAL, prefs.getInt(Rules.KEY_TOTAL, 0) + 1)
                .apply();
    }
}
