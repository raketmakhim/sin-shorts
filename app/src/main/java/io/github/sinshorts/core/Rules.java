package io.github.sinshorts.core;

import io.github.sinshorts.R;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reglas de bloqueo.
 *
 * Formato de cada línea:   paquete[,paquete2] | tipo:valor
 *
 *   id:NOMBRE       hay en pantalla una vista visible con ese ID (p. ej. reel_recycler)
 *   idsel:NOMBRE    hay una vista con ese ID y está seleccionada (p. ej. una pestaña activa)
 *   text:TEXTO      hay una vista visible cuyo texto o descripción contiene TEXTO
 *   textsel:TEXTO   igual que text, pero la vista (o su contenedor) está seleccionada
 *   url:TEXTO       la barra de direcciones del navegador contiene TEXTO
 *   app             bloquea la app entera (te manda a la pantalla de inicio)
 *
 * Las líneas que empiezan por # son comentarios.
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
    /** Categorías especiales: no son reglas de «salir», sino cortinas sobre una zona de Instagram. */
    public static final String KEY_IG_FOLLOWING = "cat_ig_following";
    public static final String KEY_IG_EXPLORE = "cat_ig_explore";
    /** Allow a single short video that someone sent you (from a chat or another app). */
    public static final String KEY_SHARED = "allow_shared";
    public static final String INSTAGRAM = "com.instagram.android";

    public static final int ID = 0, ID_SELECTED = 1, TEXT = 2, TEXT_SELECTED = 3, URL = 4, APP = 5;

    /** A category the user can switch on or off. Texts in English and Spanish. */
    public static final class Category {
        public final String key;
        public final boolean defaultOn;
        public final String[] rules;
        private final int title, subtitle;

        Category(String key, int title, int subtitle, boolean defaultOn, String... rules) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.defaultOn = defaultOn;
            this.rules = rules;
        }

        public String title(Context c) {
            return c.getString(title);
        }

        public String subtitle(Context c) {
            return c.getString(subtitle);
        }
    }

    private static final String YT = "com.google.android.youtube";
    private static final String IG = "com.instagram.android";
    private static final String BROWSERS =
            "com.android.chrome,com.chrome.beta,org.mozilla.firefox,com.brave.browser,com.microsoft.emmx,com.duckduckgo.mobile.android";

    public static final Category[] CATEGORIES = {
            new Category("cat_youtube", R.string.rules_youtube_title, R.string.rules_youtube_body,
                    true,
                    YT + " | id:reel_recycler",
                    YT + " | id:reel_watch_player",
                    YT + " | id:reel_progress_bar",
                    YT + " | id:reel_watch_fragment_root",
                    YT + " | id:shorts_player"),
            new Category("cat_instagram", R.string.rules_instagram_title, R.string.rules_instagram_body,
                    true,
                    IG + " | idsel:clips_tab",
                    IG + " | id:clips_viewer_view_pager",
                    IG + " | id:clips_viewer"),
            new Category(Rules.KEY_IG_FOLLOWING, R.string.rules_ig_following_title, R.string.rules_ig_following_body,
                    false),
            new Category(Rules.KEY_IG_EXPLORE, R.string.rules_ig_explore_title, R.string.rules_ig_explore_body,
                    false),
            new Category("cat_facebook", R.string.rules_facebook_title, R.string.rules_facebook_body,
                    true,
                    "com.facebook.katana | textsel:reels"),
            new Category("cat_snapchat", R.string.rules_snapchat_title, R.string.rules_snapchat_body,
                    true,
                    "com.snapchat.android | textsel:spotlight",
                    "com.snapchat.android | idsel:spotlight"),
            new Category("cat_browser", R.string.rules_browser_title, R.string.rules_browser_body,
                    true,
                    BROWSERS + " | url:youtube.com/shorts",
                    BROWSERS + " | url:instagram.com/reels",
                    BROWSERS + " | url:instagram.com/reel/",
                    BROWSERS + " | url:facebook.com/reel",
                    BROWSERS + " | url:tiktok.com"),
            new Category("cat_tiktok", R.string.rules_tiktok_title, R.string.rules_tiktok_body,
                    false,
                    "com.zhiliaoapp.musically | app",
                    "com.ss.android.ugc.trill | app",
                    "com.zhiliaoapp.musically.go | app"),
    };

    /** Comment block shown in an empty custom-rules box. Lines starting with # are ignored. */
    public static String customHelp(Context c) {
        return c.getString(R.string.rules_custom_help);
    }

    /** Una regla ya interpretada. */
    public static final class Rule {
        public final Set<String> packages;
        public final int type;
        public final String value;      // en minúsculas para text/url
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

    /** Lee las preferencias y devuelve todas las reglas activas. */
    public static List<Rule> load(SharedPreferences p) {
        List<Rule> out = new ArrayList<Rule>();
        for (Category c : CATEGORIES) {
            if (p.getBoolean(c.key, c.defaultOn)) {
                for (String line : c.rules) {
                    Rule r = parse(line);
                    if (r != null) out.add(r);
                }
            }
        }
        String custom = p.getString(KEY_CUSTOM, "");
        for (String line : custom.split("\n")) {
            Rule r = parse(line);
            if (r != null) out.add(r);
        }
        return out;
    }

    /** Devuelve null si la línea está vacía, es un comentario o no es válida. */
    public static Rule parse(String raw) {
        if (raw == null) return null;
        String line = raw.trim();
        if (line.length() == 0 || line.startsWith("#")) return null;
        int bar = line.indexOf('|');
        if (bar <= 0) return null;

        Set<String> pkgs = new HashSet<String>();
        for (String s : line.substring(0, bar).split(",")) {
            String t = s.trim();
            if (t.length() > 0) pkgs.add(t);
        }
        if (pkgs.isEmpty()) return null;

        String spec = line.substring(bar + 1).trim();
        if (spec.equalsIgnoreCase("app")) return new Rule(pkgs, APP, "", line);

        int colon = spec.indexOf(':');
        if (colon <= 0) return null;
        String kind = spec.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String value = spec.substring(colon + 1).trim();
        if (value.length() == 0) return null;

        int type;
        if (kind.equals("id")) type = ID;
        else if (kind.equals("idsel")) type = ID_SELECTED;
        else if (kind.equals("text")) type = TEXT;
        else if (kind.equals("textsel")) type = TEXT_SELECTED;
        else if (kind.equals("url")) type = URL;
        else return null;

        if (type == TEXT || type == TEXT_SELECTED || type == URL) {
            value = value.toLowerCase(Locale.ROOT);
        }
        return new Rule(pkgs, type, value, line);
    }

    /** Cuenta las líneas del texto personalizado que no se pudieron entender. */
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
