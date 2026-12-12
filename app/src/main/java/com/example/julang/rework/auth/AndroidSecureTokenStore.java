package com.example.julang.rework.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Android Keystore AES-256-GCM encrypted token storage compatible with minSdk 24 ([U009], [SEC010]).
 * Note: rw_auth_secure_tokens and rw_auth_accounts must be excluded in backup_rules.xml / data_extraction_rules.xml.
 */
public final class AndroidSecureTokenStore implements SecureTokenStore {

    public static final String PREF_SECURE_TOKENS = "rw_auth_secure_tokens";
    public static final String PREF_ACCOUNT_META = "rw_auth_accounts";
    private static final String KEY_ALIAS = "julang_rw_auth_aes_key_v1";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int GCM_IV_BYTES = 12;

    private static final String KEY_ACTIVE_USER = "active_user_id";
    private static final String KEY_USER_LIST = "stored_user_ids";
    private static final Gson GSON = new Gson();

    private final SharedPreferences tokenPrefs;
    private final SharedPreferences metaPrefs;
    private final boolean releaseBuild;

    public AndroidSecureTokenStore(Context context, boolean releaseBuild) {
        Context app = context.getApplicationContext();
        this.tokenPrefs = app.getSharedPreferences(PREF_SECURE_TOKENS, Context.MODE_PRIVATE);
        this.metaPrefs = app.getSharedPreferences(PREF_ACCOUNT_META, Context.MODE_PRIVATE);
        this.releaseBuild = releaseBuild;
    }

    @Override
    public synchronized void saveAccountSession(String userId, AuthSession session, TokenPair tokens) {
        String safeId = ContractIds.requireValidId("userId", userId);
        JsonObject tokJson = new JsonObject();
        tokJson.addProperty("accessToken", tokens.getAccessToken());
        tokJson.addProperty("refreshToken", tokens.getRefreshToken());
        tokJson.addProperty("expiresAtEpochMs", tokens.getExpiresAtEpochMs());
        tokJson.addProperty("sessionContextId", tokens.getSessionContextId());

        String encrypted = encrypt(tokJson.toString());
        tokenPrefs.edit().putString("tok_" + safeId, encrypted).apply();

        JsonObject meta = new JsonObject();
        meta.addProperty("userId", safeId);
        meta.addProperty("role", session.getAccountRef().getRole().name());
        meta.addProperty("sessionContextId", session.getAccountRef().getSessionContextId());
        meta.addProperty("displayName", session.getAccountRef().getDisplayName());
        meta.addProperty("provider", session.getProvider().name());
        meta.addProperty("provenance", session.getProvenance().name());
        meta.addProperty("expiresAtEpochMs", session.getExpiresAtEpochMs());
        if (session.getProfile() != null) {
            AuthSession.UserProfile p = session.getProfile();
            JsonObject pObj = new JsonObject();
            pObj.addProperty("username", p.username);
            pObj.addProperty("email", p.email);
            pObj.addProperty("bio", p.bio);
            pObj.addProperty("avatarUrl", p.avatarUrl);
            pObj.addProperty("language", p.language);
            pObj.addProperty("profileVisibility", p.profileVisibility.name());
            pObj.addProperty("remoteAiConsent", p.remoteAiConsent);
            JsonArray interestsArr = new JsonArray();
            for (String item : p.interests) {
                interestsArr.add(item);
            }
            pObj.add("interests", interestsArr);
            meta.add("profile", pObj);
        }

        List<String> ids = new ArrayList<>(listStoredUserIds());
        if (!ids.contains(safeId)) {
            ids.add(safeId);
        }
        metaPrefs.edit()
                .putString("meta_" + safeId, meta.toString())
                .putString(KEY_USER_LIST, GSON.toJson(ids))
                .putString(KEY_ACTIVE_USER, safeId)
                .apply();
    }

    @Override
    public synchronized TokenPair loadTokens(String userId) {
        if (!ContractIds.isValidId(userId)) {
            return null;
        }
        String encrypted = tokenPrefs.getString("tok_" + userId, null);
        if (encrypted == null) {
            return null;
        }
        try {
            String plain = decrypt(encrypted);
            JsonObject obj = JsonParser.parseString(plain).getAsJsonObject();
            return new TokenPair(
                    obj.get("accessToken").getAsString(),
                    obj.get("refreshToken").getAsString(),
                    obj.get("expiresAtEpochMs").getAsLong(),
                    obj.get("sessionContextId").getAsString());
        } catch (Exception ex) {
            // Fail closed on corrupted or tampered ciphertext
            return null;
        }
    }

