package com.example.julang.rework.core.contracts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Navigation route contract distinguishing supported routing profiles and approximations.
 */
public final class RouteRef {

    public enum Profile {
        CAR,
        /** OSRM FOSSGIS car profile with exclude=toll approximation, never mislabeled as native moto. */
        MOTOR_CAR_APPROX,
        FOOT
    }

    public static final class LatLngPoint {
        public final double latitude;
        public final double longitude;

        public LatLngPoint(double latitude, double longitude) {
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
                throw new IllegalArgumentException("Invalid LatLngPoint coordinates");
            }
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public static final class Maneuver {
        public final String instructionId;
        public final String instructionText;
        public final String roadName;
        public final double distanceMeters;
        public final LatLngPoint location;

        public Maneuver(String instructionId, String instructionText, String roadName,
                        double distanceMeters, LatLngPoint location) {
            this.instructionId = ContractIds.requireNonBlank("instructionId", instructionId);
            this.instructionText = ContractIds.requireNonBlank("instructionText", instructionText);
            this.roadName = roadName == null ? "" : roadName.trim();
            if (!Double.isFinite(distanceMeters) || distanceMeters < 0) {
                throw new IllegalArgumentException("distanceMeters must be >= 0");
            }
            this.distanceMeters = distanceMeters;
            this.location = Objects.requireNonNull(location, "location");
        }
    }

    private final String routeId;
    private final Profile profile;
    private final List<LatLngPoint> geometry;
    private final List<Maneuver> maneuvers;
    private final double distanceMeters;
    private final double etaSeconds;
    private final long sourceTimestampEpochMs;
    private final String uncertaintyNote;
    private final boolean fallback;

    public RouteRef(
            String routeId,
            Profile profile,
            List<LatLngPoint> geometry,
            List<Maneuver> maneuvers,
            double distanceMeters,
            double etaSeconds,
            long sourceTimestampEpochMs,
            String uncertaintyNote,
            boolean fallback) {
        this.routeId = ContractIds.requireValidId("routeId", routeId);
        this.profile = Objects.requireNonNull(profile, "profile");
        if (geometry == null || geometry.size() < 2) {
            throw new IllegalArgumentException("Route geometry requires at least 2 points");
        }
        if (geometry.contains(null) || (maneuvers != null && maneuvers.contains(null))) {
            throw new IllegalArgumentException("Route points and maneuvers must not be null");
        }
        this.geometry = Collections.unmodifiableList(new ArrayList<>(geometry));
        this.maneuvers = maneuvers == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(maneuvers));
        if (!Double.isFinite(distanceMeters) || !Double.isFinite(etaSeconds)
                || distanceMeters < 0 || etaSeconds < 0) {
            throw new IllegalArgumentException("distanceMeters and etaSeconds must be >= 0");
        }
        this.distanceMeters = distanceMeters;
        this.etaSeconds = etaSeconds;
        this.sourceTimestampEpochMs = sourceTimestampEpochMs;
        this.uncertaintyNote = ContractIds.requireNonBlank("uncertaintyNote", uncertaintyNote);
        this.fallback = fallback;
    }

    public String getRouteId() { return routeId; }
    public Profile getProfile() { return profile; }
    public List<LatLngPoint> getGeometry() { return geometry; }
    public List<Maneuver> getManeuvers() { return maneuvers; }
    public double getDistanceMeters() { return distanceMeters; }
    public double getEtaSeconds() { return etaSeconds; }
    public long getSourceTimestampEpochMs() { return sourceTimestampEpochMs; }
    public String getUncertaintyNote() { return uncertaintyNote; }
    public boolean isFallback() { return fallback; }
}
