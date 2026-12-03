package com.ut2004.android;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.SparseArray;
import android.view.DisplayCutout;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.File;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Locale;
import org.libsdl.app.SDLActivity;

public class GameActivity extends SDLActivity {
    private static final int BTN_FIRE = 0;
    private static final int BTN_ALTFIRE = 1;
    private static final int BTN_JUMP = 2;
    private static final int BTN_CROUCH = 3;
    private static final int BTN_NEXTWEAPON = 4;
    private static final int BTN_MENU = 5;

    static final String EXTRA_ARGS = "com.ut2004.android.ARGS";
    static final String EXTRA_RES_SCALE = "com.ut2004.android.RES_SCALE";
    static final String EXTRA_MOVE_DEAD_ZONE_DP = "com.ut2004.android.MOVE_DEAD_ZONE_DP";
    static final String EXTRA_MOVE_FULL_TILT_DP = "com.ut2004.android.MOVE_FULL_TILT_DP";
    static final String EXTRA_STORAGE_MODE = "com.ut2004.android.STORAGE_MODE";
    static final String MODE_EXTERNAL = "external";
    static final String MODE_INTERNAL = "internal";
    static final float MOVE_DEAD_ZONE_DP = 3.0f;
    static final float MOVE_DEAD_ZONE_MAX_DP = 10.0f;
    static final float MOVE_FULL_TILT_DP = 12.0f;
    static final float MOVE_FULL_TILT_MAX_DP = 60.0f;
    static final float MOVE_FULL_TILT_MIN_DP = 4.0f;

    private static final int[] PAD_AXES = {0, 1, 11, 12, 13, 14, 15, 16, 17, 18, 22, 23};
    private static final String TAG = "UT2004";
    private static boolean bridgeLoaded;
    private static volatile boolean anyFireActive = false;

    private GyroAim gyro;
    private Ut2004TouchOverlayView touchOverlay;

    static native void nativeGyroLook(float yaw, float pitch);
    private static native boolean nativeIsMenuVisible();
    private static native boolean nativePrepareProcess(String dataRoot, String homeDir);
    private static native void nativeTouchAxis(int axis, float value);
    private static native void nativeTouchButton(int button, boolean pressed);
    private static native void nativeTouchLook(float dx, float dy);

    static boolean isAnyFireActive() {
        return anyFireActive;
    }

    static float moveFullTilt(float v) {
        return Math.max(MOVE_FULL_TILT_MIN_DP, Math.min(MOVE_FULL_TILT_MAX_DP, v));
    }

    static float moveDeadZone(float v, float fullTilt) {
        return Math.max(0.0f, Math.min(Math.min(MOVE_DEAD_ZONE_MAX_DP, fullTilt - 1.0f), v));
    }

    static File internalRoot(Context context) {
        return new File(context.getFilesDir(), TAG);
    }

    static boolean hasGameTree(File dir) {
        return dir != null && new File(new File(dir, "System"), "Core.u").isFile();
    }

    static {
        try {
            System.loadLibrary("ut2004_android_bridge");
            bridgeLoaded = true;
        } catch (Throwable th) {
            Log.e(TAG, "failed to load ut2004_android_bridge", th);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        float resScale = getIntent() != null ? getIntent().getFloatExtra(EXTRA_RES_SCALE, 1.0f) : 1.0f;
        org.libsdl.app.SDLSurface.sResolutionScale = Math.max(0.50f, Math.min(1.0f, resScale));
        File dataRoot = resolveDataRoot();
        Storage.installSystemFiles(this, dataRoot);
        File homeDir = new File(getFilesDir(), "home");
        if (bridgeLoaded) {
            boolean ok = nativePrepareProcess(dataRoot.getAbsolutePath(), homeDir.getAbsolutePath());
            Log.i(TAG, "nativePrepareProcess(dataRoot=" + dataRoot + ") -> " + ok);
        } else {
            Log.e(TAG, "bridge not loaded; the engine will not find its data at " + dataRoot);
        }
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }

        try {
            this.touchOverlay = new Ut2004TouchOverlayView(this);
            addContentView(this.touchOverlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
            ));
            Log.i(TAG, "touch overlay installed");
        } catch (Throwable th) {
            Log.e(TAG, "touch overlay install failed", th);
        }
        this.gyro = GyroAim.fromIntent(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (touchOverlay != null) {
            touchOverlay.reloadLayout();
        }
        if (gyro != null) {
            gyro.start();
        }
    }

    @Override
    protected void onPause() {
        anyFireActive = false;
        if (gyro != null) {
            gyro.stop();
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (touchOverlay != null && isPadPress(event)) {
            touchOverlay.onRealPadInput();
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && touchOverlay != null && touchOverlay.isMenuActive()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                touchOverlay.sendEscapeTap();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (touchOverlay != null && isPadPush(event)) {
            touchOverlay.onRealPadInput();
        }
        return super.dispatchGenericMotionEvent(event);
    }

    static boolean isPadPress(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            return event.isFromSource(InputDevice.SOURCE_GAMEPAD)
                    || event.isFromSource(InputDevice.SOURCE_JOYSTICK)
                    || KeyEvent.isGamepadButton(event.getKeyCode());
        }
        return false;
    }

    static boolean isPadPush(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            for (int axis : PAD_AXES) {
                if (Math.abs(event.getAxisValue(axis)) >= 0.5f) {
                    return true;
                }
            }
        }
        return false;
    }

    private File resolveDataRoot() {
        String mode = getIntent() != null ? getIntent().getStringExtra(EXTRA_STORAGE_MODE) : null;
        File internal = internalRoot(this);
        if (MODE_INTERNAL.equals(mode)) {
            if (hasGameTree(internal)) {
                return internal;
            }
            return resolveExternalRoot(this);
        }
        if (MODE_EXTERNAL.equals(mode)) {
            return resolveExternalRoot(this);
        }
        return hasGameTree(internal) ? internal : resolveExternalRoot(this);
    }

    static File resolveExternalRoot(Context context) {
        File primary = new File(Environment.getExternalStorageDirectory(), TAG);
        if (hasGameTree(primary)) {
            return primary;
        }
        try {
            for (File extDir : context.getExternalFilesDirs(null)) {
                if (extDir != null) {
                    File vol = extDir;
                    for (int i = 0; i < 4 && vol != null; i++) {
                        vol = vol.getParentFile();
                    }
                    if (vol != null) {
                        File candidate = new File(vol, TAG);
                        if (hasGameTree(candidate)) {
                            return candidate;
                        }
                    }
                    File appCandidate = new File(extDir, TAG);
                    if (hasGameTree(appCandidate)) {
                        return appCandidate;
                    }
                }
            }
        } catch (Throwable th) {
            Log.w(TAG, "secondary-volume data-root scan failed", th);
        }
        return primary;
    }

    @Override
    protected String[] getLibraries() {
        return new String[]{"SDL2", TAG};
    }

    @Override
    protected String[] getArguments() {
        String extra = getIntent() != null ? getIntent().getStringExtra(EXTRA_ARGS) : null;
        if (extra == null || extra.trim().isEmpty()) {
            return new String[]{"CPUSPEED=3000"};
        }
        String[] split = extra.trim().split("\\s+");
        String[] args = new String[split.length + 1];
        System.arraycopy(split, 0, args, 0, split.length);
        args[split.length] = "CPUSPEED=3000";
        Log.i(TAG, "extra engine arguments: " + extra);
        return args;
    }

    private static final class Ut2004TouchOverlayView extends View {
        private enum TouchRole {
            LEFT_STICK,
            RIGHT_LOOK,
            RIGHT_FIRE_ASSIST,
            BUTTON
        }

        private static final class PointerState {
            final TouchRole role;
            final HudLayout.ButtonId button;
            float startX, startY;
            float lastX, lastY;
            long startMs, lastMs;
            boolean aimOnFireEngaged;

            PointerState(TouchRole role, HudLayout.ButtonId button, float x, float y, long now) {
                this.role = role;
                this.button = button;
                this.startX = x;
                this.startY = y;
                this.lastX = x;
                this.lastY = y;
                this.startMs = now;
                this.lastMs = now;
                this.aimOnFireEngaged = false;
            }
        }

        // 8-sector Radial Weapon Wheel mapped directly to DefUser.ini SwitchWeapon keys
        private static final String[] WHEEL_LABELS = {"SHOCK", "FLAK", "ROCKET", "SNIPER", "LINK", "MINI", "BIO", "TRANS"};
        private static final int[] WHEEL_KEYCODES = {
                KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_9,
                KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_Q
        };

