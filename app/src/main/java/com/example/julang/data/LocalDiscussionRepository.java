package com.example.julang.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ruang diskusi offline berbasis SQLite. */
public class LocalDiscussionRepository implements DiscussionRepository {

    private static final String TAG = "LocalDiscussion";

    private final ChatDbHelper helper;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, List<MessagesListener>> listeners = new HashMap<>();

    public LocalDiscussionRepository(Context context) {
        helper = new ChatDbHelper(context.getApplicationContext());
    }

    @Override
    public boolean isOnline() {
        return false;
    }

    @Override
    public void listen(String roomId, MessagesListener listener) {
        synchronized (listeners) {
            List<MessagesListener> list = listeners.get(roomId);
            if (list == null) {
                list = new ArrayList<>();
                listeners.put(roomId, list);
            }
            if (!list.contains(listener)) {
                list.add(listener);
            }
        }
        load(roomId, listener);
    }

    @Override
    public void removeListener(String roomId, MessagesListener listener) {
        synchronized (listeners) {
            List<MessagesListener> list = listeners.get(roomId);
            if (list != null) {
                list.remove(listener);
            }
        }
    }

    private void load(String roomId, MessagesListener listener) {
        executor.execute(() -> {
            List<ChatMessage> messages = query(roomId);
            main.post(() -> listener.onMessages(messages));
        });
    }

    private List<ChatMessage> query(String roomId) {
        List<ChatMessage> out = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM (SELECT * FROM messages WHERE room_id = ? "
                        + "ORDER BY created_at DESC LIMIT 200) ORDER BY created_at ASC",
                new String[]{roomId})) {
            while (c.moveToNext()) {
                ChatMessage m = new ChatMessage();
                m.id = c.getString(c.getColumnIndexOrThrow("id"));
                m.roomId = c.getString(c.getColumnIndexOrThrow("room_id"));
                m.sender = c.getString(c.getColumnIndexOrThrow("sender"));
                m.text = c.getString(c.getColumnIndexOrThrow("text"));
                m.timestamp = c.getLong(c.getColumnIndexOrThrow("created_at"));
                out.add(m);
            }
        } catch (Exception e) {
            Log.e(TAG, "Gagal membaca pesan", e);
        }
        return out;
    }

    @Override
    public void send(String roomId, String sender, String text, SendCallback callback) {
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) {
            main.post(() -> callback.onError("Pesan kosong"));
            return;
        }
        executor.execute(() -> {
            try {
                SQLiteDatabase db = helper.getWritableDatabase();
                ContentValues v = new ContentValues();
                v.put("id", UUID.randomUUID().toString());
                v.put("room_id", roomId);
                v.put("sender", sender);
                v.put("text", clean);
                v.put("created_at", System.currentTimeMillis());
                db.insertOrThrow("messages", null, v);
                notifyRoom(roomId);
                main.post(callback::onSuccess);
            } catch (Exception e) {
                Log.e(TAG, "Gagal menyimpan pesan", e);
                main.post(() -> callback.onError("Pesan gagal disimpan"));
            }
        });
    }

    private void notifyRoom(String roomId) {
        List<MessagesListener> copy;
        synchronized (listeners) {
            List<MessagesListener> list = listeners.get(roomId);
            if (list == null) {
                return;
            }
            copy = new ArrayList<>(list);
        }
        List<ChatMessage> messages = query(roomId);
        main.post(() -> {
            for (MessagesListener l : copy) {
                l.onMessages(messages);
            }
        });
    }

    @Override
    public void dispose() {
        executor.shutdownNow();
        synchronized (listeners) {
            listeners.clear();
        }
    }
}
