package com.ut2004.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int COUNTDOWN_SECS = 10;
    static final String PREFS = "launcher";
    private static final String PREF_EXTERNAL = "runFromExternal";
    private static final String PREF_FOLDER = "folderUri";
    private static final String PREF_GYRO_AIM = "gyroAim";
    private static final String PREF_GYRO_MODE = "gyroMode";
    private static final String PREF_GYRO_PITCH = "gyroPitchScale";
    private static final String PREF_GYRO_YAW = "gyroYawScale";
    private static final String PREF_MOVE_DEAD_ZONE = "moveDeadZoneDp";
    private static final String PREF_MOVE_FULL_TILT = "moveFullTiltDp";
    private static final String PREF_RENDERER = "renderer";
    private static final int REQ_PICK_FOLDER = 2;
    private static final int REQ_STORAGE_PERMISSION = 1;
    private static final String TAG = "UT2004";
    private static final String[] SETTINGS_AND_SAVES = {"System/UT2004.ini", "System/User.ini", "Save"};

    private static final int COLOR_BG = 0xFF0E131B;
    private static final int COLOR_CARD = 0xFF171F2C;
    private static final int COLOR_CARD_BORDER = 0xFF283448;
    private static final int COLOR_ACCENT = 0xFF4FC3F7;
    private static final int COLOR_TITLE = 0xFFE8B44A;
    private static final int COLOR_TEXT = 0xFFECF1F8;
    private static final int COLOR_LABEL = 0xFFB8C4D4;
    private static final int COLOR_MUTED = 0xFF8C9AAD;

    private Button clearButton;
    private Button copyButton;
    private Button exportButton;
    private Button pickButton;
    private Button startButton;
    private ProgressBar progressBar;
    private TextView progressText;
    private TextView statusText;
    private Switch storageSwitch;
    private Switch fireAssistSwitch;
    private RadioGroup hudPresetGroup;
    private boolean syncingHudPreset = false;
    private NumberRow deadZoneRow;
    private NumberRow fullTiltRow;

    private boolean launcherShown = false;
    private boolean opRunning = false;
    private boolean gameLaunched = false;
    private boolean startWhenAllowed = false;
    private boolean copyAfterPick = false;
    private boolean countdownActive = false;
    private int countdownRemaining = 0;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Runnable countdownTick = new Runnable() {
        @Override
        public void run() {
            if (!countdownActive) return;
            countdownRemaining--;
            if (countdownRemaining <= 0) {
                countdownActive = false;
                launchGame();
            } else {
                startButton.setText(getString(R.string.btn_start_game_countdown, countdownRemaining));
                ui.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameLaunched = false;
        if (!launcherShown) {
            showLauncher();
            return;
        }
        cancelCountdown(true);
        syncHudPresetSelection();
        refreshStatusAsync();
        if (startWhenAllowed && Build.VERSION.SDK_INT >= 30) {
            startWhenAllowed = false;
            if (hasAllFilesAccess()) {
                launchGame();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelCountdown(true);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void showLauncher() {
        launcherShown = true;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(26));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        scroll.addView(root);

        // Top 3-Tab Navigation Bar (PLAY | VIDEO & AUDIO | CONTROLS)
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable tabBarBg = new GradientDrawable();
        tabBarBg.setColor(0xFF141C28);
        tabBarBg.setCornerRadius(dp(12));
        tabBarBg.setStroke(dp(1), COLOR_CARD_BORDER);
        tabBar.setBackground(tabBarBg);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        tbLp.bottomMargin = dp(12);
        root.addView(tabBar, tbLp);

        final Button[] tabBtns = new Button[3];
        int[] tabLabels = {R.string.tab_play, R.string.tab_video, R.string.tab_controls};
        final LinearLayout tabPlay = new LinearLayout(this);
        tabPlay.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout tabVideo = new LinearLayout(this);
        tabVideo.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout tabControls = new LinearLayout(this);
        tabControls.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout[] tabPanels = {tabPlay, tabVideo, tabControls};

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button tb = new Button(this);
            tb.setText(tabLabels[i]);
            tb.setAllCaps(true);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tb.setTypeface(Typeface.DEFAULT_BOLD);
            tb.setPadding(dp(4), 0, dp(4), 0);
            tb.setOnClickListener(v -> {
                cancelCountdown(true);
                selectTab(idx, tabBtns, tabPanels);
            });
            tabBtns[i] = tb;
            tabBar.addView(tb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }

        root.addView(tabPlay);
        root.addView(tabVideo);
        root.addView(tabControls);

        // Hero Banner Header (inside PLAY tab)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(16), dp(18), dp(16), dp(16));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1B2638, 0xFF111824}
        );
        heroBg.setCornerRadius(dp(14));
        heroBg.setStroke(dp(1), 0xFF2F405B);
        hero.setBackground(heroBg);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher_round);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        logoLp.bottomMargin = dp(8);
        hero.addView(logo, logoLp);

        TextView title = new TextView(this);
        title.setText(R.string.launcher_title);
        title.setTextColor(COLOR_TITLE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setLetterSpacing(0.08f);
        title.setGravity(Gravity.CENTER);
        hero.addView(title);

        View accentLine = new View(this);
        GradientDrawable lineBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00FFA726, 0xFFFFA726, 0xFF4FC3F7, 0x004FC3F7}
        );
        accentLine.setBackground(lineBg);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(dp(180), dp(2));
        lineLp.topMargin = dp(6);
        lineLp.bottomMargin = dp(6);
        hero.addView(accentLine, lineLp);

        TextView subtitle = new TextView(this);
        subtitle.setText(getString(R.string.launcher_subtitle) + "  •  v1.5.2");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitle.setGravity(Gravity.CENTER);
        hero.addView(subtitle);

        // Primary Start button inside hero
        startButton = new Button(this);
        startButton.setText(R.string.btn_start_game);
        startButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        startButton.setTypeface(Typeface.DEFAULT_BOLD);
        startButton.setAllCaps(false);
        startButton.setTextColor(0xFF0A0F17);
        GradientDrawable startBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFF5B041, 0xFFE68A1E}
        );
        startBg.setCornerRadius(dp(10));
        startBg.setStroke(dp(1), 0xFFFFD180);
        startButton.setBackground(startBg);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        startLp.topMargin = dp(14);
        hero.addView(startButton, startLp);
        startButton.setOnClickListener(v -> launchGame());

        // Secondary row: Multiplayer / LAN + Mods / Addons inside hero
        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        qrLp.topMargin = dp(8);

        Button mpBtn = makeHeroSecondaryBtn(R.string.btn_multiplayer);
        mpBtn.setOnClickListener(v -> {
            cancelCountdown(true);
            startActivity(new Intent(this, MultiplayerActivity.class));
        });
        LinearLayout.LayoutParams mpLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        mpLp.rightMargin = dp(6);
        quickRow.addView(mpBtn, mpLp);

        Button modsBtn = makeHeroSecondaryBtn(R.string.btn_mods);
        modsBtn.setOnClickListener(v -> {
            cancelCountdown(true);
            startActivity(new Intent(this, ModsActivity.class));
        });
        quickRow.addView(modsBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        hero.addView(quickRow, qrLp);

        tabPlay.addView(hero, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean hasInternal = GameActivity.hasGameTree(GameActivity.internalRoot(this));
        boolean hasExternal = GameActivity.hasGameTree(GameActivity.resolveExternalRoot(this));
        boolean gameReady = hasInternal || hasExternal;

        // TAB 1 (PLAY): Storage (auto-collapsed if game is already ready!) + About & Legal
        LinearLayout storageCard = addSectionCard(tabPlay, R.string.section_storage, !gameReady);
        label(storageCard, getString(R.string.label_run_from), 13, COLOR_LABEL, 4);

        storageSwitch = new Switch(this);
        storageSwitch.setTextColor(COLOR_TEXT);
        storageSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        storageSwitch.setOnCheckedChangeListener((btn, checked) -> {
            applyStorageSwitchText();
            prefs().edit().putBoolean(PREF_EXTERNAL, checked).apply();
        });
        storageCard.addView(storageSwitch);

        statusText = label(storageCard, getString(R.string.status_checking), 12, COLOR_MUTED, 10);

        progressText = label(storageCard, "", 13, COLOR_TITLE, 6);
        progressText.setVisibility(View.GONE);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        storageCard.addView(progressBar, wide(dp(12)));

        pickButton = mkButton(storageCard, getString(R.string.btn_choose_folder));
        pickButton.setOnClickListener(v -> pickFolder());

        copyButton = mkButton(storageCard, getString(R.string.btn_copy_internal));
        copyButton.setOnClickListener(v -> doCopyToInternal());

        clearButton = mkButton(storageCard, getString(R.string.btn_clear_internal));
        clearButton.setOnClickListener(v -> doClearInternal());

        exportButton = mkButton(storageCard, getString(R.string.btn_export_settings));
        exportButton.setOnClickListener(v -> doExportSettings());

        Button oldUnrealBtn = mkButton(storageCard, getString(R.string.btn_get_game_oldunreal));
        oldUnrealBtn.setOnClickListener(v -> {
            cancelCountdown(true);
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.oldunreal.com/downloads/ut2004/full-game-installers/")));
            } catch (Exception e) {
                Log.w(TAG, "cannot open OldUnreal URL", e);
            }
        });
        label(storageCard, getString(R.string.desc_oldunreal), 11, COLOR_MUTED, 2);

        label(storageCard, getString(R.string.storage_hint), 11, COLOR_MUTED, 8);

        // Extras & Unlocks card right on the PLAY tab so 3 Bosses & Cheats are easy to find!
        LinearLayout extrasCard = addSectionCard(tabPlay, R.string.section_extras, false);
        buildExtrasSection(extrasCard);

        LinearLayout aboutCard = addSectionCard(tabPlay, R.string.section_about, false);
        buildAboutSection(aboutCard);

        // TAB 2 (VIDEO & AUDIO): Graphics + Camera/FOV/Weapons + Audio + Reset
        LinearLayout gfxCard = addSectionCard(tabVideo, R.string.section_graphics, true);
        buildGraphicsSection(gfxCard);

        LinearLayout camCard = addSectionCard(tabVideo, R.string.section_camera, false);
        buildCameraSection(camCard);

        LinearLayout audioCard = addSectionCard(tabVideo, R.string.section_audio, false);
        buildAudioSection(audioCard);

        Button resetVideoBtn = mkButton(tabVideo, getString(R.string.btn_reset_video));
        resetVideoBtn.setOnClickListener(v -> confirmResetVideo());

        // TAB 3 (CONTROLS): Touch HUD + Gyro + Reset
        LinearLayout touchCard = addSectionCard(tabControls, R.string.section_touch, true);
        buildTouchSection(touchCard);

        LinearLayout gyroCard = addSectionCard(tabControls, R.string.section_gyro, false);
        buildGyroSection(gyroCard);

        Button resetCtrlBtn = mkButton(tabControls, getString(R.string.btn_reset_controls));
        resetCtrlBtn.setOnClickListener(v -> confirmResetControls());

        selectTab(0, tabBtns, tabPanels);

        setContentView(scroll);
        scroll.getViewTreeObserver().addOnTouchModeChangeListener(isInTouchMode -> {
            if (!isInTouchMode) {
                cancelCountdown(true);
            }
        });

        storageSwitch.setChecked(prefs().getBoolean(PREF_EXTERNAL, !hasInternal));
        applyStorageSwitchText();
        refreshStatusAsync();
        if (gameReady) {
            startCountdown();
        }
    }

    private void selectTab(int activeIdx, Button[] tabBtns, LinearLayout[] tabPanels) {
        for (int i = 0; i < tabBtns.length; i++) {
            boolean active = (i == activeIdx);
            tabPanels[i].setVisibility(active ? View.VISIBLE : View.GONE);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(9));
            if (active) {
                bg.setColor(COLOR_TITLE);
                tabBtns[i].setTextColor(0xFF0A0F17);
            } else {
                bg.setColor(0x00000000);
                tabBtns[i].setTextColor(COLOR_LABEL);
            }
            tabBtns[i].setBackground(bg);
        }
    }

    private void confirmResetVideo() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_reset_title)
                .setMessage(R.string.dialog_reset_msg)
                .setPositiveButton(R.string.hud_reset, (d, w) -> {
                    prefs().edit()
                            .remove(GraphicsConfig.PREF_PRESET)
                            .remove(GraphicsConfig.PREF_RES_SCALE)
                            .remove(GraphicsConfig.PREF_VBO)
                            .remove(GraphicsConfig.PREF_VSYNC)
                            .remove(GraphicsConfig.PREF_CACHE_MB)
                            .remove(GraphicsConfig.PREF_MIN_FPS)
                            .remove(GraphicsConfig.PREF_BRIGHTNESS)
                            .remove(GraphicsConfig.PREF_GAMMA)
                            .remove(GraphicsConfig.PREF_AUTOFOV)
                            .remove(GraphicsConfig.PREF_BASE_FOV)
                            .remove(GraphicsConfig.PREF_FOV_ASPECT)
                            .remove(GraphicsConfig.PREF_WEAPON_SCALE)
                            .remove(GraphicsConfig.PREF_UI_SCALE)
                            .remove(GraphicsConfig.PREF_HANDEDNESS)
                            .remove(GraphicsConfig.PREF_SMALL_WEAPONS)
                            .remove(GraphicsConfig.PREF_WEAPON_BOB)
                            .remove(GraphicsConfig.PREF_UNLOCK_BOSSES)
                            .remove(GraphicsConfig.PREF_AUDIO_3D)
                            .remove(GraphicsConfig.PREF_AUDIO_HRTF)
                            .remove(GraphicsConfig.PREF_AUDIO_LOW)
                            .remove(GraphicsConfig.PREF_AUDIO_CHANNELS)
                            .remove(PREF_RENDERER)
                            .remove(GraphicsConfig.PREF_EXTRA_ARGS)
                            .apply();
                    Toast.makeText(this, R.string.msg_settings_reset, Toast.LENGTH_SHORT).show();
                    recreate();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void confirmResetControls() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_reset_title)
                .setMessage(R.string.dialog_reset_msg)
                .setPositiveButton(R.string.hud_reset, (d, w) -> {
                    prefs().edit()
                            .remove(PREF_MOVE_FULL_TILT)
                            .remove(PREF_MOVE_DEAD_ZONE)
                            .remove(PREF_GYRO_AIM)
                            .remove(PREF_GYRO_MODE)
                            .remove(PREF_GYRO_YAW)
                            .remove(PREF_GYRO_PITCH)
                            .remove("hudLookSens")
                            .remove("hudLookSensY")
                            .remove("hudLookAccel")
                            .remove("hudCrosshairSize")
                            .apply();
                    HudLayout fresh = new HudLayout();
                    fresh.save(this);
                    Toast.makeText(this, R.string.msg_settings_reset, Toast.LENGTH_SHORT).show();
                    recreate();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private LinearLayout addSectionCard(LinearLayout parent, int titleRes, boolean expandedByDefault) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setStroke(dp(1), COLOR_CARD_BORDER);
        bg.setCornerRadius(dp(12));
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(12);
        parent.addView(card, lp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, dp(2), 0, dp(2));

        TextView header = new TextView(this);
        header.setText(titleRes);
        header.setTextColor(COLOR_ACCENT);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        headerRow.addView(header, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView chevron = new TextView(this);
        chevron.setText(expandedByDefault ? "▾" : "▸");
        chevron.setTextColor(COLOR_TITLE);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        headerRow.addView(chevron);

        card.addView(headerRow);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, 0);
        content.setVisibility(expandedByDefault ? View.VISIBLE : View.GONE);
        card.addView(content);

        headerRow.setOnClickListener(v -> {
            cancelCountdown(true);
            boolean show = content.getVisibility() != View.VISIBLE;
            content.setVisibility(show ? View.VISIBLE : View.GONE);
            chevron.setText(show ? "▾" : "▸");
        });

        return content;
    }

    private void buildGraphicsSection(LinearLayout card) {
        label(card, getString(R.string.label_graphics_preset), 13, COLOR_LABEL, 2);

        String[][] presets = {
                {GraphicsConfig.PRESET_DEFAULT, getString(R.string.preset_default)},
                {GraphicsConfig.PRESET_LOW, getString(R.string.preset_low)},
                {GraphicsConfig.PRESET_MEDIUM, getString(R.string.preset_medium)},
                {GraphicsConfig.PRESET_HIGH, getString(R.string.preset_high)},
                {GraphicsConfig.PRESET_ULTRA, getString(R.string.preset_ultra)}
        };
        String currentPreset = prefs().getString(GraphicsConfig.PREF_PRESET, GraphicsConfig.PRESET_MEDIUM);
        RadioGroup presetGroup = new RadioGroup(this);
        int checkedId = -1;
        for (String[] p : presets) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(p[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(p[0]);
            presetGroup.addView(rb);
            if (p[0].equals(currentPreset)) {
                checkedId = rb.getId();
            }
        }
        if (checkedId != -1) presetGroup.check(checkedId);
        presetGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                prefs().edit().putString(GraphicsConfig.PREF_PRESET, (String) v.getTag()).apply();
            }
        });
        card.addView(presetGroup);

        // 3D Render Resolution Scale
        label(card, getString(R.string.label_res_scale), 13, COLOR_LABEL, 10);
        float[] resScales = {1.00f, 0.85f, 0.75f, 0.60f, 0.50f};
        int[] resLabels = {
                R.string.res_scale_100,
                R.string.res_scale_85,
                R.string.res_scale_75,
                R.string.res_scale_60,
                R.string.res_scale_50
        };
        float currentScale = prefs().getFloat(GraphicsConfig.PREF_RES_SCALE, 1.00f);
        RadioGroup resGroup = new RadioGroup(this);
        int resChecked = -1;
        for (int i = 0; i < resScales.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(resLabels[i]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(resScales[i]);
            resGroup.addView(rb);
            if (Math.abs(resScales[i] - currentScale) < 0.02f) resChecked = rb.getId();
        }
        if (resChecked != -1) resGroup.check(resChecked);
        resGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                prefs().edit().putFloat(GraphicsConfig.PREF_RES_SCALE, (Float) v.getTag()).apply();
            }
        });
        card.addView(resGroup);
        label(card, getString(R.string.desc_res_scale), 11, COLOR_MUTED, 0);

        addPrefSwitch(card, R.string.label_vbo, R.string.desc_vbo, GraphicsConfig.PREF_VBO, false);
        addPrefSwitch(card, R.string.label_vsync, R.string.desc_vsync, GraphicsConfig.PREF_VSYNC, false);

        new NumberRow(card, getString(R.string.label_cache_mb), GraphicsConfig.PREF_CACHE_MB, 32f, 512f, 32f, 128f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_cache_mb, Math.round(v));
            }
        };

        new NumberRow(card, getString(R.string.label_min_fps), GraphicsConfig.PREF_MIN_FPS, 30f, 120f, 5f, 60f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_min_fps, Math.round(v));
            }
        };

        new NumberRow(card, getString(R.string.label_brightness), GraphicsConfig.PREF_BRIGHTNESS, 0.5f, 1.2f, 0.05f, 0.85f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_brightness, v);
            }
        };

        new NumberRow(card, getString(R.string.label_gamma), GraphicsConfig.PREF_GAMMA, 0.5f, 1.2f, 0.05f, 0.85f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_gamma, v);
            }
        };

        // Renderer selector
        label(card, getString(R.string.label_renderer), 13, COLOR_LABEL, 12);
        String[][] renderers = {
                {"", getString(R.string.renderer_default)},
                {"-GL4ESRENDERER", getString(R.string.renderer_gl4es)},
                {"-NULLRENDERER", getString(R.string.renderer_null)}
        };
        String currentRenderer = prefs().getString(PREF_RENDERER, "");
        RadioGroup rendererGroup = new RadioGroup(this);
        int rChecked = -1;
        for (String[] r : renderers) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(r[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(r[0]);
            rendererGroup.addView(rb);
            if (r[0].equals(currentRenderer)) {
                rChecked = rb.getId();
            }
        }
        if (rChecked != -1) rendererGroup.check(rChecked);
        rendererGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                prefs().edit().putString(PREF_RENDERER, (String) v.getTag()).apply();
            }
        });
        card.addView(rendererGroup);
        label(card, getString(R.string.renderer_hint), 11, COLOR_MUTED, 2);

        // Optional extra engine arguments
        label(card, getString(R.string.label_extra_args), 13, COLOR_LABEL, 10);
        EditText extraField = new EditText(this);
        extraField.setHint(R.string.hint_extra_args);
        extraField.setHintTextColor(COLOR_MUTED);
        extraField.setTextColor(COLOR_TEXT);
        extraField.setSingleLine(true);
        extraField.setText(prefs().getString(GraphicsConfig.PREF_EXTRA_ARGS, ""));
        extraField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                prefs().edit().putString(GraphicsConfig.PREF_EXTRA_ARGS, s.toString()).apply();
            }
        });
        card.addView(extraField, wide(ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void buildCameraSection(LinearLayout card) {
        addPrefSwitch(card, R.string.label_autofov, R.string.desc_autofov, GraphicsConfig.PREF_AUTOFOV, true);

        new NumberRow(card, getString(R.string.label_base_fov), GraphicsConfig.PREF_BASE_FOV, 75f, 110f, 1f, 85f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_base_fov, v);
            }
        };

        label(card, getString(R.string.label_fov_aspect), 13, COLOR_LABEL, 10);
        String[][] fovAspects = {
                {GraphicsConfig.ASPECT_MOBILE, getString(R.string.fov_aspect_mobile)},
                {GraphicsConfig.ASPECT_BALANCED, getString(R.string.fov_aspect_balanced)},
                {GraphicsConfig.ASPECT_CLASSIC, getString(R.string.fov_aspect_classic)}
        };
        String currentAspect = prefs().getString(GraphicsConfig.PREF_FOV_ASPECT, GraphicsConfig.ASPECT_MOBILE);
        RadioGroup aspectGroup = new RadioGroup(this);
        int aChecked = -1;
        for (String[] a : fovAspects) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(a[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(a[0]);
            aspectGroup.addView(rb);
            if (a[0].equals(currentAspect)) aChecked = rb.getId();
        }
        if (aChecked != -1) aspectGroup.check(aChecked);
        aspectGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                prefs().edit().putString(GraphicsConfig.PREF_FOV_ASPECT, (String) v.getTag()).apply();
            }
        });
        card.addView(aspectGroup);

        new NumberRow(card, getString(R.string.label_weapon_scale), GraphicsConfig.PREF_WEAPON_SCALE, 0.0f, 1.0f, 0.05f, 0.20f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_weapon_scale, v);
            }
        };

        new NumberRow(card, getString(R.string.label_ui_scale), GraphicsConfig.PREF_UI_SCALE, 0.5f, 1.5f, 0.05f, 1.0f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_ui_scale, v);
            }
        };

        label(card, getString(R.string.label_handedness), 13, COLOR_LABEL, 10);
        String[][] hands = {
                {GraphicsConfig.HAND_RIGHT, getString(R.string.hand_right)},
                {GraphicsConfig.HAND_LEFT, getString(R.string.hand_left)},
                {GraphicsConfig.HAND_CENTER, getString(R.string.hand_center)},
                {GraphicsConfig.HAND_HIDDEN, getString(R.string.hand_hidden)}
        };
        String curHand = prefs().getString(GraphicsConfig.PREF_HANDEDNESS, GraphicsConfig.HAND_RIGHT);
        RadioGroup handGroup = new RadioGroup(this);
        int hChecked = -1;
        for (String[] h : hands) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(h[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(h[0]);
            handGroup.addView(rb);
            if (h[0].equals(curHand)) hChecked = rb.getId();
        }
        if (hChecked != -1) handGroup.check(hChecked);
        handGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                prefs().edit().putString(GraphicsConfig.PREF_HANDEDNESS, (String) v.getTag()).apply();
            }
        });
        card.addView(handGroup);

        addPrefSwitch(card, R.string.label_small_weapons, R.string.desc_small_weapons, GraphicsConfig.PREF_SMALL_WEAPONS, true);
        addPrefSwitch(card, R.string.label_weapon_bob, R.string.desc_weapon_bob, GraphicsConfig.PREF_WEAPON_BOB, true);

        // Optional custom crosshair overlay (Off by default)
        final HudLayout hud = HudLayout.load(this);
        label(card, getString(R.string.label_crosshair_style), 13, COLOR_LABEL, 12);
        int[] xStyles = {
                HudLayout.CROSSHAIR_OFF,
                HudLayout.CROSSHAIR_DOT,
                HudLayout.CROSSHAIR_CROSS,
                HudLayout.CROSSHAIR_CROSS_DOT,
                HudLayout.CROSSHAIR_CIRCLE
        };
        int[] xLabels = {
                R.string.xhair_off,
                R.string.xhair_dot,
                R.string.xhair_cross,
                R.string.xhair_cross_dot,
                R.string.xhair_circle
        };
        RadioGroup xStyleGroup = new RadioGroup(this);
        int xChecked = -1;
        for (int i = 0; i < xStyles.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(xLabels[i]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(xStyles[i]);
            xStyleGroup.addView(rb);
            if (xStyles[i] == hud.crosshairStyle) xChecked = rb.getId();
        }
        if (xChecked != -1) xStyleGroup.check(xChecked);
        xStyleGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                HudLayout cur = HudLayout.load(MainActivity.this);
                cur.crosshairStyle = (Integer) v.getTag();
                cur.save(MainActivity.this);
            }
        });
        card.addView(xStyleGroup);

        label(card, getString(R.string.label_crosshair_color), 13, COLOR_LABEL, 10);
        int[] xColors = {0xFF00E676, 0xFF4FC3F7, 0xFFFFA726, 0xFFFF5252, 0xFFFFFFFF};
        int[] xColorLabels = {
                R.string.xhair_color_green,
                R.string.xhair_color_cyan,
                R.string.xhair_color_amber,
                R.string.xhair_color_red,
                R.string.xhair_color_white
        };
        RadioGroup xColorGroup = new RadioGroup(this);
        int xcChecked = -1;
        for (int i = 0; i < xColors.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(xColorLabels[i]);
            rb.setTextColor(xColors[i]);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(xColors[i]);
            xColorGroup.addView(rb);
            if (xColors[i] == hud.crosshairColor) xcChecked = rb.getId();
        }
        if (xcChecked != -1) xColorGroup.check(xcChecked);
        xColorGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                HudLayout cur = HudLayout.load(MainActivity.this);
                cur.crosshairColor = (Integer) v.getTag();
                cur.save(MainActivity.this);
            }
        });
        card.addView(xColorGroup);

        new NumberRow(card, getString(R.string.label_crosshair_size), "hudCrosshairSize", 0.5f, 2.0f, 0.05f, hud.crosshairSize) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_crosshair_size, v);
            }

            @Override
            void changed(float v) {
                HudLayout cur = HudLayout.load(MainActivity.this);
                cur.crosshairSize = v;
                cur.save(MainActivity.this);
            }
        };
    }

    private void buildAudioSection(LinearLayout card) {
        addPrefSwitch(card, R.string.label_audio_3d, R.string.desc_audio_3d, GraphicsConfig.PREF_AUDIO_3D, true);
        addPrefSwitch(card, R.string.label_audio_hrtf, R.string.desc_audio_hrtf, GraphicsConfig.PREF_AUDIO_HRTF, false);
        addPrefSwitch(card, R.string.label_audio_low, R.string.desc_audio_low, GraphicsConfig.PREF_AUDIO_LOW, false);

        new NumberRow(card, getString(R.string.label_audio_channels), GraphicsConfig.PREF_AUDIO_CHANNELS, 16f, 64f, 8f, 32f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_audio_channels, Math.round(v));
            }
        };
    }

    private void buildTouchSection(LinearLayout card) {
        final HudLayout hud = HudLayout.load(this);

        label(card, getString(R.string.label_move_style), 13, COLOR_LABEL, 2);
        int[] moveStyles = {
                HudLayout.MOVE_STYLE_FIXED_JOYSTICK,
                HudLayout.MOVE_STYLE_FLOATING_JOYSTICK,
                HudLayout.MOVE_STYLE_FLOATING_FAST
        };
        int[] moveLabels = {
                R.string.move_style_fixed_joy,
                R.string.move_style_float_joy,
                R.string.move_style_float_fast
        };
        RadioGroup moveGroup = new RadioGroup(this);
        int mChecked = -1;
        for (int i = 0; i < moveStyles.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(moveLabels[i]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(moveStyles[i]);
            moveGroup.addView(rb);
            if (moveStyles[i] == hud.moveStyle) mChecked = rb.getId();
        }
        if (mChecked != -1) moveGroup.check(mChecked);
        moveGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                HudLayout cur = HudLayout.load(MainActivity.this);
                cur.moveStyle = (Integer) v.getTag();
                cur.save(MainActivity.this);
            }
        });
        card.addView(moveGroup);

        label(card, getString(R.string.label_hud_preset), 13, COLOR_LABEL, 10);
        String[][] hudPresets = {
                {HudLayout.PRESET_2_THUMB, getString(R.string.hud_preset_2thumb)},
                {HudLayout.PRESET_3_FINGER, getString(R.string.hud_preset_3finger)},
                {HudLayout.PRESET_4_FINGER, getString(R.string.hud_preset_4finger)}
        };
        hudPresetGroup = new RadioGroup(this);
        int checkedId = -1;
        for (String[] p : hudPresets) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(p[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(p[0]);
            hudPresetGroup.addView(rb);
            if (p[0].equals(hud.preset)) {
                checkedId = rb.getId();
            }
        }
        if (checkedId != -1) hudPresetGroup.check(checkedId);
        hudPresetGroup.setOnCheckedChangeListener((group, id) -> {
            if (syncingHudPreset) return;
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                HudLayout current = HudLayout.load(MainActivity.this);
                current.applyPreset((String) v.getTag());
                current.save(MainActivity.this);
                if (fireAssistSwitch != null) {
                    syncingHudPreset = true;
                    fireAssistSwitch.setChecked(current.rightFireAssist);
                    syncingHudPreset = false;
                }
            }
        });
        card.addView(hudPresetGroup);

        Button editHudBtn = mkButton(card, getString(R.string.btn_edit_hud));
        editHudBtn.setOnClickListener(v -> {
            cancelCountdown(true);
            startActivity(new Intent(this, HudEditorActivity.class));
        });

        Switch menuTrackpadSwitch = new Switch(this);
        menuTrackpadSwitch.setText(R.string.label_menu_trackpad);
        menuTrackpadSwitch.setTextColor(COLOR_TEXT);
        menuTrackpadSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        menuTrackpadSwitch.setChecked(hud.menuTrackpadDefault);
        menuTrackpadSwitch.setPadding(0, dp(10), 0, dp(2));
        menuTrackpadSwitch.setOnCheckedChangeListener((btn, checked) -> {
            cancelCountdown(true);
            HudLayout current = HudLayout.load(MainActivity.this);
            current.menuTrackpadDefault = checked;
            current.save(MainActivity.this);
        });
        card.addView(menuTrackpadSwitch);
        label(card, getString(R.string.desc_menu_trackpad), 11, COLOR_MUTED, 0);

        Switch aimOnFireSwitch = new Switch(this);
        aimOnFireSwitch.setText(R.string.label_aim_on_fire);
        aimOnFireSwitch.setTextColor(COLOR_TEXT);
        aimOnFireSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aimOnFireSwitch.setChecked(hud.aimOnFire);
        aimOnFireSwitch.setPadding(0, dp(10), 0, dp(2));
        aimOnFireSwitch.setOnCheckedChangeListener((btn, checked) -> {
            cancelCountdown(true);
            HudLayout current = HudLayout.load(MainActivity.this);
            current.aimOnFire = checked;
            current.save(MainActivity.this);
        });
        card.addView(aimOnFireSwitch);
        label(card, getString(R.string.desc_aim_on_fire), 11, COLOR_MUTED, 0);

        fireAssistSwitch = new Switch(this);
        fireAssistSwitch.setText(R.string.label_fire_assist);
        fireAssistSwitch.setTextColor(COLOR_TEXT);
        fireAssistSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        fireAssistSwitch.setChecked(hud.rightFireAssist);
        fireAssistSwitch.setPadding(0, dp(8), 0, dp(2));
        fireAssistSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (syncingHudPreset) return;
            cancelCountdown(true);
            HudLayout current = HudLayout.load(MainActivity.this);
            current.rightFireAssist = checked;
            current.save(MainActivity.this);
        });
        card.addView(fireAssistSwitch);
        label(card, getString(R.string.desc_fire_assist), 11, COLOR_MUTED, 0);

        new NumberRow(card, getString(R.string.label_look_sens), "hudLookSens", 0.3f, 3.0f, 0.05f, hud.lookSensitivity) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_look_sens, v);
            }

            @Override
            void changed(float v) {
                HudLayout current = HudLayout.load(MainActivity.this);
                current.lookSensitivity = v;
                current.save(MainActivity.this);
            }
        };

        new NumberRow(card, getString(R.string.label_look_sens_y), "hudLookSensY", 0.2f, 2.0f, 0.05f, hud.lookSensitivityY) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_look_sens_y, v);
            }

            @Override
            void changed(float v) {
                HudLayout current = HudLayout.load(MainActivity.this);
                current.lookSensitivityY = v;
                current.save(MainActivity.this);
            }
        };

        new NumberRow(card, getString(R.string.label_look_accel), "hudLookAccel", 0.0f, 1.5f, 0.05f, hud.lookAcceleration) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_look_accel, v);
            }

            @Override
            void changed(float v) {
                HudLayout current = HudLayout.load(MainActivity.this);
                current.lookAcceleration = v;
                current.save(MainActivity.this);
            }
        };

        Switch crouchSwitch = new Switch(this);
        crouchSwitch.setText(R.string.label_toggle_crouch);
        crouchSwitch.setTextColor(COLOR_TEXT);
        crouchSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        crouchSwitch.setChecked(hud.toggleCrouch);
        crouchSwitch.setPadding(0, dp(8), 0, dp(2));
        crouchSwitch.setOnCheckedChangeListener((btn, checked) -> {
            cancelCountdown(true);
            HudLayout current = HudLayout.load(MainActivity.this);
            current.toggleCrouch = checked;
            current.save(MainActivity.this);
        });
        card.addView(crouchSwitch);
        label(card, getString(R.string.desc_toggle_crouch), 11, COLOR_MUTED, 0);

        fullTiltRow = new NumberRow(card, getString(R.string.label_full_tilt), PREF_MOVE_FULL_TILT, 4.0f, 60.0f, 1.0f, 12.0f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_full_tilt, (v * 25.4f) / 160.0f);
            }

            @Override
            void changed(float v) {
                if (deadZoneRow != null) {
                    deadZoneRow.refit();
                }
            }
        };

        deadZoneRow = new NumberRow(card, getString(R.string.label_dead_zone), PREF_MOVE_DEAD_ZONE, 0.0f, 10.0f, 0.5f, 3.0f) {
            @Override
            float limit(float v) {
                return GameActivity.moveDeadZone(v, fullTiltRow.value());
            }

            @Override
            String describe(float v) {
                return getString(R.string.desc_dead_zone, (v * 25.4f) / 160.0f);
            }
        };
    }

    private void buildGyroSection(LinearLayout card) {
        int currentMode = prefs().getInt(PREF_GYRO_MODE,
                prefs().getBoolean(PREF_GYRO_AIM, false) ? GyroAim.MODE_ALWAYS : GyroAim.MODE_OFF);
        int[] modes = {GyroAim.MODE_OFF, GyroAim.MODE_ALWAYS, GyroAim.MODE_WHILE_FIRING};
        int[] labels = {R.string.gyro_mode_off, R.string.gyro_mode_always, R.string.gyro_mode_firing};

        RadioGroup gyroGroup = new RadioGroup(this);
        int checkedId = -1;
        for (int i = 0; i < modes.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(modes[i]);
            gyroGroup.addView(rb);
            if (modes[i] == currentMode) checkedId = rb.getId();
        }
        if (checkedId != -1) gyroGroup.check(checkedId);
        gyroGroup.setOnCheckedChangeListener((group, id) -> {
            cancelCountdown(true);
            View v = group.findViewById(id);
            if (v != null) {
                int m = (Integer) v.getTag();
                prefs().edit()
                        .putInt(PREF_GYRO_MODE, m)
                        .putBoolean(PREF_GYRO_AIM, m != GyroAim.MODE_OFF)
                        .apply();
            }
        });
        card.addView(gyroGroup);
        label(card, getString(R.string.gyro_hint), 11, COLOR_MUTED, 2);

        new NumberRow(card, getString(R.string.label_gyro_yaw), PREF_GYRO_YAW, 0.1f, 5.0f, 0.05f, 1.0f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_gyro_yaw, v);
            }
        };

        new NumberRow(card, getString(R.string.label_gyro_pitch), PREF_GYRO_PITCH, 0.1f, 5.0f, 0.05f, 1.0f) {
            @Override
            String describe(float v) {
                return getString(R.string.desc_gyro_pitch, v);
            }
        };
    }

    private void buildExtrasSection(LinearLayout card) {
        addPrefSwitch(card, R.string.label_unlock_bosses, R.string.desc_unlock_bosses, GraphicsConfig.PREF_UNLOCK_BOSSES, false);

        final HudLayout hud = HudLayout.load(this);
        Switch cheatSwitch = new Switch(this);
        cheatSwitch.setText(R.string.label_cheat_button);
        cheatSwitch.setTextColor(COLOR_TEXT);
        cheatSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cheatSwitch.setChecked(hud.showCheatButton);
        cheatSwitch.setPadding(0, dp(10), 0, dp(2));
        cheatSwitch.setOnCheckedChangeListener((btn, checked) -> {
            cancelCountdown(true);
            HudLayout current = HudLayout.load(MainActivity.this);
            current.showCheatButton = checked;
            current.save(MainActivity.this);
        });
        card.addView(cheatSwitch);
        label(card, getString(R.string.desc_cheat_button), 11, COLOR_MUTED, 0);
    }

    private void buildAboutSection(LinearLayout card) {
        label(card, getString(R.string.about_body), 12, COLOR_LABEL, 2);
        Button ghBtn = mkButton(card, getString(R.string.btn_open_github));
        ghBtn.setOnClickListener(v -> {
            cancelCountdown(true);
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/zuluetaulianov-eng/ut2004-android-enhanced")));
            } catch (Exception e) {
                Log.w(TAG, "cannot open browser for GitHub URL", e);
            }
        });
    }

    private void syncHudPresetSelection() {
        if (hudPresetGroup == null) return;
        HudLayout cur = HudLayout.load(this);
        syncingHudPreset = true;
        for (int i = 0; i < hudPresetGroup.getChildCount(); i++) {
            View child = hudPresetGroup.getChildAt(i);
            if (cur.preset.equals(child.getTag())) {
                hudPresetGroup.check(child.getId());
                break;
            }
        }
        if (fireAssistSwitch != null) {
            fireAssistSwitch.setChecked(cur.rightFireAssist);
        }
        syncingHudPreset = false;
    }

    private void addPrefSwitch(LinearLayout parent, int labelRes, int descRes, String prefKey, boolean defVal) {
        Switch sw = new Switch(this);
        sw.setText(labelRes);
        sw.setTextColor(COLOR_TEXT);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sw.setChecked(prefs().getBoolean(prefKey, defVal));
        sw.setPadding(0, dp(8), 0, dp(2));
        sw.setOnCheckedChangeListener((btn, checked) -> {
            cancelCountdown(true);
            prefs().edit().putBoolean(prefKey, checked).apply();
        });
        parent.addView(sw);
        if (descRes != 0) {
            label(parent, getString(descRes), 11, COLOR_MUTED, 0);
        }
    }

    private Button makeHeroSecondaryBtn(int textRes) {
        Button b = new Button(this);
        b.setText(textRes);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setTextColor(COLOR_ACCENT);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1A283A);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), 0xFF3A6084);
        b.setBackground(bg);
        return b;
    }

    private Button mkButton(LinearLayout parent, String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTextColor(COLOR_TEXT);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF233044);
        bg.setStroke(dp(1), 0xFF344763);
        bg.setCornerRadius(dp(8));
        b.setBackground(bg);
        parent.addView(b, wide(dp(46)));
        return b;
    }

    private LinearLayout.LayoutParams wide(int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = dp(6);
        return lp;
    }

    private void applyStorageSwitchText() {
        storageSwitch.setText(storageSwitch.isChecked() ? R.string.storage_external : R.string.storage_internal);
    }

    private float savedMoveFullTilt() {
        return GameActivity.moveFullTilt(prefs().getFloat(PREF_MOVE_FULL_TILT, GameActivity.MOVE_FULL_TILT_DP));
    }

    private float savedMoveDeadZone() {
        return GameActivity.moveDeadZone(prefs().getFloat(PREF_MOVE_DEAD_ZONE, GameActivity.MOVE_DEAD_ZONE_DP), savedMoveFullTilt());
    }

    private abstract class NumberRow {
        private final SeekBar bar;
        private final float def;
        private final EditText field;
        private final float max;
        private final float min;
        private final TextView note;
        private final String pref;
        private final float step;
        private boolean updating = false;

        void changed(float v) {}
        abstract String describe(float v);
        float limit(float v) { return v; }

        NumberRow(LinearLayout parent, String title, String prefKey, float min, float max, float step, float def) {
            this.pref = prefKey;
            this.min = min;
            this.max = max;
            this.step = step;
            this.def = def;

            label(parent, title, 13, COLOR_LABEL, 10);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            parent.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            bar = new SeekBar(MainActivity.this);
            bar.setMax(Math.round((max - min) / step));
            row.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            field = new EditText(MainActivity.this);
            field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field.setImeOptions(EditorInfo.IME_ACTION_DONE);
            field.setSingleLine(true);
            field.setTextColor(COLOR_TEXT);
            field.setGravity(Gravity.CENTER);
            row.addView(field, new LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT));

            note = label(parent, "", 11, COLOR_MUTED, 0);
            show(value(), true, true);

            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStopTrackingTouch(SeekBar sb) {}
                @Override public void onStartTrackingTouch(SeekBar sb) { cancelCountdown(true); }
                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (!fromUser || updating) return;
                    set(min + (progress * step), false, true);
                }
            });

            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    if (updating) return;
                    float parsed;
                    try {
                        parsed = Float.parseFloat(s.toString().trim());
                    } catch (NumberFormatException unused) {
                        parsed = -1.0f;
                    }
                    if (parsed < min || parsed > max) {
                        note.setText(getString(R.string.range_error, format(min), format(max)));
                    } else {
                        set(parsed, true, false);
                    }
                }
            });
        }

        float value() {
            return limit(Math.max(min, Math.min(max, prefs().getFloat(pref, def))));
        }

        void refit() {
            float v = value();
            prefs().edit().putFloat(pref, v).apply();
            show(v, true, true);
        }

        private void set(float raw, boolean updateBar, boolean updateField) {
            float clamped = limit(raw);
            prefs().edit().putFloat(pref, clamped).apply();
            show(clamped, updateBar || clamped != raw, updateField || clamped != raw);
            changed(clamped);
        }

        private void show(float v, boolean updateBar, boolean updateField) {
            updating = true;
            if (updateBar) bar.setProgress(Math.round((v - min) / step));
            if (updateField) field.setText(format(v));
            updating = false;
            note.setText(describe(v));
        }
    }

    private static String format(float v) {
        return String.format(Locale.US, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private TextView label(LinearLayout parent, String text, float sp, int color, int topDp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setPadding(0, dp(topDp), 0, dp(3));
        parent.addView(tv);
        return tv;
    }

    private void startCountdown() {
        countdownActive = true;
        countdownRemaining = COUNTDOWN_SECS;
        startButton.setText(getString(R.string.btn_start_game_countdown, countdownRemaining));
        ui.postDelayed(countdownTick, 1000L);
    }

    private void cancelCountdown(boolean resetLabel) {
        if (countdownActive) {
            countdownActive = false;
            ui.removeCallbacks(countdownTick);
        }
        if (resetLabel && startButton != null) {
            startButton.setText(R.string.btn_start_game);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (countdownActive && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            cancelCountdown(true);
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent ev) {
        if (countdownActive && ev.getAction() == KeyEvent.ACTION_DOWN) {
            cancelCountdown(true);
        }
        return super.dispatchKeyEvent(ev);
    }

    static Intent buildGameIntent(android.content.Context ctx, SharedPreferences prefs, String travelUrl) {
        boolean useExternal = prefs.getBoolean(PREF_EXTERNAL, !GameActivity.hasGameTree(GameActivity.internalRoot(ctx)));
        String mode = useExternal ? GameActivity.MODE_EXTERNAL : GameActivity.MODE_INTERNAL;
        if (GameActivity.MODE_INTERNAL.equals(mode)) {
            if (!GameActivity.hasGameTree(GameActivity.internalRoot(ctx))) {
                return null;
            }
        } else if (!GameActivity.hasGameTree(GameActivity.resolveExternalRoot(ctx))) {
            return null;
        }
        float fullTilt = GameActivity.moveFullTilt(prefs.getFloat(PREF_MOVE_FULL_TILT, GameActivity.MOVE_FULL_TILT_DP));
        float deadZone = GameActivity.moveDeadZone(prefs.getFloat(PREF_MOVE_DEAD_ZONE, GameActivity.MOVE_DEAD_ZONE_DP), fullTilt);
        Intent intent = new Intent(ctx, GameActivity.class);
        intent.putExtra(GameActivity.EXTRA_STORAGE_MODE, mode);
        intent.putExtra(GameActivity.EXTRA_RES_SCALE, prefs.getFloat(GraphicsConfig.PREF_RES_SCALE, 1.0f));
        intent.putExtra(GameActivity.EXTRA_MOVE_FULL_TILT_DP, fullTilt);
        intent.putExtra(GameActivity.EXTRA_MOVE_DEAD_ZONE_DP, deadZone);
        int gyroMode = prefs.getInt(PREF_GYRO_MODE,
                prefs.getBoolean(PREF_GYRO_AIM, false) ? GyroAim.MODE_ALWAYS : GyroAim.MODE_OFF);
        intent.putExtra(GyroAim.EXTRA_GYRO_MODE, gyroMode);
        intent.putExtra(GyroAim.EXTRA_GYRO_AIM, gyroMode != GyroAim.MODE_OFF);
        intent.putExtra(GyroAim.EXTRA_GYRO_YAW_SCALE, GyroAim.scale(prefs.getFloat(PREF_GYRO_YAW, 1.0f)));
        intent.putExtra(GyroAim.EXTRA_GYRO_PITCH_SCALE, GyroAim.scale(prefs.getFloat(PREF_GYRO_PITCH, 1.0f)));

        String renderer = prefs.getString(PREF_RENDERER, "");
        String gfxArgs = GraphicsConfig.buildEngineArgs(prefs);
        StringBuilder allArgs = new StringBuilder();
        String urlWithMuts = travelUrl != null ? travelUrl.trim() : "";
        java.util.Set<String> muts = prefs.getStringSet(ModsActivity.PREF_MUTATORS, null);
        if (muts != null && !muts.isEmpty() && !urlWithMuts.isEmpty() && urlWithMuts.contains("?Game=")) {
            StringBuilder mutList = new StringBuilder();
            for (String m : muts) {
                if (mutList.length() > 0) mutList.append(',');
                mutList.append(m);
            }
            urlWithMuts = urlWithMuts + "?Mutator=" + mutList;
        }
        if (!urlWithMuts.isEmpty()) allArgs.append(urlWithMuts).append(' ');
        if (!renderer.trim().isEmpty()) allArgs.append(renderer.trim()).append(' ');
        if (!gfxArgs.isEmpty()) allArgs.append(gfxArgs);
        String finalArgs = allArgs.toString().trim();
        if (!finalArgs.isEmpty()) {
            intent.putExtra(GameActivity.EXTRA_ARGS, finalArgs);
        }
        return intent;
    }

    private void launchGame() {
        if (opRunning || gameLaunched) return;

        String mode = storageSwitch.isChecked() ? GameActivity.MODE_EXTERNAL : GameActivity.MODE_INTERNAL;
        if (GameActivity.MODE_INTERNAL.equals(mode)) {
            if (!GameActivity.hasGameTree(GameActivity.internalRoot(this))) {
                cancelCountdown(true);
                showMessage(getString(R.string.msg_no_internal_game));
                return;
            }
        } else {
            File ext = GameActivity.resolveExternalRoot(this);
            if (!GameActivity.hasGameTree(ext)) {
                cancelCountdown(true);
                if (hasAllFilesAccess()) {
                    showMessage(getString(R.string.msg_no_external_game, ext.toString()));
                } else {
                    askAllFilesAccess();
                }
                return;
            }
        }

        gameLaunched = true;
        cancelCountdown(false);

        float fullTilt = savedMoveFullTilt();
        float deadZone = savedMoveDeadZone();
        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra(GameActivity.EXTRA_STORAGE_MODE, mode);
        intent.putExtra(GameActivity.EXTRA_RES_SCALE, prefs().getFloat(GraphicsConfig.PREF_RES_SCALE, 1.0f));
        intent.putExtra(GameActivity.EXTRA_MOVE_FULL_TILT_DP, fullTilt);
        intent.putExtra(GameActivity.EXTRA_MOVE_DEAD_ZONE_DP, deadZone);
        int gyroMode = prefs().getInt(PREF_GYRO_MODE,
                prefs().getBoolean(PREF_GYRO_AIM, false) ? GyroAim.MODE_ALWAYS : GyroAim.MODE_OFF);
        intent.putExtra(GyroAim.EXTRA_GYRO_MODE, gyroMode);
        intent.putExtra(GyroAim.EXTRA_GYRO_AIM, gyroMode != GyroAim.MODE_OFF);
        intent.putExtra(GyroAim.EXTRA_GYRO_YAW_SCALE, GyroAim.scale(prefs().getFloat(PREF_GYRO_YAW, 1.0f)));
        intent.putExtra(GyroAim.EXTRA_GYRO_PITCH_SCALE, GyroAim.scale(prefs().getFloat(PREF_GYRO_PITCH, 1.0f)));

        String incoming = getIntent() != null ? getIntent().getStringExtra(GameActivity.EXTRA_ARGS) : null;
        String renderer = prefs().getString(PREF_RENDERER, "");
        String gfxArgs = GraphicsConfig.buildEngineArgs(prefs());

        StringBuilder allArgs = new StringBuilder();
        if (incoming != null && !incoming.trim().isEmpty()) allArgs.append(incoming.trim()).append(' ');
        if (!renderer.trim().isEmpty()) allArgs.append(renderer.trim()).append(' ');
        if (!gfxArgs.isEmpty()) allArgs.append(gfxArgs);
        String finalArgs = allArgs.toString().trim();

        if (!finalArgs.isEmpty()) {
            intent.putExtra(GameActivity.EXTRA_ARGS, finalArgs);
            Log.i(TAG, "forwarding engine arguments: " + finalArgs);
        }
        startActivity(intent);
    }

    private boolean hasAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void askAllFilesAccess() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_perm_title)
                .setMessage(R.string.dialog_perm_msg)
                .setNeutralButton(R.string.btn_copy_internal, (d, w) -> doCopyToInternal())
                .setPositiveButton(R.string.dialog_perm_allow, (d, w) -> requestAllFilesAccess())
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void requestAllFilesAccess() {
        startWhenAllowed = true;
        if (Build.VERSION.SDK_INT < 30) {
            requestPermissions(new String[]{
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_STORAGE_PERMISSION);
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_STORAGE_PERMISSION) return;
        refreshStatusAsync();
        if (startWhenAllowed) {
            startWhenAllowed = false;
            if (hasAllFilesAccess()) launchGame();
        }
    }

    private Uri chosenFolder() {
        String s = prefs().getString(PREF_FOLDER, null);
        return s == null ? null : Uri.parse(s);
    }

    private void pickFolder() {
        cancelCountdown(true);
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= 26) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:UT2004"));
        }
        try {
            startActivityForResult(intent, REQ_PICK_FOLDER);
        } catch (Exception unused) {
            copyAfterPick = false;
            showMessage(getString(R.string.msg_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_FOLDER) return;
        final boolean shouldCopy = copyAfterPick;
        copyAfterPick = false;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;

        final Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            Log.w(TAG, "no persistable permission for " + uri, e);
        }
        prefs().edit().putString(PREF_FOLDER, uri.toString()).apply();
        new Thread(() -> {
            final boolean ok = Storage.isGameTree(getContentResolver(), uri);
            ui.post(() -> {
                if (!ok) {
                    showMessage(getString(R.string.msg_invalid_folder));
                } else if (shouldCopy) {
                    doCopyToInternal();
                } else {
                    showMessage(getString(R.string.msg_folder_chosen, folderName(uri)));
                }
                refreshStatusAsync();
            });
        }, "ut2004-check").start();
    }

    private static String folderName(Uri uri) {
        String docId = DocumentsContract.getTreeDocumentId(uri);
        int colon = docId.indexOf(':');
        String vol = colon > 0 ? docId.substring(0, colon) : "";
        String path = colon >= 0 ? docId.substring(colon + 1) : docId;
        if (path.isEmpty()) path = "/";
        if ("primary".equals(vol)) return path + " (shared)";
        if (!vol.isEmpty()) return path + " (SD " + vol + ")";
        return path;
    }

    private void doCopyToInternal() {
        if (opRunning) return;
        cancelCountdown(true);
        final File internal = GameActivity.internalRoot(this);
        final Uri chosen = chosenFolder();
        final File external = GameActivity.resolveExternalRoot(this);
        if (chosen == null && !GameActivity.hasGameTree(external)) {
            copyAfterPick = true;
            pickFolder();
            return;
        }
        startOp(getString(R.string.op_copying));
        new Thread(() -> {
            final String err;
            if (chosen != null) {
                if (Storage.isGameTree(getContentResolver(), chosen)) {
                    err = Storage.syncFromTree(getContentResolver(), chosen, internal, throttledListener());
                } else {
                    err = getString(R.string.msg_cant_read_folder);
                }
            } else {
                err = Storage.syncTree(external, internal, throttledListener());
            }
            ui.post(() -> {
                if (err == null) storageSwitch.setChecked(false);
                finishOp(err == null ? getString(R.string.op_copy_done) : err);
            });
        }, "ut2004-copy").start();
    }

    private void doClearInternal() {
        if (opRunning) return;
        cancelCountdown(true);
        final File internal = GameActivity.internalRoot(this);
        if (!internal.exists()) {
            showMessage(getString(R.string.msg_no_internal_clear));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_clear_title)
                .setMessage(getString(R.string.dialog_clear_msg, internal.toString(), Storage.human(Storage.dirSize(internal))))
                .setPositiveButton(R.string.dialog_delete, (d, w) -> {
                    startOp(getString(R.string.op_clearing));
                    new Thread(() -> {
                        final String msg = Storage.deleteTree(internal)
                                ? getString(R.string.op_clear_done)
                                : getString(R.string.op_clear_partial);
                        ui.post(() -> finishOp(msg));
                    }, "ut2004-clear").start();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void doExportSettings() {
        if (opRunning) return;
        cancelCountdown(true);
        final File internal = GameActivity.internalRoot(this);
        final Uri chosen = chosenFolder();
        final File external = GameActivity.resolveExternalRoot(this);
        if (!GameActivity.hasGameTree(internal)) {
            showMessage(getString(R.string.msg_no_internal_export));
            return;
        }
        if (chosen == null && !GameActivity.hasGameTree(external)) {
            showMessage(getString(R.string.msg_choose_folder_first));
            return;
        }
        startOp(getString(R.string.op_exporting));
        new Thread(() -> {
            StringBuilder errors = new StringBuilder();
            int count;
            if (chosen != null) {
                count = Storage.exportToTree(getContentResolver(), chosen, internal, SETTINGS_AND_SAVES, errors);
            } else {
                count = 0;
                for (String path : SETTINGS_AND_SAVES) {
                    File src = new File(internal, path);
                    String err = null;
                    if (src.isDirectory()) {
                        err = Storage.syncTree(src, new File(external, path), null);
                    } else if (src.isFile()) {
                        err = Storage.copyFileInto(src, new File(external, path));
                    }
                    if (err != null) {
                        errors.append(path).append(": ").append(err).append('\n');
                    } else if (src.exists()) {
                        count++;
                    }
                }
            }
            final String result = errors.length() > 0
                    ? getString(R.string.op_export_errors, errors.toString())
                    : getString(R.string.op_export_done, count, chosen != null ? folderName(chosen) : external.toString());
            ui.post(() -> finishOp(result));
        }, "ut2004-export").start();
    }

    private Storage.Listener throttledListener() {
        return new Storage.Listener() {
            long lastMs = 0;

            @Override
            public void onProgress(long scanned, long total, long copied, String relPath) {
                long now = SystemClock.uptimeMillis();
                if (now - lastMs >= 150 || scanned >= total) {
                    lastMs = now;
                    final int pct = total > 0 ? (int) ((scanned * 100) / total) : 0;
                    final String text = getString(R.string.op_copied_progress, Storage.human(copied), relPath);
                    ui.post(() -> {
                        progressText.setText(text);
                        progressBar.setProgress(pct);
                    });
                }
            }
        };
    }

    private void startOp(String msg) {
        opRunning = true;
        setControlsEnabled(false);
        progressText.setVisibility(View.VISIBLE);
        progressText.setText(msg);
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setProgress(0);
    }

    private void finishOp(String msg) {
        opRunning = false;
        setControlsEnabled(true);
        progressBar.setVisibility(View.GONE);
        progressText.setVisibility(View.VISIBLE);
        progressText.setText(msg);
        refreshStatusAsync();
    }

    private void setControlsEnabled(boolean enabled) {
        startButton.setEnabled(enabled);
        pickButton.setEnabled(enabled);
        copyButton.setEnabled(enabled);
        clearButton.setEnabled(enabled);
        exportButton.setEnabled(enabled);
        storageSwitch.setEnabled(enabled);
    }

    private void refreshStatusAsync() {
        if (statusText == null) return;
        final Uri chosen = chosenFolder();
        new Thread(() -> {
            File internal = GameActivity.internalRoot(this);
            File external = GameActivity.resolveExternalRoot(this);
            long free = Storage.freeBytes(getFilesDir());
            boolean hasInt = GameActivity.hasGameTree(internal);
            boolean hasExt = GameActivity.hasGameTree(external);

            String chosenStr = chosen == null
                    ? getString(R.string.status_none)
                    : folderName(chosen) + (Storage.isGameTree(getContentResolver(), chosen) ? "" : getString(R.string.status_no_core));

            String extStr;
            if (hasExt) {
                extStr = Storage.human(Storage.dirSize(external)) + "  " + external;
            } else {
                extStr = hasAllFilesAccess()
                        ? getString(R.string.status_no_folder_at, external.toString())
                        : getString(R.string.status_needs_permission);
            }

            String intStr = hasInt
                    ? Storage.human(Storage.dirSize(internal)) + "  " + internal
                    : getString(R.string.status_none);

            final String summary = getString(R.string.status_format, Storage.human(free), intStr, chosenStr, extStr);
            ui.post(() -> statusText.setText(summary));
        }, "ut2004-status").start();
    }

    private void showMessage(String msg) {
        if (progressText != null) {
            progressBar.setVisibility(View.GONE);
            progressText.setVisibility(View.VISIBLE);
            progressText.setText(msg);
        }
        Log.i(TAG, msg);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
