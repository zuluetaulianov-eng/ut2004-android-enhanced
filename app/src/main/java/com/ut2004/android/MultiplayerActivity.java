package com.ut2004.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dedicated Multiplayer & LAN screen (keeps MainActivity clean and uncluttered).
 * Supports player name, local Wi-Fi IP detection, direct IP:Port join, saved favorites,
 * UDP LAN broadcast discovery, and quick LAN Listen-Server hosting.
 */
public class MultiplayerActivity extends Activity {
    private static final String TAG = "UT2004";
    private static final String PREF_FAVORITES = "mpFavorites";
    private static final String PREF_LAST_IP = "mpLastIp";
    private static final String PREF_HOST_MAP = "mpHostMap";
    private static final String PREF_HOST_MODE = "mpHostMode";
    private static final String PREF_HOST_BOTS = "mpHostBots";

    private static final int COLOR_BG = 0xFF0E131B;
    private static final int COLOR_CARD = 0xFF171F2C;
    private static final int COLOR_CARD_BORDER = 0xFF283448;
    private static final int COLOR_ACCENT = 0xFF4FC3F7;
    private static final int COLOR_TITLE = 0xFFE8B44A;
    private static final int COLOR_TEXT = 0xFFECF1F8;
    private static final int COLOR_LABEL = 0xFFB8C4D4;
    private static final int COLOR_MUTED = 0xFF8C9AAD;

    private static final String[][] GAME_MODES = {
            {"XGame.xDeathMatch", "Deathmatch", "DM-Rankin"},
            {"XGame.xTeamGame", "Team Deathmatch", "DM-Deck17"},
            {"XGame.xCTFGame", "Capture the Flag", "CTF-FaceClassic"},
            {"Onslaught.ONSOnslaughtGame", "Onslaught (Vehicles)", "ONS-Torlan"},
            {"XGame.xBombingRun", "Bombing Run", "BR-Anubis"},
            {"SkaarjPack.Invasion", "Invasion (Co-op)", "DM-Antalus"}
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView ipText;
    private TextView hostHintText;
    private TextView lanStatusText;
    private LinearLayout favContainer;
    private LinearLayout lanContainer;
    private EditText ipField;
    private EditText mapField;
    private boolean scanning = false;

    private SharedPreferences prefs() {
        return getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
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

        // Header
        TextView title = new TextView(this);
        title.setText(R.string.mp_title);
        title.setTextColor(COLOR_TITLE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(R.string.mp_subtitle);
        sub.setTextColor(COLOR_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(10));
        root.addView(sub);

        // Card 1: Player Identity & Local IP
        LinearLayout idCard = addCard(root, R.string.mp_section_identity);
        label(idCard, getString(R.string.mp_player_name), 13, COLOR_LABEL, 2);
        EditText nameField = new EditText(this);
        nameField.setSingleLine(true);
        nameField.setTextColor(COLOR_TEXT);
        nameField.setHintTextColor(COLOR_MUTED);
        nameField.setHint("Player");
        nameField.setText(prefs().getString(GraphicsConfig.PREF_PLAYER_NAME, ""));
        nameField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                prefs().edit().putString(GraphicsConfig.PREF_PLAYER_NAME, s.toString().trim()).apply();
            }
        });
        idCard.addView(nameField, wide(ViewGroup.LayoutParams.WRAP_CONTENT));

        ipText = label(idCard, "", 13, COLOR_ACCENT, 8);
        Button refreshIpBtn = mkButton(idCard, getString(R.string.mp_btn_refresh_ip), false);
        refreshIpBtn.setOnClickListener(v -> refreshLocalIp());

