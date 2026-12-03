package com.ut2004.android;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates per-launch -ini:System:[Section]:Key=Value and -ini:User:[Section]:Key=Value
 * overrides supported by ufront UT2004.
 */
final class GraphicsConfig {
    static final String PREF_PRESET = "gfxPreset";
    static final String PREF_RES_SCALE = "gfxResScale";
    static final String PREF_VBO = "gfxUseVbo";
    static final String PREF_VSYNC = "gfxUseVsync";
    static final String PREF_CACHE_MB = "gfxCacheMb";
    static final String PREF_MIN_FPS = "gfxMinFps";
    static final String PREF_BRIGHTNESS = "gfxBrightness";
    static final String PREF_GAMMA = "gfxGamma";

    static final String PREF_AUTOFOV = "gfxAutoFov";
    static final String PREF_BASE_FOV = "gfxBaseFov";
    static final String PREF_FOV_ASPECT = "gfxFovAspect";
    static final String PREF_WEAPON_SCALE = "gfxWeaponScale";
    static final String PREF_UI_SCALE = "gfxUiScale";
    static final String PREF_HANDEDNESS = "gfxHandedness";
    static final String PREF_SMALL_WEAPONS = "gfxSmallWeapons";
    static final String PREF_WEAPON_BOB = "gfxWeaponBob";
    static final String PREF_UNLOCK_BOSSES = "gfxUnlockBosses";

    static final String PREF_AUDIO_3D = "aud3d";
    static final String PREF_AUDIO_HRTF = "audHrtf";
    static final String PREF_AUDIO_LOW = "audLow";
    static final String PREF_AUDIO_CHANNELS = "audChannels";
    static final String PREF_PLAYER_NAME = "mpPlayerName";

    static final String PREF_EXTRA_ARGS = "gfxExtraArgs";

    static final String PRESET_DEFAULT = "default";
    static final String PRESET_LOW = "low";
    static final String PRESET_MEDIUM = "medium";
    static final String PRESET_HIGH = "high";
    static final String PRESET_ULTRA = "ultra";

    static final String ASPECT_MOBILE = "1.777778";
    static final String ASPECT_BALANCED = "1.600000";
    static final String ASPECT_CLASSIC = "1.333333";

    static final String HAND_RIGHT = "1.000000";
    static final String HAND_LEFT = "-1.000000";
    static final String HAND_CENTER = "0.000000";
    static final String HAND_HIDDEN = "2.000000";

    private GraphicsConfig() {
    }

