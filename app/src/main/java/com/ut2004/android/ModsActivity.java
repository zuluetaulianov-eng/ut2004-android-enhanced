package com.ut2004.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Dedicated Safe Mods & Addons Manager screen.
 */
public class ModsActivity extends Activity {
    private static final int REQ_PICK_ZIP = 10;
    static final String PREF_MUTATORS = "activeMutators";

    private static final int COLOR_BG = 0xFF0E131B;
    private static final int COLOR_CARD = 0xFF171F2C;
    private static final int COLOR_CARD_BORDER = 0xFF283448;
    private static final int COLOR_ACCENT = 0xFF4FC3F7;
    private static final int COLOR_TITLE = 0xFFE8B44A;
    private static final int COLOR_TEXT = 0xFFECF1F8;
    private static final int COLOR_MUTED = 0xFF8C9AAD;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private File dataRoot;
    private TextView statusBanner;
    private LinearLayout managedContainer;
    private LinearLayout tcContainer;
    private LinearLayout mutatorContainer;
    private boolean busy = false;

    private SharedPreferences prefs() {
        return getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dataRoot = ModManager.resolveActiveDataRoot(this);
        buildUi();
        refreshAllAsync();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText(R.string.mods_title);
        title.setTextColor(COLOR_TITLE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(R.string.mods_subtitle);
        sub.setTextColor(COLOR_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(8));
        root.addView(sub);

        statusBanner = label(root, "", 12, COLOR_TITLE, 4);
        statusBanner.setGravity(Gravity.CENTER);

        if (dataRoot == null) {
            statusBanner.setText(R.string.mods_no_game);
            Button backBtn = mkButton(root, getString(R.string.mp_btn_back), false);
            backBtn.setOnClickListener(v -> finish());
            setContentView(scroll);
            return;
        }

        // Card 1: Install .zip Addon
        LinearLayout installCard = addCard(root, R.string.mods_section_install);
        label(installCard, getString(R.string.mods_install_hint), 11, COLOR_MUTED, 0);
        Button pickZipBtn = mkButton(installCard, getString(R.string.mods_btn_pick_zip), true);
        pickZipBtn.setOnClickListener(v -> pickZipFile());

        // Card 2: Managed Addons (Safe Uninstall)
        LinearLayout managedCard = addCard(root, R.string.mods_section_managed);
        managedContainer = new LinearLayout(this);
        managedContainer.setOrientation(LinearLayout.VERTICAL);
        managedCard.addView(managedContainer);

        // Card 3: Total Conversions (-mod=)
        LinearLayout tcCard = addCard(root, R.string.mods_section_tc);
        tcContainer = new LinearLayout(this);
        tcContainer.setOrientation(LinearLayout.VERTICAL);
        tcCard.addView(tcContainer);

        // Card 4: Mutators (.ucl)
        LinearLayout mutCard = addCard(root, R.string.mods_section_mutators);
        label(mutCard, getString(R.string.mods_mutators_hint), 11, COLOR_MUTED, 0);
        Button playMutBtn = mkButton(mutCard, getString(R.string.mods_btn_play_mutators), true);
        playMutBtn.setOnClickListener(v -> {
            String map = prefs().getString("mpHostMap", "DM-Rankin");
            String mode = prefs().getString("mpHostMode", "XGame.xDeathMatch");
            int bots = prefs().getInt("mpHostBots", 4);
            String url = map + "?Game=" + mode + "?NumBots=" + bots;
            Intent intent = MainActivity.buildGameIntent(this, prefs(), url);
            if (intent != null) startActivity(intent);
        });
        Button clearMutBtn = mkButton(mutCard, getString(R.string.mods_btn_clear_mutators), false);
        clearMutBtn.setOnClickListener(v -> {
            prefs().edit().putStringSet(PREF_MUTATORS, new HashSet<>()).apply();
            refreshAllAsync();
        });
        mutatorContainer = new LinearLayout(this);
        mutatorContainer.setOrientation(LinearLayout.VERTICAL);
        mutCard.addView(mutatorContainer);

        // Card 5: Maintenance & Integrity
        LinearLayout maintCard = addCard(root, R.string.mods_section_maintenance);
        Button cleanBtn = mkButton(maintCard, getString(R.string.mods_btn_clean_cache), false);
        cleanBtn.setOnClickListener(v -> runCleanup());

        Button backBtn = mkButton(root, getString(R.string.mp_btn_back), false);
        backBtn.setOnClickListener(v -> finish());

        setContentView(scroll);
    }

    private void pickZipFile() {
        if (busy || dataRoot == null) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQ_PICK_ZIP);
        } catch (Exception e) {
            Toast.makeText(this, R.string.msg_no_picker, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_ZIP || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri zipUri = data.getData();
        final String displayName = queryDisplayName(zipUri);
        busy = true;
        statusBanner.setText(R.string.mods_installing);
        new Thread(() -> {
            final ModManager.InstallResult res = ModManager.installZipAddon(this, dataRoot, zipUri, displayName);
            ui.post(() -> {
                busy = false;
                if (isFinishing() || isDestroyed()) return;
                String msg;
                if (res.error != null) {
                    msg = getString(R.string.mods_install_err, res.error);
                } else if (res.installedFiles == 0) {
                    msg = getString(R.string.mods_install_empty);
                } else if (res.skippedFiles > 0) {
                    msg = getString(R.string.mods_install_warn, res.name, res.installedFiles, Storage.human(res.totalBytes), res.skippedFiles);
                } else {
                    msg = getString(R.string.mods_install_ok, res.name, res.installedFiles, Storage.human(res.totalBytes));
                }
                statusBanner.setText(msg);
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                refreshAllAsync();
            });
        }, "ut2004-mod-install").start();
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception ignored) {
        }
        return "Addon";
    }

