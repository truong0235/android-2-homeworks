package org.gradle.samples;

public class GoldPrice {
    public final String typeCode;
    public final String currency;
    public final double buy;
    public final double sell;
    public final double changeBuy;
    public final double changeSell;
    public final long updateTime;

    public GoldPrice(String typeCode, String currency, double buy, double sell, double changeBuy, double changeSell, long updateTime) {
        this.typeCode = typeCode;
        this.currency = currency;
        this.buy = buy;
        this.sell = sell;
        this.changeBuy = changeBuy;
        this.changeSell = changeSell;
        this.updateTime = updateTime;
    }
}
