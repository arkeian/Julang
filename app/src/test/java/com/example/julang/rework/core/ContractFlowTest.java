package com.example.julang.rework.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.MediaRef;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.ReviewRef;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.core.contracts.ThreadRef;
import com.example.julang.rework.core.contracts.WeatherSnapshot;
import com.example.julang.rework.core.fixtures.SyntheticFixtures;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;

import org.junit.Test;

import java.util.Collections;

/**
 * Synthetic end-to-end contract tests: PlaceRef round-trip Map -> Forum -> AI,
 * boundary validation, account isolation, missing/stale states, and release safety guards.
 */
public class ContractFlowTest {

    @Test
    public void placeRefPassesFromMapToForumToAiWithValidDeepLinks() {
        PlaceRef place = SyntheticFixtures.prambananPlace();
        AccountRef author = SyntheticFixtures.memberAccount("user_sinta");
        AccountRef guest = SyntheticFixtures.guestAccount();

        // Map -> Forum link carries canonical placeId
        ReworkDeepLink mapToForum = ReworkDeepLink.toPlace(ReworkTab.COMMUNITY, place.getPlaceId());
        ReworkDeepLink parsedForum = ReworkDeepLink.parse(mapToForum.toUriString());
        assertEquals(ReworkTab.COMMUNITY, parsedForum.getTab());
        assertEquals(place.getPlaceId(), parsedForum.getPlaceId());

        // Forum thread references exact canonical PlaceRef ID
        ThreadRef thread = SyntheticFixtures.publicThreadForPlace(place, author);
        assertTrue(thread.getPlaceIds().contains(place.getPlaceId()));
        assertTrue(thread.isVisibleTo(guest));

        // Forum -> AI grounded source carries same placeId and authorizes guest for PUBLIC active thread
        SourceRef aiSource = SyntheticFixtures.publicForumSource(thread);
        assertEquals(place.getPlaceId(), aiSource.getPlaceId());
        assertTrue(aiSource.isRetrievableBy(guest));

        ReworkDeepLink aiCitation = ReworkDeepLink.parse(aiSource.getCanonicalLink());
        assertEquals(ReworkTab.COMMUNITY, aiCitation.getTab());
        assertEquals(place.getPlaceId(), aiCitation.getPlaceId());
        assertEquals(thread.getThreadId(), aiCitation.getTargetId());
    }

