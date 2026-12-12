package com.example.julang.rework.community;

import androidx.annotation.Nullable;

/**
 * Wraps the live {@link CommunityMediaApi} and falls back to {@link BundledCommunitySeedStore}
 * for read-only community queries when the live backend is unreachable (status 0 or 5xx).
 * Write operations (POST/PUT/PATCH/DELETE) and explicit 4xx responses are never fabricated.
 */
public final class SeededFallbackCommunityApi implements CommunityMediaApi {
    private final CommunityMediaApi liveApi;
    @Nullable private final BundledCommunitySeedStore seedStore;

    public SeededFallbackCommunityApi(
            CommunityMediaApi liveApi,
            @Nullable BundledCommunitySeedStore seedStore) {
        this.liveApi = liveApi;
        this.seedStore = seedStore;
    }

    @Override
    public Response request(
            String account,
            String session,
            String method,
            String path,
            String json,
            String operationId) {
        Response live = liveApi.request(account, session, method, path, json, operationId);
        if (isUnavailable(live) && seedStore != null && "GET".equalsIgnoreCase(method)) {
            Response fallback = seedStore.handleGet(account, path);
            if (fallback != null) {
                return fallback;
            }
        }
        return live;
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
        Response live = liveApi.fetchPublicUser(userId);
        if (isUnavailable(live) && seedStore != null) {
            Response fallback = seedStore.fetchPublicUser(userId);
            if (fallback != null) {
                return fallback;
            }
        }
        return live;
    }

    private static boolean isUnavailable(@Nullable Response res) {
        return res == null || res.status == 0 || res.status >= 500;
    }
}
