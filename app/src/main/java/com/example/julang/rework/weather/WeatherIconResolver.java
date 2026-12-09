package com.example.julang.rework.weather;

import androidx.annotation.DrawableRes;

import com.example.julang.R;

/**
 * Maps pure-Java WMO visual icon keys to native 1.85dp semantic weather VectorDrawables.
 */
public final class WeatherIconResolver {

    private WeatherIconResolver() {}

    @DrawableRes
    public static int resolveDrawableRes(Integer weatherCode, boolean isNight) {
        int code = weatherCode == null ? -1 : weatherCode;
        if (code < 0) {
            return R.drawable.rw_design_ic_weather;
        }
        String key = WmoWeatherCatalog.resolveVisualIconKey(code, isNight);
        switch (key) {
            case "sun":
                return R.drawable.rw_design_ic_weather_sun;
            case "partly_cloudy":
                return R.drawable.rw_design_ic_weather_partly_cloudy;
            case "cloud":
                return R.drawable.rw_design_ic_weather_cloud;
            case "drizzle":
                return R.drawable.rw_design_ic_weather_drizzle;
            case "rain":
                return R.drawable.rw_design_ic_weather_rain;
            case "storm":
                return R.drawable.rw_design_ic_weather_storm;
            case "night":
                return R.drawable.rw_design_ic_weather_night;
            default:
                return R.drawable.rw_design_ic_weather;
        }
    }
}
