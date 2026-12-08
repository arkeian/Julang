package com.example.julang.rework.core.fixtures;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AssetRef;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.MediaRef;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.ReviewRef;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.core.contracts.ThreadRef;
import com.example.julang.rework.core.contracts.WeatherSnapshot;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic synthetic fixtures labeled explicitly with DataProvenance.FIXTURE ([P008]).
 */
public final class SyntheticFixtures {

    public static final long FIXED_TIMESTAMP_MS = 1796700000000L;
    public static final String SAMPLE_SHA256 =
            "e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399";

    private SyntheticFixtures() {
    }

    public static PlaceRef prambananPlace() {
        return new PlaceRef(
                "prambanan",
                "julang_catalog",
                "prambanan",
                -7.7520,
                110.4915,
                "Candi Prambanan",
                "Candi",
                "Sleman, Daerah Istimewa Yogyakarta",
                DataProvenance.FIXTURE,
                FIXED_TIMESTAMP_MS,
                FIXED_TIMESTAMP_MS,
                "Asia/Jakarta");
    }

    public static PlaceRef placeWithMissingCoords() {
        return new PlaceRef(
                "unknown_heritage_site",
                "julang_fixture",
                "unknown_01",
                null,
                null,
                "Situs Uji Tanpa Koordinat",
                "Situs",
                null,
                DataProvenance.FIXTURE,
                null,
                null,
                null);
    }

    public static AccountRef guestAccount() {
        return AccountRef.guest();
    }

    public static AccountRef memberAccount(String userId) {
        return AccountRef.authenticated(userId, AccountRef.Role.MEMBER, "sess_" + userId, "Pengguna " + userId);
    }

    public static ThreadRef publicThreadForPlace(PlaceRef place, AccountRef author) {
        return new ThreadRef(
                "thread_prambanan_tips",
                ThreadRef.Visibility.PUBLIC,
                ThreadRef.ModerationState.ACTIVE,
                author.getUserId(),
                author.getDisplayName(),
                "Tips berkunjung pagi ke " + place.getDisplayName(),
                FIXED_TIMESTAMP_MS,
                FIXED_TIMESTAMP_MS,
                Collections.singletonList(place.getPlaceId()),
                "cursor_001");
    }

    public static ThreadRef privateThreadForAuthor(PlaceRef place, AccountRef author) {
        return new ThreadRef(
                "thread_private_note",
                ThreadRef.Visibility.PRIVATE,
                ThreadRef.ModerationState.ACTIVE,
                author.getUserId(),
                author.getDisplayName(),
                "Catatan pribadi ke " + place.getDisplayName(),
                FIXED_TIMESTAMP_MS,
                null,
                Collections.singletonList(place.getPlaceId()),
                null);
    }

    public static SourceRef publicForumSource(ThreadRef thread) {
        return new SourceRef(
                SourceRef.SourceType.THREAD,
                thread.getThreadId(),
                thread.getPlaceIds().isEmpty() ? null : thread.getPlaceIds().get(0),
                thread.getTitle(),
                thread.getCreatedAtEpochMs(),
                "julang://community/" + thread.getPlaceIds().get(0) + "/" + thread.getThreadId(),
                DataProvenance.FIXTURE,
                thread.getVisibility(),
                thread.getModerationState(),
                thread.getAuthorUserId());
    }

    public static SourceRef deletedSource(PlaceRef place, AccountRef author) {
        return new SourceRef(
                SourceRef.SourceType.THREAD,
                "thread_deleted_01",
                place.getPlaceId(),
                "Konten yang sudah dihapus",
                FIXED_TIMESTAMP_MS,
                "julang://community/" + place.getPlaceId() + "/thread_deleted_01",
                DataProvenance.FIXTURE,
                ThreadRef.Visibility.PUBLIC,
                ThreadRef.ModerationState.DELETED,
                author.getUserId());
    }

    public static ReviewRef sampleReview(PlaceRef place, AccountRef author) {
        return new ReviewRef(
                "rev_prambanan_01",
                place.getPlaceId(),
                author.getUserId(),
                5,
                "Area bersih dan informasi papan budaya jelas.",
                FIXED_TIMESTAMP_MS,
                FIXED_TIMESTAMP_MS,
                ThreadRef.ModerationState.ACTIVE);
    }

    public static MediaRef samplePhoto(AccountRef owner) {
        return new MediaRef(
                "media_prambanan_01",
                "image/jpeg",
                245760L,
                SAMPLE_SHA256,
                "https://example.invalid/media/prambanan_01.jpg",
                owner.getUserId(),
                ThreadRef.Visibility.PUBLIC,
                "Siluet Candi Siwa di kompleks Prambanan pada pagi hari",
                ThreadRef.ModerationState.ACTIVE);
    }

    public static RouteRef sampleRoute(PlaceRef destination) {
        List<RouteRef.LatLngPoint> points = Arrays.asList(
                new RouteRef.LatLngPoint(-7.7956, 110.3695),
                new RouteRef.LatLngPoint(destination.getLatitude(), destination.getLongitude()));
        return new RouteRef(
                "route_jogja_prambanan",
                RouteRef.Profile.MOTOR_CAR_APPROX,
                points,
                Collections.singletonList(new RouteRef.Maneuver(
                        "step_01", "Lanjut menuju Jalan Solo", "Jl. Laksda Adisucipto", 14200.0, points.get(0))),
                17200.0,
                1950.0,
                FIXED_TIMESTAMP_MS,
                "Estimasi menggunakan profil mobil tanpa tol (perkiraan motor).",
                false);
    }

    public static WeatherSnapshot forecastSnapshot(PlaceRef place) {
        return new WeatherSnapshot(
                "open_meteo_fixture",
                WeatherSnapshot.Kind.FORECAST,
                place.getDisplayName(),
                place.getLatitude(),
                place.getLongitude(),
                FIXED_TIMESTAMP_MS,
                "Asia/Jakarta",
                29.5,
                2,
                20,
                null,
                WeatherSnapshot.DEFAULT_MAX_FRESH_MS);
    }

    public static AssetRef sampleLandmarkPack(PlaceRef place) {
        return new AssetRef(
                "pack_prambanan_v1",
                place.getPlaceId(),
                AssetRef.SceneType.LINKED_VIEWPOINTS,
                "1.0.0-fixture",
                "assets/landmarks/fixtures/prambanan_manifest.json",
                1048576L,
                SAMPLE_SHA256,
                "CC-BY-SA-4.0-FIXTURE",
                Arrays.asList("panorama_360", "accessible_text_hotspots"),
                FIXED_TIMESTAMP_MS);
    }
}
