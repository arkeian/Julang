package com.example.julang.ui.weather;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.WeatherCodes;
import com.example.julang.data.WeatherData;
import com.example.julang.data.WeatherRepository;
import com.example.julang.databinding.FragmentWeatherBinding;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.util.DateFormatUtils;
import com.example.julang.util.GeoUtils;
import com.example.julang.util.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Prakiraan cuaca Open-Meteo untuk lokasi saat ini atau destinasi budaya. */
public class WeatherFragment extends Fragment implements SensorHub.Listener {

    private FragmentWeatherBinding binding;
    private CultureRepository cultureRepository;
    private WeatherRepository weatherRepository;
    private SensorHub sensorHub;
    private SensorSnapshot snapshot = new SensorSnapshot();
    private final HourlyAdapter hourlyAdapter = new HourlyAdapter();
    private final DailyAdapter dailyAdapter = new DailyAdapter();
    private CulturePlace sourcePlace;
    private String sourceKey = "";
    private boolean loading;
    private long lastFetch;
    private double lastLat;
    private double lastLng;
    private final Map<String, CulturePlace> lookup = new HashMap<>();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentWeatherBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();
        cultureRepository = main.getCultureRepository();
        weatherRepository = main.getWeatherRepository();
        sensorHub = main.getSensorHub();
        sourcePlace = main.getSelectedPlace();

