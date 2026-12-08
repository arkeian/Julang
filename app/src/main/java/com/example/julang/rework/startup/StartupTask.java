package com.example.julang.rework.startup;

import com.example.julang.rework.core.contracts.ContractIds;

import java.util.Objects;

/**
 * Measurable initialization step for the Julang startup sequence ([L007], [L009]).
 */
public final class StartupTask {

    @FunctionalInterface
    public interface Work {
        /** Runs initialization task synchronously on caller/worker thread. */
        void run() throws Exception;
    }

    public final String id;
    public final String statusIndonesian;
    public final int weight;
    public final boolean required;
    public final long timeoutMs;
    public final Work work;

    public StartupTask(
            String id,
            String statusIndonesian,
            int weight,
            boolean required,
            long timeoutMs,
            Work work) {
        this.id = ContractIds.requireValidId("id", id);
        this.statusIndonesian = ContractIds.requireNonBlank("statusIndonesian", statusIndonesian);
        this.weight = Math.max(1, weight);
        this.required = required;
        this.timeoutMs = Math.max(50L, timeoutMs);
        this.work = Objects.requireNonNull(work, "work");
    }
}
