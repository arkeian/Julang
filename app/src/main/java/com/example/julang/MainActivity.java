package com.example.julang;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

import com.example.julang.data.AppPrefs;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.sensor.SensorHub;
import com.example.julang.rework.ai.AiModels;
import com.example.julang.rework.ai.AiSettingsAdapter;
import com.example.julang.rework.ai.LocalCapabilityEvaluator;
import com.example.julang.rework.ai.ReworkAiFragment;
import com.example.julang.rework.auth.AccountProfileFragment;
import com.example.julang.rework.auth.AccountSettingsAdapter;
import com.example.julang.rework.auth.AccountSignInFragment;
import com.example.julang.rework.auth.AndroidSecureTokenStore;
import com.example.julang.rework.auth.AuthSession;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.auth.GoogleSignInBridge;
import com.example.julang.rework.auth.LanguagePickerFragment;
import com.example.julang.rework.auth.OnboardingWelcomeFragment;
import com.example.julang.rework.community.BundledCommunitySeedStore;
import com.example.julang.rework.community.CommunityHost;
import com.example.julang.rework.community.CommunityLocalStore;
import com.example.julang.rework.community.CommunityPlaceLookup;
import com.example.julang.rework.community.CommunityRepository;
import com.example.julang.rework.community.CommunitySessionBinding;
import com.example.julang.rework.community.HttpCommunityApi;
import com.example.julang.rework.community.ReworkCommunityFragment;
import com.example.julang.rework.community.SeededFallbackCommunityApi;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.design.JulangBottomNavShellView;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangToastOverlay;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.discover.DiscoveryHost;
import com.example.julang.rework.discover.ReworkDiscoveryFragment;
import com.example.julang.rework.discover.ReworkRecognitionFragment;
import com.example.julang.rework.downloads.AssetPacksFragment;
import com.example.julang.rework.map.ReworkMapFragment;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;
import com.example.julang.rework.notifications.JulangNotificationManager;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.reviews.HttpPlacesClient;
import com.example.julang.rework.reviews.PlacesClient;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.settings.SettingsAdapterRegistry;
import com.example.julang.rework.settings.SettingsFragment;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;
import com.example.julang.rework.weather.ReworkWeatherFragment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shell navigasi utama Julang terintegrasi (W00–W08):
 * Peta, Jelajah, Julang AI, Diskusi Komunitas, Pengaturan, serta rute sekunder (3D, Cuaca, Kamera, Akun).
 */
