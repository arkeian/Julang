package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Deterministic state machine governing mascot transitions, priority/interruption policies,
 * cross-fade blending without snap/drift, lifecycle power throttling, and sparse accessibility announcements
 * ([C008], [C014], [C017]-[C021], [L018]).
 */
public final class MascotStateMachine {

    public static final long DEFAULT_BLEND_MS = 220L;
    public static final int MAX_QUEUE_SIZE = 4;
    private static final long MIN_A11Y_ANNOUNCE_INTERVAL_MS = 4000L;

    public static final class RenderFrame {
        public final MascotAnimationState currentState;
        public final MascotPose pose;
        public final boolean activeLoopRunning;
        public final boolean companionVisible;
        public final String pendingAccessibleCue;

        public RenderFrame(
                MascotAnimationState currentState,
                MascotPose pose,
                boolean activeLoopRunning,
                boolean companionVisible,
                String pendingAccessibleCue) {
            this.currentState = currentState;
            this.pose = pose;
            this.activeLoopRunning = activeLoopRunning;
            this.companionVisible = companionVisible;
            this.pendingAccessibleCue = pendingAccessibleCue;
        }
    }

    private final Deque<MascotEvent> queue = new ArrayDeque<>();

    private MascotAnimationState currentState = MascotAnimationState.IDLE;
    private MascotAnimationState baselineLoopState = MascotAnimationState.IDLE;
    private int currentPriority = 0;
    private long stateStartedAtMs = 0L;
    private long lastTickMs = 0L;

    // Cross-fade snapshot taken at transition time to prevent snapping ([C014])
    private MascotPose blendFromPose = MascotPose.neutral();
    private long blendStartedAtMs = -1L;

    // Environment & preference gates
    private boolean reducedMotionEffective = false;
    private boolean decorativeAnimationAllowed = true;
    private boolean companionEnabled = true;
    private boolean attachedToUi = true;
    private boolean screenVisible = true;
    private boolean lowPowerMode = false;
    private boolean activeNavigation = false;

    private String pendingCue = null;
    private long lastA11yAnnouncementMs = -10_000L;

    public synchronized void applyPreferences(
            PreferencesContract.PreferencesSnapshot snapshot,
            float systemAnimatorScale) {
        PreferencesContract.PreferencesSnapshot s = snapshot == null
                ? PreferencesContract.PreferencesSnapshot.defaults() : snapshot;
        boolean sysOff = systemAnimatorScale <= 0f;
        this.reducedMotionEffective = s.reducedMotion || sysOff;
        this.decorativeAnimationAllowed = !this.reducedMotionEffective && s.decorativeAnimationEnabled;
        this.companionEnabled = s.mascotFloatingEnabled;
    }

    public synchronized void setLifecycleState(boolean attachedToUi, boolean screenVisible, boolean lowPowerMode) {
        this.attachedToUi = attachedToUi;
        this.screenVisible = screenVisible;
        this.lowPowerMode = lowPowerMode;
    }

    public synchronized void setActiveNavigation(boolean activeNavigation) {
        this.activeNavigation = activeNavigation;
        if (activeNavigation && !currentState.isLooping() && currentState != MascotAnimationState.ERROR) {
            // Immediately settle decorative transitions during active navigation safety mode ([L018])
            queue.clear();
            transitionTo(MascotAnimationState.IDLE, 0, lastTickMs, null);
        }
    }

    public synchronized void setBaselineLoopState(MascotAnimationState loopState, long nowMs) {
        if (loopState != null && loopState.isLooping()) {
            this.baselineLoopState = loopState;
            if (currentState.isLooping() && currentState != loopState) {
                transitionTo(loopState, 0, nowMs, null);
            }
        }
    }

    public synchronized void triggerExpressiveState(MascotAnimationState state, long nowMs) {
        if (state == null) {
            return;
        }
        if (state.isLooping()) {
            this.baselineLoopState = state;
            transitionTo(state, 0, nowMs, null);
        } else {
            transitionTo(state, 65, nowMs, null);
        }
    }

