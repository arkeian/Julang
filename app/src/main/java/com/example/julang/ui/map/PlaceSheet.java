package com.example.julang.ui.map;

import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.WeatherData;
import com.example.julang.data.WeatherRepository;
import com.example.julang.databinding.SheetPlaceBinding;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.util.DateFormatUtils;
import com.example.julang.util.UiUtils;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/** Bottom sheet detail destinasi budaya. */
public final class PlaceSheet {

    public interface Listener {
        void onRoute(CulturePlace place);

        void onExplore(CulturePlace place);

        void onDiscuss(CulturePlace place);
    }

    private PlaceSheet() {
    }

    public static void show(AppCompatActivity activity, CulturePlace place,
                            SensorSnapshot snapshot, Listener listener) {
        if (activity == null || activity.isFinishing() || place == null) {
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        SheetPlaceBinding binding = SheetPlaceBinding.inflate(
                LayoutInflater.from(activity), null, false);
        dialog.setContentView(binding.getRoot());
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        binding.imgPlace.setImageResource(place.imageRes(activity));
        binding.tvCategoryBadge.setText(place.categoryEmoji() + "  " + place.category);
        binding.tvPlaceName.setText(place.name);
        binding.tvPlaceRegion.setText(place.region);
        binding.tvPlaceShort.setText(place.shortDescription);
        binding.tvPlaceDescription.setText(
                place.description == null || place.description.isEmpty()
                        ? place.shortDescription : place.description);

        if (snapshot != null && snapshot.location != null) {
            binding.tvPlaceDistance.setText(place.distanceLabel(snapshot.location));
        } else {
            binding.tvPlaceDistance.setText(R.string.place_distance_unknown);
        }
        if (place.bestTime == null || place.bestTime.isEmpty()) {
            binding.tvPlaceBestTime.setVisibility(View.GONE);
        } else {
            binding.tvPlaceBestTime.setText("Waktu: " + place.bestTime);
        }
        if (place.rating <= 0) {
            binding.tvPlaceRating.setVisibility(View.GONE);
        } else {
            binding.tvPlaceRating.setText("★ " + UiUtils.oneDecimal(place.rating));
        }
        if (place.photoCredit == null || place.photoCredit.isEmpty()) {
            binding.tvImageCredit.setVisibility(View.GONE);
        } else {
            binding.tvImageCredit.setText(place.photoCredit);
        }
        if (place.funFact == null || place.funFact.isEmpty()) {
            binding.cardFunFact.setVisibility(View.GONE);
        } else {
            binding.tvFunFact.setText(place.funFact);
        }
        if (place.etiquette == null || place.etiquette.isEmpty()) {
            binding.tvEtiquette.setText("Ikuti arahan pemandu dan jaga kebersihan area.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String e : place.etiquette) {
                sb.append("• ").append(e).append('\n');
            }
            binding.tvEtiquette.setText(sb.toString().trim());
        }

        binding.btnCloseSheet.setOnClickListener(v -> dialog.dismiss());
        binding.btnRoute.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onRoute(place);
            }
        });
        binding.btnExplore.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onExplore(place);
            }
        });
        binding.btnDiscuss.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onDiscuss(place);
            }
        });

        WeatherRepository repo = ((JulangApplication) activity.getApplication())
                .getWeatherRepository();
        repo.fetch(place, new WeatherRepository.Callback() {
            @Override
            public void onSuccess(WeatherData data) {
                if (!dialog.isShowing()) {
                    return;
                }
                binding.weatherMiniProgress.setVisibility(View.GONE);
                binding.tvPlaceWeatherEmoji.setText(data.currentEmoji());
                binding.tvPlaceWeatherTemp.setText(
                        UiUtils.temp(data.temperature) + "C · " + data.currentLabel());
                String desc = "Terasa " + UiUtils.temp(data.apparentTemperature)
                        + " · Hujan " + rainChance(data) + "%";
                binding.tvPlaceWeatherDesc.setText(desc);
            }

            @Override
            public void onError(String message, WeatherData cached) {
                if (!dialog.isShowing()) {
                    return;
                }
                binding.weatherMiniProgress.setVisibility(View.GONE);
                binding.tvPlaceWeatherEmoji.setText("🌡️");
                binding.tvPlaceWeatherTemp.setText(R.string.place_weather_error);
                binding.tvPlaceWeatherDesc.setText(message == null ? "" : message);
            }
        });

        dialog.show();
    }

    private static int rainChance(WeatherData data) {
        if (data.daily != null && !data.daily.isEmpty()) {
            return data.daily.get(0).rainChance;
        }
        if (data.hourly != null && !data.hourly.isEmpty()) {
            return data.hourly.get(0).rainChance;
        }
        return 0;
    }
}

