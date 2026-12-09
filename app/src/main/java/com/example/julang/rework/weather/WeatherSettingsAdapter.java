package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.settings.SettingsAdapterRegistry;

/**
 * Settings adapter slot for Weather provider status & privacy disclosure ([WTH001], [WTH010], [WTH013]).
 */
public final class WeatherSettingsAdapter implements SettingsAdapterRegistry.SettingsActionAdapter {

    private final String activeProviderSummary;

    public WeatherSettingsAdapter() {
        this("Prakiraan Open-Meteo & peringatan resmi BMKG · Ketuk untuk detail");
    }

    public WeatherSettingsAdapter(String activeProviderSummary) {
        this.activeProviderSummary = activeProviderSummary;
    }

    @Override
    public String getStatusSummary() {
        return activeProviderSummary;
    }

    @Override
    public boolean isActionable() {
        return true;
    }

    @Override
    public AppResult<String> invoke() {
        return AppResult.success(
                "Menampilkan prakiraan Open-Meteo (CC BY 4.0) serta informasi peringatan dini BMKG Indonesia.");
    }
}
