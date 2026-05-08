package org.gradle.samples;

import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class MainActivity extends AppCompatActivity {

    private static final String API_URL = "https://www.vang.today/api/prices";
    private static final String PREFS_NAME = "gold_app";
    private static final String HISTORY_KEY = "calc_history";
    private static final String ALERT_TYPE_KEY = "alert_type";
    private static final String ALERT_LOWER_KEY = "alert_lower";
    private static final String ALERT_UPPER_KEY = "alert_upper";
    private static final String ALERT_LOWER_TRIGGERED_KEY = "alert_lower_triggered";
    private static final String ALERT_UPPER_TRIGGERED_KEY = "alert_upper_triggered";
    private static final long REFRESH_INTERVAL_MS = 60_000L;
    private static final String NOTIFICATION_CHANNEL_ID = "gold_price_alerts";
    private static final int NOTIFICATION_ID_LOWER = 1001;
    private static final int NOTIFICATION_ID_UPPER = 1002;
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 1003;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<GoldPrice> currentPrices = new ArrayList<>();
    private final List<CalculationRecord> calculationHistory = new ArrayList<>();
    private final List<String> historyItems = new ArrayList<>();

    private TextView tvStatus;
    private TableLayout tablePrices;
    private Spinner spinnerGoldType;
    private Spinner spinnerWeightUnit;
    private Spinner spinnerChartType;
    private Spinner spinnerAlertType;
    private EditText etWeight;
    private EditText etLowerThreshold;
    private EditText etUpperThreshold;
    private TextView tvCalcResult;
    private TextView tvUnitMeasure;
    private TextView tvAlertSummary;
    private RadioGroup rgPriceMode;
    private LineChartView chartView;
    private CalculationRecord pendingRecord;
    private ArrayAdapter<String> goldTypeAdapter;
    private ArrayAdapter<String> chartTypeAdapter;
    private ArrayAdapter<String> alertTypeAdapter;
    private ArrayAdapter<String> historyAdapter;
    private String alertTypeCode;
    private Double lowerAlertThreshold;
    private Double upperAlertThreshold;
    private boolean lowerAlertTriggered;
    private boolean upperAlertTriggered;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            fetchCurrentPrices(false);
            handler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        createNotificationChannel();
        requestNotificationPermissionIfNeeded();
        setupSpinners();
        setupHistoryList();
        setupAlertActions();
        loadHistory();
        loadAlertSettings();
        setupActions();
        fetchCurrentPrices(true);
        handler.postDelayed(autoRefreshRunnable, REFRESH_INTERVAL_MS);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(autoRefreshRunnable);
    }

    private void bindViews() {
        tvStatus = findViewById(R.id.tvStatus);
        tablePrices = findViewById(R.id.tablePrices);
        spinnerGoldType = findViewById(R.id.spinnerGoldType);
        spinnerWeightUnit = findViewById(R.id.spinnerWeightUnit);
        spinnerChartType = findViewById(R.id.spinnerChartType);
        spinnerAlertType = findViewById(R.id.spinnerAlertType);
        etWeight = findViewById(R.id.etWeight);
        etLowerThreshold = findViewById(R.id.etLowerThreshold);
        etUpperThreshold = findViewById(R.id.etUpperThreshold);
        tvCalcResult = findViewById(R.id.tvCalcResult);
        tvUnitMeasure = findViewById(R.id.tvUnitMeasure);
        tvAlertSummary = findViewById(R.id.tvAlertSummary);
        rgPriceMode = findViewById(R.id.rgPriceMode);
        chartView = findViewById(R.id.chartView);
    }

    private void setupSpinners() {
        goldTypeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new ArrayList<String>());
        goldTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerGoldType.setAdapter(goldTypeAdapter);

        chartTypeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new ArrayList<String>());
        chartTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerChartType.setAdapter(chartTypeAdapter);

        alertTypeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new ArrayList<String>());
        alertTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAlertType.setAdapter(alertTypeAdapter);

        List<String> weightUnits = new ArrayList<>();
        weightUnits.add("Lượng");
        weightUnits.add("Chỉ");
        weightUnits.add("Gram");

        ArrayAdapter<String> weightAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, weightUnits);
        weightAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerWeightUnit.setAdapter(weightAdapter);
        spinnerWeightUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateUnitMeasureText();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spinnerChartType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadChartDataForSelectedType();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void setupHistoryList() {
        historyAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, historyItems);
        ListView listHistory = findViewById(R.id.listHistory);
        listHistory.setAdapter(historyAdapter);
    }

    private void setupAlertActions() {
        Button btnSaveAlert = findViewById(R.id.btnSaveAlert);
        Button btnClearAlert = findViewById(R.id.btnClearAlert);

        btnSaveAlert.setOnClickListener(v -> saveAlertSettingsFromInputs());
        btnClearAlert.setOnClickListener(v -> clearAlertSettings());
    }

    private void setupActions() {
        Button btnRefresh = findViewById(R.id.btnRefresh);
        Button btnCalculate = findViewById(R.id.btnCalculate);
        Button btnSaveHistory = findViewById(R.id.btnSaveHistory);
        Button btnClearHistory = findViewById(R.id.btnClearHistory);

        btnRefresh.setOnClickListener(v -> fetchCurrentPrices(true));
        btnCalculate.setOnClickListener(v -> calculateGoldPrice());
        btnSaveHistory.setOnClickListener(v -> savePendingHistory());
        btnClearHistory.setOnClickListener(v -> clearHistory());
    }

    private void fetchCurrentPrices(boolean showLoading) {
        if (showLoading) {
            tvStatus.setText("Đang tải giá vàng mới nhất...");
        }

        new Thread(() -> {
            try {
                String response = httpGet(API_URL);
                JSONObject jsonObject = new JSONObject(response);
                JSONObject pricesObject = jsonObject.getJSONObject("prices");
                List<GoldPrice> loadedPrices = new ArrayList<>();

                JSONArray names = pricesObject.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String typeCode = names.getString(i);
                        JSONObject item = pricesObject.getJSONObject(typeCode);
                        GoldPrice price = new GoldPrice(
                                typeCode,
                                item.optString("currency", "VND"),
                                item.optDouble("buy"),
                                item.optDouble("sell"),
                                item.optDouble("change_buy"),
                                item.optDouble("change_sell"),
                                jsonObject.optLong("timestamp")
                        );
                        loadedPrices.add(price);
                    }
                }

                runOnUiThread(() -> updatePriceUi(loadedPrices));
            } catch (Exception e) {
                runOnUiThread(() -> tvStatus.setText("Tải dữ liệu thất bại: " + e.getMessage()));
            }
        }).start();
    }

    private void updatePriceUi(List<GoldPrice> loadedPrices) {
        currentPrices.clear();
        currentPrices.addAll(loadedPrices);
        renderPriceTable();
        syncGoldTypeSpinners();
        checkThresholdAlerts();
        tvStatus.setText("Cập nhật lúc: " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
        if (!currentPrices.isEmpty()) {
            loadChartDataForSelectedType();
        }
    }

    private void renderPriceTable() {
        tablePrices.removeAllViews();
        tablePrices.addView(createHeaderRow());

        for (GoldPrice price : currentPrices) {
            TableRow row = new TableRow(this);
            double displaySell = resolveDisplaySell(price);
            row.addView(createCell(price.typeCode, true));
            row.addView(createCell(formatNumber(price.buy), false));
            row.addView(createCell(formatNumber(displaySell), false));
            row.addView(createCell(normalizeCurrency(price.typeCode, price.currency), false));
            tablePrices.addView(row);
        }
    }

    private TableRow createHeaderRow() {
        TableRow header = new TableRow(this);
        header.setBackgroundColor(0xFFE0E0E0);
        header.addView(createCell("Loại", true));
        header.addView(createCell("Mua", true));
        header.addView(createCell("Bán", true));
        header.addView(createCell("Tiền tệ", true));
        return header;
    }

    private TextView createCell(String text, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setPadding(18, 18, 18, 18);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(0xFF212121);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
    }

    private void syncGoldTypeSpinners() {
        String selectedGoldType = spinnerGoldType.getSelectedItem() != null
                ? spinnerGoldType.getSelectedItem().toString() : null;
        String selectedChartType = spinnerChartType.getSelectedItem() != null
                ? spinnerChartType.getSelectedItem().toString() : null;
        String selectedAlertType = !TextUtils.isEmpty(alertTypeCode)
                ? alertTypeCode
                : (spinnerAlertType.getSelectedItem() != null ? spinnerAlertType.getSelectedItem().toString() : null);

        List<String> labels = new ArrayList<>();
        for (GoldPrice price : currentPrices) {
            labels.add(price.typeCode);
        }
        goldTypeAdapter.clear();
        goldTypeAdapter.addAll(labels);
        goldTypeAdapter.notifyDataSetChanged();
        restoreSpinnerSelection(spinnerGoldType, labels, selectedGoldType);

        chartTypeAdapter.clear();
        chartTypeAdapter.addAll(labels);
        chartTypeAdapter.notifyDataSetChanged();
        restoreSpinnerSelection(spinnerChartType, labels, selectedChartType);

        alertTypeAdapter.clear();
        alertTypeAdapter.addAll(labels);
        alertTypeAdapter.notifyDataSetChanged();
        restoreSpinnerSelection(spinnerAlertType, labels, selectedAlertType);

        updateAlertSummary();
    }

    private void calculateGoldPrice() {
        if (currentPrices.isEmpty()) {
            Toast.makeText(this, "Chưa tải xong dữ liệu giá", Toast.LENGTH_SHORT).show();
            return;
        }

        String weightText = etWeight.getText().toString().trim();
        if (TextUtils.isEmpty(weightText)) {
            etWeight.setError("Nhập khối lượng");
            return;
        }

        double inputWeight = Double.parseDouble(weightText);
        double weightInTael = convertToTael(inputWeight, String.valueOf(spinnerWeightUnit.getSelectedItem()));
        String selectedType = String.valueOf(spinnerGoldType.getSelectedItem());
        GoldPrice selectedPrice = findGoldPrice(selectedType);

        if (selectedPrice == null) {
            Toast.makeText(this, "Không tìm thấy loại vàng", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean useBuyPrice = rgPriceMode.getCheckedRadioButtonId() == R.id.rbBuy;
        double unitPrice = useBuyPrice ? selectedPrice.buy : resolveDisplaySell(selectedPrice);
        double total = unitPrice * weightInTael;
        String mode = useBuyPrice ? "Giá mua" : "Giá bán";
        String currency = normalizeCurrency(selectedPrice.typeCode, selectedPrice.currency);
        String result = selectedType + " | " + mode + " | " + formatWeight(inputWeight) + " "
                + spinnerWeightUnit.getSelectedItem() + " = " + formatCurrency(total) + " " + currency;

        tvCalcResult.setText(result);

        pendingRecord = new CalculationRecord(
                selectedType,
                mode,
                inputWeight,
                String.valueOf(spinnerWeightUnit.getSelectedItem()),
                unitPrice,
                total,
                System.currentTimeMillis()
        );
    }

    private void savePendingHistory() {
        if (pendingRecord == null) {
            Toast.makeText(this, "Chưa có kết quả để lưu", Toast.LENGTH_SHORT).show();
            return;
        }
        calculationHistory.add(0, pendingRecord);
        refreshHistoryUi();
        saveHistory();
        pendingRecord = null;
        Toast.makeText(this, "Đã lưu lịch sử", Toast.LENGTH_SHORT).show();
    }

    private void loadChartDataForSelectedType() {
        Object selected = spinnerChartType.getSelectedItem();
        if (selected == null) {
            return;
        }

        String typeCode = selected.toString();
        tvStatus.setText("Đang tải biểu đồ 7 ngày cho " + typeCode + "...");
        new Thread(() -> {
            try {
                String response = httpGet(API_URL + "?type=" + typeCode + "&days=7");
                JSONObject jsonObject = new JSONObject(response);
                JSONArray historyArray = jsonObject.getJSONArray("history");
                List<LineChartView.PointValue> points = new ArrayList<>();
                String currency = "VND";
                boolean preferBuyValue = false;

                GoldPrice livePrice = findGoldPrice(typeCode);
                if (livePrice != null) {
                    currency = normalizeCurrency(typeCode, livePrice.currency);
                    preferBuyValue = shouldUseBuyForDisplay(livePrice);
                }

                for (int i = 0; i < historyArray.length(); i++) {
                    JSONObject item = historyArray.getJSONObject(i);
                    String date = item.optString("date");
                    JSONObject prices = item.optJSONObject("prices");
                    if (prices == null) {
                        continue;
                    }
                    JSONObject typeData = prices.optJSONObject(typeCode);
                    if (typeData == null) {
                        continue;
                    }
                    double buyValue = typeData.optDouble("buy");
                    double sellValue = typeData.optDouble("sell");
                    double value = preferBuyValue || sellValue <= 0 ? buyValue : sellValue;
                    if (value <= 0) {
                        value = buyValue;
                    }
                    if (value > 0) {
                        points.add(new LineChartView.PointValue(date.substring(5), (float) value));
                    }
                }

                Collections.reverse(points);
                final String chartCurrency = currency;
                runOnUiThread(() -> {
                    chartView.setData(points, typeCode + " - Giá 7 ngày ", chartCurrency);
                    tvStatus.setText("Cập nhật lúc: " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
                });
            } catch (Exception e) {
                runOnUiThread(() -> tvStatus.setText("Tải biểu đồ thất bại: " + e.getMessage()));
            }
        }).start();
    }

    private String httpGet(String urlString) throws Exception {
        HttpURLConnection connection = null;
        InputStream inputStream = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.connect();

            inputStream = connection.getResponseCode() >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();

            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            reader.close();
            return builder.toString();
        } finally {
            if (inputStream != null) {
                inputStream.close();
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private GoldPrice findGoldPrice(String typeCode) {
        for (GoldPrice price : currentPrices) {
            if (price.typeCode.equals(typeCode)) {
                return price;
            }
        }
        return null;
    }

    private double resolveDisplaySell(GoldPrice price) {
        if (price == null) {
            return 0;
        }
        return shouldUseBuyForDisplay(price) ? price.buy : price.sell;
    }

    private boolean shouldUseBuyForDisplay(GoldPrice price) {
        return price != null && price.sell <= 0;
    }

    private double convertToTael(double value, String unit) {
        if ("Chỉ".equals(unit)) {
            return value / 10.0;
        }
        if ("Gram".equals(unit)) {
            return value / 37.5;
        }
        return value;
    }

    private void updateUnitMeasureText() {
        Object selected = spinnerWeightUnit.getSelectedItem();
        if (selected == null) {
            tvUnitMeasure.setText("");
            return;
        }
        String unit = selected.toString();
        if ("Lượng".equals(unit)) {
            tvUnitMeasure.setText("1 lượng = 37.5g");
        } else if ("Chỉ".equals(unit)) {
            tvUnitMeasure.setText("1 chỉ = 3.75g = 0.1 lượng");
        } else {
            tvUnitMeasure.setText("1 gram = 0.0267 lượng");
        }
    }

    private void loadHistory() {
        calculationHistory.clear();
        String raw = getAppPreferences().getString(HISTORY_KEY, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                calculationHistory.add(CalculationRecord.fromJson(object));
            }
        } catch (Exception ignored) {
        }
        refreshHistoryUi();
    }

    private void saveHistory() {
        JSONArray array = new JSONArray();
        for (CalculationRecord record : calculationHistory) {
            array.put(record.toJson());
        }
        getAppPreferences()
                .edit()
                .putString(HISTORY_KEY, array.toString())
                .apply();
    }

    private void clearHistory() {
        calculationHistory.clear();
        saveHistory();
        refreshHistoryUi();
        pendingRecord = null;
        tvCalcResult.setText("Kết quả hiển thị ở đây");
    }

    private void refreshHistoryUi() {
        historyItems.clear();
        SimpleDateFormat format = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
        for (CalculationRecord record : calculationHistory) {
            historyItems.add(record.goldType + " | " + record.priceMode + " | "
                    + formatWeight(record.weight) + " " + record.weightUnit + " | "
                    + formatCurrency(record.totalPrice) + "\n"
                    + format.format(new Date(record.createdAt)));
        }
        if (historyItems.isEmpty()) {
            historyItems.add("Chưa có lịch sử");
        }
        historyAdapter.notifyDataSetChanged();
    }

    private String formatNumber(double value) {
        return NumberFormat.getNumberInstance(Locale.US).format(value);
    }

    private String formatCurrency(double value) {
        return NumberFormat.getNumberInstance(Locale.US).format(Math.round(value));
    }

    private String formatSigned(double value) {
        String prefix = value > 0 ? "+" : "";
        return prefix + formatNumber(value);
    }

    private String formatWeight(double value) {
        return new DecimalFormat("0.##").format(value);
    }

    private String normalizeCurrency(String typeCode, String apiCurrency) {
        if (Objects.equals(typeCode, "XAUUSD")) {
            return "USD";
        }
        return TextUtils.isEmpty(apiCurrency) ? "VND" : apiCurrency;
    }

    private void saveAlertSettingsFromInputs() {
        Object selectedType = spinnerAlertType.getSelectedItem();
        if (selectedType == null) {
            Toast.makeText(this, "Chưa có mã vàng để đặt cảnh báo", Toast.LENGTH_SHORT).show();
            return;
        }

        Double lowerValue = parseOptionalDouble(etLowerThreshold.getText().toString());
        Double upperValue = parseOptionalDouble(etUpperThreshold.getText().toString());
        if (lowerValue == null && upperValue == null) {
            etLowerThreshold.setError("Nhập ít nhất 1 ngưỡng");
            return;
        }
        if (lowerValue != null && upperValue != null && lowerValue > upperValue) {
            etLowerThreshold.setError("Ngưỡng thấp phải nhỏ hơn hoặc bằng ngưỡng cao");
            return;
        }

        alertTypeCode = selectedType.toString();
        lowerAlertThreshold = lowerValue;
        upperAlertThreshold = upperValue;
        lowerAlertTriggered = false;
        upperAlertTriggered = false;
        persistAlertSettings();
        updateAlertSummary();
        checkThresholdAlerts();
        Toast.makeText(this, "Đã lưu cảnh báo giá", Toast.LENGTH_SHORT).show();
    }

    private void clearAlertSettings() {
        alertTypeCode = null;
        lowerAlertThreshold = null;
        upperAlertThreshold = null;
        lowerAlertTriggered = false;
        upperAlertTriggered = false;
        etLowerThreshold.setText("");
        etUpperThreshold.setText("");
        getAppPreferences().edit()
                .remove(ALERT_TYPE_KEY)
                .remove(ALERT_LOWER_KEY)
                .remove(ALERT_UPPER_KEY)
                .remove(ALERT_LOWER_TRIGGERED_KEY)
                .remove(ALERT_UPPER_TRIGGERED_KEY)
                .apply();
        updateAlertSummary();
        Toast.makeText(this, "Đã xóa cảnh báo giá", Toast.LENGTH_SHORT).show();
    }

    private void loadAlertSettings() {
        SharedPreferences preferences = getAppPreferences();
        alertTypeCode = preferences.getString(ALERT_TYPE_KEY, null);
        lowerAlertThreshold = parseOptionalDouble(preferences.getString(ALERT_LOWER_KEY, null));
        upperAlertThreshold = parseOptionalDouble(preferences.getString(ALERT_UPPER_KEY, null));
        lowerAlertTriggered = preferences.getBoolean(ALERT_LOWER_TRIGGERED_KEY, false);
        upperAlertTriggered = preferences.getBoolean(ALERT_UPPER_TRIGGERED_KEY, false);

        etLowerThreshold.setText(lowerAlertThreshold == null ? "" : formatNumber(lowerAlertThreshold));
        etUpperThreshold.setText(upperAlertThreshold == null ? "" : formatNumber(upperAlertThreshold));
        updateAlertSummary();
    }

    private void persistAlertSettings() {
        getAppPreferences().edit()
                .putString(ALERT_TYPE_KEY, alertTypeCode)
                .putString(ALERT_LOWER_KEY, lowerAlertThreshold == null ? null : String.valueOf(lowerAlertThreshold))
                .putString(ALERT_UPPER_KEY, upperAlertThreshold == null ? null : String.valueOf(upperAlertThreshold))
                .putBoolean(ALERT_LOWER_TRIGGERED_KEY, lowerAlertTriggered)
                .putBoolean(ALERT_UPPER_TRIGGERED_KEY, upperAlertTriggered)
                .apply();
    }

    private void updateAlertSummary() {
        if (TextUtils.isEmpty(alertTypeCode) || (lowerAlertThreshold == null && upperAlertThreshold == null)) {
            tvAlertSummary.setText("Chưa bật cảnh báo giá");
            return;
        }

        StringBuilder builder = new StringBuilder();
        builder.append("Theo dõi ").append(alertTypeCode).append(" | Giá hiện tại: ");

        GoldPrice price = findGoldPrice(alertTypeCode);
        if (price == null) {
            builder.append("chưa có dữ liệu");
        } else {
            builder.append(formatNumber(resolveDisplaySell(price))).append(" ")
                    .append(normalizeCurrency(price.typeCode, price.currency));
        }

        if (lowerAlertThreshold != null) {
            builder.append("\nChạm đáy khi <= ").append(formatNumber(lowerAlertThreshold));
        }
        if (upperAlertThreshold != null) {
            builder.append("\nChạm đỉnh khi >= ").append(formatNumber(upperAlertThreshold));
        }
        tvAlertSummary.setText(builder.toString());
    }

    private void checkThresholdAlerts() {
        if (TextUtils.isEmpty(alertTypeCode)) {
            updateAlertSummary();
            return;
        }

        GoldPrice price = findGoldPrice(alertTypeCode);
        if (price == null) {
            updateAlertSummary();
            return;
        }

        double currentValue = resolveDisplaySell(price);
        String currency = normalizeCurrency(price.typeCode, price.currency);
        boolean stateChanged = false;

        if (lowerAlertThreshold != null) {
            if (currentValue <= lowerAlertThreshold) {
                if (!lowerAlertTriggered) {
                    sendPriceNotification(NOTIFICATION_ID_LOWER, price.typeCode,
                            "Giá vàng chạm ngưỡng thấp",
                            "Giá hiện tại " + formatNumber(currentValue) + " " + currency
                                    + " đã <= " + formatNumber(lowerAlertThreshold));
                    lowerAlertTriggered = true;
                    stateChanged = true;
                }
            } else if (lowerAlertTriggered) {
                lowerAlertTriggered = false;
                stateChanged = true;
            }
        }

        if (upperAlertThreshold != null) {
            if (currentValue >= upperAlertThreshold) {
                if (!upperAlertTriggered) {
                    sendPriceNotification(NOTIFICATION_ID_UPPER, price.typeCode,
                            "Giá vàng chạm ngưỡng cao",
                            "Giá hiện tại " + formatNumber(currentValue) + " " + currency
                                    + " đã >= " + formatNumber(upperAlertThreshold));
                    upperAlertTriggered = true;
                    stateChanged = true;
                }
            } else if (upperAlertTriggered) {
                upperAlertTriggered = false;
                stateChanged = true;
            }
        }

        if (stateChanged) {
            persistAlertSettings();
        }
        updateAlertSummary();
    }

    @SuppressLint("MissingPermission")
    private void sendPriceNotification(int notificationId, String typeCode, String title, String content) {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, "android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(typeCode + " | " + content)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(typeCode + " | " + content))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true);

        NotificationManagerCompat.from(this).notify(notificationId, builder.build());
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Gold price alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription("Thông báo khi giá vàng chạm ngưỡng cài đặt");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, "android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{"android.permission.POST_NOTIFICATIONS"},
                    NOTIFICATION_PERMISSION_REQUEST_CODE);
        }
    }

    private SharedPreferences getAppPreferences() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private void restoreSpinnerSelection(Spinner spinner, List<String> items, String targetValue) {
        if (TextUtils.isEmpty(targetValue) || items.isEmpty()) {
            return;
        }
        int index = items.indexOf(targetValue);
        if (index >= 0) {
            spinner.setSelection(index);
        }
    }

    private Double parseOptionalDouble(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return null;
        }
        try {
            return Double.parseDouble(raw.replace(",", ""));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