    @Test
    public void rejectsInvalidIdsAtTrustBoundaries() {
        String[] badIds = {"", "  ", "../etc/passwd", "Borobudur", "<script>", "a/b", "1invalid"};
        for (String bad : badIds) {
            assertFalse("Should reject " + bad, ContractIds.isValidId(bad));
            try {
                new PlaceRef(bad, "ns", "prov", null, null, "Name", "Cat", null,
                        DataProvenance.FIXTURE, null, null, null);
                fail("Expected IllegalArgumentException for " + bad);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void enforcesAccountIsolationAndPreRetrievalAuthorization() {
        PlaceRef place = SyntheticFixtures.prambananPlace();
        AccountRef owner = SyntheticFixtures.memberAccount("user_ayu");
        AccountRef otherMember = SyntheticFixtures.memberAccount("user_budi");
        AccountRef guest = SyntheticFixtures.guestAccount();

        assertTrue(guest.isGuest());
        assertFalse(guest.canWriteRemote());
        assertFalse(guest.canAccessAccount(owner.getUserId()));
        assertTrue(owner.canWriteRemote());
        assertFalse(otherMember.canAccessAccount(owner.getUserId()));
        assertTrue(owner.canAccessAccount(owner.getUserId()));

        ThreadRef privateThread = SyntheticFixtures.privateThreadForAuthor(place, owner);
        assertFalse(privateThread.isVisibleTo(guest));
        assertFalse(privateThread.isVisibleTo(otherMember));
        assertTrue(privateThread.isVisibleTo(owner));

        SourceRef privateSource = new SourceRef(
                SourceRef.SourceType.THREAD,
                privateThread.getThreadId(),
                place.getPlaceId(),
                "Catatan pribadi",
                SyntheticFixtures.FIXED_TIMESTAMP_MS,
                "julang://community/prambanan/thread_private_note",
                DataProvenance.FIXTURE,
                ThreadRef.Visibility.PRIVATE,
                ThreadRef.ModerationState.ACTIVE,
                owner.getUserId());

        assertFalse(privateSource.isRetrievableBy(guest));
        assertFalse(privateSource.isRetrievableBy(otherMember));
        assertTrue(privateSource.isRetrievableBy(owner));

        SourceRef deletedSource = SyntheticFixtures.deletedSource(place, owner);
        assertFalse(deletedSource.isRetrievableBy(owner));
        assertFalse(deletedSource.isRetrievableBy(guest));
    }

    @Test
    public void explicitMissingStaleAndReleaseFixtureGuardsWork() {
        PlaceRef missingCoords = SyntheticFixtures.placeWithMissingCoords();
        assertFalse(missingCoords.hasCoordinates());
        assertNull(missingCoords.getUpdatedAtEpochMs());
        assertNull(missingCoords.getIanaTimezone());

        ReviewRef.ReviewAggregate emptyAgg = new ReviewRef.ReviewAggregate("prambanan", null, 0, null);
        assertEquals(0, emptyAgg.getReviewCount());
        assertNull(emptyAgg.getAverageRating());

        WeatherSnapshot snapshot = SyntheticFixtures.forecastSnapshot(SyntheticFixtures.prambananPlace());
        assertFalse(snapshot.isStaleAt(SyntheticFixtures.FIXED_TIMESTAMP_MS + 60_000L));
        assertTrue(snapshot.isStaleAt(
                SyntheticFixtures.FIXED_TIMESTAMP_MS + WeatherSnapshot.DEFAULT_MAX_FRESH_MS + 1L));

        DataProvenance.ReleaseSafetyGuard.assertAllowed(DataProvenance.VERIFIED_CATALOG, true);
        DataProvenance.ReleaseSafetyGuard.assertAllowed(DataProvenance.FIXTURE, false);
        try {
            DataProvenance.ReleaseSafetyGuard.assertAllowed(DataProvenance.FIXTURE, true);
            fail("Fixture data must fail in release mode");
        } catch (SecurityException expected) {
            // expected
        }
    }

    @Test
    public void mediaMascotPreferencesAndContrastContractsEnforceInvariants() {
        try {
            new MediaRef("m_01", "image/svg+xml", 100L, null, "https://example.invalid/a.svg",
                    "user_a", ThreadRef.Visibility.PUBLIC, null, ThreadRef.ModerationState.ACTIVE);
            fail("Unallowlisted MIME type must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        try {
            new MediaRef("m_02", "image/jpeg", 100L, null, "data:image/jpeg;base64,abc",
                    "user_a", ThreadRef.Visibility.PUBLIC, null, ThreadRef.ModerationState.ACTIVE);
            fail("data: URI must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        try {
            new MascotEvent(MascotEvent.Type.ERROR, 90, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER,
                    false, "Bearer secret_token");
            fail("Secret in MascotEvent must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        AppResult<String> err = AppResult.error("Koneksi terputus, coba lagi.", "HTTP 503", true);
        assertEquals(AppResult.State.ERROR, err.getState());
        assertTrue(err.isRetryable());
        assertFalse(err.hasData());
        assertNotNull(err.getDebugDetail());

        PreferencesContract.PreferencesSnapshot defaults = PreferencesContract.PreferencesSnapshot.defaults();
        assertEquals(100, defaults.textScalePercent);
        assertEquals(PreferencesContract.OverrideState.SYSTEM_DEFAULT, defaults.themeOverrideState);
        assertFalse(defaults.remoteAiConsent);

        // Verify #009353 vs white is < 4.5 (confirming ADR-003), while #007A45 vs white >= 4.5
        double anchorVsWhite = DesignTokenContract.ContrastMath.contrastRatio(
                0xFFFFFFFF, DesignTokenContract.BRAND_ANCHOR_HEX);
        double actionVsWhite = DesignTokenContract.ContrastMath.contrastRatio(0xFFFFFFFF, 0xFF007A45);
        assertTrue(anchorVsWhite < DesignTokenContract.WCAG_AA_NORMAL_TEXT);
        assertTrue(actionVsWhite >= DesignTokenContract.WCAG_AA_NORMAL_TEXT);

        try {
            new WeatherSnapshot("open_meteo", WeatherSnapshot.Kind.FORECAST, "Area",
                    91.0, 110.0, 1000L, "Asia/Jakarta", 28.0, 0, 0, null, 1000L);
            fail("Out-of-range WeatherSnapshot latitude must fail");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        // Smoke-check valid synthetic media and route fixtures construct cleanly
        assertNotNull(SyntheticFixtures.samplePhoto(SyntheticFixtures.memberAccount("user_a")));
        assertNotNull(SyntheticFixtures.sampleRoute(SyntheticFixtures.prambananPlace()));
        assertNotNull(SyntheticFixtures.sampleLandmarkPack(SyntheticFixtures.prambananPlace()));
        assertEquals(Collections.singletonList("prambanan"),
                SyntheticFixtures.publicThreadForPlace(
                        SyntheticFixtures.prambananPlace(),
                        SyntheticFixtures.memberAccount("user_a")).getPlaceIds());
    }
}
