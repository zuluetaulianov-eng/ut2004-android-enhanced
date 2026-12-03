package com.ut2004.android;

import android.content.Context;
import android.graphics.RectF;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Properties;

/**
 * Cross-process persistent layout and preferences for the touch HUD overlay.
 * Positions are stored normalized (0..1) inside the screen safe-area rectangle
 * and button sizes are computed from physical dp clamped to screen height, so
 * controls stay ergonomic and never clip on any phone or tablet aspect ratio.
 */
final class HudLayout {
    private static final String FILE_NAME = "hud_layout.properties";
    private static final String TAG = "UT2004";

    static final String PRESET_2_THUMB = "2thumb";
    static final String PRESET_3_FINGER = "3finger";
    static final String PRESET_4_FINGER = "4finger";

    static final int CROSSHAIR_OFF = 0;
    static final int CROSSHAIR_DOT = 1;
    static final int CROSSHAIR_CROSS = 2;
    static final int CROSSHAIR_CROSS_DOT = 3;
    static final int CROSSHAIR_CIRCLE = 4;

    static final int MOVE_STYLE_FLOATING_FAST = 0;
    static final int MOVE_STYLE_FIXED_JOYSTICK = 1;
    static final int MOVE_STYLE_FLOATING_JOYSTICK = 2;

    enum ButtonId {
        MENU("MENU", "touch_overlay/menu.png", 0.05f, 0.08f, 0.70f, false, false),
        NEXT("WPN", "touch_overlay/next-weapon.png", 0.93f, 0.22f, 0.90f, false, false),
        FIRE("FIRE", "touch_overlay/fire.png", 0.90f, 0.56f, 1.12f, false, false),
        FIRE_LEFT("FIRE", "touch_overlay/fire.png", 0.12f, 0.26f, 1.05f, false, true),
        ALTFIRE("ALT", "touch_overlay/alternate-fire.png", 0.78f, 0.68f, 0.98f, false, false),
        JUMP("JUMP", "touch_overlay/jump.png", 0.90f, 0.84f, 0.96f, false, false),
        DODGE("DODGE", null, 0.77f, 0.87f, 0.88f, false, false),
        CROUCH("CROUCH", "touch_overlay/crouch.png", 0.66f, 0.88f, 0.82f, false, false),
        PREV("PREV", null, 0.84f, 0.12f, 0.68f, true, false),
        BEST("BEST", null, 0.76f, 0.12f, 0.68f, true, false),
        USE("USE", null, 0.93f, 0.37f, 0.74f, true, false),
        SCORES("TAB", null, 0.13f, 0.08f, 0.64f, true, false),
        CAM("3P", null, 0.21f, 0.08f, 0.64f, true, false),
        DRIVE("DRV", null, 0.29f, 0.08f, 0.64f, true, false),
        CHEATS("CMD", null, 0.37f, 0.08f, 0.64f, false, false);

        final String label;
        final String iconAsset;
        final float defX;
        final float defY;
        final float radiusMul;
        final boolean optional;
        final boolean leftFire;

        ButtonId(String label, String iconAsset, float defX, float defY, float radiusMul, boolean optional, boolean leftFire) {
            this.label = label;
            this.iconAsset = iconAsset;
            this.defX = defX;
            this.defY = defY;
            this.radiusMul = radiusMul;
            this.optional = optional;
            this.leftFire = leftFire;
        }
    }

    static final class ButtonPos {
        float nx;
        float ny;

        ButtonPos(float nx, float ny) {
            this.nx = nx;
            this.ny = ny;
        }
    }

    final EnumMap<ButtonId, ButtonPos> positions = new EnumMap<>(ButtonId.class);
    String preset = PRESET_2_THUMB;
    float scale = 1.0f;
    float opacity = 0.55f;
    boolean showExtraButtons = true;
    boolean showLeftFire = false;
    boolean showCheatButton = false;
    boolean aimOnFire = true;
    boolean rightFireAssist = true;
    float lookSensitivity = 1.0f;
    float lookSensitivityY = 0.70f;
    float lookAcceleration = 0.45f;
    boolean toggleCrouch = false;
    boolean menuTrackpadDefault = true;
    int crosshairStyle = CROSSHAIR_OFF;
    int crosshairColor = 0xFF00E676;
    float crosshairSize = 1.0f;
    int moveStyle = MOVE_STYLE_FIXED_JOYSTICK;
    float joyX = 0.14f;
    float joyY = 0.76f;

