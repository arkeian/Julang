package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Community place review contract. Individual reviews are kept separate from aggregated stats.
 */
public final class ReviewRef {

    private final String reviewId;
    private final String placeId;
    private final String authorUserId;
    private final int rating;
    private final String comment;
    private final Long verifiedAtEpochMs;
    private final long createdAtEpochMs;
    private final ThreadRef.ModerationState moderationState;

    public ReviewRef(
            String reviewId,
            String placeId,
            String authorUserId,
            int rating,
            String comment,
            Long verifiedAtEpochMs,
            long createdAtEpochMs,
            ThreadRef.ModerationState moderationState) {
        this.reviewId = ContractIds.requireValidId("reviewId", reviewId);
        this.placeId = ContractIds.requireValidId("placeId", placeId);
        this.authorUserId = ContractIds.requireValidId("authorUserId", authorUserId);
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("rating must be between 1 and 5");
        }
        this.rating = rating;
        this.comment = comment == null || comment.trim().isEmpty() ? null : comment.trim();
        this.verifiedAtEpochMs = verifiedAtEpochMs;
        if (createdAtEpochMs < 0) {
            throw new IllegalArgumentException("createdAtEpochMs must be >= 0");
        }
        this.createdAtEpochMs = createdAtEpochMs;
        this.moderationState = Objects.requireNonNull(moderationState, "moderationState");
    }

    public String getReviewId() { return reviewId; }
    public String getPlaceId() { return placeId; }
    public String getAuthorUserId() { return authorUserId; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public Long getVerifiedAtEpochMs() { return verifiedAtEpochMs; }
    public long getCreatedAtEpochMs() { return createdAtEpochMs; }
    public ThreadRef.ModerationState getModerationState() { return moderationState; }

    /**
     * Explicit aggregate representation; zero reviews keeps averageRating null rather than fake 0/5.
     */
    public static final class ReviewAggregate {
        private final String placeId;
        private final Double averageRating;
        private final int reviewCount;
        private final Long calculatedAtEpochMs;

        public ReviewAggregate(String placeId, Double averageRating, int reviewCount, Long calculatedAtEpochMs) {
            this.placeId = ContractIds.requireValidId("placeId", placeId);
            if (reviewCount < 0) {
                throw new IllegalArgumentException("reviewCount must be >= 0");
            }
            if (reviewCount == 0 && averageRating != null) {
                throw new IllegalArgumentException("averageRating must be null when reviewCount is 0");
            }
            if (averageRating != null && (averageRating < 1.0 || averageRating > 5.0)) {
                throw new IllegalArgumentException("averageRating out of [1.0, 5.0]");
            }
            this.averageRating = averageRating;
            this.reviewCount = reviewCount;
            this.calculatedAtEpochMs = calculatedAtEpochMs;
        }

        public String getPlaceId() { return placeId; }
        public Double getAverageRating() { return averageRating; }
        public int getReviewCount() { return reviewCount; }
        public Long getCalculatedAtEpochMs() { return calculatedAtEpochMs; }
    }
}
