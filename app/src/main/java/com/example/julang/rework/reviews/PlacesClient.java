package com.example.julang.rework.reviews;
import com.example.julang.rework.core.contracts.AppResult;
import com.google.gson.JsonObject;
import java.util.function.Supplier;

/** Synchronous operations; callers supply a worker executor. Tokens never enter screen models. */
public interface PlacesClient {
    String accountId();
    Runnable subscribeAccount(Runnable changed);
    <T> AppResult<T> asAccount(String account,Supplier<AppResult<T>> operation);
    AppResult<JsonObject> reviews(String placeId,String cursor);
    AppResult<JsonObject> mine(String placeId);
    AppResult<JsonObject> save(String placeId,int rating,String comment,String key);
    AppResult<JsonObject> delete(String placeId,String reviewId,String key);
    AppResult<JsonObject> report(String kind,String targetId,String reason,String key);
    AppResult<JsonObject> photos(String placeId,String cursor);
    AppResult<JsonObject> upload(String placeId,byte[] png,String alt,String license,String key);
    AppResult<byte[]> thumbnail(String mediaId);
    AppResult<JsonObject> deletePhoto(String mediaId,String key);
    AppResult<JsonObject> correction(String placeId,String details,String duplicateOf,String key);
}
