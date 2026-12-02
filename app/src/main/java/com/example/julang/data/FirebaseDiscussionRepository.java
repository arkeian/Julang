package com.example.julang.data;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ruang diskusi real-time lewat Firebase Realtime Database (opsional). */
public class FirebaseDiscussionRepository implements DiscussionRepository {

    private static final String TAG = "FirebaseDiscussion";

    private final FirebaseDatabase database;
    private final FirebaseAuth auth;
    private final Map<String, ValueEventListener> active = new HashMap<>();

    public FirebaseDiscussionRepository(Context context) {
        database = FirebaseDatabase.getInstance();
        auth = FirebaseAuth.getInstance();
        try {
            database.setPersistenceEnabled(true);
        } catch (Exception ignored) {
            // Persistence hanya bisa diaktifkan sekali per proses.
        }
        if (auth.getCurrentUser() == null) {
            auth.signInAnonymously().addOnFailureListener(
                    e -> Log.w(TAG, "Auth anonim gagal: " + e.getMessage()));
        }
    }

    @Override
    public boolean isOnline() {
        return true;
    }

    private Query roomQuery(String roomId) {
        return database.getReference(AppConfig.FIREBASE_ROOMS)
                .child(roomId)
                .child("messages")
                .limitToLast(200);
    }

    @Override
    public void listen(String roomId, MessagesListener listener) {
        removeListener(roomId, listener);
        Query query = roomQuery(roomId);
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ChatMessage> messages = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Object value = child.getValue();
                    if (value instanceof Map) {
                        //noinspection unchecked
                        messages.add(ChatMessage.fromMap(
                                child.getKey(), roomId, (Map<?, ?>) value));
                    }
                }
                messages.sort((a, b) -> Long.compare(a.timestamp, b.timestamp));
                listener.onMessages(messages);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError("Firebase: " + error.getMessage());
            }
        };
        active.put(roomId, valueListener);
        query.addValueEventListener(valueListener);
    }

    @Override
    public void removeListener(String roomId, MessagesListener listener) {
        ValueEventListener old = active.remove(roomId);
        if (old != null) {
            roomQuery(roomId).removeEventListener(old);
        }
    }

    @Override
    public void send(String roomId, String sender, String text, SendCallback callback) {
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) {
            callback.onError("Pesan kosong");
            return;
        }
        DatabaseReference ref = database.getReference(AppConfig.FIREBASE_ROOMS)
                .child(roomId).child("messages").push();
        ChatMessage message = new ChatMessage(roomId, sender, clean, System.currentTimeMillis());
        ref.setValue(message.toMap())
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> callback.onError(
                        "Gagal mengirim: " + safeMessage(e)));
    }

    private String safeMessage(Exception e) {
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }

    @Override
    public void dispose() {
        for (Map.Entry<String, ValueEventListener> e : active.entrySet()) {
            roomQuery(e.getKey()).removeEventListener(e.getValue());
        }
        active.clear();
    }
}
