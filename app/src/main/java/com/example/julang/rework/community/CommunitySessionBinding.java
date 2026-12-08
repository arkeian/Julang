package com.example.julang.rework.community;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.auth.AuthSession;
import java.util.concurrent.Executor;
/** Coordinator owns lifecycle: register once per feature host and close on host destruction. */
public final class CommunitySessionBinding implements CommunityRepository.Session,AuthSessionManager.SessionObserver,AutoCloseable {
    private final AuthSessionManager sessions;
    private final CommunityStorage storage;
    private final Executor worker;
    private String previous;
    private final Runnable invalidateUi;
    public CommunitySessionBinding(AuthSessionManager sessions,CommunityStorage storage,Executor worker,Runnable invalidateUi){
        this.sessions=sessions;
        this.storage=storage;
        this.worker=worker;
        this.invalidateUi=invalidateUi;
        previous=current()==null?null:current().account;
        sessions.addObserver(this);
    }
    @Override public CommunityRepository.Identity current(){
        AuthSession s=sessions.getCurrentSession();
        return s.isGuest()?null:new CommunityRepository.Identity(s.getAccountRef().getUserId(),s.getAccountRef().getSessionContextId());
    }
    @Override public synchronized void onSessionChanged(AuthSession session){
        String next=session.isGuest()?null:session.getAccountRef().getUserId();
        String old=previous;
        previous=next;
        if(old!=null&&!old.equals(next))worker.execute(()->storage.clearAccount(old));
        invalidateUi.run();
    }
    @Override public void close(){
        sessions.removeObserver(this);
    }
}
