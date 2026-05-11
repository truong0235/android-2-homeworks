package com.iot.example;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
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

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private static final String STATE_FLASHLIGHT_ENABLED = "state_flashlight_enabled";
    private static final String STATE_TV_POWERED = "state_tv_powered";
    private static final String STATE_CAMERA_GESTURE_BOUND = "state_camera_gesture_bound";
    private static final String STATE_CAMERA_PERMISSION_REQUESTED = "state_camera_permission_requested";
    private static final String STATE_CAMERA_GESTURE_ENABLED = "state_camera_gesture_enabled";
    private static final String STATE_VOLUME_GESTURE_ENABLED = "state_volume_gesture_enabled";
    private static final String STATE_MEDIA_GESTURE_ENABLED = "state_media_gesture_enabled";
    private static final String STATE_HAND_CURRENTLY_PRESENT = "state_hand_currently_present";
    private static final String STATE_DISCOVERED_LG_TV_NAME = "state_discovered_lg_tv_name";
    private static final String STATE_DISCOVERED_LG_TV_IP = "state_discovered_lg_tv_ip";
    private static final String STATE_LAST_SCREEN_ROTATION = "state_last_screen_rotation";
    private static final String STATE_LAST_ROTATION_TIME = "state_last_rotation_time";
    private static final String STATE_LAST_VOLUME_STEP_TIME = "state_last_volume_step_time";
    private static final String STATE_LAST_CAMERA_GESTURE_TIME = "state_last_camera_gesture_time";
    private static final String STATE_GRAVITY_COMPONENTS = "state_gravity_components";
    private static final String STATE_LATEST_ACCELEROMETER = "state_latest_accelerometer";
    private static final String STATE_GESTURE_STATUS_TEXT = "state_gesture_status_text";
    private static final String STATE_DEVICE_STATUS_TEXT = "state_device_status_text";
    private static final String STATE_CAMERA_STATUS_TEXT = "state_camera_status_text";
    private static final String STATE_TV_DISCOVERY_STATUS_TEXT = "state_tv_discovery_status_text";
    private static final String STATE_LOG_TEXT = "state_log_text";
    private static final String STATE_INPUT_TV_ENDPOINT = "state_input_tv_endpoint";
    private static final String STATE_INPUT_TV_MAC = "state_input_tv_mac";
    private static final String STATE_INPUT_TIMER_SECONDS = "state_input_timer_seconds";
    private static final String STATE_TIMER_STATUS_TEXT = "state_timer_status_text";
    private static final String STATE_TIMER_EVENT_INDEX = "state_timer_event_index";
    private static final String STATE_TIMER_PENDING = "state_timer_pending";
    private static final String STATE_TIMER_TRIGGER_AT = "state_timer_trigger_at";
    private static final int TIMER_EVENT_FLASH_TOGGLE = 0;
    private static final int TIMER_EVENT_VOLUME_UP = 1;
    private static final int TIMER_EVENT_VOLUME_DOWN = 2;
    private static final int TIMER_EVENT_MEDIA_NEXT = 3;
    private static final int TIMER_EVENT_MEDIA_PREVIOUS = 4;
    private static final int TIMER_EVENT_TV_POWER_ON = 5;
    private static final int TIMER_EVENT_TV_POWER_OFF = 6;
    private static final int TIMER_EVENT_TV_VOLUME_UP = 7;
    private static final int TIMER_EVENT_TV_VOLUME_DOWN = 8;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private AudioManager audioManager;
    private CameraManager cameraManager;
    private WifiManager wifiManager;
    private OrientationEventListener orientationEventListener;
    private ProcessCameraProvider cameraProvider;
    private ExecutorService cameraExecutor;
    private ExecutorService networkExecutor;
    private LgTvController lgTvController;
    private Handler mainHandler;
    private Runnable timerRunnable;

    private TextView textGestureStatus;
    private TextView textDeviceStatus;
    private TextView textCameraFallbackStatus;
    private TextView textTvDiscoveryStatus;
    private TextView textLog;
    private TextView textAccelerometerLive;
    private TextView textTimerStatus;
    private PreviewView cameraPreviewView;
    private EditText inputTvEndpoint;
    private EditText inputTvMac;
    private EditText inputTimerSeconds;
    private Spinner spinnerTimerEvent;
    private Button buttonToggleCameraGesture;
    private Button buttonToggleVolumeGesture;
    private Button buttonToggleMediaGesture;
    private Button buttonScanLgTv;
    private Button buttonTv;
    private Button buttonTvPowerOff;
    private Button buttonTvVolumeUp;
    private Button buttonTvVolumeDown;
    private Button buttonTvNavUp;
    private Button buttonTvNavDown;
    private Button buttonTvNavLeft;
    private Button buttonTvNavRight;
    private Button buttonTvNavOk;
    private Button buttonTvHome;
    private Button buttonTvBack;

    private boolean flashlightEnabled;
    private boolean tvPowered;
    private boolean cameraGestureBound;
    private boolean cameraGestureStartPending;
    private boolean suppressNextCameraStartLog;
    private boolean cameraPermissionRequested;
    private boolean cameraGestureEnabled;
    private boolean volumeGestureEnabled;
    private boolean mediaGestureEnabled;
    private boolean handCurrentlyPresent;
    private String cameraIdWithFlash;
    private String discoveredLgTvName;
    private String discoveredLgTvIp;
    private int lastScreenRotation = Surface.ROTATION_0;
    private int pendingTimerEventIndex;
    private boolean timerPending;

    private long lastRotationTime;
    private long lastVolumeStepTime;
    private long lastCameraGestureTime;
    private long timerTriggerAtUptime;

    private final float[] gravityComponents = new float[3];
    private final float[] latestAccelerometer = new float[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupViews();
        initializeSystemServices();
        initializeSensors();
        setupButtonListeners();
        initializeScreenRotationListener();
        if (savedInstanceState == null) {
            initializeDefaultUiState();
        } else {
            restoreInstanceState(savedInstanceState);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_FLASHLIGHT_ENABLED, flashlightEnabled);
        outState.putBoolean(STATE_TV_POWERED, tvPowered);
        outState.putBoolean(STATE_CAMERA_GESTURE_BOUND, cameraGestureBound);
        outState.putBoolean(STATE_CAMERA_PERMISSION_REQUESTED, cameraPermissionRequested);
        outState.putBoolean(STATE_CAMERA_GESTURE_ENABLED, cameraGestureEnabled);
        outState.putBoolean(STATE_VOLUME_GESTURE_ENABLED, volumeGestureEnabled);
        outState.putBoolean(STATE_MEDIA_GESTURE_ENABLED, mediaGestureEnabled);
        outState.putBoolean(STATE_HAND_CURRENTLY_PRESENT, handCurrentlyPresent);
        outState.putString(STATE_DISCOVERED_LG_TV_NAME, discoveredLgTvName);
        outState.putString(STATE_DISCOVERED_LG_TV_IP, discoveredLgTvIp);
        outState.putInt(STATE_LAST_SCREEN_ROTATION, lastScreenRotation);
        outState.putLong(STATE_LAST_ROTATION_TIME, lastRotationTime);
        outState.putLong(STATE_LAST_VOLUME_STEP_TIME, lastVolumeStepTime);
        outState.putLong(STATE_LAST_CAMERA_GESTURE_TIME, lastCameraGestureTime);
        outState.putFloatArray(STATE_GRAVITY_COMPONENTS, gravityComponents);
        outState.putFloatArray(STATE_LATEST_ACCELEROMETER, latestAccelerometer);
        outState.putCharSequence(STATE_GESTURE_STATUS_TEXT, textGestureStatus.getText());
        outState.putCharSequence(STATE_DEVICE_STATUS_TEXT, textDeviceStatus.getText());
        outState.putCharSequence(STATE_CAMERA_STATUS_TEXT, textCameraFallbackStatus.getText());
        outState.putCharSequence(STATE_TV_DISCOVERY_STATUS_TEXT, textTvDiscoveryStatus.getText());
        outState.putCharSequence(STATE_LOG_TEXT, textLog.getText());
        outState.putCharSequence(STATE_INPUT_TV_ENDPOINT, inputTvEndpoint.getText());
        outState.putCharSequence(STATE_INPUT_TV_MAC, inputTvMac.getText());
        outState.putCharSequence(STATE_INPUT_TIMER_SECONDS, inputTimerSeconds.getText());
        outState.putCharSequence(STATE_TIMER_STATUS_TEXT, textTimerStatus.getText());
        outState.putInt(STATE_TIMER_EVENT_INDEX, spinnerTimerEvent.getSelectedItemPosition());
        outState.putBoolean(STATE_TIMER_PENDING, timerPending);
        outState.putLong(STATE_TIMER_TRIGGER_AT, timerTriggerAtUptime);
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
        stopCameraGesturePreview(isChangingConfigurations());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopCameraGesturePreview(false);
        cancelTimerRunnable(false);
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
        textAccelerometerLive = findViewById(R.id.textAccelerometerLive);
        textTimerStatus = findViewById(R.id.textTimerStatus);
        cameraPreviewView = findViewById(R.id.cameraPreviewView);
        inputTvEndpoint = findViewById(R.id.inputTvEndpoint);
        inputTvMac = findViewById(R.id.inputTvMac);
        inputTimerSeconds = findViewById(R.id.inputTimerSeconds);
        spinnerTimerEvent = findViewById(R.id.spinnerTimerEvent);
        buttonToggleCameraGesture = findViewById(R.id.buttonToggleCameraGesture);
        buttonToggleVolumeGesture = findViewById(R.id.buttonToggleVolumeGesture);
        buttonToggleMediaGesture = findViewById(R.id.buttonToggleMediaGesture);
        buttonScanLgTv = findViewById(R.id.buttonScanLgTv);
        buttonTv = findViewById(R.id.buttonTv);
        buttonTvPowerOff = findViewById(R.id.buttonTvPowerOff);
        buttonTvVolumeUp = findViewById(R.id.buttonTvVolumeUp);
        buttonTvVolumeDown = findViewById(R.id.buttonTvVolumeDown);
        buttonTvNavUp = findViewById(R.id.buttonTvNavUp);
        buttonTvNavDown = findViewById(R.id.buttonTvNavDown);
        buttonTvNavLeft = findViewById(R.id.buttonTvNavLeft);
        buttonTvNavRight = findViewById(R.id.buttonTvNavRight);
        buttonTvNavOk = findViewById(R.id.buttonTvNavOk);
        buttonTvHome = findViewById(R.id.buttonTvHome);
        buttonTvBack = findViewById(R.id.buttonTvBack);
    }

    private void initializeSystemServices() {
        sensorManager = getSystemService(SensorManager.class);
        audioManager = getSystemService(AudioManager.class);
        cameraManager = getSystemService(CameraManager.class);
        wifiManager = getApplicationContext().getSystemService(WifiManager.class);
        mainHandler = new Handler(Looper.getMainLooper());
        cameraIdWithFlash = findBackCameraWithFlash();
        cameraExecutor = Executors.newSingleThreadExecutor();
        networkExecutor = Executors.newSingleThreadExecutor();
        lgTvController = new LgTvController(getApplicationContext(), wifiManager, networkExecutor);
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

    private void setupButtonListeners() {
        ArrayAdapter<CharSequence> timerEventAdapter = ArrayAdapter.createFromResource(
                this,
                R.array.timer_event_labels,
                android.R.layout.simple_spinner_item
        );
        timerEventAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTimerEvent.setAdapter(timerEventAdapter);

        Button buttonStartTimerEvent = findViewById(R.id.buttonStartTimerEvent);
        Button buttonCancelTimerEvent = findViewById(R.id.buttonCancelTimerEvent);
        Button buttonClearLog = findViewById(R.id.buttonClearLog);

        buttonToggleCameraGesture.setOnClickListener(view -> toggleCameraGesture());
        buttonToggleVolumeGesture.setOnClickListener(view -> toggleVolumeGesture());
        buttonToggleMediaGesture.setOnClickListener(view -> toggleMediaGesture());
        buttonScanLgTv.setOnClickListener(view -> scanForLgTv());
        buttonStartTimerEvent.setOnClickListener(view -> startTimerEvent());
        buttonCancelTimerEvent.setOnClickListener(view -> cancelTimerEvent());
        buttonTv.setOnClickListener(view -> powerOnLgTv());
        buttonTvPowerOff.setOnClickListener(view -> powerOffLgTv());
        buttonTvVolumeUp.setOnClickListener(view -> sendLgTvVolumeCommand(true));
        buttonTvVolumeDown.setOnClickListener(view -> sendLgTvVolumeCommand(false));
        buttonTvNavUp.setOnClickListener(view -> sendLgTvNavigationCommand("UP", R.string.tv_command_nav_up));
        buttonTvNavDown.setOnClickListener(view -> sendLgTvNavigationCommand("DOWN", R.string.tv_command_nav_down));
        buttonTvNavLeft.setOnClickListener(view -> sendLgTvNavigationCommand("LEFT", R.string.tv_command_nav_left));
        buttonTvNavRight.setOnClickListener(view -> sendLgTvNavigationCommand("RIGHT", R.string.tv_command_nav_right));
        buttonTvNavOk.setOnClickListener(view -> sendLgTvNavigationCommand("ENTER", R.string.tv_command_nav_ok));
        buttonTvHome.setOnClickListener(view -> sendLgTvNavigationCommand("HOME", R.string.tv_command_home));
        buttonTvBack.setOnClickListener(view -> sendLgTvNavigationCommand("BACK", R.string.tv_command_back));
        buttonClearLog.setOnClickListener(view -> textLog.setText(""));
    }

    private void initializeDefaultUiState() {
        updateGestureToggleButtons();
        startCameraGestureControlIfPossible();
        updateTvDiscoveryStatus(getString(R.string.tv_discovery_idle));
        updateGestureStatus(getString(R.string.gesture_idle));
        updateDeviceStatus(getString(R.string.device_ready));
        updateTimerStatus(getString(R.string.timer_status_idle));
        updateTvButtonLabel();
        appendLog(getString(R.string.log_app_ready));
    }

    private void restoreInstanceState(@NonNull Bundle savedInstanceState) {
        flashlightEnabled = savedInstanceState.getBoolean(STATE_FLASHLIGHT_ENABLED, false);
        tvPowered = savedInstanceState.getBoolean(STATE_TV_POWERED, false);
        cameraPermissionRequested = savedInstanceState.getBoolean(STATE_CAMERA_PERMISSION_REQUESTED, false);
        cameraGestureEnabled = savedInstanceState.getBoolean(STATE_CAMERA_GESTURE_ENABLED, false);
        volumeGestureEnabled = savedInstanceState.getBoolean(STATE_VOLUME_GESTURE_ENABLED, false);
        mediaGestureEnabled = savedInstanceState.getBoolean(STATE_MEDIA_GESTURE_ENABLED, false);
        handCurrentlyPresent = savedInstanceState.getBoolean(STATE_HAND_CURRENTLY_PRESENT, false);
        discoveredLgTvName = savedInstanceState.getString(STATE_DISCOVERED_LG_TV_NAME);
        discoveredLgTvIp = savedInstanceState.getString(STATE_DISCOVERED_LG_TV_IP);
        lastScreenRotation = savedInstanceState.getInt(STATE_LAST_SCREEN_ROTATION, lastScreenRotation);
        lastRotationTime = savedInstanceState.getLong(STATE_LAST_ROTATION_TIME, 0L);
        lastVolumeStepTime = savedInstanceState.getLong(STATE_LAST_VOLUME_STEP_TIME, 0L);
        lastCameraGestureTime = savedInstanceState.getLong(STATE_LAST_CAMERA_GESTURE_TIME, 0L);
        pendingTimerEventIndex = savedInstanceState.getInt(STATE_TIMER_EVENT_INDEX, TIMER_EVENT_FLASH_TOGGLE);
        timerPending = savedInstanceState.getBoolean(STATE_TIMER_PENDING, false);
        timerTriggerAtUptime = savedInstanceState.getLong(STATE_TIMER_TRIGGER_AT, 0L);

        restoreFloatArray(savedInstanceState.getFloatArray(STATE_GRAVITY_COMPONENTS), gravityComponents);
        restoreFloatArray(savedInstanceState.getFloatArray(STATE_LATEST_ACCELEROMETER), latestAccelerometer);
        updateAccelerometerLiveText();

        inputTvEndpoint.setText(savedInstanceState.getCharSequence(STATE_INPUT_TV_ENDPOINT, ""));
        inputTvMac.setText(savedInstanceState.getCharSequence(STATE_INPUT_TV_MAC, ""));
        inputTimerSeconds.setText(savedInstanceState.getCharSequence(STATE_INPUT_TIMER_SECONDS, ""));
        spinnerTimerEvent.setSelection(Math.min(pendingTimerEventIndex, spinnerTimerEvent.getCount() - 1));
        textGestureStatus.setText(savedInstanceState.getCharSequence(
                STATE_GESTURE_STATUS_TEXT,
                getString(R.string.gesture_status_format, getString(R.string.gesture_idle))
        ));
        textDeviceStatus.setText(savedInstanceState.getCharSequence(
                STATE_DEVICE_STATUS_TEXT,
                getString(R.string.device_status_format, getString(R.string.device_ready))
        ));
        textCameraFallbackStatus.setText(savedInstanceState.getCharSequence(
                STATE_CAMERA_STATUS_TEXT,
                getString(R.string.camera_status_format, getString(R.string.camera_status_disabled))
        ));
        textTvDiscoveryStatus.setText(savedInstanceState.getCharSequence(
                STATE_TV_DISCOVERY_STATUS_TEXT,
                getString(R.string.tv_discovery_idle)
        ));
        textLog.setText(savedInstanceState.getCharSequence(STATE_LOG_TEXT, ""));
        textTimerStatus.setText(savedInstanceState.getCharSequence(
                STATE_TIMER_STATUS_TEXT,
                getString(R.string.timer_status_idle)
        ));

        updateGestureToggleButtons();
        updateTvButtonLabel();
        cameraGestureBound = false;
        restorePendingTimerIfNeeded();
        startCameraGestureControlIfPossible(true);
    }

    private void restoreFloatArray(float[] savedValues, float[] targetValues) {
        if (savedValues == null) {
            return;
        }
        System.arraycopy(savedValues, 0, targetValues, 0, Math.min(savedValues.length, targetValues.length));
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
        startCameraGestureControlIfPossible(false);
    }

    private void startCameraGestureControlIfPossible(boolean suppressLifecycleLog) {
        if (!cameraGestureEnabled) {
            updateCameraGestureStatus(getString(R.string.camera_status_disabled));
            return;
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            suppressNextCameraStartLog = suppressNextCameraStartLog || suppressLifecycleLog;
            startCameraGesturePreview();
        } else {
            updateCameraGestureStatus(getString(R.string.camera_status_waiting_permission));
            requestCameraPermission();
        }
    }

    private void startCameraGesturePreview() {
        if (cameraGestureBound || cameraGestureStartPending) {
            return;
        }

        cameraGestureStartPending = true;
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
                suppressNextCameraStartLog = false;
            } finally {
                cameraGestureStartPending = false;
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
            if (!suppressNextCameraStartLog) {
                appendLog(getString(R.string.log_camera_fallback_started));
            }
        } catch (Exception exception) {
            cameraGestureBound = false;
            updateCameraGestureStatus(getString(R.string.camera_status_unavailable));
            appendLog(getString(R.string.log_camera_bind_error, exception.getMessage()));
        } finally {
            suppressNextCameraStartLog = false;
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
            updateAccelerometerLiveText();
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

        float adjustedX = applyHighPassFilter(x, 0);
        applyHighPassFilter(y, 1);
        applyHighPassFilter(z, 2);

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

    private void updateAccelerometerLiveText() {
        textAccelerometerLive.setText(getString(
                R.string.accelerometer_live_format,
                latestAccelerometer[0],
                latestAccelerometer[1],
                latestAccelerometer[2]
        ));
    }

    private void startTimerEvent() {
        float delaySeconds;
        try {
            delaySeconds = Float.parseFloat(inputTimerSeconds.getText().toString().trim());
        } catch (NumberFormatException exception) {
            handleInvalidTimerDelay();
            return;
        }

        if (delaySeconds <= 0f) {
            handleInvalidTimerDelay();
            return;
        }

        cancelTimerRunnable(false);
        pendingTimerEventIndex = spinnerTimerEvent.getSelectedItemPosition();
        timerPending = true;
        timerTriggerAtUptime = SystemClock.uptimeMillis() + (long) (delaySeconds * 1000L);
        String eventLabel = getTimerEventLabel(pendingTimerEventIndex);
        updateTimerStatus(getString(R.string.timer_status_running, eventLabel, delaySeconds));
        updateDeviceStatus(getString(R.string.device_timer_started, eventLabel));
        appendLog(getString(R.string.log_timer_started, eventLabel, delaySeconds));
        schedulePendingTimer();
    }

    private void handleInvalidTimerDelay() {
        updateDeviceStatus(getString(R.string.device_timer_invalid_delay));
        appendLog(getString(R.string.log_timer_invalid_delay));
    }

    private void restorePendingTimerIfNeeded() {
        if (!timerPending) {
            return;
        }

        long remainingMillis = timerTriggerAtUptime - SystemClock.uptimeMillis();
        if (remainingMillis <= 0L) {
            runTimerEvent();
            return;
        }

        updateTimerStatus(getString(
                R.string.timer_status_running,
                getTimerEventLabel(pendingTimerEventIndex),
                remainingMillis / 1000f
        ));
        schedulePendingTimer();
    }

    private void schedulePendingTimer() {
        timerRunnable = this::runTimerEvent;
        mainHandler.postDelayed(timerRunnable, Math.max(0L, timerTriggerAtUptime - SystemClock.uptimeMillis()));
    }

    private void runTimerEvent() {
        if (!timerPending) {
            return;
        }

        String eventLabel = getTimerEventLabel(pendingTimerEventIndex);
        timerPending = false;
        timerTriggerAtUptime = 0L;
        updateTimerStatus(getString(R.string.timer_status_done, eventLabel));
        appendLog(getString(R.string.log_timer_finished, eventLabel));
        sendTimerEvent(pendingTimerEventIndex);
    }

    private void cancelTimerEvent() {
        if (!timerPending) {
            updateTimerStatus(getString(R.string.timer_status_idle));
            return;
        }

        cancelTimerRunnable(true);
        updateTimerStatus(getString(R.string.timer_status_cancelled));
        updateDeviceStatus(getString(R.string.device_timer_cancelled));
        appendLog(getString(R.string.log_timer_cancelled));
    }

    private void cancelTimerRunnable(boolean clearPendingState) {
        if (timerRunnable != null && mainHandler != null) {
            mainHandler.removeCallbacks(timerRunnable);
        }
        timerRunnable = null;
        if (clearPendingState) {
            timerPending = false;
            timerTriggerAtUptime = 0L;
        }
    }

    private String getTimerEventLabel(int eventIndex) {
        Object selectedItem = spinnerTimerEvent.getItemAtPosition(Math.max(0, eventIndex));
        return selectedItem == null ? "" : selectedItem.toString();
    }

    private void sendTimerEvent(int eventIndex) {
        switch (eventIndex) {
            case TIMER_EVENT_FLASH_TOGGLE:
                toggleFlashlight();
                break;
            case TIMER_EVENT_VOLUME_UP:
                adjustVolume(true);
                break;
            case TIMER_EVENT_VOLUME_DOWN:
                adjustVolume(false);
                break;
            case TIMER_EVENT_MEDIA_NEXT:
                skipMedia(true);
                break;
            case TIMER_EVENT_MEDIA_PREVIOUS:
                skipMedia(false);
                break;
            case TIMER_EVENT_TV_POWER_ON:
                powerOnLgTv();
                break;
            case TIMER_EVENT_TV_POWER_OFF:
                powerOffLgTv();
                break;
            case TIMER_EVENT_TV_VOLUME_UP:
                sendLgTvVolumeCommand(true);
                break;
            case TIMER_EVENT_TV_VOLUME_DOWN:
                sendLgTvVolumeCommand(false);
                break;
            default:
                break;
        }
    }

    private void updateTimerStatus(String message) {
        textTimerStatus.setText(message);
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

    private void powerOnLgTv() {
        String endpoint = resolveTvEndpoint();
        if (endpoint.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_endpoint_missing));
            appendLog(getString(R.string.log_tv_endpoint_missing));
            return;
        }

        String macAddress = inputTvMac.getText().toString().trim();
        if (macAddress.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_mac_missing));
            appendLog(getString(R.string.device_tv_mac_missing));
            return;
        }

        updateDeviceStatus(getString(R.string.device_tv_request, getString(R.string.state_on)));
        appendLog(getString(R.string.log_lg_wol_request, macAddress, endpoint));
        lgTvController.powerOn(macAddress, new LgTvController.CommandCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    tvPowered = true;
                    updateTvButtonLabel();
                    updateDeviceStatus(getString(R.string.device_tv_wake_sent));
                    appendLog(getString(R.string.log_lg_wol_success));
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    updateDeviceStatus(getString(R.string.device_tv_error, message));
                    appendLog(getString(R.string.log_tv_failure, message));
                });
            }
        });
    }

    private void powerOffLgTv() {
        String endpoint = resolveTvEndpoint();
        if (endpoint.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_endpoint_missing));
            appendLog(getString(R.string.log_tv_endpoint_missing));
            return;
        }

        updateDeviceStatus(getString(R.string.device_tv_request, getString(R.string.state_off)));
        appendLog(getString(R.string.log_lg_power_off_request, endpoint));
        appendLog(getString(R.string.log_lg_pairing_prompt));
        lgTvController.powerOff(endpoint, new LgTvController.CommandCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    tvPowered = false;
                    updateTvButtonLabel();
                    updateDeviceStatus(getString(R.string.device_tv_state, getString(R.string.state_off)));
                    appendLog(getString(R.string.log_tv_success, getString(R.string.state_off)));
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    updateDeviceStatus(getString(R.string.device_tv_error, message));
                    appendLog(getString(R.string.log_tv_failure, message));
                });
            }
        });
    }

    private void sendLgTvVolumeCommand(boolean increaseVolume) {
        String endpoint = resolveTvEndpoint();
        if (endpoint.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_endpoint_missing));
            appendLog(getString(R.string.log_tv_endpoint_missing));
            return;
        }

        int commandLabelRes = increaseVolume ? R.string.tv_command_volume_up : R.string.tv_command_volume_down;
        String commandLabel = getString(commandLabelRes);
        updateDeviceStatus(getString(R.string.device_tv_command_sent, commandLabel));
        appendLog(getString(R.string.log_lg_command_request, commandLabel, endpoint));

        LgTvController.CommandCallback callback = new LgTvController.CommandCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> appendLog(getString(R.string.log_lg_command_success, commandLabel)));
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    updateDeviceStatus(getString(R.string.device_tv_error, message));
                    appendLog(getString(R.string.log_tv_failure, message));
                });
            }
        };

        if (increaseVolume) {
            lgTvController.volumeUp(endpoint, callback);
        } else {
            lgTvController.volumeDown(endpoint, callback);
        }
    }

    private void sendLgTvNavigationCommand(String buttonName, int commandLabelRes) {
        String endpoint = resolveTvEndpoint();
        if (endpoint.isEmpty()) {
            updateDeviceStatus(getString(R.string.device_tv_endpoint_missing));
            appendLog(getString(R.string.log_tv_endpoint_missing));
            return;
        }

        String commandLabel = getString(commandLabelRes);
        updateDeviceStatus(getString(R.string.device_tv_command_sent, commandLabel));
        appendLog(getString(R.string.log_lg_command_request, commandLabel, endpoint));
        appendLog(getString(R.string.log_lg_pairing_prompt));
        lgTvController.sendNavigationButton(endpoint, buttonName, new LgTvController.CommandCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> appendLog(getString(R.string.log_lg_command_success, commandLabel)));
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    updateDeviceStatus(getString(R.string.device_tv_error, message));
                    appendLog(getString(R.string.log_tv_failure, message));
                });
            }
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

        lgTvController.scanForTv(getString(R.string.tv_name_unknown), new LgTvController.DiscoveryCallback() {
            @Override
            public void onFound(LgTvController.DiscoveryResult result) {
                runOnUiThread(() -> {
                    discoveredLgTvIp = result.getIpAddress();
                    discoveredLgTvName = result.getName();
                    inputTvEndpoint.setText(result.getIpAddress());
                    updateTvDiscoveryStatus(getString(
                            R.string.tv_discovery_found,
                            result.getName(),
                            result.getIpAddress()
                    ));
                    appendLog(getString(R.string.log_lg_scan_found, result.getName(), result.getIpAddress()));
                });
            }

            @Override
            public void onNotFound() {
                runOnUiThread(() -> {
                    discoveredLgTvIp = null;
                    discoveredLgTvName = null;
                    updateTvDiscoveryStatus(getString(R.string.tv_discovery_not_found));
                    appendLog(getString(R.string.log_lg_scan_not_found));
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    updateTvDiscoveryStatus(getString(R.string.tv_discovery_error, message));
                    appendLog(getString(R.string.log_lg_scan_error, message));
                });
            }
        });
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
