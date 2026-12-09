package com.example.julang;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.data.AppPrefs;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.DiscussionRepositoryFactory;
import com.example.julang.data.WeatherRepository;
import com.example.julang.rework.auth.AndroidSecureTokenStore;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.auth.GoogleSignInBridge;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;
import com.example.julang.rework.notifications.JulangNotificationManager;
import com.example.julang.rework.places.AndroidPlaceDirectory;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;

import org.maplibre.android.MapLibre;

/**
 * Application-scoped service container shared across SplashActivity, MainActivity, and feature modules.
 */
public class JulangApplication extends Application {

    private final CompanionAiSessionBridge companionBridge = new CompanionAiSessionBridge();

    private CultureRepository cultureRepository;
    private WeatherRepository weatherRepository;
    private DiscussionRepositoryFactory discussionFactory;

    private BackendEndpointConfig endpointConfig;
    private JulangPreferencesStore preferencesStore;
    private AuthSessionManager sessionManager;
    private CanonicalPlaceRepository placeRepository;
    private JulangNotificationManager notificationManager;

    @Override
    public void onCreate() {
        super.onCreate();
        MapLibre.getInstance(this);
        cultureRepository = new CultureRepository(this);
        weatherRepository = new WeatherRepository(this);
        discussionFactory = new DiscussionRepositoryFactory(this);

        preferencesStore = JulangPreferencesStore.create(
                this,
                "guest_local",
                hasConfiguredGeminiKey());
        AccessibilityEffectApplier.applyAppThemeMode(preferencesStore.snapshot());

        String baseUrl = BuildConfig.DEBUG ? "http://127.0.0.1:8080" : "https://api.julang.local";
        BackendEndpointConfig.Environment env = BuildConfig.DEBUG
                ? BackendEndpointConfig.Environment.DEBUG_LOCAL
                : BackendEndpointConfig.Environment.PRODUCTION;
        endpointConfig = BackendEndpointConfig.create(baseUrl, env, BuildConfig.DEBUG);

        sessionManager = new AuthSessionManager(
                new HttpAuthApiClient(endpointConfig),
                new AndroidSecureTokenStore(this, !BuildConfig.DEBUG),
                new GoogleSignInBridge(null, !BuildConfig.DEBUG),
                !BuildConfig.DEBUG);
        sessionManager.attachPreferencesStore(preferencesStore);

        notificationManager = new JulangNotificationManager(this);
        notificationManager.ensureChannels();
    }

    @Nullable
    public synchronized CanonicalPlaceRepository getOrLoadPlaceRepository() {
        if (placeRepository == null) {
            try {
                placeRepository = AndroidPlaceDirectory.load(this);
            } catch (java.io.IOException ignored) {
                return null;
            }
        }
        return placeRepository;
    }

    @Nullable
    public CanonicalPlaceRepository getPlaceRepositoryIfLoaded() {
        if (placeRepository == null) {
            try {
                return getOrLoadPlaceRepository();
            } catch (Exception ignored) {
                return null;
            }
        }
        return placeRepository;
    }

    public CultureRepository getCultureRepository() {
        return cultureRepository;
    }

    public WeatherRepository getWeatherRepository() {
        return weatherRepository;
    }

    public DiscussionRepositoryFactory getDiscussionFactory() {
        return discussionFactory;
    }

    public BackendEndpointConfig getEndpointConfig() {
        return endpointConfig;
    }

    public JulangPreferencesStore getPreferencesStore() {
        return preferencesStore;
    }

    public AuthSessionManager getSessionManager() {
        return sessionManager;
    }

    public JulangNotificationManager getNotificationManager() {
        return notificationManager;
    }

    public CompanionAiSessionBridge getCompanionBridge() {
        return companionBridge;
    }

    /**
     * A configured Gemini key is a development convenience: online AI is enabled by default
     * for guests so the assistant is not limited to local notes. Users can still opt out
     * through the remote-AI privacy toggle, and release builds embed no key.
     */
    private boolean hasConfiguredGeminiKey() {
        String key = BuildConfig.GEMINI_API_KEY;
        return (key != null && !key.trim().isEmpty()) || AppPrefs.hasGeminiKey(this);
    }
}
