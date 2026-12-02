package com.example.julang;

import android.app.Application;

import com.example.julang.data.CultureRepository;
import com.example.julang.data.DiscussionRepositoryFactory;
import com.example.julang.data.WeatherRepository;

import org.maplibre.android.MapLibre;

/** Titik masuk aplikasi: inisialisasi MapLibre dan repositori data. */
public class JulangApplication extends Application {

    private CultureRepository cultureRepository;
    private WeatherRepository weatherRepository;
    private DiscussionRepositoryFactory discussionFactory;

    @Override
    public void onCreate() {
        super.onCreate();
        MapLibre.getInstance(this);
        cultureRepository = new CultureRepository(this);
        weatherRepository = new WeatherRepository(this);
        discussionFactory = new DiscussionRepositoryFactory(this);
    }

    public CultureRepository getCultureRepository() {
        return cultureRepository;
    }

    public WeatherRepository getWeatherRepository() {
        return weatherRepository;
    }

    public DiscussionRepositoryFactory getDiscussionFactory() {
        return discussionFactory;
    }
}
