package com.example.julang.rework.reviews;

import com.example.julang.rework.core.contracts.*;
import com.google.gson.*;

/** Reject malformed remote values on the worker before any native view reads them. */
public final class PlacesPayloadValidator {
    private PlacesPayloadValidator() { }
    public static void reviews(JsonObject data) {
        cursor(data);
        JsonArray rows=array(data,"reviews");
        java.util.Set<String> ids=new java.util.HashSet<>();
        for(JsonElement element:rows){
            JsonObject row=element.getAsJsonObject();
            review(row);
            if(!"ACTIVE".equals(string(row,"moderationState"))||!ids.add(string(row,"reviewId")))throw new IllegalArgumentException("Invalid public review page");
        }
        JsonObject a=data.getAsJsonObject("aggregate");
        int count=integer(a,"reviewCount");
        if(count<rows.size())throw new IllegalArgumentException("Review count smaller than page");
        JsonElement value=a.get("averageRating");
        if(value==null || (count==0)!=value.isJsonNull())throw new IllegalArgumentException("Missing aggregate");
        if(count>0){if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("Expected numeric average");double n=value.getAsDouble();if(!Double.isFinite(n)||n<1||n>5)throw new IllegalArgumentException("Invalid average");}
    }
    public static void reviews(JsonObject data,String placeId){
        reviews(data);
        for(JsonElement row:data.getAsJsonArray("reviews"))context(row.getAsJsonObject(),placeId,null);
    }
    public static void mine(JsonObject data,String placeId,String account){
        mine(data);
        if(!data.get("review").isJsonNull())context(data.getAsJsonObject("review"),placeId,account);
    }
    public static void savedReview(JsonObject data,String placeId,String account){
        JsonObject row=data.getAsJsonObject("review");review(row);context(row,placeId,account);
    }
    private static void context(JsonObject row,String placeId,String account){
        if(!placeId.equals(string(row,"placeId"))||(account!=null&&!account.equals(string(row,"authorUserId"))))throw new IllegalArgumentException("Review context mismatch");
    }
    public static void deleted(JsonObject data){
        JsonElement value=data.get("deleted");
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isBoolean()||!value.getAsBoolean())throw new IllegalArgumentException("Missing deletion confirmation");
    }
    public static void mine(JsonObject data){JsonElement r=data.get("review");if(r==null)throw new IllegalArgumentException("Missing own review");if(!r.isJsonNull())review(r.getAsJsonObject());}
    public static void review(JsonObject row) {
        new ReviewRef(string(row,"reviewId"),string(row,"placeId"),string(row,"authorUserId"),integer(row,"rating"),nullable(row,"comment"),
                nullableLong(row,"verifiedAtEpochMs"),nonnegativeLong(row,"createdAtEpochMs"),ThreadRef.ModerationState.valueOf(string(row,"moderationState")));
        if(nullable(row,"comment")!=null&&nullable(row,"comment").length()>2000)throw new IllegalArgumentException("Review too long");
    }
    public static void photos(JsonObject data){cursor(data);for(JsonElement row:array(data,"photos"))photo(row.getAsJsonObject());}
    public static void photo(JsonObject row) {
        new MediaRef(string(row,"mediaId"),string(row,"contentType"),nonnegativeLong(row,"byteSize"),nullable(row,"sha256"),string(row,"safeUri"),
                string(row,"ownerUserId"),ThreadRef.Visibility.valueOf(string(row,"visibility")),nullable(row,"altDescription"),ThreadRef.ModerationState.valueOf(string(row,"moderationState")));
        ContractIds.requireValidId("placeId",string(row,"placeId"));
        if(integer(row,"width")<1||integer(row,"width")>2048||integer(row,"height")<1||integer(row,"height")>2048)throw new IllegalArgumentException("Invalid image dimensions");
        if(!"CC0-1.0".equals(string(row,"license"))&&!"CC-BY-4.0".equals(string(row,"license")))throw new IllegalArgumentException("Unknown image license");
        String alt=nullable(row,"altDescription");if(alt!=null&&alt.length()>200)throw new IllegalArgumentException("Alt too long");
    }
    private static JsonArray array(JsonObject o,String key){JsonArray a=o.getAsJsonArray(key);if(a==null||a.size()>50)throw new IllegalArgumentException("Invalid page");return a;}
    private static void cursor(JsonObject data){String c=nullable(data,"nextCursor");if(c!=null&&(c.length()>1024||!c.matches("[A-Za-z0-9_-]+")))throw new IllegalArgumentException("Invalid cursor");}
    private static String string(JsonObject o,String k){return ContractIds.requireNonBlank(k,o.get(k).getAsString());}
    private static String nullable(JsonObject o,String k){JsonElement v=o.get(k);return v==null||v.isJsonNull()?null:v.getAsString();}
    private static int integer(JsonObject o,String k){long n=nonnegativeLong(o,k);if(n>Integer.MAX_VALUE)throw new IllegalArgumentException("Number too large");return (int)n;}
    private static long nonnegativeLong(JsonObject o,String k){if(!o.get(k).getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("Expected number");long n=o.get(k).getAsBigDecimal().longValueExact();if(n<0)throw new IllegalArgumentException("Negative timestamp or size");return n;}
    private static Long nullableLong(JsonObject o,String k){return o.get(k)==null||o.get(k).isJsonNull()?null:nonnegativeLong(o,k);}
    public static boolean boundedThumbnail(byte[] png){
        byte[] magic={(byte)137,80,78,71,13,10,26,10};
        if(png.length<33||png.length>2*1024*1024)return false;
        for(int i=0;i<magic.length;i++)if(png[i]!=magic[i])return false;
        java.nio.ByteBuffer header=java.nio.ByteBuffer.wrap(png);
        return header.getInt(8)==13&&header.getInt(12)==0x49484452
                &&header.getInt(16)>0&&header.getInt(16)<=160&&header.getInt(20)>0&&header.getInt(20)<=160;
    }
}