    HudLayout() {
        applyPreset(PRESET_2_THUMB);
    }

    void applyPreset(String presetName) {
        this.preset = presetName;
        positions.clear();
        for (ButtonId id : ButtonId.values()) {
            positions.put(id, new ButtonPos(id.defX, id.defY));
        }
        scale = 1.0f;
        opacity = 0.55f;
        showExtraButtons = true;
        joyX = 0.14f;
        joyY = 0.76f;

        if (PRESET_3_FINGER.equals(presetName)) {
            showLeftFire = true;
            rightFireAssist = false;
            // Left index fires from top-left; right thumb has wide aim area + arc buttons
            positions.put(ButtonId.FIRE_LEFT, new ButtonPos(0.11f, 0.24f));
            positions.put(ButtonId.FIRE, new ButtonPos(0.92f, 0.56f));
            positions.put(ButtonId.ALTFIRE, new ButtonPos(0.82f, 0.68f));
            positions.put(ButtonId.JUMP, new ButtonPos(0.91f, 0.83f));
            positions.put(ButtonId.DODGE, new ButtonPos(0.79f, 0.87f));
            positions.put(ButtonId.CROUCH, new ButtonPos(0.68f, 0.88f));
            positions.put(ButtonId.NEXT, new ButtonPos(0.93f, 0.22f));
            positions.put(ButtonId.PREV, new ButtonPos(0.84f, 0.12f));
            positions.put(ButtonId.BEST, new ButtonPos(0.76f, 0.12f));
            positions.put(ButtonId.USE, new ButtonPos(0.93f, 0.37f));
        } else if (PRESET_4_FINGER.equals(presetName)) {
            showLeftFire = true;
            rightFireAssist = false;
            // Top-left: Fire + AltFire (left index); Top-right: Jump + Dodge (right index)
            positions.put(ButtonId.MENU, new ButtonPos(0.42f, 0.08f));
            positions.put(ButtonId.SCORES, new ButtonPos(0.50f, 0.08f));
            positions.put(ButtonId.CAM, new ButtonPos(0.58f, 0.08f));
            positions.put(ButtonId.FIRE_LEFT, new ButtonPos(0.10f, 0.22f));
            positions.put(ButtonId.ALTFIRE, new ButtonPos(0.21f, 0.22f));
            positions.put(ButtonId.JUMP, new ButtonPos(0.90f, 0.22f));
            positions.put(ButtonId.DODGE, new ButtonPos(0.79f, 0.22f));
            // Bottom-right secondary utility arc
            positions.put(ButtonId.FIRE, new ButtonPos(0.92f, 0.62f));
            positions.put(ButtonId.CROUCH, new ButtonPos(0.91f, 0.86f));
            positions.put(ButtonId.NEXT, new ButtonPos(0.80f, 0.86f));
            positions.put(ButtonId.PREV, new ButtonPos(0.70f, 0.86f));
            positions.put(ButtonId.USE, new ButtonPos(0.80f, 0.66f));
            positions.put(ButtonId.BEST, new ButtonPos(0.70f, 0.66f));
        } else {
            // 2-Thumb classic ergonomic arc
            showLeftFire = false;
            rightFireAssist = true;
        }
    }

    boolean isVisible(ButtonId id) {
        if (id == ButtonId.CHEATS) return showCheatButton;
        if (id.leftFire) return showLeftFire;
        return !id.optional || showExtraButtons;
    }

    /**
     * Computes button radius using physical dp clamped proportionally to safe screen height,
     * ensuring consistent ergonomics on compact phones, tall 21:9 phones, and tablets.
     */
    float buttonRadius(RectF safeRect, float density, ButtonId id) {
        float safeH = Math.max(200f, safeRect.height());
        float dpBase = 27.0f * density;
        float minR = safeH * 0.058f;
        float maxR = safeH * 0.108f;
        float base = clamp(dpBase, minR, maxR) * scale;
        return base * id.radiusMul;
    }

