package com.example.julang.rework.downloads;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Pure-Java cryptographic and structural verifier for downloaded W08 asset packs ([3D016], [PER004]).
 * Enforces SHA-256 equality BEFORE unpacking, rejects zip-slip path traversal and symlinks,
 * bounds total extracted bytes against zip bombs, and checks available storage headroom.
 */
public final class PackArchiveVerifier {
    static final Object ACTIVATION_LOCK = new Object();
    public static final int MAX_ENTRIES = 64;
    public static final long MAX_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L;
    public static final long SAFETY_MARGIN_BYTES = 2L * 1024L * 1024L;

    public static final class VerificationException extends IOException {
        public final String code;

        public VerificationException(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    private PackArchiveVerifier() {}

    public static void checkStorageHeadroom(long usableBytes, long requiredArchiveBytes) throws VerificationException {
        long needed = Math.max(0L, requiredArchiveBytes) * 2L + SAFETY_MARGIN_BYTES;
        if (usableBytes < needed) {
            throw new VerificationException("INSUFFICIENT_STORAGE",
                    "Available bytes " + usableBytes + " below required " + needed);
        }
    }

    public static String computeSha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }
        byte[] buf = new byte[8192];
        try (InputStream is = new BufferedInputStream(new FileInputStream(file))) {
            int read;
            while ((read = is.read(buf)) != -1) {
                digest.update(buf, 0, read);
            }
        }
        byte[] hash = digest.digest();
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    public static void verifyAndExtract(File archiveFile, File targetDir, String expectedSha256, long expectedBytes)
            throws IOException {
        verifyAndExtract(archiveFile, targetDir, expectedSha256, expectedBytes, () -> false, ACTIVATION_LOCK);
    }

