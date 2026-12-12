package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Grounded AI retrieval source reference with mandatory pre-retrieval authorization filtering.
 */
public final class SourceRef {

    public enum SourceType {
        PLACE_CATALOG,
        THREAD,
        COMMENT,
        REVIEW,
        WEATHER,
        ASSET
    }

    private final SourceType sourceType;
    private final String sourceId;
    private final String placeId;
    private final String snippet;
    private final long timestampEpochMs;
    private final String canonicalLink;
    private final DataProvenance provenance;
    private final ThreadRef.Visibility visibility;
    private final ThreadRef.ModerationState moderationState;
    private final String ownerUserId;

    public SourceRef(
            SourceType sourceType,
            String sourceId,
            String placeId,
            String snippet,
            long timestampEpochMs,
            String canonicalLink,
            DataProvenance provenance,
            ThreadRef.Visibility visibility,
            ThreadRef.ModerationState moderationState,
            String ownerUserId) {
        this.sourceType = Objects.requireNonNull(sourceType, "sourceType");
        this.sourceId = ContractIds.requireValidId("sourceId", sourceId);
        this.placeId = placeId == null ? null : ContractIds.requireValidId("placeId", placeId);
        this.snippet = ContractIds.requireNonBlank("snippet", snippet);
        this.timestampEpochMs = timestampEpochMs;
        this.canonicalLink = ContractIds.requireSafeUri("canonicalLink", canonicalLink);
        this.provenance = Objects.requireNonNull(provenance, "provenance");
        this.visibility = Objects.requireNonNull(visibility, "visibility");
        this.moderationState = Objects.requireNonNull(moderationState, "moderationState");
        this.ownerUserId = ownerUserId == null ? null : ContractIds.requireValidId("ownerUserId", ownerUserId);
    }

    public SourceType getSourceType() { return sourceType; }
    public String getSourceId() { return sourceId; }
    public String getPlaceId() { return placeId; }
    public String getSnippet() { return snippet; }
    public long getTimestampEpochMs() { return timestampEpochMs; }
    public String getCanonicalLink() { return canonicalLink; }
    public DataProvenance getProvenance() { return provenance; }
    public ThreadRef.Visibility getVisibility() { return visibility; }
    public ThreadRef.ModerationState getModerationState() { return moderationState; }
    public String getOwnerUserId() { return ownerUserId; }

    /**
     * Enforces authorization before the source enters AI retrieval context ([AI017]).
     */
    public boolean isRetrievableBy(AccountRef requester) {
        if (moderationState == ThreadRef.ModerationState.DELETED
                || moderationState == ThreadRef.ModerationState.HIDDEN) {
            return false;
        }
        if (visibility == ThreadRef.Visibility.PUBLIC) {
            return true;
        }
        if (requester == null || requester.isGuest()) {
            return false;
        }
        if (visibility == ThreadRef.Visibility.AUTHENTICATED) {
            return true;
        }
        return ownerUserId != null && requester.canAccessAccount(ownerUserId);
    }
}