        binding.rvHourly.setLayoutManager(new LinearLayoutManager(
                requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvHourly.setAdapter(hourlyAdapter);
        binding.rvDaily.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvDaily.setAdapter(dailyAdapter);

        setupLocationInput();
        binding.btnWeatherRefresh.setOnClickListener(v -> load(true));
        binding.btnWeatherRetry.setOnClickListener(v -> load(true));
        if (sourcePlace != null) {
            binding.weatherLocationInput.setText(sourcePlace.name, false);
            sourceKey = "place:" + sourcePlace.id;
        } else {
            binding.weatherLocationInput.setText(getString(R.string.weather_my_location), false);
            sourceKey = "location";
        }
        load(false);
    }

    private void setupLocationInput() {
        List<String> names = new ArrayList<>();
        names.add(getString(R.string.weather_my_location));
        for (CulturePlace p : cultureRepository.getPlaces()) {
            names.add(p.name);
            lookup.put(p.name, p);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, names);
        binding.weatherLocationInput.setAdapter(adapter);
        binding.weatherLocationInput.setThreshold(0);
        binding.weatherLocationInput.setOnClickListener(v ->
                binding.weatherLocationInput.showDropDown());
        binding.weatherLocationInput.setOnItemClickListener((parent, view, position, id) -> {
            String selected = (String) parent.getItemAtPosition(position);
            if (getString(R.string.weather_my_location).equals(selected)) {
                sourcePlace = null;
                sourceKey = "location";
                ((MainActivity) requireActivity()).setSelectedPlace(null);
                if (!sensorHub.hasLocationPermission()) {
                    ((MainActivity) requireActivity()).requestLocationPermission();
                }
            } else {
                sourcePlace = lookup.get(selected);
                sourceKey = sourcePlace == null ? "location" : "place:" + sourcePlace.id;
                if (sourcePlace != null) {
                    ((MainActivity) requireActivity()).setSelectedPlace(sourcePlace);
                }
            }
            load(true);
        });
    }

    private void load(boolean force) {
        if (binding == null || loading) {
            return;
        }
        if (!force && System.currentTimeMillis() - lastFetch < 30L * 60L * 1000L) {
            return;
        }
        loading = true;
        binding.weatherLoading.setVisibility(View.VISIBLE);
        binding.weatherErrorCard.setVisibility(View.GONE);
        lastFetch = System.currentTimeMillis();
        WeatherRepository.Callback callback = new WeatherRepository.Callback() {
            @Override
            public void onSuccess(WeatherData data) {
                loading = false;
                if (binding == null || !isAdded()) {
                    return;
                }
                binding.weatherLoading.setVisibility(View.GONE);
                binding.weatherErrorCard.setVisibility(View.GONE);
                render(data);
            }

            @Override
            public void onError(String message, WeatherData cached) {
                loading = false;
                if (binding == null || !isAdded()) {
                    return;
                }
                binding.weatherLoading.setVisibility(View.GONE);
                binding.weatherErrorCard.setVisibility(View.VISIBLE);
                binding.tvWeatherError.setText(message == null
                        ? getString(R.string.weather_error) : message);
            }
        };

        if (sourcePlace != null) {
            lastLat = sourcePlace.lat;
            lastLng = sourcePlace.lng;
            weatherRepository.fetch(sourcePlace, callback);
        } else if (snapshot != null && snapshot.location != null) {
            lastLat = snapshot.location.getLatitude();
            lastLng = snapshot.location.getLongitude();
            weatherRepository.fetch(snapshot.location, "Lokasi saya", callback);
        } else if (sensorHub.hasLocationPermission()) {
            loading = false;
            binding.weatherLoading.setVisibility(View.GONE);
            binding.weatherErrorCard.setVisibility(View.VISIBLE);
            binding.tvWeatherError.setText(R.string.gps_searching);
        } else {
            loading = false;
            binding.weatherLoading.setVisibility(View.GONE);
            binding.weatherErrorCard.setVisibility(View.VISIBLE);
            binding.tvWeatherError.setText(R.string.weather_no_location);
        }
    }

    private void render(WeatherData data) {
        if (binding == null) {
            return;
        }
        binding.tvWeatherPlace.setText(data.locationLabel == null
                || data.locationLabel.isEmpty() ? getString(R.string.weather_my_location)
                : data.locationLabel);
        binding.tvWeatherDay.setText(data.daily == null || data.daily.isEmpty()
                ? "" : DateFormatUtils.dayLong(data.daily.get(0).date));
        binding.tvWeatherEmoji.setText(data.currentEmoji());
        binding.tvWeatherTemp.setText(UiUtils.temp(data.temperature));
        binding.tvWeatherDesc.setText(data.currentLabel());
        binding.tvWeatherFeels.setText(getString(R.string.weather_feels,
                UiUtils.temp(data.apparentTemperature)));
        binding.tvWeatherHumidity.setText(getString(R.string.weather_humidity, data.humidity));
        binding.tvWeatherWind.setText(getString(R.string.weather_wind,
                UiUtils.oneDecimal(data.windSpeed)));
        binding.tvWeatherPressure.setText(getString(R.string.weather_pressure,
                UiUtils.oneDecimal(data.pressure)));
        if (data.daily != null && !data.daily.isEmpty()) {
            WeatherData.Daily day = data.daily.get(0);
            binding.tvWeatherSun.setText(getString(R.string.weather_sunrise_sunset,
                    DateFormatUtils.clock(day.sunrise), DateFormatUtils.clock(day.sunset)));
        } else {
            binding.tvWeatherSun.setText("—");
        }

        Drawable background = binding.weatherGradient.getBackground();
        if (background instanceof GradientDrawable) {
            GradientDrawable gradient = (GradientDrawable) background.mutate();
            gradient.setColors(new int[]{
                    WeatherCodes.startColor(requireContext(), data.weatherCode, !data.isDay),
                    WeatherCodes.endColor(requireContext(), data.weatherCode, !data.isDay)});
            binding.weatherGradient.setBackground(gradient);
        }

        int rain = data.daily != null && !data.daily.isEmpty()
                ? data.daily.get(0).rainChance : 0;
        binding.tvRecommendation.setText(WeatherCodes.recommendation(data.weatherCode, rain));
        binding.rvHourly.setAdapter(hourlyAdapter);
        hourlyAdapter.submit(data.hourly);
        dailyAdapter.submit(data.daily);

        if (data.fromCache) {
            binding.tvWeatherCache.setVisibility(View.VISIBLE);
            binding.tvWeatherCache.setText(getString(R.string.weather_offline_cache,
                    DateFormatUtils.cacheTime(data.fetchedAt)));
        } else {
            binding.tvWeatherCache.setVisibility(View.GONE);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sensorHub != null && !isHidden()) {
            sensorHub.addListener(this);
        }
    }

    @Override
    public void onPause() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        super.onPause();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (sensorHub == null) {
            return;
        }
        if (hidden) {
            sensorHub.removeListener(this);
        } else {
            sensorHub.addListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorSnapshot s) {
        snapshot = s;
        if (binding == null || !isAdded()) {
            return;
        }
        if (sourcePlace == null && s.location != null) {
            if (lastLat == 0 && lastLng == 0) {
                load(true);
            } else if (GeoUtils.distance(lastLat, lastLng,
                    s.location.getLatitude(), s.location.getLongitude()) > 10000) {
                load(true);
            }
        }
    }

    @Override
    public void onDestroyView() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        binding = null;
        super.onDestroyView();
    }
}

