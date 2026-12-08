package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.MascotEvent;

/**
 * Rich semantic animation states extending frozen MascotEvent.Type with
 * natural micro-states (BLINK, WAVE, FLY, LAND, CURIOUS, CELEBRATE).
 */
public enum MascotAnimationState {
    IDLE,
    BLINK,
    WELCOME,
    WAVE,
    FLY,
    LAND,
    CURIOUS,
    THINK,
    SPEAK,
    CELEBRATE,
    REASSURE,
    ERROR,
    OFFLINE,
    REST;

    public boolean isLooping() {
        return this == IDLE || this == FLY || this == THINK || this == SPEAK
                || this == REST || this == OFFLINE;
    }

    public long defaultDurationMs() {
        switch (this) {
            case BLINK:
                return 240L;
            case WAVE:
                return 1400L;
            case WELCOME:
                return 1600L;
            case LAND:
                return 650L;
            case CURIOUS:
                return 1100L;
            case CELEBRATE:
                return 1350L;
            case REASSURE:
            case ERROR:
                return 1250L;
            case FLY:
                return 900L;
            case SPEAK:
                return 1100L;
            case THINK:
                return 1800L;
            case REST:
            case OFFLINE:
                return 3200L;
            case IDLE:
            default:
                return 3200L;
        }
    }

    public static MascotAnimationState fromEventType(MascotEvent.Type type) {
        if (type == null) {
            return IDLE;
        }
        switch (type) {
            case WELCOME:
                return WELCOME;
            case THINK:
                return THINK;
            case SPEAK:
                return SPEAK;
            case SUCCESS:
                return CELEBRATE;
            case ERROR:
                return ERROR;
            case OFFLINE:
                return OFFLINE;
            case WEATHER_CAUTION:
            case REASSURE:
                return REASSURE;
            case REST:
                return REST;
            case IDLE:
            default:
                return IDLE;
        }
    }
}
