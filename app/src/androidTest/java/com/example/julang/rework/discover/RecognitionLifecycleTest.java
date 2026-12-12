package com.example.julang.rework.discover;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.julang.MainActivity;
import com.example.julang.R;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;

/** A hidden detail remains STARTED in the shell; camera work must end at pause. */
@RunWith(AndroidJUnit4.class)
public final class RecognitionLifecycleTest {
    @Test
    public void hiddenStartedViewInvalidatesCameraBindingWithoutWaitingForStop() throws Exception {
        Field active = ReworkRecognitionFragment.class.getDeclaredField("cameraActive");
        Field generation = ReworkRecognitionFragment.class.getDeclaredField("cameraBindingGeneration");
        active.setAccessible(true);
        generation.setAccessible(true);
        ReworkRecognitionFragment fragment = ReworkRecognitionFragment.create(null);
        int[] before = new int[1];
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                activity.getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, fragment, "recognition_lifecycle_test")
                        .commitNow();
                try {
                    active.setBoolean(fragment, true);
                    before[0] = generation.getInt(fragment);
                    activity.getSupportFragmentManager().beginTransaction()
                            .hide(fragment)
                            .setMaxLifecycle(fragment, Lifecycle.State.STARTED)
                            .commitNow();
                    assertEquals(Lifecycle.State.STARTED, fragment.getLifecycle().getCurrentState());
                    assertEquals(Lifecycle.State.RESUMED, activity.getLifecycle().getCurrentState());
                    assertTrue(fragment.isHidden());
                    assertFalse(active.getBoolean(fragment));
                    assertTrue(generation.getInt(fragment) > before[0]);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            });
        }
    }
}