    static String buildEngineArgs(SharedPreferences prefs) {
        List<String> args = new ArrayList<>();
        String preset = prefs.getString(PREF_PRESET, PRESET_MEDIUM);

        // 1. Graphics detail preset (skipped if user chose "Game default")
        if (PRESET_LOW.equals(preset)) {
            addTextureDetail(args, "Normal");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:LevelOfAnisotropy=0.0");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseTrilinear=False");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:DetailTextures=False");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:HighDetailActors=False");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:SuperHighDetailActors=False");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Decals=False");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Coronas=False");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Projectors=False");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:WeatherEffects=False");
            args.add("-ini:System:[ufront.Shadows]:CullDistance=0.0");
            args.add("-ini:User:[Engine.PlayerController]:bBlobShadow=True");
        } else if (PRESET_MEDIUM.equals(preset)) {
            addTextureDetail(args, "High");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:LevelOfAnisotropy=4.0");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseTrilinear=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:DetailTextures=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:HighDetailActors=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:SuperHighDetailActors=False");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Decals=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Coronas=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Projectors=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:WeatherEffects=True");
            args.add("-ini:System:[ufront.Shadows]:CullDistance=1200.0");
            args.add("-ini:User:[Engine.PlayerController]:bBlobShadow=False");
        } else if (PRESET_HIGH.equals(preset)) {
            addTextureDetail(args, "UltraHigh");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:LevelOfAnisotropy=8.0");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseTrilinear=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:DetailTextures=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:HighDetailActors=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:SuperHighDetailActors=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Decals=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Coronas=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Projectors=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:WeatherEffects=True");
            args.add("-ini:System:[ufront.Shadows]:CullDistance=2400.0");
            args.add("-ini:User:[Engine.PlayerController]:bBlobShadow=False");
        } else if (PRESET_ULTRA.equals(preset)) {
            addTextureDetail(args, "UltraHigh");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:LevelOfAnisotropy=16.0");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseTrilinear=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:DetailTextures=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:HighDetailActors=True");
            args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:SuperHighDetailActors=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Decals=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Coronas=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:Projectors=True");
            args.add("-ini:System:[SDL2Drv.SDL2Client]:WeatherEffects=True");
            args.add("-ini:System:[ufront.Shadows]:CullDistance=4800.0");
            args.add("-ini:User:[Engine.PlayerController]:bBlobShadow=False");
        }

        // 2. Always-applied Engine, Image, Camera & Audio tuning (works even with Game Default preset!)
        boolean useVbo = prefs.getBoolean(PREF_VBO, false);
        boolean useVsync = prefs.getBoolean(PREF_VSYNC, false);
        int cacheMb = Math.max(32, Math.min(512, Math.round(prefs.getFloat(PREF_CACHE_MB, 128f))));
        int minFps = Math.max(30, Math.min(120, Math.round(prefs.getFloat(PREF_MIN_FPS, 60f))));
        float brightness = clamp(prefs.getFloat(PREF_BRIGHTNESS, 0.85f), 0.5f, 1.2f);
        float gamma = clamp(prefs.getFloat(PREF_GAMMA, 0.85f), 0.5f, 1.2f);

        args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseVBO=" + (useVbo ? "True" : "False"));
        args.add("-ini:System:[GL4ESDrv.GL4ESRenderDevice]:UseVSync=" + (useVsync ? "True" : "False"));
        args.add("-ini:System:[Engine.GameEngine]:CacheSizeMegs=" + cacheMb);
        args.add(String.format(Locale.US, "-ini:System:[SDL2Drv.SDL2Client]:MinDesiredFrameRate=%.1f", (float) minFps));
        args.add(String.format(Locale.US, "-ini:System:[SDL2Drv.SDL2Client]:Brightness=%.2f", brightness));
        args.add(String.format(Locale.US, "-ini:System:[SDL2Drv.SDL2Client]:Gamma=%.2f", gamma));

        // Camera, FOV & Weapons
        boolean autoFov = prefs.getBoolean(PREF_AUTOFOV, true);
        float baseFov = clamp(prefs.getFloat(PREF_BASE_FOV, 85f), 75f, 110f);
        String fovAspect = prefs.getString(PREF_FOV_ASPECT, ASPECT_MOBILE);
        float weaponScale = clamp(prefs.getFloat(PREF_WEAPON_SCALE, 0.20f), 0.0f, 1.0f);
        float uiScale = clamp(prefs.getFloat(PREF_UI_SCALE, 1.0f), 0.5f, 1.5f);
        String hand = prefs.getString(PREF_HANDEDNESS, HAND_RIGHT);
        boolean smallWeapons = prefs.getBoolean(PREF_SMALL_WEAPONS, true);
        boolean weaponBob = prefs.getBoolean(PREF_WEAPON_BOB, true);

        args.add("-ini:System:[ufront.AutoFOV]:AutoFOV=" + (autoFov ? "2" : "0"));
        args.add("-ini:System:[ufront.AutoFOV]:ReferenceAspect=" + fovAspect);
        args.add(String.format(Locale.US, "-ini:System:[ufront.AutoFOV]:WeaponScale=%.2f", weaponScale));
        args.add(String.format(Locale.US, "-ini:System:[ufront.AutoFOV]:UIScale=%.2f", uiScale));
        args.add(String.format(Locale.US, "-ini:User:[Engine.PlayerController]:DefaultFOV=%.1f", baseFov));
        args.add(String.format(Locale.US, "-ini:User:[Engine.PlayerController]:DesiredFOV=%.1f", baseFov));
        args.add("-ini:User:[Engine.Controller]:Handedness=" + hand);
        args.add("-ini:User:[Engine.PlayerController]:bSmallWeapons=" + (smallWeapons ? "True" : "False"));
        args.add("-ini:User:[Engine.PlayerController]:bWeaponBob=" + (weaponBob ? "True" : "False"));
        if (prefs.getBoolean(PREF_UNLOCK_BOSSES, false)) {
            args.add("-ini:User:[GUI2K4.UT2k4MainPage]:TotalUnlockedCharacters=Malcolm;ClanLord;Xan");
        }

        // Advanced OpenAL Audio
        boolean audio3d = prefs.getBoolean(PREF_AUDIO_3D, true);
        boolean audioHrtf = prefs.getBoolean(PREF_AUDIO_HRTF, false);
        boolean audioLow = prefs.getBoolean(PREF_AUDIO_LOW, false);
        int channels = Math.max(16, Math.min(64, Math.round(prefs.getFloat(PREF_AUDIO_CHANNELS, 32f))));

        args.add("-ini:System:[ALAudio.ALAudioSubsystem]:Use3DSound=" + (audio3d ? "True" : "False"));
        args.add("-ini:System:[ALAudio.ALAudioSubsystem]:UseHRTF=" + (audioHrtf ? "True" : "False"));
        args.add("-ini:System:[ALAudio.ALAudioSubsystem]:LowQualitySound=" + (audioLow ? "True" : "False"));
        args.add("-ini:System:[ALAudio.ALAudioSubsystem]:Channels=" + channels);

        String playerName = prefs.getString(PREF_PLAYER_NAME, "").trim()
                .replaceAll("\\s+", "_")
                .replaceAll("[^A-Za-z0-9_\\-\\.\\[\\]]", "");
        if (!playerName.isEmpty()) {
            args.add("-ini:User:[DefaultPlayer]:Name=" + playerName);
        }

        String extra = prefs.getString(PREF_EXTRA_ARGS, "").trim();
        if (!extra.isEmpty()) {
            args.add(extra);
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(args.get(i));
        }
        return sb.toString();
    }

    private static void addTextureDetail(List<String> args, String level) {
        args.add("-ini:System:[SDL2Drv.SDL2Client]:TextureDetailTerrain=" + level);
        args.add("-ini:System:[SDL2Drv.SDL2Client]:TextureDetailWeaponSkin=" + level);
        args.add("-ini:System:[SDL2Drv.SDL2Client]:TextureDetailPlayerSkin=" + level);
        args.add("-ini:System:[SDL2Drv.SDL2Client]:TextureDetailWorld=" + level);
        args.add("-ini:System:[SDL2Drv.SDL2Client]:TextureDetailLightmap=" + level);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
