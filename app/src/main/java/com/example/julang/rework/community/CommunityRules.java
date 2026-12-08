package com.example.julang.rework.community;
import java.util.regex.Pattern;
public final class CommunityRules {
    private static final Pattern UNSAFE=Pattern.compile("[<>\\x00-\\x08\\x0b-\\x1f\\x7f\\u202a-\\u202e\\u2066-\\u2069]|(?:[a-z][a-z0-9+.-]*://|(?:https?|javascript|data|vbscript|file|content|intent|tel|mailto|blob|asset|julang)\\s*:)|www\\.|&#|&lt;|&gt;",Pattern.CASE_INSENSITIVE);
    private CommunityRules(){
    }
    public static String text(String value,int max) {
        if(value==null||value.trim().isEmpty()||value.length()>max||UNSAFE.matcher(value).find())throw new IllegalArgumentException("Gunakan teks biasa tanpa tautan. Tandai tempat melalui direktori.");
        return value.trim();
    }
    public static String communityId(String scope,String name) {
        if(!java.util.Arrays.asList("topic","region","city").contains(scope))throw new IllegalArgumentException("scope");
        String slug=java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+","_").replaceAll("^_+|_+$","");
        if(slug.isEmpty())throw new IllegalArgumentException("community");
        return com.example.julang.rework.core.contracts.ContractIds.requireValidId("community",scope+"_"+slug);
    }
    public static String placeCommunity(String placeId){
        com.example.julang.rework.core.contracts.ContractIds.requireValidId("place",placeId);
        try {byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(placeId.getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder hex=new StringBuilder();for(byte b:bytes)hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return "place_"+hex.substring(0,32);}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    public static String communityName(String id){int split=id.indexOf('_');return split<0?id:id.substring(split+1).replace('_',' ');}
    public static String wireMethod(String method){return "PATCH".equals(method)?"PUT":method;}
    public static String syncState(int status) {
        if(status>=200&&status<300)return "SYNCED";
        if(status==401)return "AUTH_REQUIRED";
        if(status==0||status==429||status>=500)return "PENDING";
        return "REJECTED";
    }
}
