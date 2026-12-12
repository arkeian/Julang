package com.example.julang.rework.downloads;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * JVM unit tests for W08 SHA-256 verification, zip-slip/zip-bomb protection, storage headroom,
 * and resumable range download lifecycle.
 */
public class PackArchiveVerifierAndDownloadTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static File resolveFile(String relativeFromRepoRoot) {
        File direct = new File(relativeFromRepoRoot);
        if (direct.isFile()) {
            return direct;
        }
        File parent = new File("..", relativeFromRepoRoot);
        if (parent.isFile()) {
            return parent;
        }
        throw new IllegalStateException("Missing fixture: " + relativeFromRepoRoot);
    }

    private AssetPackManifest loadPrimaryManifest() throws Exception {
        File catalogFile = resolveFile("app/src/main/assets/rework/landmarks/pack_catalog_v1.json");
        try (FileInputStream fis = new FileInputStream(catalogFile)) {
            AssetPackManifest.Catalog catalog = AssetPackManifest.catalogFromStream(fis);
            assertNotNull(catalog);
            assertEquals(1, catalog.safePacks().size());
            return catalog.safePacks().get(0);
        }
    }

    @Test
    public void verifiesAndExtractsRealBorobudurPack() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        File packZip = resolveFile("assets/downloads/packs/" + manifest.fileName);
        assertEquals(manifest.sha256, PackArchiveVerifier.computeSha256(packZip));

        File outDir = tempFolder.newFolder("extracted_ok");
        PackArchiveVerifier.verifyAndExtract(packZip, outDir, manifest.sha256, manifest.byteSize);

        assertTrue(new File(outDir, "scene.json").isFile());
        assertTrue(new File(outDir, "views/borobudur_north.png").isFile());
        assertTrue(new File(outDir, "views/borobudur_west.png").isFile());
    }

    @Test
    public void rejectsTamperedHashAndZipSlipAndArchiveBomb() throws Exception {
        File tampered = tempFolder.newFile("tampered.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tampered))) {
            zos.putNextEntry(new ZipEntry("scene.json"));
            zos.write("{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        File outDir = tempFolder.newFolder("out_bad");
        try {
            PackArchiveVerifier.verifyAndExtract(
                    tampered,
                    outDir,
                    "0000000000000000000000000000000000000000000000000000000000000000",
                    tampered.length()
            );
            fail("Expected CHECKSUM_MISMATCH");
        } catch (PackArchiveVerifier.VerificationException ex) {
            assertEquals("CHECKSUM_MISMATCH", ex.code);
        }

        File traversal = tempFolder.newFile("zipslip.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(traversal))) {
            zos.putNextEntry(new ZipEntry("../../evil.txt"));
            zos.write("pwn".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        String traversalSha = PackArchiveVerifier.computeSha256(traversal);
        try {
            PackArchiveVerifier.verifyAndExtract(traversal, outDir, traversalSha, traversal.length());
            fail("Expected PATH_TRAVERSAL");
        } catch (PackArchiveVerifier.VerificationException ex) {
            assertEquals("PATH_TRAVERSAL", ex.code);
        }

        File tooManyEntries = tempFolder.newFile("bomb_entries.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tooManyEntries))) {
            for (int i = 0; i <= PackArchiveVerifier.MAX_ENTRIES; i++) {
                zos.putNextEntry(new ZipEntry("entry_" + i + ".txt"));
                zos.write('a');
                zos.closeEntry();
            }
        }
        String bombSha = PackArchiveVerifier.computeSha256(tooManyEntries);
        try {
            PackArchiveVerifier.verifyAndExtract(tooManyEntries, outDir, bombSha, tooManyEntries.length());
            fail("Expected ARCHIVE_BOMB_ENTRIES");
        } catch (PackArchiveVerifier.VerificationException ex) {
            assertEquals("ARCHIVE_BOMB_ENTRIES", ex.code);
        }
    }

    @Test
    public void downloadManagerSupportsWifiGateRangeResumePauseCancelAndDelete() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        File packZip = resolveFile("assets/downloads/packs/" + manifest.fileName);
        byte[] allBytes = Files.readAllBytes(packZip.toPath());
        File storeRoot = tempFolder.newFolder("downloads_root");

        // First call stops midway to verify pause + HTTP Range resume.
        final int splitOffset = 4096;
        final List<Long> observedOffsets = new ArrayList<>();
        final AssetPackDownloadManager[] holder = new AssetPackDownloadManager[1];
        AssetPackDownloadManager manager = new AssetPackDownloadManager(
                storeRoot,
                (m, offsetBytes, consumer, canceled) -> {
                    observedOffsets.add(offsetBytes);
                    if (offsetBytes == 0L) {
                        consumer.onChunk(Arrays.copyOfRange(allBytes, 0, splitOffset), splitOffset);
                        holder[0].pause(m, s -> {});
                        return;
                    }
                    int start = (int) offsetBytes;
                    int remaining = allBytes.length - start;
                    consumer.onChunk(Arrays.copyOfRange(allBytes, start, allBytes.length), remaining);
                }
        );
        holder[0] = manager;

        AssetPackDownloadManager.PackState wifiBlocked = manager.startOrResume(
                manifest, true, false, 64L * 1024L * 1024L, s -> {}
        );
        assertEquals(AssetPackDownloadManager.Status.WAITING_WIFI, wifiBlocked.status);

        AssetPackDownloadManager.PackState lowDisk = manager.startOrResume(
                manifest, false, true, 1024L, s -> {}
        );
        assertEquals(AssetPackDownloadManager.Status.INSUFFICIENT_STORAGE, lowDisk.status);

        AssetPackDownloadManager.PackState paused = manager.startOrResume(
                manifest, true, true, 64L * 1024L * 1024L, s -> {}
        );
        assertEquals(AssetPackDownloadManager.Status.PAUSED, paused.status);
        assertEquals(splitOffset, paused.downloadedBytes);

        AssetPackDownloadManager.PackState installed = manager.startOrResume(
                manifest, true, true, 64L * 1024L * 1024L, s -> {}
        );
        assertEquals(AssetPackDownloadManager.Status.INSTALLED, installed.status);
        assertEquals(100, installed.percent);
        assertEquals(Arrays.asList(0L, (long) splitOffset), observedOffsets);
        assertTrue(new File(storeRoot, manifest.packId + "/scene.json").isFile());

        AssetPackDownloadManager.PackState deleted = manager.deleteInstalled(manifest, s -> {});
        assertEquals(AssetPackDownloadManager.Status.AVAILABLE, deleted.status);
        assertFalse(new File(storeRoot, manifest.packId).exists());

        AssetPackDownloadManager.PackState canceled = manager.cancel(manifest, s -> {});
        assertEquals(AssetPackDownloadManager.Status.AVAILABLE, canceled.status);
        assertFalse(new File(storeRoot, manifest.packId + ".part").exists());
    }
    @Test
    public void rejectsUnsafePackIdAndOversizedTransfer() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        File root = tempFolder.newFolder("bounded");
        AssetPackDownloadManager manager = new AssetPackDownloadManager(root, (m, offset, consumer, canceled) -> {
            byte[] block = new byte[8192];
            while (true) consumer.onChunk(block, block.length);
        });
        manifest.packId = "../outside";
        try {
            manager.deleteInstalled(manifest, null);
            fail("Unsafe pack ID must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(root.isDirectory());
        }
        manifest.packId = "safe_pack";
        AssetPackDownloadManager.PackState result = manager.startOrResume(
                manifest, false, true, 64L * 1024L * 1024L, null);
        assertEquals(AssetPackDownloadManager.Status.FAILED, result.status);
        assertTrue(new File(root, "safe_pack.part").length() <= manifest.byteSize);
    }

    @Test
    public void recoversInterruptedActivationAndRejectsUnmarkedInstall() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        File root = tempFolder.newFolder("recovery");
        File target = new File(root, manifest.packId);
        File backup = PackArchiveVerifier.backupDir(target);
        assertTrue(backup.mkdir());
        Files.write(new File(backup, "scene.json").toPath(), new byte[] {1});
        AssetPackDownloadManager manager = new AssetPackDownloadManager(root, (m, o, c, x) -> {});
        assertEquals(AssetPackDownloadManager.Status.AVAILABLE, manager.inspectInitialState(manifest).status);
        assertTrue(new File(target, "scene.json").isFile());
        Files.write(new File(target, ".verified-sha256").toPath(), manifest.sha256.getBytes(StandardCharsets.US_ASCII));
        assertEquals(AssetPackDownloadManager.Status.INSTALLED, manager.inspectInitialState(manifest).status);
        manifest.sha256 = "different-version";
        assertEquals(AssetPackDownloadManager.Status.AVAILABLE, manager.inspectInitialState(manifest).status);
    }

    @Test
    public void cancellationDuringExtractionPreservesPreviousPack() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        File archive = resolveFile("assets/downloads/packs/" + manifest.fileName);
        File root = tempFolder.newFolder("cancel_extract");
        File target = new File(root, manifest.packId);
        assertTrue(target.mkdir());
        File oldScene = new File(target, "scene.json");
        Files.write(oldScene.toPath(), "old".getBytes(StandardCharsets.UTF_8));
        final int[] checks = {0};
        try {
            PackArchiveVerifier.verifyAndExtract(archive, target, manifest.sha256, manifest.byteSize,
                    () -> ++checks[0] > 2, new Object());
            fail("Expected cancellation");
        } catch (PackArchiveVerifier.VerificationException e) {
            assertEquals("CANCELED", e.code);
        }
        assertEquals("old", new String(Files.readAllBytes(oldScene.toPath()), StandardCharsets.UTF_8));
        assertFalse(new File(root, manifest.packId + ".staging").exists());
    }

    @Test
    public void cancelAtVerificationDoesNotInstall() throws Exception {
        AssetPackManifest manifest = loadPrimaryManifest();
        byte[] bytes = Files.readAllBytes(resolveFile("assets/downloads/packs/" + manifest.fileName).toPath());
        File root = tempFolder.newFolder("cancel_verify");
        AssetPackDownloadManager manager = new AssetPackDownloadManager(root,
                (m, offset, consumer, canceled) -> consumer.onChunk(bytes, bytes.length));
        AssetPackDownloadManager.PackState result = manager.startOrResume(
                manifest, false, true, 64L * 1024L * 1024L, state -> {
                    if (state.status == AssetPackDownloadManager.Status.VERIFYING) manager.cancel(manifest, null);
                });
        assertEquals(AssetPackDownloadManager.Status.AVAILABLE, result.status);
        assertFalse(new File(root, manifest.packId).exists());
    }

}
