package com.example.julang.rework.mascot;

import com.example.julang.rework.startup.StartupSceneModel;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class MascotRigAssetTest {

    private static File repoRoot() {
        File dir = new File(".").getAbsoluteFile();
        while (dir != null) {
            if (new File(dir, "app/src/main/assets/rework/mascot/julang_rig_v1.json").isFile()) {
                return dir;
            }
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("Could not locate Julang repo root from unit test CWD");
    }

    @Test
    public void parsesRuntimeRigAndVerifiesMorphKeyframes() throws Exception {
        File root = repoRoot();
        File rigFile = new File(root, "app/src/main/assets/rework/mascot/julang_rig_v1.json");
        try (FileInputStream fis = new FileInputStream(rigFile)) {
            MascotRigModel rig = MascotRigModel.fromStream(fis);
            assertEquals(2, rig.getSchemaVersion());
            assertEquals(MascotRigModel.EXPECTED_MASTER_SHA256, rig.getMasterSvgSha256());
            assertTrue(rig.getParts().containsKey("body"));
            assertTrue(rig.getParts().containsKey("wing_folded"));
            assertTrue(rig.getReconstructedParts().containsKey("eye_closed_lash"));
            assertTrue(rig.getMorphWings().containsKey("near_up"));
            assertTrue(rig.getMorphWings().containsKey("near_down"));
            assertTrue(rig.getMorphWings().containsKey("far_up"));
            assertTrue(rig.getMorphWings().containsKey("wave_a"));
            assertEquals(MascotRigModel.EXPECTED_MORPH_VERTEX_COUNT * 2,
                    rig.getMorphWings().get("near_up").primaryFlat.length);
        }

        // Verify optional external master SVG if accessible from host workspace
        File externalMaster = new File(root.getParentFile().getParentFile(), "julang-color-v27.svg");
        if (externalMaster.isFile()) {
            byte[] raw = Files.readAllBytes(externalMaster.toPath());
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(raw);
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            assertEquals(MascotRigModel.EXPECTED_MASTER_SHA256, hex.toString());
        }
    }

    @Test
    public void parsesStartupSceneLottiePrototypesAndPreviews() throws Exception {
        File root = repoRoot();
        File sceneFile = new File(root, "app/src/main/assets/rework/startup/startup_scene_v1.json");
        try (FileInputStream fis = new FileInputStream(sceneFile)) {
            StartupSceneModel scene = StartupSceneModel.fromStream(fis);
            assertEquals(720f, scene.viewBoxWidth, 0.01f);
            assertEquals(1280f, scene.viewBoxHeight, 0.01f);
            assertEquals(0xFF009353, scene.skyMidArgb);
            assertFalse(scene.distant.isEmpty());
            assertFalse(scene.midground.isEmpty());
            assertFalse(scene.edgeTrees.isEmpty());
            assertFalse(scene.foreground.isEmpty());
        }

        for (String name : new String[]{"julang_idle_prototype.json", "julang_fly_prototype.json"}) {
            File f = new File(root, "assets/mascot/lottie/" + name);
            assertTrue("Missing Lottie prototype " + name, f.isFile());
            String json = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            assertEquals("5.7.4", obj.get("v").getAsString());
            assertNotNull(obj.getAsJsonArray("layers"));
        }

        for (String preview : new String[]{
                "mascot_poses_sheet.png",
                "mascot_fly_filmstrip.png",
                "mascot_fly_cycle.gif",
                "mascot_wave_cycle.gif",
                "startup_scene_frames.png",
                "startup_scene_reel.gif",
                "companion_variants.png"}) {
            File pf = new File(root, "docs/julang/packages/W02/previews/" + preview);
            assertTrue("Missing preview " + preview, pf.isFile() && pf.length() > 1024L);
        }
    }
}
