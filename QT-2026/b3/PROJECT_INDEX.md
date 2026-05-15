# Project File and Function Index

Last updated: 2026-05-08

## Maintenance rule

When any project file or function changes, update this file in same change set.

Update these sections every time:
1. `File summary`
2. `Function index`
3. `Change notes`

## Change notes

- 2026-05-08: Created project-wide file/function index.
- 2026-05-08: Package renamed to `com.iot.example`.
- 2026-05-08: Added gesture-based smart-device control with accelerometer, gyroscope, screen rotation media control, flashlight control, volume control, media control, Bluetooth stub, Wi-Fi stub.
- 2026-05-08: Replaced shake/light flow with swipe-to-TV power control, added CameraX live-preview fallback for swipe detection, added configurable accelerometer/gyroscope base values, made volume changes continuous, and removed flashlight/light control behavior.
- 2026-05-08: Camera swipe now toggles flashlight, TV power kept on manual button via Wi‑Fi endpoint, Bluetooth/Wi‑Fi stubs removed, gyroscope removed, accelerometer left/right now changes volume, calibration reduced to accelerometer only.
- 2026-05-08: Replaced camera swipe logic with hand-presence flash toggle and slowed accelerometer volume repeat with ~1.5s cooldown.
- 2026-05-09: Added per-gesture toggle buttons for flash, volume, and media controls. All gesture features now start disabled by default.
- 2026-05-09: Increased gesture-based volume step size so each tilt event applies two volume adjustments.
- 2026-05-09: Added LG webOS LAN discovery by SSDP, friendly-name fetch, manual MAC Wake-on-LAN power on, and webOS WebSocket power off flow.
- 2026-05-09: Refactored LG TV networking/discovery into dedicated helper class to reduce `MainActivity` size and improve maintainability.
- 2026-05-09: Added more LG TV remote features: explicit power off, TV volume up/down, and navigation buttons (up/down/left/right/OK/home/back).
- 2026-05-15: Enabled app cleartext traffic in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) so local LG TV HTTP and `ws://` webOS connections are permitted by Android network policy.

## File summary

