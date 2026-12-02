package com.example.julang.data;

import android.content.Context;
import android.util.Log;

import com.google.firebase.FirebaseApp;

/** Memilih Firebase jika google-services.json tersedia, jika tidak SQLite lokal. */
public class DiscussionRepositoryFactory {

    private static final String TAG = "DiscussionFactory";

    private final Context context;
    private DiscussionRepository repository;

    public DiscussionRepositoryFactory(Context context) {
        this.context = context.getApplicationContext();
    }

    public synchronized DiscussionRepository get() {
        if (repository != null) {
            return repository;
        }
        if (!FirebaseApp.getApps(context).isEmpty()) {
            try {
                repository = new FirebaseDiscussionRepository(context);
                return repository;
            } catch (Exception e) {
                Log.w(TAG, "Firebase tidak siap, memakai lokal", e);
            }
        }
        repository = new LocalDiscussionRepository(context);
        return repository;
    }

    public boolean isOnline() {
        return get().isOnline();
    }
}
