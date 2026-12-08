package com.example.julang.rework.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Verifies WCAG 2.1 contrast thresholds across Light, Dark, High-Contrast Light, and High-Contrast Dark,
 * checks XML color resources match JulangTokens, and confirms zero light-surface leakage ([D005]-[D007], [AX008]).
 */
public class DesignTokenContrastTest {

    @Test
    public void allThemeVariantsMeetWcagContrastThresholds() {
        for (DesignTokenContract.ThemeVariant variant : DesignTokenContract.ThemeVariant.values()) {
            JulangTokens t = JulangTokens.forVariant(variant);
            assertEquals(DesignTokenContract.BRAND_ANCHOR_HEX, t.brandAnchor);

            boolean hc = variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT
                    || variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
            double textFloor = hc
                    ? DesignTokenContract.WCAG_HIGH_CONTRAST_TEXT
                    : DesignTokenContract.WCAG_AA_NORMAL_TEXT;

            assertRatioAtLeast(variant + " ink/canvas", t.ink, t.canvas, textFloor);
            assertRatioAtLeast(variant + " ink/surface", t.ink, t.surface, textFloor);
            assertRatioAtLeast(variant + " inkMuted/canvas", t.inkMuted, t.canvas,
                    DesignTokenContract.WCAG_AA_NORMAL_TEXT);
            assertRatioAtLeast(variant + " onPrimary/primary", t.onPrimary, t.primary, textFloor);
            assertRatioAtLeast(variant + " onPrimaryContainer/primaryContainer",
                    t.onPrimaryContainer, t.primaryContainer, textFloor);
            assertRatioAtLeast(variant + " onWarning/warning", t.onWarning, t.warning, textFloor);
            assertRatioAtLeast(variant + " onError/error", t.onError, t.error, textFloor);
            assertRatioAtLeast(variant + " onInfo/info", t.onInfo, t.info, textFloor);
            assertRatioAtLeast(variant + " disabledInk/disabledBg",
                    t.disabledInk, t.disabledBg, DesignTokenContract.WCAG_AA_NORMAL_TEXT);
        }
    }

    @Test
    public void darkVariantsDoNotLeakLightCanvasOrSurface() {
        JulangTokens light = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);
        JulangTokens dark = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.DARK);
        JulangTokens hcDark = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK);

        assertNotEquals(light.canvas, dark.canvas);
        assertNotEquals(light.surface, dark.surface);
        assertTrue(DesignTokenContract.ContrastMath.relativeLuminance(dark.canvas) < 0.05);
        assertTrue(DesignTokenContract.ContrastMath.relativeLuminance(dark.surface) < 0.08);
        assertTrue(DesignTokenContract.ContrastMath.relativeLuminance(hcDark.canvas) < 0.02);

        assertEquals(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK,
                JulangThemeResolver.resolveVariant(true, new PreferencesContract.PreferencesSnapshot(
                        1, PreferencesContract.ThemeMode.SYSTEM, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                        true, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                        false, false, PreferencesContract.Handedness.RIGHT,
                        false, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                        true, true, true, true, true,
                        PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS,
                        false, PreferencesContract.Density.COMFORTABLE, true, false)));
    }

    private static void assertRatioAtLeast(String label, int fg, int bg, double minRatio) {
        double ratio = DesignTokenContract.ContrastMath.contrastRatio(fg, bg);
        assertTrue(label + " contrast was " + ratio + " < " + minRatio, ratio >= minRatio);
    }

    @Test
    public void xmlColorResourcesMatchJavaTokensAndMeetContrast() throws Exception {
        File dir = new File(".").getCanonicalFile();
        while (dir != null && !new File(dir, "app/src/main/res/values/rw_design_colors.xml").isFile()) {
            dir = dir.getParentFile();
        }
        assertTrue("Repository root not found", dir != null);

        Map<String, Integer> lightXml = parseColors(new File(dir, "app/src/main/res/values/rw_design_colors.xml"));
        Map<String, Integer> darkXml = parseColors(new File(dir, "app/src/main/res/values-night/rw_design_colors.xml"));

        JulangTokens light = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);
        JulangTokens dark = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.DARK);

        assertEquals(light.disabledInk, (int) lightXml.get("rw_design_disabled_ink"));
        assertEquals(light.warning, (int) lightXml.get("rw_design_warning"));
        assertEquals(light.primary, (int) lightXml.get("rw_design_primary"));
        assertEquals(dark.primary, (int) darkXml.get("rw_design_primary"));

        assertRatioAtLeast("XML light disabled",
                lightXml.get("rw_design_disabled_ink"), lightXml.get("rw_design_disabled_bg"),
                DesignTokenContract.WCAG_AA_NORMAL_TEXT);
        assertRatioAtLeast("XML light warning",
                lightXml.get("rw_design_on_warning"), lightXml.get("rw_design_warning"),
                DesignTokenContract.WCAG_AA_NORMAL_TEXT);
        assertRatioAtLeast("XML dark ink/canvas",
                darkXml.get("rw_design_ink"), darkXml.get("rw_design_canvas"),
                DesignTokenContract.WCAG_AA_NORMAL_TEXT);
    }

    private static Map<String, Integer> parseColors(File xmlFile) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile);
        NodeList nodes = doc.getElementsByTagName("color");
        Map<String, Integer> out = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            String hex = el.getTextContent().trim().replace("#", "");
            int argb = hex.length() == 6
                    ? (0xFF000000 | Integer.parseInt(hex, 16))
                    : (int) Long.parseLong(hex, 16);
            out.put(el.getAttribute("name"), argb);
        }
        return out;
    }
}
