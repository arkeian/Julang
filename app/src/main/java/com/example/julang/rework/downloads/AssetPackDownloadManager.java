package com.example.julang.rework.downloads;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.io.RandomAccessFile;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resumable, storage-safe, SHA-256-verified asset pack download & lifecycle manager ([3D016], [3D017], [PER003]).
 * Designed in pure Java for full deterministic JVM unit testing of HTTP Range resume, cancellation,
 * Wi-Fi-only gating, corruption rejection, and pack deletion.
 */
public final class AssetPackDownloadManager {

    public enum Status {
        AVAILABLE,
        WAITING_WIFI,
        DOWNLOADING,
        PAUSED,
        VERIFYING,
        INSTALLED,
        FAILED,
        INSUFFICIENT_STORAGE
    }

    public static final class PackState {
        public final AssetPackManifest manifest;
        public final Status status;
        public final long downloadedBytes;
        public final int percent;
        public final String lastErrorCode;

        public PackState(AssetPackManifest manifest, Status status, long downloadedBytes, String lastErrorCode) {
            this.manifest = manifest;
            this.status = status;
            this.downloadedBytes = downloadedBytes;
            long total = manifest == null ? 0L : Math.max(1L, manifest.byteSize);
            this.percent = status == Status.INSTALLED
                    ? 100
                    : (int) Math.min(100L, Math.max(0L, (downloadedBytes * 100L) / total));
            this.lastErrorCode = lastErrorCode;
        }
    }

    public interface Transport {
        /**
         * Opens a byte range starting at {@code offsetBytes} and writes chunks into {@code consumer}.
         * Returns the content length read or total bytes written in this transfer.
         */
        void downloadRange(
                AssetPackManifest manifest,
                long offsetBytes,
                RangeConsumer consumer,
                CancellationCheck canceled) throws IOException;
    }

    public interface RangeConsumer {
        void onChunk(byte[] data, int length) throws IOException;
    }

    public interface CancellationCheck {
        boolean isCanceledOrPaused();
    }

    public interface Observer {
        void onStateChanged(PackState nextState);
    }

    private final Object activationLock = PackArchiveVerifier.ACTIVATION_LOCK;
    private final File packsRootDir;
    private final Transport transport;
    private final Map<String, PackState> states = new ConcurrentHashMap<>();
    private final Map<String, Boolean> pauseFlags = new ConcurrentHashMap<>();
    private final Map<String, Boolean> cancelFlags = new ConcurrentHashMap<>();

    public AssetPackDownloadManager(File packsRootDir, Transport transport) {
        this.packsRootDir = packsRootDir;
        this.transport = transport;
    }

    private static void validateManifest(AssetPackManifest manifest) {
        if (manifest == null || manifest.packId == null
                || !manifest.packId.matches("[a-zA-Z0-9_-]{1,64}") || manifest.byteSize <= 0) {
            throw new IllegalArgumentException("Invalid asset pack manifest");
        }
    }

    public PackState inspectInitialState(AssetPackManifest manifest) {
        validateManifest(manifest);
        File installedDir = new File(packsRootDir, manifest.packId);
        File partialFile = new File(packsRootDir, manifest.packId + ".part");
        Status initial = Status.AVAILABLE;
        long bytes = 0L;
        synchronized (activationLock) {
            try {
                PackArchiveVerifier.recoverBackup(installedDir);
            } catch (IOException ignored) {
                return update(manifest, Status.FAILED, 0L, "RECOVERY_ERROR", null);
            }
        }
        if (isVerifiedInstall(installedDir, manifest)) {
            initial = Status.INSTALLED;
            bytes = manifest.byteSize;
        } else if (partialFile.isFile()) {
            initial = Status.PAUSED;
            bytes = partialFile.length();
        }
        PackState s = new PackState(manifest, initial, bytes, null);
        states.put(manifest.packId, s);
        return s;
    }

    private boolean isVerifiedInstall(File directory, AssetPackManifest manifest) {
        File marker = new File(directory, ".verified-sha256");
        if (!new File(directory, "scene.json").isFile() || manifest.sha256 == null) return false;
        try (InputStream in = new java.io.FileInputStream(marker)) {
            byte[] data = new byte[65];
            int count = in.read(data);
            return count == 64 && in.read() == -1
                    && manifest.sha256.equalsIgnoreCase(new String(data, 0, count, StandardCharsets.US_ASCII));
        } catch (IOException ignored) {
            return false;
        }
    }

    public PackState getState(String packId) {
        return states.get(packId);
    }

