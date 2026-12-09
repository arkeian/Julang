package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.settings.SettingsAdapterRegistry;

/**
 * Exposes W07 local AI capability status to W01 SettingsAdapterRegistry ([AI012], [AX023]).
 */
public final class AiSettingsAdapter implements SettingsAdapterRegistry.SettingsActionAdapter {

    private final AiModels.CapabilityTier capabilityTier;
    private final Runnable onOpenAiSettings;

    public AiSettingsAdapter(AiModels.CapabilityTier capabilityTier, Runnable onOpenAiSettings) {
        this.capabilityTier = capabilityTier == null ? AiModels.CapabilityTier.RETRIEVAL_ONLY : capabilityTier;
        this.onOpenAiSettings = onOpenAiSettings;
    }

    @Override
    public String getStatusSummary() {
        return capabilityTier.labelIndonesian;
    }

    @Override
    public boolean isActionable() {
        return true;
    }

    @Override
    public AppResult<String> invoke() {
        if (onOpenAiSettings != null) {
            onOpenAiSettings.run();
        }
        return AppResult.success(capabilityTier.id);
    }
}
