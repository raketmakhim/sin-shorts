package io.github.sinshorts.core;

import io.github.sinshorts.R;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Blocking rules.
 *
 * Format of each line:   package[,package2] | type:value
 *
 *   id:NAME         a visible view with that ID is on screen (e.g. reel_recycler)
 *   idsel:NAME      a view with that ID is there and is selected (e.g. an active tab)
 *   text:TEXT       a visible view's text or description contains TEXT
 *   textsel:TEXT    same as text, but the view (or its container) is selected
 *   url:TEXT        the browser's address bar contains TEXT
 *   app             blocks the whole app (sends you to the home screen)
 *
 * Lines starting with # are comments.
 */
public final class Rules {

    public static final String PREFS = "sinshorts";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_TOAST = "toast";
    public static final String KEY_DIAG = "diag";
    public static final String KEY_CUSTOM = "custom_rules";
    public static final String KEY_COUNT = "count";
    public static final String KEY_COUNT_DAY = "count_day";
    public static final String KEY_TOTAL = "total";
    /** How the day of the daily block count is saved. */
    public static final String COUNT_DAY_FORMAT = "yyyy-MM-dd";
    /** Special categories: not "leave" rules, but covers over one area of Instagram. */
    public static final String KEY_IG_FOLLOWING = "cat_ig_following";
    public static final String KEY_IG_EXPLORE = "cat_ig_explore";
    /** Allow a single short video that someone sent you (from a chat or another app). */
    public static final String KEY_SHARED = "allow_shared";
    public static final String INSTAGRAM = "com.instagram.android";

    public static final int ID = 0, ID_SELECTED = 1, TEXT = 2, TEXT_SELECTED = 3, URL = 4, APP = 5;

    private static final int NO_RULES = 0;

    /** A rule line: "packages | app" or "packages | type:value". */
    private static final Pattern RULE_LINE =
            Pattern.compile("([^|]+)\\|\\s*(?:app|([a-z]+)\\s*:\\s*(.+))", Pattern.CASE_INSENSITIVE);

    /** A category the user can switch on or off. Texts in English and Spanish. */
    public static final class Category {
        public final String key;
        public final boolean defaultOn;
        private final int rulesList, subtitle, title;

        Category(String key, int title, int subtitle, boolean defaultOn, int rulesList) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.defaultOn = defaultOn;
            this.rulesList = rulesList;
        }

        /** The built-in rule lines, from res/values/rules.xml. */
        public String[] rules(Context context) {
            if (rulesList == NO_RULES) {
                return new String[0];
            }
            return context.getResources().getStringArray(rulesList);
        }

        public String title(Context c) {
            return c.getString(title);
        }

        public String subtitle(Context c) {
            return c.getString(subtitle);
        }
    }

    public static final Category[] CATEGORIES = {
            new Category("cat_youtube", R.string.rules_youtube_title, R.string.rules_youtube_body,
                    true, R.array.rules_youtube),
            new Category("cat_instagram", R.string.rules_instagram_title, R.string.rules_instagram_body,
                    true, R.array.rules_instagram),
            new Category(Rules.KEY_IG_FOLLOWING, R.string.rules_ig_following_title, R.string.rules_ig_following_body,
                    false, NO_RULES),
            new Category(Rules.KEY_IG_EXPLORE, R.string.rules_ig_explore_title, R.string.rules_ig_explore_body,
                    false, NO_RULES),
            new Category("cat_facebook", R.string.rules_facebook_title, R.string.rules_facebook_body,
                    true, R.array.rules_facebook),
            new Category("cat_snapchat", R.string.rules_snapchat_title, R.string.rules_snapchat_body,
                    true, R.array.rules_snapchat),
            new Category("cat_browser", R.string.rules_browser_title, R.string.rules_browser_body,
                    true, R.array.rules_browser),
            new Category("cat_tiktok", R.string.rules_tiktok_title, R.string.rules_tiktok_body,
                    false, R.array.rules_tiktok),
    };

    /** Comment block shown in an empty custom-rules box. Lines starting with # are ignored. */
    public static String customHelp(Context c) {
        return c.getString(R.string.rules_custom_help);
    }

    /** A parsed rule. */
    public static final class Rule {
        public final Set<String> packages;
        public final int type;
        public final String value;      // lower case for text/url
        public final String source;

        Rule(Set<String> packages, int type, String value, String source) {
            this.packages = packages;
            this.type = type;
            this.value = value;
            this.source = source;
        }
    }

    private Rules() {
    }

    /** Reads the settings and returns all the active rules. */
    public static List<Rule> load(Context context, SharedPreferences prefs) {
        List<Rule> activeRules = new ArrayList<Rule>();
        for (Category category : CATEGORIES) {
            boolean switchedOn = prefs.getBoolean(category.key, category.defaultOn);

            if (switchedOn) {
                addRules(activeRules, category.rules(context));
            }
        }
        String custom = prefs.getString(KEY_CUSTOM, "");
        addRules(activeRules, custom.split("\n"));
        return activeRules;
    }

    /** Adds the lines that are valid rules; empty lines and comments are left out. */
    private static void addRules(List<Rule> rules, String[] lines) {
        for (String line : lines) {
            Rule rule = parse(line);

            if (rule != null) {
                rules.add(rule);
            }
        }
    }

    /** Returns null if the line is empty, a comment or not valid. */
    public static Rule parse(String rawLine) {
        String line = rawLine.trim();
        Matcher parts = RULE_LINE.matcher(line);
        boolean notARule = line.startsWith("#") || !parts.matches();

        if (notARule) {
            return null;
        }
        Set<String> packages = parsePackages(parts.group(1));

        if (packages.isEmpty()) {
            return null;
        }
        String typeName = parts.group(2);
        boolean wholeApp = typeName == null;

        if (wholeApp) {
            return new Rule(packages, APP, "", line);
        }
        return buildRule(packages, typeName.toLowerCase(Locale.ROOT), parts.group(3), line);
    }

    /** The package names in a comma-separated list. */
    private static Set<String> parsePackages(String list) {
        Set<String> packages = new HashSet<String>();

        for (String listedName : list.split(",")) {
            String packageName = listedName.trim();

            if (packageName.length() > 0) {
                packages.add(packageName);
            }
        }
        return packages;
    }

    /** The rule for a type name, or null if there's no such type. Text and URLs are matched in lower case. */
    private static Rule buildRule(Set<String> packages, String typeName, String value, String source) {
        String lowerCaseValue = value.toLowerCase(Locale.ROOT);

        switch (typeName) {
            case "id":
                return new Rule(packages, ID, value, source);
            case "idsel":
                return new Rule(packages, ID_SELECTED, value, source);
            case "text":
                return new Rule(packages, TEXT, lowerCaseValue, source);
            case "textsel":
                return new Rule(packages, TEXT_SELECTED, lowerCaseValue, source);
            case "url":
                return new Rule(packages, URL, lowerCaseValue, source);
            default:
                return null;
        }
    }

    /** Counts the lines of the custom text that could not be understood. */
    public static int countInvalid(String text) {
        int bad = 0;
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.length() == 0 || t.startsWith("#")) continue;
            if (parse(t) == null) bad++;
        }
        return bad;
    }
}