    public PackState startOrResume(
            AssetPackManifest manifest,
            boolean wifiOnly,
            boolean isOnUnmeteredNetwork,
            long usableStorageBytes,
            Observer observer) {
        validateManifest(manifest);
        if (wifiOnly && !isOnUnmeteredNetwork) {
            return update(manifest, Status.WAITING_WIFI, partialLength(manifest), null, observer);
        }

        try {
            PackArchiveVerifier.checkStorageHeadroom(usableStorageBytes, manifest.byteSize);
        } catch (PackArchiveVerifier.VerificationException ex) {
            return update(manifest, Status.INSUFFICIENT_STORAGE, 0L, ex.code, observer);
        }

        pauseFlags.put(manifest.packId, Boolean.FALSE);
        cancelFlags.put(manifest.packId, Boolean.FALSE);

        if (!packsRootDir.exists()) {
            packsRootDir.mkdirs();
        }

        File partFile = new File(packsRootDir, manifest.packId + ".part");
        long existingBytes = partFile.isFile() ? partFile.length() : 0L;
        if (existingBytes > manifest.byteSize && manifest.byteSize > 0L) {
            partFile.delete();
            existingBytes = 0L;
        }

        update(manifest, Status.DOWNLOADING, existingBytes, null, observer);
        final long[] offset = new long[]{existingBytes};

        try (RandomAccessFile raf = new RandomAccessFile(partFile, "rw")) {
            raf.seek(existingBytes);
            transport.downloadRange(
                    manifest,
                    existingBytes,
                    (data, len) -> {
                        if (len < 0 || len > data.length || len > manifest.byteSize - offset[0]) {
                            throw new IOException("Download exceeds declared size");
                        }
                        raf.write(data, 0, len);
                        offset[0] += len;
                        update(manifest, Status.DOWNLOADING, offset[0], null, observer);
                    },
                    () -> Boolean.TRUE.equals(pauseFlags.get(manifest.packId))
                            || Boolean.TRUE.equals(cancelFlags.get(manifest.packId))
            );
        } catch (IOException ex) {
            if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
                partFile.delete();
                return update(manifest, Status.AVAILABLE, 0L, null, observer);
            }
            if (Boolean.TRUE.equals(pauseFlags.get(manifest.packId))) {
                return update(manifest, Status.PAUSED, offset[0], null, observer);
            }
            return update(manifest, Status.FAILED, offset[0], "DOWNLOAD_ERROR", observer);
        }

        if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
            partFile.delete();
            return update(manifest, Status.AVAILABLE, 0L, null, observer);
        }
        if (Boolean.TRUE.equals(pauseFlags.get(manifest.packId))) {
            return update(manifest, Status.PAUSED, offset[0], null, observer);
        }

        update(manifest, Status.VERIFYING, offset[0], null, observer);
        File targetDir = new File(packsRootDir, manifest.packId);
        try {
            PackArchiveVerifier.verifyAndExtract(partFile, targetDir, manifest.sha256, manifest.byteSize,
                    () -> Boolean.TRUE.equals(cancelFlags.get(manifest.packId))
                            || Boolean.TRUE.equals(pauseFlags.get(manifest.packId)), activationLock);
            synchronized (activationLock) {
                partFile.delete();
                if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
                    return update(manifest, Status.AVAILABLE, 0L, null, observer);
                }
                return update(manifest, Status.INSTALLED, manifest.byteSize, null, observer);
            }
        } catch (PackArchiveVerifier.VerificationException ex) {
            if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
                partFile.delete();
                return update(manifest, Status.AVAILABLE, 0L, null, observer);
            }
            if ("CANCELED".equals(ex.code)) {
                if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
                    partFile.delete();
                    return update(manifest, Status.AVAILABLE, 0L, null, observer);
                }
                return update(manifest, Status.PAUSED, partialLength(manifest), null, observer);
            }
            partFile.delete();
            return update(manifest, Status.FAILED, 0L, ex.code, observer);
        } catch (IOException ex) {
            if (Boolean.TRUE.equals(cancelFlags.get(manifest.packId))) {
                partFile.delete();
                return update(manifest, Status.AVAILABLE, 0L, null, observer);
            }
            partFile.delete();
            return update(manifest, Status.FAILED, 0L, "EXTRACT_ERROR", observer);
        }
    }

    public PackState pause(AssetPackManifest manifest, Observer observer) {
        validateManifest(manifest);
        pauseFlags.put(manifest.packId, Boolean.TRUE);
        return update(manifest, Status.PAUSED, partialLength(manifest), null, observer);
    }

    public PackState cancel(AssetPackManifest manifest, Observer observer) {
        validateManifest(manifest);
        cancelFlags.put(manifest.packId, Boolean.TRUE);
        File partFile = new File(packsRootDir, manifest.packId + ".part");
        partFile.delete();
        return update(manifest, Status.AVAILABLE, 0L, null, observer);
    }

    public PackState deleteInstalled(AssetPackManifest manifest, Observer observer) {
        validateManifest(manifest);
        synchronized (activationLock) {
            cancelFlags.put(manifest.packId, Boolean.TRUE);
            new File(packsRootDir, manifest.packId + ".part").delete();
            File target = new File(packsRootDir, manifest.packId);
            PackArchiveVerifier.deleteRecursively(target);
            PackArchiveVerifier.deleteRecursively(PackArchiveVerifier.backupDir(target));
            return update(manifest, Status.AVAILABLE, 0L, null, observer);
        }
    }

    private long partialLength(AssetPackManifest manifest) {
        File p = new File(packsRootDir, manifest.packId + ".part");
        return p.isFile() ? p.length() : 0L;
    }

    private PackState update(
            AssetPackManifest manifest,
            Status status,
            long downloaded,
            String errorCode,
            Observer observer) {
        PackState s = new PackState(manifest, status, downloaded, errorCode);
        states.put(manifest.packId, s);
        if (observer != null) observer.onStateChanged(s);
        return s;
    }
}