        // Card 2: Direct Connect & Favorites
        LinearLayout joinCard = addCard(root, R.string.mp_section_join);
        ipField = new EditText(this);
        ipField.setSingleLine(true);
        ipField.setTextColor(COLOR_TEXT);
        ipField.setHintTextColor(COLOR_MUTED);
        ipField.setHint(R.string.mp_ip_hint);
        ipField.setText(prefs().getString(PREF_LAST_IP, ""));
        joinCard.addView(ipField, wide(ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout joinBtns = new LinearLayout(this);
        joinBtns.setOrientation(LinearLayout.HORIZONTAL);
        Button connectBtn = mkInlineButton(getString(R.string.mp_btn_connect), true);
        connectBtn.setOnClickListener(v -> {
            String addr = ipField.getText().toString().trim();
            if (addr.isEmpty()) {
                Toast.makeText(this, R.string.mp_invalid_ip, Toast.LENGTH_SHORT).show();
                return;
            }
            prefs().edit().putString(PREF_LAST_IP, addr).apply();
            launchWithUrl(addr);
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        cLp.rightMargin = dp(6);
        joinBtns.addView(connectBtn, cLp);

        Button saveFavBtn = mkInlineButton(getString(R.string.mp_btn_save_fav), false);
        saveFavBtn.setOnClickListener(v -> promptSaveFavorite());
        joinBtns.addView(saveFavBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));
        joinCard.addView(joinBtns, wide(ViewGroup.LayoutParams.WRAP_CONTENT));

        label(joinCard, getString(R.string.mp_favorites_title), 13, COLOR_LABEL, 12);
        favContainer = new LinearLayout(this);
        favContainer.setOrientation(LinearLayout.VERTICAL);
        joinCard.addView(favContainer);
        renderFavorites();

        // Card 3: LAN Scanner
        LinearLayout lanCard = addCard(root, R.string.mp_section_lan);
        Button scanBtn = mkButton(lanCard, getString(R.string.mp_btn_scan_lan), false);
        scanBtn.setOnClickListener(v -> startLanScan());
        lanStatusText = label(lanCard, "", 12, COLOR_MUTED, 6);
        lanContainer = new LinearLayout(this);
        lanContainer.setOrientation(LinearLayout.VERTICAL);
        lanCard.addView(lanContainer);

        // Card 4: Quick LAN Host
        LinearLayout hostCard = addCard(root, R.string.mp_section_host);
        label(hostCard, getString(R.string.mp_mode_label), 13, COLOR_LABEL, 2);
        String savedMode = prefs().getString(PREF_HOST_MODE, GAME_MODES[0][0]);
        RadioGroup modeGroup = new RadioGroup(this);
        int mChecked = -1;
        for (String[] m : GAME_MODES) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(m[1]);
            rb.setTextColor(COLOR_TEXT);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rb.setTag(m);
            modeGroup.addView(rb);
            if (m[0].equals(savedMode)) mChecked = rb.getId();
        }
        if (mChecked != -1) modeGroup.check(mChecked);
        hostCard.addView(modeGroup);

        label(hostCard, getString(R.string.mp_map_label), 13, COLOR_LABEL, 8);
        mapField = new EditText(this);
        mapField.setSingleLine(true);
        mapField.setTextColor(COLOR_TEXT);
        mapField.setText(prefs().getString(PREF_HOST_MAP, GAME_MODES[0][2]));
        hostCard.addView(mapField, wide(ViewGroup.LayoutParams.WRAP_CONTENT));

        modeGroup.setOnCheckedChangeListener((g, id) -> {
            View v = g.findViewById(id);
            if (v != null && v.getTag() instanceof String[]) {
                String[] m = (String[]) v.getTag();
                prefs().edit().putString(PREF_HOST_MODE, m[0]).apply();
                mapField.setText(m[2]);
            }
        });

        int savedBots = prefs().getInt(PREF_HOST_BOTS, 4);
        final TextView botsLabel = label(hostCard, getString(R.string.mp_bots_label, savedBots), 13, COLOR_LABEL, 10);
        SeekBar botsBar = new SeekBar(this);
        botsBar.setMax(15);
        botsBar.setProgress(savedBots);
        botsBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                botsLabel.setText(getString(R.string.mp_bots_label, p));
                if (fromUser) prefs().edit().putInt(PREF_HOST_BOTS, p).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        hostCard.addView(botsBar, wide(ViewGroup.LayoutParams.WRAP_CONTENT));

        Button hostBtn = mkButton(hostCard, getString(R.string.mp_btn_host), true);
        hostBtn.setOnClickListener(v -> {
            String map = mapField.getText().toString().trim();
            if (map.isEmpty()) map = "DM-Rankin";
            String mode = prefs().getString(PREF_HOST_MODE, GAME_MODES[0][0]);
            int bots = botsBar.getProgress();
            prefs().edit().putString(PREF_HOST_MAP, map).apply();
            String url = map + "?Game=" + mode + "?NumBots=" + bots + "?Listen";
            launchWithUrl(url);
        });
        hostHintText = label(hostCard, "", 11, COLOR_MUTED, 6);

        Button backBtn = mkButton(root, getString(R.string.mp_btn_back), false);
        backBtn.setOnClickListener(v -> finish());

        setContentView(scroll);
        refreshLocalIp();
    }

    private void refreshLocalIp() {
        String ip = detectLocalIpv4();
        if (ip != null) {
            ipText.setText(getString(R.string.mp_local_ip, ip));
            hostHintText.setText(getString(R.string.mp_host_hint, ip));
        } else {
            ipText.setText(R.string.mp_no_wifi);
            hostHintText.setText(getString(R.string.mp_host_hint, "192.168.x.x"));
        }
    }

    private static String detectLocalIpv4() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            if (ifaces == null) return null;
            for (NetworkInterface nif : Collections.list(ifaces)) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                String name = nif.getName() != null ? nif.getName().toLowerCase() : "";
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String host = addr.getHostAddress();
                        if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) {
                            return host;
                        }
                        if (fallback == null) fallback = host;
                    }
                }
            }
        } catch (Throwable th) {
            Log.w(TAG, "local IP detection failed", th);
        }
        return fallback;
    }

    private void promptSaveFavorite() {
        final String addr = ipField.getText().toString().trim();
        if (addr.isEmpty()) {
            Toast.makeText(this, R.string.mp_invalid_ip, Toast.LENGTH_SHORT).show();
            return;
        }
        final EditText labelInput = new EditText(this);
        labelInput.setHint(R.string.mp_fav_name_hint);
        labelInput.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(R.string.mp_fav_dialog_title)
                .setView(labelInput)
                .setPositiveButton(R.string.hud_save, (d, w) -> {
                    String name = labelInput.getText().toString().trim().replace("|", "").replace("\n", "");
                    if (name.isEmpty()) name = addr;
                    List<String[]> favs = loadFavorites();
                    favs.add(new String[]{name, addr});
                    saveFavorites(favs);
                    renderFavorites();
                    Toast.makeText(this, R.string.mp_fav_saved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private List<String[]> loadFavorites() {
        List<String[]> list = new ArrayList<>();
        String raw = prefs().getString(PREF_FAVORITES, "");
        if (raw == null || raw.trim().isEmpty()) return list;
        for (String line : raw.split("\n")) {
            int sep = line.indexOf('|');
            if (sep > 0 && sep < line.length() - 1) {
                list.add(new String[]{line.substring(0, sep), line.substring(sep + 1)});
            }
        }
        return list;
    }

    private void saveFavorites(List<String[]> favs) {
        StringBuilder sb = new StringBuilder();
        for (String[] f : favs) {
            sb.append(f[0]).append('|').append(f[1]).append('\n');
        }
        prefs().edit().putString(PREF_FAVORITES, sb.toString()).apply();
    }

    private void renderFavorites() {
        favContainer.removeAllViews();
        final List<String[]> favs = loadFavorites();
        if (favs.isEmpty()) {
            label(favContainer, getString(R.string.mp_no_favorites), 12, COLOR_MUTED, 2);
            return;
        }
        for (int i = 0; i < favs.size(); i++) {
            final int idx = i;
            final String[] f = favs.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            Button join = mkInlineButton(f[0] + " (" + f[1] + ")", false);
            join.setOnClickListener(v -> launchWithUrl(f[1]));
            LinearLayout.LayoutParams jLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            jLp.rightMargin = dp(6);
            row.addView(join, jLp);

            Button del = mkInlineButton("✕", false);
            del.setOnClickListener(v -> {
                favs.remove(idx);
                saveFavorites(favs);
                renderFavorites();
            });
            row.addView(del, new LinearLayout.LayoutParams(dp(44), dp(42)));
            favContainer.addView(row);
        }
    }

    private void startLanScan() {
        if (scanning) return;
        scanning = true;
        lanStatusText.setText(R.string.mp_scanning);
        lanContainer.removeAllViews();

        new Thread(() -> {
            final Map<String, String> found = new LinkedHashMap<>();
            // UT2004 UdpServerQuery basic status packet (0x80 0x00 0x00 0x00 0x00)
            byte[] query = new byte[]{(byte) 0x80, 0x00, 0x00, 0x00, 0x00};
            int[] ports = {7778, 10777, 11777};
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setBroadcast(true);
                sock.setSoTimeout(350);
                InetAddress bcast = InetAddress.getByName("255.255.255.255");
                for (int p : ports) {
                    try {
                        sock.send(new DatagramPacket(query, query.length, bcast, p));
                    } catch (Throwable ignored) {}
                }
                long deadline = System.currentTimeMillis() + 1500L;
                byte[] buf = new byte[1024];
                while (System.currentTimeMillis() < deadline) {
                    try {
                        DatagramPacket resp = new DatagramPacket(buf, buf.length);
                        sock.receive(resp);
                        String ip = resp.getAddress().getHostAddress();
                        if (ip != null && !found.containsKey(ip)) {
                            found.put(ip, ip + ":7777");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable th) {
                Log.w(TAG, "LAN scan error", th);
            }
            ui.post(() -> {
                scanning = false;
                if (isFinishing() || isDestroyed()) return;
                lanContainer.removeAllViews();
                if (found.isEmpty()) {
                    lanStatusText.setText(R.string.mp_lan_none);
                } else {
                    lanStatusText.setText(getString(R.string.mp_lan_found, found.size()));
                    for (final String target : found.values()) {
                        Button b = mkButton(lanContainer, "LAN  •  " + target, true);
                        b.setOnClickListener(v -> launchWithUrl(target));
                    }
                }
            });
        }, "ut2004-lan-scan").start();
    }

    private void launchWithUrl(String travelUrl) {
        Intent intent = MainActivity.buildGameIntent(this, prefs(), travelUrl);
        if (intent == null) {
            boolean useExt = prefs().getBoolean("runFromExternal", !GameActivity.hasGameTree(GameActivity.internalRoot(this)));
            String msg = useExt
                    ? getString(R.string.msg_no_external_game, GameActivity.resolveExternalRoot(this).toString())
                    : getString(R.string.msg_no_internal_game);
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(intent);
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
        parent.addView(b, wide(dp(46)));
        return b;
    }

    private Button mkInlineButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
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

    private LinearLayout.LayoutParams wide(int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = dp(6);
        return lp;
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
