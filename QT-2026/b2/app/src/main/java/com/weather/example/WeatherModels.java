package com.weather.example;

import java.util.List;

/** Holds immutable models shared across weather screen UI. */
public final class WeatherModels {

    /** Prevents utility holder from being instantiated. */
    private WeatherModels() {
    }

    /** Describes unit system used for API requests and value rendering. */
    public enum UnitSystem {
        METRIC("metric", "°C", "m/s", 35.0, 0.0),
        IMPERIAL("imperial", "°F", "mph", 95.0, 32.0);

        public final String apiValue;
        public final String temperatureSymbol;
        public final String windSpeedSymbol;
        public final double hotAlertThreshold;
        public final double coldAlertThreshold;

        /** Stores OpenWeather query value plus visible unit metadata. */
        UnitSystem(String apiValue, String temperatureSymbol, String windSpeedSymbol,
                   double hotAlertThreshold, double coldAlertThreshold) {
            this.apiValue = apiValue;
            this.temperatureSymbol = temperatureSymbol;
            this.windSpeedSymbol = windSpeedSymbol;
            this.hotAlertThreshold = hotAlertThreshold;
            this.coldAlertThreshold = coldAlertThreshold;
        }

        /** Converts toggle state into matching unit system. */
        public static UnitSystem fromToggleState(boolean useImperial) {
            return useImperial ? IMPERIAL : METRIC;
        }
    }

    /** Carries current conditions, forecast blocks, and alert data for screen. */
    public static final class WeatherSnapshot {
        public final String locationName;
        public final double latitude;
        public final double longitude;
        public final double temperature;
        public final int humidity;
        public final double windSpeed;
        public final String summary;
        public final long updatedAtMillis;
        public final UnitSystem unitSystem;
        public final List<HourlyForecast> hourlyForecasts;
        public final List<DailyForecast> dailyForecasts;
        public final List<String> alerts;

        /** Creates complete weather payload ready for UI rendering. */
        public WeatherSnapshot(String locationName, double latitude, double longitude,
                               double temperature, int humidity, double windSpeed,
                               String summary, long updatedAtMillis, UnitSystem unitSystem,
                               List<HourlyForecast> hourlyForecasts,
                               List<DailyForecast> dailyForecasts,
                               List<String> alerts) {
            this.locationName = locationName;
            this.latitude = latitude;
            this.longitude = longitude;
            this.temperature = temperature;
            this.humidity = humidity;
            this.windSpeed = windSpeed;
            this.summary = summary;
            this.updatedAtMillis = updatedAtMillis;
            this.unitSystem = unitSystem;
            this.hourlyForecasts = hourlyForecasts;
            this.dailyForecasts = dailyForecasts;
            this.alerts = alerts;
        }
    }

    /** Carries one hourly forecast card. */
    public static final class HourlyForecast {
        public final long timeMillis;
        public final double temperature;
        public final String summary;
        public final int precipitationChance;

        /** Creates compact hourly forecast view model. */
        public HourlyForecast(long timeMillis, double temperature, String summary,
                              int precipitationChance) {
            this.timeMillis = timeMillis;
            this.temperature = temperature;
            this.summary = summary;
            this.precipitationChance = precipitationChance;
        }
    }

    /** Carries one daily forecast row. */
    public static final class DailyForecast {
        public final long timeMillis;
        public final double minTemperature;
        public final double maxTemperature;
        public final int humidity;
        public final double windSpeed;
        public final int precipitationChance;
        public final String summary;

        /** Creates daily forecast view model for seven-day section. */
        public DailyForecast(long timeMillis, double minTemperature, double maxTemperature,
                             int humidity, double windSpeed, int precipitationChance,
                             String summary) {
            this.timeMillis = timeMillis;
            this.minTemperature = minTemperature;
            this.maxTemperature = maxTemperature;
            this.humidity = humidity;
            this.windSpeed = windSpeed;
            this.precipitationChance = precipitationChance;
            this.summary = summary;
        }
    }
}
