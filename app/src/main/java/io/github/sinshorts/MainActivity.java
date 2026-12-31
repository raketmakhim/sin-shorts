package io.github.sinshorts;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.sinshorts.core.Language;
import io.github.sinshorts.core.Pause;
import io.github.sinshorts.core.Rules;
import io.github.sinshorts.ui.SystemSettings;
import io.github.sinshorts.ui.Widgets;
import io.github.sinshorts.ui.main.CustomRulesCard;
import io.github.sinshorts.ui.main.DiagnosticsCard;
import io.github.sinshorts.ui.main.PauseCard;
import io.github.sinshorts.ui.main.SettingRows;
import io.github.sinshorts.ui.onboarding.OnboardingActivity;

/** Main screen, built in code so as not to depend on external libraries. */
public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final int BODY_TEXT_SP = 15;
    private static final int FOOTER_TOP_DP = 24;
    private static final int LANGUAGE_BUTTON_GAP_DP = 6;
    private static final int LANGUAGE_BUTTON_HEIGHT_DP = 38;
    private static final int PAGE_PADDING_BOTTOM_DP = 32;
    private static final int PAGE_PADDING_SIDE_DP = 18;
    private static final int PAGE_PADDING_TOP_DP = 28;
    private static final int SET_UP_BUTTON_TOP_DP = 12;
    private static final int STATUS_BODY_TOP_DP = 6;
    private static final int STATUS_DOT_GAP_DP = 10;
    private static final int STATUS_DOT_SIZE_DP = 12;
    private static final int STATUS_TITLE_TEXT_SP = 18;
    private static final int SUBTITLE_PADDING_BOTTOM_DP = 18;
    private static final int SUBTITLE_PADDING_TOP_DP = 4;
    private static final int TITLE_TEXT_SP = 30;

    private static final long REFRESH_INTERVAL_MS = 15_000;

    private SharedPreferences prefs;
    private Widgets ui;

    private SettingRows rows;
    private PauseCard pauseCard;
    private DiagnosticsCard diagnosticsCard;
    private TextView statusTitle, statusBody;
    private View statusDot;
    private Button setUpButton;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTick = new Runnable() {
        @Override
        public void run() {
            pauseCard.refresh();
            refreshStatus();
            handler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };
    private Language createdInLanguage;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Language.localize(base));
    }

    @Override
    protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        prefs = getSharedPreferences(Rules.PREFS, MODE_PRIVATE);
        Pause.migrate(this);
        ui = new Widgets(this);
        createdInLanguage = Language.current();

        rows = new SettingRows(this, ui, prefs);
        pauseCard = new PauseCard(this, ui, prefs);
        diagnosticsCard = new DiagnosticsCard(this, ui, prefs, rows);

        openGuideOnFirstRun(savedState);

        LinearLayout page = createPage();
        addHeader(page);
        addStatusCard(page);
        pauseCard.addTo(page);
        addCategoriesCard(page);
        addOptionsCard(page);
        new CustomRulesCard(this, ui, prefs, rows).addTo(page);
        diagnosticsCard.addTo(page);
        addFooter(page);
    }

    /** The first time, the setup guide goes in front. */
    private void openGuideOnFirstRun(Bundle savedState) {
        if (savedState == null && !prefs.getBoolean(SystemSettings.KEY_ONBOARDING_DONE, false)) {
            startActivity(new Intent(this, OnboardingActivity.class));
        }
    }

    /** Puts an empty scrolling page on screen and returns it, ready to be filled. */
    private LinearLayout createPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);

        scroll.setFillViewport(true);
        page.setOrientation(LinearLayout.VERTICAL);
        ui.edgeToEdge(scroll, page, ui.dp(PAGE_PADDING_SIDE_DP), ui.dp(PAGE_PADDING_TOP_DP),
                ui.dp(PAGE_PADDING_SIDE_DP), ui.dp(PAGE_PADDING_BOTTOM_DP));

        scroll.addView(page);
        setContentView(scroll);
        return page;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // If the language was changed in the guide, build the screen again
        Language.init(this);
        if (Language.current() != createdInLanguage) {
            recreate();
            return;
        }
        prefs.registerOnSharedPreferenceChangeListener(this);
        rows.sync();
        refreshStatus();
        pauseCard.refreshCount();
        diagnosticsCard.refresh();
        handler.removeCallbacks(refreshTick);
        handler.post(refreshTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshTick);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences changed, String key) {
        pauseCard.refreshCount();
        if (Pause.KEY_UNTIL.equals(key)) {
            pauseCard.refresh();
            refreshStatus();
        }
        if (Rules.KEY_DIAG.equals(key)) {
            diagnosticsCard.refresh();
        }
        if (key != null && rows.has(key)) {
            rows.sync();
        }
    }

    private void addHeader(LinearLayout page) {
        TextView title = ui.text("Sin Shorts", TITLE_TEXT_SP, ui.fg, true);
        TextView subtitle = ui.text(getString(R.string.main_blocks_shorts_reels_and), BODY_TEXT_SP, ui.fgMuted, false);

        subtitle.setPadding(0, ui.dp(SUBTITLE_PADDING_TOP_DP), 0, ui.dp(SUBTITLE_PADDING_BOTTOM_DP));

        page.addView(title);
        page.addView(subtitle);
    }

    /** Whether protection is working, with a button to set it up if not. */
    private void addStatusCard(LinearLayout page) {
        statusDot = new View(this);
        statusTitle = ui.text("", STATUS_TITLE_TEXT_SP, ui.fg, true);
        statusBody = ui.text("", SettingRows.NOTE_TEXT_SP, ui.fgMuted, false);
        setUpButton = ui.primary(getString(R.string.main_set_up_now));

        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(ui.dp(STATUS_DOT_SIZE_DP), ui.dp(STATUS_DOT_SIZE_DP));
        dotParams.rightMargin = ui.dp(STATUS_DOT_GAP_DP);
        statusBody.setPadding(0, ui.dp(STATUS_BODY_TOP_DP), 0, 0);
        setUpButton.setOnClickListener(openSetupGuide());

        // The dot and title side by side
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.addView(statusDot, dotParams);
        statusRow.addView(statusTitle);

        LinearLayout statusCard = ui.card(page);
        statusCard.addView(statusRow);
        statusCard.addView(statusBody);
        statusCard.addView(setUpButton, ui.fullWidth(SET_UP_BUTTON_TOP_DP));
    }

    private View.OnClickListener openSetupGuide() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(MainActivity.this, OnboardingActivity.class));
            }
        };
    }

    private void addCategoriesCard(LinearLayout page) {
        rows.section(page, getString(R.string.main_what_to_block));
        LinearLayout categoriesCard = ui.card(page);
        for (int i = 0; i < Rules.CATEGORIES.length; i++) {
            Rules.Category category = Rules.CATEGORIES[i];
            if (i > 0) ui.divider(categoriesCard);
            rows.toggle(categoriesCard, category.title(this), category.subtitle(this), category.key, category.defaultOn);
        }
    }

    private void addOptionsCard(LinearLayout page) {
        rows.section(page, getString(R.string.main_options));
        LinearLayout optionsCard = ui.card(page);

        addLanguageRow(optionsCard);
        ui.divider(optionsCard);
        rows.toggle(optionsCard, getString(R.string.main_allow_videos_people_send),
                getString(R.string.main_a_reel_short_or),
                Rules.KEY_SHARED, true);
        ui.divider(optionsCard);
        rows.toggle(optionsCard, getString(R.string.main_notify_when_blocking), getString(R.string.main_shows_a_short_message),
                Rules.KEY_TOAST, true);
        ui.divider(optionsCard);
        addGuideButton(optionsCard);
    }

    /** "Language", with a button for each one beside it. */
    private void addLanguageRow(LinearLayout card) {
        TextView label = ui.text(getString(R.string.main_language), SettingRows.HEADING_TEXT_SP, ui.fg, false);
        Button english = langButton("English", Language.ENGLISH);
        Button spanish = langButton("Español", Language.SPANISH);

        LinearLayout languageRow = new LinearLayout(this);
        languageRow.setGravity(Gravity.CENTER_VERTICAL);
        languageRow.addView(label, ui.weight());
        languageRow.addView(english);
        languageRow.addView(spanish);

        card.addView(languageRow, ui.fullWidth(0));
    }

    private Button langButton(String label, final Language language) {
        boolean current = Language.current() == language;
        Button button = ui.button(label);
        if (current) {
            button = ui.primary(label);
        }

        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingRows.NOTE_TEXT_SP);
        button.setMinHeight(ui.dp(LANGUAGE_BUTTON_HEIGHT_DP));
        button.setMinimumHeight(ui.dp(LANGUAGE_BUTTON_HEIGHT_DP));

        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonParams.leftMargin = ui.dp(LANGUAGE_BUTTON_GAP_DP);
        button.setLayoutParams(buttonParams);

        button.setOnClickListener(switchTo(language));
        return button;
    }

    private View.OnClickListener switchTo(final Language language) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (Language.current() == language) return;
                Language.set(MainActivity.this, language);
                recreate();
            }
        };
    }

    private void addGuideButton(LinearLayout card) {
        Button guide = ui.button(getString(R.string.main_repeat_the_setup_guide));

        guide.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        guide.setOnClickListener(openSetupGuide());

        card.addView(guide, ui.fullWidth(0));
    }

    private void addFooter(LinearLayout page) {
        TextView footer = ui.text(getString(R.string.main_no_internet_permission_nothing), SettingRows.SMALL_TEXT_SP, ui.fgMuted, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, ui.dp(FOOTER_TOP_DP), 0, 0);
        page.addView(footer);
    }

    private void refreshStatus() {
        boolean serviceOn = SystemSettings.serviceEnabled(this);
        boolean active = serviceOn && !Pause.isPaused(this);
        statusDot.setBackground(ui.dot(active ? ui.ok : ui.warn));
        if (!serviceOn) {
            statusTitle.setText(getString(R.string.main_protection_needs_to_be));
            statusBody.setText(getString(R.string.main_without_the_accessibility_service));
        } else if (!active) {
            statusTitle.setText(getString(R.string.main_paused));
            statusBody.setText(getString(R.string.main_blocking_comes_back_on));
        } else {
            statusTitle.setText(getString(R.string.main_protection_active));
            statusBody.setText(getString(R.string.main_it_works_on_its));
        }
        setUpButton.setVisibility(serviceOn ? View.GONE : View.VISIBLE);
    }
}