    public synchronized void enqueueEvent(MascotEvent event, long nowMs) {
        Objects.requireNonNull(event, "event");
        lastTickMs = Math.max(lastTickMs, nowMs);

        // Suppress decorative animations during turn-by-turn navigation ([L018], [MAP020])
        if (activeNavigation && event.getPriority() < 80) {
            return;
        }
        // Respect disabled decorative animation except high-priority semantic status ([C017])
        if (!decorativeAnimationAllowed && event.getType() == MascotEvent.Type.IDLE) {
            return;
        }

        MascotAnimationState target = MascotAnimationState.fromEventType(event.getType());
        if (event.isReducedMotionOnly() || reducedMotionEffective) {
            transitionTo(target, event.getPriority(), nowMs, event.getAccessibleCue());
            return;
        }

        switch (event.getInterruptPolicy()) {
            case DROP_IF_BUSY:
                if (currentState != baselineLoopState && !isFiniteComplete(nowMs)) {
                    return;
                }
                transitionTo(target, event.getPriority(), nowMs, event.getAccessibleCue());
                break;

            case PREEMPT_IF_HIGHER:
                if (currentState == baselineLoopState || isFiniteComplete(nowMs)
                        || event.getPriority() >= currentPriority) {
                    transitionTo(target, event.getPriority(), nowMs, event.getAccessibleCue());
                } else if (queue.size() < MAX_QUEUE_SIZE) {
                    queue.offerLast(event);
                }
                break;

            case QUEUE:
            default:
                if (currentState == baselineLoopState || isFiniteComplete(nowMs)) {
                    transitionTo(target, event.getPriority(), nowMs, event.getAccessibleCue());
                } else {
                    if (queue.size() >= MAX_QUEUE_SIZE) {
                        queue.pollFirst();
                    }
                    queue.offerLast(event);
                }
                break;
        }
    }

    public synchronized void triggerDirectState(MascotAnimationState state, int priority, long nowMs) {
        Objects.requireNonNull(state, "state");
        lastTickMs = Math.max(lastTickMs, nowMs);
        transitionTo(state, priority, nowMs, null);
    }

    public synchronized void cancelAll(long nowMs) {
        queue.clear();
        pendingCue = null;
        transitionTo(baselineLoopState, 0, nowMs, null);
    }

    public synchronized RenderFrame step(long nowMs) {
        lastTickMs = Math.max(lastTickMs, nowMs);

        if (!currentState.isLooping() && isFiniteComplete(nowMs)) {
            if (!queue.isEmpty()) {
                MascotEvent next = queue.pollFirst();
                transitionTo(MascotAnimationState.fromEventType(next.getType()),
                        next.getPriority(), nowMs, next.getAccessibleCue());
            } else {
                transitionTo(baselineLoopState, 0, nowMs, null);
            }
        }

        boolean animateFrames = attachedToUi
                && screenVisible
                && !lowPowerMode
                && !reducedMotionEffective
                && (decorativeAnimationAllowed || !currentState.isLooping());

        long elapsed = Math.max(0L, nowMs - stateStartedAtMs);
        MascotPose targetPose = MascotPoseEvaluator.evaluate(currentState, elapsed, !animateFrames);
        MascotPose finalPose;
        if (animateFrames && blendStartedAtMs >= 0L) {
            long blendElapsed = Math.max(0L, nowMs - blendStartedAtMs);
            if (blendElapsed < DEFAULT_BLEND_MS) {
                float alpha = blendElapsed / (float) DEFAULT_BLEND_MS;
                finalPose = MascotPose.blend(blendFromPose, targetPose, alpha);
            } else {
                blendStartedAtMs = -1L;
                finalPose = targetPose;
            }
        } else {
            finalPose = targetPose;
        }

        String cueToEmit = null;
        if (pendingCue != null && (nowMs - lastA11yAnnouncementMs) >= MIN_A11Y_ANNOUNCE_INTERVAL_MS) {
            cueToEmit = pendingCue;
            lastA11yAnnouncementMs = nowMs;
        }
        pendingCue = null;

        return new RenderFrame(currentState, finalPose, animateFrames, companionEnabled, cueToEmit);
    }

    private void transitionTo(MascotAnimationState nextState, int priority, long nowMs, String accessibleCue) {
        if (nextState == currentState && currentState.isLooping()) {
            currentPriority = priority;
            return;
        }
        long elapsed = Math.max(0L, nowMs - stateStartedAtMs);
        MascotPose currentEvaluated = MascotPoseEvaluator.evaluate(
                currentState, elapsed, reducedMotionEffective || !decorativeAnimationAllowed);
        if (blendStartedAtMs >= 0L) {
            long blendElapsed = Math.max(0L, nowMs - blendStartedAtMs);
            if (blendElapsed < DEFAULT_BLEND_MS) {
                currentEvaluated = MascotPose.blend(
                        blendFromPose, currentEvaluated, blendElapsed / (float) DEFAULT_BLEND_MS);
            }
        }
        this.blendFromPose = currentEvaluated;
        this.blendStartedAtMs = nowMs;
        this.currentState = nextState;
        this.currentPriority = priority;
        this.stateStartedAtMs = nowMs;
        if (accessibleCue != null && !accessibleCue.trim().isEmpty()) {
            this.pendingCue = accessibleCue.trim();
        }
    }

    private boolean isFiniteComplete(long nowMs) {
        return !currentState.isLooping() && (nowMs - stateStartedAtMs) >= currentState.defaultDurationMs();
    }

    public synchronized MascotAnimationState getCurrentState() {
        return currentState;
    }

    public synchronized int getQueueSize() {
        return queue.size();
    }

    public synchronized boolean isReducedMotionEffective() {
        return reducedMotionEffective;
    }
}
