package com.weather.example;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import org.osmdroid.api.IMapController;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.TilesOverlay;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Hosts weather dashboard, OpenWeather data loading, free map view, and alerts. */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "WeatherAppDebug";
    private static final int PERMISSION_REQUEST_CODE = 1001;
    private static final int ALERT_NOTIFICATION_ID = 2001;
    private static final String NOTIFICATION_CHANNEL_ID = "weather_alert_channel";
    private static final String ALERT_PREFS_NAME = "weather_alert_prefs";
    private static final String ALERT_PREF_MESSAGE = "last_message";
    private static final String ALERT_PREF_TIME = "last_time";
    private static final long ALERT_COOLDOWN_MILLIS = 60L * 60L * 1000L;
    private static final String[] MAP_LAYER_CODES = {
            "clouds_new",
            "temp_new",
            "precipitation_new"
    };

    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final DecimalFormat numberFormat = new DecimalFormat("0.#");

    private MaterialToolbar toolbar;
    private ProgressBar loadingIndicator;
    private TextView locationTextView;
    private TextView updatedAtTextView;
    private TextView temperatureTextView;
    private TextView summaryTextView;
    private TextView humidityTextView;
    private TextView windTextView;
    private TextView alertTextView;
    private MaterialButton refreshButton;
    private MaterialButton unitToggleButton;
    private MaterialButton zoomInButton;
    private MaterialButton zoomOutButton;
    private Spinner mapLayerSpinner;
    private LinearLayout hourlyContainer;
    private LinearLayout dailyContainer;
    private MapView mapView;

    private LocationManager locationManager;
    private LocationListener activeLocationListener;
    private Location lastKnownLocation;
    private WeatherModels.WeatherSnapshot lastSnapshot;
    private Marker locationMarker;
    private MapTileProviderBasic weatherTileProvider;
    private TilesOverlay weatherTilesOverlay;
    private String selectedMapLayer = MAP_LAYER_CODES[0];
    private boolean useImperialUnits;

    /** Creates screen, binds widgets, prepares map, and starts first weather load. */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logStartupStep("onCreate started");

        try {
            setContentView(R.layout.activity_main);
            logStartupStep("layout inflated");

            locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            logStartupStep("location manager ready=" + (locationManager != null));

            bindViews();
            logStartupStep("views bound");

            configureMapLayerSpinner();
            logStartupStep("map layer spinner configured");

            configureUnitToggleButton();
            logStartupStep("unit toggle button configured");

            configureMapZoomButtons();
            logStartupStep("map zoom buttons configured");

            configureRefreshAction();
            logStartupStep("refresh action configured");

            createNotificationChannel();
            logStartupStep("notification channel prepared");

            initializeMap();
            logStartupStep("map initialization triggered");

            loadWeatherForCurrentLocation();
            logStartupStep("initial weather load triggered");
        } catch (Throwable throwable) {
            logStartupFailure("startup failed", throwable);
            throw throwable;
        }
    }

    /** Releases location and web resources when activity leaves memory. */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelActiveLocationUpdates();
        networkExecutor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);

        if (mapView != null) {
            mapView.onDetach();
        }
    }

    /** Resumes native map tile loading when activity becomes visible again. */
    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
    }

    /** Pauses native map tile loading when activity is no longer foreground. */
    @Override
    protected void onPause() {
        if (mapView != null) {
            mapView.onPause();
        }
        super.onPause();
    }

    /** Handles runtime permission result and retries weather load when possible. */
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode != PERMISSION_REQUEST_CODE) {
            return;
        }

        if (hasAnyLocationPermission()) {
            loadWeatherForCurrentLocation();
        } else {
            showError(getString(R.string.permission_location_required));
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            Toast.makeText(this, R.string.permission_notifications_optional, Toast.LENGTH_SHORT).show();
        }
    }

    /** Finds all views from layout and attaches toolbar as action bar. */
    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        loadingIndicator = findViewById(R.id.loadingIndicator);
        locationTextView = findViewById(R.id.locationTextView);
        updatedAtTextView = findViewById(R.id.updatedAtTextView);
        temperatureTextView = findViewById(R.id.temperatureTextView);
        summaryTextView = findViewById(R.id.summaryTextView);
        humidityTextView = findViewById(R.id.humidityTextView);
        windTextView = findViewById(R.id.windTextView);
        alertTextView = findViewById(R.id.alertTextView);
        refreshButton = findViewById(R.id.refreshButton);
        unitToggleButton = findViewById(R.id.unitToggleButton);
        zoomInButton = findViewById(R.id.zoomInButton);
        zoomOutButton = findViewById(R.id.zoomOutButton);
        mapLayerSpinner = findViewById(R.id.mapLayerSpinner);
        hourlyContainer = findViewById(R.id.hourlyContainer);
        dailyContainer = findViewById(R.id.dailyContainer);
        mapView = findViewById(R.id.mapView);

        setSupportActionBar(toolbar);
    }

    /** Binds spinner labels and refreshes native weather overlay when user changes layer. */
    private void configureMapLayerSpinner() {
        ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                getResources().getStringArray(R.array.weather_map_labels)
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mapLayerSpinner.setAdapter(adapter);
        mapLayerSpinner.setSelection(0);
        mapLayerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            /** Stores chosen layer and redraws native overlay if map already active. */
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMapLayer = MAP_LAYER_CODES[position];
                refreshWeatherOverlay();

                if (lastSnapshot != null) {
                    loadMapForSnapshot(lastSnapshot);
                }
            }

            /** Keeps current layer when spinner loses explicit selection. */
            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /** Re-fetches weather with selected unit system when user taps unit button. */
    private void configureUnitToggleButton() {
        useImperialUnits = false;
        updateUnitToggleButtonLabel();
        unitToggleButton.setOnClickListener(view -> {
            useImperialUnits = !useImperialUnits;
            updateUnitToggleButtonLabel();
            if (lastKnownLocation != null) {
                fetchWeatherForLocation(lastKnownLocation);
            } else {
                loadWeatherForCurrentLocation();
            }
        });
    }

    /** Updates visible button caption so user sees current temperature unit. */
    private void updateUnitToggleButtonLabel() {
        unitToggleButton.setText(useImperialUnits
                ? R.string.unit_toggle_imperial_button
                : R.string.unit_toggle_metric_button);
    }

    /** Connects zoom buttons to native map controller. */
    private void configureMapZoomButtons() {
        zoomInButton.setOnClickListener(view -> {
            if (mapView != null) {
                mapView.getController().zoomIn();
            }
        });

        zoomOutButton.setOnClickListener(view -> {
            if (mapView != null) {
                mapView.getController().zoomOut();
            }
        });
    }

    /** Triggers manual refresh from current location when button is pressed. */
    private void configureRefreshAction() {
        refreshButton.setOnClickListener(view -> loadWeatherForCurrentLocation());
    }

    /** Creates native osmdroid map backed by free OpenStreetMap tiles. */
    private void initializeMap() {
        logStartupStep("initializeMap entered");
        Configuration.getInstance().setUserAgentValue(getPackageName());
        mapView.setTileSource(TileSourceFactory.MAPNIK);
        mapView.setMultiTouchControls(true);
        mapView.setBuiltInZoomControls(false);
        mapView.setTilesScaledToDpi(true);

        IMapController controller = mapView.getController();
        controller.setZoom(6.0);
        controller.setCenter(new GeoPoint(0.0, 0.0));

        locationMarker = new Marker(mapView);
        locationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        locationMarker.setTitle(getString(R.string.current_location_label));
        mapView.getOverlays().add(locationMarker);
        refreshWeatherOverlay();

        if (lastSnapshot != null) {
            loadMapForSnapshot(lastSnapshot);
        }
        logStartupStep("native osmdroid map ready");
    }

    /** Writes startup breadcrumb to Logcat for crash diagnosis. */
    private void logStartupStep(String message) {
        Log.d(TAG, message);
    }

    /** Writes startup failure with stack trace to Logcat for root-cause diagnosis. */
    private void logStartupFailure(String message, Throwable throwable) {
        Log.e(TAG, message, throwable);
    }

    /** Starts weather retrieval flow with API key and runtime permission checks. */
    private void loadWeatherForCurrentLocation() {
        if (!hasValidApiKey()) {
            showApiKeyMissingState();
            return;
        }

        if (!getMissingPermissions().isEmpty()) {
            requestRuntimePermissions();
            return;
        }

        setLoadingState(true, getString(R.string.waiting_for_location));

        Location cachedLocation = tryLastKnownLocation();
        if (cachedLocation != null) {
            fetchWeatherForLocation(cachedLocation);
            return;
        }

        requestSingleLocationUpdate();
    }

    /** Requests missing Android permissions needed for location and alerts. */
    private void requestRuntimePermissions() {
        List<String> missingPermissions = getMissingPermissions();
        if (!missingPermissions.isEmpty()) {
            ActivityCompat.requestPermissions(
                    this,
                    missingPermissions.toArray(new String[0]),
                    PERMISSION_REQUEST_CODE
            );
        }
    }

    /** Returns runtime permissions still not granted on current device. */
    private List<String> getMissingPermissions() {
        List<String> missingPermissions = new ArrayList<>();

        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            missingPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        return missingPermissions;
    }

    /** Checks one Android permission against current process. */
    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Checks whether app has at least one location permission path. */
    private boolean hasAnyLocationPermission() {
        return hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    /** Returns true when API key was injected through Gradle property or environment. */
    private boolean hasValidApiKey() {
        String apiKey = getString(R.string.openweather_api_key);
        return !TextUtils.isEmpty(apiKey) && !"YOUR_API_KEY".equals(apiKey);
    }

    /** Shows setup instructions when API key placeholder is still present. */
    private void showApiKeyMissingState() {
        setLoadingState(false, getString(R.string.api_key_missing_detail));
        locationTextView.setText(R.string.current_location_label);
        temperatureTextView.setText(R.string.placeholder_value);
        summaryTextView.setText(R.string.api_key_missing);
        humidityTextView.setText(R.string.placeholder_value);
        windTextView.setText(R.string.placeholder_value);
        alertTextView.setText(R.string.api_key_missing_detail);
        renderEmptyForecastState(hourlyContainer, R.string.no_hourly_forecast);
        renderEmptyForecastState(dailyContainer, R.string.no_daily_forecast);
    }

    /** Reads best cached location from enabled providers for fast startup. */
    private Location tryLastKnownLocation() {
        if (!hasAnyLocationPermission() || locationManager == null) {
            return null;
        }

        Location bestLocation = null;
        String[] providers = {
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        };

        for (String provider : providers) {
            try {
                if (!LocationManager.PASSIVE_PROVIDER.equals(provider)
                        && !locationManager.isProviderEnabled(provider)) {
                    continue;
                }

                Location candidate = locationManager.getLastKnownLocation(provider);
                if (candidate == null) {
                    continue;
                }

                if (bestLocation == null
                        || candidate.getTime() > bestLocation.getTime()
                        || candidate.getAccuracy() < bestLocation.getAccuracy()) {
                    bestLocation = candidate;
                }
            } catch (SecurityException ignored) {
                return null;
            }
        }

        return bestLocation;
    }

    /** Requests one fresh GPS or network fix when cache is unavailable. */
    private void requestSingleLocationUpdate() {
        if (!hasAnyLocationPermission() || locationManager == null) {
            showError(getString(R.string.permission_location_required));
            return;
        }

        String provider = chooseBestProvider();
        if (provider == null) {
            showError(getString(R.string.location_services_disabled));
            return;
        }

        cancelActiveLocationUpdates();

        activeLocationListener = new LocationListener() {
            /** Receives one fresh fix, stops listener, then loads weather data. */
            @Override
            public void onLocationChanged(@NonNull Location location) {
                cancelActiveLocationUpdates();
                fetchWeatherForLocation(location);
            }
        };

        try {
            locationManager.requestSingleUpdate(provider, activeLocationListener, Looper.getMainLooper());
        } catch (SecurityException exception) {
            showError(getString(R.string.permission_location_required));
        }
    }

    /** Picks best available provider with network first for faster weather lookup. */
    private String chooseBestProvider() {
        if (locationManager == null) {
            return null;
        }

        if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER;
        }
        if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return LocationManager.GPS_PROVIDER;
        }
        if (locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
            return LocationManager.PASSIVE_PROVIDER;
        }

        return null;
    }

    /** Stops any pending one-shot location listener to avoid duplicate callbacks. */
    private void cancelActiveLocationUpdates() {
        if (locationManager == null || activeLocationListener == null || !hasAnyLocationPermission()) {
            activeLocationListener = null;
            return;
        }

        try {
            locationManager.removeUpdates(activeLocationListener);
        } catch (SecurityException ignored) {
        }
        activeLocationListener = null;
    }

    /** Downloads current weather plus free-tier 3-hour forecast for provided coordinates. */
    private void fetchWeatherForLocation(@NonNull Location location) {
        lastKnownLocation = new Location(location);
        WeatherModels.UnitSystem unitSystem = WeatherModels.UnitSystem.fromToggleState(useImperialUnits);
        String apiKey = getString(R.string.openweather_api_key);

        setLoadingState(true, getString(R.string.loading_weather));

        networkExecutor.execute(() -> {
            try {
                String currentWeatherBody = executeHttpRequest(
                        buildCurrentWeatherUrl(location.getLatitude(), location.getLongitude(), unitSystem, apiKey)
                );
                String forecastBody = executeHttpRequest(
                        buildForecastUrl(location.getLatitude(), location.getLongitude(), unitSystem, apiKey)
                );
                String locationName = resolveLocationName(location.getLatitude(), location.getLongitude());
                WeatherModels.WeatherSnapshot snapshot = parseWeatherResponse(
                        currentWeatherBody,
                        forecastBody,
                        locationName,
                        location,
                        unitSystem
                );

                mainHandler.post(() -> {
                    lastSnapshot = snapshot;
                    updateUi(snapshot);
                });
            } catch (Exception exception) {
                mainHandler.post(() -> showError(buildReadableError(exception)));
            }
        });
    }

    /** Builds free-tier current-weather request URL with units and language. */
    private String buildCurrentWeatherUrl(double latitude, double longitude,
                                          WeatherModels.UnitSystem unitSystem, String apiKey) {
        return String.format(
                Locale.US,
                "https://api.openweathermap.org/data/2.5/weather?lat=%.6f&lon=%.6f&units=%s&lang=%s&appid=%s",
                latitude,
                longitude,
                unitSystem.apiValue,
                Locale.getDefault().getLanguage(),
                apiKey
        );
    }

    /** Builds free-tier 5-day / 3-hour forecast request URL with units and language. */
    private String buildForecastUrl(double latitude, double longitude,
                                    WeatherModels.UnitSystem unitSystem, String apiKey) {
        return String.format(
                Locale.US,
                "https://api.openweathermap.org/data/2.5/forecast?lat=%.6f&lon=%.6f&units=%s&lang=%s&appid=%s",
                latitude,
                longitude,
                unitSystem.apiValue,
                Locale.getDefault().getLanguage(),
                apiKey
        );
    }

    /** Executes plain HTTP GET request against OpenWeather endpoint. */
    private String executeHttpRequest(String requestUrl) throws IOException {
        HttpURLConnection connection = null;

        try {
            connection = (HttpURLConnection) new URL(requestUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");

            int responseCode = connection.getResponseCode();
            InputStream stream = responseCode >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();
            String body = readStream(stream);

            if (responseCode >= 400) {
                throw new IOException(body);
            }

            return body;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** Converts response stream into UTF-8 text for JSON parsing. */
    private String readStream(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    /** Resolves human-readable place name from coordinates with device geocoder. */
    private String resolveLocationName(double latitude, double longitude) {
        if (!Geocoder.isPresent()) {
            return formatCoordinates(latitude, longitude);
        }

        try {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            List<Address> addresses = geocoder.getFromLocation(latitude, longitude, 1);

            if (addresses != null && !addresses.isEmpty()) {
                Address firstAddress = addresses.get(0);
                if (!TextUtils.isEmpty(firstAddress.getLocality())
                        && !TextUtils.isEmpty(firstAddress.getCountryName())) {
                    return firstAddress.getLocality() + ", " + firstAddress.getCountryName();
                }
                if (!TextUtils.isEmpty(firstAddress.getAdminArea())
                        && !TextUtils.isEmpty(firstAddress.getCountryName())) {
                    return firstAddress.getAdminArea() + ", " + firstAddress.getCountryName();
                }
            }
        } catch (IOException ignored) {
        }

        return formatCoordinates(latitude, longitude);
    }

    /** Parses free-tier current-weather and forecast JSON into immutable screen models. */
    private WeatherModels.WeatherSnapshot parseWeatherResponse(String currentWeatherBody,
                                                               String forecastBody,
                                                               String locationName,
                                                               Location location,
                                                               WeatherModels.UnitSystem unitSystem)
            throws JSONException {
        JSONObject currentRoot = new JSONObject(currentWeatherBody);
        JSONObject forecastRoot = new JSONObject(forecastBody);
        JSONObject main = currentRoot.getJSONObject("main");
        JSONObject wind = currentRoot.optJSONObject("wind");
        JSONArray forecastItems = forecastRoot.optJSONArray("list");
        String currentSummary = extractWeatherSummary(currentRoot.optJSONArray("weather"));
        double currentTemperature = main.optDouble("temp", 0.0);

        return new WeatherModels.WeatherSnapshot(
                locationName,
                location.getLatitude(),
                location.getLongitude(),
                currentTemperature,
                main.optInt("humidity", 0),
                wind != null ? wind.optDouble("speed", 0.0) : 0.0,
                currentSummary,
                unixSecondsToMillis(currentRoot.optLong("dt", System.currentTimeMillis() / 1000L)),
                unitSystem,
                parseHourlyForecasts(forecastItems),
                parseDailyForecasts(forecastItems),
                deriveFreeTierAlerts(currentTemperature, currentSummary, unitSystem, forecastItems)
        );
    }

    /** Extracts next 8 forecast entries from free-tier 3-hour payload for compact cards. */
    private List<WeatherModels.HourlyForecast> parseHourlyForecasts(JSONArray forecastArray) {
        List<WeatherModels.HourlyForecast> forecasts = new ArrayList<>();
        if (forecastArray == null) {
            return forecasts;
        }

        int itemCount = Math.min(forecastArray.length(), 8);
        for (int index = 0; index < itemCount; index++) {
            JSONObject item = forecastArray.optJSONObject(index);
            if (item == null) {
                continue;
            }

            JSONObject main = item.optJSONObject("main");

            forecasts.add(new WeatherModels.HourlyForecast(
                    unixSecondsToMillis(item.optLong("dt", 0L)),
                    main != null ? main.optDouble("temp", 0.0) : 0.0,
                    extractWeatherSummary(item.optJSONArray("weather")),
                    (int) Math.round(item.optDouble("pop", 0.0) * 100.0)
            ));
        }

        return forecasts;
    }

    /** Aggregates free-tier 3-hour forecast payload into 5 daily forecast rows. */
    private List<WeatherModels.DailyForecast> parseDailyForecasts(JSONArray forecastArray) {
        List<WeatherModels.DailyForecast> forecasts = new ArrayList<>();
        if (forecastArray == null) {
            return forecasts;
        }

        Map<String, DailyForecastAccumulator> groupedForecasts = new LinkedHashMap<>();

        for (int index = 0; index < forecastArray.length(); index++) {
            JSONObject item = forecastArray.optJSONObject(index);
            if (item == null) {
                continue;
            }

            long timeMillis = unixSecondsToMillis(item.optLong("dt", 0L));
            String dayKey = formatDateTime(timeMillis, "yyyy-MM-dd");
            DailyForecastAccumulator accumulator = groupedForecasts.get(dayKey);
            if (accumulator == null) {
                accumulator = new DailyForecastAccumulator(timeMillis);
                groupedForecasts.put(dayKey, accumulator);
            }

            JSONObject main = item.optJSONObject("main");
            JSONObject wind = item.optJSONObject("wind");
            double temperature = main != null ? main.optDouble("temp", 0.0) : 0.0;
            int humidity = main != null ? main.optInt("humidity", 0) : 0;
            double windSpeed = wind != null ? wind.optDouble("speed", 0.0) : 0.0;
            int precipitationChance = (int) Math.round(item.optDouble("pop", 0.0) * 100.0);
            String summary = extractWeatherSummary(item.optJSONArray("weather"));

            accumulator.accept(temperature, humidity, windSpeed, precipitationChance, summary);
        }

        for (DailyForecastAccumulator accumulator : groupedForecasts.values()) {
            if (forecasts.size() == 5) {
                break;
            }

            forecasts.add(new WeatherModels.DailyForecast(
                    accumulator.timeMillis,
                    accumulator.minTemperature,
                    accumulator.maxTemperature,
                    accumulator.getAverageHumidity(),
                    accumulator.maxWindSpeed,
                    accumulator.maxPrecipitationChance,
                    accumulator.summary
            ));
        }

        return forecasts;
    }

    /** Derives free-tier alert messages because forecast endpoints provide no official alerts. */
    private List<String> deriveFreeTierAlerts(double currentTemperature, String currentSummary,
                                              WeatherModels.UnitSystem unitSystem,
                                              JSONArray forecastArray) {
        List<String> alerts = new ArrayList<>();

        if (currentTemperature >= unitSystem.hotAlertThreshold) {
            alerts.add(getString(R.string.alert_hot_temperature,
                    formatTemperature(currentTemperature, unitSystem)));
        } else if (currentTemperature <= unitSystem.coldAlertThreshold) {
            alerts.add(getString(R.string.alert_cold_temperature,
                    formatTemperature(currentTemperature, unitSystem)));
        }

        if (containsDangerKeyword(currentSummary)) {
            alerts.add(getString(R.string.alert_severe_condition, currentSummary));
        }

        if (forecastArray == null) {
            return alerts;
        }

        for (int index = 0; index < forecastArray.length(); index++) {
            JSONObject item = forecastArray.optJSONObject(index);
            if (item == null) {
                continue;
            }

            String summary = extractWeatherSummary(item.optJSONArray("weather"));
            int precipitationChance = (int) Math.round(item.optDouble("pop", 0.0) * 100.0);
            if (containsDangerKeyword(summary) || precipitationChance >= 70) {
                alerts.add(getString(
                        R.string.alert_upcoming_condition,
                        formatDateTime(unixSecondsToMillis(item.optLong("dt", 0L)), "EEE HH:mm"),
                        summary
                ));
                break;
            }
        }

        return alerts;
    }

    /** Collects many 3-hour forecast entries into one day summary. */
    private static final class DailyForecastAccumulator {
        long timeMillis;
        double minTemperature = Double.MAX_VALUE;
        double maxTemperature = -Double.MAX_VALUE;
        int humidityTotal;
        int sampleCount;
        double maxWindSpeed;
        int maxPrecipitationChance;
        String summary = "";

        /** Starts one day bucket with first timestamp seen for that day. */
        DailyForecastAccumulator(long timeMillis) {
            this.timeMillis = timeMillis;
        }

        /** Merges one 3-hour forecast item into day aggregates. */
        void accept(double temperature, int humidity, double windSpeed,
                    int precipitationChance, String summary) {
            minTemperature = Math.min(minTemperature, temperature);
            maxTemperature = Math.max(maxTemperature, temperature);
            humidityTotal += humidity;
            sampleCount++;
            maxWindSpeed = Math.max(maxWindSpeed, windSpeed);

            if (precipitationChance >= maxPrecipitationChance || TextUtils.isEmpty(this.summary)) {
                maxPrecipitationChance = precipitationChance;
                this.summary = summary;
            }
        }

        /** Returns rounded average humidity for rendered day row. */
        int getAverageHumidity() {
            return sampleCount == 0 ? 0 : Math.round((float) humidityTotal / (float) sampleCount);
        }
    }

    /** Reads first weather description and capitalizes it for visible labels. */
    private String extractWeatherSummary(JSONArray weatherArray) {
        if (weatherArray == null || weatherArray.length() == 0) {
            return getString(R.string.unknown_condition);
        }

        JSONObject weatherItem = weatherArray.optJSONObject(0);
        if (weatherItem == null) {
            return getString(R.string.unknown_condition);
        }

        return capitalizeWords(weatherItem.optString("description", getString(R.string.unknown_condition)));
    }

    /** Updates every UI block after successful network and parsing pipeline. */
    private void updateUi(WeatherModels.WeatherSnapshot snapshot) {
        setLoadingState(false, null);
        locationTextView.setText(snapshot.locationName);
        updatedAtTextView.setText(getString(
                R.string.last_updated_value,
                formatDateTime(snapshot.updatedAtMillis, "EEE, HH:mm")
        ));
        temperatureTextView.setText(formatTemperature(snapshot.temperature, snapshot.unitSystem));
        summaryTextView.setText(snapshot.summary);
        humidityTextView.setText(getString(R.string.humidity_value, snapshot.humidity));
        windTextView.setText(formatWindSpeed(snapshot.windSpeed, snapshot.unitSystem));

        renderHourlyForecasts(snapshot.hourlyForecasts, snapshot.unitSystem);
        renderDailyForecasts(snapshot.dailyForecasts, snapshot.unitSystem);

        String alertMessage = buildAlertMessage(snapshot);
        alertTextView.setText(alertMessage != null ? alertMessage : getString(R.string.alert_none));
        maybeSendWeatherAlert(alertMessage);
        loadMapForSnapshot(snapshot);
    }

    /** Builds user-facing severe alert message from official alerts and thresholds. */
    private String buildAlertMessage(WeatherModels.WeatherSnapshot snapshot) {
        if (!snapshot.alerts.isEmpty()) {
            return snapshot.alerts.get(0);
        }

        if (snapshot.temperature >= snapshot.unitSystem.hotAlertThreshold) {
            return getString(R.string.alert_hot_temperature,
                    formatTemperature(snapshot.temperature, snapshot.unitSystem));
        }

        if (snapshot.temperature <= snapshot.unitSystem.coldAlertThreshold) {
            return getString(R.string.alert_cold_temperature,
                    formatTemperature(snapshot.temperature, snapshot.unitSystem));
        }

        if (containsDangerKeyword(snapshot.summary)) {
            return getString(R.string.alert_severe_condition, snapshot.summary);
        }

        for (WeatherModels.DailyForecast forecast : snapshot.dailyForecasts) {
            if (containsDangerKeyword(forecast.summary) || forecast.precipitationChance >= 70) {
                return getString(
                        R.string.alert_upcoming_condition,
                        formatDateTime(forecast.timeMillis, "EEE"),
                        forecast.summary
                );
            }
        }

        return null;
    }

    /** Shows local notification for severe weather while avoiding repeated spam. */
    private void maybeSendWeatherAlert(String alertMessage) {
        if (TextUtils.isEmpty(alertMessage) || !shouldDispatchAlert(alertMessage)) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            return;
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(getString(R.string.severe_weather_notification_title))
                .setContentText(alertMessage)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(alertMessage))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        NotificationManagerCompat.from(this).notify(ALERT_NOTIFICATION_ID, builder.build());
    }

    /** Applies cooldown window so same alert does not repeat on every refresh. */
    private boolean shouldDispatchAlert(String alertMessage) {
        SharedPreferences preferences = getSharedPreferences(ALERT_PREFS_NAME, MODE_PRIVATE);
        String lastMessage = preferences.getString(ALERT_PREF_MESSAGE, "");
        long lastTime = preferences.getLong(ALERT_PREF_TIME, 0L);
        long now = System.currentTimeMillis();

        if (alertMessage.equals(lastMessage) && now - lastTime < ALERT_COOLDOWN_MILLIS) {
            return false;
        }

        preferences.edit()
                .putString(ALERT_PREF_MESSAGE, alertMessage)
                .putLong(ALERT_PREF_TIME, now)
                .apply();
        return true;
    }

    /** Creates Android notification channel required by modern devices. */
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.severe_weather_channel_name),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(getString(R.string.severe_weather_channel_description));

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    /** Moves native map camera and marker to current weather location. */
    private void loadMapForSnapshot(WeatherModels.WeatherSnapshot snapshot) {
        if (mapView == null || locationMarker == null) {
            return;
        }

        GeoPoint point = new GeoPoint(snapshot.latitude, snapshot.longitude);
        locationMarker.setPosition(point);
        locationMarker.setTitle(snapshot.locationName);
        locationMarker.setSnippet(snapshot.summary + " • "
                + formatTemperature(snapshot.temperature, snapshot.unitSystem));
        mapView.getController().animateTo(point);
        mapView.getController().setZoom(6.0);
        refreshWeatherOverlay();
        mapView.invalidate();
    }

    /** Rebuilds OpenWeather tile overlay on top of native osmdroid base map. */
    private void refreshWeatherOverlay() {
        if (mapView == null || !hasValidApiKey()) {
            return;
        }

        if (weatherTilesOverlay != null) {
            mapView.getOverlays().remove(weatherTilesOverlay);
        }

        if (weatherTileProvider != null) {
            weatherTileProvider.detach();
        }

        weatherTileProvider = new MapTileProviderBasic(
                this,
                new OpenWeatherTileSource(selectedMapLayer, getString(R.string.openweather_api_key))
        );
        weatherTileProvider.setUseDataConnection(true);

        weatherTilesOverlay = new TilesOverlay(
                weatherTileProvider,
                this
        );
        weatherTilesOverlay.setLoadingBackgroundColor(android.graphics.Color.TRANSPARENT);
        weatherTilesOverlay.setLoadingLineColor(android.graphics.Color.TRANSPARENT);

        int markerIndex = mapView.getOverlays().indexOf(locationMarker);
        if (markerIndex >= 0) {
            mapView.getOverlays().add(markerIndex, weatherTilesOverlay);
        } else {
            mapView.getOverlays().add(weatherTilesOverlay);
        }
    }

    /** Builds osmdroid tile URL template for selectable OpenWeather overlay layer. */
    private static final class OpenWeatherTileSource extends XYTileSource {
        private final String layerName;
        private final String apiKey;

        /** Stores overlay layer and key for runtime tile URL generation. */
        OpenWeatherTileSource(String layerName, String apiKey) {
            super("openweather-" + layerName, 0, 19, 256, ".png", new String[]{
                    "https://tile.openweathermap.org/map/"
            });
            this.layerName = layerName;
            this.apiKey = apiKey;
        }

        /** Generates one OpenWeather tile URL from native osmdroid tile coordinates. */
        @Override
        public String getTileURLString(long index) {
            return getBaseUrl()
                    + layerName
                    + "/"
                    + MapTileIndex.getZoom(index)
                    + "/"
                    + MapTileIndex.getX(index)
                    + "/"
                    + MapTileIndex.getY(index)
                    + mImageFilenameEnding
                    + "?appid="
                    + apiKey;
        }
    }

    /** Fills hourly forecast container with compact weather cards. */
    private void renderHourlyForecasts(List<WeatherModels.HourlyForecast> forecasts,
                                       WeatherModels.UnitSystem unitSystem) {
        hourlyContainer.removeAllViews();

        if (forecasts.isEmpty()) {
            renderEmptyForecastState(hourlyContainer, R.string.no_hourly_forecast);
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int index = 0; index < forecasts.size(); index++) {
            View card = inflater.inflate(R.layout.item_hourly_forecast, hourlyContainer, false);
            WeatherModels.HourlyForecast forecast = forecasts.get(index);

            TextView timeTextView = card.findViewById(R.id.hourTimeTextView);
            TextView temperatureTextView = card.findViewById(R.id.hourTemperatureTextView);
            TextView summaryTextView = card.findViewById(R.id.hourSummaryTextView);
            TextView precipitationTextView = card.findViewById(R.id.hourPrecipitationTextView);

            timeTextView.setText(formatDateTime(forecast.timeMillis, "HH:mm"));
            temperatureTextView.setText(formatTemperature(forecast.temperature, unitSystem));
            summaryTextView.setText(forecast.summary);
            precipitationTextView.setText(getString(R.string.precipitation_value, forecast.precipitationChance));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    dpToPx(132),
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (index < forecasts.size() - 1) {
                params.setMarginEnd(dpToPx(12));
            }
            card.setLayoutParams(params);

            hourlyContainer.addView(card);
        }
    }

    /** Fills daily forecast container with seven-day weather rows. */
    private void renderDailyForecasts(List<WeatherModels.DailyForecast> forecasts,
                                      WeatherModels.UnitSystem unitSystem) {
        dailyContainer.removeAllViews();

        if (forecasts.isEmpty()) {
            renderEmptyForecastState(dailyContainer, R.string.no_daily_forecast);
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (WeatherModels.DailyForecast forecast : forecasts) {
            View row = inflater.inflate(R.layout.item_daily_forecast, dailyContainer, false);

            TextView dayTextView = row.findViewById(R.id.dayTextView);
            TextView summaryTextView = row.findViewById(R.id.daySummaryTextView);
            TextView humidityTextView = row.findViewById(R.id.dayHumidityTextView);
            TextView windTextView = row.findViewById(R.id.dayWindTextView);
            TextView temperatureRangeTextView = row.findViewById(R.id.dayTemperatureRangeTextView);

            dayTextView.setText(formatDateTime(forecast.timeMillis, "EEE, dd MMM"));
            summaryTextView.setText(forecast.summary);
            humidityTextView.setText(getString(R.string.humidity_value, forecast.humidity));
            windTextView.setText(formatWindSpeed(forecast.windSpeed, unitSystem));
            temperatureRangeTextView.setText(getString(
                    R.string.temperature_range_value,
                    formatTemperature(forecast.minTemperature, unitSystem),
                    formatTemperature(forecast.maxTemperature, unitSystem),
                    forecast.precipitationChance
            ));

            dailyContainer.addView(row);
        }
    }

    /** Renders placeholder text when forecast section has no usable data. */
    private void renderEmptyForecastState(LinearLayout container, int messageResId) {
        container.removeAllViews();

        TextView placeholderView = new TextView(this);
        placeholderView.setText(messageResId);
        placeholderView.setTextColor(ContextCompat.getColor(this, R.color.colorTextSecondary));
        placeholderView.setTextSize(14f);
        container.addView(placeholderView);
    }

    /** Formats temperature using active unit system. */
    private String formatTemperature(double temperature, WeatherModels.UnitSystem unitSystem) {
        return numberFormat.format(temperature) + unitSystem.temperatureSymbol;
    }

    /** Formats wind speed using active unit system. */
    private String formatWindSpeed(double windSpeed, WeatherModels.UnitSystem unitSystem) {
        return numberFormat.format(windSpeed) + " " + unitSystem.windSpeedSymbol;
    }

    /** Formats timestamp into screen-friendly date label. */
    private String formatDateTime(long millis, String pattern) {
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(millis));
    }

    /** Converts Unix seconds returned by API into Java milliseconds. */
    private long unixSecondsToMillis(long unixSeconds) {
        return unixSeconds * 1000L;
    }

    /** Converts raw weather description into title-cased sentence. */
    private String capitalizeWords(String value) {
        if (TextUtils.isEmpty(value)) {
            return getString(R.string.unknown_condition);
        }

        String[] parts = value.trim().split("\\s+");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }

            if (builder.length() > 0) {
                builder.append(' ');
            }

            builder.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                builder.append(part.substring(1));
            }
        }

        return builder.toString();
    }

    /** Trims long server alert text so alert card stays readable. */
    private String truncateText(String value, int maxLength) {
        if (TextUtils.isEmpty(value) || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength).trim() + "…";
    }

    /** Matches descriptions commonly associated with dangerous weather. */
    private boolean containsDangerKeyword(String summary) {
        String normalized = summary.toLowerCase(Locale.US);
        String[] keywords = {
                "storm",
                "thunder",
                "tornado",
                "hurricane",
                "squall",
                "extreme",
                "heavy rain",
                "snow"
        };

        for (String keyword : keywords) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }

        return false;
    }

    /** Converts coordinate pair into fallback location label. */
    private String formatCoordinates(double latitude, double longitude) {
        return String.format(Locale.US, "%.3f, %.3f", latitude, longitude);
    }

    /** Updates progress indicator and top status line during load transitions. */
    private void setLoadingState(boolean isLoading, String statusMessage) {
        loadingIndicator.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        refreshButton.setEnabled(!isLoading);

        if (!TextUtils.isEmpty(statusMessage)) {
            updatedAtTextView.setText(statusMessage);
        }
    }

    /** Shows readable error state while keeping app interactive for retry. */
    private void showError(String message) {
        setLoadingState(false, getString(R.string.weather_load_failed, message));
        summaryTextView.setText(R.string.error_loading_weather);
        alertTextView.setText(message);
    }

    /** Converts exception details into shorter user-facing message. */
    private String buildReadableError(Exception exception) {
        String rawMessage = exception.getMessage();
        if (TextUtils.isEmpty(rawMessage)) {
            return getString(R.string.error_generic);
        }

        if (rawMessage.contains("Invalid API key")) {
            return getString(R.string.api_key_invalid);
        }

        return rawMessage;
    }

    /** Converts density-independent pixels into runtime pixel value. */
    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