| File | Purpose |
| --- | --- |
| `.gitignore` | Git ignore rules for generated/build files. |
| `gradle.properties` | Project-wide Gradle properties and build flags. |
| `gradlew` | Unix/Linux/macOS Gradle wrapper launcher. |
| `gradlew.bat` | Windows Gradle wrapper launcher. |
| `proguard-rules.pro` | Root-level ProGuard/R8 rules placeholder. |
| `README` | Original Gradle sample README. Outdated for current app purpose. |
| `settings.gradle.kts` | Declares root project name and included modules. |
| `app/build.gradle.kts` | Android app module config: namespace, SDK levels, CameraX/UI/OkHttp dependencies, build types. |
| `app/proguard-rules.pro` | App-module ProGuard/R8 rules. |
| `app/src/main/AndroidManifest.xml` | Declares camera/network/Wi‑Fi multicast permissions, enables cleartext LAN traffic for LG TV control, optional accelerometer/camera/flash features, app entry activity. |
| `app/src/main/java/com/iot/example/LgTvController.java` | Helper for LG TV discovery and control. Handles SSDP scan, device-description parsing, Wake-on-LAN, webOS pairing key persistence, WebSocket power-off/volume requests, and pointer-button navigation commands. |
| `app/src/main/java/com/iot/example/MainActivity.java` | Main Android activity. Handles UI, gesture feature toggles, camera hand-presence flashlight control, accelerometer left/right volume control with larger step size and cooldown, screen-rotation media control, accelerometer calibration, delegates LG TV discovery/control, and wires LG TV remote buttons/logs. |
| `app/src/main/res/drawable/ic_launcher_background.xml` | Launcher icon background vector asset. |
| `app/src/main/res/drawable-v24/ic_launcher_foreground.xml` | Adaptive launcher icon foreground vector asset. |
| `app/src/main/res/layout/activity_main.xml` | Main dashboard layout for gesture/device/camera status, per-gesture toggle buttons, accelerometer calibration, camera preview, LG TV scan status, endpoint/MAC inputs, LG TV power/volume/navigation controls, logs. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | Adaptive launcher icon config. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | Round adaptive launcher icon config. |
| `app/src/main/res/mipmap-hdpi/ic_launcher.png` | HDPI launcher icon bitmap. |
| `app/src/main/res/mipmap-hdpi/ic_launcher_round.png` | HDPI round launcher icon bitmap. |
| `app/src/main/res/mipmap-mdpi/ic_launcher.png` | MDPI launcher icon bitmap. |
| `app/src/main/res/mipmap-mdpi/ic_launcher_round.png` | MDPI round launcher icon bitmap. |
| `app/src/main/res/mipmap-xhdpi/ic_launcher.png` | XHDPI launcher icon bitmap. |
| `app/src/main/res/mipmap-xhdpi/ic_launcher_round.png` | XHDPI round launcher icon bitmap. |
| `app/src/main/res/mipmap-xxhdpi/ic_launcher.png` | XXHDPI launcher icon bitmap. |
| `app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png` | XXHDPI round launcher icon bitmap. |
| `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` | XXXHDPI launcher icon bitmap. |
| `app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png` | XXXHDPI round launcher icon bitmap. |
| `app/src/main/res/values/colors.xml` | App theme color resources. |
| `app/src/main/res/values/strings.xml` | UI text for per-gesture toggles, camera hand-presence flash control, accelerometer calibration, LG TV discovery/control/remote buttons, status labels, logs. |
| `app/src/main/res/values/styles.xml` | App theme/style definitions. |
| `app/src/androidTest/java/com/iot/example/ExampleInstrumentedTest.java` | Instrumented test that validates installed package context. |
| `app/src/test/java/com/iot/example/ExampleUnitTest.java` | Local unit test sample. |
| `gradle/wrapper/gradle-wrapper.jar` | Gradle wrapper bootstrap binary. |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle wrapper distribution URL/version config. |

## Directory notes

- `app/src/main/java/org/gradle/samples/` exists as leftover empty directory from old package.
- `app/src/androidTest/java/org/gradle/samples/` exists as leftover empty directory from old package.
- `app/src/test/java/org/gradle/samples/` exists as leftover empty directory from old package.

## Function index

### `app/src/main/java/com/iot/example/MainActivity.java`

