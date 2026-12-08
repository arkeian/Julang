package com.example.julang.rework.reviews;

import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.*;
import java.util.UUID;

/** Small account-scoped saved-state value. Contains no token, URI or image data. */
public final class ReviewDraft {
    public final String account,comment,key,reviewId;
    public final int rating;

    private ReviewDraft(String account,int rating,String comment,String key,String reviewId) {
        this.account=ContractIds.requireValidId("account",account);
        if(rating<0||rating>5||comment.length()>2000||!key.matches("[A-Za-z0-9_.:-]{1,128}"))throw new IllegalArgumentException("Invalid draft");
        this.rating=rating;this.comment=comment;this.key=key;
        this.reviewId=reviewId==null?null:ContractIds.requireValidId("reviewId",reviewId);
    }
    public static ReviewDraft empty(String account){return new ReviewDraft(account,0,"",UUID.randomUUID().toString(),null);}
    public static ReviewDraft capture(String account,int rating,String comment,String key,String reviewId){return new ReviewDraft(account,rating,comment,key,reviewId);}
    public ReviewDraft edited(int rating,String comment){
        return this.rating==rating&&this.comment.equals(comment)?this:new ReviewDraft(account,rating,comment,UUID.randomUUID().toString(),reviewId);
    }
    public ReviewDraft identified(String reviewId){return new ReviewDraft(account,rating,comment,key,reviewId);}
    public String json(){
        JsonObject o=new JsonObject();o.addProperty("version",1);o.addProperty("account",account);o.addProperty("rating",rating);
        o.addProperty("comment",comment);o.addProperty("key",key);o.addProperty("reviewId",reviewId);return o.toString();
    }
    public static ReviewDraft restore(String account,String json){
        if(json==null||json.length()>16384)return empty(account);
        try{
            JsonObject o=JsonParser.parseString(json).getAsJsonObject();
            if(o.get("version").getAsInt()!=1||!account.equals(o.get("account").getAsString()))return empty(account);
            return new ReviewDraft(account,o.get("rating").getAsInt(),o.get("comment").getAsString(),o.get("key").getAsString(),
                    o.get("reviewId").isJsonNull()?null:o.get("reviewId").getAsString());
        }catch(RuntimeException e){return empty(account);}
    }
}
