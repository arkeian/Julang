package com.example.julang.rework.discover;
import com.example.julang.rework.core.contracts.*;
import com.example.julang.rework.reviews.PlacesClient;
/** Coordinator implements on host Activity; unavailable actions are visibly labelled until wired. */
public interface DiscoveryHost {
    enum Action { MAP, ROUTE, WEATHER, DISCUSSION, AI, LANDMARK }
    PlacesClient placesClient();
    /** Override from W03 even when the review transport is unconfigured. Never return a display name. */
    default String savedPlacesAccountId() {
        PlacesClient client = placesClient();
        return client == null ? "guest_local" : client.accountId();
    }
    default Runnable subscribeSavedPlacesAccount(Runnable changed) {
        PlacesClient client = placesClient();
        return client == null ? () -> { } : client.subscribeAccount(changed);
    }
    boolean supports(Action action,PlaceRef place);
    void open(Action action,PlaceRef place);
    void mascot(MascotEvent event);
}