        private final GameActivity activity;
        private HudLayout hud;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final EnumMap<HudLayout.ButtonId, Bitmap> icons = new EnumMap<>(HudLayout.ButtonId.class);
        private final EnumMap<HudLayout.ButtonId, Boolean> pressedMap = new EnumMap<>(HudLayout.ButtonId.class);

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF safeRect = new RectF();
        private int insetLeft, insetTop, insetRight, insetBottom;

        private final SparseArray<PointerState> pointers = new SparseArray<>();
        private final float moveFullTiltDp;
        private final float moveDeadZoneDp;

        private boolean menuVisible = false;
        private long lastMenuReadMs = 0;
        private boolean padHidden = false;
        private boolean revealing = false;

        private boolean stickActive = false;
        private float leftBaseX, leftBaseY;
        private float stickThumbX, stickThumbY;
        private float lx, ly;

        private int rightFireAssistCount = 0;
        private boolean fire, fireRight, fireLeft, altFire, jump, crouch, crouchToggled, menu;
        private boolean keyPrev, keyUse, keyBest, keyScores, keyCam;

        // Radial Weapon Wheel state
        private boolean wheelOpen = false;
        private int wheelPointerId = -1;
        private float wheelCx, wheelCy;
        private int wheelSelected = -1;
        private Runnable pendingWheelOpen = null;

        // Vehicle Mode state (wide fixed analog stick + smooth steering + quick seat switch)
        private boolean vehicleMode = false;
        private boolean seatToggle = false;
        private final RectF seatBtnRect = new RectF();
        private boolean seatBtnPressed = false;
        private int seatBtnPointerId = -1;

        // Optional In-Game Cheat / Command Popup (offline bot matches; off by default)
        private static final String[][] CHEAT_ITEMS = {
                {"GOD", "god"},
                {"WEAPONS", "loaded"},
                {"AMMO", "allammo"},
                {"FLY", "fly"},
                {"GHOST", "ghost"},
                {"WALK", "walk"},
                {"SLOMO", "slomo 0.5"},
                {"NORMAL", "slomo 1"},
                {"+2 BOTS", "addbots 2"},
                {"NO BOTS", "killbots"}
        };
        private boolean cheatPanelOpen = false;
        private boolean sendingCommand = false;
        private final RectF cheatPanelBox = new RectF();
        private final RectF cheatCloseRect = new RectF();
        private final RectF[] cheatBtnRects = new RectF[CHEAT_ITEMS.length];
        private int cheatBtnPressed = -1;
        private String cmdBannerText = null;
        private long cmdBannerUntilMs = 0L;

        // Smart Menu Mode state (Trackpad + 2-finger scroll + collapsible floating menu bar)
        private static final String[] MENU_BAR_LABELS = {"−", "MOUSE", "CLICK", "▲", "▼", "KB", "ESC"};
        private final RectF[] menuBarRects = new RectF[MENU_BAR_LABELS.length];
        private final RectF menuExpandRect = new RectF();
        private boolean menuBarCollapsed = false;
        private int menuBarPressed = -1;
        private boolean menuTrackpadMode = true;
        private boolean menuClickHeld = false;
        private int menuClickPointerId = -1;
        private long lastDodgeMs = 0;
        private boolean cursorInit = false;
        private float cursorX, cursorY;
        private float menuDownX, menuDownY, menuLastX, menuLastY;
        private long menuDownMs = 0;
        private boolean menuMoved = false;
        private boolean menuTwoFinger = false;
        private float menuTwoFingerLastY = 0f;
        private float menuScrollAccum = 0f;
        private boolean menuTwoFingerMoved = false;
        private long menuTwoFingerDownMs = 0;

        private final Runnable redrawRunnable = new Runnable() {
            @Override
            public void run() {
                invalidate();
                postDelayed(this, 66L);
            }
        };

        Ut2004TouchOverlayView(GameActivity activity) {
            super(activity);
            this.activity = activity;
            this.hud = HudLayout.load(activity);
            this.menuTrackpadMode = hud.menuTrackpadDefault;
            textPaint.setTextAlign(Paint.Align.CENTER);

            Intent intent = activity.getIntent();
            this.moveFullTiltDp = GameActivity.moveFullTilt(
                    intent != null ? intent.getFloatExtra(EXTRA_MOVE_FULL_TILT_DP, MOVE_FULL_TILT_DP) : MOVE_FULL_TILT_DP);
            this.moveDeadZoneDp = GameActivity.moveDeadZone(
                    intent != null ? intent.getFloatExtra(EXTRA_MOVE_DEAD_ZONE_DP, MOVE_DEAD_ZONE_DP) : MOVE_DEAD_ZONE_DP,
                    this.moveFullTiltDp);

            setWillNotDraw(false);
            setFocusable(false);

            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                pressedMap.put(id, Boolean.FALSE);
                if (id.iconAsset != null) {
                    icons.put(id, loadIcon(id.iconAsset));
                }
            }
            for (int i = 0; i < menuBarRects.length; i++) {
                menuBarRects[i] = new RectF();
            }
            for (int i = 0; i < cheatBtnRects.length; i++) {
                cheatBtnRects[i] = new RectF();
            }
        }

        boolean isMenuActive() {
            refreshMenuState(false);
            return menuVisible;
        }

        void sendEscapeTap() {
            tapSdlKey(KeyEvent.KEYCODE_ESCAPE);
        }

        void reloadLayout() {
            this.hud = HudLayout.load(activity);
            invalidate();
        }

