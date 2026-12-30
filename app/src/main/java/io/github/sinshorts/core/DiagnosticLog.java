package io.github.sinshorts.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Diagnostic mode captures, saved per app. */
public final class DiagnosticLog {

    public static final String PREFS = "sinshorts_diag";
    public static final String TIME_SUFFIX = "#time";
    /** The last failed attempt of the "Open Following" button. */
    public static final String FOLLOWING_DEBUG = "Sin Shorts · fallo al abrir Siguiendo";

    /** Recent reasons why the Instagram home feed was left uncovered. */
    public static final String COVER_DEBUG = "Sin Shorts · home not covered";

    public static final class Entry {
        public final String appPackage, text;
        public final long time;

        Entry(String appPackage, String text, long time) {
            this.appPackage = appPackage;
            this.text = text;
            this.time = time;
        }
    }

    private DiagnosticLog() {
    }

    /** The most recent captures first. */
    public static List<Entry> recent(Context context, int max) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<Entry> list = new ArrayList<Entry>();
        for (Map.Entry<String, ?> saved : prefs.getAll().entrySet()) {
            Object value = saved.getValue();
            boolean isCapture = value instanceof String;  // the time items are numbers

            if (isCapture) {
                long time = prefs.getLong(saved.getKey() + TIME_SUFFIX, 0);
                list.add(new Entry(saved.getKey(), (String) value, time));
            }
        }
        Collections.sort(list, new Comparator<Entry>() {
            @Override
            public int compare(Entry first, Entry second) {
                return Long.compare(second.time, first.time);
            }
        });
        
        if (list.size() > max) {
            return list.subList(0, max);
        }
        return list;
    }

    public static void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
