package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;
import com.example.julang.rework.settings.SettingsAdapterRegistry;
import com.example.julang.rework.settings.SettingsCatalog;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AccountSettingsAdapterTest {

    @Test
    public void reportsGuestAndAuthenticatedStatusInSettingsCatalog() {
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager mgr = new AuthSessionManager(
                new HttpAuthApiClient(BackendEndpointConfig.debugEmulatorDefault()),
                store,
                new GoogleSignInBridge(null, false),
                false);

        AccountSettingsAdapter adapter = new AccountSettingsAdapter(mgr);
        SettingsAdapterRegistry registry = new SettingsAdapterRegistry();
        registry.register(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION, adapter);

        assertTrue(adapter.isActionable());
        assertTrue(adapter.getStatusSummary().contains("Mode Tamu"));
        assertEquals("julang://settings/account", adapter.invoke().getData());

        List<SettingsCatalog.Item> itemsGuest = SettingsCatalog.build(null, registry, null);
        SettingsCatalog.Item acctItem = itemsGuest.get(0);
        assertEquals("account_session", acctItem.id);
        assertEquals(SettingsCatalog.ControlKind.ACTION, acctItem.controlKind);
        assertEquals("Terhubung", acctItem.statusBadge);

        AccountRef ref = AccountRef.authenticated("u_sari", AccountRef.Role.MEMBER, "sess_1", "Sari");
        AuthSession.UserProfile profile = new AuthSession.UserProfile(
                "u_sari", "sari", "sari@example.id", "Sari", "", null,
                Collections.emptyList(), "id", AuthSession.ProfileVisibility.PUBLIC, false);
        mgr.signInWithDebugFixture(ref, profile, new TokenPair("a", "r", Long.MAX_VALUE, "sess_1"));

        assertTrue(adapter.getStatusSummary().contains("Masuk sebagai Sari"));
        assertEquals(AppResult.State.SUCCESS, adapter.invoke().getState());
    }
}
