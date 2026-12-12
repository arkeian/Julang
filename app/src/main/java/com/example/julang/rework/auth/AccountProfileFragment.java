package com.example.julang.rework.auth;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.BuildConfig;
import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.rework.community.CommunityApi;
import com.example.julang.rework.community.CommunityMediaHelper;
import com.example.julang.rework.community.CommunityModels;
import com.example.julang.rework.community.HttpCommunityApi;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.MascotAnimationState;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;
import com.example.julang.rework.server.JulangAuthApiClient;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.gson.Gson;
import com.google.gson.JsonParser;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Account profile, privacy controls, multi-account switcher, logout, and permanent account deletion ([U008], [U012], [U013]).
 */
public class AccountProfileFragment extends Fragment
        implements PreferencesContract.PreferenceObserver, AuthSessionManager.SessionObserver {

    public interface HostListener {
        void onRequestSignInScreen();
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;

    private AuthSessionManager sessionManager;
    @Nullable private String renderedAccountId;
    private JulangPreferencesStore preferencesStore;
    private HostListener hostListener;

    private View rootView;
    private ImageButton backBtn;
    private View guestCard;
    private View memberCard;
    private TextView titleTv;
    private TextView guestHeadingTv;
    private TextView guestBodyTv;
    private TextView avatarInitialTv;
    private ImageView avatarImg;
    private JulangTactileButton changePhotoBtn;
    private TextView identityTv;
    private TextView metaTv;
    private TextView visHeadingTv;
    private EditText nameInput;
    private EditText bioInput;
    private RadioGroup visGroup;
    private RadioButton visPublicBtn;
    private RadioButton visAuthBtn;
    private RadioButton visPrivateBtn;
    private MaterialSwitch remoteAiSwitch;
    private JulangStateView stateView;
    private JulangTactileButton guestSignInBtn;
    private JulangTactileButton saveBtn;
    private JulangTactileButton switchBtn;
    private JulangTactileButton logoutBtn;
    private JulangTactileButton deleteBtn;

    private String pendingAvatarUrl;
    @Nullable private AccountRef pendingAvatarRequester;
    private BackendEndpointConfig endpointConfig;
    private ActivityResultLauncher<PickVisualMediaRequest> pickAvatarLauncher;
    private ActivityResultLauncher<Void> takeAvatarPhotoLauncher;

    public void setSessionManager(@Nullable AuthSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    public void setHostListener(@Nullable HostListener hostListener) {
        this.hostListener = hostListener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickAvatarLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    AccountRef requester = pendingAvatarRequester;
                    pendingAvatarRequester = null;
                    if (uri != null && isCurrentAvatarAccount(requester)) uploadAvatarUri(uri, requester);
                });
        takeAvatarPhotoLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicturePreview(),
                bitmap -> {
                    AccountRef requester = pendingAvatarRequester;
                    pendingAvatarRequester = null;
                    if (bitmap != null) {
                        if (isCurrentAvatarAccount(requester)) uploadAvatarBitmap(bitmap, requester);
                        else bitmap.recycle();
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_auth_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        if (hostListener == null && getActivity() instanceof HostListener) {
            hostListener = (HostListener) getActivity();
        }
        if (getActivity() instanceof AuthSessionManager.Host) {
            AuthSessionManager.Host host = (AuthSessionManager.Host) getActivity();
            preferencesStore = host.preferencesStore();
            if (sessionManager == null) {
                sessionManager = host.authSessionManager();
            }
        }
        if (preferencesStore == null) {
            preferencesStore = JulangPreferencesStore.create(requireContext(), "guest_local");
        }
        if (requireContext().getApplicationContext() instanceof JulangApplication) {
            endpointConfig = ((JulangApplication) requireContext().getApplicationContext()).getEndpointConfig();
        }
        if (endpointConfig == null) {
            endpointConfig = BackendEndpointConfig.create(
                    BuildConfig.DEBUG ? "http://127.0.0.1:8080" : "https://api.julang.local",
                    BuildConfig.DEBUG
                            ? BackendEndpointConfig.Environment.DEBUG_LOCAL
                            : BackendEndpointConfig.Environment.PRODUCTION,
                    BuildConfig.DEBUG);
        }
        if (sessionManager == null) {
            sessionManager = new AuthSessionManager(
                    new HttpAuthApiClient(endpointConfig),
                    new AndroidSecureTokenStore(requireContext(), !BuildConfig.DEBUG),
                    new GoogleSignInBridge(null, !BuildConfig.DEBUG),
                    !BuildConfig.DEBUG);
            sessionManager.attachPreferencesStore(preferencesStore);
        }

        rootView = view.findViewById(R.id.rw_auth_profile_root);
        backBtn = view.findViewById(R.id.rw_auth_profile_back_btn);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> {
                if (getActivity() != null) {
                    getActivity().getOnBackPressedDispatcher().onBackPressed();
                }
            });
        }
        guestCard = view.findViewById(R.id.rw_auth_profile_guest_card);
        memberCard = view.findViewById(R.id.rw_auth_profile_member_card);
        titleTv = view.findViewById(R.id.rw_auth_profile_title_tv);
        guestHeadingTv = view.findViewById(R.id.rw_auth_profile_guest_heading);
        guestBodyTv = view.findViewById(R.id.rw_auth_profile_guest_body_tv);
        avatarInitialTv = view.findViewById(R.id.rw_auth_profile_avatar_initial);
        avatarImg = view.findViewById(R.id.rw_auth_profile_avatar_img);
        if (avatarImg != null) avatarImg.setClipToOutline(true);
        changePhotoBtn = view.findViewById(R.id.rw_auth_profile_avatar_btn);
        identityTv = view.findViewById(R.id.rw_auth_profile_identity_tv);
        metaTv = view.findViewById(R.id.rw_auth_profile_meta_tv);
        visHeadingTv = view.findViewById(R.id.rw_auth_profile_visibility_heading);
        ViewCompat.setAccessibilityHeading(titleTv, true);
        ViewCompat.setAccessibilityHeading(guestHeadingTv, true);

        nameInput = view.findViewById(R.id.rw_auth_profile_name_input);
        bioInput = view.findViewById(R.id.rw_auth_profile_bio_input);
        visGroup = view.findViewById(R.id.rw_auth_profile_visibility_group);
        visPublicBtn = view.findViewById(R.id.rw_auth_vis_public);
        visAuthBtn = view.findViewById(R.id.rw_auth_vis_auth);
        visPrivateBtn = view.findViewById(R.id.rw_auth_vis_private);
        remoteAiSwitch = view.findViewById(R.id.rw_auth_profile_remote_ai_switch);
        stateView = view.findViewById(R.id.rw_auth_profile_state_view);
        guestSignInBtn = view.findViewById(R.id.rw_auth_profile_signin_btn);
        saveBtn = view.findViewById(R.id.rw_auth_profile_save_btn);
        switchBtn = view.findViewById(R.id.rw_auth_profile_switch_btn);
        logoutBtn = view.findViewById(R.id.rw_auth_profile_logout_btn);
        deleteBtn = view.findViewById(R.id.rw_auth_profile_delete_btn);

        guestSignInBtn.setText(getString(R.string.rw_auth_profile_signin_cta));
        changePhotoBtn.setText(getString(R.string.rw_auth_profile_change_photo));
        changePhotoBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        changePhotoBtn.setLeadingIcon(R.drawable.rw_design_ic_photo, false);
        saveBtn.setText(getString(R.string.rw_auth_profile_save));
        switchBtn.setText(getString(R.string.rw_auth_profile_switch_account));
        switchBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        logoutBtn.setText(getString(R.string.rw_auth_profile_logout));
        logoutBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        deleteBtn.setText(getString(R.string.rw_auth_profile_delete));
        deleteBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);

        guestSignInBtn.setOnClickListener(v -> {
            if (hostListener != null) {
                hostListener.onRequestSignInScreen();
            }
        });
        changePhotoBtn.setOnClickListener(v -> promptAvatarSource());
        saveBtn.setOnClickListener(v -> saveProfile());
        switchBtn.setOnClickListener(v -> promptSwitchAccount());
        logoutBtn.setOnClickListener(v -> performLogout());
        deleteBtn.setOnClickListener(v -> promptDeleteAccount());

        preferencesStore.addObserver(this);
        sessionManager.addObserver(this);
        renderSession(sessionManager.getCurrentSession());
        applySnapshot(preferencesStore.snapshot());
    }

    @Override
    public void onDestroyView() {
        pendingAvatarRequester = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        if (preferencesStore != null) {
            preferencesStore.removeObserver(this);
        }
        if (sessionManager != null) {
            sessionManager.removeObserver(this);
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

    @Override
    public void onSessionChanged(AuthSession session) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                renderSession(session);
            }
        });
    }

    private void renderSession(AuthSession session) {
        boolean isGuest = session == null || session.isGuest();
        String accountId = isGuest ? null : session.getAccountRef().getUserId();
        if (!java.util.Objects.equals(renderedAccountId, accountId)) {
            pendingAvatarRequester = null;
            pendingAvatarUrl = null;
            bindAvatarPreview(null);
            renderedAccountId = accountId;
        }
        guestCard.setVisibility(isGuest ? View.VISIBLE : View.GONE);
        memberCard.setVisibility(isGuest ? View.GONE : View.VISIBLE);
        logoutBtn.setVisibility(isGuest ? View.GONE : View.VISIBLE);
        deleteBtn.setVisibility(isGuest ? View.GONE : View.VISIBLE);

        List<String> savedIds = sessionManager.listSavedAccountIds();
        switchBtn.setVisibility(savedIds.size() > 1 ? View.VISIBLE : View.GONE);

        if (!isGuest) {
            String disp = session.getAccountRef().getDisplayName();
            identityTv.setText(disp);
            if (avatarInitialTv != null) {
                String clean = disp == null ? "" : disp.trim();
                avatarInitialTv.setText(clean.isEmpty() ? "?" : clean.substring(0, 1).toUpperCase(Locale.ROOT));
            }
            AuthSession.UserProfile p = session.getProfile();
            String username = p != null ? p.username : session.getAccountRef().getUserId();
            AccountRef.Role role = session.getAccountRef().getRole();
            String roleLabel = role == AccountRef.Role.MEMBER
                    ? getString(R.string.rw_auth_profile_role_traveler)
                    : role.name();
            metaTv.setText(getString(R.string.rw_auth_profile_meta_format, username, roleLabel));
            if (p != null) {
                nameInput.setText(p.displayName);
                bioInput.setText(p.bio);
                remoteAiSwitch.setChecked(p.remoteAiConsent);
                if (pendingAvatarUrl == null) {
                    pendingAvatarUrl = p.avatarUrl;
                }
                bindAvatarPreview(pendingAvatarUrl);
                if (p.profileVisibility == AuthSession.ProfileVisibility.PRIVATE) {
                    visPrivateBtn.setChecked(true);
                } else if (p.profileVisibility == AuthSession.ProfileVisibility.AUTHENTICATED) {
                    visAuthBtn.setChecked(true);
                } else {
                    visPublicBtn.setChecked(true);
                }
            }
        } else {
            pendingAvatarUrl = null;
            bindAvatarPreview(null);
        }
    }

    private void bindAvatarPreview(@Nullable String avatarUrl) {
        if (avatarImg == null) return;
        HttpCommunityApi api = new HttpCommunityApi(endpointConfig, sessionManager);
        AccountRef expected = sessionManager.getCurrentAccountRef();
        CommunityMediaHelper.bindImageWithFetcher(avatarImg, avatarUrl,
                api::downloadRelativeImage, executor, () -> {
                    AccountRef current = sessionManager.getCurrentAccountRef();
                    return expected.getUserId().equals(current.getUserId())
                            && java.util.Objects.equals(expected.getSessionContextId(), current.getSessionContextId());
                });
    }

    private void promptAvatarSource() {
        String[] choices = new String[]{
                getString(R.string.rw_auth_profile_photo_camera),
                getString(R.string.rw_auth_profile_photo_gallery)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_auth_profile_change_photo)
                .setItems(choices, (d, which) -> {
                    pendingAvatarRequester = sessionManager.getCurrentAccountRef();
                    if (pendingAvatarRequester.isGuest()) return;
                    if (which == 0) {
                        takeAvatarPhotoLauncher.launch(null);
                    } else {
                        pickAvatarLauncher.launch(new PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build());
                    }
                })
                .setNegativeButton(R.string.rw_auth_common_cancel, null)
                .show();
    }

    private boolean isCurrentAvatarAccount(@Nullable AccountRef expected) {
        if (expected == null || expected.isGuest() || sessionManager == null) return false;
        AccountRef current = sessionManager.getCurrentAccountRef();
        return expected.getUserId().equals(current.getUserId())
                && java.util.Objects.equals(expected.getSessionContextId(), current.getSessionContextId());
    }

    private void uploadAvatarUri(Uri uri, AccountRef requester) {
        JulangFeedback.showShort(this, getString(R.string.rw_auth_profile_avatar_uploading));
        android.content.Context context = requireContext().getApplicationContext();
        executor.execute(() -> {
            if (!isCurrentAvatarAccount(requester)) return;
            byte[] jpeg = CommunityMediaHelper.compressToSanitizedJpeg(context, uri);
            finishAvatarUpload(jpeg, requester);
        });
    }

    private void uploadAvatarBitmap(Bitmap bitmap, AccountRef requester) {
        JulangFeedback.showShort(this, getString(R.string.rw_auth_profile_avatar_uploading));
        executor.execute(() -> {
            byte[] jpeg = CommunityMediaHelper.compressBitmapToJpeg(bitmap);
            finishAvatarUpload(jpeg, requester);
        });
    }

    private void finishAvatarUpload(@Nullable byte[] jpeg, AccountRef requester) {
        if (!isCurrentAvatarAccount(requester)) return;
        if (jpeg == null) {
            mainHandler.post(() -> {
                if (isAdded() && getView() != null && isCurrentAvatarAccount(requester)) {
                    JulangFeedback.showError(this, getString(R.string.rw_auth_profile_avatar_failed));
                }
            });
            return;
        }
        HttpCommunityApi api = new HttpCommunityApi(endpointConfig, sessionManager);
        CommunityApi.Response res = api.uploadMedia(
                requester.getUserId(), requester.getSessionContextId(),
                "image/jpeg",
                jpeg);
        String uploadedUrl = null;
        if ((res.status == 200 || res.status == 201) && res.json != null) {
            try {
                CommunityModels.MediaUpload up = new Gson().fromJson(
                        JsonParser.parseString(res.json).getAsJsonObject().get("data"),
                        CommunityModels.MediaUpload.class);
                if (up != null && up.url != null) {
                    uploadedUrl = up.url;
                }
            } catch (RuntimeException ignored) {
            }
        }
        final String finalUrl = uploadedUrl;
        mainHandler.post(() -> {
            if (!isAdded() || getView() == null || !isCurrentAvatarAccount(requester)) return;
            if (finalUrl != null) {
                pendingAvatarUrl = finalUrl;
                bindAvatarPreview(finalUrl);
                JulangFeedback.showSuccess(this, getString(R.string.rw_auth_profile_avatar_ready));
            } else {
                JulangFeedback.showError(this, getString(R.string.rw_auth_profile_avatar_failed));
            }
        });
    }

    private void saveProfile() {
        String name = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
        String bio = bioInput.getText() == null ? "" : bioInput.getText().toString().trim();
        AuthSession.ProfileVisibility vis = AuthSession.ProfileVisibility.PUBLIC;
        int checkedId = visGroup.getCheckedRadioButtonId();
        if (checkedId == R.id.rw_auth_vis_auth) {
            vis = AuthSession.ProfileVisibility.AUTHENTICATED;
        } else if (checkedId == R.id.rw_auth_vis_private) {
            vis = AuthSession.ProfileVisibility.PRIVATE;
        }
        JulangAuthApiClient.ProfilePatch patch = new JulangAuthApiClient.ProfilePatch(
                name, bio, pendingAvatarUrl, null, null, vis, remoteAiSwitch.isChecked());

        stateView.setVisibility(View.VISIBLE);
        stateView.renderState(AppResult.State.LOADING, null, null);
        executor.execute(() -> {
            AppResult<AuthSession.UserProfile> res =
                    sessionManager.updateProfile(System.currentTimeMillis(), patch);
            mainHandler.post(() -> {
                if (!isAdded()) return;
                if (res.getState() == AppResult.State.SUCCESS) {
                    stateView.setVisibility(View.GONE);
                } else {
                    stateView.renderState(res.getState(), res.getUserRecoveryMessage(), v -> saveProfile());
                }
            });
        });
    }

    private void promptSwitchAccount() {
        List<String> ids = sessionManager.listSavedAccountIds();
        if (ids.isEmpty()) {
            return;
        }
        String[] labels = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            labels[i] = sessionManager.getSavedAccountDisplayLabel(ids.get(i));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_auth_profile_switch_account)
                .setItems(labels, (d, idx) -> {
                    AppResult<AuthSession> switched = sessionManager.switchAccount(ids.get(idx));
                    if (switched.getState() != AppResult.State.SUCCESS) {
                        stateView.setVisibility(View.VISIBLE);
                        stateView.renderState(switched.getState(), switched.getUserRecoveryMessage(), null);
                    }
                })
                .setNegativeButton(R.string.rw_auth_common_cancel, null)
                .show();
    }

    private void performLogout() {
        executor.execute(() -> {
            sessionManager.logout();
            mainHandler.post(() -> {
                if (isAdded()) {
                    stateView.setVisibility(View.GONE);
                }
            });
        });
    }

    private void promptDeleteAccount() {
        AuthSession current = sessionManager.getCurrentSession();
        if (current == null || current.isGuest()) {
            return;
        }
        boolean isPasswordAccount = current.getProvider() == AuthSession.AuthProvider.PASSWORD;
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), preferencesStore.snapshot());
        float density = getResources().getDisplayMetrics().density;

        LinearLayout dialogBody = new LinearLayout(requireContext());
        dialogBody.setOrientation(LinearLayout.VERTICAL);
        dialogBody.setGravity(Gravity.CENTER_HORIZONTAL);
        dialogBody.setPadding(Math.round(22 * density), Math.round(12 * density),
                Math.round(22 * density), Math.round(4 * density));

        JulangMascotView cryingMascot = new JulangMascotView(requireContext());
        cryingMascot.applyPreferences(preferencesStore.snapshot());
        cryingMascot.setFacingRight(true);
        cryingMascot.setBaselineLoopState(MascotAnimationState.CRYING);
        int mascotPx = Math.round(96 * density);
        LinearLayout.LayoutParams mascotLp = new LinearLayout.LayoutParams(mascotPx, mascotPx);
        mascotLp.bottomMargin = Math.round(10 * density);
        dialogBody.addView(cryingMascot, mascotLp);

        TextView msgTv = new TextView(requireContext());
        msgTv.setText(R.string.rw_auth_delete_dialog_body);
        msgTv.setTextColor(tokens.inkMuted);
        msgTv.setGravity(Gravity.CENTER_HORIZONTAL);
        msgTv.setPadding(0, 0, 0, Math.round(12 * density));
        dialogBody.addView(msgTv);

        EditText confirmInput = new EditText(requireContext());
        confirmInput.setTextColor(tokens.ink);
        confirmInput.setHintTextColor(tokens.inkMuted);
        confirmInput.setHint(isPasswordAccount
                ? R.string.rw_auth_delete_password_hint
                : R.string.rw_auth_delete_phrase_hint);
        confirmInput.setInputType(isPasswordAccount
                ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                : InputType.TYPE_CLASS_TEXT);
        dialogBody.addView(confirmInput, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rw_auth_delete_dialog_title)
                .setView(dialogBody)
                .setPositiveButton(R.string.rw_auth_delete_confirm, (d, w) -> {
                    String val = confirmInput.getText() == null ? "" : confirmInput.getText().toString();
                    executor.execute(() -> {
                        AppResult<Boolean> delRes = sessionManager.deleteAccount(
                                System.currentTimeMillis(),
                                isPasswordAccount ? val : null,
                                isPasswordAccount ? null : val);
                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            if (delRes.getState() == AppResult.State.SUCCESS) {
                                stateView.setVisibility(View.GONE);
                            } else {
                                stateView.setVisibility(View.VISIBLE);
                                stateView.renderState(delRes.getState(), delRes.getUserRecoveryMessage(), null);
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.rw_auth_common_cancel, null)
                .show();
    }

    private void applySnapshot(PreferencesContract.PreferencesSnapshot snap) {
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, systemAnimatorScale());

        rootView.setBackgroundColor(tokens.canvas);
        float density = getResources().getDisplayMetrics().density;
        for (View card : new View[]{guestCard, memberCard}) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(16f * density);
            bg.setColor(tokens.surface);
            bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
            card.setBackground(bg);
        }

        titleTv.setTextColor(tokens.ink);
        if (backBtn != null) {
            backBtn.setColorFilter(tokens.ink);
        }
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        guestHeadingTv.setTextColor(tokens.ink);
        guestBodyTv.setTextColor(tokens.inkMuted);
        identityTv.setTextColor(tokens.ink);
        metaTv.setTextColor(tokens.inkMuted);
        visHeadingTv.setTextColor(tokens.inkMuted);

        int minPx = Math.round(profile.minTouchTargetDp * density);
        nameInput.setMinimumHeight(minPx);
        nameInput.setTextColor(tokens.ink);
        nameInput.setHintTextColor(tokens.inkMuted);
        bioInput.setMinimumHeight(minPx);
        bioInput.setTextColor(tokens.ink);
        bioInput.setHintTextColor(tokens.inkMuted);
        visPublicBtn.setMinimumHeight(minPx);
        visPublicBtn.setTextColor(tokens.ink);
        visAuthBtn.setMinimumHeight(minPx);
        visAuthBtn.setTextColor(tokens.ink);
        visPrivateBtn.setMinimumHeight(minPx);
        visPrivateBtn.setTextColor(tokens.ink);
        remoteAiSwitch.setMinimumHeight(minPx);
        remoteAiSwitch.setTextColor(tokens.ink);

        if (avatarInitialTv != null) {
            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(tokens.primaryContainer);
            avatarInitialTv.setBackground(avBg);
            avatarInitialTv.setTextColor(tokens.primary);
        }
        for (JulangTactileButton btn : new JulangTactileButton[]{
                guestSignInBtn, changePhotoBtn, saveBtn, switchBtn, logoutBtn, deleteBtn}) {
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
