package com.example.julang.rework.community;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import com.example.julang.data.AppConfig;
import com.example.julang.rework.core.contracts.AppResult;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Reads the original device-local discussion database without upgrading, copying or publishing it. */
public final class LegacyConversationArchive {
    private static final int MAX_PAGE_SIZE = 100;
    private final File databaseFile;

    public static final class Room {
        public final String roomId;
        public final long messageCount;
        public final long lastMessageAt;

        Room(String roomId, long messageCount, long lastMessageAt) {
            this.roomId = roomId;
            this.messageCount = messageCount;
            this.lastMessageAt = lastMessageAt;
        }
    }

    public static final class Message {
        public final String originalId, roomId, senderLabel, text;
        public final long createdAt, rowId;

        Message(String originalId, String roomId, String senderLabel, String text, long createdAt, long rowId) {
            this.originalId = originalId;
            this.roomId = roomId;
            this.senderLabel = senderLabel;
            this.text = text;
            this.createdAt = createdAt;
            this.rowId = rowId;
        }
    }

    public static final class RoomPage {
        public final List<Room> rooms;
        public final String nextRoomId;

        RoomPage(List<Room> rooms, String nextRoomId) {
            this.rooms = Collections.unmodifiableList(rooms);
            this.nextRoomId = nextRoomId;
        }
    }

    public static final class MessageCursor {
        public final long createdAt, rowId;

        public MessageCursor(long createdAt, long rowId) {
            this.createdAt = createdAt;
            this.rowId = rowId;
        }
    }

    public static final class MessagePage {
        public final List<Message> messages;
        public final MessageCursor nextCursor;

        MessagePage(List<Message> messages, MessageCursor nextCursor) {
            this.messages = Collections.unmodifiableList(messages);
            this.nextCursor = nextCursor;
        }
    }

    public LegacyConversationArchive(Context context) {
        this(context.getDatabasePath(AppConfig.CHAT_DB));
    }

    LegacyConversationArchive(File databaseFile) {
        this.databaseFile = databaseFile;
    }

    public boolean exists() {
        return databaseFile.isFile();
    }

    /** Run on a feature worker; room IDs remain original local labels, not server identifiers. */
    public AppResult<RoomPage> rooms(String afterRoomId, int pageSize) {
        int limit = limit(pageSize);
        if (!exists()) return AppResult.empty("Tidak ada arsip diskusi lama pada perangkat ini.");
        String sql = "SELECT room_id, COUNT(*), MAX(created_at) FROM messages"
                + (afterRoomId == null ? "" : " WHERE room_id > ?")
                + " GROUP BY room_id ORDER BY room_id LIMIT ?";
        String[] args = afterRoomId == null ? new String[]{String.valueOf(limit + 1)}
                : new String[]{afterRoomId, String.valueOf(limit + 1)};
        try (SQLiteDatabase db = openReadOnly(); Cursor rows = db.rawQuery(sql, args)) {
            List<Room> rooms = new ArrayList<>();
            while (rooms.size() < limit && rows.moveToNext()) {
                rooms.add(new Room(rows.getString(0), rows.getLong(1), rows.getLong(2)));
            }
            String next = rows.moveToNext() && !rooms.isEmpty() ? rooms.get(rooms.size() - 1).roomId : null;
            return AppResult.success(new RoomPage(rooms, next));
        } catch (SQLiteException unavailable) {
            return unreadable();
        }
    }

    public AppResult<MessagePage> messages(String roomId, MessageCursor after, int pageSize) {
        int limit = limit(pageSize);
        if (roomId == null) throw new IllegalArgumentException("Missing archive room");
        if (!exists()) return AppResult.empty("Tidak ada arsip diskusi lama pada perangkat ini.");
        String sql = "SELECT id, room_id, sender, text, created_at, rowid FROM messages WHERE room_id = ?"
                + (after == null ? "" : " AND (created_at > ? OR (created_at = ? AND rowid > ?))")
                + " ORDER BY created_at, rowid LIMIT ?";
        String[] args = after == null ? new String[]{roomId, String.valueOf(limit + 1)}
                : new String[]{roomId, String.valueOf(after.createdAt), String.valueOf(after.createdAt),
                        String.valueOf(after.rowId), String.valueOf(limit + 1)};
        try (SQLiteDatabase db = openReadOnly(); Cursor rows = db.rawQuery(sql, args)) {
            List<Message> messages = new ArrayList<>();
            while (messages.size() < limit && rows.moveToNext()) {
                messages.add(new Message(rows.getString(0), rows.getString(1), rows.getString(2),
                        rows.getString(3), rows.getLong(4), rows.getLong(5)));
            }
            Message last = messages.isEmpty() ? null : messages.get(messages.size() - 1);
            MessageCursor next = rows.moveToNext() && last != null
                    ? new MessageCursor(last.createdAt, last.rowId) : null;
            return AppResult.success(new MessagePage(messages, next));
        } catch (SQLiteException unavailable) {
            return unreadable();
        }
    }

    private SQLiteDatabase openReadOnly() {
        // SQLiteOpenHelper would create or upgrade this legacy database; never use it for the archive.
        return SQLiteDatabase.openDatabase(databaseFile.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                corrupted -> { /* Preserve the original file; Android's default handler deletes it. */ });
    }

    private static int limit(int requested) {
        if (requested < 1) throw new IllegalArgumentException("Page size must be positive");
        return Math.min(requested, MAX_PAGE_SIZE);
    }

    private static <T> AppResult<T> unreadable() {
        return AppResult.error("Arsip diskusi lama tidak dapat dibaca. Data asli tetap disimpan.",
                "LEGACY_ARCHIVE_UNREADABLE", true);
    }
}