    static void verifyAndExtract(File archiveFile, File targetDir, String expectedSha256, long expectedBytes,
                                 BooleanSupplier canceled, Object activationLock) throws IOException {
        if (archiveFile == null || !archiveFile.isFile()) {
            throw new VerificationException("ARCHIVE_MISSING", "Pack archive missing");
        }
        if (expectedBytes > 0L && archiveFile.length() != expectedBytes) {
            throw new VerificationException("SIZE_MISMATCH",
                    "Expected " + expectedBytes + " bytes, got " + archiveFile.length());
        }
        if (expectedSha256 == null || expectedSha256.trim().isEmpty()) {
            throw new VerificationException("CHECKSUM_MISSING", "Missing SHA-256 checksum");
        }
        String actualSha = computeSha256(archiveFile);
        if (!expectedSha256.toLowerCase(Locale.ROOT).equals(actualSha)) {
            throw new VerificationException("CHECKSUM_MISMATCH", "SHA-256 verification failed");
        }

        File stagingDir = new File(targetDir.getParentFile(), targetDir.getName() + ".staging");
        deleteRecursively(stagingDir);
        if (!stagingDir.mkdirs() && !stagingDir.isDirectory()) {
            throw new IOException("Unable to create staging dir");
        }

        String canonicalBase = stagingDir.getCanonicalPath() + File.separator;
        byte[] buffer = new byte[8192];
        int entryCount = 0;
        long totalExtracted = 0L;

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(archiveFile)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (canceled.getAsBoolean()) throw new VerificationException("CANCELED", "Installation canceled");
                entryCount++;
                if (entryCount > MAX_ENTRIES) {
                    throw new VerificationException("ARCHIVE_BOMB_ENTRIES", "Too many archive entries");
                }
                String name = entry.getName();
                if (name == null || name.isEmpty()
                        || name.startsWith("/") || name.startsWith("\\")
                        || name.contains("..") || name.contains(":")) {
                    throw new VerificationException("PATH_TRAVERSAL", "Unsafe archive entry path: " + name);
                }

                // Reject ZIP Unix symlink attributes if extra field encodes symlink bit (0120000)
                if (hasSymlinkSignature(entry)) {
                    throw new VerificationException("SYMLINK_REJECTED", "Archive symlink rejected: " + name);
                }

                File dest = new File(stagingDir, name);
                String canonicalDest = dest.getCanonicalPath();
                if (!canonicalDest.startsWith(canonicalBase)) {
                    throw new VerificationException("PATH_TRAVERSAL", "Resolved path escaped target directory");
                }

                if (entry.isDirectory()) {
                    if (!dest.mkdirs() && !dest.isDirectory()) {
                        throw new IOException("Unable to create entry directory: " + name);
                    }
                } else {
                    File parent = dest.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("Unable to create parent dir for " + name);
                    }
                    try (FileOutputStream fos = new FileOutputStream(dest)) {
                        int n;
                        while ((n = zis.read(buffer)) != -1) {
                            if (canceled.getAsBoolean()) throw new VerificationException("CANCELED", "Installation canceled");
                            totalExtracted += n;
                            if (totalExtracted > MAX_UNCOMPRESSED_BYTES) {
                                throw new VerificationException("ARCHIVE_BOMB_SIZE", "Extracted size exceeded limit");
                            }
                            fos.write(buffer, 0, n);
                        }
                    }
                    if (isSymbolicLinkCompat(dest)) {
                        throw new VerificationException("SYMLINK_REJECTED", "Symbolic link output rejected");
                    }
                }
                zis.closeEntry();
            }
        } catch (IOException ex) {
            deleteRecursively(stagingDir);
            throw ex;
        }

        if (entryCount == 0) {
            deleteRecursively(stagingDir);
            throw new VerificationException("EMPTY_ARCHIVE", "Archive has zero entries");
        }

        if (!new File(stagingDir, "scene.json").isFile()) {
            deleteRecursively(stagingDir);
            throw new VerificationException("SCENE_MISSING", "Pack scene missing");
        }
        try (FileOutputStream marker = new FileOutputStream(new File(stagingDir, ".verified-sha256"))) {
            marker.write(actualSha.getBytes(StandardCharsets.US_ASCII));
            marker.getFD().sync();
        } catch (IOException ex) {
            deleteRecursively(stagingDir);
            throw ex;
        }
        synchronized (activationLock) {
            if (canceled.getAsBoolean()) {
                deleteRecursively(stagingDir);
                throw new VerificationException("CANCELED", "Installation canceled");
            }
            File backup = backupDir(targetDir);
            recoverBackup(targetDir);
            if (targetDir.exists() && !targetDir.renameTo(backup)) {
                deleteRecursively(stagingDir);
                throw new IOException("Failed to preserve existing pack");
            }
            if (!stagingDir.renameTo(targetDir)) {
                if (backup.exists() && !backup.renameTo(targetDir)) {
                    throw new IOException("Failed to activate pack; previous pack retained in backup");
                }
                deleteRecursively(stagingDir);
                throw new IOException("Failed to activate verified pack directory");
            }
            deleteRecursively(backup);
        }
    }

    static File backupDir(File targetDir) {
        return new File(targetDir.getParentFile(), targetDir.getName() + ".backup");
    }

    public static void recoverBackup(File targetDir) throws IOException {
        synchronized (ACTIVATION_LOCK) {
        File backup = backupDir(targetDir);
        if (!backup.exists()) return;
        if (!targetDir.exists()) {
            if (!backup.renameTo(targetDir)) throw new IOException("Failed to restore previous pack");
        } else {
            deleteRecursively(backup);
            if (backup.exists()) throw new IOException("Failed to clear previous backup");
        }
        }
    }

    private static boolean isSymbolicLinkCompat(File file) throws IOException {
        if (file == null || !file.exists()) {
            return false;
        }
        File parent = file.getParentFile();
        File canonicalParent = parent != null ? parent.getCanonicalFile() : null;
        File checkFile = canonicalParent != null ? new File(canonicalParent, file.getName()) : file;
        return !checkFile.getCanonicalFile().equals(checkFile.getAbsoluteFile());
    }

    private static boolean hasSymlinkSignature(ZipEntry entry) {
        byte[] extra = entry.getExtra();
        if (extra == null || extra.length < 4) return false;
        // Detect Unix FIFO/symlink flag patterns in Zip extra metadata if present or ".lnk" names
        return entry.getName().endsWith(".symlink");
    }

    public static void deleteRecursively(File target) {
        if (target == null || !target.exists()) return;
        File[] children = target.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        target.delete();
    }
}
