package com.example.julang.rework.map;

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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AppConfig;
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
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;
import com.example.julang.rework.weather.WeatherBundle;
import com.example.julang.rework.weather.WeatherCacheStore;
import com.example.julang.rework.weather.WeatherIconResolver;
import com.example.julang.rework.weather.WeatherServiceCoordinator;
import com.example.julang.rework.weather.WmoWeatherCatalog;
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

    private static final LatLng JAVA_HERITAGE_CORRIDOR = new LatLng(-7.55, 110.35);
    private static final double JAVA_CORRIDOR_ZOOM = 5.4;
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
    private String lastSpokenStep = "";
    private JulangVoiceSearchHelper voiceHelper;
    private ConnectivityMonitor connectivityMonitor;
    private StepActivityTracker stepTracker;
    private int activeWalkSteps;

    private MapPlaceListAdapter listAdapter;
    private boolean mode3dEnabled = false;
    private MapBaseMode mapBaseMode = MapBaseMode.STANDARD;
    private MapBaseMode appliedMapBaseMode = MapBaseMode.STANDARD;
    private RouteRef.Profile selectedProfile = RouteRef.Profile.CAR;
    private String selectedCategory = "Semua";
    private String currentQuery = "";
    private PlaceRef selectedPlace;
    private RouteRef currentRoute;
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
    private Double renderedLocationLat;
    private Double renderedLocationLng;
    private Float renderedLocationAccuracy;
    private boolean listPanelOpen;
    private String pendingPlaceId;
    private boolean pendingAutoRoute;
    private String pendingFocus3dId;
    private ObjectAnimator weatherIconPulse;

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
        searchEngine = new CanonicalPlaceSearchEngine(catalogAdapter);
        locationSearchService = new LocationSearchService(
                HttpFetcher::getSync, System::currentTimeMillis);
        routePlanner = new RoutePlannerService(HttpFetcher::getSync, System::currentTimeMillis);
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
        weatherCoordinator = new WeatherServiceCoordinator(
                HttpFetcher::getSync, cacheStore, System::currentTimeMillis);

        sensorHub = new SensorHub(appCtx);
        sensorAdapter = new AndroidSensorHubAdapter(appCtx, sensorHub);
        sensorController = new SensorDiagnosticsController(sensorAdapter, System::currentTimeMillis);
        latestSensorDiag = sensorController.getLatestSnapshot();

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
        cats.add(getString(R.string.rw_map_category_all));
        for (PlaceRef ref : catalog.listAll()) {
            if (!cats.contains(ref.getCategory())) {
                cats.add(ref.getCategory());
            }
        }
        JulangTokens tokens = resolveTokens();
        AccessibilityEffectApplier.AppliedProfile profile = resolveAppliedProfile();
        for (String cat : cats) {
            JulangFilterChip chip = new JulangFilterChip(requireContext());
            chip.setText(cat);
            chip.setChipSelected(cat.equals(selectedCategory));
            chip.applyTokens(tokens, profile.fontScaleMultiplier);
            chip.setOnClickListener(v -> {
                selectedCategory = cat;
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
            if (!routeStops.isEmpty()) {
                replanCurrentRoute();
            } else if (selectedPlace != null) {
                requestRouteTo(selectedPlace);
            }
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString();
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
                ((MainActivity) getActivity()).openWeather();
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
                flyTo3dLandmark(selectedPlace);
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
            lastSpokenStep = "";
            currentRoute = null;
            if (stepTracker != null) stepTracker.stop();
            activeWalkSteps = 0;
            if (tts != null) tts.stop();
            applyNavigationTick(navController.cancelNavigation());
            resetMapMascotState();
        });
        stopNavBtn.setOnClickListener(v -> {
            lastSpokenStep = "";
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
        requestRouteTo(hit.place);
    }

    private void selectPlaceAndShowPreview(@NonNull PlaceRef place, boolean focus3d) {
        selectedPlace = place;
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
    }

    private void renderPreviewSheet(@NonNull PlaceRef place) {
        listPanelOpen = false;
        previewSheet.setVisibility(View.VISIBLE);
        updatePanelVisibility();
        scheduleAfkReaction();
        if (mascotView != null) {
            mascotView.triggerExpressiveState(MascotAnimationState.AMAZED);
        }
        showCompanionTip("Wah, indahnya " + place.getDisplayName() + "!");
        previewTitle.setText(place.getDisplayName());
        String region = place.getRegion();
        if (region == null) {
            region = "osm_nominatim".equals(place.getSourceNamespace())
                    ? "OpenStreetMap" : "Indonesia";
        }
        CulturePlace legacy = cultureRepo != null ? cultureRepo.byId(place.getPlaceId()) : null;
        String meta = place.getCategory() + " · " + region;
        if (legacy != null && legacy.rating > 0) {
            meta += String.format(new Locale("id", "ID"), " · %.1f★", legacy.rating);
        }
        previewMeta.setText(meta);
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
        previewPhoto.setVisibility(legacy != null ? View.VISIBLE : View.GONE);
        if (legacy != null) {
            previewPhoto.setImageResource(resId != 0 ? resId : R.drawable.photo_borobudur);
        }
        previewDetailBtn.setVisibility(legacy != null ? View.VISIBLE : View.GONE);
        preview3dBtn.setVisibility(Nusantara3dLandmarksLayer.has3dModel(place.getPlaceId())
                ? View.VISIBLE : View.GONE);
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
            executor = Executors.newSingleThreadExecutor();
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
        planRouteToStops(new ArrayList<>(routeStops), false);
    }

    private void planRouteToStops(List<PlaceRef> requestedStops, boolean appendingStop) {
        if (requestedStops == null || requestedStops.isEmpty()) {
            return;
        }
        PlaceRef destination = requestedStops.get(requestedStops.size() - 1);
        Double originLat = latestSensorDiag != null && latestSensorDiag.latitude != null
                ? latestSensorDiag.latitude : JAVA_HERITAGE_CORRIDOR.getLatitude();
        Double originLng = latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : JAVA_HERITAGE_CORRIDOR.getLongitude();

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

        previewSheet.setVisibility(View.GONE);
        listPanelOpen = true;
        updatePanelVisibility();
        stateView.setVisibility(View.VISIBLE);
        stateView.renderState(AppResult.State.LOADING, null, null);
        RouteRef.Profile profileToRun = selectedProfile;
        final int requestGeneration = ++routeRequestGeneration;
        ensureExecutor().execute(() -> {
            AppResult<OsrmRouteParser.RouteBundle> res = routePlanner.planRoute(profileToRun, points);
            mainHandler.post(() -> {
                if (!isAdded() || requestGeneration != routeRequestGeneration) {
                    return;
                }
                if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
                    stateView.setVisibility(View.GONE);
                    routeStops.clear();
                    routeStops.addAll(requestedStops);
                    currentRoute = res.getData().primaryRoute;
                    if (mascotView != null) {
                        mascotView.setBaselineLoopState(MascotAnimationState.SCOUTING_BINOCULARS);
                    }
                    mainHandler.removeCallbacks(afkRunnable);
                    renderRouteOnMap(currentRoute);
                    renderRouteStopMarkersOnMap(routeStops);
                    renderUserLocationOnMap();
                    String summary = MapGeoMath.formatDistanceIndonesian(currentRoute.getDistanceMeters())
                            + " · " + MapGeoMath.formatDurationIndonesian(currentRoute.getEtaSeconds());
                    if (routeStops.size() > 1) {
                        summary += " · " + getString(
                                R.string.rw_map_route_stop_count, routeStops.size());
                    }
                    routeSummaryTv.setText(summary);
                    routeSummaryTv.setVisibility(View.VISIBLE);
                    startNavBtn.setVisibility(View.VISIBLE);
                    panelTitleTv.setText(getString(R.string.rw_map_route_panel_title));
                    applyNavigationTick(navController.startPreview(currentRoute));
                    listAdapter.submitManeuvers(
                            currentRoute.getManeuvers(),
                            resolveTokens(),
                            resolveAppliedProfile());
                    accessibleList.setVisibility(View.VISIBLE);
                    if (appendingStop) {
                        JulangFeedback.showShort(this, getString(
                                R.string.rw_map_route_stop_added, destination.getDisplayName()));
                    }
                } else {
                    routeSummaryTv.setVisibility(View.GONE);
                    startNavBtn.setVisibility(View.GONE);
                    stateView.setVisibility(View.VISIBLE);
                    stateView.renderState(res.getState(), res.getUserRecoveryMessage(),
                            v -> replanCurrentRoute());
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
        activeWalkSteps = 0;
        if (selectedProfile == RouteRef.Profile.FOOT) {
            if (stepTracker == null) {
                stepTracker = new StepActivityTracker(requireContext());
            }
            stepTracker.start(steps -> {
                activeWalkSteps = steps;
                if (isAdded() && navSpeedTv != null && navController.shouldSuppressDecorativeMascot()) {
                    navSpeedTv.setText(steps + " langkah");
                }
            });
        } else if (stepTracker != null) {
            stepTracker.stop();
        }
        NavigationSessionController.NavigationTick tick =
                navController.startNavigation(currentRoute, prefsStore.snapshot());
        applyNavigationTick(tick);
        listPanelOpen = false;
        previewSheet.setVisibility(View.GONE);
        updatePanelVisibility();
    }

    private void applyNavigationTick(NavigationSessionController.NavigationTick tick) {
        if (tick == null) {
            return;
        }
        if (tick.state == NavigationSessionController.State.ARRIVED) {
            JulangFeedback.showSuccess(this, tick.statusMessage);
            finishNavigationSession();
            return;
        }
        if (tick.state == NavigationSessionController.State.CANCELED
                || tick.state == NavigationSessionController.State.IDLE) {
            finishNavigationSession();
            return;
        }
        boolean activeOrOffRoute = navController.shouldSuppressDecorativeMascot();
        navHud.setVisibility(activeOrOffRoute ? View.VISIBLE : View.GONE);
        navInstructionTv.setText(tick.statusMessage);
        if (!Double.isNaN(tick.distanceToDestinationMeters)) {
            navMetaTv.setText(String.format(new Locale("id", "ID"), "Sisa tujuan: %s",
                    MapGeoMath.formatDistanceIndonesian(tick.distanceToDestinationMeters)));
        }
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        navSpeedTv.setVisibility(activeOrOffRoute ? View.VISIBLE : View.GONE);
        navSpeedTv.setText(RoutePlannerService.formatSpeedLimitDisclosure(null));

        boolean audioOn = snap.routeAudioMode != PreferencesContract.RouteAudioMode.MUTE;
        if (activeOrOffRoute && audioOn && ttsReady && tts != null
                && tick.statusMessage != null && !tick.statusMessage.equals(lastSpokenStep)) {
            lastSpokenStep = tick.statusMessage;
            tts.speak(tick.statusMessage, TextToSpeech.QUEUE_FLUSH, null, "rw_nav_step");
        }

        if (tick.hapticPulse && snap.hapticsEnabled && getView() != null) {
            getView().performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    private void finishNavigationSession() {
        lastSpokenStep = "";
        if (tts != null) {
            tts.stop();
        }
        if (navController.getState() != NavigationSessionController.State.IDLE) {
            navController.stopNavigation();
        }
        routeRequestGeneration++;
        currentRoute = null;
        routeStops.clear();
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

    private void centerOnUserOrFallback() {
        if (mapLibreMap == null) {
            return;
        }
        if (latestSensorDiag != null && latestSensorDiag.latitude != null && latestSensorDiag.longitude != null) {
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(latestSensorDiag.latitude, latestSensorDiag.longitude), 15.0));
            renderUserLocationOnMap(true);
        } else {
            JulangFeedback.showShort(this,
                    latestSensorDiag != null ? latestSensorDiag.gpsLabelIndonesian : "Lokasi belum tersedia");
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(JAVA_HERITAGE_CORRIDOR, 9.0));
        }
    }

    private void showAttributionAndSensorDialog() {
        String gps = latestSensorDiag != null ? latestSensorDiag.gpsLabelIndonesian : "GPS siap";
        String compass = latestSensorDiag != null ? latestSensorDiag.compassLabelIndonesian : "Kompas siap";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_map_attribution_title)
                .setMessage(getString(R.string.rw_map_attribution_body, gps, compass))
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
                ? getString(R.string.rw_map_route_panel_title)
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
                if (!isAdded() || generation != remoteSearchGeneration) {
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
    }

    private void showCompanionTip(@NonNull CharSequence text) {
        if (companionTip == null || mascotView == null || utilityRow.getVisibility() != View.VISIBLE) {
            return;
        }
        companionTip.setText(text);
        companionTip.setVisibility(View.VISIBLE);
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
        if (isAdded() && companionTip != null) {
            companionTip.setVisibility(View.GONE);
        }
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
                ? latestSensorDiag.latitude : JAVA_HERITAGE_CORRIDOR.getLatitude());
        double lng = selectedPlace != null && selectedPlace.hasCoordinates()
                ? selectedPlace.getLongitude()
                : (latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : JAVA_HERITAGE_CORRIDOR.getLongitude());
        String label = selectedPlace != null ? selectedPlace.getDisplayName() : "Yogyakarta";

        ensureExecutor().execute(() -> {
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
                    weatherText.setText(getString(R.string.rw_map_weather_pill_fmt, entry.label, temp));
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
        mapLibreMap.moveCamera(CameraUpdateFactory.newCameraPosition(
                new CameraPosition.Builder()
                        .target(JAVA_HERITAGE_CORRIDOR)
                        .zoom(JAVA_CORRIDOR_ZOOM)
                        .tilt(mode3dEnabled ? 28.0 : 0.0)
                        .build()));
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
            if (!isAdded() || gen != styleGeneration || !style.isFullyLoaded()) {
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
        for (PlaceRef ref : displayedPlaces) {
            if (!ref.hasCoordinates()) {
                continue;
            }
            Feature f = Feature.fromGeometry(Point.fromLngLat(ref.getLongitude(), ref.getLatitude()));
            f.addStringProperty("place_id", ref.getPlaceId());
            f.addStringProperty("name", ref.getDisplayName());
            f.addStringProperty("category", ref.getCategory());
            features.add(f);
        }
        FeatureCollection fc = FeatureCollection.fromFeatures(features);
        GeoJsonSource src = currentStyle.getSourceAs(PLACES_SOURCE);
        if (src == null) {
            currentStyle.addSource(new GeoJsonSource(PLACES_SOURCE, fc));
            JulangTokens tokens = resolveTokens();
            CircleLayer circles = new CircleLayer(PLACES_CIRCLES, PLACES_SOURCE).withProperties(
                    PropertyFactory.circleRadius(8.0f),
                    PropertyFactory.circleColor(Expression.match(
                            Expression.get("category"),
                            Expression.literal("Candi"), Expression.literal("#0B7D4B"),
                            Expression.literal("Keraton"), Expression.literal("#9A5B00"),
                            Expression.literal("Situs"), Expression.literal("#C02A34"),
                            Expression.literal("Desa Adat"), Expression.literal("#245EA6"),
                            Expression.literal("#0B7D4B"))),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(2.2f));
            SymbolLayer labels = new SymbolLayer(PLACES_LABELS, PLACES_SOURCE).withProperties(
                    PropertyFactory.textField(Expression.get("name")),
                    PropertyFactory.textSize(11.5f),
                    PropertyFactory.textOffset(new Float[]{0f, 1.45f}),
                    PropertyFactory.textColor(tokens.ink),
                    PropertyFactory.textHaloColor(tokens.surface),
                    PropertyFactory.textHaloWidth(1.6f),
                    PropertyFactory.textOptional(true));
            labels.setMinZoom(7.2f);
            currentStyle.addLayer(circles);
            currentStyle.addLayer(labels);
        } else {
            src.setGeoJson(fc);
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
                            PropertyFactory.circleColor(tokens.primary),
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
            mascotView.setVisibility(snap.mascotFloatingEnabled ? View.VISIBLE : View.GONE);
            companionOrb.setVisibility(snap.mascotFloatingEnabled ? View.VISIBLE : View.GONE);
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
        if (!isAdded() || sensorController == null || sensorAdapter == null) {
            return;
        }
        latestSensorDiag = sensorController.evaluate(sensorAdapter.toRawReading(snapshot));
        renderUserLocationOnMap();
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
        if (mapView != null) mapView.onStart();
        if (prefsStore != null) prefsStore.addObserver(this);
        if (sensorController != null && sensorHub != null) {
            sensorController.onStart();
            sensorHub.addListener(this);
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
        if (mapView != null) mapView.onResume();
        scheduleAfkReaction();
    }

    @Override
    public void onPause() {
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

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    public void onDestroyView() {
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
