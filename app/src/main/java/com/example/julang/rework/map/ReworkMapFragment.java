package com.example.julang.rework.map;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.design.JulangBottomNavShellView;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.sensors.AndroidSensorHubAdapter;
import com.example.julang.rework.sensors.SensorDiagnosticsController;
import com.example.julang.rework.sensors.SensorState;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;
import com.example.julang.rework.weather.WeatherBundle;
import com.example.julang.rework.weather.WeatherCacheStore;
import com.example.julang.rework.weather.WeatherServiceCoordinator;
import com.example.julang.rework.weather.WmoWeatherCatalog;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.OnMapReadyCallback;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bottom-first reworked map screen integrating MapLibre/OpenFreeMap styling, canonical PlaceRef search,
 * OSRM profile routing, turn-by-turn HUD with active-nav mascot suppression, landmark mode toggle,
 * weather summary pill, and foreground-only sensor diagnostics ([MAP001]–[MAP026]).
 */
public class ReworkMapFragment extends Fragment implements
        OnMapReadyCallback,
        SensorHub.Listener,
        PreferencesContract.PreferenceObserver {

    public static final String ARG_DEEP_LINK = "rw_map_deep_link";
    public static final String ARG_SHOW_BOTTOM_NAV = "rw_map_show_bottom_nav";

    private static final String ROUTE_SOURCE = "rw_map_route_source";
    private static final String ROUTE_CASING = "rw_map_route_casing";
    private static final String ROUTE_MAIN = "rw_map_route_main";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style currentStyle;
    private String loadedStyleUrl = "";

    private JulangPreferencesStore prefsStore;
    private CanonicalPlaceSearchEngine searchEngine;
    private RoutePlannerService routePlanner;
    private final NavigationSessionController navController = new NavigationSessionController();
    private final LandmarkModeCoordinator landmarkCoordinator =
            LandmarkModeCoordinator.fromAssetList(Collections.emptyList());
    private WeatherServiceCoordinator weatherCoordinator;
    private SensorHub sensorHub;
    private AndroidSensorHubAdapter sensorAdapter;
    private SensorDiagnosticsController sensorController;
    private SensorState.DiagnosticSnapshot latestSensorDiag;

    private MapPlaceListAdapter listAdapter;
    private LandmarkModeCoordinator.ViewMode viewMode = LandmarkModeCoordinator.ViewMode.MAP_2D_TILT;
    private RouteRef.Profile selectedProfile = RouteRef.Profile.CAR;
    private String selectedCategory = "Semua";
    private String currentQuery = "";
    private PlaceRef selectedPlace;
    private RouteRef currentRoute;
    private boolean listPanelOpen;
    private String pendingPlaceId;

    // Views
    private TextView weatherPill;
    private TextView sensorBadge;
    private View navHud;
    private TextView navInstructionTv;
    private TextView navMetaTv;
    private TextView navSpeedTv;
    private JulangTactileButton cancelNavBtn;
    private JulangTactileButton stopNavBtn;
    private View accessiblePanel;
    private TextView panelTitleTv;
    private ChipGroup profileChips;
    private TextView routeSummaryTv;
    private JulangTactileButton startNavBtn;
    private JulangStateView stateView;
    private RecyclerView accessibleList;
    private LinearLayout toolZone;
    private JulangTactileButton aiCompanionBtn;
    private ImageButton modeBtn;
    private ImageButton listToggleBtn;
    private ImageButton compassBtn;
    private ImageButton myLocationBtn;
    private ChipGroup categoryChips;
    private View searchBox;
    private EditText searchInput;
    private ImageButton searchClearBtn;
    private TextView attributionTv;
    private JulangBottomNavShellView bottomNav;

    public static ReworkMapFragment newInstance(@Nullable String deepLinkUri, boolean showBottomNav) {
        ReworkMapFragment fragment = new ReworkMapFragment();
        Bundle args = new Bundle();
        if (deepLinkUri != null) {
            args.putString(ARG_DEEP_LINK, deepLinkUri);
        }
        args.putBoolean(ARG_SHOW_BOTTOM_NAV, showBottomNav);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        MapLibre.getInstance(requireContext().getApplicationContext());
        View root = inflater.inflate(R.layout.rw_map_fragment, container, false);
        mapView = root.findViewById(R.id.rw_map_view);
        mapView.onCreate(savedInstanceState);
        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindViews(view);
        initServices();
        parseArgs();
        setupListeners();
        applyCurrentThemeAndAccessibility();
        refreshSearchResults();
        mapView.getMapAsync(this);
    }

    private void bindViews(View view) {
        weatherPill = view.findViewById(R.id.rw_map_weather_pill);
        sensorBadge = view.findViewById(R.id.rw_map_sensor_badge);
        navHud = view.findViewById(R.id.rw_map_nav_hud);
        navInstructionTv = view.findViewById(R.id.rw_map_nav_instruction_tv);
        navMetaTv = view.findViewById(R.id.rw_map_nav_meta_tv);
        navSpeedTv = view.findViewById(R.id.rw_map_nav_speed_tv);
        cancelNavBtn = view.findViewById(R.id.rw_map_btn_cancel_nav);
        stopNavBtn = view.findViewById(R.id.rw_map_btn_stop_nav);
        accessiblePanel = view.findViewById(R.id.rw_map_accessible_panel);
        panelTitleTv = view.findViewById(R.id.rw_map_panel_title_tv);
        ViewCompat.setAccessibilityHeading(panelTitleTv, true);
        profileChips = view.findViewById(R.id.rw_map_profile_chips);
        routeSummaryTv = view.findViewById(R.id.rw_map_route_summary_tv);
        startNavBtn = view.findViewById(R.id.rw_map_btn_start_nav);
        stateView = view.findViewById(R.id.rw_map_state_view);
        accessibleList = view.findViewById(R.id.rw_map_accessible_list);
        toolZone = view.findViewById(R.id.rw_map_tool_zone);
        aiCompanionBtn = view.findViewById(R.id.rw_map_btn_ai_companion);
        modeBtn = view.findViewById(R.id.rw_map_btn_mode);
        listToggleBtn = view.findViewById(R.id.rw_map_btn_list_toggle);
        compassBtn = view.findViewById(R.id.rw_map_btn_compass);
        myLocationBtn = view.findViewById(R.id.rw_map_btn_my_location);
        categoryChips = view.findViewById(R.id.rw_map_category_chips);
        searchBox = view.findViewById(R.id.rw_map_search_box);
        searchInput = view.findViewById(R.id.rw_map_search_input);
        searchClearBtn = view.findViewById(R.id.rw_map_search_clear_btn);
        attributionTv = view.findViewById(R.id.rw_map_attribution_tv);
        bottomNav = view.findViewById(R.id.rw_map_bottom_nav);

        aiCompanionBtn.setText(getString(R.string.rw_map_ai_companion_label));
        aiCompanionBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        startNavBtn.setText(getString(R.string.rw_map_start_navigation));
        startNavBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        cancelNavBtn.setText(getString(R.string.rw_map_cancel_navigation));
        cancelNavBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        stopNavBtn.setText(getString(R.string.rw_map_stop_navigation));
        stopNavBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
    }

    private void initServices() {
        Context appCtx = requireContext().getApplicationContext();
        prefsStore = JulangPreferencesStore.create(appCtx, "guest_local");

        CultureRepository legacyRepo = new CultureRepository(appCtx);
        LegacyCulturePlaceAdapter catalogAdapter = LegacyCulturePlaceAdapter.fromRepository(legacyRepo);
        searchEngine = new CanonicalPlaceSearchEngine(catalogAdapter);
        routePlanner = new RoutePlannerService(HttpFetcher::getSync, System::currentTimeMillis);

        SharedPreferences weatherPrefs = appCtx.getSharedPreferences(AppConfig.WEATHER_CACHE, Context.MODE_PRIVATE);
        WeatherCacheStore cacheStore = new WeatherCacheStore(new WeatherCacheStore.KeyValueBackend() {
            @Override public String getString(String key, String def) { return weatherPrefs.getString(key, def); }
            @Override public long getLong(String key, long def) { return weatherPrefs.getLong(key, def); }
            @Override public void putString(String key, String val) { weatherPrefs.edit().putString(key, val).apply(); }
            @Override public void putLong(String key, long val) { weatherPrefs.edit().putLong(key, val).apply(); }
        });
        weatherCoordinator = new WeatherServiceCoordinator(
                HttpFetcher::getSync, cacheStore, System::currentTimeMillis);

        sensorHub = new SensorHub(appCtx);
        sensorAdapter = new AndroidSensorHubAdapter(appCtx, sensorHub);
        sensorController = new SensorDiagnosticsController(sensorAdapter, System::currentTimeMillis);
        latestSensorDiag = sensorController.getLatestSnapshot();

        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, 1.0f);
        listAdapter = new MapPlaceListAdapter(tokens, profile, this::onPlaceChosen);
        accessibleList.setLayoutManager(new LinearLayoutManager(requireContext()));
        accessibleList.setAdapter(listAdapter);

        populateCategoryChips(catalogAdapter);
    }

    private void parseArgs() {
        Bundle args = getArguments();
        if (args == null) {
            return;
        }
        boolean showBottomNav = args.getBoolean(ARG_SHOW_BOTTOM_NAV, true);
        bottomNav.setVisibility(showBottomNav ? View.VISIBLE : View.GONE);
        bottomNav.selectTab(ReworkTab.MAP);
        String rawDeepLink = args.getString(ARG_DEEP_LINK);
        if (rawDeepLink != null && !rawDeepLink.trim().isEmpty()) {
            try {
                ReworkDeepLink link = ReworkDeepLink.parse(rawDeepLink);
                pendingPlaceId = link.getPlaceId();
            } catch (IllegalArgumentException ignored) {
                pendingPlaceId = null;
            }
        }
    }

    private void populateCategoryChips(PlaceCatalogSource catalog) {
        categoryChips.removeAllViews();
        List<String> cats = new ArrayList<>();
        cats.add(getString(R.string.rw_map_category_all));
        for (PlaceRef ref : catalog.listAll()) {
            if (!cats.contains(ref.getCategory())) {
                cats.add(ref.getCategory());
            }
        }
        for (String cat : cats) {
            Chip chip = new Chip(requireContext());
            chip.setText(cat);
            chip.setCheckable(true);
            chip.setClickable(true);
            chip.setMinimumHeight(dp(AccessibilityEffectApplier.MIN_TOUCH_TARGET_DP));
            categoryChips.addView(chip);
            if ("Semua".equals(cat)) {
                chip.setChecked(true);
            }
        }
        categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            Chip c = group.findViewById(checkedIds.get(0));
            if (c != null) {
                selectedCategory = c.getText().toString();
                refreshSearchResults();
            }
        });
    }

    private void setupListeners() {
        profileChips.check(R.id.rw_map_chip_car);
        profileChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.rw_map_chip_motor) {
                selectedProfile = RouteRef.Profile.MOTOR_CAR_APPROX;
            } else if (id == R.id.rw_map_chip_foot) {
                selectedProfile = RouteRef.Profile.FOOT;
            } else {
                selectedProfile = RouteRef.Profile.CAR;
            }
            if (selectedPlace != null) {
                requestRouteTo(selectedPlace);
            }
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString();
                searchClearBtn.setVisibility(currentQuery.trim().isEmpty() ? View.GONE : View.VISIBLE);
                refreshSearchResults();
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                listPanelOpen = true;
                updatePanelVisibility();
                refreshSearchResults();
                return true;
            }
            return false;
        });
        searchClearBtn.setOnClickListener(v -> {
            searchInput.setText("");
            refreshSearchResults();
        });

        listToggleBtn.setOnClickListener(v -> {
            listPanelOpen = !listPanelOpen;
            updatePanelVisibility();
        });
        modeBtn.setOnClickListener(v -> toggleViewMode());
        compassBtn.setOnClickListener(v -> resetNorthOrientation());
        myLocationBtn.setOnClickListener(v -> centerOnUserOrFallback());
        aiCompanionBtn.setOnClickListener(v ->
                Toast.makeText(requireContext(), "Buka Julang AI dengan konteks peta.", Toast.LENGTH_SHORT).show());
        startNavBtn.setOnClickListener(v -> beginNavigation());
        cancelNavBtn.setOnClickListener(v -> applyNavigationTick(navController.cancelNavigation()));
        stopNavBtn.setOnClickListener(v -> applyNavigationTick(navController.stopNavigation()));
        sensorBadge.setOnClickListener(v -> {
            String msg = getString(R.string.rw_sensors_foreground_only_notice)
                    + "\n" + getString(R.string.rw_sensors_calibration_hint);
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
        });
        weatherPill.setOnClickListener(v -> loadHeaderWeatherSummary());
    }

    private void onPlaceChosen(CanonicalPlaceSearchEngine.SearchHit hit) {
        selectedPlace = hit.place;
        if (mapLibreMap != null && selectedPlace.hasCoordinates()) {
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(selectedPlace.getLatitude(), selectedPlace.getLongitude()), 14.5));
        }
        requestRouteTo(selectedPlace);
    }

    private void requestRouteTo(PlaceRef destination) {
        if (destination == null || !destination.hasCoordinates()) {
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(AppResult.State.EMPTY,
                    "Koordinat destinasi belum tersedia untuk perutean.", null);
            return;
        }
        Double originLat = latestSensorDiag != null && latestSensorDiag.latitude != null
                ? latestSensorDiag.latitude : AppConfig.SURABAYA.getLatitude();
        Double originLng = latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : AppConfig.SURABAYA.getLongitude();

        List<RouteRef.LatLngPoint> points = new ArrayList<>();
        points.add(new RouteRef.LatLngPoint(originLat, originLng));
        points.add(new RouteRef.LatLngPoint(destination.getLatitude(), destination.getLongitude()));

        stateView.setVisibility(View.VISIBLE);
        stateView.renderState(AppResult.State.LOADING, null, null);
        RouteRef.Profile profileToRun = selectedProfile;
        executor.execute(() -> {
            AppResult<OsrmRouteParser.RouteBundle> res = routePlanner.planRoute(profileToRun, points);
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
                    stateView.setVisibility(View.GONE);
                    currentRoute = res.getData().primaryRoute;
                    renderRouteOnMap(currentRoute);
                    String summary = MapGeoMath.formatDistanceIndonesian(currentRoute.getDistanceMeters())
                            + " · " + MapGeoMath.formatDurationIndonesian(currentRoute.getEtaSeconds())
                            + "\n" + currentRoute.getUncertaintyNote();
                    routeSummaryTv.setText(summary);
                    routeSummaryTv.setVisibility(View.VISIBLE);
                    startNavBtn.setVisibility(View.VISIBLE);
                    applyNavigationTick(navController.startPreview(currentRoute));
                    listAdapter.submitManeuvers(
                            currentRoute.getManeuvers(),
                            resolveTokens(),
                            resolveAppliedProfile());
                    listPanelOpen = true;
                    updatePanelVisibility();
                } else {
                    routeSummaryTv.setVisibility(View.GONE);
                    startNavBtn.setVisibility(View.GONE);
                    stateView.setVisibility(View.VISIBLE);
                    stateView.renderState(res.getState(), res.getUserRecoveryMessage(),
                            v -> requestRouteTo(destination));
                }
            });
        });
    }

    private void beginNavigation() {
        if (currentRoute == null) {
            return;
        }
        NavigationSessionController.NavigationTick tick =
                navController.startNavigation(currentRoute, prefsStore.snapshot());
        applyNavigationTick(tick);
        listPanelOpen = false;
        updatePanelVisibility();
    }

    private void applyNavigationTick(NavigationSessionController.NavigationTick tick) {
        if (tick == null) {
            return;
        }
        boolean activeOrOffRoute = navController.shouldSuppressDecorativeMascot();
        navHud.setVisibility(activeOrOffRoute ? View.VISIBLE : View.GONE);
        navInstructionTv.setText(tick.statusMessage);
        if (!Double.isNaN(tick.distanceToDestinationMeters)) {
            navMetaTv.setText(String.format(Locale.US, "Sisa tujuan: %s",
                    MapGeoMath.formatDistanceIndonesian(tick.distanceToDestinationMeters)));
        }
        navSpeedTv.setText(RoutePlannerService.formatSpeedLimitDisclosure(null));

        if (tick.hapticPulse && prefsStore.snapshot().hapticsEnabled && getView() != null) {
            getView().performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        updateMascotVisibility();
    }

    private void toggleViewMode() {
        LandmarkModeCoordinator.ViewMode requested =
                viewMode == LandmarkModeCoordinator.ViewMode.MAP_2D_TILT
                        ? LandmarkModeCoordinator.ViewMode.PRERENDERED_LANDMARK
                        : LandmarkModeCoordinator.ViewMode.MAP_2D_TILT;
        AppResult<LandmarkModeCoordinator.ModeResolution> result =
                landmarkCoordinator.selectMode(requested, selectedPlace);
        if (result.getState() == AppResult.State.SUCCESS && result.hasData()) {
            viewMode = result.getData().activeMode;
            Toast.makeText(requireContext(), result.getData().summaryIndonesian, Toast.LENGTH_SHORT).show();
            if (mapLibreMap != null) {
                double targetTilt = viewMode == LandmarkModeCoordinator.ViewMode.MAP_2D_TILT ? 35.0 : 0.0;
                CameraPosition pos = new CameraPosition.Builder(mapLibreMap.getCameraPosition())
                        .tilt(targetTilt)
                        .build();
                mapLibreMap.animateCamera(CameraUpdateFactory.newCameraPosition(pos));
            }
        } else {
            viewMode = LandmarkModeCoordinator.ViewMode.MAP_2D_TILT;
            Toast.makeText(requireContext(), result.getUserRecoveryMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void resetNorthOrientation() {
        if (mapLibreMap != null) {
            CameraPosition pos = new CameraPosition.Builder(mapLibreMap.getCameraPosition())
                    .bearing(0.0)
                    .build();
            mapLibreMap.animateCamera(CameraUpdateFactory.newCameraPosition(pos));
        }
    }

    private void centerOnUserOrFallback() {
        if (mapLibreMap == null) {
            return;
        }
        if (latestSensorDiag != null && latestSensorDiag.latitude != null && latestSensorDiag.longitude != null) {
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(latestSensorDiag.latitude, latestSensorDiag.longitude), 15.0));
        } else {
            Toast.makeText(requireContext(),
                    latestSensorDiag != null ? latestSensorDiag.gpsLabelIndonesian : "Lokasi belum tersedia",
                    Toast.LENGTH_SHORT).show();
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(AppConfig.SURABAYA, 12.0));
        }
    }

    private void refreshSearchResults() {
        Double uLat = latestSensorDiag != null ? latestSensorDiag.latitude : null;
        Double uLng = latestSensorDiag != null ? latestSensorDiag.longitude : null;
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> res =
                searchEngine.search(currentQuery, selectedCategory, uLat, uLng);
        JulangTokens tokens = resolveTokens();
        AccessibilityEffectApplier.AppliedProfile profile = resolveAppliedProfile();

        if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
            stateView.setVisibility(View.GONE);
            accessibleList.setVisibility(View.VISIBLE);
            listAdapter.submitPlaces(res.getData().hits, tokens, profile);
        } else {
            accessibleList.setVisibility(View.GONE);
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(res.getState(), res.getUserRecoveryMessage(), null);
        }
    }

    private void updatePanelVisibility() {
        accessiblePanel.setVisibility(listPanelOpen ? View.VISIBLE : View.GONE);
    }

    private void loadHeaderWeatherSummary() {
        double lat = selectedPlace != null && selectedPlace.hasCoordinates()
                ? selectedPlace.getLatitude()
                : (latestSensorDiag != null && latestSensorDiag.latitude != null
                ? latestSensorDiag.latitude : AppConfig.SURABAYA.getLatitude());
        double lng = selectedPlace != null && selectedPlace.hasCoordinates()
                ? selectedPlace.getLongitude()
                : (latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : AppConfig.SURABAYA.getLongitude());
        String label = selectedPlace != null ? selectedPlace.getDisplayName() : "Sekitar";

        executor.execute(() -> {
            AppResult<WeatherBundle> result = weatherCoordinator.fetchWeather(lat, lng, label, false);
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (result.hasData()) {
                    WeatherBundle b = result.getData();
                    WmoWeatherCatalog.Entry entry =
                            WmoWeatherCatalog.lookup(b.observation.getWeatherCode());
                    String temp = b.observation.getTemperatureCelsius() == null
                            ? "—" : String.format(Locale.US, "%.0f°C", b.observation.getTemperatureCelsius());
                    weatherPill.setText(getString(R.string.rw_map_weather_pill_fmt, entry.label, temp));
                } else {
                    weatherPill.setText(R.string.rw_map_weather_offline);
                }
            });
        });
    }

    @Override
    public void onMapReady(@NonNull MapLibreMap mapLibreMap) {
        this.mapLibreMap = mapLibreMap;
        mapLibreMap.getUiSettings().setCompassEnabled(false);
        mapLibreMap.getUiSettings().setAttributionEnabled(false);
        mapLibreMap.getUiSettings().setLogoEnabled(false);
        applyMapStyle();
        if (pendingPlaceId != null) {
            PlaceRef target = searchEngine.search("", null, null, null).hasData()
                    ? findPlaceById(pendingPlaceId) : null;
            if (target != null && target.hasCoordinates()) {
                selectedPlace = target;
                mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                        new LatLng(target.getLatitude(), target.getLongitude()), 14.5));
            }
            pendingPlaceId = null;
        } else {
            mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                    AppConfig.INDONESIA, AppConfig.INDONESIA_ZOOM));
        }
    }

    private PlaceRef findPlaceById(String id) {
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> all = searchEngine.search("", null, null, null);
        if (!all.hasData()) {
            return null;
        }
        for (CanonicalPlaceSearchEngine.SearchHit hit : all.getData().hits) {
            if (id.equals(hit.place.getPlaceId())) {
                return hit.place;
            }
        }
        return null;
    }

    private void applyMapStyle() {
        if (mapLibreMap == null) {
            return;
        }
        MapStyleSpec spec = MapStyleResolver.resolve(prefsStore.snapshot(), isSystemNight());
        if (loadedStyleUrl.equals(spec.styleUrl) && currentStyle != null) {
            applySimplifiedLayers(currentStyle, spec);
            return;
        }
        loadedStyleUrl = spec.styleUrl;
        mapLibreMap.setStyle(new Style.Builder().fromUri(spec.styleUrl), style -> {
            currentStyle = style;
            applySimplifiedLayers(style, spec);
            if (currentRoute != null) {
                renderRouteOnMap(currentRoute);
            }
        });
    }

    private void applySimplifiedLayers(Style style, MapStyleSpec spec) {
        String visibility = spec.simplifiedClutter ? Property.NONE : Property.VISIBLE;
        for (Layer layer : style.getLayers()) {
            if (layer instanceof SymbolLayer && layer.getId().contains("poi")) {
                layer.setProperties(PropertyFactory.visibility(visibility));
            }
        }
    }

    private void renderRouteOnMap(RouteRef route) {
        if (currentStyle == null || route == null) {
            return;
        }
        List<Point> pts = new ArrayList<>(route.getGeometry().size());
        for (RouteRef.LatLngPoint p : route.getGeometry()) {
            pts.add(Point.fromLngLat(p.longitude, p.latitude));
        }
        Feature feature = Feature.fromGeometry(LineString.fromLngLats(pts));
        GeoJsonSource existing = currentStyle.getSourceAs(ROUTE_SOURCE);
        if (existing == null) {
            currentStyle.addSource(new GeoJsonSource(ROUTE_SOURCE, feature));
            MapStyleSpec spec = MapStyleResolver.resolve(prefsStore.snapshot(), isSystemNight());
            LineLayer casing = new LineLayer(ROUTE_CASING, ROUTE_SOURCE).withProperties(
                    PropertyFactory.lineColor(spec.routeCasingColor),
                    PropertyFactory.lineWidth(9f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND));
            LineLayer mainLine = new LineLayer(ROUTE_MAIN, ROUTE_SOURCE).withProperties(
                    PropertyFactory.lineColor(spec.routeLineColor),
                    PropertyFactory.lineWidth(5f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND));
            currentStyle.addLayer(casing);
            currentStyle.addLayer(mainLine);
        } else {
            existing.setGeoJson(feature);
        }
    }

    private void applyCurrentThemeAndAccessibility() {
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(snap, 1.0f);
        int minPx = dp(profile.minTouchTargetDp);

        styleCard(weatherPill, tokens);
        styleCard(sensorBadge, tokens);
        styleCard(navHud, tokens);
        styleCard(accessiblePanel, tokens);
        styleCard(searchBox, tokens);
        styleCard(modeBtn, tokens);
        styleCard(listToggleBtn, tokens);
        styleCard(compassBtn, tokens);
        styleCard(myLocationBtn, tokens);

        weatherPill.setMinimumHeight(minPx);
        sensorBadge.setMinimumHeight(minPx);
        searchBox.setMinimumHeight(minPx);
        setSquareTarget(modeBtn, minPx);
        setSquareTarget(listToggleBtn, minPx);
        setSquareTarget(compassBtn, minPx);
        setSquareTarget(myLocationBtn, minPx);

        modeBtn.setColorFilter(tokens.ink);
        listToggleBtn.setColorFilter(tokens.ink);
        compassBtn.setColorFilter(tokens.ink);
        myLocationBtn.setColorFilter(tokens.primary);

        weatherPill.setTextColor(tokens.ink);
        sensorBadge.setTextColor(tokens.ink);
        navInstructionTv.setTextColor(tokens.ink);
        navMetaTv.setTextColor(tokens.inkMuted);
        navSpeedTv.setTextColor(tokens.inkMuted);
        panelTitleTv.setTextColor(tokens.ink);
        routeSummaryTv.setTextColor(tokens.ink);
        searchInput.setTextColor(tokens.ink);
        searchInput.setHintTextColor(tokens.inkMuted);
        attributionTv.setTextColor(tokens.ink);
        attributionTv.setBackgroundColor(tokens.surface);

        navInstructionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * profile.fontScaleMultiplier);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        aiCompanionBtn.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        startNavBtn.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        cancelNavBtn.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        stopNavBtn.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        stateView.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        bottomNav.applyTokens(tokens, profile.fontScaleMultiplier, profile.soundAllowed);

        // Apply handedness to bottom tool bar ([MAP003])
        toolZone.removeAllViews();
        if (profile.primaryControlGravity == Gravity.START) {
            toolZone.addView(myLocationBtn);
            toolZone.addView(compassBtn);
            toolZone.addView(listToggleBtn);
            toolZone.addView(modeBtn);
            toolZone.addView(aiCompanionBtn);
        } else {
            toolZone.addView(aiCompanionBtn);
            toolZone.addView(modeBtn);
            toolZone.addView(listToggleBtn);
            toolZone.addView(compassBtn);
            toolZone.addView(myLocationBtn);
        }

        updateMascotVisibility();
        applyMapStyle();
    }

    private void updateMascotVisibility() {
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        boolean suppressed = navController.shouldSuppressDecorativeMascot() || !snap.mascotFloatingEnabled;
        aiCompanionBtn.setVisibility(suppressed ? View.GONE : View.VISIBLE);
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

    private void setSquareTarget(View view, int sizePx) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        lp.width = sizePx;
        lp.height = sizePx;
        view.setLayoutParams(lp);
    }

    private JulangTokens resolveTokens() {
        return JulangThemeResolver.resolve(requireContext(), prefsStore.snapshot());
    }

    private AccessibilityEffectApplier.AppliedProfile resolveAppliedProfile() {
        return AccessibilityEffectApplier.compute(prefsStore.snapshot(), 1.0f);
    }

    private boolean isSystemNight() {
        int mask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    private int dp(int dpValue) {
        return Math.round(dpValue * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onSensorChanged(SensorSnapshot snapshot) {
        if (!isAdded() || sensorController == null || sensorAdapter == null) {
            return;
        }
        latestSensorDiag = sensorController.evaluate(sensorAdapter.toRawReading(snapshot));
        sensorBadge.setText(latestSensorDiag.compassLabelIndonesian);
        if (navController.shouldSuppressDecorativeMascot()
                && latestSensorDiag.latitude != null
                && latestSensorDiag.longitude != null) {
            applyNavigationTick(navController.onPositionUpdate(
                    latestSensorDiag.latitude,
                    latestSensorDiag.longitude,
                    prefsStore.snapshot()));
        }
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        if (isAdded()) {
            applyCurrentThemeAndAccessibility();
            refreshSearchResults();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (mapView != null) {
            mapView.onStart();
        }
        if (prefsStore != null) {
            prefsStore.addObserver(this);
        }
        if (sensorController != null && sensorHub != null) {
            sensorController.onStart();
            sensorHub.addListener(this);
        }
        loadHeaderWeatherSummary();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
    }

    @Override
    public void onPause() {
        if (mapView != null) {
            mapView.onPause();
        }
        super.onPause();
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
        if (mapView != null) {
            mapView.onStop();
        }
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) {
            mapView.onSaveInstanceState(outState);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) {
            mapView.onLowMemory();
        }
    }

    @Override
    public void onDestroyView() {
        executor.shutdownNow();
        if (mapView != null) {
            mapView.onDestroy();
            mapView = null;
        }
        super.onDestroyView();
    }
}