    private void refreshAllAsync() {
        if (dataRoot == null) return;
        new Thread(() -> {
            final List<ModManager.InstalledAddon> addons = ModManager.listManagedAddons(this);
            final List<ModManager.TotalConversion> tcs = ModManager.listTotalConversions(dataRoot);
            final List<ModManager.MutatorInfo> mutators = ModManager.scanMutators(dataRoot);
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                renderManagedAddons(addons);
                renderTotalConversions(tcs);
                renderMutators(mutators);
            });
        }, "ut2004-mod-scan").start();
    }

    private void renderManagedAddons(List<ModManager.InstalledAddon> addons) {
        managedContainer.removeAllViews();
        if (addons.isEmpty()) {
            label(managedContainer, getString(R.string.mods_no_managed), 12, COLOR_MUTED, 2);
            return;
        }
        for (final ModManager.InstalledAddon a : addons) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            TextView tv = new TextView(this);
            tv.setText(a.name + "  (" + a.files.size() + " • " + Storage.human(a.totalBytes) + ")");
            tv.setTextColor(COLOR_TEXT);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button del = mkInlineButton("✕", false);
            del.setOnClickListener(v -> confirmUninstallAddon(a));
            row.addView(del, new LinearLayout.LayoutParams(dp(44), dp(38)));
            managedContainer.addView(row);
        }
    }

    private void confirmUninstallAddon(final ModManager.InstalledAddon addon) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.mods_uninstall_title)
                .setMessage(getString(R.string.mods_uninstall_msg, addon.name, addon.files.size(), Storage.human(addon.totalBytes)))
                .setPositiveButton(R.string.dialog_delete, (d, w) -> {
                    busy = true;
                    new Thread(() -> {
                        ModManager.uninstallAddon(this, dataRoot, addon);
                        ui.post(() -> {
                            busy = false;
                            if (isFinishing() || isDestroyed()) return;
                            String msg = getString(R.string.mods_uninstalled, addon.name);
                            statusBanner.setText(msg);
                            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                            refreshAllAsync();
                        });
                    }, "ut2004-mod-uninstall").start();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void renderTotalConversions(List<ModManager.TotalConversion> tcs) {
        tcContainer.removeAllViews();
        if (tcs.isEmpty()) {
            label(tcContainer, getString(R.string.mods_no_tc), 12, COLOR_MUTED, 2);
            return;
        }
        for (final ModManager.TotalConversion tc : tcs) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            TextView tv = new TextView(this);
            tv.setText(tc.title + " (" + Storage.human(tc.sizeBytes) + ")");
            tv.setTextColor(COLOR_TEXT);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button launch = mkInlineButton(getString(R.string.mods_btn_launch_mod), true);
            launch.setOnClickListener(v -> {
                Intent intent = MainActivity.buildGameIntent(this, prefs(), "-mod=" + tc.folderName);
                if (intent != null) startActivity(intent);
            });
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(76), dp(38));
            lLp.rightMargin = dp(6);
            row.addView(launch, lLp);

            Button del = mkInlineButton("✕", false);
            del.setOnClickListener(v -> confirmDeleteTc(tc));
            row.addView(del, new LinearLayout.LayoutParams(dp(42), dp(38)));
            tcContainer.addView(row);
        }
    }

    private void confirmDeleteTc(final ModManager.TotalConversion tc) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.mods_delete_tc_title)
                .setMessage(getString(R.string.mods_delete_tc_msg, tc.folderName, Storage.human(tc.sizeBytes)))
                .setPositiveButton(R.string.dialog_delete, (d, w) -> {
                    new Thread(() -> {
                        Storage.deleteTree(new File(dataRoot, tc.folderName));
                        ModManager.cleanAndVerify(dataRoot);
                        ui.post(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(this, getString(R.string.mods_deleted_tc, tc.title), Toast.LENGTH_SHORT).show();
                            refreshAllAsync();
                        });
                    }, "ut2004-tc-delete").start();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void renderMutators(List<ModManager.MutatorInfo> mutators) {
        mutatorContainer.removeAllViews();
        if (mutators.isEmpty()) {
            label(mutatorContainer, getString(R.string.mods_no_mutators), 12, COLOR_MUTED, 4);
            return;
        }
        final Set<String> active = new HashSet<>(prefs().getStringSet(PREF_MUTATORS, new HashSet<>()));
        for (final ModManager.MutatorInfo m : mutators) {
            CheckBox cb = new CheckBox(this);
            cb.setText(m.friendlyName);
            cb.setTextColor(COLOR_TEXT);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            cb.setChecked(active.contains(m.className));
            cb.setOnCheckedChangeListener((btn, checked) -> {
                Set<String> updated = new HashSet<>(prefs().getStringSet(PREF_MUTATORS, new HashSet<>()));
                if (checked) updated.add(m.className);
                else updated.remove(m.className);
                prefs().edit().putStringSet(PREF_MUTATORS, updated).apply();
            });
            mutatorContainer.addView(cb);
        }
    }

    private void runCleanup() {
        if (busy || dataRoot == null) return;
        busy = true;
        new Thread(() -> {
            final ModManager.CleanupReport rep = ModManager.cleanAndVerify(dataRoot);
            ui.post(() -> {
                busy = false;
                if (isFinishing() || isDestroyed()) return;
                StringBuilder details = new StringBuilder();
                if (rep.characterReset) {
                    details.append(getString(R.string.mods_char_reset)).append(' ');
                }
                if (rep.orphanServerPackages > 0) {
                    details.append(getString(R.string.mods_orphan_pkgs, rep.orphanServerPackages));
                }
                if (details.length() == 0) {
                    details.append(getString(R.string.mods_integrity_ok));
                }
                String msg = getString(R.string.mods_clean_done, rep.cacheDeleted, details.toString().trim());
                statusBanner.setText(msg);
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            });
        }, "ut2004-mod-clean").start();
    }

    private LinearLayout addCard(LinearLayout parent, int titleRes) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setStroke(dp(1), COLOR_CARD_BORDER);
        bg.setCornerRadius(dp(12));
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        parent.addView(card, lp);

        TextView header = new TextView(this);
        header.setText(titleRes);
        header.setTextColor(COLOR_ACCENT);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        header.setPadding(0, 0, 0, dp(6));
        card.addView(header);
        return card;
    }

    private Button mkButton(LinearLayout parent, String text, boolean primary) {
        Button b = mkInlineButton(text, primary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.topMargin = dp(6);
        parent.addView(b, lp);
        return b;
    }

    private Button mkInlineButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        if (primary) {
            b.setTextColor(0xFF0A0F17);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            bg.setColor(COLOR_TITLE);
        } else {
            b.setTextColor(COLOR_TEXT);
            bg.setColor(0xFF233044);
            bg.setStroke(dp(1), 0xFF344763);
        }
        b.setBackground(bg);
        return b;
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

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
