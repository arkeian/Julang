package com.example.julang.rework.map;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.graphics.PointF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AppConfig;
import com.example.julang.data.AppPrefs;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.HttpFetcher;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.design.JulangBottomNavShellView;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangFilterChip;
import com.example.julang.rework.design.JulangOfflineOverlayView;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.discover.DiscoveryHost;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.JulangCompanionController;
import com.example.julang.rework.mascot.CompanionSnippetCatalog;
import com.example.julang.rework.sensors.ConnectivityMonitor;
import com.example.julang.rework.sensors.JulangVoiceSearchHelper;
import com.example.julang.rework.sensors.StepActivityTracker;
import com.example.julang.rework.settings.SystemAccessibilitySnapshot;
import com.example.julang.rework.mascot.MascotAnimationState;
import com.example.julang.rework.sensors.AndroidSensorHubAdapter;
import com.example.julang.rework.sensors.SensorDiagnosticsController;
import com.example.julang.rework.sensors.SensorState;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.settings.SystemDiagnosticsAdapter;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;
import com.example.julang.rework.weather.LocationNameResolver;
import com.example.julang.rework.weather.WeatherBundle;
import com.example.julang.rework.weather.WeatherCacheStore;
import com.example.julang.rework.weather.WeatherIconResolver;
import com.example.julang.rework.weather.WeatherServiceCoordinator;
import com.example.julang.rework.weather.WmoWeatherCatalog;
import com.example.julang.sensor.LocationTracker;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.util.UiUtils;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.OnMapReadyCallback;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.BackgroundLayer;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.FillExtrusionLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.RasterLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.android.style.sources.RasterSource;
import org.maplibre.android.style.sources.TileSet;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Consumer-grade MapLibre 3D heritage map featuring baked-in multi-tier landmark extrusions,
 * interactive cultural site pins, Google Maps-inspired preview sheet, OSRM routing, and TTS voice guidance.
 */
