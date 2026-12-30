package io.github.sinshorts.core;

import android.content.Context;

/**
 * Language of the app's own texts. English by default; Spanish can be chosen
 * inside the app (setup wizard and Options), independently of the phone language.
 */
public enum Language {

    ENGLISH("en"), SPANISH("es");

    private static final String PREF_LANGUAGE = "lang";
    private static volatile Language current = ENGLISH;

    private final String code; // what gets saved in the settings

    Language(String code) {
        this.code = code;
    }

    /** Reads the saved choice. Call it before building any screen. */
    public static void init(Context c) {
        String saved = c.getSharedPreferences(Rules.PREFS, Context.MODE_PRIVATE).getString(PREF_LANGUAGE, ENGLISH.code);
        current = SPANISH.code.equals(saved) ? SPANISH : ENGLISH;
    }

    public static void set(Context c, Language language) {
        current = language;
        c.getSharedPreferences(Rules.PREFS, Context.MODE_PRIVATE).edit().putString(PREF_LANGUAGE, language.code).apply();
    }

    public static Language current() {
        return current;
    }

    /** English text, or the Spanish one if Spanish is selected. */
    public static String t(String english, String spanish) {
        return current == SPANISH ? spanish : english;
    }
}
