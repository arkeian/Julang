package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Typed operation envelope distinguishing loading, empty, stale, offline, permission, and error states.
 */
public final class AppResult<T> {

    public enum State {
        SUCCESS,
        EMPTY,
        LOADING,
        STALE,
        OFFLINE,
        PERMISSION_REQUIRED,
        UNAUTHORIZED,
        ERROR,
        CANCELED
    }

    private final State state;
    private final T data;
    private final String userRecoveryMessage;
    private final String debugDetail;
    private final boolean retryable;

    private AppResult(State state, T data, String userRecoveryMessage, String debugDetail, boolean retryable) {
        this.state = Objects.requireNonNull(state, "state");
        this.data = data;
        this.userRecoveryMessage = userRecoveryMessage;
        this.debugDetail = debugDetail;
        this.retryable = retryable;
    }

    public static <T> AppResult<T> success(T data) {
        return new AppResult<>(State.SUCCESS, Objects.requireNonNull(data, "data"), null, null, false);
    }

    public static <T> AppResult<T> empty(String userRecoveryMessage) {
        return new AppResult<>(State.EMPTY, null,
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), null, false);
    }

    public static <T> AppResult<T> loading(String userRecoveryMessage) {
        return new AppResult<>(State.LOADING, null, userRecoveryMessage, null, false);
    }

    public static <T> AppResult<T> stale(T cachedData, String userRecoveryMessage) {
        return new AppResult<>(State.STALE, Objects.requireNonNull(cachedData, "cachedData"),
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), null, true);
    }

    public static <T> AppResult<T> offline(T optionalCachedData, String userRecoveryMessage) {
        return new AppResult<>(State.OFFLINE, optionalCachedData,
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), null, true);
    }

    public static <T> AppResult<T> permissionRequired(String userRecoveryMessage) {
        return new AppResult<>(State.PERMISSION_REQUIRED, null,
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), null, false);
    }

    public static <T> AppResult<T> unauthorized(String userRecoveryMessage) {
        return new AppResult<>(State.UNAUTHORIZED, null,
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), null, false);
    }

    public static <T> AppResult<T> error(String userRecoveryMessage, String debugDetail, boolean retryable) {
        return new AppResult<>(State.ERROR, null,
                ContractIds.requireNonBlank("userRecoveryMessage", userRecoveryMessage), debugDetail, retryable);
    }

    public static <T> AppResult<T> canceled() {
        return new AppResult<>(State.CANCELED, null, "Operasi dibatalkan.", null, false);
    }

    public State getState() { return state; }
    public T getData() { return data; }
    public String getUserRecoveryMessage() { return userRecoveryMessage; }
    public String getDebugDetail() { return debugDetail; }
    public boolean isRetryable() { return retryable; }
    public boolean hasData() { return data != null; }
}
