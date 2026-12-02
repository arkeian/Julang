package com.example.julang.data;

import java.util.List;

/** Kontrak ruang diskusi: implementasi lokal (SQLite) atau Firebase. */
public interface DiscussionRepository {

    interface MessagesListener {
        void onMessages(List<ChatMessage> messages);

        void onError(String message);
    }

    interface SendCallback {
        void onSuccess();

        void onError(String message);
    }

    boolean isOnline();

    void listen(String roomId, MessagesListener listener);

    void removeListener(String roomId, MessagesListener listener);

    void send(String roomId, String sender, String text, SendCallback callback);

    void dispose();
}
