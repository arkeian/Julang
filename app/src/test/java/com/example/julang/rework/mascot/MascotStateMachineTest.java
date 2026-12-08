package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MascotStateMachineTest {

    @Test
    public void honorsPriorityPreemptionBoundedQueueAndSeamlessBlend() {
        MascotStateMachine sm = new MascotStateMachine();
        sm.step(1000L);
        assertEquals(MascotAnimationState.IDLE, sm.getCurrentState());

        // Low priority SPEAK starts
        sm.enqueueEvent(new MascotEvent(
                MascotEvent.Type.THINK, 30, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, "Berpikir"),
                1050L);
        assertEquals(MascotAnimationState.THINK, sm.getCurrentState());

        // Mid-animation higher priority SUCCESS preempts cleanly with smooth blend
        sm.enqueueEvent(new MascotEvent(
                MascotEvent.Type.SUCCESS, 70, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, "Berhasil"),
                1200L);
        assertEquals(MascotAnimationState.CELEBRATE, sm.getCurrentState());

        // Rapid spam of 10 queued events stays bounded to MAX_QUEUE_SIZE
        for (int i = 0; i < 10; i++) {
            sm.enqueueEvent(new MascotEvent(
                    MascotEvent.Type.WELCOME, 40, MascotEvent.InterruptPolicy.QUEUE, false, null),
                    1250L + i);
        }
        assertTrue(sm.getQueueSize() <= MascotStateMachine.MAX_QUEUE_SIZE);

        // Mid-blend step produces finite bounded pose
        MascotStateMachine.RenderFrame mid = sm.step(1260L);
        assertNotNull(mid.pose);
        assertTrue(mid.activeLoopRunning);

        // Cancel clears queue and returns to baseline loop
        sm.cancelAll(1300L);
        assertEquals(0, sm.getQueueSize());
        assertEquals(MascotAnimationState.IDLE, sm.getCurrentState());
    }

    @Test
    public void throttlesOnReducedMotionSystemScaleOffscreenLowPowerAndNavigation() {
        MascotStateMachine sm = new MascotStateMachine();
        PreferencesContract.PreferencesSnapshot reduced = new PreferencesContract.PreferencesSnapshot(
                1, PreferencesContract.ThemeMode.SYSTEM, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, false, PreferencesContract.Handedness.RIGHT,
                true, PreferencesContract.OverrideState.USER_OVERRIDE,
                false, true, true, true, true,
                PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS, false,
                PreferencesContract.Density.COMFORTABLE, true, false);
        sm.applyPreferences(reduced, 1.0f);
        assertTrue(sm.isReducedMotionEffective());
        assertFalse(sm.step(2000L).activeLoopRunning);

        // System animator scale == 0 also disables loop even when app pref reducedMotion == false
        sm.applyPreferences(PreferencesContract.PreferencesSnapshot.defaults(), 0.0f);
        assertTrue(sm.isReducedMotionEffective());
        assertFalse(sm.step(2100L).activeLoopRunning);

        // Restore normal motion, verify offscreen/low-power stops loop
        sm.applyPreferences(PreferencesContract.PreferencesSnapshot.defaults(), 1.0f);
        assertTrue(sm.step(2200L).activeLoopRunning);

        sm.setLifecycleState(true, false, false);
        assertFalse(sm.step(2300L).activeLoopRunning);
        sm.setLifecycleState(true, true, true);
        assertFalse(sm.step(2400L).activeLoopRunning);
        sm.setLifecycleState(true, true, false);
        assertTrue(sm.step(2500L).activeLoopRunning);

        // Active turn-by-turn navigation suppresses decorative low-priority events
        sm.setActiveNavigation(true);
        sm.enqueueEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 40, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, "Halo"),
                2600L);
        assertEquals(MascotAnimationState.IDLE, sm.getCurrentState());
    }

    @Test
    public void suppressesRepeatedAccessibilityAnnouncementsWithinCooldownWindow() {
        MascotStateMachine sm = new MascotStateMachine();
        sm.enqueueEvent(new MascotEvent(
                MascotEvent.Type.WEATHER_CAUTION, 75, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false,
                "Hujan lebat di sekitar lokasi"), 5000L);
        MascotStateMachine.RenderFrame first = sm.step(5010L);
        assertEquals("Hujan lebat di sekitar lokasi", first.pendingAccessibleCue);

        sm.enqueueEvent(new MascotEvent(
                MascotEvent.Type.SPEAK, 80, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false,
                "Pesan terlalu cepat"), 5500L);
        MascotStateMachine.RenderFrame second = sm.step(5510L);
        assertNull(second.pendingAccessibleCue);
    }
}
