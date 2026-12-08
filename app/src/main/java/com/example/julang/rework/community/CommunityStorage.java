package com.example.julang.rework.community;
import java.util.List;
/** Worker-only storage boundary; Android implementation uses SQLite in noBackupFilesDir. */
public interface CommunityStorage {
    void cache(String account,String key,String json,long now);
    String cached(String account,String key,long now);
    void invalidate(String account);
    void clearAccount(String account);
    void enqueue(String account,CommunityModels.Pending pending);
    List<CommunityModels.Pending> pending(String account);
    void finish(String account,String operation,String state,long nextAttempt);
    void discard(String account,String operation);
    void draft(String account,String key,String json);
    String draft(String account,String key);
}