        @Override
        public WindowInsets onApplyWindowInsets(WindowInsets insets) {
            if (Build.VERSION.SDK_INT >= 28 && insets != null) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    insetLeft = cutout.getSafeInsetLeft();
                    insetTop = cutout.getSafeInsetTop();
                    insetRight = cutout.getSafeInsetRight();
                    insetBottom = cutout.getSafeInsetBottom();
                } else {
                    insetLeft = insetTop = insetRight = insetBottom = 0;
                }
                updateSafeRect();
                invalidate();
            }
            return super.onApplyWindowInsets(insets);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            updateSafeRect();
        }

        private void updateSafeRect() {
            float margin = 6f * getResources().getDisplayMetrics().density;
            float w = getWidth();
            float h = getHeight();
            safeRect.set(
                    insetLeft + margin,
                    insetTop + margin,
                    Math.max(insetLeft + margin + 1f, w - insetRight - margin),
                    Math.max(insetTop + margin + 1f, h - insetBottom - margin)
            );
        }

        @Override
        public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            removeCallbacks(redrawRunnable);
            if (isVisible) {
                postDelayed(redrawRunnable, 66L);
            }
        }

        void onRealPadInput() {
            if (padHidden) return;
            padHidden = true;
            releaseAll();
            pointers.clear();
            invalidate();
        }

        private Bitmap loadIcon(String assetPath) {
            try (InputStream in = activity.getAssets().open(assetPath)) {
                return BitmapFactory.decodeStream(in);
            } catch (Throwable th) {
                Log.w(TAG, "touch overlay missing icon " + assetPath, th);
                return null;
            }
        }

        private void refreshMenuState(boolean force) {
            long now = SystemClock.uptimeMillis();
            if (force || now - lastMenuReadMs > 120) {
                lastMenuReadMs = now;
                try {
                    menuVisible = nativeIsMenuVisible();
                } catch (Throwable unused) {
                    menuVisible = false;
                }
            }
        }

        private boolean active(boolean force) {
            refreshMenuState(force);
            return !menuVisible;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            refreshMenuState(false);
            if (canvas == null || getWidth() <= 0 || getHeight() <= 0) {
                return;
            }
            if (safeRect.width() <= 1f) updateSafeRect();

            if (menuVisible) {
                drawMenuOverlay(canvas);
                return;
            }
            float density = getResources().getDisplayMetrics().density;
            if (hud.crosshairStyle != HudLayout.CROSSHAIR_OFF) {
                drawCrosshair(canvas, density);
            }
            if (padHidden) {
                return;
            }

            int fillAlpha = Math.round(hud.opacity * 95);
            int strokeAlpha = Math.round(hud.opacity * 205);
            int contentAlpha = Math.round(hud.opacity * 225);

            // Virtual move stick / Fixed Touch Joystick visual indicator
            boolean fixedJoy = (hud.moveStyle == HudLayout.MOVE_STYLE_FIXED_JOYSTICK);
            if (fixedJoy || stickActive) {
                float baseX = fixedJoy ? hud.joyCenterX(safeRect, density) : leftBaseX;
                float baseY = fixedJoy ? hud.joyCenterY(safeRect, density) : leftBaseY;
                float ringR;
                if (fixedJoy) {
                    ringR = hud.joystickRadius(safeRect, density);
                } else if (vehicleMode || hud.moveStyle == HudLayout.MOVE_STYLE_FLOATING_JOYSTICK) {
                    ringR = Math.max(46f, 46f * density);
                } else {
                    ringR = Math.max(36f, moveFullTiltDp * density * 1.6f);
                }
                float thumbX = stickActive ? stickThumbX : baseX;
                float thumbY = stickActive ? stickThumbY : baseY;

                int ringRCol = vehicleMode ? 255 : 77;
                int ringGCol = vehicleMode ? 167 : 208;
                int ringBCol = vehicleMode ? 38 : 225;
                float activeBoost = stickActive ? 1.0f : 0.72f;

                // Subtle dark base disc for Fixed Touch Joystick
                if (fixedJoy) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.argb(Math.round(fillAlpha * 0.85f), 14, 20, 30));
                    canvas.drawCircle(baseX, baseY, ringR, paint);
                }

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth((vehicleMode || fixedJoy) ? 2.8f : 2.5f);
                paint.setColor(Color.argb(Math.round(strokeAlpha * 0.70f * activeBoost), ringRCol, ringGCol, ringBCol));
                canvas.drawCircle(baseX, baseY, ringR, paint);
                paint.setStrokeWidth(1.4f);
                paint.setColor(Color.argb(Math.round(strokeAlpha * 0.28f * activeBoost), 220, 235, 255));
                canvas.drawCircle(baseX, baseY, ringR * 0.55f, paint);

                if (vehicleMode || fixedJoy) {
                    canvas.drawLine(baseX - ringR * 0.88f, baseY, baseX + ringR * 0.88f, baseY, paint);
                    canvas.drawLine(baseX, baseY - ringR * 0.88f, baseX, baseY + ringR * 0.88f, paint);
                }

                // Joystick thumb knob
                float knobR = ringR * 0.36f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(Math.round(strokeAlpha * (stickActive ? 0.78f : 0.45f)), ringRCol, ringGCol, ringBCol));
                canvas.drawCircle(thumbX, thumbY, knobR, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f);
                paint.setColor(Color.argb(Math.round(strokeAlpha * (stickActive ? 0.90f : 0.65f)), 255, 255, 255));
                canvas.drawCircle(thumbX, thumbY, knobR, paint);
            }

            // Draw HUD buttons with tactical sci-fi double-ring and functional color accents
            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                if (!hud.isVisible(id)) continue;
                float cx = hud.centerX(safeRect, density, id);
                float cy = hud.centerY(safeRect, density, id);
                float r = hud.buttonRadius(safeRect, density, id);
                boolean isPressed = Boolean.TRUE.equals(pressedMap.get(id))
                        || (id == HudLayout.ButtonId.CROUCH && hud.toggleCrouch && crouchToggled)
                        || (id == HudLayout.ButtonId.DRIVE && vehicleMode);

                float drawR = isPressed ? r * 1.07f : r;
                int accent = buttonAccentColor(id);
                int ar = Color.red(accent);
                int ag = Color.green(accent);
                int ab = Color.blue(accent);

                // Base dark metallic fill
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(isPressed
                        ? Color.argb(Math.min(220, fillAlpha + 85), ar, ag, ab)
                        : Color.argb(fillAlpha, 16, 22, 32));
                canvas.drawCircle(cx, cy, drawR, paint);

                // Subtle inner ring glow
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.2f, drawR * 0.03f));
                paint.setColor(Color.argb(isPressed ? 180 : Math.round(strokeAlpha * 0.35f), ar, ag, ab));
                canvas.drawCircle(cx, cy, drawR * 0.86f, paint);

                // Outer crisp tactical ring
                paint.setStrokeWidth(Math.max(2f, drawR * 0.055f));
                paint.setColor(isPressed
                        ? Color.argb(245, ar, ag, ab)
                        : Color.argb(strokeAlpha, ar, ag, ab));
                canvas.drawCircle(cx, cy, drawR, paint);

                Bitmap icon = icons.get(id);
                if (icon != null) {
                    float half = drawR * 0.58f;
                    rect.set(cx - half, cy - half, cx + half, cy + half);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setAlpha(isPressed ? 255 : contentAlpha);
                    canvas.drawBitmap(icon, (Rect) null, rect, paint);
                    paint.setAlpha(255);
                } else {
                    textPaint.setColor(isPressed
                            ? 0xFF0A1018
                            : Color.argb(contentAlpha, 238, 245, 255));
                    textPaint.setTextSize(drawR * 0.36f);
                    Paint.FontMetrics fm = textPaint.getFontMetrics();
                    float textY = cy - (fm.ascent + fm.descent) * 0.5f;
                    canvas.drawText(id.label, cx, textY, textPaint);
                }
            }

            // Dynamic SEAT button (1 <-> 2) shown only while Vehicle Mode is active
            if (vehicleMode) {
                float drvCx = hud.centerX(safeRect, density, HudLayout.ButtonId.DRIVE);
                float drvCy = hud.centerY(safeRect, density, HudLayout.ButtonId.DRIVE);
                float seatR = hud.buttonRadius(safeRect, density, HudLayout.ButtonId.DRIVE) * 0.92f;
                float leftCandidate = drvCx - seatR * 2.35f;
                float seatCx = (leftCandidate >= safeRect.left + seatR + 6f)
                        ? leftCandidate
                        : Math.min(safeRect.right - seatR - 6f, drvCx + seatR * 2.35f);
                float seatCy = drvCy;
                seatBtnRect.set(seatCx - seatR, seatCy - seatR, seatCx + seatR, seatCy + seatR);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(seatBtnPressed ? Color.argb(215, 255, 167, 38) : Color.argb(fillAlpha, 16, 22, 32));
                canvas.drawCircle(seatCx, seatCy, seatR, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(2f, seatR * 0.055f));
                paint.setColor(Color.argb(seatBtnPressed ? 245 : strokeAlpha, 255, 167, 38));
                canvas.drawCircle(seatCx, seatCy, seatR, paint);
                textPaint.setColor(seatBtnPressed ? 0xFF0A1018 : Color.argb(contentAlpha, 255, 224, 178));
                textPaint.setTextSize(seatR * 0.34f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText("SEAT", seatCx, seatCy - (fm.ascent + fm.descent) * 0.5f, textPaint);
            } else {
                seatBtnRect.setEmpty();
            }

            // Draw Radial Weapon Wheel if open
            if (wheelOpen) {
                drawWeaponWheel(canvas, density);
            }

            // Draw optional in-game Cheat / Command popup if open
            if (cheatPanelOpen) {
                drawCheatPanel(canvas, density);
            }

            // Brief command feedback pill (1.4s)
            if (cmdBannerText != null && SystemClock.uptimeMillis() < cmdBannerUntilMs) {
                float bw = Math.min(200f * density, safeRect.width() * 0.45f);
                float bh = 28f * density;
                RectF pill = new RectF(safeRect.centerX() - bw * 0.5f, safeRect.top + 8f * density,
                        safeRect.centerX() + bw * 0.5f, safeRect.top + 8f * density + bh);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xD8101824);
                canvas.drawRoundRect(pill, 14f * density, 14f * density, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(0xDDFFA726);
                canvas.drawRoundRect(pill, 14f * density, 14f * density, paint);
                textPaint.setColor(0xFFFFD180);
                textPaint.setTextSize(bh * 0.45f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText(cmdBannerText, pill.centerX(), pill.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
            }
        }

        private void drawCheatPanel(Canvas canvas, float density) {
            int cols = 5;
            int rows = 2;
            float gap = 6f * density;
            float pad = 10f * density;
            float headerH = 26f * density;
            float btnW = Math.min(76f * density, (safeRect.width() * 0.78f - pad * 2f - gap * (cols - 1)) / cols);
            float btnH = Math.min(35f * density, safeRect.height() * 0.105f);
            float panelW = pad * 2f + cols * btnW + (cols - 1) * gap;
            float panelH = pad * 2f + headerH + gap + rows * btnH + (rows - 1) * gap;
            float left = safeRect.centerX() - panelW * 0.5f;
            float top = safeRect.top + 42f * density;
            cheatPanelBox.set(left, top, left + panelW, top + panelH);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xE6101622);
            canvas.drawRoundRect(cheatPanelBox, 12f * density, 12f * density, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(0xDDFFA726);
            canvas.drawRoundRect(cheatPanelBox, 12f * density, 12f * density, paint);

            // Header bar with title and explicit Close (X) button
            textPaint.setColor(0xFFFFD180);
            textPaint.setTextSize(11f * density);
            Paint.FontMetrics hfm = textPaint.getFontMetrics();
            float hy = top + pad + headerH * 0.5f - (hfm.ascent + hfm.descent) * 0.5f;
            canvas.drawText("COMMANDS (OFFLINE / BOTS)", cheatPanelBox.centerX(), hy, textPaint);

            float closeSz = headerH;
            cheatCloseRect.set(left + panelW - pad - closeSz, top + pad, left + panelW - pad, top + pad + closeSz);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xCC2A3548);
            canvas.drawRoundRect(cheatCloseRect, 6f * density, 6f * density, paint);
            textPaint.setColor(0xFFEAF2FC);
            textPaint.setTextSize(closeSz * 0.52f);
            Paint.FontMetrics cfm = textPaint.getFontMetrics();
            canvas.drawText("✕", cheatCloseRect.centerX(), cheatCloseRect.centerY() - (cfm.ascent + cfm.descent) * 0.5f, textPaint);

            float gridTop = top + pad + headerH + gap;
            float corner = 7f * density;
            for (int i = 0; i < CHEAT_ITEMS.length; i++) {
                int r = i / cols;
                int c = i % cols;
                float bx = left + pad + c * (btnW + gap);
                float by = gridTop + r * (btnH + gap);
                cheatBtnRects[i].set(bx, by, bx + btnW, by + btnH);
                boolean pressed = (i == cheatBtnPressed);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(pressed ? 0xEEFFA726 : 0xCC1E293B);
                canvas.drawRoundRect(cheatBtnRects[i], corner, corner, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(pressed ? 0xFFFFD180 : 0x884FC3F7);
                canvas.drawRoundRect(cheatBtnRects[i], corner, corner, paint);

                textPaint.setColor(pressed ? 0xFF0A1018 : 0xFFEAF2FC);
                textPaint.setTextSize(btnH * 0.36f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText(CHEAT_ITEMS[i][0], cheatBtnRects[i].centerX(),
                        cheatBtnRects[i].centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
            }
        }

        private void sendConsoleCommand(String cmd) {
            if (sendingCommand) return;
            sendingCommand = true;
            cmdBannerText = "▸ " + cmd;
            cmdBannerUntilMs = SystemClock.uptimeMillis() + 1400L;
            invalidate();
            // Opens UT2004 quick Type console (Tab), types command via SDL keycodes, presses Enter
            long delay = 0L;
            handler.postDelayed(() -> sendSdlKey(KeyEvent.KEYCODE_TAB, true), delay);
            delay += 25L;
            handler.postDelayed(() -> sendSdlKey(KeyEvent.KEYCODE_TAB, false), delay);
            delay += 45L;

            String lower = cmd.toLowerCase(Locale.US);
            for (int i = 0; i < lower.length(); i++) {
                final int kc = charToKeyCode(lower.charAt(i));
                if (kc == KeyEvent.KEYCODE_UNKNOWN) continue;
                final long dDown = delay;
                final long dUp = delay + 10L;
                handler.postDelayed(() -> sendSdlKey(kc, true), dDown);
                handler.postDelayed(() -> sendSdlKey(kc, false), dUp);
                delay += 18L;
            }
            final long enterDown = delay + 10L;
            final long enterUp = enterDown + 25L;
            handler.postDelayed(() -> sendSdlKey(KeyEvent.KEYCODE_ENTER, true), enterDown);
            handler.postDelayed(() -> sendSdlKey(KeyEvent.KEYCODE_ENTER, false), enterUp);
            handler.postDelayed(() -> sendingCommand = false, enterUp + 30L);
        }

        private static int charToKeyCode(char ch) {
            if (ch >= 'a' && ch <= 'z') return KeyEvent.KEYCODE_A + (ch - 'a');
            if (ch >= '0' && ch <= '9') return KeyEvent.KEYCODE_0 + (ch - '0');
            if (ch == ' ') return KeyEvent.KEYCODE_SPACE;
            if (ch == '.') return KeyEvent.KEYCODE_PERIOD;
            if (ch == '-') return KeyEvent.KEYCODE_MINUS;
            return KeyEvent.KEYCODE_UNKNOWN;
        }

        private void drawCrosshair(Canvas canvas, float density) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float s = hud.crosshairSize * density;
            float stroke = Math.max(1.5f, 1.8f * s);
            float outline = stroke + 2.0f;
            float arm = 7.0f * s;
            float gap = 3.0f * s;
            float dotR = 2.0f * s;
            float circleR = 8.5f * s;

            int style = hud.crosshairStyle;
            int color = hud.crosshairColor;

            // Pass 0: dark outline for visibility on bright explosions/skies; Pass 1: chosen color
            for (int pass = 0; pass < 2; pass++) {
                boolean isOutline = (pass == 0);
                paint.setColor(isOutline ? 0xCC000000 : color);
                if (style == HudLayout.CROSSHAIR_DOT || style == HudLayout.CROSSHAIR_CROSS_DOT || style == HudLayout.CROSSHAIR_CIRCLE) {
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy, isOutline ? (dotR + 1.1f) : dotR, paint);
                }
                if (style == HudLayout.CROSSHAIR_CROSS || style == HudLayout.CROSSHAIR_CROSS_DOT) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setStrokeWidth(isOutline ? outline : stroke);
                    canvas.drawLine(cx - gap - arm, cy, cx - gap, cy, paint);
                    canvas.drawLine(cx + gap, cy, cx + gap + arm, cy, paint);
                    canvas.drawLine(cx, cy - gap - arm, cx, cy - gap, paint);
                    canvas.drawLine(cx, cy + gap, cx, cy + gap + arm, paint);
                }
                if (style == HudLayout.CROSSHAIR_CIRCLE) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(isOutline ? outline : stroke);
                    canvas.drawCircle(cx, cy, circleR, paint);
                }
            }
        }

        private static int buttonAccentColor(HudLayout.ButtonId id) {
            switch (id) {
                case FIRE:
                case FIRE_LEFT:
                    return 0xFFFFA726; // UT2004 Amber-Orange
                case ALTFIRE:
                    return 0xFF4FC3F7; // Plasma Cyan
                case JUMP:
                case DODGE:
                    return 0xFF4DD0E1; // Tactical Teal
                case NEXT:
                case PREV:
                case BEST:
                    return 0xFFFFD54F; // Weapon Gold
                default:
                    return 0xFFB8C8DC; // Steel
            }
        }

        private void drawWeaponWheel(Canvas canvas, float density) {
            float outerR = Math.min(safeRect.height() * 0.36f, 118f * density);
            float innerR = outerR * 0.32f;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xCC0D131C);
            canvas.drawCircle(wheelCx, wheelCy, outerR, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f);
            paint.setColor(0xDDFFA726);
            canvas.drawCircle(wheelCx, wheelCy, outerR, paint);
            paint.setStrokeWidth(1.5f);
            paint.setColor(0xAA4FC3F7);
            canvas.drawCircle(wheelCx, wheelCy, innerR, paint);

            RectF arcBox = new RectF(wheelCx - outerR, wheelCy - outerR, wheelCx + outerR, wheelCy + outerR);
            for (int i = 0; i < 8; i++) {
                float startDeg = i * 45f - 22.5f;
                if (i == wheelSelected) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xCCFFA726);
                    canvas.drawArc(arcBox, startDeg, 45f, true, paint);
                }
                double rad = Math.toRadians(i * 45.0);
                double sepRad = Math.toRadians(i * 45.0 - 22.5);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor(0x44FFFFFF);
                canvas.drawLine(
                        wheelCx + (float) (Math.cos(sepRad) * innerR),
                        wheelCy + (float) (Math.sin(sepRad) * innerR),
                        wheelCx + (float) (Math.cos(sepRad) * outerR),
                        wheelCy + (float) (Math.sin(sepRad) * outerR),
                        paint
                );
                float labelR = (innerR + outerR) * 0.54f;
                float lxPos = wheelCx + (float) (Math.cos(rad) * labelR);
                float lyPos = wheelCy + (float) (Math.sin(rad) * labelR);
                textPaint.setColor(i == wheelSelected ? 0xFF0A1018 : 0xFFEAF2FC);
                textPaint.setTextSize(outerR * 0.145f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText(WHEEL_LABELS[i], lxPos, lyPos - (fm.ascent + fm.descent) * 0.5f, textPaint);
            }

            // Center hub
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xF0141D2A);
            canvas.drawCircle(wheelCx, wheelCy, innerR * 0.92f, paint);
            textPaint.setColor(0xFFFFD54F);
            textPaint.setTextSize(innerR * 0.36f);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText("WPN", wheelCx, wheelCy - (fm.ascent + fm.descent) * 0.5f, textPaint);
        }

        private boolean hasActiveLeftStickPointer() {
            for (int i = 0; i < pointers.size(); i++) {
                if (pointers.valueAt(i).role == TouchRole.LEFT_STICK) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasActiveRightLookPointer() {
            for (int i = 0; i < pointers.size(); i++) {
                if (pointers.valueAt(i).role == TouchRole.RIGHT_LOOK) {
                    return true;
                }
            }
            return false;
        }

        private PointerState resolvePointer(float x, float y, long now) {
            if (safeRect.width() <= 1f) updateSafeRect();
            float density = getResources().getDisplayMetrics().density;
            HudLayout.ButtonId hit = null;
            float bestD2 = Float.MAX_VALUE;
            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                if (!hud.isVisible(id)) continue;
                float cx = hud.centerX(safeRect, density, id);
                float cy = hud.centerY(safeRect, density, id);
                float hitR = hud.buttonRadius(safeRect, density, id) * 1.28f;
                float dx = x - cx;
                float dy = y - cy;
                float d2 = dx * dx + dy * dy;
                if (d2 <= hitR * hitR && d2 < bestD2) {
                    bestD2 = d2;
                    hit = id;
                }
            }
            if (hit != null) {
                return new PointerState(TouchRole.BUTTON, hit, x, y, now);
            }
            if (x < getWidth() * 0.5f) {
                if (hasActiveLeftStickPointer()) {
                    return null;
                }
                return new PointerState(TouchRole.LEFT_STICK, null, x, y, now);
            }
            if (hasActiveRightLookPointer()) {
                return hud.rightFireAssist ? new PointerState(TouchRole.RIGHT_FIRE_ASSIST, null, x, y, now) : null;
            }
            return new PointerState(TouchRole.RIGHT_LOOK, null, x, y, now);
        }

        private void applyTouchLook(float dx, float dy, long dtMs) {
            if (dx == 0f && dy == 0f) return;
            float density = getResources().getDisplayMetrics().density;
            float dtSec = Math.max(0.004f, Math.min(0.10f, dtMs / 1000f));
            float speedDpSec = (float) (Math.hypot(dx, dy) / density) / dtSec;
            float accelNorm = Math.max(0f, Math.min(1.6f, (speedDpSec - 160f) / 600f));
            float mulX = hud.lookSensitivity * (1.0f + hud.lookAcceleration * accelNorm);
            float mulY = mulX * hud.lookSensitivityY;
            nativeTouchLook(dx * mulX, dy * mulY);
        }

        private void moveStick(float x, float y, boolean down) {
            stickActive = down;
            float density = getResources().getDisplayMetrics().density;
            boolean fixedJoy = (hud.moveStyle == HudLayout.MOVE_STYLE_FIXED_JOYSTICK);
            boolean smoothJoy = fixedJoy || (hud.moveStyle == HudLayout.MOVE_STYLE_FLOATING_JOYSTICK);
            float fullPx;
            float deadPx;
            if (fixedJoy) {
                fullPx = hud.joystickRadius(safeRect, density);
                deadPx = Math.max(4.0f * density, fullPx * 0.10f);
            } else if (smoothJoy || vehicleMode) {
                fullPx = 46.0f * density;
                deadPx = 4.5f * density;
            } else {
                fullPx = moveFullTiltDp * density;
                deadPx = moveDeadZoneDp * density;
            }
            float dx = x - leftBaseX;
            float dy = y - leftBaseY;
            float dist = (float) Math.hypot(dx, dy);
            if (dist > fullPx) {
                if (smoothJoy || vehicleMode) {
                    // Fixed base while dragging: clamp thumb inside ring without drifting the center
                    float scale = fullPx / dist;
                    dx *= scale;
                    dy *= scale;
                    dist = fullPx;
                } else {
                    float excess = (dist - fullPx) / dist;
                    leftBaseX += dx * excess;
                    leftBaseY += dy * excess;
                    dx -= dx * excess;
                    dy -= dy * excess;
                    dist = fullPx;
                }
            }
            stickThumbX = leftBaseX + dx;
            stickThumbY = leftBaseY + dy;

            float mag = (!down || dist <= deadPx) ? 0.0f : (dist - deadPx) / (fullPx - deadPx);
            float rawX = mag > 0.0f ? (dx / dist) * mag : 0.0f;
            float rawY = mag > 0.0f ? (dy / dist) * mag : 0.0f;
            if (vehicleMode) {
                // Smooth quadratic steering curve on X for precise vehicle control
                float absX = Math.abs(rawX);
                lx = Math.signum(rawX) * (0.35f * absX + 0.65f * absX * absX);
                ly = rawY;
            } else {
                lx = rawX;
                ly = rawY;
            }
            nativeTouchAxis(0, lx);
            nativeTouchAxis(1, ly);
        }

        private void triggerDodge() {
            long now = SystemClock.uptimeMillis();
            if (now - lastDodgeMs < 250L) {
                return;
            }
            lastDodgeMs = now;
            final int keyCode;
            if (Math.abs(lx) > Math.abs(ly) && Math.abs(lx) > 0.25f) {
                keyCode = lx < 0 ? KeyEvent.KEYCODE_A : KeyEvent.KEYCODE_D;
            } else if (ly > 0.25f) {
                keyCode = KeyEvent.KEYCODE_S;
            } else {
                keyCode = KeyEvent.KEYCODE_W;
            }
            sendSdlKey(keyCode, true);
            handler.postDelayed(() -> sendSdlKey(keyCode, false), 28L);
            handler.postDelayed(() -> sendSdlKey(keyCode, true), 62L);
            handler.postDelayed(() -> sendSdlKey(keyCode, false), 102L);
        }

        private void tapSdlKey(final int keyCode) {
            sendSdlKey(keyCode, true);
            handler.postDelayed(() -> sendSdlKey(keyCode, false), 40L);
        }

        private void updateWheelSelection(float x, float y) {
            float density = getResources().getDisplayMetrics().density;
            float dx = x - wheelCx;
            float dy = y - wheelCy;
            float dist = (float) Math.hypot(dx, dy);
            if (dist < 22f * density) {
                wheelSelected = -1;
                return;
            }
            double deg = Math.toDegrees(Math.atan2(dy, dx));
            if (deg < 0) deg += 360.0;
            wheelSelected = ((int) Math.floor((deg + 22.5) / 45.0)) % 8;
        }

        private void updateMenuBarRects(float density) {
            float btnH = Math.min(30f * density, safeRect.height() * 0.085f);
            menuExpandRect.set(safeRect.left + 4f * density, safeRect.top + 2f * density,
                    safeRect.left + 4f * density + 36f * density, safeRect.top + 2f * density + btnH);
            int count = MENU_BAR_LABELS.length;
            float gap = 5f * density;
            float collapseW = 30f * density;
            float btnW = Math.min(56f * density, (safeRect.width() * 0.68f - collapseW - gap * (count - 1)) / (count - 1));
            float totalW = collapseW + (count - 1) * btnW + (count - 1) * gap;
            float curX = safeRect.centerX() - totalW * 0.5f;
            float top = safeRect.top + 2f * density;
            for (int i = 0; i < count; i++) {
                float w = (i == 0) ? collapseW : btnW;
                menuBarRects[i].set(curX, top, curX + w, top + btnH);
                curX += w + gap;
            }
        }

        private void drawMenuOverlay(Canvas canvas) {
            float density = getResources().getDisplayMetrics().density;
            updateMenuBarRects(density);
            float corner = 7f * density;

            if (menuBarCollapsed) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xB8141C28);
                canvas.drawRoundRect(menuExpandRect, corner, corner, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.5f, 1.4f * density));
                paint.setColor(0xCC4FC3F7);
                canvas.drawRoundRect(menuExpandRect, corner, corner, paint);
                textPaint.setColor(0xFFEAF2FC);
                textPaint.setTextSize(menuExpandRect.height() * 0.48f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText("☰", menuExpandRect.centerX(), menuExpandRect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
            } else {
                for (int i = 0; i < MENU_BAR_LABELS.length; i++) {
                    RectF r = menuBarRects[i];
                    boolean isPressed = (i == menuBarPressed);
                    boolean isModeActive = (i == 1 && menuTrackpadMode);
                    String label = (i == 1) ? (menuTrackpadMode ? "MOUSE" : "TOUCH") : MENU_BAR_LABELS[i];

                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(isPressed ? 0xDD4FC3F7 : (isModeActive ? 0xC41E3A54 : 0xAC141C28));
                    canvas.drawRoundRect(r, corner, corner, paint);

                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.5f, 1.4f * density));
                    paint.setColor(isModeActive || isPressed ? 0xEE4FC3F7 : 0x77B8C8DC);
                    canvas.drawRoundRect(r, corner, corner, paint);

                    textPaint.setColor(isPressed ? 0xFF0A1018 : 0xFFEAF2FC);
                    textPaint.setTextSize(r.height() * 0.42f);
                    Paint.FontMetrics fm = textPaint.getFontMetrics();
                    canvas.drawText(label, r.centerX(), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
                }
            }

            // Crisp visual pointer helper when using virtual trackpad mode
            if (menuTrackpadMode && cursorInit) {
                float cr = 7f * density;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f * density);
                paint.setColor(0xDD4FC3F7);
                canvas.drawCircle(cursorX, cursorY, cr, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
                canvas.drawCircle(cursorX, cursorY, 2.2f * density, paint);
            }
        }

        private int hitMenuBar(float x, float y) {
            for (int i = 0; i < menuBarRects.length; i++) {
                if (menuBarRects[i].contains(x, y)) {
                    return i;
                }
            }
            return -1;
        }

        private void ensureCursorInit() {
            if (!cursorInit && getWidth() > 0 && getHeight() > 0) {
                cursorX = getWidth() * 0.5f;
                cursorY = getHeight() * 0.5f;
                cursorInit = true;
            }
        }

        private float toSurfaceX(float viewX) {
            float vw = getWidth();
            float sw = org.libsdl.app.SDLSurface.sSurfaceWidth;
            return (vw > 0f && sw > 0f) ? (viewX * sw / vw) : viewX;
        }

        private float toSurfaceY(float viewY) {
            float vh = getHeight();
            float sh = org.libsdl.app.SDLSurface.sSurfaceHeight;
            return (vh > 0f && sh > 0f) ? (viewY * sh / vh) : viewY;
        }

        private void sendMouseClick(final int button) {
            ensureCursorInit();
            final float sx = toSurfaceX(cursorX);
            final float sy = toSurfaceY(cursorY);
            try {
                SDLActivity.onNativeMouse(button, MotionEvent.ACTION_DOWN, sx, sy, false);
                handler.postDelayed(() -> {
                    try {
                        SDLActivity.onNativeMouse(0, MotionEvent.ACTION_UP, sx, sy, false);
                    } catch (Throwable ignored) {
                    }
                }, 32L);
            } catch (Throwable th) {
                Log.w(TAG, "menu mouse click failed", th);
            }
        }

        private void sendMouseScroll(float delta) {
            try {
                SDLActivity.onNativeMouse(0, MotionEvent.ACTION_SCROLL, 0f, delta, false);
            } catch (Throwable th) {
                Log.w(TAG, "menu mouse scroll failed", th);
            }
        }

        private void handleMenuBarAction(int idx) {
            switch (idx) {
                case 0: // Collapse menu bar
                    menuBarCollapsed = true;
                    break;
                case 1: // Toggle Trackpad / Direct Touch
                    menuTrackpadMode = !menuTrackpadMode;
                    if (menuTrackpadMode) {
                        ensureCursorInit();
                        SDLActivity.onNativeMouse(0, MotionEvent.ACTION_HOVER_MOVE, cursorX, cursorY, false);
                    }
                    break;
                case 2: // Left click at current cursor
                    sendMouseClick(MotionEvent.BUTTON_PRIMARY);
                    break;
                case 3: // Scroll Up
                    sendMouseScroll(2.0f);
                    break;
                case 4: // Scroll Down
                    sendMouseScroll(-2.0f);
                    break;
                case 5: // Soft keyboard
                    try {
                        SDLActivity.showTextInput(0, 0, 100, 40);
                    } catch (Throwable th) {
                        Log.w(TAG, "showTextInput failed", th);
                    }
                    break;
                case 6: // ESC
                    sendEscapeTap();
                    break;
                default:
                    break;
            }
        }

        private boolean handleMenuTouch(MotionEvent event) {
            float density = getResources().getDisplayMetrics().density;
            updateMenuBarRects(density);
            int action = event.getActionMasked();
            int index = event.getActionIndex();
            int pointerId = (index >= 0 && index < event.getPointerCount()) ? event.getPointerId(index) : -1;
            long now = SystemClock.uptimeMillis();

            // 0. If menu bar is collapsed, check expand button in top-left corner
            if (menuBarCollapsed) {
                if (action == MotionEvent.ACTION_DOWN && menuExpandRect.contains(event.getX(0), event.getY(0))) {
                    menuBarCollapsed = false;
                    invalidate();
                    return true;
                }
            } else {
                // 1. Check floating menu bar (index 2 is CLICK for hold-and-drag)
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                    float px = event.getX(index);
                    float py = event.getY(index);
                    int hit = hitMenuBar(px, py);
                    if (hit == 2 && !menuClickHeld) {
                        menuClickHeld = true;
                        menuClickPointerId = pointerId;
                        menuBarPressed = 2;
                        ensureCursorInit();
                        try {
                            SDLActivity.onNativeMouse(MotionEvent.BUTTON_PRIMARY, MotionEvent.ACTION_DOWN, toSurfaceX(cursorX), toSurfaceY(cursorY), false);
                        } catch (Throwable ignored) {}
                        invalidate();
                        return true;
                    }
                    if (action == MotionEvent.ACTION_DOWN && hit >= 0) {
                        menuBarPressed = hit;
                        invalidate();
                        return true;
                    }
                }

                if (menuClickHeld && pointerId == menuClickPointerId
                        && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL)) {
                    menuClickHeld = false;
                    menuClickPointerId = -1;
                    if (menuBarPressed == 2) menuBarPressed = -1;
                    try {
                        SDLActivity.onNativeMouse(0, MotionEvent.ACTION_UP, toSurfaceX(cursorX), toSurfaceY(cursorY), false);
                    } catch (Throwable ignored) {}
                    invalidate();
                    return true;
                }

                if (menuBarPressed >= 0 && menuBarPressed != 2) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        int btn = menuBarPressed;
                        menuBarPressed = -1;
                        if (action == MotionEvent.ACTION_UP && hitMenuBar(event.getX(index), event.getY(index)) == btn) {
                            handleMenuBarAction(btn);
                        }
                        invalidate();
                    }
                    return true;
                }
            }

            // 2. Two-finger scroll & right-click (when CLICK is not being held)
            if (!menuClickHeld && action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 2) {
                menuTwoFinger = true;
                menuTwoFingerMoved = false;
                menuTwoFingerDownMs = now;
                menuTwoFingerLastY = (event.getY(0) + event.getY(1)) * 0.5f;
                menuScrollAccum = 0f;
                return true;
            }
            if (menuTwoFinger) {
                if (action == MotionEvent.ACTION_MOVE && event.getPointerCount() >= 2) {
                    float midY = (event.getY(0) + event.getY(1)) * 0.5f;
                    float dy = midY - menuTwoFingerLastY;
                    menuTwoFingerLastY = midY;
                    menuScrollAccum += dy;
                    float stepPx = 18f * density;
                    while (Math.abs(menuScrollAccum) >= stepPx) {
                        float dir = menuScrollAccum > 0 ? 1.0f : -1.0f;
                        sendMouseScroll(dir);
                        menuScrollAccum -= dir * stepPx;
                        menuTwoFingerMoved = true;
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (event.getPointerCount() <= 1 || action == MotionEvent.ACTION_CANCEL) {
                        if (!menuTwoFingerMoved && (now - menuTwoFingerDownMs) < 260L && menuTrackpadMode) {
                            sendMouseClick(MotionEvent.BUTTON_SECONDARY);
                        }
                        menuTwoFinger = false;
                    }
                    return true;
                }
                return true;
            }

            // 3. In Direct Touch mode, let single-finger touches go directly to SDLSurface
            if (!menuTrackpadMode) {
                return false;
            }

            // 4. Virtual Trackpad Mode (1-finger move cursor, tap = left click; drag while holding CLICK = drag)
            ensureCursorInit();
            int dragIdx = 0;
            if (menuClickHeld) {
                dragIdx = -1;
                for (int i = 0; i < event.getPointerCount(); i++) {
                    if (event.getPointerId(i) != menuClickPointerId) {
                        dragIdx = i;
                        break;
                    }
                }
                if (dragIdx < 0) return true;
            }

            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    menuDownX = menuLastX = event.getX(dragIdx);
                    menuDownY = menuLastY = event.getY(dragIdx);
                    menuDownMs = now;
                    menuMoved = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float x = event.getX(dragIdx);
                    float y = event.getY(dragIdx);
                    float rawDx = x - menuLastX;
                    float rawDy = y - menuLastY;
                    menuLastX = x;
                    menuLastY = y;
                    if (Math.hypot(x - menuDownX, y - menuDownY) > 10f * density) {
                        menuMoved = true;
                    }
                    // Smooth acceleration for full-screen traversal in 1 swipe while staying precise when slow
                    float moveDp = (float) Math.hypot(rawDx, rawDy) / density;
                    float boost = 1.15f + Math.min(1.35f, Math.max(0f, (moveDp - 2.5f) * 0.14f));
                    cursorX = Math.max(0f, Math.min(getWidth(), cursorX + rawDx * boost));
                    cursorY = Math.max(0f, Math.min(getHeight(), cursorY + rawDy * boost));
                    try {
                        if (menuClickHeld) {
                            SDLActivity.onNativeMouse(MotionEvent.BUTTON_PRIMARY, MotionEvent.ACTION_MOVE, toSurfaceX(cursorX), toSurfaceY(cursorY), false);
                        } else {
                            SDLActivity.onNativeMouse(0, MotionEvent.ACTION_HOVER_MOVE, toSurfaceX(cursorX), toSurfaceY(cursorY), false);
                        }
                    } catch (Throwable ignored) {
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (!menuClickHeld && !menuMoved && (now - menuDownMs) < 250L) {
                        sendMouseClick(MotionEvent.BUTTON_PRIMARY);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    menuMoved = false;
                    return true;
                default:
                    return true;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event == null) return false;
            int action = event.getActionMasked();
            refreshMenuState(action == MotionEvent.ACTION_DOWN);
            if (menuVisible) {
                cheatPanelOpen = false;
                cheatBtnPressed = -1;
                releaseAll();
                pointers.clear();
                return handleMenuTouch(event);
            }
            if (cheatPanelOpen) {
                if (action == MotionEvent.ACTION_DOWN) {
                    float px = event.getX(0);
                    float py = event.getY(0);
                    int hit = -1;
                    for (int i = 0; i < cheatBtnRects.length; i++) {
                        if (cheatBtnRects[i].contains(px, py)) {
                            hit = i;
                            break;
                        }
                    }
                    if (cheatCloseRect.contains(px, py) || !cheatPanelBox.contains(px, py)) {
                        cheatPanelOpen = false;
                        cheatBtnPressed = -1;
                    } else if (hit >= 0) {
                        cheatBtnPressed = hit;
                    }
                    invalidate();
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    int btn = cheatBtnPressed;
                    cheatBtnPressed = -1;
                    if (action == MotionEvent.ACTION_UP && btn >= 0 && btn < CHEAT_ITEMS.length) {
                        cheatPanelOpen = false;
                        sendConsoleCommand(CHEAT_ITEMS[btn][1]);
                    }
                    invalidate();
                    return true;
                }
                return true;
            }
            int index = event.getActionIndex();
            int pointerId = (index < 0 || index >= event.getPointerCount()) ? -1 : event.getPointerId(index);
            long now = SystemClock.uptimeMillis();
            PointerState existing = pointerId >= 0 ? pointers.get(pointerId) : null;

            if (revealing) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    revealing = false;
                }
                return true;
            }
            if (padHidden) {
                if (action == MotionEvent.ACTION_DOWN) {
                    padHidden = false;
                    invalidate();
                    if (!active(true)) return false;
                    revealing = true;
                    return true;
                }
                return active(false);
            }

            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (!active(true)) {
                    releaseAll();
                    pointers.clear();
                    return false;
                }
                float px = event.getX(index);
                float py = event.getY(index);
                // Dynamic SEAT button check when Vehicle Mode is active
                if (vehicleMode && !seatBtnRect.isEmpty() && seatBtnRect.contains(px, py)) {
                    seatBtnPressed = true;
                    seatBtnPointerId = pointerId;
                    seatToggle = !seatToggle;
                    tapSdlKey(seatToggle ? KeyEvent.KEYCODE_2 : KeyEvent.KEYCODE_1);
                    invalidate();
                    return true;
                }
                PointerState state = resolvePointer(px, py, now);
                if (state == null) {
                    return true;
                }
                pointers.put(pointerId, state);
                if (state.role == TouchRole.LEFT_STICK) {
                    if (hud.moveStyle == HudLayout.MOVE_STYLE_FIXED_JOYSTICK) {
                        float density = getResources().getDisplayMetrics().density;
                        leftBaseX = hud.joyCenterX(safeRect, density);
                        leftBaseY = hud.joyCenterY(safeRect, density);
                    } else {
                        leftBaseX = px;
                        leftBaseY = py;
                    }
                    stickThumbX = px;
                    stickThumbY = py;
                }
                if (state.role == TouchRole.RIGHT_FIRE_ASSIST) {
                    rightFireAssistCount++;
                    syncFire();
                } else {
                    updatePointer(pointerId, state, px, py, now, true);
                }
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                if (pointers.size() == 0 && !active(true)) {
                    return false;
                }
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int pid = event.getPointerId(i);
                    PointerState st = pointers.get(pid);
                    if (st != null && st.role != TouchRole.RIGHT_FIRE_ASSIST) {
                        updatePointer(pid, st, event.getX(i), event.getY(i), now, true);
                    }
                }
                if (wheelOpen) invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_CANCEL) {
                releaseAll();
                pointers.clear();
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
                if (seatBtnPressed && pointerId == seatBtnPointerId) {
                    seatBtnPressed = false;
                    seatBtnPointerId = -1;
                    invalidate();
                    return true;
                }
                if (existing != null) {
                    if (existing.role == TouchRole.RIGHT_FIRE_ASSIST) {
                        if (rightFireAssistCount > 0) rightFireAssistCount--;
                        syncFire();
                    } else {
                        updatePointer(pointerId, existing, event.getX(index), event.getY(index), now, false);
                    }
                    pointers.remove(pointerId);
                    invalidate();
                    return true;
                }
                if (!active(true)) return false;
            }

            return pointers.size() > 0;
        }

        private void syncFire() {
            boolean want = fireRight || fireLeft || rightFireAssistCount > 0;
            if (fire != want) {
                fire = want;
                nativeTouchButton(BTN_FIRE, want);
            }
            anyFireActive = fire || altFire;
        }

        private void updatePointer(int pointerId, PointerState state, float x, float y, long now, boolean down) {
            float dx = x - state.lastX;
            float dy = y - state.lastY;
            long dt = Math.max(1L, now - state.lastMs);
            state.lastX = x;
            state.lastY = y;
            state.lastMs = now;

            if (state.role == TouchRole.LEFT_STICK) {
                moveStick(x, y, down);
                return;
            }
            if (state.role == TouchRole.RIGHT_LOOK) {
                if (down) {
                    applyTouchLook(dx, dy, dt);
                }
                return;
            }
            if (state.role == TouchRole.BUTTON && state.button != null) {
                // Aim-on-Fire with 4dp micro-jitter deadzone so precision tap-shots don't nudge aim
                if (down && hud.aimOnFire
                        && (state.button == HudLayout.ButtonId.FIRE || state.button == HudLayout.ButtonId.ALTFIRE)) {
                    float density = getResources().getDisplayMetrics().density;
                    if (!state.aimOnFireEngaged && Math.hypot(x - state.startX, y - state.startY) >= 4f * density) {
                        state.aimOnFireEngaged = true;
                    }
                    if (state.aimOnFireEngaged) {
                        applyTouchLook(dx, dy, dt);
                    }
                }

                // Radial Weapon Wheel on hold/drag of NEXT button
                if (state.button == HudLayout.ButtonId.NEXT) {
                    handleWeaponButton(pointerId, state, x, y, now, down);
                    return;
                }

                handleButton(state.button, down);
            }
        }

        private void openWeaponWheel(int pointerId, float cx, float cy) {
            if (wheelOpen) return;
            float density = getResources().getDisplayMetrics().density;
            wheelOpen = true;
            wheelPointerId = pointerId;
            float outerR = Math.min(safeRect.height() * 0.36f, 118f * density);
            wheelCx = Math.max(safeRect.left + outerR + 8f, Math.min(safeRect.right - outerR - 8f, cx));
            wheelCy = Math.max(safeRect.top + outerR + 8f, Math.min(safeRect.bottom - outerR - 8f, cy));
            wheelSelected = -1;
            invalidate();
        }

        private void cancelPendingWheel() {
            if (pendingWheelOpen != null) {
                handler.removeCallbacks(pendingWheelOpen);
                pendingWheelOpen = null;
            }
        }

        private void handleWeaponButton(int pointerId, PointerState state, float x, float y, long now, boolean down) {
            float density = getResources().getDisplayMetrics().density;
            if (down) {
                boolean wasDown = Boolean.TRUE.equals(pressedMap.get(HudLayout.ButtonId.NEXT));
                pressedMap.put(HudLayout.ButtonId.NEXT, Boolean.TRUE);
                if (!wasDown) {
                    cancelPendingWheel();
                    pendingWheelOpen = () -> {
                        if (Boolean.TRUE.equals(pressedMap.get(HudLayout.ButtonId.NEXT)) && !wheelOpen) {
                            openWeaponWheel(pointerId, state.startX, state.startY);
                        }
                    };
                    handler.postDelayed(pendingWheelOpen, 170L);
                }
                float dragDist = (float) Math.hypot(x - state.startX, y - state.startY);
                if (!wheelOpen && dragDist > 16f * density) {
                    cancelPendingWheel();
                    openWeaponWheel(pointerId, state.startX, state.startY);
                }
                if (wheelOpen && wheelPointerId == pointerId) {
                    updateWheelSelection(x, y);
                }
            } else {
                cancelPendingWheel();
                pressedMap.put(HudLayout.ButtonId.NEXT, Boolean.FALSE);
                if (wheelOpen && wheelPointerId == pointerId) {
                    int sel = wheelSelected;
                    wheelOpen = false;
                    wheelPointerId = -1;
                    wheelSelected = -1;
                    if (sel >= 0 && sel < WHEEL_KEYCODES.length) {
                        tapSdlKey(WHEEL_KEYCODES[sel]);
                    }
                } else {
                    // Quick tap -> standard Next Weapon
                    nativeTouchButton(BTN_NEXTWEAPON, true);
                }
            }
        }

        private void handleButton(HudLayout.ButtonId id, boolean down) {
            boolean wasPressed = Boolean.TRUE.equals(pressedMap.get(id));
            pressedMap.put(id, down);
            switch (id) {
                case FIRE:
                    if (fireRight != down) {
                        fireRight = down;
                        syncFire();
                    }
                    break;
                case FIRE_LEFT:
                    if (fireLeft != down) {
                        fireLeft = down;
                        syncFire();
                    }
                    break;
                case ALTFIRE:
                    if (altFire != down) {
                        altFire = down;
                        nativeTouchButton(BTN_ALTFIRE, down);
                        anyFireActive = fire || altFire;
                    }
                    break;
                case JUMP:
                    if (jump != down) {
                        jump = down;
                        nativeTouchButton(BTN_JUMP, down);
                    }
                    break;
                case DODGE:
                    if (down && !wasPressed) {
                        triggerDodge();
                    }
                    break;
                case CROUCH:
                    if (hud.toggleCrouch) {
                        if (down && !crouch) {
                            crouchToggled = !crouchToggled;
                            nativeTouchButton(BTN_CROUCH, crouchToggled);
                        }
                        crouch = down;
                    } else if (crouch != down) {
                        crouch = down;
                        nativeTouchButton(BTN_CROUCH, down);
                    }
                    break;
                case MENU:
                    if (menu != down) {
                        menu = down;
                        nativeTouchButton(BTN_MENU, down);
                    }
                    break;
                case PREV:
                    if (keyPrev != down) {
                        keyPrev = down;
                        sendSdlKey(KeyEvent.KEYCODE_B, down);
                    }
                    break;
                case USE:
                    if (keyUse != down) {
                        keyUse = down;
                        sendSdlKey(KeyEvent.KEYCODE_E, down);
                    }
                    break;
                case DRIVE:
                    if (down && !wasPressed) {
                        vehicleMode = !vehicleMode;
                        seatToggle = false;
                    }
                    break;
                case BEST:
                    if (keyBest != down) {
                        keyBest = down;
                        sendSdlKey(KeyEvent.KEYCODE_G, down);
                    }
                    break;
                case SCORES:
                    if (keyScores != down) {
                        keyScores = down;
                        sendSdlKey(KeyEvent.KEYCODE_F1, down);
                    }
                    break;
                case CAM:
                    if (keyCam != down) {
                        keyCam = down;
                        sendSdlKey(KeyEvent.KEYCODE_F4, down);
                    }
                    break;
                case CHEATS:
                    if (down && !wasPressed) {
                        cheatPanelOpen = !cheatPanelOpen;
                        cheatBtnPressed = -1;
                        if (cheatPanelOpen) {
                            releaseAll();
                            pointers.clear();
                        }
                    }
                    break;
                default:
                    break;
            }
        }

        private void sendSdlKey(int keyCode, boolean down) {
            try {
                if (down) {
                    SDLActivity.onNativeKeyDown(keyCode);
                } else {
                    SDLActivity.onNativeKeyUp(keyCode);
                }
            } catch (Throwable th) {
                Log.w(TAG, "SDL key dispatch failed for keyCode=" + keyCode, th);
            }
        }

        private void releaseAll() {
            cancelPendingWheel();
            seatBtnPressed = false;
            seatBtnPointerId = -1;
            stickActive = false;
            wheelOpen = false;
            wheelPointerId = -1;
            wheelSelected = -1;
            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                pressedMap.put(id, Boolean.FALSE);
            }
            if (lx != 0f || ly != 0f) {
                lx = 0f;
                ly = 0f;
                nativeTouchAxis(0, 0f);
                nativeTouchAxis(1, 0f);
            }
            if (fire || fireRight || fireLeft || rightFireAssistCount > 0) {
                fire = false;
                fireRight = false;
                fireLeft = false;
                rightFireAssistCount = 0;
                nativeTouchButton(BTN_FIRE, false);
            }
            if (altFire) {
                altFire = false;
                nativeTouchButton(BTN_ALTFIRE, false);
            }
            anyFireActive = false;
            if (jump) {
                jump = false;
                nativeTouchButton(BTN_JUMP, false);
            }
            if (crouch || crouchToggled) {
                crouch = false;
                crouchToggled = false;
                nativeTouchButton(BTN_CROUCH, false);
            }
            if (menu) {
                menu = false;
                nativeTouchButton(BTN_MENU, false);
            }
            if (keyPrev) {
                keyPrev = false;
                sendSdlKey(KeyEvent.KEYCODE_B, false);
            }
            if (keyUse) {
                keyUse = false;
                sendSdlKey(KeyEvent.KEYCODE_E, false);
            }
            if (keyBest) {
                keyBest = false;
                sendSdlKey(KeyEvent.KEYCODE_G, false);
            }
            if (keyScores) {
                keyScores = false;
                sendSdlKey(KeyEvent.KEYCODE_F1, false);
            }
            if (keyCam) {
                keyCam = false;
                sendSdlKey(KeyEvent.KEYCODE_F4, false);
            }
        }
    }
}
