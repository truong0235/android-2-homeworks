package org.gradle.samples;

import org.json.JSONException;
import org.json.JSONObject;

public class CalculationRecord {
    public final String goldType;
    public final String priceMode;
    public final double weight;
    public final String weightUnit;
    public final double unitPrice;
    public final double totalPrice;
    public final long createdAt;

    public CalculationRecord(String goldType, String priceMode, double weight, String weightUnit,
                             double unitPrice, double totalPrice, long createdAt) {
        this.goldType = goldType;
        this.priceMode = priceMode;
        this.weight = weight;
        this.weightUnit = weightUnit;
        this.unitPrice = unitPrice;
        this.totalPrice = totalPrice;
        this.createdAt = createdAt;
    }

    public JSONObject toJson() {
        JSONObject jsonObject = new JSONObject();
        try {
            jsonObject.put("goldType", goldType);
            jsonObject.put("priceMode", priceMode);
            jsonObject.put("weight", weight);
            jsonObject.put("weightUnit", weightUnit);
            jsonObject.put("unitPrice", unitPrice);
            jsonObject.put("totalPrice", totalPrice);
            jsonObject.put("createdAt", createdAt);
        } catch (JSONException ignored) {
        }
        return jsonObject;
    }

    public static CalculationRecord fromJson(JSONObject jsonObject) {
        return new CalculationRecord(
                jsonObject.optString("goldType"),
                jsonObject.optString("priceMode"),
                jsonObject.optDouble("weight"),
                jsonObject.optString("weightUnit"),
                jsonObject.optDouble("unitPrice"),
                jsonObject.optDouble("totalPrice"),
                jsonObject.optLong("createdAt")
        );
    }
}
