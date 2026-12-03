package com.ut2004.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.util.EnumMap;

/**
 * Interactive landscape Touch HUD editor with safe-area cutout awareness,
 * 2/3/4-finger presets, drag-and-drop positioning, size, opacity, and toggles.
 */
public class HudEditorActivity extends Activity {
    private HudLayout layout;
    private EditorCanvasView canvasView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }

        layout = HudLayout.load(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF10151E);

        canvasView = new EditorCanvasView(this, layout);
        root.addView(canvasView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Compact floating control bar anchored at top-center
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(0xD418202D);
        int pad = dp(6);
        bar.setPadding(pad * 2, pad, pad * 2, pad);

        TextView title = new TextView(this);
        title.setText(R.string.hud_editor_title);
        title.setTextColor(0xFFE8EEF7);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        title.setGravity(Gravity.CENTER);
        bar.addView(title);

        // Row 1: Sliders + Toggles
        LinearLayout sliders = new LinearLayout(this);
        sliders.setOrientation(LinearLayout.HORIZONTAL);
        sliders.setGravity(Gravity.CENTER_VERTICAL);
        sliders.setPadding(0, dp(3), 0, dp(3));

        sliders.addView(makeBarLabel(getString(R.string.hud_scale)));
        SeekBar scaleBar = new SeekBar(this);
        scaleBar.setMax(90);
        scaleBar.setProgress(Math.round((layout.scale - 0.65f) * 100f));
        scaleBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser) {
                    layout.scale = 0.65f + (p / 100f);
                    canvasView.invalidate();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sliders.addView(scaleBar, new LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView opLbl = makeBarLabel(getString(R.string.hud_opacity));
        opLbl.setPadding(dp(8), 0, dp(3), 0);
        sliders.addView(opLbl);
        SeekBar opBar = new SeekBar(this);
        opBar.setMax(85);
        opBar.setProgress(Math.round((layout.opacity - 0.15f) * 100f));
        opBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser) {
                    layout.opacity = 0.15f + (p / 100f);
                    canvasView.invalidate();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sliders.addView(opBar, new LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT));

        CheckBox extraCheck = new CheckBox(this);
        extraCheck.setText(R.string.hud_extra_buttons);
        extraCheck.setTextColor(0xFFE8EEF7);
        extraCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        extraCheck.setChecked(layout.showExtraButtons);
        extraCheck.setOnCheckedChangeListener((CompoundButton btn, boolean checked) -> {
            layout.showExtraButtons = checked;
            canvasView.invalidate();
        });
        sliders.addView(extraCheck);

        CheckBox leftFireCheck = new CheckBox(this);
        leftFireCheck.setText(R.string.hud_left_fire);
        leftFireCheck.setTextColor(0xFFE8EEF7);
        leftFireCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        leftFireCheck.setChecked(layout.showLeftFire);
        leftFireCheck.setOnCheckedChangeListener((CompoundButton btn, boolean checked) -> {
            layout.showLeftFire = checked;
            canvasView.invalidate();
        });
        sliders.addView(leftFireCheck);

        bar.addView(sliders);

        // Row 2: Presets + Reset + Save
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);

        Runnable syncUi = () -> {
            scaleBar.setProgress(Math.round((layout.scale - 0.65f) * 100f));
            opBar.setProgress(Math.round((layout.opacity - 0.15f) * 100f));
            extraCheck.setChecked(layout.showExtraButtons);
            leftFireCheck.setChecked(layout.showLeftFire);
            canvasView.invalidate();
        };

        actions.addView(makeSmallBtn(R.string.hud_preset_2, v -> {
            layout.applyPreset(HudLayout.PRESET_2_THUMB);
            syncUi.run();
        }));
        actions.addView(makeSmallBtn(R.string.hud_preset_3, v -> {
            layout.applyPreset(HudLayout.PRESET_3_FINGER);
            syncUi.run();
        }));
        actions.addView(makeSmallBtn(R.string.hud_preset_4, v -> {
            layout.applyPreset(HudLayout.PRESET_4_FINGER);
            syncUi.run();
        }));
        actions.addView(makeSmallBtn(R.string.hud_reset, v -> {
            layout.applyPreset(layout.preset);
            syncUi.run();
            Toast.makeText(this, R.string.hud_reset_done, Toast.LENGTH_SHORT).show();
        }));
        actions.addView(makeSmallBtn(R.string.hud_save, v -> {
            layout.save(this);
            Toast.makeText(this, R.string.hud_saved, Toast.LENGTH_SHORT).show();
            finish();
        }));

        bar.addView(actions);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        barLp.topMargin = dp(4);
        root.addView(bar, barLp);

        setContentView(root);
    }

    private Button makeSmallBtn(int textRes, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(textRes);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setOnClickListener(listener);
        return b;
    }

    private TextView makeBarLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFFB8C4D4);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setPadding(0, 0, dp(3), 0);
        return tv;
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private static final class EditorCanvasView extends View {
        private final HudLayout layout;
        private final EnumMap<HudLayout.ButtonId, Bitmap> icons = new EnumMap<>(HudLayout.ButtonId.class);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF safeRect = new RectF();
        private int insetLeft, insetTop, insetRight, insetBottom;
        private HudLayout.ButtonId dragging = null;
        private boolean draggingJoystick = false;

        EditorCanvasView(Context context, HudLayout layout) {
            super(context);
            this.layout = layout;
            textPaint.setTextAlign(Paint.Align.CENTER);
            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                if (id.iconAsset != null) {
                    icons.put(id, loadIcon(context, id.iconAsset));
                }
            }
        }

        private Bitmap loadIcon(Context ctx, String path) {
            try (InputStream in = ctx.getAssets().open(path)) {
                return BitmapFactory.decodeStream(in);
            } catch (Throwable unused) {
                return null;
            }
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
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (safeRect.width() <= 1f) updateSafeRect();

            float density = getResources().getDisplayMetrics().density;

            // Grid + safe-area outline + split line
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setColor(0x20FFFFFF);
            float step = Math.min(w, h) / 10f;
            for (float x = step; x < w; x += step) {
                canvas.drawLine(x, 0, x, h, paint);
            }
            for (float y = step; y < h; y += step) {
                canvas.drawLine(0, y, w, y, paint);
            }

            // Safe area border
            paint.setColor(0x4481D4FA);
            paint.setStrokeWidth(2f);
            canvas.drawRect(safeRect, paint);

            paint.setColor(0x554FC3F7);
            paint.setStrokeWidth(3f);
            canvas.drawLine(w * 0.5f, safeRect.top, w * 0.5f, safeRect.bottom, paint);

            // Zone labels
            textPaint.setColor(0x40FFFFFF);
            textPaint.setTextSize(Math.min(w, h) * 0.042f);
            canvas.drawText(getContext().getString(R.string.hud_zone_move), w * 0.25f, h * 0.62f, textPaint);
            canvas.drawText(getContext().getString(R.string.hud_zone_look), w * 0.75f, h * 0.62f, textPaint);

            int fillAlpha = Math.round(layout.opacity * 110);
            int strokeAlpha = Math.round(layout.opacity * 220);
            int contentAlpha = Math.round(layout.opacity * 230);

            // Draw Fixed Touch Joystick in editor if Fixed Joystick mode is active
            if (layout.moveStyle == HudLayout.MOVE_STYLE_FIXED_JOYSTICK) {
                float jx = layout.joyCenterX(safeRect, density);
                float jy = layout.joyCenterY(safeRect, density);
                float jr = layout.joystickRadius(safeRect, density);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(draggingJoystick ? Color.argb(140, 77, 208, 225) : Color.argb(fillAlpha, 14, 20, 30));
                canvas.drawCircle(jx, jy, jr, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(draggingJoystick ? 5f : 2.8f);
                paint.setColor(draggingJoystick ? 0xFF4DD0E1 : Color.argb(strokeAlpha, 77, 208, 225));
                canvas.drawCircle(jx, jy, jr, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(Math.round(strokeAlpha * 0.55f), 77, 208, 225));
                canvas.drawCircle(jx, jy, jr * 0.36f, paint);
                textPaint.setColor(0xFFEAF2FC);
                textPaint.setTextSize(jr * 0.24f);
                Paint.FontMetrics jfm = textPaint.getFontMetrics();
                canvas.drawText("JOY", jx, jy - (jfm.ascent + jfm.descent) * 0.5f, textPaint);
            }

            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                if (!layout.isVisible(id)) continue;
                float cx = layout.centerX(safeRect, density, id);
                float cy = layout.centerY(safeRect, density, id);
                float r = layout.buttonRadius(safeRect, density, id);
                boolean selected = (id == dragging);
                int accent = buttonAccentColor(id);
                int ar = Color.red(accent);
                int ag = Color.green(accent);
                int ab = Color.blue(accent);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(selected ? Color.argb(175, ar, ag, ab) : Color.argb(fillAlpha, 16, 22, 32));
                canvas.drawCircle(cx, cy, r, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.2f, r * 0.03f));
                paint.setColor(Color.argb(selected ? 210 : Math.round(strokeAlpha * 0.35f), ar, ag, ab));
                canvas.drawCircle(cx, cy, r * 0.86f, paint);

                paint.setStrokeWidth(selected ? 5f : Math.max(2f, r * 0.06f));
                paint.setColor(selected ? accent : Color.argb(strokeAlpha, ar, ag, ab));
                canvas.drawCircle(cx, cy, r, paint);

                Bitmap icon = icons.get(id);
                if (icon != null) {
                    float half = r * 0.58f;
                    rect.set(cx - half, cy - half, cx + half, cy + half);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setAlpha(contentAlpha);
                    canvas.drawBitmap(icon, (Rect) null, rect, paint);
                    paint.setAlpha(255);
                } else {
                    textPaint.setColor(selected ? 0xFF0A1018 : Color.argb(contentAlpha, 238, 245, 255));
                    textPaint.setTextSize(r * 0.36f);
                    Paint.FontMetrics fm = textPaint.getFontMetrics();
                    canvas.drawText(id.label, cx, cy - (fm.ascent + fm.descent) * 0.5f, textPaint);
                }
            }
        }

        private static int buttonAccentColor(HudLayout.ButtonId id) {
            switch (id) {
                case FIRE:
                case FIRE_LEFT:
                    return 0xFFFFA726;
                case ALTFIRE:
                    return 0xFF4FC3F7;
                case JUMP:
                case DODGE:
                    return 0xFF4DD0E1;
                case NEXT:
                case PREV:
                case BEST:
                    return 0xFFFFD54F;
                default:
                    return 0xFFB8C8DC;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (safeRect.width() <= 1f) updateSafeRect();
            float density = getResources().getDisplayMetrics().density;
            float x = event.getX();
            float y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = hitButton(x, y, density);
                    if (dragging == null && layout.moveStyle == HudLayout.MOVE_STYLE_FIXED_JOYSTICK) {
                        float jx = layout.joyCenterX(safeRect, density);
                        float jy = layout.joyCenterY(safeRect, density);
                        float jr = layout.joystickRadius(safeRect, density) * 1.15f;
                        float dx = x - jx;
                        float dy = y - jy;
                        if (dx * dx + dy * dy <= jr * jr) {
                            draggingJoystick = true;
                        }
                    }
                    invalidate();
                    return dragging != null || draggingJoystick;
                case MotionEvent.ACTION_MOVE:
                    if (draggingJoystick) {
                        layout.setJoyCenter(x, y, safeRect);
                        invalidate();
                        return true;
                    }
                    if (dragging != null) {
                        layout.setCenter(dragging, x, y, safeRect);
                        invalidate();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = null;
                    draggingJoystick = false;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(event);
        }

        private HudLayout.ButtonId hitButton(float x, float y, float density) {
            HudLayout.ButtonId best = null;
            float bestDistSq = Float.MAX_VALUE;
            for (HudLayout.ButtonId id : HudLayout.ButtonId.values()) {
                if (!layout.isVisible(id)) continue;
                float cx = layout.centerX(safeRect, density, id);
                float cy = layout.centerY(safeRect, density, id);
                float r = layout.buttonRadius(safeRect, density, id) * 1.25f;
                float dx = x - cx;
                float dy = y - cy;
                float d2 = dx * dx + dy * dy;
                if (d2 <= r * r && d2 < bestDistSq) {
                    bestDistSq = d2;
                    best = id;
                }
            }
            return best;
        }
    }
}