    float centerX(RectF safeRect, float density, ButtonId id) {
        ButtonPos p = positions.get(id);
        float nx = p != null ? p.nx : id.defX;
        float r = buttonRadius(safeRect, density, id);
        float raw = safeRect.left + nx * safeRect.width();
        return clamp(raw, safeRect.left + r + 4f, safeRect.right - r - 4f);
    }

    float centerY(RectF safeRect, float density, ButtonId id) {
        ButtonPos p = positions.get(id);
        float ny = p != null ? p.ny : id.defY;
        float r = buttonRadius(safeRect, density, id);
        float raw = safeRect.top + ny * safeRect.height();
        return clamp(raw, safeRect.top + r + 4f, safeRect.bottom - r - 4f);
    }

    void setCenter(ButtonId id, float x, float y, RectF safeRect) {
        if (safeRect.width() <= 0 || safeRect.height() <= 0) return;
        float nx = clamp((x - safeRect.left) / safeRect.width(), 0.02f, 0.98f);
        float ny = clamp((y - safeRect.top) / safeRect.height(), 0.03f, 0.97f);
        positions.put(id, new ButtonPos(nx, ny));
    }

    float joystickRadius(RectF safeRect, float density) {
        float safeH = Math.max(200f, safeRect.height());
        float dpBase = 48.0f * density;
        return clamp(dpBase, safeH * 0.125f, safeH * 0.21f) * scale;
    }

    float joyCenterX(RectF safeRect, float density) {
        float r = joystickRadius(safeRect, density);
        float raw = safeRect.left + joyX * safeRect.width();
        return clamp(raw, safeRect.left + r + 6f, safeRect.left + safeRect.width() * 0.48f - r);
    }

    float joyCenterY(RectF safeRect, float density) {
        float r = joystickRadius(safeRect, density);
        float raw = safeRect.top + joyY * safeRect.height();
        return clamp(raw, safeRect.top + r + 6f, safeRect.bottom - r - 6f);
    }

    void setJoyCenter(float x, float y, RectF safeRect) {
        if (safeRect.width() <= 0 || safeRect.height() <= 0) return;
        joyX = clamp((x - safeRect.left) / safeRect.width(), 0.04f, 0.45f);
        joyY = clamp((y - safeRect.top) / safeRect.height(), 0.15f, 0.92f);
    }

