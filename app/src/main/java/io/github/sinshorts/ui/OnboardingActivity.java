package io.github.sinshorts.ui;

import android.content.Context;
import io.github.sinshorts.R;
import io.github.sinshorts.MainActivity;
import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Asistente que se abre la primera vez y guía por todos los ajustes necesarios.
 * Cada paso comprueba solo si ya está hecho al volver de los Ajustes de Android.
 */
public class OnboardingActivity extends Activity {

    private static final int WELCOME = 0, ACTIVATE = 1, BATTERY = 2, CHOOSE = 3, TEST = 4, PROTECT = 5, DONE = 6;
    private static final int STEPS = 7;
    private static final String STATE_STEP = "step";

    private Widgets ui;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int step = WELCOME;
    private LinearLayout content, dots;
    private ScrollView scroll;
    private TextView stepLabel;
    private Button back, next;

    // Estado de cada paso
    private boolean triedToggle;        // ya intentó encender el interruptor
    private boolean sawRestricted;      // vimos el ajuste bloqueado en esta sesión
    private boolean wasEnabled;         // para detectar el momento en que se activa
    private boolean testRunning;
    private int totalBeforeTest = -1;
    private boolean testPassed;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Language.localize(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Widgets(this);
        prefs = getSharedPreferences(Rules.PREFS, MODE_PRIVATE);
        if (state != null) {
            step = state.getInt(STATE_STEP, WELCOME);
            triedToggle = state.getBoolean("tried");
            testPassed = state.getBoolean("passed");
            sawRestricted = state.getBoolean("sawRestricted");
        }
        wasEnabled = SystemSettings.serviceEnabled(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Cabecera: puntos de progreso
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(ui.dp(22), ui.dp(14), ui.dp(22), ui.dp(4));
        dots = new LinearLayout(this);
        header.addView(dots, ui.weight());
        stepLabel = ui.text("", 13, ui.fgMuted, false);
        header.addView(stepLabel);
        root.addView(header);

        // Contenido del paso
        scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(22), ui.dp(16), ui.dp(22), ui.dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Barra inferior
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(14), ui.dp(8), ui.dp(18), ui.dp(14));
        back = ui.button(getString(R.string.setup_back));
        back.setTextColor(ui.fgMuted);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go(step - 1);
            }
        });
        bar.addView(back);
        // Separador horizontal: altura fija de 1 px (con wrap_content se comía toda la pantalla)
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        next = ui.primary(getString(R.string.setup_next));
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (step == DONE) finishOnboarding();
                else go(step + 1);
            }
        });
        bar.addView(next);
        root.addView(bar);

        // Cabecera arriba y barra abajo deben esquivar las barras del sistema
        ui.edgeToEdge(root, root, 0, 0, 0, 0);
        setContentView(root);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_STEP, step);
        out.putBoolean("tried", triedToggle);
        out.putBoolean("passed", testPassed);
        out.putBoolean("sawRestricted", sawRestricted);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean enabled = SystemSettings.serviceEnabled(this);

        if (step == TEST && testRunning) {
            testRunning = false;
            if (prefs.getInt(Rules.KEY_TOTAL, 0) > totalBeforeTest) testPassed = true;
        }
        render();

        // Recién activado: celebrarlo y pasar solo al siguiente paso
        if (step == ACTIVATE && enabled && !wasEnabled) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (step == ACTIVATE) go(BATTERY);
                }
            }, 1400);
        }
        wasEnabled = enabled;
    }

    @Override
    public void onBackPressed() {
        if (step > WELCOME) go(step - 1);
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void go(int target) {
        handler.removeCallbacksAndMessages(null);
        if (target == PROTECT && SystemSettings.installedFromPlayStore(this)) target = target > step ? DONE : TEST;
        step = Math.max(WELCOME, Math.min(DONE, target));
        render();
        scroll.scrollTo(0, 0);
        content.setAlpha(0f);
        content.animate().alpha(1f).setDuration(220).start();
    }

    private void finishOnboarding() {
        prefs.edit().putBoolean(SystemSettings.KEY_ONBOARDING_DONE, true).apply();
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }

    // ------------------------------------------------------------------ pintar

    private void render() {
        content.removeAllViews();
        renderDots();
        back.setText(getString(R.string.setup_back));
        back.setVisibility(step == WELCOME ? View.INVISIBLE : View.VISIBLE);
        next.setEnabled(true);
        next.setAlpha(1f);

        switch (step) {
            case WELCOME: renderWelcome(); break;
            case ACTIVATE: renderActivate(); break;
            case BATTERY: renderBattery(); break;
            case CHOOSE: renderChoose(); break;
            case TEST: renderTest(); break;
            case PROTECT: renderProtect(); break;
            default: renderDone(); break;
        }
    }

    private void renderDots() {
        dots.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
            View d = new View(this);
            boolean current = i == step;
            d.setBackground(ui.rounded(i <= step ? ui.accent : ui.line, 4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(current ? 22 : 8), ui.dp(8));
            lp.rightMargin = ui.dp(6);
            dots.addView(d, lp);
        }
        stepLabel.setText(step == WELCOME || step == DONE ? "" : getString(R.string.setup_step_of, step, stepCount()));
    }

    private int stepCount() {
        return SystemSettings.installedFromPlayStore(this) ? STEPS - 3 : STEPS - 2;
    }

    private void title(String t) {
        TextView v = ui.text(t, 28, ui.fg, true);
        v.setPadding(0, ui.dp(8), 0, ui.dp(8));
        content.addView(v);
    }

    private void body(String t) {
        TextView v = ui.text(t, 16, ui.fgMuted, false);
        v.setPadding(0, 0, 0, ui.dp(16));
        content.addView(v);
    }

    /** Lista numerada dentro de una tarjeta. */
    private LinearLayout numbered(String heading, String... items) {
        LinearLayout c = ui.card(content);
        if (heading != null) {
            TextView h = ui.text(heading, 16, ui.fg, true);
            h.setPadding(0, 0, 0, ui.dp(8));
            c.addView(h);
        }
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setPadding(0, ui.dp(5), 0, ui.dp(5));
            TextView n = ui.text(String.valueOf(i + 1), 13, ui.onAccent, true);
            n.setGravity(Gravity.CENTER);
            n.setBackground(ui.dot(ui.accent));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
            nlp.rightMargin = ui.dp(12);
            row.addView(n, nlp);
            row.addView(ui.text(items[i], 15, ui.fg, false), ui.weight());
            c.addView(row);
        }
        return c;
    }

    /** Tarjeta de resultado con un punto de color. */
    private void status(boolean good, String headline, String detail) {
        LinearLayout c = ui.card(content);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = ui.text(good ? "✓" : "!", 15, ui.onAccent, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(ui.dot(good ? ui.ok : ui.warn));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28));
        mlp.rightMargin = ui.dp(12);
        row.addView(mark, mlp);
        row.addView(ui.text(headline, 17, ui.fg, true), ui.weight());
        c.addView(row);
        if (detail != null) {
            TextView d = ui.text(detail, 14, ui.fgMuted, false);
            d.setPadding(0, ui.dp(8), 0, 0);
            c.addView(d);
        }
    }

    private Button action(String label, boolean primary, View.OnClickListener l) {
        Button b = primary ? ui.primary(label) : ui.button(label);
        b.setOnClickListener(l);
        content.addView(b, ui.fullWidth(primary ? 6 : 2));
        return b;
    }

    private void setNext(String label) {
        next.setText(label);
    }

    // ------------------------------------------------------------------ pasos

    private void renderWelcome() {
        languagePicker();
        title(getString(R.string.setup_lets_get_it_running));
        body(getString(R.string.setup_sin_shorts_automatically_takes));
        numbered(getString(R.string.setup_what_well_do),
                getString(R.string.setup_turn_on_protection_in),
                getString(R.string.setup_stop_android_from_pausing),
                getString(R.string.setup_choose_what_to_block),
                getString(R.string.setup_test_that_it_works));
        if (!SystemSettings.installedFromPlayStore(this)) {
            LinearLayout pp = ui.card(content);
            pp.addView(ui.text(getString(R.string.setup_installed_from_an_apk), 16, ui.fg, true));
            TextView ppt = ui.text(getString(R.string.setup_you_probably_paused_play), 14, ui.fgMuted, false);
            ppt.setPadding(0, ui.dp(6), 0, 0);
            pp.addView(ppt);
        }
        LinearLayout c = ui.card(content);
        c.addView(ui.text(getString(R.string.setup_your_privacy), 16, ui.fg, true));
        TextView p = ui.text(getString(R.string.setup_the_app_has_no), 14, ui.fgMuted, false);
        p.setPadding(0, ui.dp(6), 0, 0);
        c.addView(p);
        setNext(getString(R.string.setup_start));
    }

    private void renderActivate() {
        title(getString(R.string.setup_turn_on_protection));
        boolean enabled = SystemSettings.serviceEnabled(this);
        if (enabled) {
            status(true, getString(R.string.setup_protection_on),
                    getString(R.string.setup_sin_shorts_can_now));
            setNext(getString(R.string.setup_next));
            return;
        }

        body(getString(R.string.setup_android_requires_sin_shorts));

        int restricted = SystemSettings.restrictedState(this);
        boolean newAndroid = Build.VERSION.SDK_INT >= 33;
        boolean justUnlocked = sawRestricted && restricted != SystemSettings.RESTRICTED;

        if (restricted == SystemSettings.RESTRICTED) {
            sawRestricted = true;
            // Android bloquea el interruptor en apps instaladas fuera de Play Store
            LinearLayout c = numbered(getString(R.string.setup_first_unlock_the_setting),
                    getString(R.string.setup_tap_try_the_switch),
                    getString(R.string.setup_tap_open_app_info),
                    getString(R.string.setup_when_you_return_this));
            TextView why = ui.text(getString(R.string.setup_android_does_this_with), 13, ui.fgMuted, false);
            why.setPadding(0, ui.dp(8), 0, 0);
            c.addView(why);

            action(triedToggle ? getString(R.string.setup_open_app_info) : getString(R.string.setup_try_the_switch), true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (triedToggle) {
                        SystemSettings.openAppInfo(OnboardingActivity.this);
                    } else {
                        triedToggle = true;
                        SystemSettings.openServiceToggle(OnboardingActivity.this);
                    }
                }
            });
            action(triedToggle ? getString(R.string.setup_try_the_switch_again) : getString(R.string.setup_open_app_info), false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (triedToggle) SystemSettings.openServiceToggle(OnboardingActivity.this);
                    else SystemSettings.openAppInfo(OnboardingActivity.this);
                }
            });
        } else {
            numbered(justUnlocked ? getString(R.string.setup_setting_unlocked_last_step) : null,
                    getString(R.string.setup_tap_turn_on),
                    getString(R.string.setup_turn_on_the_use),
                    getString(R.string.setup_in_the_dialog_that),
                    getString(R.string.setup_come_back_here_with));
            action(getString(R.string.setup_turn_on), true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    triedToggle = true;
                    SystemSettings.openServiceToggle(OnboardingActivity.this);
                }
            });

            if (newAndroid && !justUnlocked) {
                // Android 13+ bloquea este ajuste en apps instaladas fuera de Play Store, y no siempre
                // se puede detectar: mostrar siempre cómo desbloquearlo, sin esconderlo
                LinearLayout help = numbered(getString(R.string.setup_if_the_switch_is),
                        getString(R.string.setup_close_that_dialog_android),
                        getString(R.string.setup_tap_open_app_info_2),
                        getString(R.string.setup_tap_the_menu_at),
                        getString(R.string.setup_come_back_here_and));
                Button b = ui.button(getString(R.string.setup_open_app_info));
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        SystemSettings.openAppInfo(OnboardingActivity.this);
                    }
                });
                help.addView(b);
                TextView note = ui.text(getString(R.string.setup_the_option_only_appears), 13, ui.fgMuted, false);
                help.addView(note);
            }
        }
        setNext(getString(R.string.setup_do_it_later));
    }

    private void renderBattery() {
        title(getString(R.string.setup_keep_it_running));
        if (SystemSettings.batteryUnrestricted(this)) {
            status(true, getString(R.string.setup_done), getString(R.string.setup_android_wont_stop_sin));
            setNext(getString(R.string.setup_next));
            return;
        }
        body(getString(R.string.setup_recommended_so_android_doesnt));
        numbered(null,
                getString(R.string.setup_tap_allow),
                getString(R.string.setup_in_the_let_app));
        action(getString(R.string.setup_allow), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SystemSettings.requestBatteryUnrestricted(OnboardingActivity.this);
            }
        });
        setNext(getString(R.string.setup_skip));
    }

    private void renderChoose() {
        title(getString(R.string.setup_choose_what_to_block_2));
        body(getString(R.string.setup_you_can_change_this));
        LinearLayout cats = ui.card(content);
        for (int i = 0; i < Rules.CATEGORIES.length; i++) {
            final Rules.Category c = Rules.CATEGORIES[i];
            if (i > 0) ui.divider(cats);
            Switch s = new Switch(this);
            s.setText(c.title(this));
            s.setTextSize(16);
            s.setTextColor(ui.fg);
            s.setChecked(prefs.getBoolean(c.key, c.defaultOn));
            s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean checked) {
                    if (!checked && prefs.getBoolean(SystemSettings.KEY_ONBOARDING_DONE, false)) {
                        // Repetir la guía no sirve para saltarse la espera de 30 s
                        b.setOnCheckedChangeListener(null);
                        b.setChecked(true);
                        b.setOnCheckedChangeListener(this);
                        startActivity(PauseActivity.setting(OnboardingActivity.this, c.key, false, c.title(OnboardingActivity.this)));
                        return;
                    }
                    prefs.edit().putBoolean(c.key, checked).apply();
                }
            });
            cats.addView(s, ui.fullWidth(0));
            TextView sub = ui.text(c.subtitle(this), 13, ui.fgMuted, false);
            sub.setPadding(0, 0, ui.dp(56), 0);
            cats.addView(sub);
        }
        setNext(getString(R.string.setup_next));
    }

    private void renderTest() {
        title(getString(R.string.setup_try_it));
        boolean enabled = SystemSettings.serviceEnabled(this);
        boolean active = prefs.getBoolean(Rules.KEY_ENABLED, true);

        if (!enabled) {
            status(false, getString(R.string.setup_protection_is_off),
                    getString(R.string.setup_nothing_can_be_blocked));
            action(getString(R.string.setup_go_to_step_1), true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    go(ACTIVATE);
                }
            });
            setNext(getString(R.string.setup_skip_the_test));
            return;
        }
        if (!active || Pause.isPaused(this)) {
            prefs.edit().putBoolean(Rules.KEY_ENABLED, true).apply();
            Pause.resume(this); // para probar, el bloqueo tiene que estar en marcha
        }

        body(getString(R.string.setup_tap_a_button_a));

        if (testPassed) {
            status(true, getString(R.string.setup_it_works), getString(R.string.setup_sin_shorts_took_you));
        } else if (totalBeforeTest >= 0) {
            status(false, getString(R.string.setup_it_didnt_take_you),
                    getString(R.string.setup_try_opening_the_shorts));
        }

        action(getString(R.string.setup_open_youtube_shorts), !testPassed, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startTest("https://www.youtube.com/shorts");
            }
        });
        action(getString(R.string.setup_open_instagram_reels), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startTest("https://www.instagram.com/reels/");
            }
        });
        setNext(testPassed ? getString(R.string.setup_next) : getString(R.string.setup_skip_the_test));
    }

    private void startTest(String url) {
        totalBeforeTest = prefs.getInt(Rules.KEY_TOTAL, 0);
        testRunning = true;
        if (!SystemSettings.openLink(this, url)) {
            testRunning = false;
            Toast.makeText(this, getString(R.string.setup_couldnt_open_the_link), Toast.LENGTH_SHORT).show();
        }
    }

    private void renderProtect() {
        title(getString(R.string.setup_turn_play_protect_back));
        body(getString(R.string.setup_to_install_sin_shorts));
        numbered(null,
                getString(R.string.setup_tap_open_play_protect),
                getString(R.string.setup_tap_the_gear_at),
                getString(R.string.setup_turn_on_scan_apps),
                getString(R.string.setup_come_back_here_with));
        action(getString(R.string.setup_open_play_protect), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!SystemSettings.openPlayProtect(OnboardingActivity.this)) {
                    Toast.makeText(OnboardingActivity.this, getString(R.string.setup_open_the_play_store), Toast.LENGTH_LONG).show();
                }
            }
        });
        TextView note = ui.text(getString(R.string.setup_if_play_protect_later), 13, ui.fgMuted, false);
        note.setPadding(0, ui.dp(14), 0, 0);
        content.addView(note);
        setNext(getString(R.string.setup_done_next));
    }

    private void renderDone() {
        boolean enabled = SystemSettings.serviceEnabled(this);
        title(enabled ? getString(R.string.setup_all_set) : getString(R.string.setup_almost_there));
        body(enabled
                ? getString(R.string.setup_sin_shorts_is_already)
                : getString(R.string.setup_protection_still_needs_to));

        LinearLayout c = ui.card(content);
        checkRow(c, enabled, getString(R.string.setup_protection_on));
        checkRow(c, SystemSettings.batteryUnrestricted(this), getString(R.string.setup_no_battery_restrictions_recommended));
        checkRow(c, testPassed, getString(R.string.setup_test_passed));

        if (!enabled) {
            action(getString(R.string.setup_turn_on_now), true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    go(ACTIVATE);
                }
            });
        }

        LinearLayout tips = ui.card(content);
        tips.addView(ui.text(getString(R.string.setup_good_to_know), 16, ui.fg, true));
        TextView t = ui.text(getString(R.string.setup_you_can_pause_blocking), 14, ui.fgMuted, false);
        t.setPadding(0, ui.dp(6), 0, 0);
        tips.addView(t);

        setNext(getString(R.string.setup_go_to_sin_shorts));
    }

    /** English / Español, at the top of the first step. */
    private void languagePicker() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ui.text("Language · Idioma", 13, ui.fgMuted, false), ui.weight());
        row.addView(langButton("English", Language.ENGLISH));
        row.addView(langButton("Español", Language.SPANISH));
        content.addView(row, ui.fullWidth(0));
    }

    private Button langButton(String label, final Language language) {
        boolean on = Language.current() == language;
        Button b = on ? ui.primary(label) : ui.button(label);
        b.setTextSize(14);
        b.setMinHeight(ui.dp(38));
        b.setMinimumHeight(ui.dp(38));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Language.current() == language) return;
                Language.set(OnboardingActivity.this, language);
                recreate();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ui.dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void checkRow(LinearLayout parent, boolean good, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(5), 0, ui.dp(5));
        TextView mark = ui.text(good ? "✓" : "–", 14, good ? ui.onAccent : ui.fgMuted, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(ui.dot(good ? ui.ok : ui.line));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
        lp.rightMargin = ui.dp(12);
        row.addView(mark, lp);
        row.addView(ui.text(label, 15, good ? ui.fg : ui.fgMuted, false), ui.weight());
        parent.addView(row);
    }
}
