package io.github.sinshorts.blocker;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;

/** Your settings as read at one moment, with the rules and apps that follow from them. */
public final class Settings {

    public boolean allowSharedVideos;
    public boolean blockingEnabled;
    public boolean captureScreenIds;
    public boolean coverExplore;
    public boolean coverHomeFeed;
    public boolean hideReelsTab;
    public boolean showBlockMessage;
    public long pausedUntil;  // temporary pause (wall-clock time, ms)
    public List<Rules.Rule> rules = new ArrayList<Rules.Rule>();
    public Set<String> watched = new HashSet<String>();

    public static Settings load(Context context, SharedPreferences prefs) {
        Settings settings = new Settings();
        settings.allowSharedVideos = prefs.getBoolean(Rules.KEY_SHARED, true);
        settings.blockingEnabled = prefs.getBoolean(Rules.KEY_ENABLED, true);
        settings.captureScreenIds = prefs.getBoolean(Rules.KEY_DIAG, false);
        settings.coverExplore = prefs.getBoolean(Rules.KEY_IG_EXPLORE, false);
        settings.coverHomeFeed = prefs.getBoolean(Rules.KEY_IG_FOLLOWING, false);
        settings.hideReelsTab = prefs.getBoolean("cat_instagram", true);
        settings.showBlockMessage = prefs.getBoolean(Rules.KEY_TOAST, true);
        settings.pausedUntil = prefs.getLong(Pause.KEY_UNTIL, 0);

        // Build the rules and the list of apps to watch
        settings.rules = Rules.load(context, prefs);
        for (Rules.Rule rule : settings.rules) settings.watched.addAll(rule.packages);

        // The covers have no rules of their own, so Instagram must be added for them
        boolean instagramNeedsCover = settings.coverHomeFeed || settings.coverExplore;

        if (instagramNeedsCover) {
            settings.watched.add(Rules.INSTAGRAM);
        }
        return settings;
    }

    /** Blocking is running: switched on and not paused. */
    public boolean active() {
        return blockingEnabled && System.currentTimeMillis() >= pausedUntil;
    }
}