    static HudLayout load(Context context) {
        HudLayout layout = new HudLayout();
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.isFile()) {
            return layout;
        }
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            props.load(in);
            String savedPreset = props.getProperty("preset", PRESET_2_THUMB);
            layout.applyPreset(savedPreset);
            layout.scale = clamp(parseFloat(props.getProperty("scale"), 1.0f), 0.65f, 1.55f);
            layout.opacity = clamp(parseFloat(props.getProperty("opacity"), 0.55f), 0.15f, 1.0f);
            layout.showExtraButtons = Boolean.parseBoolean(props.getProperty("showExtraButtons", "true"));
            layout.showLeftFire = Boolean.parseBoolean(props.getProperty("showLeftFire", Boolean.toString(layout.showLeftFire)));
            layout.showCheatButton = Boolean.parseBoolean(props.getProperty("showCheatButton", "false"));
            layout.aimOnFire = Boolean.parseBoolean(props.getProperty("aimOnFire", "true"));
            layout.rightFireAssist = Boolean.parseBoolean(props.getProperty("rightFireAssist", Boolean.toString(layout.rightFireAssist)));
            layout.lookSensitivity = clamp(parseFloat(props.getProperty("lookSensitivity"), 1.0f), 0.3f, 3.0f);
            layout.lookSensitivityY = clamp(parseFloat(props.getProperty("lookSensitivityY"), 0.70f), 0.2f, 2.0f);
            layout.lookAcceleration = clamp(parseFloat(props.getProperty("lookAcceleration"), 0.45f), 0.0f, 1.5f);
            layout.toggleCrouch = Boolean.parseBoolean(props.getProperty("toggleCrouch", "false"));
            layout.menuTrackpadDefault = Boolean.parseBoolean(props.getProperty("menuTrackpadDefault", "true"));
            layout.crosshairStyle = parseInt(props.getProperty("crosshairStyle"), CROSSHAIR_OFF);
            layout.crosshairColor = parseInt(props.getProperty("crosshairColor"), 0xFF00E676);
            layout.crosshairSize = clamp(parseFloat(props.getProperty("crosshairSize"), 1.0f), 0.5f, 2.0f);
            layout.moveStyle = parseInt(props.getProperty("moveStyle"), MOVE_STYLE_FIXED_JOYSTICK);
            layout.joyX = clamp(parseFloat(props.getProperty("joyX"), 0.14f), 0.04f, 0.45f);
            layout.joyY = clamp(parseFloat(props.getProperty("joyY"), 0.76f), 0.15f, 0.92f);
            for (ButtonId id : ButtonId.values()) {
                ButtonPos def = layout.positions.get(id);
                float defX = def != null ? def.nx : id.defX;
                float defY = def != null ? def.ny : id.defY;
                float nx = clamp(parseFloat(props.getProperty(id.name() + ".x"), defX), 0.02f, 0.98f);
                float ny = clamp(parseFloat(props.getProperty(id.name() + ".y"), defY), 0.03f, 0.97f);
                layout.positions.put(id, new ButtonPos(nx, ny));
            }
        } catch (Throwable th) {
            Log.w(TAG, "failed to load hud layout", th);
        }
        return layout;
    }

    void save(Context context) {
        Properties props = new Properties();
        props.setProperty("preset", preset);
        props.setProperty("scale", String.format(Locale.US, "%.3f", scale));
        props.setProperty("opacity", String.format(Locale.US, "%.3f", opacity));
        props.setProperty("showExtraButtons", Boolean.toString(showExtraButtons));
        props.setProperty("showLeftFire", Boolean.toString(showLeftFire));
        props.setProperty("showCheatButton", Boolean.toString(showCheatButton));
        props.setProperty("aimOnFire", Boolean.toString(aimOnFire));
        props.setProperty("rightFireAssist", Boolean.toString(rightFireAssist));
        props.setProperty("lookSensitivity", String.format(Locale.US, "%.3f", lookSensitivity));
        props.setProperty("lookSensitivityY", String.format(Locale.US, "%.3f", lookSensitivityY));
        props.setProperty("lookAcceleration", String.format(Locale.US, "%.3f", lookAcceleration));
        props.setProperty("toggleCrouch", Boolean.toString(toggleCrouch));
        props.setProperty("menuTrackpadDefault", Boolean.toString(menuTrackpadDefault));
        props.setProperty("crosshairStyle", Integer.toString(crosshairStyle));
        props.setProperty("crosshairColor", Integer.toString(crosshairColor));
        props.setProperty("crosshairSize", String.format(Locale.US, "%.2f", crosshairSize));
        props.setProperty("moveStyle", Integer.toString(moveStyle));
        props.setProperty("joyX", String.format(Locale.US, "%.4f", joyX));
        props.setProperty("joyY", String.format(Locale.US, "%.4f", joyY));
        for (ButtonId id : ButtonId.values()) {
            ButtonPos p = positions.get(id);
            if (p != null) {
                props.setProperty(id.name() + ".x", String.format(Locale.US, "%.4f", p.nx));
                props.setProperty(id.name() + ".y", String.format(Locale.US, "%.4f", p.ny));
            }
        }
        File file = new File(context.getFilesDir(), FILE_NAME);
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "UT2004 Android Touch HUD Layout");
        } catch (Throwable th) {
            Log.e(TAG, "failed to save hud layout", th);
        }
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException unused) {
            return def;
        }
    }

    private static float parseFloat(String s, float def) {
        if (s == null) return def;
        try {
            return Float.parseFloat(s.trim());
        } catch (NumberFormatException unused) {
            return def;
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
