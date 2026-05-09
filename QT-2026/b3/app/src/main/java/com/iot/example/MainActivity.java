package com.iot.example;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraInfoUnavailableException;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private static final int REQUEST_CAMERA_PERMISSION = 1001;
    private static final long CAMERA_HAND_COOLDOWN_MS = 1500L;
    private static final long ROTATION_COOLDOWN_MS = 600L;
    private static final long VOLUME_REPEAT_INTERVAL_MS = 1000L;
    private static final int VOLUME_STEP_REPEAT_COUNT = 2;
    private static final float TILT_THRESHOLD = 2.5f;
    private static final float FILTER_ALPHA = 0.8f;
    private static final float CAMERA_HAND_PRESENT_WEIGHT_THRESHOLD = 12000f;
    private static final float CAMERA_HAND_CLEAR_WEIGHT_THRESHOLD = 9000f;
    private static final int TV_NETWORK_TIMEOUT_MS = 3000;
    private static final int LG_DISCOVERY_TIMEOUT_MS = 3500;
    private static final int LG_WEBSOCKET_PORT = 3000;
    private static final int WOL_PORT = 9;
    private static final String LG_DISCOVERY_ST = "urn:lge-com:service:webos-second-screen:1";
    private static final String PREFS_NAME = "lg_tv_prefs";
    private static final String PREF_WEBOS_CLIENT_KEY = "webos_client_key";

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private AudioManager audioManager;
    private CameraManager cameraManager;
    private WifiManager wifiManager;
    private OrientationEventListener orientationEventListener;
    private ProcessCameraProvider cameraProvider;
    private ExecutorService cameraExecutor;
    private ExecutorService networkExecutor;
    private OkHttpClient okHttpClient;

    private TextView textGestureStatus;
    private TextView textDeviceStatus;
    private TextView textCameraFallbackStatus;
    private TextView textTvDiscoveryStatus;
    private TextView textLog;
    private PreviewView cameraPreviewView;
    private EditText inputAccelX;
    private EditText inputAccelY;
    private EditText inputAccelZ;
    private EditText inputTvEndpoint;
    private EditText inputTvMac;
    private Button buttonToggleCameraGesture;
    private Button buttonToggleVolumeGesture;
    private Button buttonToggleMediaGesture;
    private Button buttonScanLgTv;
    private Button buttonTv;

    private boolean flashlightEnabled;
    private boolean tvPowered;
    private boolean cameraGestureBound;
    private boolean cameraPermissionRequested;
    private boolean cameraGestureEnabled;
    private boolean volumeGestureEnabled;
    private boolean mediaGestureEnabled;
    private boolean handCurrentlyPresent;
    private String cameraIdWithFlash;
    private String discoveredLgTvName;
    private String discoveredLgTvIp;
    private String webOsClientKey;
    private int lastScreenRotation = Surface.ROTATION_0;

    private long lastRotationTime;
    private long lastVolumeStepTime;
    private long lastCameraGestureTime;

    private final float[] gravityComponents = new float[3];
    private final float[] accelerometerBase = new float[3];
    private final float[] latestAccelerometer = new float[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupViews();
        initializeSystemServices();
        initializeSensors();
        initializeSensorBaseInputs();
        setupButtonListeners();
        initializeScreenRotationListener();
        updateGestureToggleButtons();
        startCameraGestureControlIfPossible();
        updateTvDiscoveryStatus(getString(R.string.tv_discovery_idle));
        updateGestureStatus(getString(R.string.gesture_idle));
        updateDeviceStatus(getString(R.string.device_ready));
        updateTvButtonLabel();
        appendLog(getString(R.string.log_app_ready));
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerSensorListeners();
        enableScreenRotationListener();
        startCameraGestureControlIfPossible();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterSensorListeners();
        disableScreenRotationListener();
        stopCameraGesturePreview(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopCameraGesturePreview(false);
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (networkExecutor != null) {
            networkExecutor.shutdown();
        }
    }

    private void setupViews() {
        textGestureStatus = findViewById(R.id.textGestureStatus);
        textDeviceStatus = findViewById(R.id.textDeviceStatus);
        textCameraFallbackStatus = findViewById(R.id.textCameraFallbackStatus);
        textTvDiscoveryStatus = findViewById(R.id.textTvDiscoveryStatus);
        textLog = findViewById(R.id.textLog);
        cameraPreviewView = findViewById(R.id.cameraPreviewView);
        inputAccelX = findViewById(R.id.inputAccelX);
        inputAccelY = findViewById(R.id.inputAccelY);
        inputAccelZ = findViewById(R.id.inputAccelZ);
        inputTvEndpoint = findViewById(R.id.inputTvEndpoint);
        inputTvMac = findViewById(R.id.inputTvMac);
        buttonToggleCameraGesture = findViewById(R.id.buttonToggleCameraGesture);
        buttonToggleVolumeGesture = findViewById(R.id.buttonToggleVolumeGesture);
        buttonToggleMediaGesture = findViewById(R.id.buttonToggleMediaGesture);
        buttonScanLgTv = findViewById(R.id.buttonScanLgTv);
        buttonTv = findViewById(R.id.buttonTv);
    }

    private void initializeSystemServices() {
        sensorManager = getSystemService(SensorManager.class);
        audioManager = getSystemService(AudioManager.class);
        cameraManager = getSystemService(CameraManager.class);
        wifiManager = getApplicationContext().getSystemService(WifiManager.class);
        cameraIdWithFlash = findBackCameraWithFlash();
        cameraExecutor = Executors.newSingleThreadExecutor();
        networkExecutor = Executors.newSingleThreadExecutor();
        okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build();
        SharedPreferences sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        webOsClientKey = sharedPreferences.getString(PREF_WEBOS_CLIENT_KEY, null);
    }

    private void initializeSensors() {
        if (sensorManager == null) {
            appendLog(getString(R.string.log_sensor_manager_missing));
            return;
        }

        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) {
            appendLog(getString(R.string.log_accelerometer_missing));
        }
    }

    private void initializeSensorBaseInputs() {
        populateSensorBaseInputs();
    }

    private void setupButtonListeners() {
        Button buttonCaptureAccelBase = findViewById(R.id.buttonCaptureAccelBase);
        Button buttonApplyBases = findViewById(R.id.buttonApplyBases);
        Button buttonClearLog = findViewById(R.id.buttonClearLog);

        buttonToggleCameraGesture.setOnClickListener(view -> toggleCameraGesture());
        buttonToggleVolumeGesture.setOnClickListener(view -> toggleVolumeGesture());
        buttonToggleMediaGesture.setOnClickListener(view -> toggleMediaGesture());
        buttonScanLgTv.setOnClickListener(view -> scanForLgTv());
        buttonCaptureAccelBase.setOnClickListener(view -> captureAccelerometerBase());
        buttonApplyBases.setOnClickListener(view -> applySensorBaseInputs());
        buttonTv.setOnClickListener(view -> toggleTvPowerOverWifi());
        buttonClearLog.setOnClickListener(view -> textLog.setText(""));
    }

    private void initializeScreenRotationListener() {
        orientationEventListener = new OrientationEventListener(this, SensorManager.SENSOR_DELAY_NORMAL) {
            @Override
            public void onOrientationChanged(int orientation) {
                if (orientation == ORIENTATION_UNKNOWN) {
                    return;
                }

                int currentRotation = getCurrentScreenRotation();
                if (currentRotation != lastScreenRotation) {
                    handleScreenRotationChange(currentRotation);
                }
            }
        };

        if (orientationEventListener.canDetectOrientation()) {
            lastScreenRotation = getCurrentScreenRotation();
        } else {
            orientationEventListener.disable();
            orientationEventListener = null;
            appendLog(getString(R.string.log_orientation_listener_unavailable));
        }
    }

    private void enableScreenRotationListener() {
        if (orientationEventListener != null) {
            orientationEventListener.enable();
        }
    }

    private void disableScreenRotationListener() {
        if (orientationEventListener != null) {
            orientationEventListener.disable();
        }
    }

    private int getCurrentScreenRotation() {
        return getWindowManager().getDefaultDisplay().getRotation();
    }

    private void handleScreenRotationChange(int newRotation) {
        lastScreenRotation = newRotation;

        if (!mediaGestureEnabled
                || (newRotation != Surface.ROTATION_90 && newRotation != Surface.ROTATION_270)
                || isActionOnCooldown(lastRotationTime, ROTATION_COOLDOWN_MS)) {
            return;
        }

        lastRotationTime = SystemClock.elapsedRealtime();
        boolean goNext = newRotation == Surface.ROTATION_90;
        updateGestureStatus(getString(goNext ? R.string.gesture_screen_next : R.string.gesture_screen_previous));
        skipMedia(goNext);
    }

    private void startCameraGestureControlIfPossible() {
        if (!cameraGestureEnabled) {
            updateCameraGestureStatus(getString(R.string.camera_status_disabled));
            return;
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCameraGesturePreview();
        } else {
            updateCameraGestureStatus(getString(R.string.camera_status_waiting_permission));
            requestCameraPermission();
        }
    }

    private void startCameraGesturePreview() {
        if (cameraGestureBound) {
            return;
        }

        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            try {
                cameraProvider = providerFuture.get();
                bindCameraGestureUseCases();
            } catch (ExecutionException | InterruptedException exception) {
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                cameraGestureBound = false;
                updateCameraGestureStatus(getString(R.string.camera_status_unavailable));
                appendLog(getString(R.string.log_camera_bind_error, exception.getMessage()));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraGestureUseCases() {
        if (cameraProvider == null) {
            updateCameraGestureStatus(getString(R.string.camera_status_unavailable));
            appendLog(getString(R.string.log_camera_fallback_unavailable));
            return;
        }

        CameraSelector cameraSelector = selectCameraSelector();
        if (cameraSelector == null) {
            updateCameraGestureStatus(getString(R.string.camera_status_unavailable));
            appendLog(getString(R.string.log_camera_fallback_unavailable));
            return;
        }

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(cameraPreviewView.getSurfaceProvider());

        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        imageAnalysis.setAnalyzer(cameraExecutor, this::analyzeCameraFrame);

        try {
            cameraProvider.unbindAll();
            cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
            cameraGestureBound = true;
            updateCameraGestureStatus(getString(R.string.camera_status_active));
            appendLog(getString(R.string.log_camera_fallback_started));
        } catch (Exception exception) {
            cameraGestureBound = false;
            updateCameraGestureStatus(getString(R.string.camera_status_unavailable));
            appendLog(getString(R.string.log_camera_bind_error, exception.getMessage()));
        }
    }

    private void stopCameraGesturePreview(boolean keepStatusText) {
        if (cameraProvider != null && cameraGestureBound) {
            cameraProvider.unbindAll();
            cameraGestureBound = false;
            if (!keepStatusText) {
                updateCameraGestureStatus(getString(R.string.camera_status_stopped));
                appendLog(getString(R.string.log_camera_fallback_stopped));
            }
        }
    }

    private CameraSelector selectCameraSelector() {
        if (cameraProvider == null) {
            return null;
        }

        try {
            if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                return CameraSelector.DEFAULT_FRONT_CAMERA;
            }
            if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                return CameraSelector.DEFAULT_BACK_CAMERA;
            }
        } catch (CameraInfoUnavailableException exception) {
            appendLog(getString(R.string.log_camera_bind_error, exception.getMessage()));
        }

        return null;
    }

    private void analyzeCameraFrame(ImageProxy imageProxy) {
        try {
            ImageProxy.PlaneProxy[] planes = imageProxy.getPlanes();
            if (planes.length == 0) {
                return;
            }

            ByteBuffer buffer = planes[0].getBuffer();
            byte[] imageBytes = new byte[buffer.remaining()];
            buffer.get(imageBytes);

            int width = imageProxy.getWidth();
            int height = imageProxy.getHeight();
            int rowStride = planes[0].getRowStride();
            int pixelStride = planes[0].getPixelStride();
            if (width <= 0 || height <= 0) {
                return;
            }

            int left = width / 6;
            int right = (width * 5) / 6;
            int top = height / 4;
            int bottom = (height * 3) / 4;
            float totalWeight = 0f;

            for (int y = top; y < bottom; y += 8) {
                int rowOffset = y * rowStride;
                for (int x = left; x < right; x += 8) {
                    int bufferIndex = rowOffset + (x * pixelStride);
                    if (bufferIndex < 0 || bufferIndex >= imageBytes.length) {
                        continue;
                    }

                    int luminance = imageBytes[bufferIndex] & 0xFF;
                    int darkness = 255 - luminance;
                    if (darkness < 150) {
                        continue;
                    }

                    totalWeight += darkness;
                }
            }

            processCameraHandPresenceSample(totalWeight);
        } catch (Exception exception) {
            runOnUiThread(() -> appendLog(getString(R.string.log_camera_analysis_error, exception.getMessage())));
        } finally {
            imageProxy.close();
        }
    }

    private synchronized void processCameraHandPresenceSample(float totalWeight) {
        if (!cameraGestureEnabled) {
            return;
        }

        long now = SystemClock.elapsedRealtime();

        if (totalWeight <= CAMERA_HAND_CLEAR_WEIGHT_THRESHOLD) {
            handCurrentlyPresent = false;
            return;
        }

        if (totalWeight < CAMERA_HAND_PRESENT_WEIGHT_THRESHOLD || handCurrentlyPresent) {
            return;
        }

        if (isActionOnCooldown(lastCameraGestureTime, CAMERA_HAND_COOLDOWN_MS)) {
            return;
        }

        handCurrentlyPresent = true;
        lastCameraGestureTime = now;
        runOnUiThread(this::handleFlashHandPresence);
    }

    private void requestCameraPermission() {
        if (cameraPermissionRequested) {
            return;
        }

        cameraPermissionRequested = true;
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA_PERMISSION);
        appendLog(getString(R.string.log_camera_permission_requested));
    }

    private void registerSensorListeners() {
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    private void unregisterSensorListeners() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, latestAccelerometer, 0, latestAccelerometer.length);
            handleAccelerometerGesture(event.values[0], event.values[1], event.values[2]);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op.
    }

    private void handleAccelerometerGesture(float x, float y, float z) {
        if (!volumeGestureEnabled) {
            return;
        }

        float adjustedX = applyHighPassFilter(x - accelerometerBase[0], 0);
        applyHighPassFilter(y - accelerometerBase[1], 1);
        applyHighPassFilter(z - accelerometerBase[2], 2);

        if (Math.abs(adjustedX) > TILT_THRESHOLD && !isActionOnCooldown(lastVolumeStepTime, VOLUME_REPEAT_INTERVAL_MS)) {
            lastVolumeStepTime = SystemClock.elapsedRealtime();
            boolean increaseVolume = adjustedX > 0f;
            updateGestureStatus(getString(increaseVolume ? R.string.gesture_tilt_right : R.string.gesture_tilt_left));
            adjustVolume(increaseVolume);
        }
    }

    private float applyHighPassFilter(float value, int axisIndex) {
        gravityComponents[axisIndex] = (FILTER_ALPHA * gravityComponents[axisIndex]) + ((1 - FILTER_ALPHA) * value);
        return value - gravityComponents[axisIndex];
    }

    private boolean isActionOnCooldown(long lastActionTimestamp, long cooldownMillis) {
        return SystemClock.elapsedRealtime() - lastActionTimestamp < cooldownMillis;
    }

    private void captureAccelerometerBase() {
        System.arraycopy(latestAccelerometer, 0, accelerometerBase, 0, accelerometerBase.length);
        Arrays.fill(gravityComponents, 0f);
        populateSensorBaseInputs();
        updateDeviceStatus(getString(R.string.device_sensor_bases_saved));
        appendLog(getString(R.string.log_accelerometer_base_captured));
    }

    private void populateSensorBaseInputs() {
        inputAccelX.setText(formatBaseValue(accelerometerBase[0]));
        inputAccelY.setText(formatBaseValue(accelerometerBase[1]));
        inputAccelZ.setText(formatBaseValue(accelerometerBase[2]));
    }

    private void applySensorBaseInputs() {
        try {
            accelerometerBase[0] = parseBaseValue(inputAccelX);
            accelerometerBase[1] = parseBaseValue(inputAccelY);
            accelerometerBase[2] = parseBaseValue(inputAccelZ);
            Arrays.fill(gravityComponents, 0f);
            updateDeviceStatus(getString(R.string.device_sensor_bases_saved));
            appendLog(getString(R.string.log_sensor_bases_applied));
        } catch (NumberFormatException exception) {
            updateDeviceStatus(getString(R.string.device_invalid_sensor_base));
            appendLog(getString(R.string.log_invalid_sensor_base));
        }
    }

    private float parseBaseValue(EditText input) {
        String value = input.getText().toString().trim();
        if (value.isEmpty()) {
            return 0f;
        }
        return Float.parseFloat(value);
    }

    private String formatBaseValue(float value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private void handleFlashHandPresence() {
        updateGestureStatus(getString(R.string.gesture_hand_detected));
        toggleFlashlight();
    }

    private void toggleFlashlight() {
        if (cameraManager == null || cameraIdWithFlash == null) {
            updateDeviceStatus(getString(R.string.device_flash_unavailable));
            appendLog(getString(R.string.log_flash_unavailable));
            return;
        }

        try {
            flashlightEnabled = !flashlightEnabled;
            cameraManager.setTorchMode(cameraIdWithFlash, flashlightEnabled);
            String stateLabel = getString(flashlightEnabled ? R.string.state_on : R.string.state_off);
            updateDeviceStatus(getString(R.string.device_flash_state, stateLabel));
            appendLog(getString(R.string.log_flash_toggle, stateLabel));
        } catch (CameraAccessException exception) {
            updateDeviceStatus(getString(R.string.device_flash_error));
            appendLog(getString(R.string.log_flash_error, exception.getMessage()));
        }
    }

    private String findBackCameraWithFlash() {
        if (cameraManager == null) {
            return null;
        }

        try {
            for (String cameraId : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
                Boolean flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flashAvailable)
                        && lensFacing != null
                        && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                    return cameraId;
                }
            }
        } catch (CameraAccessException exception) {
            appendLog(getString(R.string.log_camera_scan_error, exception.getMessage()));
        }

        return null;
    }

    private void adjustVolume(boolean increaseVolume) {
        if (audioManager == null) {
            appendLog(getString(R.string.log_audio_manager_missing));
            return;
        }

        for (int step = 0; step < VOLUME_STEP_REPEAT_COUNT; step++) {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    increaseVolume ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    step == VOLUME_STEP_REPEAT_COUNT - 1 ? AudioManager.FLAG_SHOW_UI : 0
            );
        }

        String directionLabel = getString(increaseVolume ? R.string.volume_up : R.string.volume_down);
        updateDeviceStatus(getString(R.string.device_volume_state, directionLabel));
        appendLog(getString(R.string.log_volume_action, directionLabel));
    }

    private void skipMedia(boolean goNext) {
        if (audioManager != null) {
            dispatchMediaKey(goNext ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        }

        String mediaCommand = getString(goNext ? R.string.media_next : R.string.media_previous);
        updateDeviceStatus(getString(R.string.device_media_state, mediaCommand));
        appendLog(getString(R.string.log_media_action, mediaCommand));
    }

    private void dispatchMediaKey(int keyCode) {
        long eventTime = SystemClock.uptimeMillis();
        audioManager.dispatchMediaKeyEvent(new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0));
        audioManager.dispatchMediaKeyEvent(new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0));
    }

    private void toggleTvPowerOverWifi() {
        String endpoint = resolveTvEndpoint();
        if (endpoint.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_endpoint_missing));
            appendLog(getString(R.string.log_tv_endpoint_missing));
            return;
        }

        if (!tvPowered) {
            String macAddress = inputTvMac.getText().toString().trim();
            if (macAddress.isEmpty()) {
                updateDeviceStatus(getString(R.string.device_tv_mac_missing));
                appendLog(getString(R.string.device_tv_mac_missing));
                return;
            }

            updateDeviceStatus(getString(R.string.device_tv_request, getString(R.string.state_on)));
            appendLog(getString(R.string.log_lg_wol_request, macAddress, endpoint));
            networkExecutor.submit(() -> {
                try {
                    sendWakeOnLanPacket(macAddress);
                    runOnUiThread(() -> {
                        tvPowered = true;
                        updateTvButtonLabel();
                        updateDeviceStatus(getString(R.string.device_tv_wake_sent));
                        appendLog(getString(R.string.log_lg_wol_success));
                    });
                } catch (IOException exception) {
                    runOnUiThread(() -> {
                        updateDeviceStatus(getString(R.string.device_tv_error, exception.getMessage()));
                        appendLog(getString(R.string.log_tv_failure, exception.getMessage()));
                    });
                }
            });
            return;
        }

        updateDeviceStatus(getString(R.string.device_tv_request, getString(R.string.state_off)));
        appendLog(getString(R.string.log_lg_power_off_request, endpoint));
        appendLog(getString(R.string.log_lg_pairing_prompt));
        networkExecutor.submit(() -> {
            String errorMessage = sendLgPowerOffCommand(endpoint);
            runOnUiThread(() -> {
                if (errorMessage == null) {
                    tvPowered = false;
                    updateTvButtonLabel();
                    updateDeviceStatus(getString(R.string.device_tv_state, getString(R.string.state_off)));
                    appendLog(getString(R.string.log_tv_success, getString(R.string.state_off)));
                } else {
                    updateDeviceStatus(getString(R.string.device_tv_error, errorMessage));
                    appendLog(getString(R.string.log_tv_failure, errorMessage));
                }
            });
        });
    }

    private String resolveTvEndpoint() {
        String manualEndpoint = inputTvEndpoint.getText().toString().trim();
        if (!manualEndpoint.isEmpty()) {
            return manualEndpoint;
        }
        return discoveredLgTvIp == null ? "" : discoveredLgTvIp;
    }

    private void scanForLgTv() {
        updateTvDiscoveryStatus(getString(R.string.tv_discovery_scanning));
        appendLog(getString(R.string.log_lg_scan_started));

        networkExecutor.submit(() -> {
            WifiManager.MulticastLock multicastLock = null;
            DatagramSocket socket = null;
            try {
                if (wifiManager != null) {
                    multicastLock = wifiManager.createMulticastLock("lg_webos_discovery");
                    multicastLock.setReferenceCounted(false);
                    multicastLock.acquire();
                }

                socket = new DatagramSocket();
                socket.setBroadcast(true);
                socket.setSoTimeout(LG_DISCOVERY_TIMEOUT_MS);

                String requestBody = "M-SEARCH * HTTP/1.1\r\n"
                        + "HOST: 239.255.255.250:1900\r\n"
                        + "MAN: \"ssdp:discover\"\r\n"
                        + "MX: 2\r\n"
                        + "ST: " + LG_DISCOVERY_ST + "\r\n\r\n";

                byte[] requestBytes = requestBody.getBytes(StandardCharsets.UTF_8);
                DatagramPacket requestPacket = new DatagramPacket(
                        requestBytes,
                        requestBytes.length,
                        InetAddress.getByName("239.255.255.250"),
                        1900
                );
                socket.send(requestPacket);

                long deadline = SystemClock.elapsedRealtime() + LG_DISCOVERY_TIMEOUT_MS;
                while (SystemClock.elapsedRealtime() < deadline) {
                    byte[] responseBytes = new byte[2048];
                    DatagramPacket responsePacket = new DatagramPacket(responseBytes, responseBytes.length);
                    try {
                        socket.receive(responsePacket);
                    } catch (SocketTimeoutException timeoutException) {
                        break;
                    }

                    String responseText = new String(
                            responsePacket.getData(),
                            0,
                            responsePacket.getLength(),
                            StandardCharsets.UTF_8
                    );
                    String serviceType = parseSsdpHeader(responseText, "st");
                    String location = parseSsdpHeader(responseText, "location");
                    if (serviceType == null || location == null || !serviceType.toLowerCase(Locale.US).contains("webos")) {
                        continue;
                    }

                    String ipAddress = new URL(location).getHost();
                    String friendlyName = fetchLgFriendlyName(location);
                    if (friendlyName == null || friendlyName.isEmpty()) {
                        friendlyName = getString(R.string.tv_name_unknown);
                    }

                    String finalFriendlyName = friendlyName;
                    runOnUiThread(() -> {
                        discoveredLgTvIp = ipAddress;
                        discoveredLgTvName = finalFriendlyName;
                        inputTvEndpoint.setText(ipAddress);
                        updateTvDiscoveryStatus(getString(R.string.tv_discovery_found, finalFriendlyName, ipAddress));
                        appendLog(getString(R.string.log_lg_scan_found, finalFriendlyName, ipAddress));
                    });
                    return;
                }

                runOnUiThread(() -> {
                    discoveredLgTvIp = null;
                    discoveredLgTvName = null;
                    updateTvDiscoveryStatus(getString(R.string.tv_discovery_not_found));
                    appendLog(getString(R.string.log_lg_scan_not_found));
                });
            } catch (Exception exception) {
                runOnUiThread(() -> {
                    updateTvDiscoveryStatus(getString(R.string.tv_discovery_error, exception.getMessage()));
                    appendLog(getString(R.string.log_lg_scan_error, exception.getMessage()));
                });
            } finally {
                if (socket != null) {
                    socket.close();
                }
                if (multicastLock != null && multicastLock.isHeld()) {
                    multicastLock.release();
                }
            }
        });
    }

    private String parseSsdpHeader(String response, String headerName) {
        String[] lines = response.split("\\r?\\n");
        String normalizedHeader = headerName.toLowerCase(Locale.US) + ":";
        for (String line : lines) {
            String trimmedLine = line.trim();
            if (trimmedLine.toLowerCase(Locale.US).startsWith(normalizedHeader)) {
                return trimmedLine.substring(normalizedHeader.length()).trim();
            }
        }
        return null;
    }

    private String fetchLgFriendlyName(String locationUrl) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(locationUrl).openConnection();
            connection.setConnectTimeout(TV_NETWORK_TIMEOUT_MS);
            connection.setReadTimeout(TV_NETWORK_TIMEOUT_MS);
            connection.setRequestMethod("GET");
            connection.connect();
            try (InputStream inputStream = connection.getInputStream()) {
                String xml = readStreamToString(inputStream);
                String friendlyName = extractXmlTag(xml, "friendlyName");
                if (friendlyName != null && !friendlyName.isEmpty()) {
                    return friendlyName;
                }
                return extractXmlTag(xml, "modelName");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String readStreamToString(InputStream inputStream) throws IOException {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private String extractXmlTag(String xml, String tagName) {
        Pattern pattern = Pattern.compile("<" + tagName + ">([^<]+)</" + tagName + ">", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private void sendWakeOnLanPacket(String macAddress) throws IOException {
        byte[] macBytes = parseMacAddress(macAddress);
        byte[] magicPacket = new byte[6 + (16 * macBytes.length)];
        Arrays.fill(magicPacket, 0, 6, (byte) 0xFF);
        for (int packetIndex = 6; packetIndex < magicPacket.length; packetIndex += macBytes.length) {
            System.arraycopy(macBytes, 0, magicPacket, packetIndex, macBytes.length);
        }

        InetAddress broadcastAddress = getBroadcastAddress();
        DatagramPacket packet = new DatagramPacket(magicPacket, magicPacket.length, broadcastAddress, WOL_PORT);
        try (DatagramSocket datagramSocket = new DatagramSocket()) {
            datagramSocket.setBroadcast(true);
            datagramSocket.send(packet);
        }
    }

    private byte[] parseMacAddress(String macAddress) throws IOException {
        String[] parts = macAddress.replace('-', ':').split(":");
        if (parts.length != 6) {
            throw new IOException("Invalid MAC format");
        }

        byte[] macBytes = new byte[6];
        for (int index = 0; index < parts.length; index++) {
            macBytes[index] = (byte) Integer.parseInt(parts[index], 16);
        }
        return macBytes;
    }

    private InetAddress getBroadcastAddress() throws IOException {
        if (wifiManager == null) {
            return InetAddress.getByName("255.255.255.255");
        }

        DhcpInfo dhcpInfo = wifiManager.getDhcpInfo();
        if (dhcpInfo == null) {
            return InetAddress.getByName("255.255.255.255");
        }

        int broadcast = (dhcpInfo.ipAddress & dhcpInfo.netmask) | ~dhcpInfo.netmask;
        byte[] broadcastBytes = new byte[4];
        for (int index = 0; index < 4; index++) {
            broadcastBytes[index] = (byte) ((broadcast >> (index * 8)) & 0xFF);
        }
        return InetAddress.getByAddress(broadcastBytes);
    }

    private String sendLgPowerOffCommand(String ipAddress) {
        CountDownLatch resultLatch = new CountDownLatch(1);
        AtomicReference<String> errorMessage = new AtomicReference<>("Timed out");
        AtomicBoolean powerCommandSent = new AtomicBoolean(false);

        Request request = new Request.Builder()
                .url("ws://" + ipAddress + ":" + LG_WEBSOCKET_PORT)
                .build();

        WebSocket webSocket = okHttpClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                webSocket.send(buildWebOsRegisterMessage().toString());
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONObject responseJson = new JSONObject(text);
                    String type = responseJson.optString("type");
                    String id = responseJson.optString("id");

                    if ("registered".equals(type)) {
                        JSONObject payload = responseJson.optJSONObject("payload");
                        if (payload != null) {
                            String clientKey = payload.optString("client-key", null);
                            if (clientKey != null && !clientKey.isEmpty()) {
                                webOsClientKey = clientKey;
                                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                        .edit()
                                        .putString(PREF_WEBOS_CLIENT_KEY, clientKey)
                                        .apply();
                            }
                        }

                        if (powerCommandSent.compareAndSet(false, true)) {
                            webSocket.send(buildWebOsPowerOffMessage().toString());
                        }
                        return;
                    }

                    if ("response".equals(type) && "power_off".equals(id)) {
                        errorMessage.set(null);
                        resultLatch.countDown();
                        webSocket.close(1000, "done");
                        return;
                    }

                    if ("error".equals(type)) {
                        errorMessage.set(responseJson.optString("error", "LG TV error"));
                        resultLatch.countDown();
                        webSocket.close(1000, "error");
                    }
                } catch (JSONException exception) {
                    errorMessage.set(exception.getMessage());
                    resultLatch.countDown();
                    webSocket.close(1000, "json_error");
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable throwable, Response response) {
                errorMessage.set(throwable.getMessage());
                resultLatch.countDown();
            }
        });

        try {
            if (!resultLatch.await(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                webSocket.cancel();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            errorMessage.set(exception.getMessage());
        }

        return errorMessage.get();
    }

    private JSONObject buildWebOsRegisterMessage() {
        try {
            JSONObject payload = new JSONObject();
            payload.put("pairingType", "PROMPT");
            if (webOsClientKey != null && !webOsClientKey.isEmpty()) {
                payload.put("client-key", webOsClientKey);
            }

            JSONObject manifest = new JSONObject();
            manifest.put("manifestVersion", 1);
            manifest.put("appVersion", "1.0");
            manifest.put("permissions", new JSONArray()
                    .put("CONTROL_POWER")
                    .put("READ_CURRENT_CHANNEL")
                    .put("READ_POWER_STATE"));
            payload.put("manifest", manifest);

            JSONObject message = new JSONObject();
            message.put("id", "register_0");
            message.put("type", "register");
            message.put("payload", payload);
            return message;
        } catch (JSONException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private JSONObject buildWebOsPowerOffMessage() {
        try {
            JSONObject message = new JSONObject();
            message.put("id", "power_off");
            message.put("type", "request");
            message.put("uri", "ssap://system/turnOff");
            return message;
        } catch (JSONException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void updateGestureStatus(String message) {
        textGestureStatus.setText(getString(R.string.gesture_status_format, message));
    }

    private void toggleCameraGesture() {
        cameraGestureEnabled = !cameraGestureEnabled;
        handCurrentlyPresent = false;
        updateGestureToggleButtons();
        if (cameraGestureEnabled) {
            String status = getString(R.string.gesture_camera_enabled);
            updateGestureStatus(status);
            appendLog(getString(R.string.log_gesture_toggle, status));
            startCameraGestureControlIfPossible();
        } else {
            stopCameraGesturePreview(true);
            updateCameraGestureStatus(getString(R.string.camera_status_disabled));
            String status = getString(R.string.gesture_camera_disabled);
            updateGestureStatus(status);
            appendLog(getString(R.string.log_gesture_toggle, status));
        }
    }

    private void toggleVolumeGesture() {
        volumeGestureEnabled = !volumeGestureEnabled;
        updateGestureToggleButtons();
        String status = getString(volumeGestureEnabled ? R.string.gesture_volume_enabled : R.string.gesture_volume_disabled);
        updateGestureStatus(status);
        appendLog(getString(R.string.log_gesture_toggle, status));
    }

    private void toggleMediaGesture() {
        mediaGestureEnabled = !mediaGestureEnabled;
        updateGestureToggleButtons();
        String status = getString(mediaGestureEnabled ? R.string.gesture_media_enabled : R.string.gesture_media_disabled);
        updateGestureStatus(status);
        appendLog(getString(R.string.log_gesture_toggle, status));
    }

    private void updateGestureToggleButtons() {
        buttonToggleCameraGesture.setText(getString(
                R.string.button_toggle_camera_gesture_format,
                getString(cameraGestureEnabled ? R.string.state_on : R.string.state_off)
        ));
        buttonToggleVolumeGesture.setText(getString(
                R.string.button_toggle_volume_gesture_format,
                getString(volumeGestureEnabled ? R.string.state_on : R.string.state_off)
        ));
        buttonToggleMediaGesture.setText(getString(
                R.string.button_toggle_media_gesture_format,
                getString(mediaGestureEnabled ? R.string.state_on : R.string.state_off)
        ));
    }

    private void updateDeviceStatus(String message) {
        textDeviceStatus.setText(getString(R.string.device_status_format, message));
    }

    private void updateCameraGestureStatus(String message) {
        textCameraFallbackStatus.setText(getString(R.string.camera_status_format, message));
    }

    private void updateTvDiscoveryStatus(String message) {
        textTvDiscoveryStatus.setText(message);
    }

    private void updateTvButtonLabel() {
        buttonTv.setText(getString(tvPowered ? R.string.button_tv_off : R.string.button_tv));
    }

    private void appendLog(String message) {
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String existingText = textLog.getText().toString();
        String nextLine = timestamp + " - " + message + "\n";
        if (existingText.isEmpty()) {
            textLog.setText(nextLine);
        } else {
            textLog.setText(getString(R.string.log_append_format, existingText, nextLine));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            cameraPermissionRequested = false;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                appendLog(getString(R.string.log_camera_permission_granted));
                startCameraGesturePreview();
            } else {
                appendLog(getString(R.string.log_camera_permission_denied));
                updateDeviceStatus(getString(R.string.device_camera_permission_needed));
                updateCameraGestureStatus(getString(R.string.camera_status_waiting_permission));
            }
        }
    }
}
