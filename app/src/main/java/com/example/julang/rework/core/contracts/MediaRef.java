package com.example.julang.rework.core.contracts;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Validated media upload/reference contract rejecting unsafe URIs and unallowlisted MIME types.
 */
public final class MediaRef {

    public static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;
    public static final Set<String> ALLOWED_MIME_TYPES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("image/jpeg", "image/png", "image/webp")));

    private final String mediaId;
    private final String contentType;
    private final long byteSize;
    private final String sha256;
    private final String safeUri;
    private final String ownerUserId;
    private final ThreadRef.Visibility visibility;
    private final String altDescription;
    private final ThreadRef.ModerationState moderationState;

    public MediaRef(
            String mediaId,
            String contentType,
            long byteSize,
            String sha256,
            String safeUri,
            String ownerUserId,
            ThreadRef.Visibility visibility,
            String altDescription,
            ThreadRef.ModerationState moderationState) {
        this.mediaId = ContractIds.requireValidId("mediaId", mediaId);
        String cleanType = ContractIds.requireNonBlank("contentType", contentType);
        if (!ALLOWED_MIME_TYPES.contains(cleanType)) {
            throw new IllegalArgumentException("Unsupported media contentType: " + cleanType);
        }
        this.contentType = cleanType;
        if (byteSize <= 0 || byteSize > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("byteSize must be in 1.." + MAX_IMAGE_BYTES);
        }
        this.byteSize = byteSize;
        this.sha256 = sha256 == null ? null : ContractIds.requireValidSha256("sha256", sha256);
        this.safeUri = ContractIds.requireSafeUri("safeUri", safeUri);
        this.ownerUserId = ContractIds.requireValidId("ownerUserId", ownerUserId);
        this.visibility = Objects.requireNonNull(visibility, "visibility");
        this.altDescription = altDescription == null || altDescription.trim().isEmpty()
                ? null : altDescription.trim();
        this.moderationState = Objects.requireNonNull(moderationState, "moderationState");
    }

    public String getMediaId() { return mediaId; }
    public String getContentType() { return contentType; }
    public long getByteSize() { return byteSize; }
    public String getSha256() { return sha256; }
    public String getSafeUri() { return safeUri; }
    public String getOwnerUserId() { return ownerUserId; }
    public ThreadRef.Visibility getVisibility() { return visibility; }
    public String getAltDescription() { return altDescription; }
    public ThreadRef.ModerationState getModerationState() { return moderationState; }
}