public class MainActivity extends AppCompatActivity implements
        PreferencesContract.PreferenceObserver,
        AuthSessionManager.Host,
        DiscoveryHost,
        CommunityHost,
        ReworkAiFragment.AiHost,
        SettingsFragment.SettingsHost,
        AssetPacksFragment.Host,
        LanguagePickerFragment.HostListener,
        OnboardingWelcomeFragment.HostListener,
        AccountSignInFragment.HostListener,
        AccountProfileFragment.HostListener {

    private static final String STATE_TAB = "rw_selected_tab";
    private static final String SHELL_PREFS = "rw_shell_prefs";
    private static final String KEY_LANGUAGE_CHOSEN = "language_chosen";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private BackendEndpointConfig endpointConfig;
    private JulangPreferencesStore preferencesStore;
    private AuthSessionManager sessionManager;
    private CanonicalPlaceRepository placeRepository;
    private HttpPlacesClient placesClient;
    private CommunityLocalStore communityLocalStore;
    private CommunitySessionBinding communitySessionBinding;
    private CommunityRepository communityRepository;
    private CommunityPlaceLookup communityPlaceLookup;
    private CompanionAiSessionBridge companionBridge;
    private JulangNotificationManager notificationManager;

    private JulangBottomNavShellView bottomNav;
    private JulangToastOverlay toastOverlay;
    private View fragmentContainerView;
    private Insets latestBars = Insets.NONE;
    private Insets latestIme = Insets.NONE;
    private ReworkTab activeTab = ReworkTab.MAP;
    private boolean keyboardVisible;
    private boolean forceFullOverlay = false;
    private PreferencesContract.ThemeMode lastThemeMode;
    private DesignTokenContract.ThemeVariant lastThemeVariant;

    private SensorHub legacySensorHub;
    private String legacySelectedPlaceId = "";
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        legacySensorHub = new SensorHub(this);
        legacySelectedPlaceId = AppPrefs.getLastPlaceId(this);
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                    boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (legacySensorHub != null) {
                        legacySensorHub.setLocationPermission(fine || coarse);
                    }
                });
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted && notificationManager != null) {
                        notificationManager.sendTestNotification();
                        JulangFeedback.showShort(this, getString(R.string.rw_notif_test_sent));
                    } else if (!granted) {
                        JulangFeedback.showShort(this, getString(R.string.rw_notif_permission_required_msg));
                    }
                });

        initServices();
        bindShellViews();

        if (savedInstanceState != null) {
            String tabName = savedInstanceState.getString(STATE_TAB, ReworkTab.MAP.routeSegment);
            ReworkTab restored = ReworkTab.fromRouteSegment(tabName);
            activeTab = restored != null ? restored : ReworkTab.MAP;
            if (bottomNav != null) {
                bottomNav.setOnTabSelectedListener(null);
                bottomNav.selectTab(activeTab);
                bottomNav.setOnTabSelectedListener(tab -> selectPrimaryTab(tab, null));
            }
            restoreVisiblePrimaryTab();
            updateChromeForBackStack();
        } else {
            SharedPreferences sp = getSharedPreferences(SHELL_PREFS, MODE_PRIVATE);
            if (!sp.getBoolean(KEY_LANGUAGE_CHOSEN, false)) {
                pushFullScreen(new LanguagePickerFragment(), "rw_language_picker");
            } else if (!sp.getBoolean(KEY_ONBOARDING_DONE, false)) {
                pushFullScreen(new OnboardingWelcomeFragment(), "rw_onboarding");
            } else {
                selectPrimaryTab(ReworkTab.MAP, null);
            }
        }

        getSupportFragmentManager().addOnBackStackChangedListener(this::updateChromeForBackStack);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                FragmentManager fm = getSupportFragmentManager();
                if (fm.getBackStackEntryCount() > 0) {
                    fm.popBackStack();
                    return;
                }
                if (activeTab != ReworkTab.MAP) {
                    bottomNav.selectTab(ReworkTab.MAP);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void initServices() {
        JulangApplication app = (JulangApplication) getApplication();
        preferencesStore = app.getPreferencesStore();
        PreferencesContract.PreferencesSnapshot initialPrefs = preferencesStore.snapshot();
        lastThemeMode = initialPrefs.themeMode;
        lastThemeVariant = JulangThemeResolver.resolve(this, initialPrefs).variant;
        AccessibilityEffectApplier.applyAppThemeMode(initialPrefs);
        endpointConfig = app.getEndpointConfig();
        sessionManager = app.getSessionManager();
        placeRepository = app.getPlaceRepositoryIfLoaded();
        companionBridge = app.getCompanionBridge();
        notificationManager = app.getNotificationManager();

        placesClient = new HttpPlacesClient(sessionManager, endpointConfig, getResources());
        communityLocalStore = new CommunityLocalStore(this);
        BundledCommunitySeedStore bundledSeedStore = BundledCommunitySeedStore.fromAssets(getAssets());
        communitySessionBinding = new CommunitySessionBinding(
                sessionManager,
                communityLocalStore,
                worker,
                () -> {});
        communityRepository = new CommunityRepository(
                communitySessionBinding,
                new SeededFallbackCommunityApi(
                        new HttpCommunityApi(endpointConfig, sessionManager),
                        bundledSeedStore),
                communityLocalStore);
        communityPlaceLookup = new CommunityPlaceLookup() {
            @Override
            public AppResult<PlaceRef> findById(String id) {
                if (placeRepository == null) {
                    return AppResult.empty("Direktori tempat belum dimuat");
                }
                PlaceRef ref = placeRepository.findById(id);
                return ref == null ? AppResult.empty("Tempat tidak ditemukan") : AppResult.success(ref);
            }

            @Override
            public AppResult<List<PlaceRef>> search(String query, int limit) {
                if (placeRepository == null) {
                    return AppResult.success(Collections.emptyList());
                }
                List<PlaceRef> found = placeRepository.search(query, null);
                int bound = Math.min(Math.max(1, limit), found.size());
                return AppResult.success(new ArrayList<>(found.subList(0, bound)));
            }
        };
    }

    private void bindShellViews() {
        View root = findViewById(R.id.root);
        fragmentContainerView = findViewById(R.id.fragment_container);
        bottomNav = findViewById(R.id.rw_main_bottom_nav);
        toastOverlay = findViewById(R.id.rw_main_toast_overlay);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            latestBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            latestIme = insets.getInsets(WindowInsetsCompat.Type.ime());
            keyboardVisible = latestIme.bottom > latestBars.bottom;
            updateMapObstructions(hasWindowFocus());
            v.setPadding(latestBars.left, latestBars.top, latestBars.right, 0);
            if (bottomNav != null) {
                bottomNav.setSystemBottomInset(latestBars.bottom);
            }
            if (toastOverlay != null) {
                toastOverlay.setTopSystemInset(0);
            }
            updateChromeForBackStack();
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(root);

        bottomNav.setOnTabSelectedListener(tab -> selectPrimaryTab(tab, null));
        bottomNav.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop) applyChromeLayout(forceFullOverlay);
        });

        preferencesStore.addObserver(this);
        applyShellTheme(preferencesStore.snapshot());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        updateMapObstructions(hasFocus);
    }

    private void updateMapObstructions(boolean windowFocused) {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof ReworkMapFragment) {
                ((ReworkMapFragment) fragment).onShellObstructionChanged(keyboardVisible, windowFocused);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_TAB, activeTab.routeSegment);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (legacySensorHub != null) {
            legacySensorHub.start();
            legacySensorHub.refreshLocationState();
        }
    }

    @Override
    protected void onPause() {
        if (legacySensorHub != null) {
            legacySensorHub.stop();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (legacySensorHub != null) {
            legacySensorHub.stop();
        }
        if (preferencesStore != null) {
            preferencesStore.removeObserver(this);
        }
        if (communitySessionBinding != null) {
            communitySessionBinding.close();
        }
        if (communityLocalStore != null) {
            communityLocalStore.close();
        }
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isDestroyed()) {
                return;
            }
            DesignTokenContract.ThemeVariant variant =
                    JulangThemeResolver.resolve(this, snapshot).variant;
            boolean themeChanged = snapshot.themeMode != lastThemeMode
                    || variant != lastThemeVariant;
            lastThemeMode = snapshot.themeMode;
            lastThemeVariant = variant;
            AccessibilityEffectApplier.applyAppThemeMode(snapshot);
            applyShellTheme(snapshot);
            if (themeChanged) {
                refreshThemeAwareFragments(snapshot);
                dropHiddenPrimaryFragmentsForTheme();
            }
        });
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (preferencesStore == null || bottomNav == null || isDestroyed()) {
            return;
        }
        PreferencesContract.PreferencesSnapshot snapshot = preferencesStore.snapshot();
        DesignTokenContract.ThemeVariant variant =
                JulangThemeResolver.resolve(this, snapshot).variant;
        boolean themeChanged = variant != lastThemeVariant;
        lastThemeVariant = variant;
        lastThemeMode = snapshot.themeMode;
        applyShellTheme(snapshot);
        if (themeChanged) {
            refreshThemeAwareFragments(snapshot);
            mainHandler.post(() -> {
                if (isDestroyed()) {
                    return;
                }
                Fragment active = getSupportFragmentManager()
                        .findFragmentByTag(primaryTag(activeTab));
                if (active != null
                        && !active.isHidden()
                        && !(active instanceof PreferencesContract.PreferenceObserver)) {
                    recreateActivePrimaryTab();
                }
                dropHiddenPrimaryFragmentsForTheme();
            });
        }
    }

    private void refreshThemeAwareFragments(PreferencesContract.PreferencesSnapshot snapshot) {
        for (Fragment fragment : new ArrayList<>(getSupportFragmentManager().getFragments())) {
            if (fragment instanceof PreferencesContract.PreferenceObserver) {
                ((PreferencesContract.PreferenceObserver) fragment)
                        .onPreferencesChanged(snapshot);
            }
        }
    }

    private void recreateActivePrimaryTab() {
        FragmentManager fm = getSupportFragmentManager();
        Fragment existing = fm.findFragmentByTag(primaryTag(activeTab));
        if (existing == null) {
            return;
        }
        FragmentTransaction tx = fm.beginTransaction();
        tx.remove(existing);
        Fragment created = instantiatePrimaryTab(activeTab);
        tx.add(R.id.fragment_container, created, primaryTag(activeTab));
        tx.setMaxLifecycle(created, Lifecycle.State.RESUMED);
        tx.commitNowAllowingStateLoss();
    }

    private void dropHiddenPrimaryFragmentsForTheme() {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        boolean changed = false;
        for (ReworkTab tab : ReworkTab.values()) {
            if (tab == activeTab) {
                continue;
            }
            Fragment fragment = fm.findFragmentByTag(primaryTag(tab));
            if (fragment != null) {
                tx.remove(fragment);
                changed = true;
            }
        }
        if (changed) {
            tx.commitNowAllowingStateLoss();
        }
    }

    private void applyShellTheme(PreferencesContract.PreferencesSnapshot snap) {
        JulangTokens tokens = JulangThemeResolver.resolve(this, snap);
        boolean dark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!dark);
        controller.setAppearanceLightNavigationBars(!dark);
        getWindow().setStatusBarColor(tokens.canvas);
        getWindow().setNavigationBarColor(tokens.surface);

        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(
                snap, com.example.julang.rework.settings.SystemAccessibilitySnapshot.capture(this));
        findViewById(R.id.root).setBackgroundColor(tokens.canvas);
        bottomNav.applyTokens(tokens, profile.fontScaleMultiplier, profile.soundAllowed, profile.reducedMotionEffective);
    }

    private static String primaryTag(ReworkTab tab) {
        return "rw_primary_" + tab.routeSegment;
    }

    private Fragment instantiatePrimaryTab(ReworkTab tab) {
        switch (tab) {
            case DISCOVER:
                return new ReworkDiscoveryFragment();
            case AI:
                return ReworkAiFragment.newInstance(null);
            case COMMUNITY:
                return new ReworkCommunityFragment();
            case SETTINGS:
                return new SettingsFragment();
            case MAP:
            default:
                return ReworkMapFragment.newInstance(null, false);
        }
    }

    private void restoreVisiblePrimaryTab() {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            return;
        }
        Fragment top = findTopNonPrimaryOverlay();
        if (top != null) {
            return;
        }
        FragmentTransaction tx = fm.beginTransaction();
        boolean changed = false;
        for (ReworkTab t : ReworkTab.values()) {
            Fragment existing = fm.findFragmentByTag(primaryTag(t));
            if (existing == null) {
                continue;
            }
            if (t == activeTab) {
                tx.show(existing);
                tx.setMaxLifecycle(existing, Lifecycle.State.RESUMED);
                changed = true;
            } else if (!existing.isHidden()) {
                tx.hide(existing);
                tx.setMaxLifecycle(existing, Lifecycle.State.STARTED);
                changed = true;
            }
        }
        if (changed) {
            tx.commit();
        }
    }

    private void selectPrimaryTab(ReworkTab tab, @Nullable Fragment explicitOverride) {
        activeTab = tab;
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }

        if (bottomNav.getSelectedTab() != tab) {
            // Visual sync without re-entering listener recursion
            bottomNav.setOnTabSelectedListener(null);
            bottomNav.selectTab(tab);
            bottomNav.setOnTabSelectedListener(t -> selectPrimaryTab(t, null));
        }

        FragmentTransaction tx = fm.beginTransaction();
        for (Fragment f : new ArrayList<>(fm.getFragments())) {
            if (f != null && f.getTag() != null && !f.getTag().startsWith("rw_primary_")) {
                tx.remove(f);
            }
        }
        for (ReworkTab t : ReworkTab.values()) {
            String tag = primaryTag(t);
            Fragment existing = fm.findFragmentByTag(tag);
            if (t == tab) {
                if (explicitOverride != null) {
                    if (existing != null) {
                        tx.remove(existing);
                    }
                    tx.add(R.id.fragment_container, explicitOverride, tag);
                    tx.setMaxLifecycle(explicitOverride, Lifecycle.State.RESUMED);
                } else if (existing != null) {
                    tx.show(existing);
                    tx.setMaxLifecycle(existing, Lifecycle.State.RESUMED);
                } else {
                    Fragment created = instantiatePrimaryTab(t);
                    tx.add(R.id.fragment_container, created, tag);
                    tx.setMaxLifecycle(created, Lifecycle.State.RESUMED);
                }
            } else if (existing != null && !existing.isHidden()) {
                tx.hide(existing);
                tx.setMaxLifecycle(existing, Lifecycle.State.STARTED);
            }
        }
        tx.commit();
        forceFullOverlay = false;
        applyChromeLayout(false);
    }

    private void pushDetailScreen(Fragment fragment, String tag) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        for (Fragment f : new ArrayList<>(fm.getFragments())) {
            if (f != null && f.isAdded() && !f.isHidden()) {
                tx.hide(f);
                tx.setMaxLifecycle(f, Lifecycle.State.STARTED);
            }
        }
        tx.add(R.id.fragment_container, fragment, tag);
        tx.setMaxLifecycle(fragment, Lifecycle.State.RESUMED);
        tx.addToBackStack(tag);
        tx.commit();
        boolean overlay = isFullOverlayFragment(fragment);
        forceFullOverlay = overlay;
        applyChromeLayout(overlay);
    }

    private void pushFullScreen(Fragment fragment, String tag) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        for (Fragment f : new ArrayList<>(fm.getFragments())) {
            if (f != null && f.isAdded() && !f.isHidden()) {
                tx.hide(f);
                tx.setMaxLifecycle(f, Lifecycle.State.STARTED);
            }
        }
        tx.add(R.id.fragment_container, fragment, tag);
        tx.setMaxLifecycle(fragment, Lifecycle.State.RESUMED);
        tx.commit();
        forceFullOverlay = true;
        applyChromeLayout(true);
    }

    private static boolean isFullOverlayFragment(@Nullable Fragment fragment) {
        return fragment instanceof LanguagePickerFragment
                || fragment instanceof OnboardingWelcomeFragment
                || fragment instanceof AccountSignInFragment
                || fragment instanceof AccountProfileFragment;
    }

    @Override
    public void onLanguageChosen(@NonNull String languageTag) {
        getSharedPreferences(SHELL_PREFS, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LANGUAGE_CHOSEN, true)
                .putString("app_language_tag", languageTag)
                .apply();
        SharedPreferences sp = getSharedPreferences(SHELL_PREFS, MODE_PRIVATE);
        if (!sp.getBoolean(KEY_ONBOARDING_DONE, false)) {
            pushFullScreen(new OnboardingWelcomeFragment(), "rw_onboarding");
        } else {
            selectPrimaryTab(activeTab, null);
        }
    }

    @Nullable
    private Fragment findTopNonPrimaryOverlay() {
        List<Fragment> frags = getSupportFragmentManager().getFragments();
        for (int i = frags.size() - 1; i >= 0; i--) {
            Fragment f = frags.get(i);
            if (f != null && f.isAdded() && !f.isHidden()
                    && (f.getTag() == null || !f.getTag().startsWith("rw_primary_"))) {
                return f;
            }
        }
        return null;
    }

    private void updateChromeForBackStack() {
        Fragment topOverlay = findTopNonPrimaryOverlay();
        boolean overlay = isFullOverlayFragment(topOverlay);
        forceFullOverlay = overlay;
        if (topOverlay == null && getSupportFragmentManager().getBackStackEntryCount() == 0) {
            restoreVisiblePrimaryTab();
        }
        applyChromeLayout(overlay);
    }

    private void applyChromeLayout(boolean isFullOverlay) {
        boolean showBottomNav = !isFullOverlay && !keyboardVisible;
        bottomNav.setVisibility(showBottomNav ? View.VISIBLE : View.GONE);
        if (fragmentContainerView != null) {
            int bottomPad;
            if (showBottomNav) {
                bottomPad = bottomNav.getDeckHeightPx() + latestBars.bottom;
            } else {
                bottomPad = Math.max(latestBars.bottom, latestIme.bottom);
            }
            fragmentContainerView.setPadding(0, 0, 0, bottomPad);
        }
    }

    private void markOnboardingDone() {
        getSharedPreferences(SHELL_PREFS, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ONBOARDING_DONE, true)
                .apply();
    }

    // --- AuthSessionManager.Host ---
    @Override
    public AuthSessionManager authSessionManager() {
        return sessionManager;
    }

    @Override
    public JulangPreferencesStore preferencesStore() {
        return preferencesStore;
    }

    // --- Onboarding / Auth HostListeners ---
    @Override
    public void onOnboardingChooseSignIn() {
        markOnboardingDone();
        pushDetailScreen(new AccountSignInFragment(), "rw_signin");
    }

    @Override
    public void onOnboardingContinueAsGuest() {
        markOnboardingDone();
        selectPrimaryTab(ReworkTab.MAP, null);
    }

    @Override
    public void onAuthSucceeded(AuthSession session) {
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        selectPrimaryTab(activeTab, null);
    }

    @Override
    public void onContinueAsGuest() {
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        selectPrimaryTab(activeTab, null);
    }

    @Override
    public void onRequestSignInScreen() {
        pushDetailScreen(new AccountSignInFragment(), "rw_signin");
    }

    // --- DiscoveryHost ---
    @Override
    public PlacesClient placesClient() {
        return placesClient;
    }

    @Override
    public boolean supports(Action action, PlaceRef place) {
        if (action == Action.LANDMARK) {
            return place != null && com.example.julang.rework.map.Nusantara3dLandmarksLayer.has3dModel(place.getPlaceId());
        }
        return true;
    }

    @Override
    public void open(Action action, PlaceRef place) {
        if (action == null) return;
        switch (action) {
            case MAP:
            case ROUTE:
                if (place != null) {
                    String uri = action == Action.ROUTE
                            ? ("julang://map/place/" + place.getPlaceId() + "?route=1")
                            : ReworkDeepLink.toPlace(ReworkTab.MAP, place.getPlaceId()).toUriString();
                    selectPrimaryTab(ReworkTab.MAP, ReworkMapFragment.newInstance(uri, false));
                } else {
                    selectPrimaryTab(ReworkTab.MAP, null);
                }
                break;
            case WEATHER:
                pushDetailScreen(ReworkWeatherFragment.forPlace(place), "rw_weather");
                break;
            case DISCUSSION:
                if (place != null) {
                    selectPrimaryTab(ReworkTab.COMMUNITY, ReworkCommunityFragment.createForPlace(place.getPlaceId()));
                } else {
                    selectPrimaryTab(ReworkTab.COMMUNITY, null);
                }
                break;
            case AI:
                if (place != null) {
                    companionBridge.setActivePlaceContext(place);
                    selectPrimaryTab(ReworkTab.AI, ReworkAiFragment.newInstance("Ceritakan tentang " + place.getDisplayName()));
                } else {
                    selectPrimaryTab(ReworkTab.AI, null);
                }
                break;
            case LANDMARK:
                String id = place != null ? place.getPlaceId() : "borobudur";
                if ("borobudur".equals(id)) {
                    pushDetailScreen(com.example.julang.rework.landmarks.LandmarkViewerFragment.create(id), "rw_landmark");
                } else {
                    selectPrimaryTab(ReworkTab.MAP, ReworkMapFragment.newInstanceFor3d(id));
                }
                break;
        }
    }

    @Override
    public void mascot(MascotEvent event) {
        // Companion overlay removed from persistent navigation; mascot appears contextually in splash, onboarding, and AI.
    }

    // --- CommunityHost ---
    @Override
    public boolean communityReleaseBuild() {
        return !BuildConfig.DEBUG;
    }

    @Override
    public CommunityRepository communityRepository() {
        return communityRepository;
    }

    @Override
    public CommunityPlaceLookup communityPlaces() {
        return communityPlaceLookup;
    }

    @Override
    public AuthSessionManager communitySessions() {
        return sessionManager;
    }

    @Override
    public PreferencesContract.PreferencesSnapshot communityPreferences() {
        return preferencesStore.snapshot();
    }

    @Override
    public void communitySignIn() {
        pushDetailScreen(new AccountSignInFragment(), "rw_signin");
    }

    @Override
    public void communityOpenPlace(PlaceRef place, String destination) {
        if (place == null) return;
        if ("ROUTE".equals(destination)) {
            String link = ReworkDeepLink.toPlace(ReworkTab.MAP, place.getPlaceId()).toUriString();
            selectPrimaryTab(ReworkTab.MAP, ReworkMapFragment.newInstance(link, false));
            return;
        }
        selectPrimaryTab(ReworkTab.DISCOVER, ReworkDiscoveryFragment.place(place.getPlaceId()));
    }

    // --- ReworkAiFragment.AiHost ---
    @Override
    public AccountRef currentAccount() {
        return sessionManager.getCurrentAccountRef();
    }

    @Override
    public CanonicalPlaceRepository placeRepository() {
        return placeRepository;
    }

    @Override
    public CompanionAiSessionBridge companionBridge() {
        return companionBridge;
    }

    @Override
    public List<SourceRef> additionalAuthorizedSources() {
        return additionalAuthorizedSources("");
    }

    @Override
    public List<SourceRef> additionalAuthorizedSources(String query) {
        if (communityRepository == null) {
            return Collections.emptyList();
        }
        java.util.LinkedHashMap<String, SourceRef> byId = new java.util.LinkedHashMap<>();
        String cleanQuery = com.example.julang.rework.ai.PromptInjectionGuard.sanitizeUserQuery(query);
        List<String> tokens = extractAiQueryTokens(cleanQuery);
        List<String> matchedThreadIds = new ArrayList<>();
        AccountRef requester = sessionManager.getCurrentAccountRef();

        if (communityRepository != null && !tokens.isEmpty() && canRetrieveAiSources(requester)) {
            try {
                List<String> terms = new ArrayList<>();
                for (int i = 0; i < Math.min(3, tokens.size()); i++) {
                    terms.add(tokens.get(i));
                }
                if (terms.isEmpty()) {
                    terms.add("");
                }
                for (String term : terms) {
                    if (!canRetrieveAiSources(requester)) break;
                    com.example.julang.rework.community.CommunityRepository.Result<
                            com.example.julang.rework.community.CommunityModels.Page> res =
                            communityRepository.feed(term, null, null, null, false, null, "NEWEST");
                    if (!canRetrieveAiSources(requester)) break;
                    if (res != null && res.data != null && res.data.items != null) {
                        for (com.example.julang.rework.community.CommunityModels.Content c : res.data.items) {
                            addCommunityContentAsSource(byId, c, false);
                            if (c.threadId != null && !matchedThreadIds.contains(c.threadId)) {
                                matchedThreadIds.add(c.threadId);
                            }
                        }
                    }
                }
                int commentThreadsCap = Math.min(3, matchedThreadIds.size());
                for (int i = 0; i < commentThreadsCap; i++) {
                    if (!canRetrieveAiSources(requester)) break;
                    String tid = matchedThreadIds.get(i);
                    com.example.julang.rework.community.CommunityRepository.Result<
                            com.example.julang.rework.community.CommunityModels.Page> cRes =
                            communityRepository.comments(tid, null);
                    if (!canRetrieveAiSources(requester)) break;
                    if (cRes != null && cRes.data != null && cRes.data.items != null) {
                        int added = 0;
                        for (com.example.julang.rework.community.CommunityModels.Content c : cRes.data.items) {
                            addCommunityContentAsSource(byId, c, true);
                            if (++added >= 4) break;
                        }
                    }
                }
            } catch (Exception ignored) {
                // Best-effort community context enrichment
            }
        }
        if (!canRetrieveAiSources(requester)) byId.clear();

        return new ArrayList<>(byId.values());
    }

    private boolean canRetrieveAiSources(AccountRef requester) {
        if (preferencesStore == null || !preferencesStore.snapshot().remoteAiConsent) return false;
        AccountRef current = sessionManager.getCurrentAccountRef();
        return requester.getUserId().equals(current.getUserId())
                && java.util.Objects.equals(requester.getSessionContextId(), current.getSessionContextId());
    }

    private void addCommunityContentAsSource(
            java.util.Map<String, SourceRef> out,
            com.example.julang.rework.community.CommunityModels.Content c,
            boolean isComment) {
        if (c == null || c.id == null || c.body == null || c.body.trim().isEmpty()) {
            return;
        }
        try {
            c.validate();
        } catch (IllegalArgumentException invalidContent) {
            return;
        }
        if (c.hidden) return;
        String authorPrefix = (c.authorDisplayName != null && !c.authorDisplayName.trim().isEmpty())
                ? c.authorDisplayName.trim() + (isComment ? " (komentar): " : " — ")
                : "";
        String titlePart = (!isComment && c.title != null && !c.title.isEmpty()) ? c.title + ": " : "";
        String snippet = authorPrefix + titlePart + c.body;
        String placeId = (c.placeIds != null && !c.placeIds.isEmpty()) ? c.placeIds.get(0) : null;
        com.example.julang.rework.core.contracts.ThreadRef.Visibility vis;
        try {
            vis = com.example.julang.rework.core.contracts.ThreadRef.Visibility.valueOf(c.visibility);
        } catch (IllegalArgumentException invalidVisibility) {
            return;
        }
        String tid = c.threadId != null && !c.threadId.isEmpty() ? c.threadId : c.id;
        out.put(c.id, new SourceRef(
                isComment ? SourceRef.SourceType.COMMENT : SourceRef.SourceType.THREAD,
                c.id,
                placeId,
                snippet,
                c.updatedAtEpochMs > 0 ? c.updatedAtEpochMs : System.currentTimeMillis(),
                "julang://community/thread/" + tid,
                com.example.julang.rework.core.contracts.DataProvenance.COMMUNITY_UGC,
                vis,
                com.example.julang.rework.core.contracts.ThreadRef.ModerationState.ACTIVE,
                c.authorUserId));
    }

    private static List<String> extractAiQueryTokens(String rawQuery) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return Collections.emptyList();
        }
        java.util.Set<String> stops = new java.util.HashSet<>(java.util.Arrays.asList(
                "ada", "adalah", "apa", "apakah", "atau", "bagaimana", "bisa", "cari",
                "dan", "dari", "dengan", "di", "ke", "ini", "itu", "juga", "kalau",
                "kami", "kamu", "kapan", "kita", "lagi", "mana", "masih", "mau", "nya",
                "oleh", "pada", "saja", "saya", "siapa", "sudah", "tahu", "tentang",
                "tidak", "tolong", "untuk", "yang"));
        List<String> tokens = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[\\p{L}\\p{Nd}]{2,}")
                .matcher(rawQuery.toLowerCase(java.util.Locale.ROOT));
        while (m.find()) {
            String tok = m.group();
            if (!stops.contains(tok) && !tokens.contains(tok)) {
                tokens.add(tok);
            }
        }
        return tokens;
    }

    @Override
    public void openDeepLink(ReworkDeepLink deepLink) {
        if (deepLink == null) return;
        String id = deepLink.getPlaceId();
        switch (deepLink.getTab()) {
            case MAP:
                selectPrimaryTab(ReworkTab.MAP, ReworkMapFragment.newInstance(deepLink.toUriString(), false));
                break;
            case DISCOVER:
                selectPrimaryTab(ReworkTab.DISCOVER, id == null ? null : ReworkDiscoveryFragment.place(id));
                break;
            case COMMUNITY:
                if ("thread".equals(id) && deepLink.getTargetId() != null) {
                    selectPrimaryTab(ReworkTab.COMMUNITY, ReworkCommunityFragment.createForThread(deepLink.getTargetId()));
                } else {
                    selectPrimaryTab(ReworkTab.COMMUNITY, id == null ? null : ReworkCommunityFragment.createForPlace(id));
                }
                break;
            case AI:
                selectPrimaryTab(ReworkTab.AI, null);
                break;
            case SETTINGS:
                selectPrimaryTab(ReworkTab.SETTINGS, null);
                break;
        }
    }

    @Override
    public void openPhotoRecognition() {
        pushDetailScreen(ReworkRecognitionFragment.create(null), "rw_recognition");
    }

    @Override
    public void openCommunityDraft(AiModels.ForumDraftSuggestion draft) {
        if (sessionManager.getCurrentSession().isGuest()) {
            pushDetailScreen(new AccountSignInFragment(), "rw_signin");
            return;
        }
        if (draft == null) return;
        selectPrimaryTab(
                ReworkTab.COMMUNITY,
                ReworkCommunityFragment.createWithDraft(draft.title, draft.body, draft.placeId));
    }

    // --- SettingsFragment.SettingsHost ---
    @Override
    public void openLegacyConversations() {
        pushDetailScreen(com.example.julang.rework.community.LegacyConversationArchiveFragment.create(), "rw_legacy_conversations");
    }

    @Override
    public void configureSettingsAdapters(SettingsAdapterRegistry registry) {
        AccountSettingsAdapter acct = new AccountSettingsAdapter(sessionManager);
        registry.register(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION,
                new SettingsAdapterRegistry.SettingsActionAdapter() {
                    @Override public String getStatusSummary() { return acct.getStatusSummary(); }
                    @Override public boolean isActionable() { return true; }
                    @Override public AppResult<String> invoke() {
                        if (sessionManager.getCurrentSession().isGuest()) {
                            pushDetailScreen(new AccountSignInFragment(), "rw_signin");
                        } else {
                            pushDetailScreen(new AccountProfileFragment(), "rw_profile");
                        }
                        return AppResult.success("account");
                    }
                });

        registry.register(SettingsAdapterRegistry.AdapterSlot.WEATHER_PROVIDER,
                new SettingsAdapterRegistry.SettingsActionAdapter() {
                    @Override public String getStatusSummary() { return "Open-Meteo & cache luring aktif · Ketuk untuk membuka Cuaca"; }
                    @Override public boolean isActionable() { return true; }
                    @Override public AppResult<String> invoke() {
                        pushDetailScreen(new ReworkWeatherFragment(), "rw_weather");
                        return AppResult.success("weather");
                    }
                });

        registry.register(SettingsAdapterRegistry.AdapterSlot.OFFLINE_PACKS,
                new SettingsAdapterRegistry.SettingsActionAdapter() {
                    @Override public String getStatusSummary() { return "Unduhan paket 3D & aset luring terverifikasi SHA-256"; }
                    @Override public boolean isActionable() { return true; }
                    @Override public AppResult<String> invoke() {
                        pushDetailScreen(new AssetPacksFragment(), "rw_downloads");
                        return AppResult.success("downloads");
                    }
                });

        registry.register(SettingsAdapterRegistry.AdapterSlot.NOTIFICATIONS,
                new SettingsAdapterRegistry.SettingsActionAdapter() {
                    @Override public String getStatusSummary() {
                        return notificationManager != null
                                ? notificationManager.getStatusSummary()
                                : getString(R.string.rw_notif_status_permission_needed);
                    }
                    @Override public boolean isActionable() { return true; }
                    @Override public AppResult<String> invoke() {
                        if (notificationManager == null) {
                            return AppResult.empty("Layanan notifikasi belum siap");
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                                && ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                            return AppResult.success("permission_requested");
                        }
                        AppResult<String> res = notificationManager.sendTestNotification();
                        if (res.getState() == AppResult.State.SUCCESS && res.getData() != null) {
                            JulangFeedback.showShort(MainActivity.this, res.getData());
                        } else if (res.getUserRecoveryMessage() != null) {
                            JulangFeedback.showShort(MainActivity.this, res.getUserRecoveryMessage());
                        }
                        return res;
                    }
                });

        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
        long totalRam = 2L * 1024L * 1024L * 1024L;
        boolean lowRam = false;
        if (am != null) {
            am.getMemoryInfo(mi);
            if (mi.totalMem > 0L) totalRam = mi.totalMem;
            lowRam = am.isLowRamDevice();
        }
        AiModels.CapabilityTier tier = LocalCapabilityEvaluator.evaluate(
                totalRam,
                Runtime.getRuntime().maxMemory(),
                lowRam,
                Arrays.asList(android.os.Build.SUPPORTED_ABIS));
        registry.register(SettingsAdapterRegistry.AdapterSlot.LOCAL_AI_MODELS,
                new AiSettingsAdapter(tier, () -> selectPrimaryTab(ReworkTab.AI, null)));
    }

    // --- AssetPacksFragment.Host ---
    @Override
    public String assetPacksBaseUrl() {
        return endpointConfig.getBaseUrl();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getDataString() != null) {
            try {
                openDeepLink(ReworkDeepLink.parse(intent.getDataString()));
            } catch (IllegalArgumentException ignored) {
                // Invalid incoming external URIs fail closed
            }
        }
    }

    // --- Legacy fragment compatibility shims delegating safely into reworked W00–W08 shell ---
    public CultureRepository getCultureRepository() {
        return ((JulangApplication) getApplication()).getCultureRepository();
    }

    public SensorHub getSensorHub() {
        return legacySensorHub;
    }

    public CulturePlace getSelectedPlace() {
        return getCultureRepository().byId(legacySelectedPlaceId);
    }

    public void setSelectedPlace(CulturePlace place) {
        legacySelectedPlaceId = place == null ? "" : place.id;
        AppPrefs.setLastPlaceId(this, legacySelectedPlaceId == null ? "" : legacySelectedPlaceId);
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public void requestLocationPermission() {
        AppPrefs.setLocationAsked(this, true);
        if (hasLocationPermission()) {
            if (legacySensorHub != null) legacySensorHub.setLocationPermission(true);
            return;
        }
        if (locationPermissionLauncher != null) {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    public void openPlaceOnMap(String placeId) {
        if (placeRepository != null && placeId != null && placeRepository.findById(placeId) != null) {
            String link = ReworkDeepLink.toPlace(ReworkTab.MAP, placeId).toUriString();
            selectPrimaryTab(ReworkTab.MAP, ReworkMapFragment.newInstance(link, false));
        } else {
            selectPrimaryTab(ReworkTab.MAP, null);
        }
    }

    public void openExplore(CulturePlace place) {
        if (place != null) {
            setSelectedPlace(place);
            selectPrimaryTab(ReworkTab.DISCOVER, ReworkDiscoveryFragment.place(place.id));
        } else {
            selectPrimaryTab(ReworkTab.DISCOVER, null);
        }
    }

    public void openChat(String placeId, String draft) {
        if (placeId != null && !placeId.trim().isEmpty()) {
            selectPrimaryTab(ReworkTab.COMMUNITY, ReworkCommunityFragment.createForPlace(placeId));
        } else {
            selectPrimaryTab(ReworkTab.COMMUNITY, null);
        }
    }

    public void openWeather() {
        pushDetailScreen(new ReworkWeatherFragment(), "rw_weather");
    }

    public void openAbout() {
        selectPrimaryTab(ReworkTab.SETTINGS, null);
    }
}
