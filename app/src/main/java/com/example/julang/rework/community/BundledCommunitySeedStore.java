package com.example.julang.rework.community;

import android.content.res.AssetManager;

import androidx.annotation.Nullable;

/**
 * @deprecated Offline fake seed fallback removed for data honesty; community shows cached or honest
 * offline UI instead. Remove with MainActivity.bundledSeedStore.
 */
@Deprecated
public final class BundledCommunitySeedStore {
    private BundledCommunitySeedStore() {}

    @Nullable
    public static BundledCommunitySeedStore fromAssets(AssetManager assets) {
        return null;
    }
}
