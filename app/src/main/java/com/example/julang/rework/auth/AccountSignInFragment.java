package com.example.julang.rework.auth;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.BuildConfig;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Accessible native sign-in, registration, Google Sign-In bridge, and recovery screen ([U001]-[U016]).
 */
public class AccountSignInFragment extends Fragment implements PreferencesContract.PreferenceObserver {

    public enum Mode {
        LOGIN,
        REGISTER,
        RECOVERY
    }

    public interface HostListener {
        void onAuthSucceeded(AuthSession session);

        void onContinueAsGuest();
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private Future<?> activeCall;

    private AuthSessionManager sessionManager;
    private JulangPreferencesStore preferencesStore;
    private HostListener hostListener;
    private Mode mode = Mode.LOGIN;
    private boolean recoveryConfirmVisible;

    private View rootView;
    private View formCard;
    private TextView titleTv;
    private TextView subtitleTv;
    private TextView googleStatusTv;
    private TextView dividerTv;
    private JulangTactileButton googleBtn;
    private JulangTactileButton tabLoginBtn;
    private JulangTactileButton tabRegisterBtn;
    private JulangTactileButton tabRecoveryBtn;
    private EditText usernameInput;
    private EditText displayNameInput;
    private EditText emailInput;
    private EditText passwordInput;
    private EditText recoveryTokenInput;
    private EditText newPasswordInput;
    private CheckBox termsCheck;
    private MaterialSwitch remoteAiSwitch;
    private JulangStateView stateView;
    private JulangTactileButton submitBtn;
    private JulangTactileButton cancelBtn;
    private JulangTactileButton guestBtn;

    public void setSessionManager(@Nullable AuthSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    public void setHostListener(@Nullable HostListener hostListener) {
        this.hostListener = hostListener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_auth_signin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        preferencesStore = JulangPreferencesStore.create(requireContext(), "guest_local");
        if (sessionManager == null) {
            BackendEndpointConfig cfg = BackendEndpointConfig.create(
                    BuildConfig.DEBUG ? "http://10.0.2.2:8080" : "https://api.julang.local",
                    BuildConfig.DEBUG
                            ? BackendEndpointConfig.Environment.DEBUG_LOCAL
                            : BackendEndpointConfig.Environment.PRODUCTION,
                    BuildConfig.DEBUG);
            sessionManager = new AuthSessionManager(
                    new HttpAuthApiClient(cfg),
                    new AndroidSecureTokenStore(requireContext(), !BuildConfig.DEBUG),
                    new GoogleSignInBridge(null, !BuildConfig.DEBUG),
                    !BuildConfig.DEBUG);
            sessionManager.attachPreferencesStore(preferencesStore);
        }

        rootView = view.findViewById(R.id.rw_auth_signin_root);
        formCard = view.findViewById(R.id.rw_auth_form_card);
        titleTv = view.findViewById(R.id.rw_auth_signin_title_tv);
        subtitleTv = view.findViewById(R.id.rw_auth_signin_subtitle_tv);
        googleStatusTv = view.findViewById(R.id.rw_auth_google_status_tv);
        dividerTv = view.findViewById(R.id.rw_auth_divider_tv);
        ViewCompat.setAccessibilityHeading(titleTv, true);

        googleBtn = view.findViewById(R.id.rw_auth_google_btn);
        tabLoginBtn = view.findViewById(R.id.rw_auth_tab_login_btn);
        tabRegisterBtn = view.findViewById(R.id.rw_auth_tab_register_btn);
        tabRecoveryBtn = view.findViewById(R.id.rw_auth_tab_recovery_btn);
        usernameInput = view.findViewById(R.id.rw_auth_username_input);
        displayNameInput = view.findViewById(R.id.rw_auth_display_name_input);
        emailInput = view.findViewById(R.id.rw_auth_email_input);
        passwordInput = view.findViewById(R.id.rw_auth_password_input);
        recoveryTokenInput = view.findViewById(R.id.rw_auth_recovery_token_input);
        newPasswordInput = view.findViewById(R.id.rw_auth_new_password_input);
        termsCheck = view.findViewById(R.id.rw_auth_terms_checkbox);
        remoteAiSwitch = view.findViewById(R.id.rw_auth_remote_ai_switch);
        stateView = view.findViewById(R.id.rw_auth_signin_state_view);
        submitBtn = view.findViewById(R.id.rw_auth_submit_btn);
        cancelBtn = view.findViewById(R.id.rw_auth_cancel_btn);
        guestBtn = view.findViewById(R.id.rw_auth_guest_btn);

        googleBtn.setText(getString(R.string.rw_auth_google_cta));
        googleBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        tabLoginBtn.setText(getString(R.string.rw_auth_mode_login));
        tabRegisterBtn.setText(getString(R.string.rw_auth_mode_register));
        tabRecoveryBtn.setText(getString(R.string.rw_auth_mode_recovery));
        cancelBtn.setText(getString(R.string.rw_auth_cancel_request));
        cancelBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        guestBtn.setText(getString(R.string.rw_auth_continue_guest));
        guestBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);

        googleStatusTv.setVisibility(sessionManager.isGoogleSignInConfigured() ? View.GONE : View.VISIBLE);

        googleBtn.setOnClickListener(v -> triggerGoogleSignIn());
        tabLoginBtn.setOnClickListener(v -> setMode(Mode.LOGIN));
        tabRegisterBtn.setOnClickListener(v -> setMode(Mode.REGISTER));
        tabRecoveryBtn.setOnClickListener(v -> setMode(Mode.RECOVERY));
        submitBtn.setOnClickListener(v -> submitCurrentMode());
        cancelBtn.setOnClickListener(v -> cancelActiveRequest());
        guestBtn.setOnClickListener(v -> {
            sessionManager.continueAsGuest();
            if (hostListener != null) {
                hostListener.onContinueAsGuest();
            }
        });

        preferencesStore.addObserver(this);
        setMode(Mode.LOGIN);
        applySnapshot(preferencesStore.snapshot());
    }

