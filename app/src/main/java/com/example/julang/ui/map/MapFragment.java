package com.example.julang.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AppConfig;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.RouteService;
import com.example.julang.data.WeatherData;
import com.example.julang.data.WeatherRepository;
import com.example.julang.databinding.FragmentMapBinding;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.ui.common.MarkerIconFactory;
import com.example.julang.util.GeoUtils;
import com.example.julang.util.UiUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.chip.Chip;

import org.maplibre.android.annotations.IconFactory;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.OnMapReadyCallback;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.FillLayer;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Peta 3D Julang: MapLibre + OpenFreeMap, marker budaya, GPS, kompas,
 * rute OSRM, HUD navigasi, dan mode simulasi.
 */
public class MapFragment extends Fragment implements OnMapReadyCallback, SensorHub.Listener {

    private static final String ROUTE_SOURCE = "julang-route-source";
    private static final String ROUTE_CASING = "julang-route-casing";
    private static final String ROUTE_MAIN = "julang-route-main";
    private static final String BUILDING_CUSTOM = "julang-building-3d";

    private FragmentMapBinding binding;
    private MapView mapView;
    private MapLibreMap map;
    private Style style;
    private boolean styleReady;
    private boolean firstCamera = true;
    private boolean is3d;
    private boolean headingMode;
    private boolean mapDark;
    private String categoryFilter = "Semua";

    private CultureRepository repository;
    private SensorHub sensorHub;
    private WeatherRepository weatherRepository;
    private SensorSnapshot snapshot = new SensorSnapshot();

    private final List<Marker> placeMarkers = new ArrayList<>();
    private final Map<Marker, CulturePlace> markerPlaces = new HashMap<>();
    private Marker userMarker;
    private GeoJsonSource routeSource;
    private RouteService.RouteResult currentRoute;
    private String pendingFocusId;

    private boolean navigationActive;
    private boolean simulation;
    private int navStepIndex;
    private int navPosIndex;
    private double simDistance;
    private double simTotal;
    private double simStep;
    private boolean changingSimSwitch;
    private long lastHeadingUpdate;
    private long lastWeatherFetch;
    private double lastWeatherLat;
    private double lastWeatherLng;
    private CameraPosition cameraBeforeReload;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable styleTimeout;

