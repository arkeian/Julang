package com.example.julang.rework.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangBottomNavShellView;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class SystemFontScaleTest {
    @Test public void compactNavigationKeepsEveryLargeLabelWithinItsTab() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context app = ApplicationProvider.getApplicationContext();
            Configuration config = new Configuration(app.getResources().getConfiguration());
            config.fontScale = 2f;
            Context context = app.createConfigurationContext(config);
            JulangBottomNavShellView navigation = new JulangBottomNavShellView(context);
            int width = Math.round(411 * context.getResources().getDisplayMetrics().density);
            navigation.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            navigation.layout(0, 0, width, navigation.getMeasuredHeight());
            assertEquals(5, assertLabelsFit(navigation));
        });
    }

    private static int assertLabelsFit(View view) {
        if (view instanceof TextView) {
            TextView label = (TextView) view;
            assertTrue(label.getLineCount() <= 2);
            for (int line = 0; line < label.getLineCount(); line++) {
                assertEquals(label.getText().toString(), 0, label.getLayout().getEllipsisCount(line));
            }
            assertTrue(label.getRight() <= ((View) label.getParent()).getWidth());
            return 1;
        }
        int count = 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) count += assertLabelsFit(group.getChildAt(i));
        }
        return count;
    }

    @Test public void defaultTextFollowsNativeSpOnceAtLargeSystemSizes() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context app = ApplicationProvider.getApplicationContext();
            for (float scale : new float[]{1f, 1.5f, 2f}) {
                Configuration configuration = new Configuration(app.getResources().getConfiguration());
                configuration.fontScale = scale;
                Context context = app.createConfigurationContext(configuration);
                AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(
                        PreferencesContract.PreferencesSnapshot.defaults(),
                        new SystemAccessibilitySnapshot(false, false, false, 1f, scale));
                TextView text = new TextView(context);
                text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * profile.fontScaleMultiplier);
                float nativePixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f,
                        context.getResources().getDisplayMetrics());
                assertEquals("System scale " + scale, nativePixels, text.getTextSize(), 0.01f);
            }
        });
    }
}