    @Override
    public void onDestroyView() {
        cancelActiveRequest();
        if (executor != null) {
            executor.shutdownNow();
        }
        if (preferencesStore != null) {
            preferencesStore.removeObserver(this);
        }
        super.onDestroyView();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                applySnapshot(snapshot);
            }
        });
    }

    private void setMode(Mode nextMode) {
        this.mode = nextMode;
        if (nextMode != Mode.RECOVERY) {
            recoveryConfirmVisible = false;
        }
        stateView.setVisibility(View.GONE);

        usernameInput.setVisibility(mode == Mode.REGISTER ? View.VISIBLE : View.GONE);
        displayNameInput.setVisibility(mode == Mode.REGISTER ? View.VISIBLE : View.GONE);
        emailInput.setVisibility(mode == Mode.RECOVERY && recoveryConfirmVisible ? View.GONE : View.VISIBLE);
        passwordInput.setVisibility(mode == Mode.RECOVERY ? View.GONE : View.VISIBLE);
        recoveryTokenInput.setVisibility(mode == Mode.RECOVERY && recoveryConfirmVisible ? View.VISIBLE : View.GONE);
        newPasswordInput.setVisibility(mode == Mode.RECOVERY && recoveryConfirmVisible ? View.VISIBLE : View.GONE);
        termsCheck.setVisibility(mode == Mode.REGISTER ? View.VISIBLE : View.GONE);
        remoteAiSwitch.setVisibility(mode == Mode.REGISTER ? View.VISIBLE : View.GONE);

        tabLoginBtn.setButtonStyle(mode == Mode.LOGIN ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);
        tabRegisterBtn.setButtonStyle(mode == Mode.REGISTER ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);
        tabRecoveryBtn.setButtonStyle(mode == Mode.RECOVERY ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);

        if (mode == Mode.LOGIN) {
            submitBtn.setText(getString(R.string.rw_auth_submit_login));
        } else if (mode == Mode.REGISTER) {
            submitBtn.setText(getString(R.string.rw_auth_submit_register));
        } else {
            submitBtn.setText(getString(recoveryConfirmVisible
                    ? R.string.rw_auth_submit_recovery_confirm
                    : R.string.rw_auth_submit_recovery_request));
        }
    }

    private void triggerGoogleSignIn() {
        ConsentPolicyState consent = new ConsentPolicyState(
                termsCheck.isChecked(),
                termsCheck.isChecked(),
                remoteAiSwitch.isChecked(),
                System.currentTimeMillis());
        runAsync(() -> sessionManager.signInWithGoogle(
                new GoogleSignInBridge.GoogleSignInRequest("", "", false),
                consent,
                DataProvenance.PROVIDER_LIVE),
                res -> {
                    if (res.getState() == AppResult.State.SUCCESS) {
                        if (hostListener != null) {
                            hostListener.onAuthSucceeded(res.getData());
                        }
                    } else {
                        showState(res.getState(), res.getUserRecoveryMessage());
                    }
                });
    }

    private void submitCurrentMode() {
        String email = emailInput.getText() == null ? "" : emailInput.getText().toString().trim();
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();

        if (mode == Mode.LOGIN) {
            runAsync(() -> sessionManager.loginWithEmail(email, password), this::handleSessionResult);
        } else if (mode == Mode.REGISTER) {
            String username = usernameInput.getText() == null ? "" : usernameInput.getText().toString().trim();
            String displayName = displayNameInput.getText() == null ? "" : displayNameInput.getText().toString().trim();
            ConsentPolicyState consent = new ConsentPolicyState(
                    termsCheck.isChecked(),
                    termsCheck.isChecked(),
                    remoteAiSwitch.isChecked(),
                    System.currentTimeMillis());
            runAsync(() -> sessionManager.registerWithEmail(username, email, password, displayName, consent),
                    this::handleSessionResult);
        } else if (!recoveryConfirmVisible) {
            runAsync(() -> sessionManager.requestRecovery(email), res -> {
                if (res.getState() == AppResult.State.SUCCESS) {
                    recoveryConfirmVisible = true;
                    setMode(Mode.RECOVERY);
                    showState(AppResult.State.EMPTY, res.getData());
                } else {
                    showState(res.getState(), res.getUserRecoveryMessage());
                }
            });
        } else {
            String token = recoveryTokenInput.getText() == null ? "" : recoveryTokenInput.getText().toString().trim();
            String newPass = newPasswordInput.getText() == null ? "" : newPasswordInput.getText().toString();
            runAsync(() -> sessionManager.confirmRecovery(token, newPass), res -> {
                if (res.getState() == AppResult.State.SUCCESS) {
                    setMode(Mode.LOGIN);
                    showState(AppResult.State.EMPTY, getString(R.string.rw_auth_recovery_updated));
                } else {
                    showState(res.getState(), res.getUserRecoveryMessage());
                }
            });
        }
    }

    private void handleSessionResult(AppResult<AuthSession> res) {
        if (res.getState() == AppResult.State.SUCCESS) {
            stateView.setVisibility(View.GONE);
            if (hostListener != null) {
                hostListener.onAuthSucceeded(res.getData());
            }
        } else {
            showState(res.getState(), res.getUserRecoveryMessage());
        }
    }

    private interface ResultCallback<T> {
        void onComplete(AppResult<T> result);
    }

    private interface TaskWork<T> {
        AppResult<T> run();
    }

    private <T> void runAsync(TaskWork<T> work, ResultCallback<T> callback) {
        cancelActiveRequest();
        setLoading(true);
        activeCall = executor.submit(() -> {
            AppResult<T> result = work.run();
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                callback.onComplete(result);
            });
        });
    }

    private void cancelActiveRequest() {
        if (activeCall != null) {
            activeCall.cancel(true);
            activeCall = null;
        }
        if (isAdded()) {
            setLoading(false);
            showState(AppResult.State.EMPTY, getString(R.string.rw_auth_request_canceled));
        }
    }

    private void setLoading(boolean loading) {
        submitBtn.setEnabled(!loading);
        googleBtn.setEnabled(!loading);
        cancelBtn.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (loading) {
            showState(AppResult.State.LOADING, null);
        }
    }

    private void showState(AppResult.State state, @Nullable String msg) {
        stateView.setVisibility(View.VISIBLE);
        stateView.renderState(state, msg, state == AppResult.State.LOADING ? null : v -> submitCurrentMode());
    }

    private void applySnapshot(PreferencesContract.PreferencesSnapshot snap) {
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, systemAnimatorScale());

        rootView.setBackgroundColor(tokens.canvas);
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(16f * density);
        cardBg.setColor(tokens.surface);
        cardBg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        formCard.setBackground(cardBg);

        titleTv.setTextColor(tokens.ink);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        subtitleTv.setTextColor(tokens.inkMuted);
        subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);
        googleStatusTv.setTextColor(tokens.inkMuted);
        dividerTv.setTextColor(tokens.inkMuted);

        int minPx = Math.round(profile.minTouchTargetDp * density);
        for (EditText et : new EditText[]{
                usernameInput, displayNameInput, emailInput, passwordInput,
                recoveryTokenInput, newPasswordInput}) {
            et.setTextColor(tokens.ink);
            et.setHintTextColor(tokens.inkMuted);
            et.setMinimumHeight(minPx);
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);
        }
        termsCheck.setTextColor(tokens.ink);
        termsCheck.setMinimumHeight(minPx);
        remoteAiSwitch.setTextColor(tokens.ink);
        remoteAiSwitch.setMinimumHeight(minPx);

        for (JulangTactileButton btn : new JulangTactileButton[]{
                googleBtn, tabLoginBtn, tabRegisterBtn, tabRecoveryBtn,
                submitBtn, cancelBtn, guestBtn}) {
            btn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                    profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        }
        stateView.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
    }

    private float systemAnimatorScale() {
        try {
            return Settings.Global.getFloat(
                    requireContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Exception ignored) {
            return 1.0f;
        }
    }
}
