package com.example.julang.rework.community;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.julang.rework.core.contracts.AppResult;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LegacyConversationArchiveTest {
    @Test
    public void missingArchiveIsEmptyAndNeverCreated() {
        File file = fixtureFile();
        LegacyConversationArchive archive = new LegacyConversationArchive(file);
        assertEquals(AppResult.State.EMPTY, archive.rooms(null, 20).getState());
        assertEquals(AppResult.State.EMPTY, archive.messages("borobudur", null, 20).getState());
        assertFalse(file.exists());
    }

    @Test
    public void preservesOriginalMessagesAndPaginatesBeyondOldLimitWithoutWriting() throws Exception {
        File file = fixtureFile();
        String unusualRoom = "local' OR 1=1 --";
        try {
            try (SQLiteDatabase db = createArchive(file)) {
                db.beginTransaction();
                try {
                    for (int i = 0; i < 205; i++) {
                        insert(db, "old_" + i, unusualRoom, "Nama lama ' 雨", "Pesan asli " + i,
                                i < 103 ? 0 : 1234);
                    }
                    insert(db, "seed-borobudur-1", "borobudur", "Pemandu Julang", "Catatan lama", 1000);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
            byte[] before = digest(file);
            LegacyConversationArchive archive = new LegacyConversationArchive(file);
            Set<String> ids = new HashSet<>();
            LegacyConversationArchive.MessageCursor cursor = null;
            do {
                AppResult<LegacyConversationArchive.MessagePage> result = archive.messages(unusualRoom, cursor, 37);
                assertEquals(AppResult.State.SUCCESS, result.getState());
                for (LegacyConversationArchive.Message message : result.getData().messages) {
                    assertTrue(ids.add(message.originalId));
                    assertEquals(unusualRoom, message.roomId);
                    assertEquals("Nama lama ' 雨", message.senderLabel);
                    assertEquals("Pesan asli " + message.originalId.substring(4), message.text);
                }
                cursor = result.getData().nextCursor;
            } while (cursor != null);
            assertEquals(205, ids.size());
            LegacyConversationArchive.RoomPage first = archive.rooms(null, 1).getData();
            assertEquals(1, first.rooms.size());
            assertNotNull(first.nextRoomId);
            LegacyConversationArchive.RoomPage second = archive.rooms(first.nextRoomId, 1).getData();
            assertEquals(1, second.rooms.size());
            assertNull(second.nextRoomId);
            assertNotEquals(first.rooms.get(0).roomId, second.rooms.get(0).roomId);
            assertArrayEquals(before, digest(file));
        } finally {
            deleteFixture(file);
        }
    }

    @Test
    public void corruptDatabaseIsNeverDeletedByDefaultCorruptionHandler() throws Exception {
        File file = fixtureFile();
        try {
            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write("legacy database bytes requiring recovery".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            byte[] before = digest(file);
            LegacyConversationArchive archive = new LegacyConversationArchive(file);
            assertEquals(AppResult.State.ERROR, archive.rooms(null, 20).getState());
            assertTrue(file.isFile());
            assertArrayEquals(before, digest(file));
        } finally {
            deleteFixture(file);
        }
    }

    @Test
    public void unreadableSchemaIsReportedWithoutReplacingOriginalDatabase() throws Exception {
        File file = fixtureFile();
        try {
            try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                db.execSQL("CREATE TABLE unexpected(value TEXT)");
            }
            byte[] before = digest(file);
            LegacyConversationArchive archive = new LegacyConversationArchive(file);
            assertEquals(AppResult.State.ERROR, archive.rooms(null, 20).getState());
            assertEquals(AppResult.State.ERROR, archive.messages("borobudur", null, 20).getState());
            assertArrayEquals(before, digest(file));
        } finally {
            deleteFixture(file);
        }
    }

    private static File fixtureFile() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return new File(context.getCacheDir(), "legacy_archive_test_" + System.nanoTime() + ".db");
    }

    private static SQLiteDatabase createArchive(File file) {
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        db.execSQL("CREATE TABLE messages(id TEXT PRIMARY KEY, room_id TEXT NOT NULL, sender TEXT NOT NULL,"
                + " text TEXT NOT NULL, created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_messages_room ON messages(room_id, created_at)");
        return db;
    }

    private static void insert(SQLiteDatabase db, String id, String room, String sender, String text, long at) {
        ContentValues row = new ContentValues();
        row.put("id", id);
        row.put("room_id", room);
        row.put("sender", sender);
        row.put("text", text);
        row.put("created_at", at);
        db.insertOrThrow("messages", null, row);
    }

    private static void deleteFixture(File file) {
        SQLiteDatabase.deleteDatabase(file);
    }

    private static byte[] digest(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[4096];
            int size;
            while ((size = input.read(buffer)) != -1) digest.update(buffer, 0, size);
        }
        return digest.digest();
    }
}
