package com.example.julang.rework.community;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
/** Implement on the native shell; dependencies must share its W03 session. */
public interface CommunityHost {
    boolean communityReleaseBuild();
    CommunityRepository communityRepository();
    CommunityPlaceLookup communityPlaces();
    AuthSessionManager communitySessions();
    PreferencesContract.PreferencesSnapshot communityPreferences();
    void communitySignIn();
    void communityOpenPlace(PlaceRef place,String destination);
    // DETAIL, REVIEWS, ROUTE; shell reauthorizes.
}