    @Override
    public synchronized AuthSession loadSessionMetadata(String userId) {
        if (!ContractIds.isValidId(userId)) {
            return null;
        }
        String raw = metaPrefs.getString("meta_" + userId, null);
        if (raw == null) {
            return null;
        }
        try {
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            AccountRef.Role role = AccountRef.Role.valueOf(obj.get("role").getAsString());
            String sid = obj.get("sessionContextId").getAsString();
            String displayName = obj.get("displayName").getAsString();
            AuthSession.AuthProvider provider =
                    AuthSession.AuthProvider.valueOf(obj.get("provider").getAsString());
            DataProvenance provenance =
                    DataProvenance.valueOf(obj.get("provenance").getAsString());
            long expiresAt = obj.get("expiresAtEpochMs").getAsLong();

            AuthSession.UserProfile profile = null;
            if (obj.has("profile") && obj.get("profile").isJsonObject()) {
                JsonObject p = obj.getAsJsonObject("profile");
                List<String> interests = new ArrayList<>();
                if (p.has("interests") && p.get("interests").isJsonArray()) {
                    for (JsonElement el : p.getAsJsonArray("interests")) {
                        interests.add(el.getAsString());
                    }
                }
                profile = new AuthSession.UserProfile(
                        userId,
                        p.get("username").getAsString(),
                        p.has("email") && !p.get("email").isJsonNull() ? p.get("email").getAsString() : null,
                        displayName,
                        p.has("bio") ? p.get("bio").getAsString() : "",
                        p.has("avatarUrl") && !p.get("avatarUrl").isJsonNull()
                                ? p.get("avatarUrl").getAsString() : null,
                        interests,
                        p.has("language") ? p.get("language").getAsString() : "id",
                        AuthSession.ProfileVisibility.valueOf(p.get("profileVisibility").getAsString()),
                        p.has("remoteAiConsent") && p.get("remoteAiConsent").getAsBoolean());
            }

            AccountRef ref = AccountRef.authenticated(userId, role, sid, displayName);
            return AuthSession.authenticated(ref, provider, provenance, profile, expiresAt, releaseBuild);
        } catch (Exception ex) {
            return null;
        }
    }

    @Override
    public synchronized String getActiveUserId() {
        return metaPrefs.getString(KEY_ACTIVE_USER, null);
    }

    @Override
    public synchronized void setActiveUserId(String userId) {
        if (userId != null && !listStoredUserIds().contains(userId)) {
            throw new IllegalArgumentException("Unknown stored userId");
        }
        metaPrefs.edit().putString(KEY_ACTIVE_USER, userId).apply();
    }

    @Override
    public synchronized List<String> listStoredUserIds() {
        String raw = metaPrefs.getString(KEY_USER_LIST, null);
        if (raw == null) {
            return Collections.emptyList();
        }
        try {
            JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
            List<String> ids = new ArrayList<>(arr.size());
            for (JsonElement el : arr) {
                ids.add(el.getAsString());
            }
            return Collections.unmodifiableList(ids);
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    @Override
    public synchronized void deleteAccountSession(String userId) {
        if (!ContractIds.isValidId(userId)) {
            return;
        }
        tokenPrefs.edit().remove("tok_" + userId).apply();
        List<String> ids = new ArrayList<>(listStoredUserIds());
        ids.remove(userId);
        SharedPreferences.Editor editor = metaPrefs.edit()
                .remove("meta_" + userId)
                .putString(KEY_USER_LIST, GSON.toJson(ids));
        String active = getActiveUserId();
        if (userId.equals(active)) {
            editor.putString(KEY_ACTIVE_USER, ids.isEmpty() ? null : ids.get(0));
        }
        editor.apply();
    }

    @Override
    public synchronized void clearAll() {
        tokenPrefs.edit().clear().apply();
        metaPrefs.edit().clear().apply();
    }

    private String encrypt(String plaintext) {
        try {
            return encryptWithKey(getOrCreateKey(false), plaintext);
        } catch (Exception firstEx) {
            try {
                // Retry once after regenerating an invalidated/corrupted Android Keystore key.
                return encryptWithKey(getOrCreateKey(true), plaintext);
            } catch (Exception retryEx) {
                throw new IllegalStateException("Failed to encrypt token payload", retryEx);
            }
        }
    }

    private String encryptWithKey(SecretKey key, String plaintext) throws Exception {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private String decrypt(String encoded) throws Exception {
        byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
        if (combined.length <= GCM_IV_BYTES) {
            throw new IllegalArgumentException("Corrupt encrypted token");
        }
        byte[] iv = new byte[GCM_IV_BYTES];
        byte[] ciphertext = new byte[combined.length - GCM_IV_BYTES];
        System.arraycopy(combined, 0, iv, 0, GCM_IV_BYTES);
        System.arraycopy(combined, GCM_IV_BYTES, ciphertext, 0, ciphertext.length);

        SecretKey key = getOrCreateKey(false);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] plain = cipher.doFinal(ciphertext);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private SecretKey getOrCreateKey(boolean forceRegenerate) throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (forceRegenerate && ks.containsAlias(KEY_ALIAS)) {
            ks.deleteEntry(KEY_ALIAS);
        } else if (ks.containsAlias(KEY_ALIAS)) {
            KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }
        KeyGenerator keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        keyGen.init(spec);
        return keyGen.generateKey();
    }
}
