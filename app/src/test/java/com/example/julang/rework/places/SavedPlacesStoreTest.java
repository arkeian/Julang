package com.example.julang.rework.places;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class SavedPlacesStoreTest {
    /** Real temporary disk, no Android/platform atomic-write claim in this JVM harness. */
    private static final class Disk implements SavedPlacesStore.Storage {
        final Path root = Files.createTempDirectory("w05-saves-");
        boolean failWrite;
        Disk() throws IOException { }
        public byte[] read(String key) throws IOException {
            Path p = root.resolve(key); return Files.exists(p) ? Files.readAllBytes(p) : null;
        }
        public void write(String key, byte[] bytes) throws IOException {
            if (failWrite) throw new IOException("injected disk failure");
            Files.write(root.resolve(key), bytes);
        }
        public void delete(String key) throws IOException { Files.deleteIfExists(root.resolve(key)); }
    }
    private CanonicalPlaceRepository catalog() {
        return CanonicalPlaceRepository.fromLegacyJson("[{\"id\":\"borobudur\",\"name\":\"Borobudur\",\"category\":\"Candi\"},{\"id\":\"prambanan\",\"name\":\"Prambanan\",\"category\":\"Candi\"}]");
    }
    @Test public void accountAndGuestSelectionsSurviveOfflineRestartWithoutTransfer() throws Exception {
        Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
        SavedPlacesStore.Session a = store.open("account_a");
        a.set("borobudur", true, catalog()); a.set("borobudur", true, catalog());
        store.open("guest_local").set("prambanan", true, catalog());
        a.close();
        assertThrows(IOException.class, () -> a.set("prambanan", true, catalog()));
        SavedPlacesStore restart = new SavedPlacesStore(disk);
        assertEquals(Collections.singleton("borobudur"), restart.open("account_a").load().ids);
        assertTrue(restart.open("account_b").load().ids.isEmpty());
        assertEquals(Collections.singleton("prambanan"), restart.open("guest_local").load().ids);
        String filename = disk.root.toFile().list()[0];
        assertTrue(filename.matches("[a-f0-9]{64}\\.json"));
        String json = Files.readString(disk.root.resolve(filename));
        assertFalse(json.contains("account_")); assertFalse(json.contains("displayName"));
    }
    @Test public void missingIdsAreRetainedSortedAndRemovableWithoutAnotherCatalog() throws Exception {
        Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
        SavedPlacesStore.Session a = store.open("account_a");
        a.set("prambanan", true, catalog()); a.set("borobudur", true, catalog());
        CanonicalPlaceRepository partial = CanonicalPlaceRepository.fromLegacyJson("[]");
        assertEquals(Arrays.asList("borobudur", "prambanan"), a.load().missing(partial));
        assertThrows(IllegalArgumentException.class, () -> a.set("unknown_place", true, partial));
        a.set("borobudur", false, partial);
        assertEquals(Collections.singleton("prambanan"), a.load().ids);
        assertNotNull(catalog().findById(a.load().ids.iterator().next()));
    }
    @Test public void clearAndAccountPurgeDoNotAffectOthersAndRevokeQueuedSessions() throws Exception {
        Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
        SavedPlacesStore.Session a = store.open("account_a"), b = store.open("account_b");
        a.set("borobudur", true, catalog()); b.set("prambanan", true, catalog());
        a.clear(); assertTrue(a.load().ids.isEmpty());
        a.set("borobudur", true, catalog()); store.purgeAccount("account_a");
        assertThrows(IOException.class, () -> a.set("borobudur", true, catalog()));
        assertTrue(new SavedPlacesStore(disk).open("account_a").load().ids.isEmpty());
        assertEquals(Collections.singleton("prambanan"), b.load().ids);
    }
    @Test public void duplicateIdsNormalizeAndUnsupportedOrMalformedDataNeedsExplicitReset() throws Exception {
        for (String bad : Arrays.asList("{", "null", "[]", "{\"version\":1,\"placeIds\":[\"../bad\"]}", "{\"version\":1,\"placeIds\":[7]}", "{\"version\":1,\"placeIds\":[],\"account\":\"personal\"}", "{\"version\":\"1\",\"placeIds\":[]}", "{\"version\":1,\"placeIds\":[]} trailing")) {
            Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
            disk.write(SavedPlacesStore.storageKey("account_a"), bad.getBytes(StandardCharsets.UTF_8));
            SavedPlacesStore.Session a = store.open("account_a");
            assertEquals(bad, SavedPlacesStore.Status.CORRUPT, a.load().status);
            assertThrows(IOException.class, () -> a.set("borobudur", true, catalog()));
            assertEquals(bad, new String(disk.read(SavedPlacesStore.storageKey("account_a")), StandardCharsets.UTF_8));
            a.clear(); assertEquals(SavedPlacesStore.Status.READY, a.load().status);
        }
        Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
        disk.write(SavedPlacesStore.storageKey("account_a"), "{\"version\":1,\"placeIds\":[\"prambanan\",\"borobudur\",\"prambanan\"]}".getBytes(StandardCharsets.UTF_8));
        assertEquals(Arrays.asList("borobudur", "prambanan"), new ArrayList<>(store.open("account_a").load().ids));
        disk.write(SavedPlacesStore.storageKey("account_a"), "{\"version\":2,\"placeIds\":[]}".getBytes(StandardCharsets.UTF_8));
        assertEquals(SavedPlacesStore.Status.UNSUPPORTED_VERSION, store.open("account_a").load().status);
        assertThrows(IOException.class, () -> store.open("account_a").set("borobudur", true, catalog()));
    }
    @Test public void failedWritesKeepPreviousSelectionAndRetryIsIdempotent() throws Exception {
        Disk disk = new Disk(); SavedPlacesStore.Session a = new SavedPlacesStore(disk).open("account_a");
        a.set("borobudur", true, catalog()); disk.failWrite = true;
        assertThrows(IOException.class, () -> a.set("prambanan", true, catalog()));
        assertEquals(Collections.singleton("borobudur"), a.load().ids);
        disk.failWrite = false; a.set("prambanan", true, catalog()); a.set("prambanan", true, catalog());
        assertEquals(2, a.load().ids.size());
    }
    @Test public void unsafeScopesAndOversizedFilesAreRejected() throws Exception {
        Disk disk = new Disk(); SavedPlacesStore store = new SavedPlacesStore(disk);
        assertThrows(IllegalArgumentException.class, () -> store.open("../account"));
        disk.write(SavedPlacesStore.storageKey("account_a"), new byte[SavedPlacesStore.MAX_BYTES + 1]);
        assertEquals(SavedPlacesStore.Status.CORRUPT, store.open("account_a").load().status);
        assertThrows(UnsupportedOperationException.class, () -> store.open("account_b").load().ids.add("borobudur"));
    }
}
