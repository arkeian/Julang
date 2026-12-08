package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.WeatherSnapshot;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Typed weather domain bundle separating current observation, hourly/daily forecasts,
 * and optional official warnings ([WTH002], [WTH004]).
 */
public final class WeatherBundle {

    public static final class DailyEntry {
        public final String dateIso;
        public final int weatherCode;
        public final double tempMaxC;
        public final double tempMinC;
        public final int rainProbabilityPercent;
        public final String sunrise;
        public final String sunset;

        public DailyEntry(
                String dateIso,
                int weatherCode,
                double tempMaxC,
                double tempMinC,
                int rainProbabilityPercent,
                String sunrise,
                String sunset) {
            this.dateIso = dateIso;
            this.weatherCode = weatherCode;
            this.tempMaxC = tempMaxC;
            this.tempMinC = tempMinC;
            this.rainProbabilityPercent = Math.max(0, Math.min(100, rainProbabilityPercent));
            this.sunrise = sunrise == null ? "" : sunrise;
            this.sunset = sunset == null ? "" : sunset;
        }
    }

    public final WeatherSnapshot observation;
    public final List<WeatherSnapshot> hourlyForecasts;
    public final List<DailyEntry> dailyForecasts;
    public final WeatherSnapshot officialWarning;
    public final String warningHeadline;
    public final String warningDescription;
    public final String ianaTimezone;
    public final double apparentTemperatureC;
    public final int humidityPercent;
    public final double windSpeedKmh;
    public final double surfacePressureHpa;
    public final boolean isDay;
    public final DataProvenance provenance;
    public final long fetchedAtEpochMs;

    public WeatherBundle(
            WeatherSnapshot observation,
            List<WeatherSnapshot> hourlyForecasts,
            List<DailyEntry> dailyForecasts,
            WeatherSnapshot officialWarning,
            String warningHeadline,
            String warningDescription,
            String ianaTimezone,
            double apparentTemperatureC,
            int humidityPercent,
            double windSpeedKmh,
            double surfacePressureHpa,
            boolean isDay,
            DataProvenance provenance,
            long fetchedAtEpochMs) {
        this.observation = Objects.requireNonNull(observation, "observation");
        this.hourlyForecasts = hourlyForecasts == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(hourlyForecasts);
        this.dailyForecasts = dailyForecasts == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(dailyForecasts);
        this.officialWarning = officialWarning;
        this.warningHeadline = warningHeadline;
        this.warningDescription = warningDescription;
        this.ianaTimezone = ianaTimezone;
        this.apparentTemperatureC = apparentTemperatureC;
        this.humidityPercent = humidityPercent;
        this.windSpeedKmh = windSpeedKmh;
        this.surfacePressureHpa = surfacePressureHpa;
        this.isDay = isDay;
        this.provenance = Objects.requireNonNull(provenance, "provenance");
        this.fetchedAtEpochMs = fetchedAtEpochMs;
    }

    public WeatherBundle withWarningAndProvenance(
            WeatherSnapshot warning,
            String headline,
            String description,
            DataProvenance newProvenance) {
        return new WeatherBundle(
                observation,
                hourlyForecasts,
                dailyForecasts,
                warning,
                headline,
                description,
                ianaTimezone,
                apparentTemperatureC,
                humidityPercent,
                windSpeedKmh,
                surfacePressureHpa,
                isDay,
                newProvenance == null ? provenance : newProvenance,
                fetchedAtEpochMs);
    }
}
