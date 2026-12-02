package com.example.julang;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.julang.data.AiCultureService;
import com.example.julang.data.AppPrefs;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.DiscussionRepository;
import com.example.julang.data.WeatherRepository;
import com.example.julang.databinding.ActivityMainBinding;
import com.example.julang.sensor.SensorHub;
import com.example.julang.ui.about.AboutFragment;
import com.example.julang.ui.discussion.ChatActivity;
import com.example.julang.ui.discussion.DiscussionFragment;
import com.example.julang.ui.explore.ExploreFragment;
import com.example.julang.ui.map.MapFragment;
import com.example.julang.ui.weather.WeatherFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Map;

/** Aktivitas utama: navigasi lima layar Julang dan izin lokasi. */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_MAP = "map";
    private static final String TAG_EXPLORE = "explore";
    private static final String TAG_WEATHER = "weather";
    private static final String TAG_DISCUSSION = "discussion";
    private static final String TAG_ABOUT = "about";

    private ActivityMainBinding binding;
    private SensorHub sensorHub;
    private CultureRepository cultureRepository;
    private WeatherRepository weatherRepository;
    private AiCultureService aiService;
    private DiscussionRepository discussionRepository;
    private String selectedPlaceId;
    private String currentTag;

    private ActivityResultLauncher<String[]> locationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyInsets();

        JulangApplication app = (JulangApplication) getApplication();
        cultureRepository = app.getCultureRepository();
        weatherRepository = app.getWeatherRepository();
        sensorHub = new SensorHub(this);
        aiService = new AiCultureService(this, cultureRepository);
        discussionRepository = app.getDiscussionFactory().get();
        selectedPlaceId = AppPrefs.getLastPlaceId(this);

        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    boolean granted = isGranted(result);
                    sensorHub.setLocationPermission(granted);
                    if (granted) {
                        UiUtilsToasts.show(this, R.string.location_enabled);
                    } else {
                        UiUtilsToasts.show(this, R.string.location_permission_denied);
                        if (!shouldShowRequestPermissionRationale(
                                Manifest.permission.ACCESS_FINE_LOCATION)) {
                            showSettingsDialog();
                        }
                    }
                });

        binding.bottomNav.setOnItemSelectedListener(item -> {
            showTab(item.getItemId());
            return true;
        });

        int tab = savedInstanceState == null
                ? R.id.nav_map : savedInstanceState.getInt("tab", R.id.nav_map);
        showTab(tab);
        binding.bottomNav.setSelectedItemId(tab);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!TAG_MAP.equals(currentTag)) {
                    binding.bottomNav.setSelectedItemId(R.id.nav_map);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState == null && !AppPrefs.wasLocationAsked(this)
                && !sensorHub.hasLocationPermission()) {
            binding.getRoot().postDelayed(this::showLocationIntro, 600);
        }
    }

    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, 0);
            binding.bottomNav.setPadding(0, 0, 0, bars.bottom);
            return insets;
        });
    }

    private boolean isGranted(Map<String, Boolean> result) {
        Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
        Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
        return Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse);
    }

    public void requestLocationPermission() {
        AppPrefs.setLocationAsked(this, true);
        if (hasLocationPermission()) {
            sensorHub.setLocationPermission(true);
            UiUtilsToasts.show(this, R.string.location_enabled);
            return;
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(R.string.location_permission_message)
                    .setPositiveButton(R.string.allow,
                            (d, w) -> locationPermissionLauncher.launch(new String[]{
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION}))
                    .setNegativeButton(R.string.not_now, null)
                    .show();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private void showSettingsDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.permission_settings_title)
                .setMessage(R.string.location_permission_settings)
                .setPositiveButton(R.string.open_settings, (d, w) -> {
                    Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showLocationIntro() {
        if (hasLocationPermission()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.location_permission_title)
                .setMessage(R.string.location_permission_message)
                .setPositiveButton(R.string.allow, (d, w) -> requestLocationPermission())
                .setNegativeButton(R.string.not_now, (d, w) -> AppPrefs.setLocationAsked(this, true))
                .show();
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void showTab(int itemId) {
        String tag;
        if (itemId == R.id.nav_explore) {
            tag = TAG_EXPLORE;
        } else if (itemId == R.id.nav_weather) {
            tag = TAG_WEATHER;
        } else if (itemId == R.id.nav_discussion) {
            tag = TAG_DISCUSSION;
        } else if (itemId == R.id.nav_about) {
            tag = TAG_ABOUT;
        } else {
            tag = TAG_MAP;
        }

        FragmentManager fm = getSupportFragmentManager();
        Fragment target = fm.findFragmentByTag(tag);
        if (target != null && tag.equals(currentTag) && target.isAdded()
                && !target.isHidden()) {
            return;
        }
        if (target == null) {
            target = createFragment(tag);
        }
        FragmentTransaction transaction = fm.beginTransaction().setReorderingAllowed(true);
        for (Fragment fragment : fm.getFragments()) {
            if (fragment != target && !fragment.isHidden()) {
                transaction.hide(fragment);
            }
        }
        if (!target.isAdded()) {
            transaction.add(R.id.fragment_container, target, tag);
        }
        transaction.show(target);
        transaction.commit();
        currentTag = tag;
    }

    private Fragment createFragment(String tag) {
        switch (tag) {
            case TAG_EXPLORE:
                return new ExploreFragment();
            case TAG_WEATHER:
                return new WeatherFragment();
            case TAG_DISCUSSION:
                return new DiscussionFragment();
            case TAG_ABOUT:
                return new AboutFragment();
            default:
                return new MapFragment();
        }
    }

    public void openPlaceOnMap(String placeId) {
        if (placeId == null || cultureRepository.byId(placeId) == null) {
            return;
        }
        setSelectedPlace(cultureRepository.byId(placeId));
        binding.bottomNav.setSelectedItemId(R.id.nav_map);
        binding.getRoot().post(() -> {
            Fragment fragment = getSupportFragmentManager().findFragmentByTag(TAG_MAP);
            if (fragment instanceof MapFragment) {
                ((MapFragment) fragment).focusPlace(placeId);
            }
        });
    }

    public void openExplore(CulturePlace place) {
        if (place != null) {
            setSelectedPlace(place);
        }
        binding.bottomNav.setSelectedItemId(R.id.nav_explore);
        binding.getRoot().post(() -> {
            Fragment fragment = getSupportFragmentManager().findFragmentByTag(TAG_EXPLORE);
            if (fragment instanceof ExploreFragment) {
                ((ExploreFragment) fragment).setDestination(place);
            }
        });
    }

    public void openChat(String placeId, String draft) {
        CulturePlace place = cultureRepository.byId(placeId);
        if (place == null) {
            return;
        }
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_PLACE_ID, place.id);
        intent.putExtra(ChatActivity.EXTRA_PLACE_NAME, place.name);
        if (draft != null) {
            intent.putExtra(ChatActivity.EXTRA_DRAFT, draft);
        }
        startActivity(intent);
    }

    public void openWeather() {
        binding.bottomNav.setSelectedItemId(R.id.nav_weather);
    }

    public void openAbout() {
        binding.bottomNav.setSelectedItemId(R.id.nav_about);
    }

    public CultureRepository getCultureRepository() {
        return cultureRepository;
    }

    public WeatherRepository getWeatherRepository() {
        return weatherRepository;
    }

    public AiCultureService getAiService() {
        return aiService;
    }

    public DiscussionRepository getDiscussionRepository() {
        return discussionRepository;
    }

    public SensorHub getSensorHub() {
        return sensorHub;
    }

    public CulturePlace getSelectedPlace() {
        return cultureRepository.byId(selectedPlaceId);
    }

    public void setSelectedPlace(CulturePlace place) {
        selectedPlaceId = place == null ? "" : place.id;
        AppPrefs.setLastPlaceId(this, selectedPlaceId == null ? "" : selectedPlaceId);
    }

    @Override
    protected void onStart() {
        super.onStart();
        sensorHub.start();
        sensorHub.setLocationPermission(hasLocationPermission());
    }

    @Override
    protected void onResume() {
        super.onResume();
        sensorHub.setLocationPermission(hasLocationPermission());
    }

    @Override
    protected void onStop() {
        sensorHub.stop();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", binding == null ? R.id.nav_map
                : binding.bottomNav.getSelectedItemId());
    }

    /** Toast singkat agar MainActivity tidak terlalu ramai import. */
    private static final class UiUtilsToasts {
        static void show(android.content.Context context, int res) {
            android.widget.Toast.makeText(context, res, android.widget.Toast.LENGTH_SHORT).show();
        }
    }
}
