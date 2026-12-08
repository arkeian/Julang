package com.example.julang.rework.startup;

import com.example.julang.rework.core.contracts.AppResult;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StartupCoordinatorAndParallaxTest {

    @Test
    public void runsWeightedTasksTruthfullyWithZeroArtificialDelayAndRestoresProgress() {
        List<Integer> observedPercents = new ArrayList<>();
        List<StartupTask> tasks = Arrays.asList(
                new StartupTask("prefs", "Memuat preferensi lokal...", 25, true, 500L, () -> {}),
                new StartupTask("catalog", "Menyiapkan katalog budaya...", 50, true, 500L, () -> {}),
                new StartupTask("weather", "Memeriksa layanan cuaca...", 25, false, 500L, () -> {
                    throw new IllegalStateException("offline weather");
                })
        );
        StartupCoordinator coord = new StartupCoordinator(tasks, true);
        long t0 = System.nanoTime();
        AppResult<StartupCoordinator.ProgressSnapshot> res = coord.executeAll(snap -> observedPercents.add(snap.percent));
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;

        assertTrue("Fast startup must never sleep artificially ([L008]): " + elapsedMs + "ms", elapsedMs < 500L);
        assertEquals(AppResult.State.OFFLINE, res.getState());
        assertTrue(res.getData().degradedOfflineMode);
        assertEquals(100, res.getData().percent);
        assertEquals(3, res.getData().completedTaskCount);
        for (int i = 1; i < observedPercents.size(); i++) {
            assertTrue(observedPercents.get(i) >= observedPercents.get(i - 1));
        }
    }

    @Test
    public void supportsIndeterminateTimeoutRetryAndRestoration() {
        AtomicBoolean shouldFail = new AtomicBoolean(true);
        List<StartupTask> tasks = Arrays.asList(
                new StartupTask("step_one", "Langkah satu...", 1, true, 200L, () -> {}),
                new StartupTask("step_two", "Langkah dua...", 1, true, 80L, () -> {
                    if (shouldFail.get()) {
                        Thread.sleep(250L);
                    }
                })
        );
        StartupCoordinator coord = new StartupCoordinator(tasks, false);
        assertTrue(coord.getLastSnapshot().indeterminate);

        AppResult<StartupCoordinator.ProgressSnapshot> failed = coord.executeAll(null);
        assertEquals(AppResult.State.ERROR, failed.getState());
        assertEquals(1, coord.getLastSnapshot().completedTaskCount);

        // Simulate retry after process restore from saved completed count == 1
        StartupCoordinator restored = new StartupCoordinator(tasks, false);
        restored.restoreSnapshot(coord.getLastSnapshot());
        shouldFail.set(false);
        AppResult<StartupCoordinator.ProgressSnapshot> recovered = restored.executeAll(null);
        assertEquals(AppResult.State.SUCCESS, recovered.getState());
        assertFalse(recovered.getData().degradedOfflineMode);
        assertEquals(100, recovered.getData().percent);
    }

    @Test
    public void keepsFlyingBirdHorizontallyStationaryWhileParallaxMovesAndFreezesInReducedMotion() {
        ParallaxLayerController parallax = new ParallaxLayerController();
        ParallaxLayerController.LayerState s0 = parallax.snapshot();
        assertEquals(0.5f, s0.birdXRatio, 0.0001f);

        ParallaxLayerController.LayerState s1 = parallax.advance(0.05f, 720f, false);
        assertEquals("Bird must remain horizontally stationary ([L003])", 0.5f, s1.birdXRatio, 0.0001f);
        assertTrue(Math.abs(s1.foregroundOffsetPx) > Math.abs(s1.midgroundOffsetPx));
        assertTrue(Math.abs(s1.midgroundOffsetPx) > Math.abs(s1.distantOffsetPx));

        // Reduced motion must freeze layer scroll completely ([L011])
        ParallaxLayerController.LayerState frozen = parallax.advance(0.05f, 720f, true);
        assertEquals(s1.distantOffsetPx, frozen.distantOffsetPx, 0.0001f);
        assertEquals(s1.midgroundOffsetPx, frozen.midgroundOffsetPx, 0.0001f);
        assertEquals(s1.foregroundOffsetPx, frozen.foregroundOffsetPx, 0.0001f);
    }
}
