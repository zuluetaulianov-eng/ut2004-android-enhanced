package com.ut2004.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import java.util.Locale;

final class GyroAim implements SensorEventListener {
    private static final float DEGREES_PER_RADIAN = 57.29578f;
    static final String EXTRA_GYRO_AIM = "com.ut2004.android.GYRO_AIM";
    static final String EXTRA_GYRO_MODE = "com.ut2004.android.GYRO_MODE";
    static final String EXTRA_GYRO_PITCH_SCALE = "com.ut2004.android.GYRO_PITCH_SCALE";
    static final String EXTRA_GYRO_YAW_SCALE = "com.ut2004.android.GYRO_YAW_SCALE";

    static final int MODE_OFF = 0;
    static final int MODE_ALWAYS = 1;
    static final int MODE_WHILE_FIRING = 2;

    static final float SCALE_DEFAULT = 1.0f;
    static final float SCALE_MAX = 5.0f;
    static final float SCALE_MIN = 0.1f;
    private static final String TAG = "UT2004";
    private static final float YAW_RELAX = 1.4142135f;

    private final Display display;
    private final Sensor gravity;
    private final Sensor gyroscope;
    private final float pitchScale;
    private final SensorManager sensors;
    private final float yawScale;
    private final int mode;
    private final float[] up = {0.0f, 0.7071f, 0.7071f};
    private boolean upInScreen = true;
    private long lastNanos = 0;
    private boolean listening = false;

    private static float screenX(float x, float y, int rotation) {
        switch (rotation) {
            case Surface.ROTATION_90: return -y;
            case Surface.ROTATION_180: return -x;
            case Surface.ROTATION_270: return y;
            default: return x;
        }
    }

    private static float screenY(float x, float y, int rotation) {
        switch (rotation) {
            case Surface.ROTATION_90: return x;
            case Surface.ROTATION_180: return -y;
            case Surface.ROTATION_270: return -x;
            default: return y;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    static float scale(float v) {
        return Math.max(SCALE_MIN, Math.min(SCALE_MAX, v));
    }

    static GyroAim fromIntent(Activity activity) {
        Intent intent = activity.getIntent();
        if (intent == null) {
            return null;
        }
        int mode = intent.getIntExtra(EXTRA_GYRO_MODE,
                intent.getBooleanExtra(EXTRA_GYRO_AIM, false) ? MODE_ALWAYS : MODE_OFF);
        if (mode == MODE_OFF) {
            Log.i(TAG, "gyro aiming: off");
            return null;
        }
        return new GyroAim(
                activity,
                mode,
                scale(intent.getFloatExtra(EXTRA_GYRO_YAW_SCALE, SCALE_DEFAULT)),
                scale(intent.getFloatExtra(EXTRA_GYRO_PITCH_SCALE, SCALE_DEFAULT))
        );
    }

    @SuppressWarnings("deprecation")
    private GyroAim(Activity activity, int mode, float yawScale, float pitchScale) {
        this.mode = mode;
        this.yawScale = yawScale;
        this.pitchScale = pitchScale;
        this.display = activity.getWindowManager().getDefaultDisplay();
        this.sensors = (SensorManager) activity.getSystemService(Context.SENSOR_SERVICE);
        this.gyroscope = sensors != null ? sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) : null;
        Sensor g = sensors != null ? sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) : null;
        if (g == null && sensors != null) {
            g = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        this.gravity = g;
        if (this.gyroscope == null) {
            Log.i(TAG, "gyro aiming: on, but the device has no gyroscope");
        } else {
            Log.i(TAG, String.format(Locale.US,
                    "gyro aiming: mode=%d, %.2f horizontal, %.2f vertical (%s)",
                    mode, yawScale, pitchScale, gyroscope.getName()));
        }
    }

    void start() {
        if (listening || gyroscope == null || sensors == null) {
            return;
        }
        lastNanos = 0L;
        sensors.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
        if (gravity != null) {
            sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_GAME);
        }
        listening = true;
    }

    void stop() {
        if (listening && sensors != null) {
            sensors.unregisterListener(this);
            listening = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor == gravity) {
            up[0] = event.values[0];
            up[1] = event.values[1];
            up[2] = event.values[2];
            upInScreen = false;
            return;
        }
        if (event.sensor != gyroscope) {
            return;
        }
        long now = event.timestamp;
        float dt = lastNanos != 0 ? (now - lastNanos) * 1.0E-9f : 0.0f;
        lastNanos = now;
        if (dt <= 0.0f) {
            return;
        }
        if (mode == MODE_WHILE_FIRING && !GameActivity.isAnyFireActive()) {
            return;
        }
        int rotation = display.getRotation();
        float gx = screenX(event.values[0], event.values[1], rotation);
        float gy = screenY(event.values[0], event.values[1], rotation);
        float gz = event.values[2];

        float ux = upInScreen ? up[0] : screenX(up[0], up[1], rotation);
        float uy = upInScreen ? up[1] : screenY(up[0], up[1], rotation);
        float uz = up[2];
        float uLen = (float) Math.sqrt((ux * ux) + (uy * uy) + (uz * uz));
        if (uLen <= 0.0f) {
            return;
        }
        float yawRate = ((uy * gy) + (uz * gz)) / uLen;
        float yaw = -(Math.signum(yawRate) * Math.min(Math.abs(yawRate) * YAW_RELAX, (float) Math.hypot(gy, gz)))
                * dt * DEGREES_PER_RADIAN * yawScale;
        float pitch = gx * dt * DEGREES_PER_RADIAN * pitchScale;
        if (yaw == 0.0f && pitch == 0.0f) {
            return;
        }
        try {
            GameActivity.nativeGyroLook(yaw, pitch);
        } catch (Throwable th) {
            Log.e(TAG, "gyro aiming: no engine to send to", th);
            stop();
        }
    }
}
