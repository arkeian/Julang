package com.example.julang.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Database pesan diskusi mode lokal. */
public class ChatDbHelper extends SQLiteOpenHelper {

    private static final int VERSION = 1;

    public ChatDbHelper(Context context) {
        super(context, AppConfig.CHAT_DB, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE messages ("
                + "id TEXT PRIMARY KEY,"
                + "room_id TEXT NOT NULL,"
                + "sender TEXT NOT NULL,"
                + "text TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_messages_room ON messages(room_id, created_at)");
        seed(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS messages");
        onCreate(db);
    }

    private void insert(SQLiteDatabase db, String id, String room, String sender,
                        String text, long time) {
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("room_id", room);
        v.put("sender", sender);
        v.put("text", text);
        v.put("created_at", time);
        db.insertWithOnConflict("messages", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void seed(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        long day = 24L * 60L * 60L * 1000L;

        insert(db, "seed-borobudur-1", "borobudur", "Pemandu Julang",
                "Selamat datang di Borobudur. Datanglah pagi hari agar relief terlihat jelas "
                        + "dan udara masih sejuk. Jangan naik ke atas stupa, ya.", now - 2 * day);
        insert(db, "seed-borobudur-2", "borobudur", "Raka",
                "Pemandangan matahari terbit dari Punthuk Setumbu juga bagus. Bawa jaket karena "
                        + "angin pagi cukup dingin.", now - day - 3 * 60 * 60 * 1000L);
        insert(db, "seed-prambanan-1", "prambanan", "Wildan",
                "Coba datang sore menjelang golden hour. Relief Ramayana di candi Siwa "
                        + "detail banget kalau cahayanya pas.", now - 3 * day);
        insert(db, "seed-prambanan-2", "prambanan", "Pemandu Julang",
                "Gunakan pakaian sopan dan jangan memanjat struktur candi. Tiket terusan "
                        + "Prambanan-Borobudur bisa dipertimbangkan kalau mau hemat.", now - 2 * day);
        insert(db, "seed-toraja-1", "tana_toraja", "Abiyyu",
                "Kalau kebetulan ada upacara Rambu Solo, tanyakan dulu kepada pemandu sebelum "
                        + "memotret. Hormati prosesi keluarga.", now - 4 * day);
        insert(db, "seed-kota_lama-1", "kota_lama_surabaya", "Pemandu Julang",
                "Kota Lama Surabaya enak dijelajahi pagi hari. Jangan lupa mampir ke Jembatan "
                        + "Merah dan gedung-gedung art deco di sekitarnya.", now - 6 * 60 * 60 * 1000L);
        insert(db, "seed-ampel-1", "ampel", "Raka",
                "Di Ampel, lepas alas kaki saat masuk masjid. Banyak kuliner legendaris di "
                        + "sekitar gang, jadi datang dengan perut kosong.", now - 4 * 60 * 60 * 1000L);
        insert(db, "seed-trowulan-1", "trowulan", "Wildan",
                "Situs Trowulan luas. Pakai topi dan bawa air minum. Museum Majapahit juga "
                        + "menyimpan banyak artefak yang menarik.", now - 2 * day);
    }
}
