package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.settings.SettingsAdapterRegistry;

import java.util.Objects;

/**
 * Connects Settings' ACCOUNT_SESSION slot to live AuthSessionManager state ([AX003], [U001]).
 */
public final class AccountSettingsAdapter implements SettingsAdapterRegistry.SettingsActionAdapter {

    private final AuthSessionManager sessionManager;

    public AccountSettingsAdapter(AuthSessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
    }

    @Override
    public String getStatusSummary() {
        AuthSession session = sessionManager.getCurrentSession();
        if (session == null || session.isGuest()) {
            return "Mode Tamu lokal • Masuk untuk sinkronisasi diskusi, ulasan & profil";
        }
        AccountRef ref = session.getAccountRef();
        String providerLabel = session.getProvider() == AuthSession.AuthProvider.GOOGLE
                ? "Google"
                : "Julang";
        return "Masuk sebagai " + ref.getDisplayName() + " (" + providerLabel + ")";
    }

    @Override
    public boolean isActionable() {
        return true;
    }

    @Override
    public AppResult<String> invoke() {
        return AppResult.success("julang://settings/account");
    }
}