public class ReworkMapFragment extends Fragment implements
        OnMapReadyCallback,
        SensorHub.Listener,
        PreferencesContract.PreferenceObserver {

    public static final String ARG_DEEP_LINK = "rw_map_deep_link";
    public static final String ARG_SHOW_BOTTOM_NAV = "rw_map_show_bottom_nav";
    public static final String ARG_AUTO_ROUTE = "rw_map_auto_route";
    public static final String ARG_FOCUS_3D = "rw_map_focus_3d";

    private static final String ROUTE_SOURCE = "rw_map_route_source";
    private static final String ROUTE_CASING = "rw_map_route_casing";
    private static final String ROUTE_MAIN = "rw_map_route_main";
    private static final String ROUTE_STOPS_SOURCE = "rw_map_route_stops_source";
    private static final String ROUTE_STOPS_CIRCLES = "rw_map_route_stops_circles";
    private static final String ROUTE_STOPS_LABELS = "rw_map_route_stops_labels";
    private static final String PLACES_SOURCE = "rw_places_src";
    private static final String PLACES_CIRCLES = "rw_places_circles";
    private static final String PLACES_LABELS = "rw_places_labels";
    private static final String USER_LOCATION_SOURCE = "rw_user_location_source";
    private static final String USER_LOCATION_ACCURACY = "rw_user_location_accuracy";
    private static final String USER_LOCATION_DOT = "rw_user_location_dot";
    private static final String USER_LOCATION_COLOR = "#1A73E8";
    private static final String BASE_RASTER_SOURCE = "rw_map_base_raster_source";
    private static final String BASE_RASTER_LAYER = "rw_map_base_raster_layer";
    private static final String PREF_MAP_BASE_MODE = "rw_map_base_mode";

    private static final LatLng DEFAULT_WEATHER_LOCATION = new LatLng(-7.7956, 110.3695);
    private static final double DEFAULT_MAP_ZOOM = 5.4;
    private static final long AFK_TIMEOUT_MS = 14_000L;
    private static final int MAX_ROUTE_STOPS = 8;

    private ExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable afkRunnable = this::onAfkTimeout;
    private final Runnable hideTipRunnable = this::hideCompanionTip;

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style currentStyle;
    private String loadedStyleUrl = "";
    private int styleGeneration = 0;

    private JulangPreferencesStore prefsStore;
    private CultureRepository cultureRepo;
    private CanonicalPlaceSearchEngine searchEngine;
    private LocationSearchService locationSearchService;
    private RoutePlannerService routePlanner;
    private final NavigationSessionController navController = new NavigationSessionController();
    private WeatherServiceCoordinator weatherCoordinator;
    private SensorHub sensorHub;
    private AndroidSensorHubAdapter sensorAdapter;
    private SensorDiagnosticsController sensorController;
    private SensorState.DiagnosticSnapshot latestSensorDiag;

    private TextToSpeech tts;
    private boolean ttsReady;
    private JulangVoiceSearchHelper voiceHelper;
    private ConnectivityMonitor connectivityMonitor;
    private StepActivityTracker stepTracker;
    private final JulangCompanionController companionController = new JulangCompanionController();
    private boolean companionDialogOpen;
    private boolean keyboardVisible;
    private boolean windowFocused = true;
    private int activeWalkSteps;
    private boolean hasWalkStepSample;

    private MapPlaceListAdapter listAdapter;
    private boolean mode3dEnabled = false;
    private MapBaseMode mapBaseMode = MapBaseMode.STANDARD;
    private MapBaseMode appliedMapBaseMode = MapBaseMode.STANDARD;
    private RouteRef.Profile selectedProfile = RouteRef.Profile.CAR;
    private String selectedCategory = "";
    private String currentQuery = "";
    private PlaceRef selectedPlace;
    private RouteRef currentRoute;
    private PlaceRef manualOrigin;
    private List<PlaceRef> restoredRouteStops;
    private List<PlaceRef> requestedRouteStops = new ArrayList<>();
    private RouteRef.LatLngPoint plannedOrigin;
    private boolean showingDirections;
    private boolean routeInFlight;
    private boolean resumeNavigationAfterPlan;
    private long lastRerouteAtMs;
    private List<RouteRef> routeAlternatives = new ArrayList<>();
    private PlaceCatalogSource placeCatalog;
    private View routeTools;
    private List<PlaceRef> displayedPlaces = new ArrayList<>();
    private final List<JulangFilterChip> categoryChipViews = new ArrayList<>();
    private final List<JulangFilterChip> landmark3dChipViews = new ArrayList<>();
    private final List<PlaceRef> routeStops = new ArrayList<>();
    private final List<CanonicalPlaceSearchEngine.SearchHit> remoteSearchHits = new ArrayList<>();
    private String remoteSearchQuery = "";
    private String remoteSearchInFlightQuery = "";
    private boolean remoteSearchInFlight;
    private int remoteSearchGeneration;
    private int routeRequestGeneration;
    private int weatherRequestGeneration;
    private Double renderedLocationLat;
    private Double renderedLocationLng;
    private Float renderedLocationAccuracy;
    private boolean listPanelOpen;
    private String pendingPlaceId;
    private boolean pendingAutoRoute;
    private String pendingFocus3dId;
    private ObjectAnimator weatherIconPulse;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<String> activityPermissionLauncher;
    private boolean pendingCenterOnUser;
    private boolean weatherLoadedWithUserFix;
    private boolean locationPromptRequestedThisSession;

    // Views
    private View weatherPill;
    private ImageView weatherIcon;
    private TextView weatherText;
    private View navHud;
    private TextView navInstructionTv;
    private TextView navMetaTv;
    private TextView navSpeedTv;
    private ImageButton voiceToggleBtn;
    private JulangTactileButton cancelNavBtn;
    private JulangTactileButton stopNavBtn;

    private View previewSheet;
    private ImageView previewPhoto;
    private TextView previewTitle;
    private TextView previewMeta;
    private TextView previewDesc;
    private ImageButton previewCloseBtn;
    private JulangTactileButton previewRouteBtn;
    private JulangTactileButton preview3dBtn;
    private JulangTactileButton previewDetailBtn;

    private View accessiblePanel;
    private TextView panelTitleTv;
    private ImageButton panelCloseBtn;
    private ChipGroup profileChips;
    private TextView routeSummaryTv;
    private JulangTactileButton startNavBtn;
    private JulangStateView stateView;
    private RecyclerView accessibleList;

    private LinearLayout utilityRow;
    private LinearLayout companionHost;
    private View companionOrb;
    private View companionRing;
    private TextView companionTip;
    private JulangMascotView mascotView;
    private LinearLayout toolZone;
    private LinearLayout toolsDrawer;
    private ImageButton toolsToggleBtn;
    private ImageButton mapStyleBtn;
    private ImageButton modeBtn;
    private ImageButton listToggleBtn;
    private ImageButton compassBtn;
    private ImageButton myLocationBtn;
    private boolean toolsExpanded;
    private LinearLayout categoryChips;
    private HorizontalScrollView switcher3dScroll;
    private LinearLayout switcher3dChips;
    private View searchBox;
    private EditText searchInput;
    private ImageButton searchClearBtn;
    private ImageButton searchMicBtn;
    private TextView attributionTv;
    private JulangBottomNavShellView bottomNav;
    private JulangOfflineOverlayView offlineOverlay;

    public static ReworkMapFragment newInstance(@Nullable String deepLinkUri, boolean showBottomNav) {
        ReworkMapFragment fragment = new ReworkMapFragment();
        Bundle args = new Bundle();
        if (deepLinkUri != null) {
            args.putString(ARG_DEEP_LINK, deepLinkUri);
        }
        args.putBoolean(ARG_SHOW_BOTTOM_NAV, showBottomNav);
        args.putBoolean(ARG_AUTO_ROUTE, deepLinkUri != null && deepLinkUri.contains("route=1"));
        fragment.setArguments(args);
        return fragment;
    }

    public static ReworkMapFragment newInstanceFor3d(@NonNull String placeId) {
        ReworkMapFragment fragment = new ReworkMapFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_SHOW_BOTTOM_NAV, false);
        args.putString(ARG_FOCUS_3D, placeId);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        voiceHelper = new JulangVoiceSearchHelper(this);
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                this::onLocationPermissionResult);
        activityPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted && getView() != null && navController.shouldSuppressDecorativeMascot()) {
                        startWalkingStepTracking();
                    }
                });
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
        restoreMapState(savedInstanceState);
        setupListeners();
        applyCurrentThemeAndAccessibility();
        refreshSearchResults();
        mapView.getMapAsync(this);
    }

    private void bindViews(View view) {
        weatherPill = view.findViewById(R.id.rw_map_weather_pill);
        routeTools = view.findViewById(R.id.rw_map_route_tools);
        view.findViewById(R.id.rw_map_edit_stops).setOnClickListener(v -> editRouteStops());
        view.findViewById(R.id.rw_map_alternatives).setOnClickListener(v -> showRouteAlternatives());
        view.findViewById(R.id.rw_map_directions).setOnClickListener(v -> { showingDirections = true; refreshSearchResults(); });
        view.findViewById(R.id.rw_map_add_stop).setOnClickListener(v -> { showingDirections = false; searchInput.setText(""); refreshSearchResults(); });
        weatherIcon = view.findViewById(R.id.rw_map_weather_icon);
        weatherText = view.findViewById(R.id.rw_map_weather_text);
        navHud = view.findViewById(R.id.rw_map_nav_hud);
        navInstructionTv = view.findViewById(R.id.rw_map_nav_instruction_tv);
        navMetaTv = view.findViewById(R.id.rw_map_nav_meta_tv);
        navSpeedTv = view.findViewById(R.id.rw_map_nav_speed_tv);
        voiceToggleBtn = view.findViewById(R.id.rw_map_btn_voice);
        cancelNavBtn = view.findViewById(R.id.rw_map_btn_cancel_nav);
        stopNavBtn = view.findViewById(R.id.rw_map_btn_stop_nav);

        previewSheet = view.findViewById(R.id.rw_map_preview_sheet);
        previewPhoto = view.findViewById(R.id.rw_map_preview_photo);
        previewPhoto.setClipToOutline(true);
        previewTitle = view.findViewById(R.id.rw_map_preview_title);
        previewMeta = view.findViewById(R.id.rw_map_preview_meta);
        previewDesc = view.findViewById(R.id.rw_map_preview_desc);
        previewCloseBtn = view.findViewById(R.id.rw_map_preview_close);
        previewRouteBtn = view.findViewById(R.id.rw_map_preview_route_btn);
        preview3dBtn = view.findViewById(R.id.rw_map_preview_3d_btn);
        previewDetailBtn = view.findViewById(R.id.rw_map_preview_detail_btn);

        accessiblePanel = view.findViewById(R.id.rw_map_accessible_panel);
        panelTitleTv = view.findViewById(R.id.rw_map_panel_title_tv);
        ViewCompat.setAccessibilityHeading(panelTitleTv, true);
        panelCloseBtn = view.findViewById(R.id.rw_map_panel_close_btn);
        profileChips = view.findViewById(R.id.rw_map_profile_chips);
        routeSummaryTv = view.findViewById(R.id.rw_map_route_summary_tv);
        startNavBtn = view.findViewById(R.id.rw_map_btn_start_nav);
        stateView = view.findViewById(R.id.rw_map_state_view);
        accessibleList = view.findViewById(R.id.rw_map_accessible_list);

        utilityRow = view.findViewById(R.id.rw_map_utility_row);
        companionHost = view.findViewById(R.id.rw_map_companion_host);
        companionOrb = view.findViewById(R.id.rw_map_companion_orb);
        companionRing = view.findViewById(R.id.rw_map_companion_ring);
        companionTip = view.findViewById(R.id.rw_map_companion_tip);
        mascotView = view.findViewById(R.id.rw_map_mascot);
        mascotView.setBustCropMode(true);
        mascotView.setBaselineLoopState(MascotAnimationState.IDLE);
        if (companionOrb != null) {
            companionOrb.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View target, Outline outline) {
                    outline.setOval(0, 0, target.getWidth(), target.getHeight());
                }
            });
            companionOrb.setClipToOutline(true);
        }
        toolZone = view.findViewById(R.id.rw_map_tool_zone);
        toolsDrawer = view.findViewById(R.id.rw_map_tools_drawer);
        toolsToggleBtn = view.findViewById(R.id.rw_map_btn_tools_toggle);
        mapStyleBtn = view.findViewById(R.id.rw_map_btn_style);
        modeBtn = view.findViewById(R.id.rw_map_btn_mode);
        listToggleBtn = view.findViewById(R.id.rw_map_btn_list_toggle);
        compassBtn = view.findViewById(R.id.rw_map_btn_compass);
        myLocationBtn = view.findViewById(R.id.rw_map_btn_my_location);
        categoryChips = view.findViewById(R.id.rw_map_category_chips);
        switcher3dScroll = view.findViewById(R.id.rw_map_3d_switcher);
        switcher3dChips = view.findViewById(R.id.rw_map_3d_chips);
        searchBox = view.findViewById(R.id.rw_map_search_box);
        searchInput = view.findViewById(R.id.rw_map_search_input);
        searchClearBtn = view.findViewById(R.id.rw_map_search_clear_btn);
        searchMicBtn = view.findViewById(R.id.rw_map_search_mic_btn);
        attributionTv = view.findViewById(R.id.rw_map_attribution_tv);
        bottomNav = view.findViewById(R.id.rw_map_bottom_nav);
        offlineOverlay = view.findViewById(R.id.rw_map_offline_overlay);
        offlineOverlay.setOnRetryListener(() -> {
            offlineOverlay.setVisibility(View.GONE);
            loadedStyleUrl = "";
            applyMapStyle();
            loadHeaderWeatherSummary();
        });
        mapView.addOnDidFailLoadingMapListener(err -> {
            if (isAdded() && !UiUtils.isOnline(requireContext()) && currentStyle == null) {
                offlineOverlay.setVisibility(View.VISIBLE);
            }
        });

        previewRouteBtn.setText(getString(R.string.rw_map_action_route));
        previewRouteBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        preview3dBtn.setText(getString(R.string.rw_map_action_3d));
        preview3dBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        previewDetailBtn.setText(getString(R.string.rw_map_action_detail));
        previewDetailBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);

        startNavBtn.setText(getString(R.string.rw_map_start_navigation));
        startNavBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        cancelNavBtn.setText(getString(R.string.rw_map_cancel_navigation));
        cancelNavBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        stopNavBtn.setText(getString(R.string.rw_map_stop_navigation));
        stopNavBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
    }

    private void initServices() {
        Context appCtx = requireContext().getApplicationContext();
        if (appCtx instanceof JulangApplication) {
            JulangApplication app = (JulangApplication) appCtx;
            prefsStore = app.getPreferencesStore();
            cultureRepo = app.getCultureRepository();
        } else {
            prefsStore = JulangPreferencesStore.create(appCtx, "guest_local");
            cultureRepo = new CultureRepository(appCtx);
        }

        LegacyCulturePlaceAdapter catalogAdapter = LegacyCulturePlaceAdapter.fromRepository(cultureRepo);
        placeCatalog = catalogAdapter;
        companionController.attachPreferencesStore(prefsStore);
        searchEngine = new CanonicalPlaceSearchEngine(catalogAdapter);
        locationSearchService = new LocationSearchService(
                HttpFetcher::getSync, System::currentTimeMillis);
        routePlanner = createRoutePlanner();
        SharedPreferences mapPrefs = appCtx.getSharedPreferences(AppConfig.PREFS, Context.MODE_PRIVATE);
        mapBaseMode = MapBaseMode.fromKey(
                mapPrefs.getString(PREF_MAP_BASE_MODE, MapBaseMode.STANDARD.key));
        appliedMapBaseMode = mapBaseMode;

        SharedPreferences weatherPrefs = appCtx.getSharedPreferences(AppConfig.WEATHER_CACHE, Context.MODE_PRIVATE);
        WeatherCacheStore cacheStore = new WeatherCacheStore(new WeatherCacheStore.KeyValueBackend() {
            @Override public String getString(String key, String def) { return weatherPrefs.getString(key, def); }
            @Override public long getLong(String key, long def) { return weatherPrefs.getLong(key, def); }
            @Override public void putString(String key, String val) { weatherPrefs.edit().putString(key, val).apply(); }
            @Override public void putLong(String key, long val) { weatherPrefs.edit().putLong(key, val).apply(); }
        });
        weatherCoordinator = createWeatherCoordinator(cacheStore);

        sensorHub = ((MainActivity) requireActivity()).getSensorHub();
        sensorAdapter = new AndroidSensorHubAdapter(appCtx, sensorHub, false);
        sensorController = new SensorDiagnosticsController(sensorAdapter, System::currentTimeMillis);
        latestSensorDiag = sensorController.getLatestSnapshot();

        ttsReady = false;
        tts = new TextToSpeech(appCtx, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int res = tts.setLanguage(new Locale("id", "ID"));
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });

        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, 1.0f);
        listAdapter = new MapPlaceListAdapter(tokens, profile, this::onPlaceChosenFromList);
        accessibleList.setLayoutManager(new LinearLayoutManager(requireContext()));
        accessibleList.setAdapter(listAdapter);

        populateCategoryChips(catalogAdapter);
        populate3dSwitcherChips(catalogAdapter);
    }

    protected RoutePlannerService createRoutePlanner() {
        return new RoutePlannerService(HttpFetcher::getSync, System::currentTimeMillis);
    }

    protected WeatherServiceCoordinator createWeatherCoordinator(WeatherCacheStore cache) {
        return new WeatherServiceCoordinator(HttpFetcher::getSync, cache, System::currentTimeMillis);
    }

    private void populate3dSwitcherChips(PlaceCatalogSource catalog) {
        switcher3dChips.removeAllViews();
        landmark3dChipViews.clear();
        JulangTokens tokens = resolveTokens();
        AccessibilityEffectApplier.AppliedProfile profile = resolveAppliedProfile();
        for (PlaceRef ref : catalog.listAll()) {
            if (!Nusantara3dLandmarksLayer.has3dModel(ref.getPlaceId())) {
                continue;
            }
            JulangFilterChip chip = new JulangFilterChip(requireContext());
            chip.setText(ref.getDisplayName());
            chip.setTag(ref.getPlaceId());
            chip.applyTokens(tokens, profile.fontScaleMultiplier);
            chip.setOnClickListener(v -> flyTo3dLandmark(ref));
            switcher3dChips.addView(chip);
            landmark3dChipViews.add(chip);
        }
    }

    private void sync3dSwitcherSelection(@Nullable String activePlaceId) {
        for (JulangFilterChip chip : landmark3dChipViews) {
            Object tag = chip.getTag();
            chip.setChipSelected(activePlaceId != null && activePlaceId.equals(tag));
        }
        switcher3dScroll.setVisibility(mode3dEnabled ? View.VISIBLE : View.GONE);
    }

    private void parseArgs() {
        Bundle args = getArguments();
        if (args == null) {
            return;
        }
        boolean showBottomNav = args.getBoolean(ARG_SHOW_BOTTOM_NAV, false);
        bottomNav.setVisibility(showBottomNav ? View.VISIBLE : View.GONE);
        if (showBottomNav) {
            bottomNav.selectTab(ReworkTab.MAP);
        }
        pendingAutoRoute = args.getBoolean(ARG_AUTO_ROUTE, false);
        pendingFocus3dId = args.getString(ARG_FOCUS_3D);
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
        categoryChipViews.clear();
        List<String> cats = new ArrayList<>();
        cats.add("");
        for (PlaceRef ref : catalog.listAll()) {
            if (!cats.contains(ref.getCategory())) {
                cats.add(ref.getCategory());
            }
        }
        JulangTokens tokens = resolveTokens();
        AccessibilityEffectApplier.AppliedProfile profile = resolveAppliedProfile();
        for (String cat : cats) {
            JulangFilterChip chip = new JulangFilterChip(requireContext());
            chip.setText(cat.isEmpty() ? getString(R.string.rw_map_category_all) : cat);
            if (!cat.isEmpty()) chip.setCategoryIcon(MapPlacePresentation.icon(cat), MapPlacePresentation.color(cat));
            chip.setChipSelected(cat.equals(selectedCategory));
            chip.applyTokens(tokens, profile.fontScaleMultiplier);
            chip.setOnClickListener(v -> {
                selectedCategory = cat;
                showingDirections = false;
                listPanelOpen = true;
                previewSheet.setVisibility(View.GONE);
                updatePanelVisibility();
                for (JulangFilterChip item : categoryChipViews) {
                    item.setChipSelected(item == chip);
                }
                refreshSearchResults();
            });
            categoryChips.addView(chip);
            categoryChipViews.add(chip);
        }
    }

    private void setupListeners() {
        profileChips.check(selectedProfile == RouteRef.Profile.FOOT ? R.id.rw_map_chip_foot
                : selectedProfile == RouteRef.Profile.MOTOR_CAR_APPROX ? R.id.rw_map_chip_motor : R.id.rw_map_chip_car);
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
            if (!routeStops.isEmpty()) {
                replanCurrentRoute();
            }
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString();
                showingDirections = false;
                searchClearBtn.setVisibility(currentQuery.trim().isEmpty() ? View.GONE : View.VISIBLE);
                String normalized = CanonicalPlaceSearchEngine.normalizeText(currentQuery);
                if (!normalized.equals(remoteSearchQuery)) {
                    remoteSearchHits.clear();
                    remoteSearchQuery = "";
                }
                if (!currentQuery.trim().isEmpty()) {
                    listPanelOpen = true;
                    previewSheet.setVisibility(View.GONE);
                    updatePanelVisibility();
                }
                refreshSearchResults();
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                listPanelOpen = true;
                previewSheet.setVisibility(View.GONE);
                updatePanelVisibility();
                refreshSearchResults();
                searchLocationsOnline(currentQuery);
                return true;
            }
            return false;
        });
        searchClearBtn.setOnClickListener(v -> {
            searchInput.setText("");
            remoteSearchHits.clear();
            remoteSearchQuery = "";
            remoteSearchInFlightQuery = "";
            remoteSearchGeneration++;
            remoteSearchInFlight = false;
            listPanelOpen = false;
            previewSheet.setVisibility(View.GONE);
            updatePanelVisibility();
            refreshSearchResults();
        });
        if (searchMicBtn != null) {
            searchMicBtn.setOnClickListener(v -> {
                if (voiceHelper != null) {
                    voiceHelper.startVoiceInput(text -> {
                        if (searchInput != null) {
                            searchInput.setText(text);
                            listPanelOpen = true;
                            previewSheet.setVisibility(View.GONE);
                            updatePanelVisibility();
                            refreshSearchResults();
                        }
                    });
                }
            });
        }
        companionOrb.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).open(DiscoveryHost.Action.AI, selectedPlace);
            }
        });
        companionOrb.setOnLongClickListener(v -> {
            showCompanionOptions();
            return true;
        });
        ViewCompat.setAccessibilityDelegate(companionOrb, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                    @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        companionTip.setOnClickListener(v -> hideCompanionTip());

        if (toolsToggleBtn != null) {
            toolsToggleBtn.setOnClickListener(v -> toggleMapToolsDrawer());
        }
        listToggleBtn.setOnClickListener(v -> {
            listPanelOpen = !listPanelOpen;
            if (listPanelOpen) {
                previewSheet.setVisibility(View.GONE);
                toolsExpanded = false;
                syncToolsDrawerState(false);
            }
            updatePanelVisibility();
        });
        panelCloseBtn.setOnClickListener(v -> {
            listPanelOpen = false;
            if (navController.getState() == NavigationSessionController.State.PREVIEW) {
                finishNavigationSession();
            } else {
                updatePanelVisibility();
            }
        });
        modeBtn.setOnClickListener(v -> toggle3dView());
        mapStyleBtn.setOnClickListener(v -> showMapStyleDialog());
        compassBtn.setOnClickListener(v -> resetNorthOrientation());
        myLocationBtn.setOnClickListener(v -> centerOnUserOrFallback());

        weatherPill.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).open(DiscoveryHost.Action.WEATHER, selectedPlace);
            } else {
                loadHeaderWeatherSummary();
            }
        });

        attributionTv.setOnClickListener(v -> showAttributionAndSensorDialog());

        previewCloseBtn.setOnClickListener(v -> {
            previewSheet.setVisibility(View.GONE);
            updatePanelVisibility();
            resetMapMascotState();
        });
        previewRouteBtn.setOnClickListener(v -> {
            if (selectedPlace != null) {
                requestRouteTo(selectedPlace);
            }
        });
        preview3dBtn.setOnClickListener(v -> {
            if (selectedPlace != null) {
                if ("borobudur".equals(selectedPlace.getPlaceId()) && getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).open(DiscoveryHost.Action.LANDMARK, selectedPlace);
                } else {
                    flyTo3dLandmark(selectedPlace);
                }
            }
        });
        previewDetailBtn.setOnClickListener(v -> {
            if (selectedPlace != null && getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openDeepLink(
                        ReworkDeepLink.toPlace(ReworkTab.DISCOVER, selectedPlace.getPlaceId()));
            }
        });

        voiceToggleBtn.setOnClickListener(v -> {
            boolean enabled = prefsStore.snapshot().routeAudioMode != PreferencesContract.RouteAudioMode.MUTE;
            prefsStore.setRouteAudioMode(enabled
                    ? PreferencesContract.RouteAudioMode.MUTE
                    : PreferencesContract.RouteAudioMode.FULL_GUIDANCE);
            JulangFeedback.showShort(this, getString(!enabled ? R.string.rw_map_voice_on : R.string.rw_map_voice_off));
        });

        startNavBtn.setOnClickListener(v -> beginNavigation());
        cancelNavBtn.setOnClickListener(v -> {
            currentRoute = null;
            if (stepTracker != null) stepTracker.stop();
            activeWalkSteps = 0;
            if (tts != null) tts.stop();
            applyNavigationTick(navController.cancelNavigation());
            resetMapMascotState();
        });
        stopNavBtn.setOnClickListener(v -> {
            currentRoute = null;
            if (stepTracker != null) stepTracker.stop();
            activeWalkSteps = 0;
            if (tts != null) tts.stop();
            applyNavigationTick(navController.stopNavigation());
            resetMapMascotState();
        });
    }

    private void onPlaceChosenFromList(CanonicalPlaceSearchEngine.SearchHit hit) {
        selectPlaceAndShowPreview(hit.place, false);
    }

    private void selectPlaceAndShowPreview(@NonNull PlaceRef place, boolean focus3d) {
        boolean changed = selectedPlace == null || !selectedPlace.getPlaceId().equals(place.getPlaceId());
        selectedPlace = place;
        if (changed) loadHeaderWeatherSummary();
        if (mapLibreMap != null && place.hasCoordinates()) {
            double zoom = focus3d ? 17.2 : 14.8;
            double tilt = (mode3dEnabled || focus3d) ? (focus3d ? 58.0 : 42.0) : 0.0;
            double bearing = focus3d ? 25.0 : mapLibreMap.getCameraPosition().bearing;
            mapLibreMap.animateCamera(CameraUpdateFactory.newCameraPosition(
                    new CameraPosition.Builder()
                            .target(new LatLng(place.getLatitude(), place.getLongitude()))
                            .zoom(zoom)
                            .tilt(tilt)
                            .bearing(bearing)
                            .build()));
        }
        renderPreviewSheet(place);
        renderPlaceMarkersOnMap();
    }

    private void renderPreviewSheet(@NonNull PlaceRef place) {
        listPanelOpen = false;
        previewSheet.setVisibility(View.VISIBLE);
        updatePanelVisibility();
        scheduleAfkReaction();
        if (mascotView != null) {
            mascotView.triggerExpressiveState(MascotAnimationState.AMAZED);
        }

        previewTitle.setText(place.getDisplayName());
        String region = place.getRegion();
        if (region == null) {
            region = "osm_nominatim".equals(place.getSourceNamespace())
                    ? "OpenStreetMap" : "Indonesia";
        }
        CulturePlace legacy = cultureRepo != null ? cultureRepo.byId(place.getPlaceId()) : null;
        String meta = place.getCategory() + " · " + region;
        previewMeta.setText(meta + " · " + getString(R.string.rw_map_ratings_unavailable));
        loadPlaceRating(place, meta);
        previewRouteBtn.setText(getString(currentRoute != null ? R.string.rw_map_add_stop : R.string.rw_map_action_route));
        if (legacy != null && legacy.shortDescription != null) {
            previewDesc.setText(legacy.shortDescription);
        } else if (legacy == null) {
            previewDesc.setText(R.string.rw_map_search_result_desc);
        } else {
            previewDesc.setText(getString(R.string.rw_map_place_item_cd));
        }

        int resId = 0;
        if (legacy != null && legacy.imageName != null) {
            resId = requireContext().getResources().getIdentifier(
                    legacy.imageName, "drawable", requireContext().getPackageName());
        }
        previewPhoto.setVisibility(resId != 0 ? View.VISIBLE : View.GONE);
        if (resId != 0) {
            previewPhoto.setImageResource(resId);
        }
        previewDetailBtn.setVisibility(legacy != null ? View.VISIBLE : View.GONE);
        preview3dBtn.setVisibility(Nusantara3dLandmarksLayer.has3dModel(place.getPlaceId())
                ? View.VISIBLE : View.GONE);
    }

    private void loadPlaceRating(PlaceRef place, String meta) {
        if (!(getActivity() instanceof DiscoveryHost)) return;
        com.example.julang.rework.reviews.PlacesClient client = ((DiscoveryHost) getActivity()).placesClient();
        if (client == null || "osm_nominatim".equals(place.getSourceNamespace())) return;
        String account = client.accountId();
        final View owner = getView();
        ensureExecutor().execute(() -> {
            AppResult<com.google.gson.JsonObject> result = client.reviews(place.getPlaceId(), null);
            mainHandler.post(() -> {
                if (getView() != owner || !isAdded() || selectedPlace != place
                        || !java.util.Objects.equals(account, client.accountId())) return;
                if (result.hasData()) {
                    com.google.gson.JsonObject aggregate = result.getData().getAsJsonObject("aggregate");
                    int count = aggregate.get("reviewCount").getAsInt();
                    String rating = count == 0 ? getString(R.string.rw_map_no_ratings)
                            : getString(R.string.rw_map_rating, aggregate.get("averageRating").getAsDouble(), count);
                    previewMeta.setText(meta + " · " + rating
                            + (result.getState() == AppResult.State.STALE ? " · " + getString(R.string.rw_reviews_cached) : ""));
                } else previewMeta.setText(meta + " · " + getString(R.string.rw_map_ratings_unavailable));
            });
        });
    }

    private void chooseRouteOrigin(List<PlaceRef> stops) {
        List<PlaceRef> choices = new ArrayList<>();
        for (PlaceRef p : placeCatalog.listAll()) if (p.hasCoordinates()) choices.add(p);
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = choices.get(i).getDisplayName() + " · " + choices.get(i).getRegion();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_map_choose_origin)
                .setItems(labels, (dialog, which) -> {
                    manualOrigin = choices.get(which);
                    planRouteToStops(stops, false);
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void editRouteStops() {
        if (routeStops.isEmpty() || routeInFlight) return;
        String[] labels = new String[routeStops.size() + 1];
        labels[0] = getString(R.string.rw_map_change_origin);
        for (int i = 0; i < routeStops.size(); i++) labels[i + 1] = (i + 1) + ". " + routeStops.get(i).getDisplayName();
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.rw_map_edit_stops)
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) { chooseRouteOrigin(new ArrayList<>(routeStops)); return; }
                    int index = which - 1;
                    String[] actions = {getString(R.string.rw_map_move_earlier), getString(R.string.rw_map_move_later), getString(R.string.rw_map_remove_stop)};
                    new MaterialAlertDialogBuilder(requireContext()).setTitle(routeStops.get(index).getDisplayName())
                            .setItems(actions, (d, action) -> {
                                List<PlaceRef> changed = new ArrayList<>(routeStops);
                                if (action == 0 && index > 0) java.util.Collections.swap(changed, index, index - 1);
                                else if (action == 1 && index + 1 < changed.size()) java.util.Collections.swap(changed, index, index + 1);
                                else if (action == 2) changed.remove(index);
                                else return;
                                if (changed.isEmpty()) finishNavigationSession();
                                else planRouteToStops(changed, false);
                            }).show();
                }).show();
    }

    private void renderRouteSummary() {
        if (currentRoute == null) return;
        String summary = MapGeoMath.formatDistanceIndonesian(currentRoute.getDistanceMeters())
                + " · " + MapGeoMath.formatDurationIndonesian(currentRoute.getEtaSeconds());
        if (routeStops.size() > 1) summary += " · " + getString(R.string.rw_map_route_stop_count, routeStops.size());
        summary += "\n" + getString(R.string.rw_map_route_from,
                manualOrigin == null ? getString(R.string.rw_map_current_location) : manualOrigin.getDisplayName());
        routeSummaryTv.setText(summary + "\n" + currentRoute.getUncertaintyNote());
    }

    private void showRouteAlternatives() {
        if (currentRoute == null || routeInFlight) return;
        List<RouteRef> choices = new ArrayList<>();
        choices.add(currentRoute);
        choices.addAll(routeAlternatives);
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = MapGeoMath.formatDistanceIndonesian(choices.get(i).getDistanceMeters())
                + " · " + MapGeoMath.formatDurationIndonesian(choices.get(i).getEtaSeconds());
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.rw_map_alternatives)
                .setSingleChoiceItems(labels, 0, (dialog, which) -> {
                    currentRoute = choices.remove(which);
                    routeAlternatives = choices;
                    showingDirections = true;
                    if (tts != null) tts.stop();
                    if (stepTracker != null) stepTracker.stop();
                    applyNavigationTick(navController.startPreview(currentRoute));
                    renderRouteOnMap(currentRoute);
                    fitRouteCamera();
                    renderRouteSummary();
                    refreshSearchResults();
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void flyTo3dLandmark(@NonNull PlaceRef place) {
        if (mapBaseMode != MapBaseMode.STANDARD) {
            setMapBaseMode(MapBaseMode.STANDARD);
        }
        mode3dEnabled = true;
        Nusantara3dLandmarksLayer.setVisible(currentStyle, true);
        sync3dSwitcherSelection(place.getPlaceId());
        modeBtn.setColorFilter(resolveTokens().primary);
        selectPlaceAndShowPreview(place, true);
        JulangFeedback.showShort(this, getString(R.string.rw_map_mode_3d_on));
    }

    private ExecutorService ensureExecutor() {
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            executor = Executors.newFixedThreadPool(2);
        }
        return executor;
    }

    private void requestRouteTo(PlaceRef destination) {
        if (destination == null || !destination.hasCoordinates()) {
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(AppResult.State.EMPTY,
                    "Koordinat tempat belum tersedia.", null);
            return;
        }

        List<PlaceRef> requestedStops = new ArrayList<>();
        boolean extendingRoute = currentRoute != null
                && navController.getState() == NavigationSessionController.State.PREVIEW
                && !routeStops.isEmpty();
        if (extendingRoute) {
            requestedStops.addAll(routeStops);
        }
        boolean alreadyIncluded = false;
        for (PlaceRef stop : requestedStops) {
            if (isSameDestination(stop, destination)) {
                alreadyIncluded = true;
                break;
            }
        }
        boolean appendingStop = !requestedStops.isEmpty() && !alreadyIncluded;
        if (requestedStops.isEmpty() || appendingStop) {
            requestedStops.add(destination);
        }
        if (requestedStops.size() > MAX_ROUTE_STOPS) {
            JulangFeedback.showShort(this, getString(
                    R.string.rw_map_route_stop_limit, MAX_ROUTE_STOPS));
            return;
        }
        planRouteToStops(requestedStops, appendingStop);
    }

    private void replanCurrentRoute() {
        if (routeStops.isEmpty()) {
            if (selectedPlace != null) {
                requestRouteTo(selectedPlace);
            }
            return;
        }
        retainUnvisitedStops();
        planRouteToStops(new ArrayList<>(routeStops), false);
    }

    private void retainUnvisitedStops() {
        if (!navController.shouldSuppressDecorativeMascot()) return;
        int completed = Math.min(navController.getCompletedStopCount(), Math.max(0, routeStops.size() - 1));
        if (completed > 0) routeStops.subList(0, completed).clear();
        plannedOrigin = null;
        routeAlternatives.clear();
    }

    private void planRouteToStops(List<PlaceRef> requestedStops, boolean appendingStop) {
        if (requestedStops == null || requestedStops.isEmpty()) {
            return;
        }
        PlaceRef destination = requestedStops.get(requestedStops.size() - 1);
        boolean freshFix = latestSensorDiag != null && latestSensorDiag.canStartNavigation();
        if (manualOrigin == null && !freshFix) {
            chooseRouteOrigin(requestedStops);
            return;
        }
        double originLat = manualOrigin != null ? manualOrigin.getLatitude() : latestSensorDiag.latitude;
        double originLng = manualOrigin != null ? manualOrigin.getLongitude() : latestSensorDiag.longitude;
        final RouteRef.LatLngPoint requestOrigin = new RouteRef.LatLngPoint(originLat, originLng);

        List<RouteRef.LatLngPoint> points = new ArrayList<>();
        points.add(new RouteRef.LatLngPoint(originLat, originLng));
        for (PlaceRef stop : requestedStops) {
            if (stop == null || !stop.hasCoordinates()) {
                stateView.setVisibility(View.VISIBLE);
                stateView.renderState(AppResult.State.EMPTY,
                        "Koordinat tempat belum tersedia.", null);
                return;
            }
            points.add(new RouteRef.LatLngPoint(stop.getLatitude(), stop.getLongitude()));
        }

        if (navController.shouldSuppressDecorativeMascot()) {
            if (tts != null) tts.stop();
            if (stepTracker != null) stepTracker.stop();
            applyNavigationTick(navController.startPreview(currentRoute));
        }
        previewSheet.setVisibility(View.GONE);
        listPanelOpen = true;
        showingDirections = true;
        routeInFlight = true;
        startNavBtn.setVisibility(View.GONE);
        accessibleList.setVisibility(View.GONE);
        updatePanelVisibility();
        stateView.setVisibility(View.VISIBLE);
        stateView.renderState(AppResult.State.LOADING, null, null);
        RouteRef.Profile profileToRun = selectedProfile;
        requestedRouteStops = new ArrayList<>(requestedStops);
        final int requestGeneration = ++routeRequestGeneration;
        ensureExecutor().execute(() -> {
            AppResult<OsrmRouteParser.RouteBundle> res = routePlanner.planRoute(profileToRun, points);
            mainHandler.post(() -> {
                if (!isAdded() || getView() == null || requestGeneration != routeRequestGeneration) {
                    return;
                }
                routeInFlight = false;
                if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
                    stateView.setVisibility(View.GONE);
                    plannedOrigin = requestOrigin;
                    routeAlternatives = new ArrayList<>(res.getData().alternatives);
                    routeStops.clear();
                    routeStops.addAll(requestedStops);
                    currentRoute = res.getData().primaryRoute;
                    if (mascotView != null) {
                        mascotView.setBaselineLoopState(MascotAnimationState.SCOUTING_BINOCULARS);
                    }
                    mainHandler.removeCallbacks(afkRunnable);
                    renderRouteOnMap(currentRoute);
                    fitRouteCamera();
                    renderRouteStopMarkersOnMap(routeStops);
                    renderUserLocationOnMap();
                    renderRouteSummary();
                    routeSummaryTv.setVisibility(View.VISIBLE);
                    startNavBtn.setVisibility(View.VISIBLE);
                    panelTitleTv.setText(getString(R.string.rw_map_route_panel_title));
                    applyNavigationTick(navController.startPreview(currentRoute));
                    listAdapter.submitManeuvers(
                            currentRoute.getManeuvers(),
                            resolveTokens(),
                            resolveAppliedProfile());
                    accessibleList.setVisibility(View.VISIBLE);
                    routeTools.setVisibility(View.VISIBLE);
                    if (resumeNavigationAfterPlan) {
                        resumeNavigationAfterPlan = false;
                        beginNavigation();
                    }
                    if (appendingStop) {
                        JulangFeedback.showShort(this, getString(
                                R.string.rw_map_route_stop_added, destination.getDisplayName()));
                    }
                } else {
                    resumeNavigationAfterPlan = false;
                    if (navController.shouldSuppressDecorativeMascot()) {
                        if (tts != null) tts.stop();
                        if (stepTracker != null) stepTracker.stop();
                        applyNavigationTick(navController.startPreview(currentRoute));
                    }
                    startNavBtn.setVisibility(View.GONE);
                    stateView.setVisibility(View.VISIBLE);
                    stateView.renderState(res.getState(), res.getUserRecoveryMessage(),
                            v -> planRouteToStops(requestedStops, appendingStop));
                }
            });
        });
    }

    private static boolean isSameDestination(PlaceRef first, PlaceRef second) {
        if (first == null || second == null) {
            return false;
        }
        if (first.getPlaceId().equals(second.getPlaceId())) {
            return true;
        }
        if (!first.hasCoordinates() || !second.hasCoordinates()) {
            return false;
        }
        return CanonicalPlaceSearchEngine.normalizeText(first.getDisplayName())
                .equals(CanonicalPlaceSearchEngine.normalizeText(second.getDisplayName()))
                && MapGeoMath.distanceMeters(
                first.getLatitude(), first.getLongitude(),
                second.getLatitude(), second.getLongitude()) < 60.0;
    }

    private void beginNavigation() {
        if (currentRoute == null) {
            return;
        }
        if (sensorHub != null && sensorAdapter != null) {
            sensorHub.refreshLocationState();
            latestSensorDiag = sensorController.evaluate(sensorAdapter.toRawReading(sensorHub.getSnapshot()));
        }
        if (latestSensorDiag == null || !latestSensorDiag.canStartNavigation()) {
            JulangFeedback.showError(this, getString(R.string.rw_map_navigation_location_required));
            if (!LocationTracker.hasFinePermission(requireContext())) {
                if (AppPrefs.wasLocationAsked(requireContext())
                        && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.rw_map_precise_location_title)
                            .setMessage(R.string.rw_map_navigation_location_required)
                            .setPositiveButton(R.string.rw_map_open_app_settings,
                                    (dialog, which) -> SystemDiagnosticsAdapter.openSystemAppSettings(requireContext()))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                } else {
                    launchLocationPermissionPrompt();
                }
            }
            else if (!LocationTracker.isGpsEnabled(requireContext())) showEnableDeviceLocationDialog();
            return;
        }
        if (routeInFlight) return;
        if (plannedOrigin == null || manualOrigin != null || MapGeoMath.distanceMeters(
                latestSensorDiag.latitude, latestSensorDiag.longitude,
                plannedOrigin.latitude, plannedOrigin.longitude) > 150) {
            manualOrigin = null;
            resumeNavigationAfterPlan = true;
            replanCurrentRoute();
            return;
        }
        if (stepTracker != null) stepTracker.stop();
        activeWalkSteps = 0;
        hasWalkStepSample = false;
        startWalkingStepTracking();
        NavigationSessionController.NavigationTick tick =
                navController.startNavigation(currentRoute, prefsStore.snapshot());
        applyNavigationTick(tick);
        listPanelOpen = false;
        previewSheet.setVisibility(View.GONE);
        updatePanelVisibility();
        if (currentRoute.getProfile() == RouteRef.Profile.FOOT && stepTracker != null
                && stepTracker.isHardwareAvailable() && !stepTracker.hasPermission()
                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION);
        }
    }

    private void startWalkingStepTracking() {
        if (currentRoute != null && currentRoute.getProfile() == RouteRef.Profile.FOOT) {
            if (stepTracker == null) {
                stepTracker = new StepActivityTracker(requireContext());
            }
            final int previousSteps = activeWalkSteps;
            stepTracker.start(steps -> {
                activeWalkSteps = previousSteps + steps;
                hasWalkStepSample = true;
                if (isAdded() && navSpeedTv != null && navController.shouldSuppressDecorativeMascot()) {
                    renderNavigationProgress();
                }
            });
        } else if (stepTracker != null) {
            stepTracker.stop();
        }
    }

    private void applyNavigationTick(NavigationSessionController.NavigationTick tick) {
        if (tick == null) {
            return;
        }
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        if (tick.hapticPulse && snap.hapticsEnabled && getView() != null) {
            getView().performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        if (tick.state == NavigationSessionController.State.ARRIVED) {
            JulangFeedback.showSuccess(this, tick.statusMessage);
            finishNavigationSession();
            speakNavigationTick(tick);
            return;
        }
        speakNavigationTick(tick);
        if (tick.state == NavigationSessionController.State.CANCELED
                || tick.state == NavigationSessionController.State.IDLE) {
            finishNavigationSession();
            return;
        }
        boolean activeOrOffRoute = navController.shouldSuppressDecorativeMascot();
        renderCompanionState();
        navHud.setVisibility(activeOrOffRoute ? View.VISIBLE : View.GONE);
        navInstructionTv.setText(tick.statusMessage);
        if (!Double.isNaN(tick.distanceToDestinationMeters)) {
            navMetaTv.setText(String.format(new Locale("id", "ID"), "Jarak lurus ke tujuan: %s",
                    MapGeoMath.formatDistanceIndonesian(tick.distanceToDestinationMeters)));
        }
        navSpeedTv.setVisibility(activeOrOffRoute ? View.VISIBLE : View.GONE);
        renderNavigationProgress();
    }

    private void speakNavigationTick(NavigationSessionController.NavigationTick tick) {
        if (prefsStore.snapshot().routeAudioMode != PreferencesContract.RouteAudioMode.MUTE
                && ttsReady && tts != null && tick.audioCueLevel != NavigationSessionController.AudioCueLevel.NONE
                && tick.spokenPrompt != null) {
            tts.speak(tick.spokenPrompt, TextToSpeech.QUEUE_FLUSH, null, "rw_nav_step");
        }
    }

    private void renderNavigationProgress() {
        if (currentRoute != null && currentRoute.getProfile() == RouteRef.Profile.FOOT) {
            navSpeedTv.setText(hasWalkStepSample && stepTracker != null && stepTracker.hasPermission()
                    ? getString(R.string.rw_map_walk_steps, activeWalkSteps)
                    : getString(R.string.rw_map_walk_steps_unavailable));
        } else {
            navSpeedTv.setText(RoutePlannerService.formatSpeedLimitDisclosure(null));
        }
    }

    private void finishNavigationSession() {
        if (stepTracker != null) stepTracker.stop();
        activeWalkSteps = 0;
        hasWalkStepSample = false;
        if (tts != null) {
            tts.stop();
        }
        if (navController.getState() != NavigationSessionController.State.IDLE) {
            navController.stopNavigation();
        }
        routeRequestGeneration++;
        routeInFlight = false;
        resumeNavigationAfterPlan = false;
        showingDirections = false;
        manualOrigin = null;
        plannedOrigin = null;
        routeAlternatives.clear();
        routeTools.setVisibility(View.GONE);
        currentRoute = null;
        routeStops.clear();
        requestedRouteStops.clear();
        restoredRouteStops = null;
        removeRouteFromMap();
        selectedPlace = null;
        routeSummaryTv.setVisibility(View.GONE);
        startNavBtn.setVisibility(View.GONE);
        accessibleList.setVisibility(View.GONE);
        stateView.setVisibility(View.GONE);
        navHud.setVisibility(View.GONE);
        previewSheet.setVisibility(View.GONE);
        listPanelOpen = false;
        updatePanelVisibility();
        refreshSearchResults();
    }

    private void showMapStyleDialog() {
        String[] labels = new String[]{
                getString(R.string.rw_map_style_standard),
                getString(R.string.rw_map_style_terrain),
                getString(R.string.rw_map_style_satellite)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_map_style_title)
                .setSingleChoiceItems(labels, mapBaseMode.ordinal(), (dialog, which) -> {
                    dialog.dismiss();
                    MapBaseMode selected = MapBaseMode.values()[which];
                    if (selected != mapBaseMode) {
                        setMapBaseMode(selected);
                    }
                })
                .setNeutralButton(themeToggleLabel(), (dialog, which) -> toggleThemeFromMap())
                .show();
    }

    private String themeToggleLabel() {
        JulangTokens tokens = resolveTokens();
        boolean dark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        return getString(dark
                ? R.string.rw_map_theme_toggle_light
                : R.string.rw_map_theme_toggle_dark);
    }

    private void toggleThemeFromMap() {
        JulangTokens tokens = resolveTokens();
        boolean dark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        PreferencesContract.ThemeMode target = dark
                ? PreferencesContract.ThemeMode.LIGHT
                : PreferencesContract.ThemeMode.DARK;
        prefsStore.setThemeMode(target);
        JulangFeedback.showShort(this, getString(dark
                ? R.string.rw_map_theme_switched_light
                : R.string.rw_map_theme_switched_dark));
    }

    private void setMapBaseMode(MapBaseMode mode) {
        MapBaseMode next = mode == null ? MapBaseMode.STANDARD : mode;
        if (next == mapBaseMode && currentStyle != null) {
            return;
        }
        mapBaseMode = next;
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(AppConfig.PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(PREF_MAP_BASE_MODE, next.key).apply();
        attributionTv.setText(attributionResFor(next));
        applyMapStyle();
    }

    private int attributionResFor(MapBaseMode mode) {
        if (mode == MapBaseMode.TERRAIN) {
            return R.string.rw_map_attribution_terrain;
        }
        if (mode == MapBaseMode.SATELLITE_HYBRID) {
            return R.string.rw_map_attribution_satellite;
        }
        return R.string.rw_map_attribution;
    }

    private void toggle3dView() {
        if (mapBaseMode != MapBaseMode.STANDARD) {
            mode3dEnabled = true;
            setMapBaseMode(MapBaseMode.STANDARD);
            JulangFeedback.showShort(this, getString(R.string.rw_map_mode_3d_on));
            return;
        }
        mode3dEnabled = !mode3dEnabled;
        Nusantara3dLandmarksLayer.setVisible(currentStyle, mode3dEnabled);
        JulangTokens tokens = resolveTokens();
        modeBtn.setColorFilter(mode3dEnabled ? tokens.primary : tokens.ink);
        sync3dSwitcherSelection(selectedPlace != null ? selectedPlace.getPlaceId() : "borobudur");
        JulangFeedback.showShort(this, getString(
                mode3dEnabled ? R.string.rw_map_mode_3d_on : R.string.rw_map_mode_3d_off));

        if (mapLibreMap != null) {
            CameraPosition cur = mapLibreMap.getCameraPosition();
            CameraPosition.Builder next = new CameraPosition.Builder(cur)
                    .tilt(mode3dEnabled ? 55.0 : 0.0);
            if (mode3dEnabled && cur.zoom < 13.0) {
                PlaceRef focus = selectedPlace != null ? selectedPlace : findPlaceById("borobudur");
                if (focus != null && focus.hasCoordinates()) {
                    next.target(new LatLng(focus.getLatitude(), focus.getLongitude()))
                            .zoom(16.6)
                            .bearing(20.0);
                    renderPreviewSheet(focus);
                    selectedPlace = focus;
                    sync3dSwitcherSelection(focus.getPlaceId());
                }
            }
            mapLibreMap.animateCamera(CameraUpdateFactory.newCameraPosition(next.build()));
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

    private void onLocationPermissionResult(@NonNull java.util.Map<String, Boolean> result) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
        boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
        boolean granted = fine || coarse || LocationTracker.hasPermission(requireContext());
        if (granted) {
            if (sensorHub != null) {
                sensorHub.setLocationPermission(true);
                sensorHub.refreshLocationState();
            }
            if (sensorController != null && sensorAdapter != null && sensorHub != null) {
                latestSensorDiag = sensorController.evaluate(
                        sensorAdapter.toRawReading(sensorHub.getSnapshot()));
            }
            if (pendingCenterOnUser) {
                if (latestSensorDiag != null
                        && latestSensorDiag.latitude != null
                        && latestSensorDiag.longitude != null) {
                    pendingCenterOnUser = false;
                    if (mapLibreMap != null) {
                        mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                                new LatLng(latestSensorDiag.latitude, latestSensorDiag.longitude), 12.0));
                    }
                    renderUserLocationOnMap(true);
                    if (!weatherLoadedWithUserFix && selectedPlace == null) {
                        weatherLoadedWithUserFix = true;
                        loadHeaderWeatherSummary();
                    }
                } else if (!LocationTracker.isGpsEnabled(requireContext())) {
                    pendingCenterOnUser = false;
                    showEnableDeviceLocationDialog();
                } else {
                    JulangFeedback.showShort(this, "Mencari lokasi perangkat…");
                }
            }
        } else {
            boolean wasPending = pendingCenterOnUser;
            pendingCenterOnUser = false;
            if (sensorHub != null) {
                sensorHub.setLocationPermission(false);
            }
            if (wasPending) {
                showLocationPermissionSettingsDialog();
            }
        }
    }

    private void showLocationPermissionSettingsDialog() {
        if (!isAdded()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Izin Lokasi Diperlukan")
                .setMessage("Aktifkan izin lokasi di Setelan Aplikasi agar peta dapat menampilkan posisi Anda saat ini.")
                .setPositiveButton("Buka Setelan", (d, w) -> SystemDiagnosticsAdapter.openSystemAppSettings(requireContext()))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showEnableDeviceLocationDialog() {
        if (!isAdded()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Lokasi Perangkat Nonaktif")
                .setMessage("Nyalakan layanan lokasi di perangkat Anda agar posisi dapat terdeteksi.")
                .setPositiveButton("Buka Setelan Lokasi", (d, w) -> SystemDiagnosticsAdapter.openLocationSettings(requireContext()))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void launchLocationPermissionPrompt() {
        if (!isAdded() || locationPermissionLauncher == null) {
            return;
        }
        AppPrefs.setLocationAsked(requireContext(), true);
        locationPromptRequestedThisSession = true;
        locationPermissionLauncher.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    private void centerOnUserOrFallback() {
        if (mapLibreMap == null || !isAdded()) {
            return;
        }
        if (!LocationTracker.hasPermission(requireContext())) {
            pendingCenterOnUser = true;
            boolean askedBefore = AppPrefs.wasLocationAsked(requireContext());
            boolean canShowRationale =
                    shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                            || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (askedBefore && !canShowRationale && locationPromptRequestedThisSession) {
                pendingCenterOnUser = false;
                showLocationPermissionSettingsDialog();
                return;
            }
            launchLocationPermissionPrompt();
            return;
        }
        if (!LocationTracker.isGpsEnabled(requireContext())
                && (latestSensorDiag == null || latestSensorDiag.latitude == null)) {
            showEnableDeviceLocationDialog();
            return;
        }
        if (latestSensorDiag != null && latestSensorDiag.latitude != null && latestSensorDiag.longitude != null) {
            pendingCenterOnUser = false;
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(latestSensorDiag.latitude, latestSensorDiag.longitude), 15.0));
            renderUserLocationOnMap(true);
            if (sensorHub != null) {
                sensorHub.refreshLocationState();
            }
        } else {
            pendingCenterOnUser = true;
            if (sensorHub != null) {
                sensorHub.refreshLocationState();
            }
            JulangFeedback.showShort(this, "Mencari lokasi perangkat…");
        }
    }

    private void showAttributionAndSensorDialog() {
        String gps = latestSensorDiag != null ? latestSensorDiag.gpsLabelIndonesian : "GPS siap";
        String compass = latestSensorDiag != null ? latestSensorDiag.compassLabelIndonesian : "Kompas siap";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_map_attribution_title)
                .setMessage(getString(R.string.rw_map_attribution_body, gps, compass) + "\n\nOSRM · OpenStreetMap")
                .setNeutralButton(R.string.rw_map_fix_map, (dialog, which) -> startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.openstreetmap.org/fixthemap"))))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void refreshSearchResults() {
        Double uLat = latestSensorDiag != null ? latestSensorDiag.latitude : null;
        Double uLng = latestSensorDiag != null ? latestSensorDiag.longitude : null;
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> res =
                searchEngine.search(currentQuery, selectedCategory, uLat, uLng);
        JulangTokens tokens = resolveTokens();
        AccessibilityEffectApplier.AppliedProfile profile = resolveAppliedProfile();

        List<CanonicalPlaceSearchEngine.SearchHit> hits = new ArrayList<>();
        if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
            hits.addAll(res.getData().hits);
        }

        String normalizedQuery = CanonicalPlaceSearchEngine.normalizeText(currentQuery);
        if (!normalizedQuery.isEmpty() && normalizedQuery.equals(remoteSearchQuery)) {
            for (CanonicalPlaceSearchEngine.SearchHit remoteHit : remoteSearchHits) {
                if (!matchesCategoryFilter(remoteHit.place)) {
                    continue;
                }
                boolean duplicate = false;
                for (CanonicalPlaceSearchEngine.SearchHit existing : hits) {
                    if (isSameDestination(existing.place, remoteHit.place)) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    hits.add(remoteHit);
                }
            }
        }

        displayedPlaces = new ArrayList<>();
        for (CanonicalPlaceSearchEngine.SearchHit hit : hits) {
            displayedPlaces.add(hit.place);
        }

        if (showingDirections && currentRoute != null) {
            listAdapter.submitManeuvers(currentRoute.getManeuvers(), tokens, profile);
            panelTitleTv.setText(R.string.rw_map_route_panel_title);
            renderPlaceMarkersOnMap();
            return;
        }
        if (!hits.isEmpty()) {
            stateView.setVisibility(View.GONE);
            accessibleList.setVisibility(View.VISIBLE);
            listAdapter.submitPlaces(hits, tokens, profile);
        } else {
            accessibleList.setVisibility(View.GONE);
            stateView.setVisibility(View.VISIBLE);
            if (remoteSearchInFlight && normalizedQuery.equals(remoteSearchInFlightQuery)) {
                stateView.renderState(AppResult.State.LOADING,
                        getString(R.string.rw_map_search_loading), null);
            } else if (res.getState() == AppResult.State.EMPTY && !normalizedQuery.isEmpty()) {
                boolean remoteAttempted = normalizedQuery.equals(remoteSearchQuery);
                stateView.renderState(AppResult.State.EMPTY,
                        getString(remoteAttempted
                                ? R.string.rw_map_search_empty
                                : R.string.rw_map_search_submit_hint), null);
            } else {
                stateView.renderState(res.getState(), res.getUserRecoveryMessage(), null);
            }
        }
        String panelTitle = normalizedQuery.isEmpty()
                ? getString(R.string.rw_map_places_title)
                : getString(R.string.rw_map_search_results_title);
        panelTitleTv.setText(panelTitle);
        renderPlaceMarkersOnMap();
    }

    private boolean matchesCategoryFilter(PlaceRef place) {
        if (place == null) {
            return false;
        }
        return selectedCategory == null
                || selectedCategory.trim().isEmpty()
                || "Semua".equalsIgnoreCase(selectedCategory)
                || selectedCategory.equalsIgnoreCase(place.getCategory());
    }

    private void searchLocationsOnline(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.length() < 2) {
            return;
        }
        final String normalizedQuery = CanonicalPlaceSearchEngine.normalizeText(query);
        if (normalizedQuery.isEmpty() || normalizedQuery.equals(remoteSearchQuery)) {
            return;
        }
        if (remoteSearchInFlight && normalizedQuery.equals(remoteSearchInFlightQuery)) {
            return;
        }

        final int generation = ++remoteSearchGeneration;
        remoteSearchInFlight = true;
        remoteSearchInFlightQuery = normalizedQuery;
        refreshSearchResults();
        Double userLat = latestSensorDiag != null ? latestSensorDiag.latitude : null;
        Double userLng = latestSensorDiag != null ? latestSensorDiag.longitude : null;
        ensureExecutor().execute(() -> {
            AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> res =
                    locationSearchService.search(query, userLat, userLng);
            mainHandler.post(() -> {
                if (!isAdded() || getView() == null || generation != remoteSearchGeneration) {
                    return;
                }
                remoteSearchInFlight = false;
                remoteSearchInFlightQuery = "";
                if (res.hasData()) {
                    remoteSearchHits.clear();
                    remoteSearchHits.addAll(res.getData());
                    remoteSearchQuery = normalizedQuery;
                } else if (res.getState() == AppResult.State.EMPTY) {
                    remoteSearchHits.clear();
                    remoteSearchQuery = normalizedQuery;
                } else {
                    remoteSearchHits.clear();
                    remoteSearchQuery = "";
                    if (res.getState() == AppResult.State.OFFLINE) {
                        JulangFeedback.showShort(this,
                                getString(R.string.rw_map_search_offline));
                    }
                }
                refreshSearchResults();
            });
        });
    }

    private void updatePanelVisibility() {
        accessiblePanel.setVisibility(listPanelOpen ? View.VISIBLE : View.GONE);
        boolean sheetOpen = listPanelOpen || previewSheet.getVisibility() == View.VISIBLE;
        if (utilityRow != null) {
            utilityRow.setVisibility(sheetOpen ? View.GONE : View.VISIBLE);
        }
        renderCompanionState();
    }

    private void showCompanionTip(@NonNull CharSequence text) {
        if (companionTip == null || mascotView == null || utilityRow.getVisibility() != View.VISIBLE) {
            return;
        }
        if (!companionController.offerSnippet(new CompanionSnippetCatalog.ContextualSnippet(
                text.toString(), text.toString(), null))) return;
        renderCompanionState();
        mainHandler.removeCallbacks(hideTipRunnable);
        mainHandler.postDelayed(hideTipRunnable, 3500L);
    }

    private void onAfkTimeout() {
        if (isAdded() && mascotView != null && currentRoute == null && !listPanelOpen
                && previewSheet != null && previewSheet.getVisibility() != View.VISIBLE) {
            mascotView.setBaselineLoopState(MascotAnimationState.PLAYFUL_AFK);
        }
    }

    private void hideCompanionTip() {
        companionController.dismissSnippetOnly();
        if (isAdded() && companionTip != null) {
            companionTip.setVisibility(View.GONE);
        }
    }

    private void renderCompanionState() {
        if (companionOrb == null || companionTip == null || mascotView == null) return;
        boolean navigation = navController.shouldSuppressDecorativeMascot();
        companionController.setObstructionFlags(keyboardVisible, companionDialogOpen || !windowFocused, navigation);
        JulangCompanionController.UiState state = companionController.snapshotUiState();
        companionOrb.setVisibility(state.shortcutVisible ? View.VISIBLE : View.GONE);
        mascotView.setActiveNavigation(navigation);
        companionTip.setVisibility(state.snippetVisible ? View.VISIBLE : View.GONE);
        if (state.snippetVisible) companionTip.setText(state.snippetText);
    }

    public void onShellObstructionChanged(boolean keyboardVisible, boolean windowFocused) {
        this.keyboardVisible = keyboardVisible;
        this.windowFocused = windowFocused;
        renderCompanionState();
    }

    private void showCompanionOptions() {
        int move = companionController.snapshotUiState().edgePlacement == JulangCompanionController.EdgePlacement.BOTTOM_RIGHT
                ? R.string.rw_mascot_menu_move_left : R.string.rw_mascot_menu_move_right;
        CharSequence[] options = {getString(R.string.rw_mascot_menu_open_ai), getString(move),
                getString(R.string.rw_mascot_menu_mute), getString(R.string.rw_mascot_menu_dismiss),
                getString(R.string.rw_mascot_menu_disable)};
        companionDialogOpen = true;
        renderCompanionState();
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.rw_mascot_menu_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0 && getActivity() instanceof MainActivity)
                        ((MainActivity) getActivity()).open(DiscoveryHost.Action.AI, selectedPlace);
                    else if (which == 1) companionController.toggleLeftHandPlacement();
                    else if (which == 2) companionController.muteSnippets(true);
                    else if (which == 3) companionController.dismissForCurrentSession();
                    else if (which == 4) companionController.disableCompanionPermanently();
                }).setOnDismissListener(dialog -> {
                    companionDialogOpen = false;
                    renderCompanionState();
                }).show();
    }

    private void resetMapMascotState() {
        if (mascotView != null) {
            mascotView.setBaselineLoopState(currentRoute != null
                    ? MascotAnimationState.SCOUTING_BINOCULARS
                    : MascotAnimationState.IDLE);
        }
        scheduleAfkReaction();
    }

    private void scheduleAfkReaction() {
        mainHandler.removeCallbacks(afkRunnable);
        mainHandler.postDelayed(afkRunnable, AFK_TIMEOUT_MS);
    }

    private void loadHeaderWeatherSummary() {
        double lat = selectedPlace != null && selectedPlace.hasCoordinates()
                ? selectedPlace.getLatitude()
                : (latestSensorDiag != null && latestSensorDiag.latitude != null
                ? latestSensorDiag.latitude : DEFAULT_WEATHER_LOCATION.getLatitude());
        double lng = selectedPlace != null && selectedPlace.hasCoordinates()
                ? selectedPlace.getLongitude()
                : (latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : DEFAULT_WEATHER_LOCATION.getLongitude());
        final boolean usingUserFix = selectedPlace == null
                && latestSensorDiag != null && latestSensorDiag.latitude != null;
        final String baseLabel = selectedPlace != null ? selectedPlace.getDisplayName()
                : usingUserFix ? getString(R.string.rw_weather_my_location) : "Yogyakarta";
        final android.content.Context appContext = requireContext().getApplicationContext();
        final int generation = ++weatherRequestGeneration;
        final View owner = getView();
        ensureExecutor().execute(() -> {
            String resolved = usingUserFix ? LocationNameResolver.resolve(appContext, lat, lng) : null;
            final String label = resolved != null ? resolved : baseLabel;
            AppResult<WeatherBundle> result = weatherCoordinator.fetchWeather(lat, lng, label, false);
            mainHandler.post(() -> {
                if (!isAdded() || getView() != owner || generation != weatherRequestGeneration) return;
                if (result.hasData()) {
                    WeatherBundle b = result.getData();
                    WmoWeatherCatalog.Entry entry =
                            WmoWeatherCatalog.lookup(b.observation.getWeatherCode());
                    String temp = b.observation.getTemperatureCelsius() == null
                            ? "—" : String.format(Locale.US, "%.0f°C", b.observation.getTemperatureCelsius());
                    weatherText.setMaxLines(2);
                    weatherText.setMaxWidth(dp(125));
                    weatherText.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    weatherText.setText(label + "\n" + temp
                            + (result.getState() == AppResult.State.STALE ? " · " + getString(R.string.rw_map_weather_cached) : ""));
                    weatherPill.setContentDescription(label + ", " + entry.label + ", " + temp);
                    weatherIcon.setImageResource(
                            WeatherIconResolver.resolveDrawableRes(b.observation.getWeatherCode(), isSystemNight()));
                } else {
                    weatherText.setText(R.string.rw_map_weather_offline);
                    weatherIcon.setImageResource(R.drawable.rw_design_ic_offline);
                }
            });
        });
    }

    @Override
    public void onMapReady(@NonNull MapLibreMap mapLibreMap) {
        this.mapLibreMap = mapLibreMap;
        mapLibreMap.addOnCameraIdleListener(this::renderPlaceMarkersOnMap);
        mapLibreMap.getUiSettings().setCompassEnabled(false);
        mapLibreMap.getUiSettings().setAttributionEnabled(false);
        mapLibreMap.getUiSettings().setLogoEnabled(false);
        mapLibreMap.addOnCameraMoveStartedListener(reason -> {
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                resetMapMascotState();
            }
        });
        mapLibreMap.addOnMapClickListener(latLng -> {
            resetMapMascotState();
            if (this.mapLibreMap == null || currentStyle == null || !currentStyle.isFullyLoaded()) {
                return false;
            }
            PointF screenPt = this.mapLibreMap.getProjection().toScreenLocation(latLng);
            List<Feature> hits = this.mapLibreMap.queryRenderedFeatures(screenPt, PLACES_CIRCLES);
            if (hits != null && !hits.isEmpty()) {
                String pid = hits.get(0).getStringProperty("place_id");
                PlaceRef tapped = findPlaceById(pid);
                if (tapped != null) {
                    selectPlaceAndShowPreview(tapped, Nusantara3dLandmarksLayer.has3dModel(tapped.getPlaceId()) && mode3dEnabled);
                    return true;
                }
            }
            if (previewSheet.getVisibility() == View.VISIBLE) {
                previewSheet.setVisibility(View.GONE);
                updatePanelVisibility();
                return true;
            }
            return false;
        });

        applyMapStyle();

        if (restoredRouteStops != null) {
            List<PlaceRef> stops = restoredRouteStops;
            restoredRouteStops = null;
            pendingAutoRoute = false;
            pendingPlaceId = null;
            planRouteToStops(stops, false);
            return;
        }
        if (pendingFocus3dId != null) {
            PlaceRef target = findPlaceById(pendingFocus3dId);
            pendingFocus3dId = null;
            if (target != null && target.hasCoordinates()) {
                flyTo3dLandmark(target);
                return;
            }
        }
        if (pendingPlaceId != null) {
            PlaceRef target = findPlaceById(pendingPlaceId);
            boolean routeNow = pendingAutoRoute;
            pendingPlaceId = null;
            pendingAutoRoute = false;
            if (target != null && target.hasCoordinates()) {
                selectPlaceAndShowPreview(target, false);
                if (routeNow) {
                    requestRouteTo(target);
                }
                return;
            }
        }
        if (selectedPlace != null) {
            selectPlaceAndShowPreview(selectedPlace, false);
        } else if (placeCatalog.listAll().size() > 1) {
            // Start at a usable regional zoom, then follow the first location fix.
            mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngZoom(DEFAULT_WEATHER_LOCATION, 8.0));
            pendingCenterOnUser = true;
        }

    }

    private PlaceRef findPlaceById(String id) {
        if (id == null) {
            return null;
        }
        for (PlaceRef ref : displayedPlaces) {
            if (id.equals(ref.getPlaceId())) {
                return ref;
            }
        }
        for (CanonicalPlaceSearchEngine.SearchHit hit : remoteSearchHits) {
            if (id.equals(hit.place.getPlaceId())) {
                return hit.place;
            }
        }
        for (PlaceRef ref : routeStops) {
            if (id.equals(ref.getPlaceId())) {
                return ref;
            }
        }
        if (selectedPlace != null && id.equals(selectedPlace.getPlaceId())) {
            return selectedPlace;
        }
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
        String styleUrl = mapBaseMode.isRasterBase()
                ? MapStyleResolver.OPENFREEMAP_STYLE_LIGHT
                : spec.styleUrl;
        if (loadedStyleUrl.equals(styleUrl)
                && currentStyle != null
                && currentStyle.isFullyLoaded()
                && appliedMapBaseMode == mapBaseMode) {
            applySimplifiedLayers(currentStyle, spec);
            Nusantara3dLandmarksLayer.install(currentStyle,
                    mode3dEnabled && mapBaseMode == MapBaseMode.STANDARD);
            applyMapBaseMode(currentStyle);
            renderPlaceMarkersOnMap();
            if (currentRoute != null) {
                renderRouteOnMap(currentRoute);
                renderRouteStopMarkersOnMap(routeStops);
            }
            renderUserLocationOnMap(true);
            return;
        }
        final int gen = ++styleGeneration;
        currentStyle = null;
        loadedStyleUrl = styleUrl;
        appliedMapBaseMode = mapBaseMode;
        mapLibreMap.setStyle(new Style.Builder().fromUri(styleUrl), style -> {
            if (!isAdded() || getView() == null || gen != styleGeneration || !style.isFullyLoaded()) {
                return;
            }
            currentStyle = style;
            if (offlineOverlay != null) {
                offlineOverlay.setVisibility(View.GONE);
            }
            applySimplifiedLayers(style, spec);
            Nusantara3dLandmarksLayer.install(style,
                    mode3dEnabled && mapBaseMode == MapBaseMode.STANDARD);
            applyMapBaseMode(style);
            renderPlaceMarkersOnMap();
            if (currentRoute != null) {
                renderRouteOnMap(currentRoute);
                renderRouteStopMarkersOnMap(routeStops);
            }
            renderUserLocationOnMap(true);
        });
    }

    private void applyMapBaseMode(@Nullable Style style) {
        if (style == null || !mapBaseMode.isRasterBase()) {
            return;
        }
        if (style.getSource(BASE_RASTER_SOURCE) == null) {
            TileSet tileSet = new TileSet("2.1.0", mapBaseMode.tileUrlTemplate);
            tileSet.setAttribution(mapBaseMode.tileAttribution);
            tileSet.setMinZoom(0f);
            tileSet.setMaxZoom(mapBaseMode.maxTileZoom());
            style.addSource(new RasterSource(BASE_RASTER_SOURCE, tileSet, 256));
        }
        if (style.getLayer(BASE_RASTER_LAYER) == null) {
            RasterLayer raster = new RasterLayer(BASE_RASTER_LAYER, BASE_RASTER_SOURCE);
            raster.setProperties(
                    PropertyFactory.rasterOpacity(1.0f),
                    PropertyFactory.rasterFadeDuration(0.0f));
            String belowLayerId = null;
            for (Layer layer : style.getLayers()) {
                if (layer.getId().startsWith("rw_")) {
                    continue;
                }
                if (!(layer instanceof BackgroundLayer)) {
                    belowLayerId = layer.getId();
                    break;
                }
            }
            if (belowLayerId != null) {
                style.addLayerBelow(raster, belowLayerId);
            } else {
                style.addLayer(raster);
            }
        }

        for (Layer layer : style.getLayers()) {
            if (layer.getId().startsWith("rw_")) {
                continue;
            }
            boolean hide;
            if (mapBaseMode == MapBaseMode.TERRAIN) {
                hide = true;
            } else {
                hide = layer instanceof FillLayer
                        || layer instanceof FillExtrusionLayer
                        || layer instanceof BackgroundLayer
                        || layer instanceof RasterLayer;
            }
            if (hide) {
                layer.setProperties(PropertyFactory.visibility(Property.NONE));
            }
        }
    }

    private void applySimplifiedLayers(@Nullable Style style, MapStyleSpec spec) {
        if (style == null || !style.isFullyLoaded()) {
            return;
        }
        String visibility = spec.simplifiedClutter ? Property.NONE : Property.VISIBLE;
        for (Layer layer : style.getLayers()) {
            if (layer instanceof SymbolLayer && layer.getId().contains("poi")) {
                layer.setProperties(PropertyFactory.visibility(visibility));
            }
        }
    }

    private void renderPlaceMarkersOnMap() {
        if (currentStyle == null || !currentStyle.isFullyLoaded()) {
            return;
        }
        List<Feature> features = new ArrayList<>();
        double zoom = mapLibreMap == null ? DEFAULT_MAP_ZOOM : mapLibreMap.getCameraPosition().zoom;
        for (MapMarkerSelector.Marker marker : MapMarkerSelector.select(displayedPlaces, zoom,
                selectedPlace == null ? null : selectedPlace.getPlaceId(), ref -> {
                    CulturePlace p = cultureRepo.byId(ref.getPlaceId());
                    return p == null ? 0 : p.prominence;
                })) {
            PlaceRef ref = marker.place;
            Feature f = Feature.fromGeometry(Point.fromLngLat(ref.getLongitude(), ref.getLatitude()));
            f.addStringProperty("place_id", ref.getPlaceId());
            f.addStringProperty("name", ref.getDisplayName() + (marker.nearbyCount == 0 ? "" : " +" + marker.nearbyCount));
            f.addStringProperty("category", ref.getCategory());
            f.addStringProperty("icon", "rw_place_" + MapPlacePresentation.icon(ref.getCategory()));
            features.add(f);
        }
        FeatureCollection fc = FeatureCollection.fromFeatures(features);
        GeoJsonSource src = currentStyle.getSourceAs(PLACES_SOURCE);
            for (PlaceRef ref : displayedPlaces) {
                int resource = MapPlacePresentation.icon(ref.getCategory());
                String name = "rw_place_" + resource;
                if (currentStyle.getImage(name) == null) {
                    android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(40, 40, android.graphics.Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
                    android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    paint.setColor(android.graphics.Color.WHITE);
                    canvas.drawCircle(20, 20, 19, paint);
                    paint.setColor(MapPlacePresentation.color(ref.getCategory()));
                    canvas.drawCircle(20, 20, 17, paint);
                    android.graphics.drawable.Drawable icon = androidx.appcompat.content.res.AppCompatResources.getDrawable(requireContext(), resource);
                    if (icon != null) { icon = icon.mutate(); icon.setTint(android.graphics.Color.WHITE); icon.setBounds(9, 9, 31, 31); icon.draw(canvas); }
                    currentStyle.addImage(name, bitmap);
                }
            }
        if (src == null) {
            currentStyle.addSource(new GeoJsonSource(PLACES_SOURCE, fc));
            JulangTokens tokens = resolveTokens();
            SymbolLayer circles = new SymbolLayer(PLACES_CIRCLES, PLACES_SOURCE).withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconSize(0.85f),
                    PropertyFactory.iconAllowOverlap(false),
                    PropertyFactory.iconIgnorePlacement(false));
            SymbolLayer labels = new SymbolLayer(PLACES_LABELS, PLACES_SOURCE).withProperties(
                    PropertyFactory.textField(Expression.get("name")),
                    PropertyFactory.textSize(11.5f),
                    PropertyFactory.textOffset(new Float[]{0f, 1.7f}),
                    PropertyFactory.textColor(tokens.ink),
                    PropertyFactory.textHaloColor(tokens.surface),
                    PropertyFactory.textHaloWidth(1.6f),
                    PropertyFactory.textOptional(true));
            labels.setMinZoom(3.0f);
            currentStyle.addLayer(circles);
            currentStyle.addLayer(labels);
        } else {
            src.setGeoJson(fc);
        }
    }

    private void fitRouteCamera() {
        if (mapLibreMap == null || currentRoute == null) return;
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        for (RouteRef.LatLngPoint point : currentRoute.getGeometry()) bounds.include(new LatLng(point.latitude, point.longitude));
        try {
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), dp(40), dp(140), dp(40), dp(280)));
        } catch (IllegalArgumentException ignored) {
            RouteRef.LatLngPoint first = currentRoute.getGeometry().get(0);
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(first.latitude, first.longitude), 15));
        }
    }

    private void renderRouteOnMap(RouteRef route) {
        if (currentStyle == null || !currentStyle.isFullyLoaded() || route == null) {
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
            if (currentStyle.getLayer(PLACES_CIRCLES) != null) {
                currentStyle.addLayerBelow(casing, PLACES_CIRCLES);
                currentStyle.addLayerBelow(mainLine, PLACES_CIRCLES);
            } else {
                currentStyle.addLayer(casing);
                currentStyle.addLayer(mainLine);
            }
        } else {
            existing.setGeoJson(feature);
        }
    }

    private void renderRouteStopMarkersOnMap(List<PlaceRef> stops) {
        if (currentStyle == null) {
            return;
        }
        List<Feature> features = new ArrayList<>();
        if (stops != null) {
            for (int i = 0; i < stops.size(); i++) {
                PlaceRef stop = stops.get(i);
                if (stop == null || !stop.hasCoordinates()) {
                    continue;
                }
                Feature f = Feature.fromGeometry(
                        Point.fromLngLat(stop.getLongitude(), stop.getLatitude()));
                f.addStringProperty("stop_label", String.valueOf(i + 1));
                features.add(f);
            }
        }
        FeatureCollection fc = FeatureCollection.fromFeatures(features);
        GeoJsonSource src = currentStyle.getSourceAs(ROUTE_STOPS_SOURCE);
        if (src == null) {
            currentStyle.addSource(new GeoJsonSource(ROUTE_STOPS_SOURCE, fc));
        } else {
            src.setGeoJson(fc);
        }

        JulangTokens tokens = resolveTokens();
        if (currentStyle.getLayer(ROUTE_STOPS_CIRCLES) == null) {
            CircleLayer circles = new CircleLayer(ROUTE_STOPS_CIRCLES, ROUTE_STOPS_SOURCE)
                    .withProperties(
                            PropertyFactory.circleRadius(12.0f),
                            PropertyFactory.circleColor(MapPlacePresentation.color("")),
                            PropertyFactory.circleStrokeColor("#FFFFFF"),
                            PropertyFactory.circleStrokeWidth(3.0f));
            currentStyle.addLayer(circles);
        }
        if (currentStyle.getLayer(ROUTE_STOPS_LABELS) == null) {
            SymbolLayer labels = new SymbolLayer(ROUTE_STOPS_LABELS, ROUTE_STOPS_SOURCE)
                    .withProperties(
                            PropertyFactory.textField(Expression.get("stop_label")),
                            PropertyFactory.textSize(11.0f),
                            PropertyFactory.textColor("#FFFFFF"),
                            PropertyFactory.textAllowOverlap(true),
                            PropertyFactory.textIgnorePlacement(true));
            currentStyle.addLayer(labels);
        }
    }

    private void removeRouteFromMap() {
        if (currentStyle == null) {
            return;
        }
        removeLayerIfPresent(ROUTE_STOPS_LABELS);
        removeLayerIfPresent(ROUTE_STOPS_CIRCLES);
        removeLayerIfPresent(ROUTE_MAIN);
        removeLayerIfPresent(ROUTE_CASING);
        if (currentStyle.getSourceAs(ROUTE_STOPS_SOURCE) != null) {
            currentStyle.removeSource(ROUTE_STOPS_SOURCE);
        }
        if (currentStyle.getSourceAs(ROUTE_SOURCE) != null) {
            currentStyle.removeSource(ROUTE_SOURCE);
        }
    }

    private void removeLayerIfPresent(String layerId) {
        if (currentStyle != null && currentStyle.getLayer(layerId) != null) {
            currentStyle.removeLayer(layerId);
        }
    }

    private void renderUserLocationOnMap() {
        renderUserLocationOnMap(false);
    }

    private void renderUserLocationOnMap(boolean force) {
        if (currentStyle == null) {
            return;
        }
        Double lat = latestSensorDiag != null ? latestSensorDiag.latitude : null;
        Double lng = latestSensorDiag != null ? latestSensorDiag.longitude : null;
        Float accuracy = latestSensorDiag != null ? latestSensorDiag.accuracyMeters : null;
        boolean sameAccuracy = accuracy == null
                ? renderedLocationAccuracy == null
                : accuracy.equals(renderedLocationAccuracy);
        if (!force
                && (lat == null ? renderedLocationLat == null : lat.equals(renderedLocationLat))
                && (lng == null ? renderedLocationLng == null : lng.equals(renderedLocationLng))
                && sameAccuracy) {
            return;
        }

        List<Feature> features = new ArrayList<>();
        if (lat != null && lng != null && MapGeoMath.isValidCoordinate(lat, lng)) {
            Feature location = Feature.fromGeometry(Point.fromLngLat(lng, lat));
            location.addNumberProperty("accuracy", accuracy == null ? 0.0 : accuracy);
            features.add(location);
        }
        FeatureCollection fc = FeatureCollection.fromFeatures(features);
        GeoJsonSource src = currentStyle.getSourceAs(USER_LOCATION_SOURCE);
        if (src == null) {
            if (features.isEmpty()) {
                renderedLocationLat = lat;
                renderedLocationLng = lng;
                renderedLocationAccuracy = accuracy;
                return;
            }
            currentStyle.addSource(new GeoJsonSource(USER_LOCATION_SOURCE, fc));
        } else {
            src.setGeoJson(fc);
        }

        if (currentStyle.getLayer(USER_LOCATION_ACCURACY) == null) {
            CircleLayer accuracyLayer = new CircleLayer(
                    USER_LOCATION_ACCURACY, USER_LOCATION_SOURCE).withProperties(
                    PropertyFactory.circleRadius(28.0f),
                    PropertyFactory.circleColor(USER_LOCATION_COLOR),
                    PropertyFactory.circleOpacity(0.16f));
            currentStyle.addLayer(accuracyLayer);
        }
        if (currentStyle.getLayer(USER_LOCATION_DOT) == null) {
            CircleLayer dot = new CircleLayer(USER_LOCATION_DOT, USER_LOCATION_SOURCE)
                    .withProperties(
                            PropertyFactory.circleRadius(7.5f),
                            PropertyFactory.circleColor(USER_LOCATION_COLOR),
                            PropertyFactory.circleStrokeColor("#FFFFFF"),
                            PropertyFactory.circleStrokeWidth(3.0f));
            currentStyle.addLayer(dot);
        }
        renderedLocationLat = lat;
        renderedLocationLng = lng;
        renderedLocationAccuracy = accuracy;
    }

    private void applyCurrentThemeAndAccessibility() {
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(snap, 1.0f);
        int minPx = dp(profile.minTouchTargetDp);

        styleCard(weatherPill, tokens, 20f);
        styleCard(navHud, tokens, 16f);
        styleCard(previewSheet, tokens, 16f);
        styleCard(accessiblePanel, tokens, 16f);
        styleCard(searchBox, tokens, 12f);
        styleCard(toolsToggleBtn, tokens, 24f);
        styleCard(mapStyleBtn, tokens, 24f);
        styleCard(modeBtn, tokens, 24f);
        styleCard(listToggleBtn, tokens, 24f);
        styleCard(compassBtn, tokens, 24f);
        styleCard(myLocationBtn, tokens, 24f);
        styleCard(attributionTv, tokens, 10f);

        weatherPill.setMinimumHeight(minPx);
        searchBox.setMinimumHeight(minPx);
        setSquareTarget(toolsToggleBtn, minPx);
        setSquareTarget(mapStyleBtn, minPx);
        setSquareTarget(modeBtn, minPx);
        setSquareTarget(listToggleBtn, minPx);
        setSquareTarget(compassBtn, minPx);
        setSquareTarget(myLocationBtn, minPx);
        setSquareTarget(searchMicBtn, minPx);

        toolsToggleBtn.setColorFilter(toolsExpanded ? tokens.primary : tokens.ink);
        mapStyleBtn.setColorFilter(tokens.ink);
        modeBtn.setColorFilter(mode3dEnabled ? tokens.primary : tokens.ink);
        listToggleBtn.setColorFilter(tokens.ink);
        compassBtn.setColorFilter(tokens.ink);
        myLocationBtn.setColorFilter(tokens.primary);
        searchMicBtn.setColorFilter(tokens.primary);
        voiceToggleBtn.setColorFilter(
                snap.routeAudioMode != PreferencesContract.RouteAudioMode.MUTE ? tokens.primary : tokens.inkMuted);

        weatherText.setTextColor(tokens.ink);
        weatherIcon.setColorFilter(tokens.primary);
        syncWeatherPillPulse(profile.reducedMotionEffective);
        for (JulangFilterChip chip : categoryChipViews) {
            chip.applyTokens(tokens, profile.fontScaleMultiplier);
        }
        for (JulangFilterChip chip : landmark3dChipViews) {
            chip.applyTokens(tokens, profile.fontScaleMultiplier);
        }
        sync3dSwitcherSelection(selectedPlace != null ? selectedPlace.getPlaceId() : null);

        styleProfileChips(tokens);
        styleCompanionViews(tokens, snap, profile.fontScaleMultiplier, profile.primaryControlGravity);
        if (offlineOverlay != null) {
            offlineOverlay.applyTokens(tokens, snap, profile.fontScaleMultiplier);
        }

        navInstructionTv.setTextColor(tokens.ink);
        navMetaTv.setTextColor(tokens.inkMuted);
        navSpeedTv.setTextColor(tokens.inkMuted);
        previewTitle.setTextColor(tokens.ink);
        previewMeta.setTextColor(tokens.primary);
        previewDesc.setTextColor(tokens.inkMuted);
        panelTitleTv.setTextColor(tokens.ink);
        routeSummaryTv.setTextColor(tokens.ink);
        searchInput.setTextColor(tokens.ink);
        searchInput.setHintTextColor(tokens.inkMuted);
        attributionTv.setTextColor(tokens.inkMuted);
        attributionTv.setText(attributionResFor(mapBaseMode));

        navInstructionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * profile.fontScaleMultiplier);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        for (JulangTactileButton btn : new JulangTactileButton[]{
                previewRouteBtn, preview3dBtn, previewDetailBtn, startNavBtn, cancelNavBtn, stopNavBtn}) {
            btn.applyTokens(tokens, profile.reducedMotionEffective,
                    profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        }
        stateView.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        bottomNav.applyTokens(tokens, profile.fontScaleMultiplier, profile.soundAllowed, profile.reducedMotionEffective);

        applyMapStyle();
    }

    private void syncWeatherPillPulse(boolean reducedMotion) {
        if (weatherIcon == null) {
            return;
        }
        if (reducedMotion) {
            if (weatherIconPulse != null) {
                weatherIconPulse.cancel();
                weatherIconPulse = null;
            }
            weatherIcon.setScaleX(1f);
            weatherIcon.setScaleY(1f);
            return;
        }
        if (weatherIconPulse == null) {
            weatherIconPulse = ObjectAnimator.ofPropertyValuesHolder(
                    weatherIcon,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.09f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.09f, 1f));
            weatherIconPulse.setDuration(2400L);
            weatherIconPulse.setRepeatCount(ValueAnimator.INFINITE);
            weatherIconPulse.start();
        }
    }

    private void styleProfileChips(JulangTokens tokens) {
        int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
        ColorStateList bgColors = new ColorStateList(states, new int[]{tokens.primary, tokens.surface});
        ColorStateList textColors = new ColorStateList(states, new int[]{tokens.onPrimary, tokens.ink});
        ColorStateList strokeColors = new ColorStateList(states, new int[]{tokens.primary, tokens.outline});
        for (int i = 0; i < profileChips.getChildCount(); i++) {
            View child = profileChips.getChildAt(i);
            if (child instanceof Chip) {
                Chip c = (Chip) child;
                c.setChipBackgroundColor(bgColors);
                c.setTextColor(textColors);
                c.setChipStrokeColor(strokeColors);
                c.setChipStrokeWidth(dp(1));
            }
        }
    }

    private void toggleMapToolsDrawer() {
        toolsExpanded = !toolsExpanded;
        syncToolsDrawerState(true);
    }

    private void syncToolsDrawerState(boolean animate) {
        if (toolsDrawer == null || toolsToggleBtn == null) {
            return;
        }
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        boolean reduced = AccessibilityEffectApplier.compute(
                snap, SystemAccessibilitySnapshot.capture(getContext())).reducedMotionEffective;
        if (animate && !reduced && utilityRow != null) {
            TransitionManager.beginDelayedTransition(utilityRow);
        }
        toolsDrawer.setVisibility(toolsExpanded ? View.VISIBLE : View.GONE);
        toolsToggleBtn.setImageResource(toolsExpanded
                ? R.drawable.rw_design_ic_close
                : R.drawable.rw_design_ic_layers);
        JulangTokens tokens = resolveTokens();
        toolsToggleBtn.setColorFilter(toolsExpanded ? tokens.primary : tokens.ink);
    }

    private void styleCompanionViews(
            JulangTokens tokens,
            PreferencesContract.PreferencesSnapshot snap,
            float fontScale,
            int gravity) {
        if (companionOrb != null) {
            GradientDrawable orbBg = new GradientDrawable();
            orbBg.setShape(GradientDrawable.OVAL);
            orbBg.setColor(tokens.primaryContainer);
            companionOrb.setBackground(orbBg);
            companionOrb.invalidateOutline();
        }
        if (companionRing != null) {
            GradientDrawable ringBg = new GradientDrawable();
            ringBg.setShape(GradientDrawable.OVAL);
            ringBg.setColor(android.graphics.Color.TRANSPARENT);
            ringBg.setStroke(Math.max(dp(2), Math.round(2.5f * getResources().getDisplayMetrics().density)), tokens.primary);
            companionRing.setBackground(ringBg);
        }
        if (companionTip != null) {
            styleCard(companionTip, tokens, 14f);
            companionTip.setTextColor(tokens.ink);
            companionTip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale);
        }
        if (mascotView != null) {
            mascotView.applyPreferences(snap);
            companionController.onPreferencesChanged(snap);
            renderCompanionState();
        }
        if (utilityRow != null && companionHost != null && toolZone != null) {
            boolean leftHand = gravity == Gravity.START;
            utilityRow.setGravity(Gravity.BOTTOM | (leftHand ? Gravity.START : Gravity.END));
            toolZone.setGravity(leftHand ? Gravity.START : Gravity.END);
            companionHost.setGravity(Gravity.CENTER_VERTICAL | (leftHand ? Gravity.START : Gravity.END));

            utilityRow.removeAllViews();
            utilityRow.addView(toolZone);
            utilityRow.addView(companionHost);

            if (companionTip != null && companionOrb != null) {
                companionHost.removeAllViews();
                LinearLayout.LayoutParams tipLp = (LinearLayout.LayoutParams) companionTip.getLayoutParams();
                if (leftHand) {
                    tipLp.setMarginStart(dp(8));
                    tipLp.setMarginEnd(0);
                    companionTip.setLayoutParams(tipLp);
                    companionHost.addView(companionOrb);
                    companionHost.addView(companionTip);
                } else {
                    tipLp.setMarginStart(0);
                    tipLp.setMarginEnd(dp(8));
                    companionTip.setLayoutParams(tipLp);
                    companionHost.addView(companionTip);
                    companionHost.addView(companionOrb);
                }
            }
        }
    }

    private void styleCard(View view, JulangTokens tokens, float radiusDp) {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(radiusDp * density);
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
        return AccessibilityEffectApplier.compute(
                prefsStore.snapshot(), SystemAccessibilitySnapshot.capture(getContext()));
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
        if (!isAdded() || getView() == null || sensorController == null || sensorAdapter == null) {
            return;
        }
        latestSensorDiag = sensorController.evaluate(sensorAdapter.toRawReading(snapshot));
        renderUserLocationOnMap();
        if (navController.shouldSuppressDecorativeMascot() && !latestSensorDiag.canStartNavigation()) {
            retainUnvisitedStops();
            if (stepTracker != null) stepTracker.stop();
            if (tts != null) tts.stop();
            applyNavigationTick(navController.startPreview(currentRoute));
            listPanelOpen = true;
            routeSummaryTv.setText(R.string.rw_map_navigation_location_required);
            renderRouteStopMarkersOnMap(routeStops);
            updatePanelVisibility();
            JulangFeedback.showError(this, getString(R.string.rw_map_navigation_location_required));
            return;
        }
        if (latestSensorDiag.latitude != null && latestSensorDiag.longitude != null) {
            if (pendingCenterOnUser && mapLibreMap != null) {
                pendingCenterOnUser = false;
                mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        new LatLng(latestSensorDiag.latitude, latestSensorDiag.longitude), 15.0));
                renderUserLocationOnMap(true);
            }
            if (!weatherLoadedWithUserFix && selectedPlace == null) {
                weatherLoadedWithUserFix = true;
                loadHeaderWeatherSummary();
            }
        }
        if (navController.shouldSuppressDecorativeMascot()
                && latestSensorDiag.latitude != null
                && latestSensorDiag.longitude != null) {
            NavigationSessionController.NavigationTick tick = navController.onPositionUpdate(
                    latestSensorDiag.latitude, latestSensorDiag.longitude, prefsStore.snapshot());
            applyNavigationTick(tick);
            long now = android.os.SystemClock.elapsedRealtime();
            if (tick.rerouteRecommended && !routeInFlight && now - lastRerouteAtMs > 15_000L) {
                lastRerouteAtMs = now;
                int completed = Math.min(navController.getCompletedStopCount(), Math.max(0, routeStops.size() - 1));
                List<PlaceRef> remaining = new ArrayList<>(routeStops.subList(completed, routeStops.size()));
                manualOrigin = null;
                resumeNavigationAfterPlan = true;
                planRouteToStops(remaining, false);
            }
        }
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                applyCurrentThemeAndAccessibility();
                refreshSearchResults();
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (navController != null && navController.shouldSuppressDecorativeMascot()) {
            startWalkingStepTracking();
        }
        if (mapView != null) mapView.onStart();
        if (prefsStore != null) prefsStore.addObserver(this);
        if (sensorController != null && sensorHub != null) {
            sensorController.onStart();
            sensorHub.addListener(this);
        }
        if (!LocationTracker.hasPermission(requireContext())
                && !AppPrefs.wasLocationAsked(requireContext())
                && !locationPromptRequestedThisSession) {
            launchLocationPermissionPrompt();
        }
        loadHeaderWeatherSummary();
        connectivityMonitor = new ConnectivityMonitor(requireContext());
        connectivityMonitor.start((online, metered) -> {
            if (online && offlineOverlay != null && offlineOverlay.getVisibility() == View.VISIBLE) {
                offlineOverlay.setVisibility(View.GONE);
                loadedStyleUrl = "";
                applyMapStyle();
                loadHeaderWeatherSummary();
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (selectedPlace != null && previewSheet != null && previewSheet.getVisibility() == View.VISIBLE) renderPreviewSheet(selectedPlace);
        if (mapView != null) mapView.onResume();
        if (sensorHub != null) {
            sensorHub.refreshLocationState();
        }
        scheduleAfkReaction();
    }

    @Override
    public void onPause() {
        if (voiceHelper != null) voiceHelper.pause();
        if (tts != null) tts.stop();
        mainHandler.removeCallbacks(afkRunnable);
        mainHandler.removeCallbacks(hideTipRunnable);
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        if (connectivityMonitor != null) {
            connectivityMonitor.stop();
            connectivityMonitor = null;
        }
        if (stepTracker != null) stepTracker.stop();
        if (sensorHub != null) sensorHub.removeListener(this);
        if (sensorController != null) sensorController.onStop();
        if (prefsStore != null) prefsStore.removeObserver(this);
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    private Bundle savePlaceState(PlaceRef place) {
        Bundle state = new Bundle();
        state.putString("id", place.getPlaceId()); state.putString("name", place.getDisplayName());
        state.putString("namespace", place.getSourceNamespace()); state.putString("provider", place.getSourceProviderId());
        state.putString("category", place.getCategory()); state.putString("region", place.getRegion());
        if (place.hasCoordinates()) { state.putDouble("lat", place.getLatitude()); state.putDouble("lng", place.getLongitude()); }
        return state;
    }

    private PlaceRef restorePlaceState(Bundle state) {
        if (state == null) return null;
        PlaceRef canonical = placeCatalog.findById(state.getString("id"));
        if (canonical != null) return canonical;
        try {
            return new PlaceRef(state.getString("id"), state.getString("namespace"), state.getString("provider"),
                    state.containsKey("lat") ? state.getDouble("lat") : null,
                    state.containsKey("lng") ? state.getDouble("lng") : null,
                    state.getString("name"), state.getString("category"), state.getString("region"),
                    com.example.julang.rework.core.contracts.DataProvenance.PROVIDER_CACHED, null, null, null);
        } catch (RuntimeException ignored) { return null; }
    }

    private void restoreMapState(Bundle state) {
        if (state == null) return;
        try { selectedProfile = RouteRef.Profile.valueOf(state.getString("rw_profile", "CAR")); }
        catch (IllegalArgumentException ignored) { selectedProfile = RouteRef.Profile.CAR; }
        profileChips.check(selectedProfile == RouteRef.Profile.FOOT ? R.id.rw_map_chip_foot
                : selectedProfile == RouteRef.Profile.MOTOR_CAR_APPROX ? R.id.rw_map_chip_motor : R.id.rw_map_chip_car);
        manualOrigin = restorePlaceState(state.getBundle("rw_origin"));
        selectedPlace = restorePlaceState(state.getBundle("rw_selected"));
        ArrayList<Bundle> saved = state.getParcelableArrayList("rw_stops");
        if (saved != null && saved.size() <= MAX_ROUTE_STOPS) {
            restoredRouteStops = new ArrayList<>();
            for (Bundle item : saved) {
                PlaceRef stop = restorePlaceState(item);
                if (stop != null && stop.hasCoordinates()) restoredRouteStops.add(stop);
            }
            if (restoredRouteStops.isEmpty()) restoredRouteStops = null;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
        outState.putString("rw_profile", selectedProfile.name());
        if (manualOrigin != null) outState.putBundle("rw_origin", savePlaceState(manualOrigin));
        if (selectedPlace != null) outState.putBundle("rw_selected", savePlaceState(selectedPlace));
        ArrayList<Bundle> stops = new ArrayList<>();
        List<PlaceRef> itinerary = routeInFlight ? requestedRouteStops : routeStops;
        for (PlaceRef stop : itinerary) stops.add(savePlaceState(stop));
        outState.putParcelableArrayList("rw_stops", stops);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    public void onDestroyView() {
        weatherRequestGeneration++;
        if (navController.shouldSuppressDecorativeMascot()) navController.startPreview(currentRoute);
        routeRequestGeneration++;
        remoteSearchGeneration++;
        styleGeneration++;
        routeInFlight = false;
        currentStyle = null;
        mapLibreMap = null;
        mainHandler.removeCallbacks(afkRunnable);
        mainHandler.removeCallbacks(hideTipRunnable);
        if (weatherIconPulse != null) {
            weatherIconPulse.cancel();
            weatherIconPulse = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        if (voiceHelper != null) {
            voiceHelper.release();
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        if (mapView != null) {
            mapView.onDestroy();
            mapView = null;
        }
        super.onDestroyView();
    }
}
