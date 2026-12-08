package com.example.julang.rework.places;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;

/** Platform-private, backup-excluded atomic storage. Singleton serializes read/modify/write and purge. */
public final class AndroidSavedPlacesStore {
    private static SavedPlacesStore instance;
    private AndroidSavedPlacesStore() { }
    public static synchronized SavedPlacesStore create(Context context) throws IOException {
        if (instance == null) {
            File root = new File(context.getApplicationContext().getNoBackupFilesDir(), "rw_places_saved");
            if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Saved places storage unavailable");
            instance = new SavedPlacesStore(new SavedPlacesStore.Storage() {
                private AtomicFile file(String key) throws IOException {
                    if (!key.matches("[a-f0-9]{64}\\.json")) throw new IOException("Invalid storage key");
                    return new AtomicFile(new File(root, key));
                }
                public byte[] read(String key) throws IOException {
                    AtomicFile file = file(key);
                    // openRead recovers an interrupted AtomicFile write; don't skip its backup.
                    try (InputStream input = file.openRead(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                        byte[] buffer = new byte[4096]; int n;
                        while ((n = input.read(buffer)) != -1) {
                            out.write(buffer, 0, n);
                            if (out.size() > SavedPlacesStore.MAX_BYTES) return new byte[SavedPlacesStore.MAX_BYTES + 1];
                        }
                        return out.toByteArray();
                    } catch (FileNotFoundException e) {
                        if (file.getBaseFile().exists() || new File(file.getBaseFile().getPath() + ".bak").exists()) throw e;
                        return null;
                    }
                }
                public void write(String key, byte[] value) throws IOException {
                    AtomicFile file = file(key); FileOutputStream output = file.startWrite();
                    try {
                        output.write(value); output.getFD().sync(); file.finishWrite(output);
                    } catch (IOException | RuntimeException e) { file.failWrite(output); throw e; }
                }
                public void delete(String key) throws IOException {
                    AtomicFile file = file(key); file.delete();
                    if (file.getBaseFile().exists() || new File(file.getBaseFile().getPath() + ".bak").exists()
                            || new File(file.getBaseFile().getPath() + ".new").exists()) throw new IOException("Saved places deletion failed");
                }
            });
        }
        return instance;
    }
    /** Worker-thread W03 local-account-deletion hook, including guest data reset if requested. */
    public static void purgeAccount(Context context, String accountId) throws IOException {
        create(context).purgeAccount(accountId);
    }
}
