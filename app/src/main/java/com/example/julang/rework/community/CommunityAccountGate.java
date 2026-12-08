package com.example.julang.rework.community;
import java.util.Objects;
/** Suppress a response arriving after logout, account switch, or a new login. */
public final class CommunityAccountGate {
    private String account,session;
    private long generation;
    public synchronized void activate(String next,String sessionId){
        if(!Objects.equals(account,next)||!Objects.equals(session,sessionId)){
            account=next;
            session=sessionId;
            generation++;
        }
    }
    public synchronized long generation(){
        return generation;
    }
    public synchronized boolean accepts(String candidate,long expected){
        return Objects.equals(account,candidate)&&expected==generation;
    }
}
