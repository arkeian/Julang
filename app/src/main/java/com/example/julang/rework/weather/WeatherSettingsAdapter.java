package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.settings.SettingsAdapterRegistry;

/**
 * Settings adapter slot for Weather provider status & privacy disclosure ([WTH001], [WTH010], [WTH013]).
 */
public final class WeatherSettingsAdapter implements SettingsAdapterRegistry.SettingsActionAdapter {

    private final String activeProviderSummary;

    public WeatherSettingsAdapter() {
        this("Open-Meteo aktif (CC BY 4.0) + seam peringatan resmi BMKG · lokasi dibulatkan ~1,1 km");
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
                "Penyedia cuaca: Open-Meteo (CC BY 4.0) dengan dukungan adapter peringatan resmi BMKG "
                        + "dan pembulatan koordinat 2 desimal (~1,1 km) untuk privasi.");
    }
}
