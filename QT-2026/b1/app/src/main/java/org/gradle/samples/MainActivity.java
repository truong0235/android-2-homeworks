package org.gradle.samples;

import androidx.appcompat.app.AppCompatActivity;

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
    private static final String HISTORY_KEY = "calc_history";
    private static final long REFRESH_INTERVAL_MS = 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<GoldPrice> currentPrices = new ArrayList<>();
    private final List<CalculationRecord> calculationHistory = new ArrayList<>();
    private final List<String> historyItems = new ArrayList<>();

    private TextView tvStatus;
    private TableLayout tablePrices;
    private Spinner spinnerGoldType;
    private Spinner spinnerWeightUnit;
    private Spinner spinnerChartType;
    private EditText etWeight;
    private TextView tvCalcResult;
    private TextView tvUnitMeasure;
    private RadioGroup rgPriceMode;
    private LineChartView chartView;
    private CalculationRecord pendingRecord;
    private ArrayAdapter<String> goldTypeAdapter;
    private ArrayAdapter<String> chartTypeAdapter;
    private ArrayAdapter<String> historyAdapter;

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
        setupSpinners();
        setupHistoryList();
        loadHistory();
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
        etWeight = findViewById(R.id.etWeight);
        tvCalcResult = findViewById(R.id.tvCalcResult);
        tvUnitMeasure = findViewById(R.id.tvUnitMeasure);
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
        List<String> labels = new ArrayList<>();
        for (GoldPrice price : currentPrices) {
            labels.add(price.typeCode);
        }
        goldTypeAdapter.clear();
        goldTypeAdapter.addAll(labels);
        goldTypeAdapter.notifyDataSetChanged();

        chartTypeAdapter.clear();
        chartTypeAdapter.addAll(labels);
        chartTypeAdapter.notifyDataSetChanged();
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
        String raw = getSharedPreferences("gold_app", MODE_PRIVATE).getString(HISTORY_KEY, "[]");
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
        getSharedPreferences("gold_app", MODE_PRIVATE)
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
}
