package com.example.julang;

import android.content.Intent;
import android.os.Bundle;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.example.julang.rework.places.AndroidPlaceDirectory;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.startup.StartupLoadingFragment;
import com.example.julang.rework.startup.StartupTask;

import java.util.Arrays;

/**
 * Layar pembuka aplikasi menggunakan W02 StartupLoadingFragment (#009353 Nusantara parallax + tugas nyata).
 */
public class SplashActivity extends AppCompatActivity implements StartupLoadingFragment.HostListener {

    private static final int CONTAINER_ID = android.R.id.content;
    private boolean launchedMain;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        if (savedInstanceState == null) {
            JulangApplication app = (JulangApplication) getApplication();
            StartupLoadingFragment fragment = new StartupLoadingFragment();
            fragment.setTasks(Arrays.asList(
                    new StartupTask("prefs", "Menyiapkan tampilan dan kenyamanan…", 1, true, 1500L,
                            () -> {
                                app.getNotificationManager().ensureChannels();
                                app.getPreferencesStore().snapshot();
                            }),
                    new StartupTask("catalog", "Memuat direktori situs budaya Nusantara…", 2, true, 2500L,
                            app::getOrLoadPlaceRepository)
            ), true);
            fragment.setHostListener(this);
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(CONTAINER_ID, fragment, "rw_startup")
                    .commitNow();
        } else if (getSupportFragmentManager().findFragmentById(CONTAINER_ID) instanceof StartupLoadingFragment) {
            ((StartupLoadingFragment) getSupportFragmentManager().findFragmentById(CONTAINER_ID))
                    .setHostListener(this);
        }

        // Prevent FrameLayout unused import if content uses android.R.id.content directly
        if (findViewById(CONTAINER_ID) instanceof FrameLayout) {
            findViewById(CONTAINER_ID).setImportantForAccessibility(FrameLayout.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    @Override
    public void onStartupFinished(boolean degradedOfflineMode) {
        if (launchedMain || isFinishing() || isDestroyed()) {
            return;
        }
        launchedMain = true;
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("rw_degraded_offline", degradedOfflineMode);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
