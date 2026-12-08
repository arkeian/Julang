package com.example.julang.rework.server;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Gson parser for Julang runtime v1 API envelopes (`contracts/runtime/v1/api-envelope.schema.json`).
 * Uses Gson only so JVM unit tests run without Android framework dependencies.
 */
public final class ApiEnvelopeParser {

    @FunctionalInterface
    public interface DataMapper<T> {
        T map(JsonElement dataElement);
    }

    public static final class ParsedError {
        public final String code;
        public final String message;
        public final boolean retryable;
        public final String requestId;

        public ParsedError(String code, String message, boolean retryable, String requestId) {
            this.code = code;
            this.message = message;
            this.retryable = retryable;
            this.requestId = requestId;
        }
    }

    private ApiEnvelopeParser() {
    }

    public static <T> AppResult<T> parse(int httpStatus, String rawBody, DataMapper<T> mapper) {
        if (rawBody == null || rawBody.trim().isEmpty()) {
            if (httpStatus == 401) {
                return AppResult.unauthorized("Sesi berakhir. Silakan masuk kembali.");
            }
            if (httpStatus == 403) {
                return AppResult.permissionRequired("Anda tidak memiliki akses untuk tindakan ini.");
            }
            boolean retryable = httpStatus == 429 || httpStatus >= 500;
            return AppResult.error(
                    "Server tidak mengembalikan data. Silakan coba lagi.",
                    "empty_body_http_" + httpStatus,
                    retryable);
        }

        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(rawBody);
            if (!parsed.isJsonObject()) {
                return AppResult.error(
                        "Format respons server tidak dikenali.",
                        "non_object_json",
                        false);
            }
            root = parsed.getAsJsonObject();
        } catch (JsonParseException ex) {
            return AppResult.error(
                    "Format respons server tidak valid.",
                    "json_parse_error",
                    false);
        }

        String version = getString(root, "contractVersion");
        if (!ContractIds.CONTRACT_VERSION.equals(version)) {
            return AppResult.error(
                    "Versi kontrak server tidak kompatibel.",
                    "contract_version_" + version,
                    false);
        }

        boolean ok = root.has("ok") && !root.get("ok").isJsonNull() && root.get("ok").getAsBoolean();
        boolean stale = false;
        if (root.has("meta") && root.get("meta").isJsonObject()) {
            JsonObject meta = root.getAsJsonObject("meta");
            if (meta.has("stale") && !meta.get("stale").isJsonNull()) {
                stale = meta.get("stale").getAsBoolean();
            }
        }

        if (ok && httpStatus >= 200 && httpStatus < 300) {
            try {
                JsonElement dataElem = root.get("data");
                T mapped = mapper.map(dataElem);
                if (mapped == null) {
                    return AppResult.empty("Belum ada data untuk ditampilkan.");
                }
                if (stale) {
                    return AppResult.stale(mapped, "Menampilkan data tersimpan sementara.");
                }
                return AppResult.success(mapped);
            } catch (RuntimeException ex) {
                return AppResult.error(
                        "Gagal memproses data dari server.",
                        "mapper_error_" + ex.getClass().getSimpleName(),
                        false);
            }
        }

        ParsedError err = parseError(root.get("error"));
        String safeUserMsg = err != null && err.message != null && !err.message.trim().isEmpty()
                ? err.message
                : defaultMessageForStatus(httpStatus);
        String code = err != null && err.code != null ? err.code : "INTERNAL_ERROR";
        boolean retryable = (err != null && err.retryable) || httpStatus == 429 || httpStatus >= 500;
        String detail = code + (err != null && err.requestId != null ? ":" + err.requestId : "");

        if (httpStatus == 401 || "UNAUTHORIZED".equals(code)) {
            return AppResult.unauthorized(safeUserMsg);
        }
        if (httpStatus == 403 || "FORBIDDEN".equals(code)) {
            return AppResult.permissionRequired(safeUserMsg);
        }
        return AppResult.error(safeUserMsg, detail, retryable);
    }

    public static ParsedError parseError(JsonElement errElem) {
        if (errElem == null || !errElem.isJsonObject()) {
            return null;
        }
        JsonObject obj = errElem.getAsJsonObject();
        String code = getString(obj, "code");
        String message = getString(obj, "message");
        boolean retryable = obj.has("retryable")
                && !obj.get("retryable").isJsonNull()
                && obj.get("retryable").getAsBoolean();
        String requestId = getString(obj, "requestId");
        return new ParsedError(code, message, retryable, requestId);
    }

    public static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    private static String defaultMessageForStatus(int httpStatus) {
        if (httpStatus == 429) {
            return "Terlalu banyak percobaan. Tunggu sebentar sebelum mencoba lagi.";
        }
        if (httpStatus >= 500) {
            return "Layanan sedang sibuk. Silakan coba lagi beberapa saat.";
        }
        return "Permintaan belum dapat diproses.";
    }
}
