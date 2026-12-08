package com.example.julang.rework.core.contracts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Community discussion thread contract linked to canonical place IDs.
 */
public final class ThreadRef {

    public enum Visibility {
        PUBLIC,
        AUTHENTICATED,
        PRIVATE
    }

    public enum ModerationState {
        ACTIVE,
        HIDDEN,
        DELETED,
        FLAGGED
    }

    private final String threadId;
    private final Visibility visibility;
    private final ModerationState moderationState;
    private final String authorUserId;
    private final String authorDisplayName;
    private final String title;
    private final long createdAtEpochMs;
    private final Long updatedAtEpochMs;
    private final List<String> placeIds;
    private final String cursor;

    public ThreadRef(
            String threadId,
            Visibility visibility,
            ModerationState moderationState,
            String authorUserId,
            String authorDisplayName,
            String title,
            long createdAtEpochMs,
            Long updatedAtEpochMs,
            List<String> placeIds,
            String cursor) {
        this.threadId = ContractIds.requireValidId("threadId", threadId);
        this.visibility = Objects.requireNonNull(visibility, "visibility");
        this.moderationState = Objects.requireNonNull(moderationState, "moderationState");
        this.authorUserId = ContractIds.requireValidId("authorUserId", authorUserId);
        this.authorDisplayName = ContractIds.requireNonBlank("authorDisplayName", authorDisplayName);
        this.title = ContractIds.requireNonBlank("title", title);
        if (createdAtEpochMs < 0) {
            throw new IllegalArgumentException("createdAtEpochMs must be >= 0");
        }
        this.createdAtEpochMs = createdAtEpochMs;
        this.updatedAtEpochMs = updatedAtEpochMs;
        List<String> validatedPlaces = new ArrayList<>();
        if (placeIds != null) {
            for (String pid : placeIds) {
                validatedPlaces.add(ContractIds.requireValidId("placeId", pid));
            }
        }
        this.placeIds = Collections.unmodifiableList(validatedPlaces);
        this.cursor = cursor == null || cursor.trim().isEmpty() ? null : cursor.trim();
    }

    public String getThreadId() { return threadId; }
    public Visibility getVisibility() { return visibility; }
    public ModerationState getModerationState() { return moderationState; }
    public String getAuthorUserId() { return authorUserId; }
    public String getAuthorDisplayName() { return authorDisplayName; }
    public String getTitle() { return title; }
    public long getCreatedAtEpochMs() { return createdAtEpochMs; }
    public Long getUpdatedAtEpochMs() { return updatedAtEpochMs; }
    public List<String> getPlaceIds() { return placeIds; }
    public String getCursor() { return cursor; }

    public boolean isVisibleTo(AccountRef viewer) {
        if (moderationState == ModerationState.DELETED || moderationState == ModerationState.HIDDEN) {
            return false;
        }
        if (visibility == Visibility.PUBLIC) {
            return true;
        }
        if (viewer == null || viewer.isGuest()) {
            return false;
        }
        if (visibility == Visibility.AUTHENTICATED) {
            return true;
        }
        return viewer.canAccessAccount(authorUserId);
    }
}
