package com.example.julang.rework.weather;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.data.AppConfig;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.HttpFetcher;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangOfflineOverlayView;
import com.example.julang.rework.design.JulangShimmerView;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangSubpageHeader;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.map.LegacyCulturePlaceAdapter;
import com.example.julang.rework.map.PlaceCatalogSource;
import com.example.julang.rework.sensors.AndroidSensorHubAdapter;
import com.example.julang.rework.sensors.SensorDiagnosticsController;
import com.example.julang.rework.sensors.SensorState;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.sensor.LocationTracker;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reworked accessible weather screen displaying separated observation, hourly/daily forecast,
 * BMKG warning seam, staleness indicator, 2-decimal privacy minimization, and offline cache ([WTH001]–[WTH014]).
 */
public class ReworkWeatherFragment extends Fragment implements
        SensorHub.Listener,
        PreferencesContract.PreferenceObserver {

    private ExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, PlaceRef> placeLookup = new HashMap<>();

    private JulangPreferencesStore prefsStore;
    private WeatherServiceCoordinator weatherCoordinator;
    private SensorHub sensorHub;
    private AndroidSensorHubAdapter sensorAdapter;
    private SensorDiagnosticsController sensorController;
    private SensorState.DiagnosticSnapshot latestSensorDiag;

    private PlaceRef selectedPlace;
    private WeatherBundle latestBundle;
    private WeatherHourlyAdapter hourlyAdapter;
    private WeatherDailyAdapter dailyAdapter;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private boolean weatherLoadedWithUserFix;

    private View rootScroll;
    private JulangSubpageHeader subpageHeader;
    private View skeletonView;
    private JulangOfflineOverlayView offlineOverlay;
    private TextView locationLabelTv;
    private MaterialAutoCompleteTextView locationInput;
    private JulangStateView stateView;
    private View warningCard;
    private ImageView warningIcon;
    private TextView warningTitleTv;
    private TextView warningBodyTv;
    private JulangTactileButton warningLinkBtn;
    private View observationCard;
    private TextView obsHeadingTv;
    private ImageView conditionIcon;
    private TextView tempTv;
    private TextView conditionTv;
    private TextView stalenessTv;
    private TextView metricsTv;
    private View guidanceCard;
    private TextView guidanceHeadingTv;
    private TextView guidanceBodyTv;
    private TextView hourlyHeadingTv;
    private RecyclerView hourlyList;
    private TextView dailyHeadingTv;
    private RecyclerView dailyList;
    private TextView attributionTv;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    if (!isAdded() || getContext() == null) {
                        return;
                    }
                    boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                    boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if ((fine || coarse || LocationTracker.hasPermission(requireContext())) && sensorHub != null) {
                        sensorHub.setLocationPermission(true);
                        sensorHub.refreshLocationState();
                        loadWeather(true);
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_weather_fragment, container, false);
    }

    public static ReworkWeatherFragment forPlace(@Nullable PlaceRef place) {
        ReworkWeatherFragment fragment = new ReworkWeatherFragment();
        if (place != null && place.hasCoordinates()) {
            Bundle args = new Bundle();
            args.putString("place_id", place.getPlaceId()); args.putString("place_name", place.getDisplayName());
            args.putDouble("place_lat", place.getLatitude()); args.putDouble("place_lng", place.getLongitude());
            fragment.setArguments(args);
        }
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindViews(view);
        initServices();
        setupLocationSelector();
        Bundle args = getArguments();
        if (args != null && args.containsKey("place_lat")) {
            try {
                selectedPlace = new PlaceRef(args.getString("place_id"), "weather_selection", args.getString("place_id"),
                        args.getDouble("place_lat"), args.getDouble("place_lng"), args.getString("place_name"),
                        "Lokasi", null, com.example.julang.rework.core.contracts.DataProvenance.PROVIDER_CACHED, null, null, null);
                locationInput.setText(selectedPlace.getDisplayName(), false);
            } catch (RuntimeException ignored) { selectedPlace = null; }
        }
        applyTokensAndAccessibility();
        loadWeather(false);
    }

    private void bindViews(View view) {
        rootScroll = view.findViewById(R.id.rw_weather_root);
        subpageHeader = view.findViewById(R.id.rw_weather_header);
        subpageHeader.setTitle(getString(R.string.rw_weather_title));
        subpageHeader.setSubtitle(getString(R.string.rw_weather_subtitle));
        subpageHeader.setOnBackClickListener(v -> {
            if (isAdded()) {
                getParentFragmentManager().popBackStack();
            }
        });
        subpageHeader.setTrailingAction(
                R.drawable.rw_design_ic_reset,
                getString(R.string.rw_weather_refresh_cd),
                v -> loadWeather(true));
        skeletonView = view.findViewById(R.id.rw_weather_skeleton);
        offlineOverlay = view.findViewById(R.id.rw_weather_offline_overlay);
        offlineOverlay.setOnRetryListener(() -> loadWeather(true));
        locationLabelTv = view.findViewById(R.id.rw_weather_location_label_tv);
        locationInput = view.findViewById(R.id.rw_weather_location_input);
        stateView = view.findViewById(R.id.rw_weather_state_view);
        warningCard = view.findViewById(R.id.rw_weather_warning_card);
        warningIcon = view.findViewById(R.id.rw_weather_warning_icon);
        warningTitleTv = view.findViewById(R.id.rw_weather_warning_title_tv);
        ViewCompat.setAccessibilityHeading(warningTitleTv, true);
        warningBodyTv = view.findViewById(R.id.rw_weather_warning_body_tv);
        warningLinkBtn = view.findViewById(R.id.rw_weather_warning_link_btn);
        observationCard = view.findViewById(R.id.rw_weather_observation_card);
        obsHeadingTv = view.findViewById(R.id.rw_weather_obs_heading_tv);
        conditionIcon = view.findViewById(R.id.rw_weather_condition_icon);
        tempTv = view.findViewById(R.id.rw_weather_temp_tv);
        conditionTv = view.findViewById(R.id.rw_weather_condition_tv);
        stalenessTv = view.findViewById(R.id.rw_weather_staleness_tv);
        metricsTv = view.findViewById(R.id.rw_weather_metrics_tv);
        guidanceCard = view.findViewById(R.id.rw_weather_guidance_card);
        guidanceHeadingTv = view.findViewById(R.id.rw_weather_guidance_heading_tv);
        ViewCompat.setAccessibilityHeading(guidanceHeadingTv, true);
        guidanceBodyTv = view.findViewById(R.id.rw_weather_guidance_body_tv);
        hourlyHeadingTv = view.findViewById(R.id.rw_weather_hourly_heading_tv);
        ViewCompat.setAccessibilityHeading(hourlyHeadingTv, true);
        hourlyList = view.findViewById(R.id.rw_weather_hourly_list);
        dailyHeadingTv = view.findViewById(R.id.rw_weather_daily_heading_tv);
        ViewCompat.setAccessibilityHeading(dailyHeadingTv, true);
        dailyList = view.findViewById(R.id.rw_weather_daily_list);
        attributionTv = view.findViewById(R.id.rw_weather_attribution_tv);

        warningLinkBtn.setText(getString(R.string.rw_weather_warning_source_link));
        warningLinkBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
    }

    private void initServices() {
        Context appCtx = requireContext().getApplicationContext();
        prefsStore = appCtx instanceof com.example.julang.JulangApplication
                ? ((com.example.julang.JulangApplication) appCtx).getPreferencesStore()
                : JulangPreferencesStore.create(appCtx, "guest_local");
        SharedPreferences weatherPrefs = appCtx.getSharedPreferences(AppConfig.WEATHER_CACHE, Context.MODE_PRIVATE);
        WeatherCacheStore cacheStore = new WeatherCacheStore(new WeatherCacheStore.KeyValueBackend() {
            @Override public String getString(String key, String def) { return weatherPrefs.getString(key, def); }
            @Override public long getLong(String key, long def) { return weatherPrefs.getLong(key, def); }
            @Override public void putString(String key, String val) { weatherPrefs.edit().putString(key, val).apply(); }
            @Override public void putLong(String key, long val) { weatherPrefs.edit().putLong(key, val).apply(); }
        });
        weatherCoordinator = new WeatherServiceCoordinator(
                HttpFetcher::getSync, cacheStore, System::currentTimeMillis);

        sensorHub = ((com.example.julang.MainActivity) requireActivity()).getSensorHub();
        sensorAdapter = new AndroidSensorHubAdapter(appCtx, sensorHub, false);
        sensorController = new SensorDiagnosticsController(sensorAdapter, System::currentTimeMillis);
        latestSensorDiag = sensorController.getLatestSnapshot();

        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, 1.0f);

        hourlyAdapter = new WeatherHourlyAdapter(tokens, profile);
        hourlyList.setLayoutManager(new LinearLayoutManager(
                requireContext(), LinearLayoutManager.HORIZONTAL, false));
        hourlyList.setAdapter(hourlyAdapter);

        dailyAdapter = new WeatherDailyAdapter(tokens, profile);
        dailyList.setLayoutManager(new LinearLayoutManager(requireContext()));
        dailyList.setAdapter(dailyAdapter);
    }

    private void setupLocationSelector() {
        PlaceCatalogSource catalog = LegacyCulturePlaceAdapter.fromRepository(
                new CultureRepository(requireContext().getApplicationContext()));
        List<String> names = new ArrayList<>();
        String myLoc = getString(R.string.rw_weather_my_location);
        names.add(myLoc);
        for (PlaceRef ref : catalog.listAll()) {
            names.add(ref.getDisplayName());
            placeLookup.put(ref.getDisplayName(), ref);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, names);
        locationInput.setAdapter(adapter);
        locationInput.setText(myLoc, false);
        locationInput.setOnClickListener(v -> locationInput.showDropDown());
        locationInput.setOnItemClickListener((parent, view, position, id) -> {
            String picked = (String) parent.getItemAtPosition(position);
            selectedPlace = myLoc.equals(picked) ? null : placeLookup.get(picked);
            if (selectedPlace == null
                    && !LocationTracker.hasPermission(requireContext())
                    && locationPermissionLauncher != null) {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
                return;
            }
            loadWeather(true);
        });
    }

    private void loadWeather(boolean forceRefresh) {
        Double lat = null;
        Double lng = null;
        String areaLabel;
        boolean resolveName = false;
        if (selectedPlace != null && selectedPlace.hasCoordinates()) {
            lat = selectedPlace.getLatitude();
            lng = selectedPlace.getLongitude();
            areaLabel = selectedPlace.getDisplayName();
        } else if (latestSensorDiag != null && latestSensorDiag.latitude != null && latestSensorDiag.longitude != null) {
            lat = latestSensorDiag.latitude;
            lng = latestSensorDiag.longitude;
            areaLabel = getString(R.string.rw_weather_my_location);
            resolveName = true;
        } else {
            lat = -7.7956;
            lng = 110.3695;
            areaLabel = getString(R.string.rw_weather_default_city);
        }

        if (latestBundle == null) {
            skeletonView.setVisibility(View.VISIBLE);
            stateView.setVisibility(View.GONE);
            offlineOverlay.setVisibility(View.GONE);
        } else {
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(AppResult.State.LOADING, null, null);
        }
        double reqLat = lat;
        double reqLng = lng;
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            executor = Executors.newSingleThreadExecutor();
        }
        final boolean lookupName = resolveName;
        final android.content.Context appContext = requireContext().getApplicationContext();
        executor.execute(() -> {
            String resolved = lookupName ? LocationNameResolver.resolve(appContext, reqLat, reqLng) : null;
            final String label = resolved != null ? resolved : areaLabel;
            AppResult<WeatherBundle> result = weatherCoordinator.fetchWeather(
                    reqLat, reqLng, label, forceRefresh);
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (resolved != null && selectedPlace == null) {
                    locationInput.setText(resolved, false);
                }
                skeletonView.setVisibility(View.GONE);
                if (result.hasData()) {
                    latestBundle = result.getData();
                    offlineOverlay.setVisibility(View.GONE);
                    observationCard.setVisibility(View.VISIBLE);
                    guidanceCard.setVisibility(View.VISIBLE);
                    renderBundle(latestBundle);
                }
                if (result.getState() == AppResult.State.SUCCESS) {
                    stateView.setVisibility(View.GONE);
                } else if (result.getState() == AppResult.State.OFFLINE && !result.hasData() && latestBundle == null) {
                    stateView.setVisibility(View.GONE);
                    observationCard.setVisibility(View.GONE);
                    guidanceCard.setVisibility(View.GONE);
                    offlineOverlay.setVisibility(View.VISIBLE);
                } else {
                    stateView.setVisibility(View.VISIBLE);
                    stateView.renderState(result.getState(), result.getUserRecoveryMessage(),
                            v -> loadWeather(true));
                }
            });
        });
    }

    private void renderBundle(WeatherBundle bundle) {
        long now = System.currentTimeMillis();
        WmoWeatherCatalog.Entry entry = WmoWeatherCatalog.lookup(bundle.observation.getWeatherCode());
        String tempStr = bundle.observation.getTemperatureCelsius() == null
                ? getString(R.string.rw_weather_temp_placeholder)
                : String.format(Locale.US, "%.0f°C", bundle.observation.getTemperatureCelsius());

        tempTv.setText(tempStr);
        conditionTv.setText(WeatherSummaryFormatter.formatConditionBadge(entry));
        stalenessTv.setText(WeatherSummaryFormatter.formatStalenessStatus(bundle.observation, now));
        metricsTv.setText(String.format(Locale.US,
                "Terasa seperti %.0f°C. Kelembapan %d%%, angin %.0f km/\u2060j, tekanan %.0f hPa.",
                bundle.apparentTemperatureC, bundle.humidityPercent,
                bundle.windSpeedKmh, bundle.surfacePressureHpa));
        guidanceBodyTv.setText(WeatherSummaryFormatter.formatTravelGuidance(bundle));

        boolean isNight = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        conditionIcon.setImageResource(
                WeatherIconResolver.resolveDrawableRes(bundle.observation.getWeatherCode(), isNight));

        if (bundle.officialWarning != null && bundle.warningHeadline != null) {
            warningCard.setVisibility(View.VISIBLE);
            warningBodyTv.setText(bundle.warningDescription != null && !bundle.warningDescription.isEmpty()
                    ? getString(R.string.rw_weather_warning_body_fmt, bundle.warningHeadline, bundle.warningDescription)
                    : bundle.warningHeadline);
            String safeUrl = bundle.officialWarning.getWarningSourceUrl();
            warningLinkBtn.setVisibility(safeUrl != null ? View.VISIBLE : View.GONE);
            warningLinkBtn.setOnClickListener(v -> openSafeWarningUrl(safeUrl));
        } else {
            warningCard.setVisibility(View.GONE);
        }

        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), prefsStore.snapshot());
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(prefsStore.snapshot(), 1.0f);
        hourlyAdapter.submit(bundle.hourlyForecasts, tokens, profile);
        dailyAdapter.submit(bundle.dailyForecasts, tokens, profile);
    }

    private void openSafeWarningUrl(@Nullable String url) {
        if (url == null) {
            return;
        }
        try {
            String safe = ContractIds.requireSafeUri("warningSourceUrl", url);
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(safe)));
        } catch (Exception e) {
            JulangFeedback.showShort(this, "Tautan peringatan tidak valid.");
        }
    }

    private void applyTokensAndAccessibility() {
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(snap, 1.0f);
        int minPx = dp(profile.minTouchTargetDp);

        rootScroll.setBackgroundColor(tokens.canvas);
        subpageHeader.applyTokens(tokens, profile.fontScaleMultiplier);
        if (skeletonView instanceof ViewGroup) {
            ViewGroup sg = (ViewGroup) skeletonView;
            for (int i = 0; i < sg.getChildCount(); i++) {
                View child = sg.getChildAt(i);
                if (child instanceof JulangShimmerView) {
                    ((JulangShimmerView) child).applyTokens(tokens);
                    ((JulangShimmerView) child).setReducedMotion(profile.reducedMotionEffective);
                }
            }
        }
        offlineOverlay.applyTokens(tokens, snap, profile.fontScaleMultiplier);
        styleCard(locationInput, tokens);
        styleCard(warningCard, tokens);
        styleCard(observationCard, tokens);
        styleCard(guidanceCard, tokens);
        styleCard(stateView, tokens);

        locationInput.setMinimumHeight(minPx);

        locationLabelTv.setTextColor(tokens.ink);
        locationInput.setTextColor(tokens.ink);
        locationInput.setHintTextColor(tokens.inkMuted);
        warningTitleTv.setTextColor(tokens.error);
        warningBodyTv.setTextColor(tokens.ink);
        warningIcon.setColorFilter(tokens.error);
        obsHeadingTv.setTextColor(tokens.inkMuted);
        tempTv.setTextColor(tokens.ink);
        conditionTv.setTextColor(tokens.ink);
        conditionIcon.setColorFilter(tokens.primary);
        stalenessTv.setTextColor(tokens.inkMuted);
        metricsTv.setTextColor(tokens.ink);
        guidanceHeadingTv.setTextColor(tokens.ink);
        guidanceBodyTv.setTextColor(tokens.ink);
        hourlyHeadingTv.setTextColor(tokens.ink);
        dailyHeadingTv.setTextColor(tokens.ink);
        attributionTv.setTextColor(tokens.inkMuted);

        guidanceBodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);

        warningLinkBtn.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        stateView.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);

        if (latestBundle != null) {
            renderBundle(latestBundle);
        }
    }

    private void styleCard(View view, JulangTokens tokens) {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14 * density);
        bg.setColor(tokens.surface);
        bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        view.setBackground(bg);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onSensorChanged(SensorSnapshot snapshot) {
        if (!isAdded() || sensorController == null || sensorAdapter == null) {
            return;
        }
        latestSensorDiag = sensorController.evaluate(sensorAdapter.toRawReading(snapshot));
        if (selectedPlace == null
                && !weatherLoadedWithUserFix
                && latestSensorDiag.latitude != null
                && latestSensorDiag.longitude != null) {
            weatherLoadedWithUserFix = true;
            loadWeather(false);
        }
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                applyTokensAndAccessibility();
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (prefsStore != null) {
            prefsStore.addObserver(this);
        }
        if (sensorController != null && sensorHub != null) {
            sensorController.onStart();
            sensorHub.addListener(this);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sensorHub != null) {
            sensorHub.refreshLocationState();
        }
    }

    @Override
    public void onStop() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        if (sensorController != null) {
            sensorController.onStop();
        }
        if (prefsStore != null) {
            prefsStore.removeObserver(this);
        }
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        super.onDestroyView();
    }
}
