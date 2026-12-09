package com.example.julang.rework.settings;

import com.example.julang.rework.core.contracts.AppResult;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Connects Settings slots to real feature adapters (account, offline packs, AI, diagnostics).
 * Unconnected external packages explicitly report INTEGRATION_PENDING rather than fake toggles ([AX023]).
 */
public final class SettingsAdapterRegistry {

    public enum AdapterSlot {
        ACCOUNT_SESSION("W03"),
        OFFLINE_PACKS("W08"),
        LOCAL_AI_MODELS("W07"),
        WEATHER_PROVIDER("W04"),
        NOTIFICATIONS("W01"),
        SYSTEM_PERMISSIONS("W01"),
        SENSOR_DIAGNOSTICS("W01");

        public final String ownerPackage;

        AdapterSlot(String ownerPackage) {
            this.ownerPackage = ownerPackage;
        }
    }

    public interface SettingsActionAdapter {
        String getStatusSummary();
        boolean isActionable();
        AppResult<String> invoke();
    }

    private final Map<AdapterSlot, SettingsActionAdapter> adapters = new EnumMap<>(AdapterSlot.class);

    public void register(AdapterSlot slot, SettingsActionAdapter adapter) {
        if (slot != null && adapter != null) {
            adapters.put(slot, adapter);
        }
    }

    public SettingsActionAdapter get(AdapterSlot slot) {
        return adapters.get(slot);
    }

    public boolean isConnected(AdapterSlot slot) {
        SettingsActionAdapter a = adapters.get(slot);
        return a != null && a.isActionable();
    }

    public String statusFor(AdapterSlot slot, String pendingFallbackIndonesian) {
        SettingsActionAdapter a = adapters.get(slot);
        return a != null ? a.getStatusSummary() : pendingFallbackIndonesian;
    }

    public Map<AdapterSlot, SettingsActionAdapter> snapshot() {
        return Collections.unmodifiableMap(new EnumMap<>(adapters));
    }
}