    private final Runnable simulationRunnable = new Runnable() {
        @Override
        public void run() {
            if (!navigationActive || !simulation || currentRoute == null
                    || currentRoute.points.isEmpty()) {
                return;
            }
            simDistance += simStep;
            if (simDistance >= simTotal) {
                Location end = locationAtDistance(currentRoute.points, simTotal);
                if (end != null) {
                    updateUserMarkerAt(end);
                    updateNavigation(end);
                }
                stopNavigation(true);
                return;
            }
            Location loc = locationAtDistance(currentRoute.points, simDistance);
            if (loc != null) {
                updateUserMarkerAt(loc);
                updateNavigation(loc);
            }
            handler.postDelayed(this, 220);
        }
    };

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMapBinding.inflate(inflater, container, false);
        mapView = binding.mapView;
        mapView.onCreate(savedInstanceState);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity activity = (MainActivity) requireActivity();
        repository = activity.getCultureRepository();
        sensorHub = activity.getSensorHub();
        weatherRepository = activity.getWeatherRepository();
        mapDark = UiUtils.isNight(requireContext());
        setupUi();
        mapView.getMapAsync(this);
    }

    private void setupUi() {
        setupSearch();
        setupCategoryChips();
        binding.fab3d.setOnClickListener(v -> toggle3d());
        binding.fabLayers.setOnClickListener(v -> showLayersDialog());
        binding.fabLocation.setOnClickListener(v -> centerOnLocation());
        binding.compassCard.setOnClickListener(v -> toggleHeadingMode());
        binding.btnMapRetry.setOnClickListener(v -> loadStyle());

        binding.tvGpsChip.setOnClickListener(v -> {
            MainActivity main = (MainActivity) requireActivity();
            if (!main.getSensorHub().hasLocationPermission()) {
                main.requestLocationPermission();
            } else {
                centerOnLocation();
            }
        });
        binding.tvAltitudeChip.setOnClickListener(v ->
                ((MainActivity) requireActivity()).openAbout());
        binding.tvWeatherChip.setOnClickListener(v ->
                ((MainActivity) requireActivity()).openWeather());
        binding.tvMapAttribution.setOnClickListener(v ->
                UiUtils.toast(requireContext(), "© OpenStreetMap · OpenFreeMap · MapLibre"));

        binding.btnNavStop.setOnClickListener(v -> stopNavigation(false));
        binding.switchSimulation.setOnCheckedChangeListener((buttonView, checked) -> {
            if (changingSimSwitch || !navigationActive) {
                return;
            }
            if (checked) {
                startSimulation();
            } else {
                stopSimulation();
                updateNavigation(snapshot.location);
            }
        });
        update3dButton();
    }

    private void setupSearch() {
        List<String> display = new ArrayList<>();
        final Map<String, CulturePlace> lookup = new HashMap<>();
        for (CulturePlace p : repository.getPlaces()) {
            String key = p.name + " — " + p.region;
            display.add(key);
            lookup.put(key, p);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, display);
        binding.searchInput.setAdapter(adapter);
        binding.searchInput.setThreshold(1);
        binding.searchInput.setOnItemClickListener((parent, view, position, id) -> {
            String key = (String) parent.getItemAtPosition(position);
            CulturePlace p = lookup.get(key);
            if (p != null) {
                binding.searchInput.setText(p.name, false);
                closeKeyboard();
                selectPlace(p, true);
            }
        });
        binding.searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                List<CulturePlace> found = repository.search(
                        binding.searchInput.getText().toString());
                if (!found.isEmpty()) {
                    binding.searchInput.setText(found.get(0).name, false);
                    closeKeyboard();
                    selectPlace(found.get(0), true);
                } else {
                    UiUtils.toast(requireContext(), R.string.map_no_result);
                }
                return true;
            }
            return false;
        });
        binding.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.btnClearSearch.setVisibility(
                        s == null || s.length() == 0 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        binding.btnClearSearch.setOnClickListener(v -> {
            binding.searchInput.setText("");
            binding.searchInput.clearFocus();
            closeKeyboard();
        });
    }

    private void setupCategoryChips() {
        LinkedHashSet<String> cats = new LinkedHashSet<>();
        cats.add("Semua");
        cats.addAll(repository.getCategories());
        binding.categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            Chip chip = group.findViewById(checkedIds.get(0));
            if (chip != null) {
                categoryFilter = chip.getText().toString();
                renderPlaceMarkers();
            }
        });
        for (String c : cats) {
            Chip chip = new Chip(requireContext());
            chip.setText(c);
            chip.setCheckable(true);
            chip.setClickable(true);
            chip.setChipMinHeight(UiUtils.dp(requireContext(), 34));
            chip.setTextSize(12);
            binding.categoryChips.addView(chip);
            if ("Semua".equals(c)) {
                chip.setChecked(true);
            }
        }
    }

    private void closeKeyboard() {
        binding.searchInput.clearFocus();
        if (getActivity() instanceof AppCompatActivity) {
            UiUtils.hideKeyboard((AppCompatActivity) getActivity());
        }
    }

    // ==================== Map lifecycle ====================

    @Override
    public void onMapReady(@NonNull MapLibreMap mapLibreMap) {
        map = mapLibreMap;
        map.getUiSettings().setCompassEnabled(false);
        map.getUiSettings().setRotateGesturesEnabled(true);
        map.getUiSettings().setTiltGesturesEnabled(true);
        map.getUiSettings().setZoomGesturesEnabled(true);
        map.setMinZoomPreference(3);
        map.setMaxZoomPreference(19);
        map.setOnMarkerClickListener(marker -> {
            CulturePlace p = markerPlaces.get(marker);
            if (p != null) {
                selectPlace(p, true);
                return true;
            }
            return false;
        });
        loadStyle();
    }

    private void loadStyle() {
        if (map == null || binding == null) {
            return;
        }
        if (styleReady) {
            cameraBeforeReload = map.getCameraPosition();
        }
        styleReady = false;
        currentRoute = null;
        routeSource = null;
        binding.mapProgress.setVisibility(View.VISIBLE);
        binding.mapErrorCard.setVisibility(View.GONE);
        final String url = mapDark ? AppConfig.MAP_STYLE_DARK : AppConfig.MAP_STYLE_LIGHT;
        if (styleTimeout != null) {
            handler.removeCallbacks(styleTimeout);
        }
        styleTimeout = () -> {
            if (!styleReady && binding != null) {
                binding.mapProgress.setVisibility(View.GONE);
                binding.mapErrorCard.setVisibility(View.VISIBLE);
                binding.tvMapError.setText(R.string.map_style_error);
            }
        };
        handler.postDelayed(styleTimeout, 18000);
        map.setStyle(new Style.Builder().fromUri(url), loaded -> {
            if (loaded == null) {
                return;
            }
            style = loaded;
            onStyleReady();
        });
    }

    private void onStyleReady() {
        if (binding == null || map == null || style == null) {
            return;
        }
        styleReady = true;
        if (styleTimeout != null) {
            handler.removeCallbacks(styleTimeout);
            styleTimeout = null;
        }
        binding.mapProgress.setVisibility(View.GONE);
        binding.mapErrorCard.setVisibility(View.GONE);

        map.clear();
        placeMarkers.clear();
        markerPlaces.clear();
        userMarker = null;

        ensureBuildings3d();
        ensureRouteLayers();

        if (cameraBeforeReload != null) {
            map.moveCamera(CameraUpdateFactory.newCameraPosition(cameraBeforeReload));
            cameraBeforeReload = null;
        } else if (firstCamera) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(
                    AppConfig.INDONESIA, AppConfig.INDONESIA_ZOOM));
        }
        firstCamera = false;

        renderPlaceMarkers();
        updateUserMarker();

        if (currentRoute != null) {
            drawRoute(currentRoute, false);
        }
        if (pendingFocusId != null) {
            String id = pendingFocusId;
            pendingFocusId = null;
            focusPlaceInternal(id);
        }
        updateHud();
    }

    private void ensureBuildings3d() {
        if (style == null || !style.isFullyLoaded()) {
            return;
        }
        if (style.getLayer("building-3d") != null) {
            return;
        }
        if (style.getLayer(BUILDING_CUSTOM) != null) {
            return;
        }
        if (style.getSource("openmaptiles") == null) {
            return;
        }
        try {
            FillLayer layer = new FillLayer(BUILDING_CUSTOM, "openmaptiles");
            layer.setSourceLayer("building");
            layer.setMinZoom(14f);
            int color = mapDark ? Color.parseColor("#5A4A3A") : Color.parseColor("#D8C7B2");
            layer.setProperties(
                    PropertyFactory.fillExtrusionColor(color),
                    PropertyFactory.fillExtrusionOpacity(0.86f),
                    PropertyFactory.fillExtrusionHeight(Expression.coalesce(
                            Expression.get("render_height"),
                            Expression.get("height"),
                            Expression.literal(8))),
                    PropertyFactory.fillExtrusionBase(Expression.coalesce(
                            Expression.get("render_min_height"),
                            Expression.literal(0))));
            String below = null;
            for (Layer l : style.getLayers()) {
                if (l instanceof SymbolLayer) {
                    below = l.getId();
                    break;
                }
            }
            if (below != null) {
                style.addLayerBelow(layer, below);
            } else {
                style.addLayer(layer);
            }
        } catch (Exception ignored) {
        }
    }

    private void ensureRouteLayers() {
        if (style == null) {
            return;
        }
        try {
            if (style.getSource(ROUTE_SOURCE) == null) {
                style.addSource(new GeoJsonSource(ROUTE_SOURCE));
            }
            if (style.getLayer(ROUTE_CASING) == null) {
                LineLayer casing = new LineLayer(ROUTE_CASING, ROUTE_SOURCE);
                casing.setProperties(
                        PropertyFactory.lineColor(mapDark ? "#141B19" : "#FFFFFF"),
                        PropertyFactory.lineWidth(9f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND));
                style.addLayer(casing);
            }
            if (style.getLayer(ROUTE_MAIN) == null) {
                LineLayer main = new LineLayer(ROUTE_MAIN, ROUTE_SOURCE);
                main.setProperties(
                        PropertyFactory.lineColor(getColor(R.color.primary)),
                        PropertyFactory.lineWidth(6f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND));
                style.addLayer(main);
            }
            routeSource = (GeoJsonSource) style.getSource(ROUTE_SOURCE);
            if (routeSource != null) {
                routeSource.setGeoJson(FeatureCollectionHelper.empty());
            }
        } catch (Exception ignored) {
        }
    }

    private int getColor(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }

    /** Helper kecil agar tidak bergantung pada import FeatureCollection yang panjang. */
    private static final class FeatureCollectionHelper {
        static org.maplibre.geojson.FeatureCollection empty() {
            return org.maplibre.geojson.FeatureCollection.fromFeatures(
                    new org.maplibre.geojson.Feature[]{});
        }
    }

    // ==================== Markers ====================

    private void renderPlaceMarkers() {
        if (map == null || style == null || !styleReady) {
            return;
        }
        for (Marker m : placeMarkers) {
            map.removeAnnotation(m);
        }
        placeMarkers.clear();
        markerPlaces.clear();
        IconFactory icons = IconFactory.getInstance(requireContext());
        List<CulturePlace> places = "Semua".equals(categoryFilter)
                ? repository.getPlaces() : repository.byCategory(categoryFilter);
        for (CulturePlace p : places) {
            Bitmap bmp = MarkerIconFactory.pin(requireContext(),
                    p.categoryColor(requireContext()), p.categoryGlyph());
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(p.latLng())
                    .title(p.name)
                    .snippet(p.region)
                    .icon(icons.fromBitmap(bmp)));
            placeMarkers.add(marker);
            markerPlaces.put(marker, p);
        }
        updateUserMarker();
    }

    private void updateUserMarker() {
        if (map == null || style == null || !styleReady) {
            return;
        }
        if (snapshot == null || snapshot.location == null) {
            if (userMarker != null) {
                map.removeAnnotation(userMarker);
                userMarker = null;
            }
            return;
        }
        updateUserMarkerAt(snapshot.location);
    }

    private void updateUserMarkerAt(Location location) {
        if (map == null || style == null || !styleReady || location == null) {
            return;
        }
        LatLng pos = new LatLng(location.getLatitude(), location.getLongitude());
        if (userMarker == null) {
            Bitmap bmp = MarkerIconFactory.userDot(requireContext());
            userMarker = map.addMarker(new MarkerOptions()
                    .position(pos)
                    .title("Lokasi saya")
                    .icon(IconFactory.getInstance(requireContext()).fromBitmap(bmp)));
        } else {
            userMarker.setPosition(pos);
        }
    }

    private void selectPlace(CulturePlace place, boolean animate) {
        if (place == null || map == null) {
            return;
        }
        ((MainActivity) requireActivity()).setSelectedPlace(place);
        if (animate) {
            CameraPosition cp = new CameraPosition.Builder(map.getCameraPosition())
                    .target(place.latLng())
                    .zoom(Math.max(map.getCameraPosition().zoom, 15.5))
                    .tilt(is3d ? 55 : 0)
                    .build();
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cp), 800);
        }
        PlaceSheet.show((AppCompatActivity) requireActivity(), place, snapshot,
                new PlaceSheet.Listener() {
                    @Override
                    public void onRoute(CulturePlace p) {
                        openRoute(p);
                    }

                    @Override
                    public void onExplore(CulturePlace p) {
                        ((MainActivity) requireActivity()).openExplore(p);
                    }

                    @Override
                    public void onDiscuss(CulturePlace p) {
                        ((MainActivity) requireActivity()).openChat(p.id, null);
                    }
                });
    }

    /** Dipanggil dari MainActivity setelah pengguna memilih tempat dari AI. */
    public void focusPlace(String id) {
        if (!isAdded()) {
            return;
        }
        pendingFocusId = id;
        if (styleReady) {
            pendingFocusId = null;
            focusPlaceInternal(id);
        }
    }

    private void focusPlaceInternal(String id) {
        CulturePlace place = repository.byId(id);
        if (place == null) {
            return;
        }
        CameraPosition cp = new CameraPosition.Builder(
                map == null ? new CameraPosition.Builder().target(place.latLng()).zoom(15.5f).build()
                        : map.getCameraPosition())
                .target(place.latLng())
                .zoom(15.5f)
                .tilt(55)
                .build();
        if (map != null) {
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cp), 900);
        }
        handler.postDelayed(() -> {
            if (isAdded()) {
                selectPlace(place, false);
            }
        }, 750);
    }

    // ==================== 3D, layer, location ====================

    private void toggle3d() {
        is3d = !is3d;
        if (map == null) {
            return;
        }
        CameraPosition current = map.getCameraPosition();
        float zoom = (float) current.zoom;
        if (is3d && zoom < 15f) {
            zoom = 16f;
        }
        CameraPosition cp = new CameraPosition.Builder(current)
                .zoom(zoom)
                .tilt(is3d ? 55 : 0)
                .build();
        map.animateCamera(CameraUpdateFactory.newCameraPosition(cp), 700);
        update3dButton();
        UiUtils.toast(requireContext(), is3d ? R.string.map_3d_on : R.string.map_3d_off);
    }

    private void update3dButton() {
        if (binding == null) {
            return;
        }
        binding.fab3d.setText(is3d ? "2D" : "3D");
    }

    private void showLayersDialog() {
        String[] items = {"Peta terang", "Peta gelap"};
        int checked = mapDark ? 1 : 0;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.map_layers)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    boolean dark = which == 1;
                    if (dark != mapDark) {
                        mapDark = dark;
                        loadStyle();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void centerOnLocation() {
        MainActivity main = (MainActivity) requireActivity();
        if (!main.getSensorHub().hasLocationPermission()) {
            main.requestLocationPermission();
            return;
        }
        if (snapshot == null || snapshot.location == null) {
            UiUtils.toast(requireContext(), R.string.gps_searching);
            return;
        }
        CameraPosition cp = new CameraPosition.Builder(map.getCameraPosition())
                .target(new LatLng(snapshot.location.getLatitude(),
                        snapshot.location.getLongitude()))
                .zoom(16.2f)
                .tilt(is3d ? 55 : 0)
                .build();
        map.animateCamera(CameraUpdateFactory.newCameraPosition(cp), 800);
    }

    private void toggleHeadingMode() {
        headingMode = !headingMode;
        if (binding != null) {
            binding.compassRose.setHeadingMode(headingMode);
        }
        if (headingMode && map != null) {
            map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    new CameraPosition.Builder(map.getCameraPosition())
                            .bearing(snapshot == null ? 0 : snapshot.azimuth)
                            .build()));
        }
        UiUtils.toast(requireContext(), headingMode
                ? R.string.map_heading : R.string.map_compass);
    }

    // ==================== Sensor HUD ====================

    @Override
    public void onSensorChanged(SensorSnapshot s) {
        if (binding == null || !isAdded()) {
            return;
        }
        snapshot = s;
        updateHud();
        if (!navigationActive && !simulation) {
            updateUserMarker();
        }
        if (navigationActive && !simulation && s.location != null) {
            updateNavigation(s.location);
        }
        if (headingMode && map != null && styleReady && !navigationActive
                && SystemClock.elapsedRealtime() - lastHeadingUpdate > 160) {
            lastHeadingUpdate = SystemClock.elapsedRealtime();
            CameraPosition cp = new CameraPosition.Builder(map.getCameraPosition())
                    .bearing(s.azimuth)
                    .build();
            map.moveCamera(CameraUpdateFactory.newCameraPosition(cp));
        }
        maybeFetchWeather(s.location);
    }

    private void updateHud() {
        if (binding == null) {
            return;
        }
        if (snapshot == null) {
            return;
        }
        binding.compassRose.setAzimuth(snapshot.azimuth);
        binding.compassText.setText(snapshot.compassDirection() + " · "
                + Math.round(snapshot.azimuth) + "°");
        if (snapshot.location != null) {
            binding.tvGpsChip.setText("GPS ±" + Math.round(snapshot.location.getAccuracy())
                    + " m");
        } else if (snapshot.locationPermission) {
            binding.tvGpsChip.setText(R.string.gps_searching);
        } else {
            binding.tvGpsChip.setText(R.string.location_disabled);
        }
        if (snapshot.altitudeAvailable()) {
            binding.tvAltitudeChip.setText(Math.round(snapshot.altitudeMeters()) + " m");
        } else {
            binding.tvAltitudeChip.setText("— m");
        }
    }

    private void maybeFetchWeather(Location location) {
        if (location == null || binding == null) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean far = GeoUtils.distance(lastWeatherLat, lastWeatherLng,
                location.getLatitude(), location.getLongitude()) > 10000;
        if (lastWeatherFetch != 0 && !far
                && now - lastWeatherFetch < 30L * 60L * 1000L) {
            return;
        }
        lastWeatherFetch = now;
        lastWeatherLat = location.getLatitude();
        lastWeatherLng = location.getLongitude();
        weatherRepository.fetch(location, "Lokasi saya", new WeatherRepository.Callback() {
            @Override
            public void onSuccess(WeatherData data) {
                if (binding != null && isAdded()) {
                    binding.tvWeatherChip.setText(data.currentEmoji() + " "
                            + UiUtils.temp(data.temperature));
                }
            }

            @Override
            public void onError(String message, WeatherData cached) {
                if (binding != null && isAdded()) {
                    binding.tvWeatherChip.setText("Cuaca offline");
                }
            }
        });
    }

    // ==================== Route & navigation ====================

    private void openRoute(CulturePlace place) {
        RouteSheet.show((AppCompatActivity) requireActivity(), place, snapshot.location,
                new RouteSheet.Listener() {
                    @Override
                    public void onRouteComputed(RouteService.RouteResult route) {
                        currentRoute = route;
                        drawRoute(route, true);
                    }

                    @Override
                    public void onStartNavigation(RouteService.RouteResult route) {
                        currentRoute = route;
                        drawRoute(route, false);
                        startNavigation(route);
                    }
                });
    }

    private void drawRoute(RouteService.RouteResult route, boolean fit) {
        if (route == null || route.points == null || route.points.size() < 2) {
            clearRoute();
            return;
        }
        if (routeSource == null || style == null || !styleReady) {
            return;
        }
        List<Point> points = new ArrayList<>();
        for (LatLng p : route.points) {
            points.add(Point.fromLngLat(p.getLongitude(), p.getLatitude()));
        }
        routeSource.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(points)));
        if (fit && map != null) {
            try {
                LatLngBounds bounds = GeoUtils.boundsOf(route.points);
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(
                        bounds, UiUtils.dp(requireContext(), 70)));
            } catch (Exception ignored) {
            }
        }
    }

    private void clearRoute() {
        currentRoute = null;
        if (routeSource != null) {
            routeSource.setGeoJson(FeatureCollectionHelper.empty());
        }
    }

    private void startNavigation(RouteService.RouteResult route) {
        if (route == null || route.points.isEmpty() || binding == null) {
            return;
        }
        navigationActive = true;
        simulation = false;
        navStepIndex = 0;
        navPosIndex = 0;
        binding.navHud.setVisibility(View.VISIBLE);
        binding.topControls.setVisibility(View.GONE);
        binding.fabStack.setVisibility(View.GONE);
        binding.infoScroll.setVisibility(View.GONE);
        binding.compassCard.setVisibility(View.GONE);
        binding.tvMapAttribution.setVisibility(View.GONE);
        changingSimSwitch = true;
        binding.switchSimulation.setChecked(false);
        changingSimSwitch = false;
        binding.navProgress.setProgressCompat(0, false);
        if (map != null) {
            Location start = snapshot == null ? null : snapshot.location;
            LatLng target = start == null ? route.points.get(0)
                    : new LatLng(start.getLatitude(), start.getLongitude());
            map.animateCamera(CameraUpdateFactory.newCameraPosition(
                    new CameraPosition.Builder(map.getCameraPosition())
                            .target(target)
                            .zoom(Math.max(16.0, map.getCameraPosition().zoom))
                            .tilt(55)
                            .build()), 700);
        }
        UiUtils.toast(requireContext(), R.string.route_navigation_started);
        updateNavigation(snapshot == null ? null : snapshot.location);
    }

    private void stopNavigation(boolean arrived) {
        navigationActive = false;
        simulation = false;
        handler.removeCallbacks(simulationRunnable);
        if (binding == null) {
            return;
        }
        changingSimSwitch = true;
        binding.switchSimulation.setChecked(false);
        changingSimSwitch = false;
        binding.navHud.setVisibility(View.GONE);
        binding.topControls.setVisibility(View.VISIBLE);
        binding.fabStack.setVisibility(View.VISIBLE);
        binding.infoScroll.setVisibility(View.VISIBLE);
        binding.compassCard.setVisibility(View.VISIBLE);
        binding.tvMapAttribution.setVisibility(View.VISIBLE);
        if (arrived) {
            UiUtils.toast(requireContext(), R.string.route_navigation_finished);
        }
        if (map != null) {
            map.animateCamera(CameraUpdateFactory.newCameraPosition(
                    new CameraPosition.Builder(map.getCameraPosition())
                            .tilt(is3d ? 55 : 0)
                            .build()), 500);
        }
        updateUserMarker();
    }

    private void updateNavigation(Location location) {
        if (!navigationActive || currentRoute == null || binding == null) {
            return;
        }
        List<LatLng> pts = currentRoute.points;
        if (pts.size() < 2) {
            stopNavigation(false);
            return;
        }
        if (location != null) {
            double best = Double.MAX_VALUE;
            int bestIndex = navPosIndex;
            for (int i = navPosIndex; i < Math.min(pts.size(), navPosIndex + 60); i++) {
                double d = GeoUtils.distance(pts.get(i),
                        new LatLng(location.getLatitude(), location.getLongitude()));
                if (d < best) {
                    best = d;
                    bestIndex = i;
                }
            }
            navPosIndex = bestIndex;
        }

        List<LatLng> remainingPoints = new ArrayList<>(pts.subList(navPosIndex, pts.size()));
        double remaining = GeoUtils.pathLength(remainingPoints);
        if (location != null && !remainingPoints.isEmpty()) {
            remaining += GeoUtils.distance(
                    new LatLng(location.getLatitude(), location.getLongitude()),
                    remainingPoints.get(0));
        }
        double total = Math.max(1, currentRoute.distanceM);
        int percent = (int) Math.max(0, Math.min(100,
                Math.round(100 * (1 - remaining / total))));
        binding.navProgress.setProgressCompat(percent, true);

        if (!currentRoute.langkah.isEmpty()) {
            while (navStepIndex < currentRoute.langkah.size() - 1) {
                RouteService.RouteStep step = currentRoute.langkah.get(navStepIndex);
                if (step.lokasi != null && location != null
                        && GeoUtils.distance(step.lokasi,
                        new LatLng(location.getLatitude(), location.getLongitude())) < 25) {
                    navStepIndex++;
                } else {
                    break;
                }
            }
            RouteService.RouteStep step = currentRoute.langkah.get(
                    Math.min(navStepIndex, currentRoute.langkah.size() - 1));
            binding.tvNavInstruction.setText(step.instruksi);
            if (navStepIndex + 1 < currentRoute.langkah.size()) {
                binding.tvNavNext.setText(getString(R.string.route_next,
                        currentRoute.langkah.get(navStepIndex + 1).instruksi));
            } else {
                binding.tvNavNext.setText("");
            }
        } else {
            binding.tvNavInstruction.setText("Lanjutkan menuju tujuan");
            binding.tvNavNext.setText("");
        }

        double remainingSeconds = currentRoute.durationS * (remaining / total);
        binding.tvNavRemaining.setText(getString(R.string.route_remaining,
                GeoUtils.fmtJarak(remaining), GeoUtils.fmtDurasi(remainingSeconds))
                + " · " + getString(R.string.route_progress, percent));

        if (location != null && remaining < 22) {
            stopNavigation(true);
            return;
        }
        if (location == null) {
            binding.tvNavInstruction.setText("Aktifkan GPS atau nyalakan simulasi");
            binding.tvNavNext.setText("");
        }

        if (location != null && map != null) {
            float bearing = location.hasBearing() ? location.getBearing() : snapshot.azimuth;
            map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    new CameraPosition.Builder(map.getCameraPosition())
                            .target(new LatLng(location.getLatitude(), location.getLongitude()))
                            .zoom(16.5)
                            .tilt(55)
                            .bearing(bearing)
                            .build()));
        }
    }

    private void startSimulation() {
        if (!navigationActive || currentRoute == null) {
            return;
        }
        simulation = true;
        simDistance = 0;
        simTotal = GeoUtils.pathLength(currentRoute.points);
        simStep = Math.max(8, simTotal / 180.0);
        handler.removeCallbacks(simulationRunnable);
        handler.post(simulationRunnable);
        UiUtils.toast(requireContext(), R.string.route_simulation);
    }

    private void stopSimulation() {
        simulation = false;
        handler.removeCallbacks(simulationRunnable);
        updateUserMarker();
    }

    private Location locationAtDistance(List<LatLng> points, double distance) {
        if (points == null || points.size() < 2) {
            return null;
        }
        double accumulated = 0;
        for (int i = 1; i < points.size(); i++) {
            LatLng a = points.get(i - 1);
            LatLng b = points.get(i);
            double segment = GeoUtils.distance(a, b);
            if (accumulated + segment >= distance) {
                double f = segment <= 0 ? 0 : (distance - accumulated) / segment;
                double lat = a.getLatitude() + (b.getLatitude() - a.getLatitude()) * f;
                double lng = a.getLongitude() + (b.getLongitude() - a.getLongitude()) * f;
                Location loc = new Location("simulasi");
                loc.setLatitude(lat);
                loc.setLongitude(lng);
                loc.setBearing(GeoUtils.bearing(
                        a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()));
                loc.setAccuracy(3f);
                return loc;
            }
            accumulated += segment;
        }
        LatLng last = points.get(points.size() - 1);
        Location loc = new Location("simulasi");
        loc.setLatitude(last.getLatitude());
        loc.setLongitude(last.getLongitude());
        return loc;
    }

    // ==================== Fragment lifecycle ====================

    @Override
    public void onStart() {
        super.onStart();
        mapView.onStart();
    }

    @Override
    public void onResume() {
        super.onResume();
        mapView.onResume();
        if (sensorHub != null && !isHidden()) {
            sensorHub.addListener(this);
            updateHud();
        }
    }

    @Override
    public void onPause() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        mapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        mapView.onStop();
        super.onStop();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (mapView == null) {
            return;
        }
        if (hidden) {
            if (navigationActive) {
                stopNavigation(false);
            }
            if (sensorHub != null) {
                sensorHub.removeListener(this);
            }
            mapView.onPause();
        } else {
            mapView.onResume();
            if (sensorHub != null) {
                sensorHub.addListener(this);
                updateHud();
            }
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
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) {
            mapView.onSaveInstanceState(outState);
        }
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        if (mapView != null) {
            mapView.onDestroy();
        }
        binding = null;
        map = null;
        style = null;
        mapView = null;
        super.onDestroyView();
    }
}

