package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Semantic mascot event contract enforcing interrupt policy, reduced motion, and secret safety.
 */
public final class MascotEvent {

    public enum Type {
        IDLE,
        WELCOME,
        THINK,
        SPEAK,
        SUCCESS,
        ERROR,
        OFFLINE,
        WEATHER_CAUTION,
        REASSURE,
        REST
    }

    public enum InterruptPolicy {
        QUEUE,
        PREEMPT_IF_HIGHER,
        DROP_IF_BUSY
    }

    private final Type type;
    private final int priority;
    private final InterruptPolicy interruptPolicy;
    private final boolean reducedMotionOnly;
    private final String accessibleCue;

    public MascotEvent(
            Type type,
            int priority,
            InterruptPolicy interruptPolicy,
            boolean reducedMotionOnly,
            String accessibleCue) {
        this.type = Objects.requireNonNull(type, "type");
        if (priority < 0 || priority > 100) {
            throw new IllegalArgumentException("priority must be in 0..100");
        }
        this.priority = priority;
        this.interruptPolicy = Objects.requireNonNull(interruptPolicy, "interruptPolicy");
        this.reducedMotionOnly = reducedMotionOnly;
        if (accessibleCue != null) {
            String trimmed = accessibleCue.trim();
            if (trimmed.contains("AIza") || trimmed.contains("Bearer ")) {
                throw new IllegalArgumentException("MascotEvent must never carry credentials or tokens");
            }
            this.accessibleCue = trimmed.isEmpty() ? null : trimmed;
        } else {
            this.accessibleCue = null;
        }
    }

    public Type getType() { return type; }
    public int getPriority() { return priority; }
    public InterruptPolicy getInterruptPolicy() { return interruptPolicy; }
    public boolean isReducedMotionOnly() { return reducedMotionOnly; }
    public String getAccessibleCue() { return accessibleCue; }
}
