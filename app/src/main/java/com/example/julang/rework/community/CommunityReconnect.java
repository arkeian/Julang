package com.example.julang.rework.community;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.Executor;
/** Foreground-only reconnect. API24 baseline; no service, secret, or new permission. */
final class CommunityReconnect implements AutoCloseable {
    private final ConnectivityManager connectivity;
    private final Executor worker;
    private final CommunityRepository repo;
    private final Runnable changed;
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private boolean registered;
    private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network network){
            main.post(CommunityReconnect.this::schedule);
        }
    }
    ;
    CommunityReconnect(Context context,Executor worker,CommunityRepository repo,Runnable changed){
        this.connectivity=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        this.worker=worker;
        this.repo=repo;
        this.changed=changed;
    }
    void start(){
        if(connectivity!=null){
            connectivity.registerDefaultNetworkCallback(callback);
            registered=true;
        }
        schedule();
    }
    private final Runnable retry=this::schedule;
    private void schedule(){
        if(closed)return;
        main.removeCallbacks(retry);
        worker.execute(()->{
            if(closed)return;
            boolean hadPending=!repo.pending().isEmpty();
            repo.sync();
            boolean remains=!repo.pending().isEmpty();
            main.post(()->{
                if(closed)return;
                if(hadPending)changed.run();
                if(remains)main.postDelayed(retry,61000);
            }
            );
        }
        );
    }
    @Override public void close(){
        closed=true;
        main.removeCallbacks(retry);
        if(registered){
            connectivity.unregisterNetworkCallback(callback);
            registered=false;
        }
    }
}