| Function | Purpose |
| --- | --- |
| `onCreate(Bundle savedInstanceState)` | Activity startup. Inflates layout, initializes managers/sensors/listeners, starts camera gesture flow, seeds UI state and log. |
| `onResume()` | Registers accelerometer listener, enables screen-rotation listener, restarts camera gesture preview. |
| `onPause()` | Unregisters sensor listeners, disables screen-rotation listener, stops camera gesture preview. |
| `onDestroy()` | Stops camera/network executors and unbinds preview when activity is destroyed. |
| `setupViews()` | Binds gesture/device/camera status fields, accelerometer calibration inputs, TV endpoint input, and CameraX preview widgets. |
| `initializeSystemServices()` | Gets `SensorManager`, `AudioManager`, `CameraManager`, flash camera ID, and background executors. |
| `initializeSensors()` | Loads accelerometer hardware and logs missing sensor state. |
| `initializeSensorBaseInputs()` | Seeds editable accelerometer base-coordinate fields. |
| `setupButtonListeners()` | Wires gesture toggles, accelerometer calibration, LG TV scan/remote buttons, and clear-log buttons to actions. |
| `toggleCameraGesture()` | Enables or disables camera-based flash gesture and updates camera state/logs. |
| `toggleVolumeGesture()` | Enables or disables accelerometer-based volume gesture and logs state change. |
| `toggleMediaGesture()` | Enables or disables screen-rotation media gesture and logs state change. |
| `updateGestureToggleButtons()` | Refreshes gesture toggle button labels from current enabled/disabled state. |
| `scanForLgTv()` | Requests LG TV discovery through helper class, then updates UI fields and logs from callback results. |
| `initializeScreenRotationListener()` | Creates orientation listener used for screen-based media next/previous control. |
| `onOrientationChanged(int orientation)` | Anonymous callback inside orientation listener. Detects display rotation change. |
| `enableScreenRotationListener()` | Enables orientation listener when activity active. |
| `disableScreenRotationListener()` | Disables orientation listener when activity paused. |
| `getCurrentScreenRotation()` | Reads current display rotation value. |
| `handleScreenRotationChange(int newRotation)` | Maps landscape-right to next media, landscape-left to previous media. |
| `startCameraGestureControlIfPossible()` | Starts camera-driven gesture control or requests camera permission if needed. |
| `startCameraGesturePreview()` | Requests camera provider and starts binding preview/analyzer pipeline. |
| `bindCameraGestureUseCases()` | Binds preview and image-analysis use cases for live hand-swipe detection. |
| `stopCameraGesturePreview(boolean keepStatusText)` | Unbinds camera gesture pipeline when not needed or activity pauses. |
| `selectCameraSelector()` | Chooses front camera first, then back camera for camera gesture preview. |
| `analyzeCameraFrame(ImageProxy imageProxy)` | Samples luminance data from live frames and measures dark-object mass in center region as hand-presence signal. |
| `processCameraHandPresenceSample(float totalWeight)` | Converts sustained hand presence in front of camera into flashlight toggle with cooldown and clear-state reset. |
| `requestCameraPermission()` | Requests runtime camera access for live-preview gesture control. |
| `registerSensorListeners()` | Registers accelerometer listener at game delay. |
| `unregisterSensorListeners()` | Unregisters all sensor listeners from activity. |
| `onSensorChanged(SensorEvent event)` | Stores raw accelerometer readings and routes them into volume control logic. |
| `onAccuracyChanged(Sensor sensor, int accuracy)` | Required sensor callback. No custom behavior. |
| `handleAccelerometerGesture(float x, float y, float z)` | Detects left/right tilt for volume decrease/increase relative to accelerometer base coordinates with ~1.5s cooldown. |
| `applyHighPassFilter(float value, int axisIndex)` | Removes gravity bias from accelerometer axis for steadier tilt detection. |
| `isActionOnCooldown(long lastActionTimestamp, long cooldownMillis)` | Blocks repeated triggers from noisy rapid sensor/camera events. |
| `captureAccelerometerBase()` | Copies latest accelerometer reading into editable base coordinates and resets filter state. |
| `populateSensorBaseInputs()` | Writes current accelerometer base-coordinate array into on-screen input fields. |
| `applySensorBaseInputs()` | Parses user-entered accelerometer base coordinates and applies them to gesture calculations. |
| `parseBaseValue(EditText input)` | Parses one numeric base-coordinate input field. |
| `formatBaseValue(float value)` | Formats base-coordinate values for UI display. |
| `handleFlashHandPresence()` | Maps camera hand-presence recognition to flashlight toggle workflow. |
| `toggleFlashlight()` | Turns flashlight on/off, updates UI, and logs result. |
| `findBackCameraWithFlash()` | Finds rear camera ID that supports torch mode. |
| `adjustVolume(boolean increaseVolume)` | Raises or lowers media volume by two steps per tilt event and logs result. |
| `skipMedia(boolean goNext)` | Sends media next/previous command, updates UI, logs action. |
| `dispatchMediaKey(int keyCode)` | Dispatches media key down/up pair through `AudioManager`. |
| `powerOnLgTv()` | Uses manual MAC Wake-on-LAN to power on LG TV. |
| `powerOffLgTv()` | Uses webOS WebSocket request to power off LG TV. |
| `sendLgTvVolumeCommand(boolean increaseVolume)` | Sends LG TV volume-up or volume-down command through helper class. |
| `sendLgTvNavigationCommand(String buttonName, int commandLabelRes)` | Sends LG TV navigation/home/back/OK button command through helper class. |
| `resolveTvEndpoint()` | Chooses manual or discovered LG TV IP/host for control operations. |
| `updateGestureStatus(String message)` | Updates latest recognized gesture text in UI. |
| `updateDeviceStatus(String message)` | Updates latest device action text in UI. |
| `updateCameraGestureStatus(String message)` | Updates live-preview camera gesture state text in UI. |
| `updateTvDiscoveryStatus(String message)` | Updates LG TV discovery state text in UI. |
| `updateTvButtonLabel()` | Switches TV button label between turn-on and turn-off actions. |
| `appendLog(String message)` | Appends timestamped message into on-screen log. |
| `onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults)` | Handles camera permission result and starts camera gesture preview when grant succeeds. |

