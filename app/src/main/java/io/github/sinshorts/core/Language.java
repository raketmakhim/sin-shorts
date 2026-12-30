package io.github.sinshorts.core;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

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

    /** A context whose getString() answers in the chosen language, whatever the phone's is. */
    public static Context localize(Context c) {
        init(c);
        Configuration config = new Configuration(c.getResources().getConfiguration());
        config.setLocale(new Locale(current.code));
        return c.createConfigurationContext(config);
    }

    /** For code outside the screens (service, overlays). */
    public static String text(Context c, int id) {
        return localize(c).getString(id);
    }
}
