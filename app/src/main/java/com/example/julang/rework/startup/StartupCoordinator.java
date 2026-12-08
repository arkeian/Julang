package com.example.julang.rework.startup;

import com.example.julang.rework.core.contracts.AppResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Truthful startup orchestrator bound to real initialization tasks with zero artificial delay,
 * indeterminate support when total weight is unknown, offline/optional resilience, retry,
 * and state restoration across process death ([L006]-[L009], [L021]).
 */
public final class StartupCoordinator {

    public static final class ProgressSnapshot {
        public final int percent;
        public final boolean indeterminate;
        public final String statusTextIndonesian;
        public final AppResult.State outcomeState;
        public final String failedTaskId;
        public final boolean degradedOfflineMode;
        public final int completedTaskCount;
        public final int totalTaskCount;

        public ProgressSnapshot(
                int percent,
                boolean indeterminate,
                String statusTextIndonesian,
                AppResult.State outcomeState,
                String failedTaskId,
                boolean degradedOfflineMode,
                int completedTaskCount,
                int totalTaskCount) {
            this.percent = Math.max(0, Math.min(100, percent));
            this.indeterminate = indeterminate;
            this.statusTextIndonesian = statusTextIndonesian;
            this.outcomeState = outcomeState;
            this.failedTaskId = failedTaskId;
            this.degradedOfflineMode = degradedOfflineMode;
            this.completedTaskCount = completedTaskCount;
            this.totalTaskCount = totalTaskCount;
        }
    }

    public interface Listener {
        void onProgress(ProgressSnapshot snapshot);
    }

    private final List<StartupTask> tasks = new ArrayList<>();
    private final boolean knownTotalWeight;
    private ProgressSnapshot lastSnapshot;

    public StartupCoordinator(List<StartupTask> tasks, boolean knownTotalWeight) {
        if (tasks != null) {
            this.tasks.addAll(tasks);
        }
        this.knownTotalWeight = knownTotalWeight && !this.tasks.isEmpty();
        this.lastSnapshot = new ProgressSnapshot(
                0,
                !this.knownTotalWeight,
                "Menyiapkan Julang...",
                AppResult.State.LOADING,
                null,
                false,
                0,
                this.tasks.size());
    }

    public synchronized ProgressSnapshot getLastSnapshot() {
        return lastSnapshot;
    }

    public synchronized void restoreSnapshot(ProgressSnapshot saved) {
        if (saved != null) {
            this.lastSnapshot = saved;
        }
    }

    /**
     * Executes remaining initialization steps synchronously on the caller's background executor.
     * Completes immediately without any artificial post-completion delay ([L008]).
     */
    public AppResult<ProgressSnapshot> executeAll(Listener listener) {
        if (tasks.isEmpty()) {
            ProgressSnapshot done = new ProgressSnapshot(
                    100, false, "Siap menjelajah Nusantara!", AppResult.State.SUCCESS,
                    null, false, 0, 0);
            updateAndNotify(done, listener);
            return AppResult.success(done);
        }

        int totalWeight = 0;
        for (StartupTask t : tasks) {
            totalWeight += t.weight;
        }

        ExecutorService stepExec = Executors.newSingleThreadExecutor();
        try {
            int startIndex = Math.max(0, Math.min(tasks.size(), lastSnapshot.completedTaskCount));
            int completedWeight = 0;
            for (int i = 0; i < startIndex; i++) {
                completedWeight += tasks.get(i).weight;
            }
            boolean degraded = lastSnapshot.degradedOfflineMode;

            for (int i = startIndex; i < tasks.size(); i++) {
                StartupTask task = tasks.get(i);
                int currentPercent = knownTotalWeight ? (completedWeight * 100) / totalWeight : 0;
                updateAndNotify(new ProgressSnapshot(
                        currentPercent,
                        !knownTotalWeight,
                        task.statusIndonesian,
                        AppResult.State.LOADING,
                        null,
                        degraded,
                        i,
                        tasks.size()), listener);

                Future<?> f = stepExec.submit(() -> {
                    task.work.run();
                    return null;
                });
                try {
                    f.get(task.timeoutMs, TimeUnit.MILLISECONDS);
                } catch (TimeoutException te) {
                    f.cancel(true);
                    if (task.required) {
                        ProgressSnapshot err = new ProgressSnapshot(
                                currentPercent, !knownTotalWeight,
                                "Waktu memuat habis: " + task.statusIndonesian,
                                AppResult.State.ERROR, task.id, degraded, i, tasks.size());
                        updateAndNotify(err, listener);
                        return AppResult.error("Koneksi atau inisialisasi terlalu lama.", "timeout:" + task.id, true);
                    }
                    degraded = true;
                } catch (ExecutionException ee) {
                    if (task.required) {
                        ProgressSnapshot err = new ProgressSnapshot(
                                currentPercent, !knownTotalWeight,
                                "Gagal menyiapkan: " + task.statusIndonesian,
                                AppResult.State.ERROR, task.id, degraded, i, tasks.size());
                        updateAndNotify(err, listener);
                        return AppResult.error("Gagal memuat komponen wajib Julang.", "error:" + task.id, true);
                    }
                    // Optional online/secondary provider failure never blocks local features ([L009])
                    degraded = true;
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    ProgressSnapshot canceled = new ProgressSnapshot(
                            currentPercent, !knownTotalWeight, "Inisialisasi dibatalkan.",
                            AppResult.State.CANCELED, task.id, degraded, i, tasks.size());
                    updateAndNotify(canceled, listener);
                    return AppResult.canceled();
                }

                completedWeight += task.weight;
            }

            AppResult.State finalState = degraded ? AppResult.State.OFFLINE : AppResult.State.SUCCESS;
            String finalText = degraded
                    ? "Siap menjelajah (mode luring sebagian aktif)."
                    : "Siap menjelajah Nusantara!";
            ProgressSnapshot done = new ProgressSnapshot(
                    100, false, finalText, finalState, null, degraded, tasks.size(), tasks.size());
            updateAndNotify(done, listener);
            return degraded
                    ? AppResult.offline(done, finalText)
                    : AppResult.success(done);
        } finally {
            stepExec.shutdownNow();
        }
    }

    public List<StartupTask> getTasks() {
        return Collections.unmodifiableList(tasks);
    }

    private synchronized void updateAndNotify(ProgressSnapshot next, Listener listener) {
        this.lastSnapshot = Objects.requireNonNull(next, "next");
        if (listener != null) {
            listener.onProgress(next);
        }
    }
}
