package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.core.contracts.ThreadRef;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Exposes W05 CanonicalPlaceRepository entries as authorized PUBLIC SourceRefs
 * linked back to {@code julang://discover/<placeId>} ([AI002], [AI005], [PLC020]).
 */
public final class LocalCatalogSourceAdapter {

    private LocalCatalogSourceAdapter() {}

    public static List<SourceRef> buildCatalogSources(CanonicalPlaceRepository repository, long fallbackTimestampMs) {
        if (repository == null) {
            return Collections.emptyList();
        }
        List<SourceRef> out = new ArrayList<>();
        for (PlaceRef place : repository.listAll()) {
            CanonicalPlaceRepository.Detail detail = repository.detail(place.getPlaceId());
            StringBuilder snippet = new StringBuilder(place.getDisplayName());
            snippet.append(" · ").append(place.getCategory());
            if (place.getRegion() != null) {
                snippet.append(" (").append(place.getRegion()).append(')');
            }
            if (detail != null && detail.description != null && !detail.description.trim().isEmpty()) {
                snippet.append(": ").append(detail.description.trim());
            }
            long ts = place.getVerifiedAtEpochMs() != null
                    ? place.getVerifiedAtEpochMs()
                    : (place.getUpdatedAtEpochMs() != null ? place.getUpdatedAtEpochMs() : fallbackTimestampMs);
            String deepLink = ReworkDeepLink.toPlace(ReworkTab.DISCOVER, place.getPlaceId()).toUriString();
            out.add(new SourceRef(
                    SourceRef.SourceType.PLACE_CATALOG,
                    "place_" + place.getPlaceId(),
                    place.getPlaceId(),
                    snippet.toString(),
                    ts,
                    deepLink,
                    DataProvenance.VERIFIED_CATALOG,
                    ThreadRef.Visibility.PUBLIC,
                    ThreadRef.ModerationState.ACTIVE,
                    null
            ));
        }
        return Collections.unmodifiableList(out);
    }
}
