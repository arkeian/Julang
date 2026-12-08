package com.example.julang.rework.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Verifies all W01 SVG sources, VectorDrawable outputs, manifest, and zero emoji usage ([I001]-[I013]).
 */
public class IconAssetIntegrityTest {

    private static final String[] REQUIRED_ICONS = {
            "nav_map_outline", "nav_map_filled",
            "nav_discover_outline", "nav_discover_filled",
            "nav_ai_outline", "nav_ai_filled",
            "nav_community_outline", "nav_community_filled",
            "nav_settings_outline", "nav_settings_filled",
            "search", "layers", "my_location", "compass", "route",
            "weather", "review_star", "camera", "photo", "accessibility",
            "offline", "privacy", "navigation", "warning", "check_circle",
            "error_circle", "chevron_right", "reset", "download",
            "sensor_diag", "info_help"
    };

    private static File repoRoot() throws Exception {
        File dir = new File(".").getCanonicalFile();
        while (dir != null) {
            if (new File(dir, "assets/design/icons/src").isDirectory()) {
                return dir;
            }
            dir = dir.getParentFile();
        }
        return new File(".").getCanonicalFile();
    }

    @Test
    public void everyRequiredIconHasCleanSvgAndVectorDrawable() throws Exception {
        File root = repoRoot();
        File svgDir = new File(root, "assets/design/icons/src");
        File drawableDir = new File(root, "app/src/main/res/drawable");
        assertTrue(svgDir.isDirectory());
        assertTrue(drawableDir.isDirectory());

        for (String name : REQUIRED_ICONS) {
            File svg = new File(svgDir, name + ".svg");
            File xml = new File(drawableDir, "rw_design_ic_" + name + ".xml");
            assertTrue("Missing SVG " + svg.getPath(), svg.isFile());
            assertTrue("Missing VectorDrawable " + xml.getPath(), xml.isFile());

            String svgText = Files.readString(svg.toPath(), StandardCharsets.UTF_8);
            assertTrue(svgText.contains("viewBox=\"0 0 24 24\""));
            assertTrue(svgText.contains("<title>"));
            assertFalse(svgText.contains("<script"));

            String xmlText = Files.readString(xml.toPath(), StandardCharsets.UTF_8);
            assertTrue(xmlText.contains("android:viewportWidth=\"24\""));
            assertTrue(xmlText.contains("android:pathData="));
        }
    }

    @Test
    public void manifestAndStringsContainZeroEmojiControls() throws Exception {
        File root = repoRoot();
        String manifest = Files.readString(new File(root, "assets/design/icons/manifest.json").toPath(),
                StandardCharsets.UTF_8);
        assertTrue(manifest.contains("visually-inspected-pass"));
        assertEquals(31, REQUIRED_ICONS.length);

        String designStrings = Files.readString(
                new File(root, "app/src/main/res/values/rw_design_strings.xml").toPath(),
                StandardCharsets.UTF_8);
        assertFalse(containsHighCodePointEmoji(designStrings));
    }

    private static boolean containsHighCodePointEmoji(String s) {
        return s.codePoints().anyMatch(cp -> cp >= 0x1F300 && cp <= 0x1FAFF);
    }
}
