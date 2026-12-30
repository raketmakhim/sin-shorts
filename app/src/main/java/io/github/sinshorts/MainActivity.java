package io.github.sinshorts;

import io.github.sinshorts.core.DiagnosticLog;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.OnboardingActivity;
import io.github.sinshorts.ui.PauseActivity;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pantalla principal, construida en código para no depender de librerías externas. */
public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {

    private SharedPreferences prefs;
    private Widgets ui;

    private TextView statusTitle, statusBody, countText, diagOutput, customFeedback;
    private View statusDot;
    private Button fixButton;
    private EditText customRules;
    private TextView pauseTitle, pauseBody;
    private LinearLayout chips;
    private Button pauseButton;
    private final java.util.Map<String, Switch> switches = new java.util.HashMap<String, Switch>();
    private boolean syncing;
    private final android.os.Handler ticker = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refreshPause();
            refreshStatus();
            ticker.postDelayed(this, 15_000);
        }
    };
    private Language createdIn;

    private static final Map<String, String> FRIENDLY = new HashMap<String, String>();

    static {
        FRIENDLY.put("com.google.android.youtube", "YouTube");
        FRIENDLY.put("com.instagram.android", "Instagram");
        FRIENDLY.put("com.facebook.katana", "Facebook");
        FRIENDLY.put("com.snapchat.android", "Snapchat");
        FRIENDLY.put("com.android.chrome", "Chrome");
        FRIENDLY.put("org.mozilla.firefox", "Firefox");
        FRIENDLY.put("com.zhiliaoapp.musically", "TikTok");
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Language.localize(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        createdIn = Language.current();
        prefs = getSharedPreferences(Rules.PREFS, MODE_PRIVATE);
        Pause.migrate(this);
        ui = new Widgets(this);

        // La primera vez, la guía de configuración va delante
        if (state == null && !prefs.getBoolean(SystemSettings.KEY_ONBOARDING_DONE, false)) {
            startActivity(new Intent(this, OnboardingActivity.class));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        ui.edgeToEdge(scroll, page, ui.dp(18), ui.dp(28), ui.dp(18), ui.dp(32));
        setContentView(scroll);

        // ---- Cabecera
        page.addView(ui.text("Sin Shorts", 30, ui.fg, true));
        TextView sub = ui.text(getString(R.string.main_blocks_shorts_reels_and), 15, ui.fgMuted, false);
        sub.setPadding(0, ui.dp(4), 0, ui.dp(18));
        page.addView(sub);

        // ---- Estado
        LinearLayout status = ui.card(page);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12));
        dotLp.rightMargin = ui.dp(10);
        row.addView(statusDot, dotLp);
        statusTitle = ui.text("", 18, ui.fg, true);
        row.addView(statusTitle);
        status.addView(row);
        statusBody = ui.text("", 14, ui.fgMuted, false);
        statusBody.setPadding(0, ui.dp(6), 0, 0);
        status.addView(statusBody);
        fixButton = ui.primary(getString(R.string.main_set_up_now));
        fixButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, OnboardingActivity.class));
            }
        });
        status.addView(fixButton, ui.fullWidth(12));

        // ---- Pausa (ya no hay interruptor de apagar)
        LinearLayout main = ui.card(page);
        pauseTitle = ui.text("", 16, ui.fg, true);
        main.addView(pauseTitle);
        pauseBody = ui.text("", 13, ui.fgMuted, false);
        pauseBody.setPadding(0, ui.dp(4), 0, ui.dp(4));
        main.addView(pauseBody);
        chips = new LinearLayout(this);
        for (final int m : Pause.OPTIONS) {
            Button chip = ui.button(m + " min");
            chip.setTag(m);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Pause.setMinutes(MainActivity.this, m);
                    refreshPause();
                }
            });
            chips.addView(chip, ui.weight());
        }
        main.addView(chips, ui.fullWidth(0));
        pauseButton = ui.primary("");
        pauseButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Pause.isPaused(MainActivity.this)) {
                    Pause.resume(MainActivity.this); // volver a bloquear: siempre al instante
                    refreshPause();
                    refreshStatus();
                } else {
                    startActivity(PauseActivity.pause(MainActivity.this));
                }
            }
        });
        main.addView(pauseButton, ui.fullWidth(8));
        countText = ui.text("", 14, ui.fgMuted, false);
        countText.setPadding(0, ui.dp(10), 0, 0);
        main.addView(countText);

        // ---- Categorías
        section(page, getString(R.string.main_what_to_block));
        LinearLayout cats = ui.card(page);
        for (int i = 0; i < Rules.CATEGORIES.length; i++) {
            Rules.Category c = Rules.CATEGORIES[i];
            if (i > 0) ui.divider(cats);
            toggle(cats, c.title(this), c.subtitle(this), c.key, c.defaultOn);
        }

        // ---- Opciones
        section(page, getString(R.string.main_options));
        LinearLayout opts = ui.card(page);
        // Idioma de la app
        LinearLayout langRow = new LinearLayout(this);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        langRow.addView(ui.text(getString(R.string.main_language), 16, ui.fg, false), ui.weight());
        langRow.addView(langButton("English", Language.ENGLISH));
        langRow.addView(langButton("Español", Language.SPANISH));
        opts.addView(langRow, ui.fullWidth(0));
        ui.divider(opts);
        toggle(opts, getString(R.string.main_allow_videos_people_send),
                getString(R.string.main_a_reel_short_or),
                Rules.KEY_SHARED, true);
        ui.divider(opts);
        toggle(opts, getString(R.string.main_notify_when_blocking), getString(R.string.main_shows_a_short_message),
                Rules.KEY_TOAST, true);
        ui.divider(opts);
        Button guide = ui.button(getString(R.string.main_repeat_the_setup_guide));
        guide.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        guide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, OnboardingActivity.class));
            }
        });
        opts.addView(guide, ui.fullWidth(0));

        // ---- Reglas personalizadas
        section(page, getString(R.string.main_custom_rules));
        LinearLayout custom = ui.card(page);
        custom.addView(ui.text(getString(R.string.main_if_an_app_changes), 14, ui.fgMuted, false));
        customRules = new EditText(this);
        customRules.setTypeface(Typeface.MONOSPACE);
        customRules.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        customRules.setTextColor(ui.fg);
        customRules.setHintTextColor(ui.fgMuted);
        customRules.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        customRules.setHorizontallyScrolling(false);
        customRules.setMinLines(4);
        customRules.setGravity(Gravity.TOP | Gravity.START);
        customRules.setHint("com.google.android.youtube | id:reel_recycler");
        String saved = prefs.getString(Rules.KEY_CUSTOM, "");
        customRules.setText(saved.length() > 0 ? saved : Rules.customHelp(this));
        custom.addView(customRules, ui.fullWidth(8));
        customFeedback = ui.text("", 13, ui.fgMuted, false);
        custom.addView(customFeedback);
        Button save = ui.button(getString(R.string.main_save_rules));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = customRules.getText().toString();
                prefs.edit().putString(Rules.KEY_CUSTOM, t).apply();
                int bad = Rules.countInvalid(t);
                customFeedback.setTextColor(bad == 0 ? ui.ok : ui.warn);
                customFeedback.setText(bad == 0 ? getString(R.string.main_saved)
                        : getResources().getQuantityString(R.plurals.main_bad_lines, bad, bad));
            }
        });
        custom.addView(save);

        // ---- Diagnóstico
        section(page, getString(R.string.main_diagnostic_mode));
        LinearLayout diag = ui.card(page);
        diag.addView(ui.text(getString(R.string.main_turn_it_on_open), 14, ui.fgMuted, false));
        toggle(diag, getString(R.string.main_capture_screen_ids), null, Rules.KEY_DIAG, false);
        LinearLayout diagButtons = new LinearLayout(this);
        Button refresh = ui.button(getString(R.string.main_refresh));
        Button copy = ui.button(getString(R.string.main_copy));
        Button clear = ui.button(getString(R.string.main_clear));
        diagButtons.addView(refresh, ui.weight());
        diagButtons.addView(copy, ui.weight());
        diagButtons.addView(clear, ui.weight());
        diag.addView(diagButtons);
        diagOutput = ui.text("", 12, ui.fg, false);
        diagOutput.setTypeface(Typeface.MONOSPACE);
        diagOutput.setTextIsSelectable(true);
        diagOutput.setPadding(0, ui.dp(8), 0, 0);
        diag.addView(diagOutput);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshDiagnostics();
            }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Sin Shorts diagnostics", diagOutput.getText()));
                Toast.makeText(MainActivity.this, getString(R.string.main_copied), Toast.LENGTH_SHORT).show();
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DiagnosticLog.clear(MainActivity.this);
                refreshDiagnostics();
            }
        });

        TextView footer = ui.text(getString(R.string.main_no_internet_permission_nothing), 13, ui.fgMuted, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, ui.dp(24), 0, 0);
        page.addView(footer);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si se cambió el idioma en la guía, volver a construir la pantalla
        Language.init(this);
        if (Language.current() != createdIn) {
            recreate();
            return;
        }
        prefs.registerOnSharedPreferenceChangeListener(this);
        syncSwitches();
        refreshStatus();
        refreshCount();
        refreshDiagnostics();
        ticker.removeCallbacks(tick);
        ticker.post(tick);
    }

    @Override
    protected void onPause() {
        ticker.removeCallbacks(tick);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        refreshCount();
        if (Pause.KEY_UNTIL.equals(key)) {
            refreshPause();
            refreshStatus();
        }
        if (key != null && switches.containsKey(key)) syncSwitches();
    }

    private void refreshStatus() {
        boolean on = SystemSettings.serviceEnabled(this);
        boolean active = on && !Pause.isPaused(this);
        statusDot.setBackground(ui.dot(active ? ui.ok : ui.warn));
        if (!on) {
            statusTitle.setText(getString(R.string.main_protection_needs_to_be));
            statusBody.setText(getString(R.string.main_without_the_accessibility_service));
        } else if (!active) {
            statusTitle.setText(getString(R.string.main_paused));
            statusBody.setText(getString(R.string.main_blocking_comes_back_on));
        } else {
            statusTitle.setText(getString(R.string.main_protection_active));
            statusBody.setText(getString(R.string.main_it_works_on_its));
        }
        fixButton.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    private void refreshPause() {
        if (pauseButton == null) return;
        long left = Pause.remainingMs(this);
        if (left > 0) {
            int mins = (int) Math.ceil(left / 60_000.0);
            String at = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(Pause.until(this)));
            pauseTitle.setText(getString(R.string.main_paused_back_at, at));
            pauseBody.setText(getResources().getQuantityString(R.plurals.main_minutes_left, mins, mins));
            chips.setVisibility(View.GONE);
            pauseButton.setText(getString(R.string.main_resume_blocking_now));
        } else {
            int sel = Pause.minutes(this);
            pauseTitle.setText(getString(R.string.main_need_a_break));
            pauseBody.setText(getString(R.string.main_blocking_cant_be_turned));
            chips.setVisibility(View.VISIBLE);
            for (int i = 0; i < chips.getChildCount(); i++) {
                Button b = (Button) chips.getChildAt(i);
                boolean on = ((Integer) b.getTag()) == sel;
                b.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                b.setTextColor(on ? ui.accent : ui.fgMuted);
                b.setBackground(on ? ui.rounded(ui.dark ? 0x22FF6B6E : 0x14E5383B, 18) : null);
            }
            pauseButton.setText(getString(R.string.pause_for_minutes, sel));
        }
    }

    /** Ajustes que «aflojan» el bloqueo: cambiarlos exige la espera de 30 s. */
    private static Boolean looseValue(String key) {
        if (key.startsWith("cat_")) return false;          // desactivar una categoría
        if (Rules.KEY_SHARED.equals(key)) return true;     // permitir vídeos compartidos
        return null;
    }

    private void syncSwitches() {
        syncing = true;
        for (java.util.Map.Entry<String, Switch> e : switches.entrySet()) {
            Rules.Category c = null;
            for (Rules.Category k : Rules.CATEGORIES) if (k.key.equals(e.getKey())) c = k;
            boolean def = c != null ? c.defaultOn : Rules.KEY_SHARED.equals(e.getKey());
            e.getValue().setChecked(prefs.getBoolean(e.getKey(), def));
        }
        syncing = false;
    }

    private void refreshCount() {
        if (countText == null) return;
        String today = new SimpleDateFormat(Rules.COUNT_DAY_FORMAT, Locale.ROOT).format(new Date());
        int c = today.equals(prefs.getString(Rules.KEY_COUNT_DAY, "")) ? prefs.getInt(Rules.KEY_COUNT, 0) : 0;
        int total = prefs.getInt(Rules.KEY_TOTAL, 0);
        countText.setText(getString(R.string.main_blocked_counts, c, total));
    }

    private void refreshDiagnostics() {
        List<DiagnosticLog.Entry> list = DiagnosticLog.recent(this, 5);
        if (list.isEmpty()) {
            diagOutput.setText(prefs.getBoolean(Rules.KEY_DIAG, false)
                    ? getString(R.string.main_no_captures_yet_open)
                    : getString(R.string.main_no_captures));
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (DiagnosticLog.Entry e : list) {
            String name = DiagnosticLog.FOLLOWING_DEBUG.equals(e.appPackage)
                    ? getString(R.string.main_sin_shorts_open_following)
                    : FRIENDLY.containsKey(e.appPackage) ? FRIENDLY.get(e.appPackage) + " (" + e.appPackage + ")" : e.appPackage;
            sb.append("━━ ").append(name).append('\n').append(e.text).append('\n');
        }
        diagOutput.setText(sb.toString().trim());
    }

    private Button langButton(String label, final Language language) {
        boolean on = Language.current() == language;
        Button b = on ? ui.primary(label) : ui.button(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setMinHeight(ui.dp(38));
        b.setMinimumHeight(ui.dp(38));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Language.current() == language) return;
                Language.set(MainActivity.this, language);
                recreate();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ui.dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void section(LinearLayout parent, String title) {
        TextView t = ui.text(title.toUpperCase(Locale.getDefault()), 12, ui.accent, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(ui.dp(4), ui.dp(14), 0, ui.dp(8));
        parent.addView(t);
    }

    private Switch toggle(LinearLayout parent, String title, String subtitle, final String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        s.setTextColor(ui.fg);
        s.setChecked(prefs.getBoolean(key, def));
        s.setPadding(0, ui.dp(6), 0, ui.dp(2));
        final Boolean loose = looseValue(key);
        if (loose != null) switches.put(key, s);
        final String label = title;
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (syncing) return;
                if (loose != null && checked == loose) {
                    // Aflojar el bloqueo: deshacer y pasar por la espera de 30 s
                    syncing = true;
                    b.setChecked(!checked);
                    syncing = false;
                    startActivity(PauseActivity.setting(MainActivity.this, key, checked, label));
                    return;
                }
                prefs.edit().putBoolean(key, checked).apply();
                if (Rules.KEY_DIAG.equals(key)) refreshDiagnostics();
            }
        });
        parent.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null) {
            TextView t = ui.text(subtitle, 13, ui.fgMuted, false);
            t.setPadding(0, 0, ui.dp(56), 0);
            parent.addView(t);
        }
        return s;
    }
}
