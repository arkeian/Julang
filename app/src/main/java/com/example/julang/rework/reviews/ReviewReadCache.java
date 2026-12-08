package com.example.julang.rework.reviews;
import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.JsonObject;
import java.util.*;

/** Public review pages only, memory-only, discarded on account change. No private media/drafts. */
public final class ReviewReadCache {
    public static final long MAX_AGE_MS=5*60*1000;
    private static final class Entry {
        final JsonObject data;final long at;
        Entry(JsonObject data,long at) { this.data=data.deepCopy();this.at=at; }
    }
    private String account;
    private long generation;
    private final Map<String,Entry> entries=new LinkedHashMap<>();
    public synchronized long switchAccount(String id) {
        ContractIds.requireValidId("account",id);
        if(!Objects.equals(account,id)) { account=id;generation++;entries.clear(); }
        return generation;
    }
    public synchronized void clear() { entries.clear();generation++; }
    public synchronized void put(String id,long generation,String place,JsonObject data,long at) {
        if(!Objects.equals(account,id)||this.generation!=generation) return;
        ContractIds.requireValidId("place",place);
        if(entries.size()>=16) entries.remove(entries.keySet().iterator().next());
        entries.put(place,new Entry(data,at));
    }
    public synchronized JsonObject get(String id,String place,long now) {
        Entry e=entries.get(place);
        return Objects.equals(account,id)&&e!=null&&now>=e.at&&now-e.at<=MAX_AGE_MS?e.data.deepCopy():null;
    }
}