### `app/src/main/java/com/iot/example/LgTvController.java`

| Function | Purpose |
| --- | --- |
| `LgTvController(Context appContext, WifiManager wifiManager, ExecutorService networkExecutor)` | Initializes LG TV helper with app context, Wi‑Fi manager, executor, HTTP/WebSocket client, and persisted webOS client key. |
| `scanForTv(String fallbackName, DiscoveryCallback callback)` | Sends SSDP discovery on LAN and returns first LG webOS TV name/IP through callback. |
| `powerOn(String macAddress, CommandCallback callback)` | Sends Wake-on-LAN magic packet to LG TV MAC through background executor. |
| `powerOff(String ipAddress, CommandCallback callback)` | Sends LG webOS WebSocket power-off request through background executor. |
| `volumeUp(String ipAddress, CommandCallback callback)` | Sends LG webOS volume-up request through background executor. |
| `volumeDown(String ipAddress, CommandCallback callback)` | Sends LG webOS volume-down request through background executor. |
| `sendNavigationButton(String ipAddress, String buttonName, CommandCallback callback)` | Requests LG pointer-input socket then sends remote navigation button command. |
| `parseSsdpHeader(String response, String headerName)` | Extracts one SSDP header value from discovery response text. |
| `fetchFriendlyName(String locationUrl)` | Downloads LG device-description XML and extracts friendly name/model. |
| `readStreamToString(InputStream inputStream)` | Reads network response stream into string for XML parsing. |
| `extractXmlTag(String xml, String tagName)` | Pulls one XML tag value from device-description text. |
| `sendWakeOnLanPacket(String macAddress)` | Builds and sends Wake-on-LAN magic packet to broadcast address. |
| `parseMacAddress(String macAddress)` | Parses manual MAC string into raw bytes for WOL packet. |
| `getBroadcastAddress()` | Computes LAN broadcast address from current Wi‑Fi DHCP info. |
| `requestPointerSocket(String ipAddress)` | Requests LG pointer-input socket path for navigation controls. |
| `sendPointerButton(String pointerSocketPath, String buttonName)` | Opens LG pointer-input socket and sends one remote button command. |
| `sendWebOsCommand(String ipAddress, String requestId, String uri, JSONObject requestPayload)` | Sends generic LG webOS request without payload callback. |
| `sendWebOsCommand(String ipAddress, String requestId, String uri, JSONObject requestPayload, WebOsPayloadCallback payloadCallback)` | Sends generic LG webOS request with optional payload handling and reusable pairing flow. |
| `buildRegisterMessage()` | Builds LG webOS registration payload with reusable client key and permissions. |
| `buildRequestMessage(String requestId, String uri, JSONObject requestPayload)` | Builds generic LG webOS request payload. |

### `app/src/androidTest/java/com/iot/example/ExampleInstrumentedTest.java`

| Function | Purpose |
| --- | --- |
| `useAppContext()` | Confirms installed app package name is `com.iot.example`. |

### `app/src/test/java/com/iot/example/ExampleUnitTest.java`

| Function | Purpose |
| --- | --- |
| `addition_isCorrect()` | Simple sample local unit test. |

## Notes for future updates

- If file added, remove, rename, or repurpose: update `File summary` and `Change notes`.
- If function added, remove, rename, or behavior changes: update `Function index` and `Change notes`.
- If package name changes again: update all package mentions here.
- If README replaced with real project readme: update its summary above.
