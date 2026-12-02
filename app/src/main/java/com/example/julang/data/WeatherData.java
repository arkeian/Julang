package com.example.julang.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Data cuaca Open-Meteo: kondisi saat ini, per jam, dan 7 hari. */
public class WeatherData {

    public double latitude;
    public double longitude;
    public double elevation;
    public String timezone = "";
    public String currentTime = "";
    public String locationLabel = "";
    public double temperature;
    public double apparentTemperature;
    public double windSpeed;
    public double pressure;
    public double precipitation;
    public int humidity;
    public int weatherCode;
    public boolean isDay = true;
    public long fetchedAt;
    public boolean fromCache;

    public List<Hourly> hourly = new ArrayList<>();
    public List<Daily> daily = new ArrayList<>();

    public static class Hourly {
        public String time = "";
        public double temperature;
        public int code;
        public int rainChance;
    }

    public static class Daily {
        public String date = "";
        public int code;
        public double tempMax;
        public double tempMin;
        public int rainChance;
        public String sunrise = "";
        public String sunset = "";
    }

    public static WeatherData parse(JSONObject root, String label, long fetchedAt,
                                    boolean fromCache) throws Exception {
        WeatherData d = new WeatherData();
        d.latitude = root.optDouble("latitude", 0);
        d.longitude = root.optDouble("longitude", 0);
        d.elevation = root.optDouble("elevation", 0);
        d.timezone = root.optString("timezone", "");
        d.locationLabel = label;
        d.fetchedAt = fetchedAt;
        d.fromCache = fromCache;

        JSONObject current = root.optJSONObject("current");
        if (current != null) {
            d.currentTime = current.optString("time", "");
            d.temperature = current.optDouble("temperature_2m", 0);
            d.apparentTemperature = current.optDouble("apparent_temperature", d.temperature);
            d.humidity = current.optInt("relative_humidity_2m", 0);
            d.precipitation = current.optDouble("precipitation", 0);
            d.weatherCode = current.optInt("weather_code", 0);
            d.windSpeed = current.optDouble("wind_speed_10m", 0);
            d.pressure = current.optDouble("surface_pressure", 0);
            d.isDay = current.optInt("is_day", 1) == 1;
        }

        JSONObject hourly = root.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray times = hourly.optJSONArray("time");
            JSONArray temps = hourly.optJSONArray("temperature_2m");
            JSONArray codes = hourly.optJSONArray("weather_code");
            JSONArray rain = hourly.optJSONArray("precipitation_probability");
            if (times != null) {
                String currentHour = d.currentTime.length() >= 13
                        ? d.currentTime.substring(0, 13) : "";
                int start = 0;
                if (!currentHour.isEmpty()) {
                    for (int i = 0; i < times.length(); i++) {
                        if (times.optString(i, "").startsWith(currentHour)) {
                            start = i;
                            break;
                        }
                    }
                }
                for (int i = start; i < times.length() && d.hourly.size() < 24; i++) {
                    Hourly h = new Hourly();
                    h.time = times.optString(i, "");
                    h.temperature = temps == null ? 0 : temps.optDouble(i, 0);
                    h.code = codes == null ? 0 : codes.optInt(i, 0);
                    h.rainChance = rain == null ? 0 : rain.optInt(i, 0);
                    d.hourly.add(h);
                }
            }
        }

        JSONObject daily = root.optJSONObject("daily");
        if (daily != null) {
            JSONArray dates = daily.optJSONArray("time");
            JSONArray codes = daily.optJSONArray("weather_code");
            JSONArray tmax = daily.optJSONArray("temperature_2m_max");
            JSONArray tmin = daily.optJSONArray("temperature_2m_min");
            JSONArray rain = daily.optJSONArray("precipitation_probability_max");
            JSONArray sunrise = daily.optJSONArray("sunrise");
            JSONArray sunset = daily.optJSONArray("sunset");
            if (dates != null) {
                for (int i = 0; i < dates.length() && d.daily.size() < 7; i++) {
                    Daily day = new Daily();
                    day.date = dates.optString(i, "");
                    day.code = codes == null ? 0 : codes.optInt(i, 0);
                    day.tempMax = tmax == null ? 0 : tmax.optDouble(i, 0);
                    day.tempMin = tmin == null ? 0 : tmin.optDouble(i, 0);
                    day.rainChance = rain == null ? 0 : rain.optInt(i, 0);
                    day.sunrise = sunrise == null ? "" : sunrise.optString(i, "");
                    day.sunset = sunset == null ? "" : sunset.optString(i, "");
                    d.daily.add(day);
                }
            }
        }
        return d;
    }

    public String currentEmoji() {
        return WeatherCodes.emoji(weatherCode);
    }

    public String currentLabel() {
        return WeatherCodes.label(weatherCode);
    }
}
