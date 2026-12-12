package com.example.julang.rework.community;

import androidx.annotation.Nullable;

/**
 * @deprecated Pure pass-through to liveApi (fake offline seed fallback removed for data honesty).
 * Remove with MainActivity.bundledSeedStore and pass HttpCommunityApi directly.
 */
@Deprecated
public final class SeededFallbackCommunityApi implements CommunityMediaApi {
    private final CommunityMediaApi liveApi;

    public SeededFallbackCommunityApi(CommunityMediaApi liveApi, @Nullable BundledCommunitySeedStore ignored) {
        this.liveApi = liveApi;
    }

    @Override
    public Response request(String account, String session, String method, String path, String json, String operationId) {
        return liveApi.request(account, session, method, path, json, operationId);
    }

    @Override
    public Response uploadMedia(String account, String session, String mime, byte[] payload) {
        return liveApi.uploadMedia(account, session, mime, payload);
    }

    @Override
    public byte[] downloadRelativeImage(String relativePath) {
        return liveApi.downloadRelativeImage(relativePath);
    }

    @Override
    public Response fetchPublicUser(String userId) {
        return liveApi.fetchPublicUser(userId);
    }
}
