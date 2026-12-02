package com.example.julang.data;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** Satu pesan di ruang diskusi destinasi. */
public class ChatMessage {

    public String id = "";
    public String roomId = "";
    public String sender = "";
    public String text = "";
    public long timestamp;

    public ChatMessage() {
    }

    public ChatMessage(String roomId, String sender, String text, long timestamp) {
        this.roomId = roomId;
        this.sender = sender;
        this.text = text;
        this.timestamp = timestamp;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("sender", sender);
        map.put("text", text);
        map.put("timestamp", timestamp);
        return map;
    }

    public static ChatMessage fromMap(String id, String roomId, Map<?, ?> map) {
        ChatMessage m = new ChatMessage();
        m.id = id == null ? "" : id;
        m.roomId = roomId == null ? "" : roomId;
        Object s = map.get("sender");
        Object t = map.get("text");
        Object ts = map.get("timestamp");
        m.sender = s == null ? "Pengunjung" : String.valueOf(s);
        m.text = t == null ? "" : String.valueOf(t);
        if (ts instanceof Number) {
            m.timestamp = ((Number) ts).longValue();
        }
        return m;
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("roomId", roomId);
            o.put("sender", sender);
            o.put("text", text);
            o.put("timestamp", timestamp);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static ChatMessage fromJson(JSONObject o) {
        ChatMessage m = new ChatMessage();
        m.id = o.optString("id", "");
        m.roomId = o.optString("roomId", "");
        m.sender = o.optString("sender", "Pengunjung");
        m.text = o.optString("text", "");
        m.timestamp = o.optLong("timestamp", 0);
        return m;
    }
}
