package com.example.julang.rework.shell;

import com.example.julang.rework.core.contracts.ContractIds;

import java.net.URI;
import java.util.Objects;

/**
 * Validated deep-link parser/builder for cross-feature Julang navigation ([A021]).
 */
public final class ReworkDeepLink {

    public static final String SCHEME = "julang";

    private final ReworkTab tab;
    private final String placeId;
    private final String targetId;

    private ReworkDeepLink(ReworkTab tab, String placeId, String targetId) {
        this.tab = Objects.requireNonNull(tab, "tab");
        this.placeId = placeId == null ? null : ContractIds.requireValidId("placeId", placeId);
        this.targetId = targetId == null ? null : ContractIds.requireValidId("targetId", targetId);
    }

    public static ReworkDeepLink toPlace(ReworkTab tab, String placeId) {
        return new ReworkDeepLink(tab, ContractIds.requireValidId("placeId", placeId), null);
    }

    public static ReworkDeepLink toTarget(ReworkTab tab, String placeId, String targetId) {
        return new ReworkDeepLink(
                tab,
                ContractIds.requireValidId("placeId", placeId),
                ContractIds.requireValidId("targetId", targetId));
    }

    public static ReworkDeepLink parse(String rawUri) {
        String clean = ContractIds.requireNonBlank("rawUri", rawUri);
        if (clean.contains("..") || clean.contains("\\")) {
            throw new IllegalArgumentException("Unsafe characters in deep link");
        }
        URI uri = URI.create(clean);
        if (!SCHEME.equals(uri.getScheme())) {
            throw new IllegalArgumentException("Unsupported deep link scheme: " + uri.getScheme());
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null || uri.getPort() != -1) {
            throw new IllegalArgumentException("Unexpected query, fragment, userInfo, or port in deep link");
        }
        ReworkTab tab = ReworkTab.fromRouteSegment(uri.getHost());
        if (tab == null) {
            throw new IllegalArgumentException("Unknown rework tab host: " + uri.getHost());
        }
        String path = uri.getPath();
        String placeId = null;
        String targetId = null;
        if (path != null && !path.isEmpty() && !"/".equals(path)) {
            String[] segments = path.substring(1).split("/", -1);
            if (segments.length > 2) {
                throw new IllegalArgumentException("Too many deep link path segments");
            }
            if (segments[0].isEmpty()) {
                throw new IllegalArgumentException("Empty placeId segment in deep link");
            }
            placeId = ContractIds.requireValidId("placeId", segments[0]);
            if (segments.length == 2) {
                if (segments[1].isEmpty()) {
                    throw new IllegalArgumentException("Empty targetId segment in deep link");
                }
                targetId = ContractIds.requireValidId("targetId", segments[1]);
            }
        }
        return new ReworkDeepLink(tab, placeId, targetId);
    }

    public String toUriString() {
        StringBuilder sb = new StringBuilder(SCHEME).append("://").append(tab.routeSegment);
        if (placeId != null) {
            sb.append('/').append(placeId);
            if (targetId != null) {
                sb.append('/').append(targetId);
            }
        }
        return sb.toString();
    }

    public ReworkTab getTab() { return tab; }
    public String getPlaceId() { return placeId; }
    public String getTargetId() { return targetId; }
}
