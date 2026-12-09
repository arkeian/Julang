package com.example.julang.rework.map;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PointF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.design.JulangBottomNavShellView;
import com.example.julang.rework.design.JulangFeedback;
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
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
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
    private static final String PLACES_SOURCE = "rw_places_src";
    private static final String PLACES_CIRCLES = "rw_places_circles";
    private static final String PLACES_LABELS = "rw_places_labels";

    private static final LatLng JAVA_HERITAGE_CORRIDOR = new LatLng(-7.55, 110.35);
    private static final double JAVA_CORRIDOR_ZOOM = 6.5;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style currentStyle;
    private String loadedStyleUrl = "";

    private JulangPreferencesStore prefsStore;
    private CultureRepository cultureRepo;
    private CanonicalPlaceSearchEngine searchEngine;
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

    private MapPlaceListAdapter listAdapter;
    private boolean mode3dEnabled = true;
    private RouteRef.Profile selectedProfile = RouteRef.Profile.CAR;
    private String selectedCategory = "Semua";
    private String currentQuery = "";
    private PlaceRef selectedPlace;
    private RouteRef currentRoute;
    private List<PlaceRef> displayedPlaces = new ArrayList<>();
    private boolean listPanelOpen;
    private String pendingPlaceId;
    private boolean pendingAutoRoute;
    private String pendingFocus3dId;

    // Views
    private TextView weatherPill;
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

    private LinearLayout toolZone;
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

        toolZone = view.findViewById(R.id.rw_map_tool_zone);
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
            chip.setEnsureMinTouchTargetSize(true);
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
                previewSheet.setVisibility(View.GONE);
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
            if (listPanelOpen) {
                previewSheet.setVisibility(View.GONE);
            }
            updatePanelVisibility();
        });
        panelCloseBtn.setOnClickListener(v -> {
            listPanelOpen = false;
            updatePanelVisibility();
        });
        modeBtn.setOnClickListener(v -> toggle3dView());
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

        previewCloseBtn.setOnClickListener(v -> previewSheet.setVisibility(View.GONE));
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
            if (tts != null) tts.stop();
            applyNavigationTick(navController.cancelNavigation());
        });
        stopNavBtn.setOnClickListener(v -> {
            lastSpokenStep = "";
            if (tts != null) tts.stop();
            applyNavigationTick(navController.stopNavigation());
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
        updatePanelVisibility();
        previewSheet.setVisibility(View.VISIBLE);
        previewTitle.setText(place.getDisplayName());
        String region = place.getRegion() == null ? "Indonesia" : place.getRegion();
        CulturePlace legacy = cultureRepo != null ? cultureRepo.byId(place.getPlaceId()) : null;
        String meta = place.getCategory() + " · " + region;
        if (legacy != null && legacy.rating > 0) {
            meta += String.format(new Locale("id", "ID"), " · %.1f★", legacy.rating);
        }
        previewMeta.setText(meta);
        previewDesc.setText(legacy != null && legacy.shortDescription != null
                ? legacy.shortDescription
                : getString(R.string.rw_map_place_item_cd));

        int resId = 0;
        if (legacy != null && legacy.imageName != null) {
            resId = requireContext().getResources().getIdentifier(
                    legacy.imageName, "drawable", requireContext().getPackageName());
        }
        previewPhoto.setImageResource(resId != 0 ? resId : R.drawable.photo_borobudur);
        preview3dBtn.setVisibility(Nusantara3dLandmarksLayer.has3dModel(place.getPlaceId())
                ? View.VISIBLE : View.GONE);
    }

    private void flyTo3dLandmark(@NonNull PlaceRef place) {
        mode3dEnabled = true;
        if (currentStyle != null) {
            Nusantara3dLandmarksLayer.setVisible(currentStyle, true);
        }
        selectPlaceAndShowPreview(place, true);
        JulangFeedback.showShort(this, getString(R.string.rw_map_mode_3d_on));
    }

    private void requestRouteTo(PlaceRef destination) {
        if (destination == null || !destination.hasCoordinates()) {
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(AppResult.State.EMPTY,
                    "Koordinat tempat belum tersedia.", null);
            return;
        }
        Double originLat = latestSensorDiag != null && latestSensorDiag.latitude != null
                ? latestSensorDiag.latitude : JAVA_HERITAGE_CORRIDOR.getLatitude();
        Double originLng = latestSensorDiag != null && latestSensorDiag.longitude != null
                ? latestSensorDiag.longitude : JAVA_HERITAGE_CORRIDOR.getLongitude();

        List<RouteRef.LatLngPoint> points = new ArrayList<>();
        points.add(new RouteRef.LatLngPoint(originLat, originLng));
        points.add(new RouteRef.LatLngPoint(destination.getLatitude(), destination.getLongitude()));

        previewSheet.setVisibility(View.GONE);
        listPanelOpen = true;
        updatePanelVisibility();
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
                            + " · " + MapGeoMath.formatDurationIndonesian(currentRoute.getEtaSeconds());
                    routeSummaryTv.setText(summary);
                    routeSummaryTv.setVisibility(View.VISIBLE);
                    startNavBtn.setVisibility(View.VISIBLE);
                    applyNavigationTick(navController.startPreview(currentRoute));
                    listAdapter.submitManeuvers(
                            currentRoute.getManeuvers(),
                            resolveTokens(),
                            resolveAppliedProfile());
                    accessibleList.setVisibility(View.VISIBLE);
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
        previewSheet.setVisibility(View.GONE);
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

    private void toggle3dView() {
        mode3dEnabled = !mode3dEnabled;
        if (currentStyle != null) {
            Nusantara3dLandmarksLayer.setVisible(currentStyle, mode3dEnabled);
        }
        JulangTokens tokens = resolveTokens();
        modeBtn.setColorFilter(mode3dEnabled ? tokens.primary : tokens.ink);
        JulangFeedback.showShort(this, getString(
                mode3dEnabled ? R.string.rw_map_mode_3d_on : R.string.rw_map_mode_3d_off));

        if (mapLibreMap != null) {
            CameraPosition cur = mapLibreMap.getCameraPosition();
            CameraPosition.Builder next = new CameraPosition.Builder(cur)
                    .tilt(mode3dEnabled ? 52.0 : 0.0);
            if (mode3dEnabled && cur.zoom < 13.0) {
                PlaceRef focus = selectedPlace != null ? selectedPlace : findPlaceById("borobudur");
                if (focus != null && focus.hasCoordinates()) {
                    next.target(new LatLng(focus.getLatitude(), focus.getLongitude()))
                            .zoom(16.6)
                            .bearing(20.0);
                    renderPreviewSheet(focus);
                    selectedPlace = focus;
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

        displayedPlaces = new ArrayList<>();
        if (res.getState() == AppResult.State.SUCCESS && res.hasData()) {
            stateView.setVisibility(View.GONE);
            accessibleList.setVisibility(View.VISIBLE);
            listAdapter.submitPlaces(res.getData().hits, tokens, profile);
            for (CanonicalPlaceSearchEngine.SearchHit hit : res.getData().hits) {
                displayedPlaces.add(hit.place);
            }
        } else {
            accessibleList.setVisibility(View.GONE);
            stateView.setVisibility(View.VISIBLE);
            stateView.renderState(res.getState(), res.getUserRecoveryMessage(), null);
        }
        renderPlaceMarkersOnMap();
    }

    private void updatePanelVisibility() {
        accessiblePanel.setVisibility(listPanelOpen ? View.VISIBLE : View.GONE);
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
        mapLibreMap.addOnMapClickListener(latLng -> {
            if (this.mapLibreMap == null || currentStyle == null) {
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
        if (id == null) return null;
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
            Nusantara3dLandmarksLayer.install(currentStyle, mode3dEnabled);
            renderPlaceMarkersOnMap();
            return;
        }
        loadedStyleUrl = spec.styleUrl;
        mapLibreMap.setStyle(new Style.Builder().fromUri(spec.styleUrl), style -> {
            currentStyle = style;
            applySimplifiedLayers(style, spec);
            Nusantara3dLandmarksLayer.install(style, mode3dEnabled);
            renderPlaceMarkersOnMap();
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

    private void renderPlaceMarkersOnMap() {
        if (currentStyle == null) {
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
        styleCard(modeBtn, tokens, 24f);
        styleCard(listToggleBtn, tokens, 24f);
        styleCard(compassBtn, tokens, 24f);
        styleCard(myLocationBtn, tokens, 24f);
        styleCard(attributionTv, tokens, 10f);

        weatherPill.setMinimumHeight(minPx);
        searchBox.setMinimumHeight(minPx);
        setSquareTarget(modeBtn, minPx);
        setSquareTarget(listToggleBtn, minPx);
        setSquareTarget(compassBtn, minPx);
        setSquareTarget(myLocationBtn, minPx);

        modeBtn.setColorFilter(mode3dEnabled ? tokens.primary : tokens.ink);
        listToggleBtn.setColorFilter(tokens.ink);
        compassBtn.setColorFilter(tokens.ink);
        myLocationBtn.setColorFilter(tokens.primary);
        voiceToggleBtn.setColorFilter(
                snap.routeAudioMode != PreferencesContract.RouteAudioMode.MUTE ? tokens.primary : tokens.inkMuted);

        weatherPill.setTextColor(tokens.ink);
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

        navInstructionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * profile.fontScaleMultiplier);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        for (JulangTactileButton btn : new JulangTactileButton[]{
                previewRouteBtn, preview3dBtn, previewDetailBtn, startNavBtn, cancelNavBtn, stopNavBtn}) {
            btn.applyTokens(tokens, profile.reducedMotionEffective,
                    profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        }
        stateView.applyTokens(tokens, profile.reducedMotionEffective,
                profile.hapticsAllowed, profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        bottomNav.applyTokens(tokens, profile.fontScaleMultiplier, profile.soundAllowed);

        toolZone.setGravity(profile.primaryControlGravity);
        applyMapStyle();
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
        if (mapView != null) mapView.onStart();
        if (prefsStore != null) prefsStore.addObserver(this);
        if (sensorController != null && sensorHub != null) {
            sensorController.onStart();
            sensorHub.addListener(this);
        }
        loadHeaderWeatherSummary();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
    }

    @Override
    public void onPause() {
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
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
        executor.shutdownNow();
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
