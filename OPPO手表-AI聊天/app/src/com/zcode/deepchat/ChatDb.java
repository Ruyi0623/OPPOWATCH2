package com.zcode.deepchat;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 本地会话库：conversations / messages，逐条落库，重启不丢。 */
final class ChatDb extends SQLiteOpenHelper {
    private static final String NAME = "chat.db";
    private static final int VERSION = 2;
    private static ChatDb instance;

    static synchronized ChatDb get(Context c) {
        if (instance == null) instance = new ChatDb(c.getApplicationContext());
        return instance;
    }

    /** 会话摘要（用于历史列表）。 */
    static final class Conv {
        long id;
        String title = "";
        String preview = "";
        long updatedAt;
    }

    private ChatDb(Context c) {
        super(c, NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE conversations ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL DEFAULT '',"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE messages ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "conv_id INTEGER NOT NULL,"
                + "role TEXT NOT NULL,"
                + "content TEXT NOT NULL DEFAULT '',"
                + "reasoning TEXT NOT NULL DEFAULT '',"
                + "cache_hit INTEGER NOT NULL DEFAULT 0,"
                + "cache_miss INTEGER NOT NULL DEFAULT 0,"
                + "prompt_tokens INTEGER NOT NULL DEFAULT 0,"
                + "completion_tokens INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_msg_conv ON messages(conv_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE messages ADD COLUMN cache_hit INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN cache_miss INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN prompt_tokens INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN completion_tokens INTEGER NOT NULL DEFAULT 0");
        }
    }

    // ---------------------------------------------------------------- 会话

    long createConversation(String title) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("title", title == null ? "" : title);
        v.put("created_at", now);
        v.put("updated_at", now);
        return getWritableDatabase().insert("conversations", null, v);
    }

    void renameConversation(long id, String title) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        getWritableDatabase().update("conversations", v, "_id=?",
                new String[]{String.valueOf(id)});
    }

    void touchConversation(long id) {
        ContentValues v = new ContentValues();
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("conversations", v, "_id=?",
                new String[]{String.valueOf(id)});
    }

    Conv latestConversation() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT c._id, c.title, c.updated_at,"
                        + " (SELECT content FROM messages m WHERE m.conv_id=c._id"
                        + "  ORDER BY m._id DESC LIMIT 1) AS preview"
                        + " FROM conversations c ORDER BY c.updated_at DESC LIMIT 1", null);
        try {
            if (c.moveToFirst()) {
                Conv conv = new Conv();
                conv.id = c.getLong(0);
                conv.title = c.getString(1);
                conv.updatedAt = c.getLong(2);
                conv.preview = cleanPreview(c.getString(3));
                return conv;
            }
        } finally {
            c.close();
        }
        return null;
    }

    Conv conversation(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT c._id, c.title, c.updated_at,"
                        + " (SELECT content FROM messages m WHERE m.conv_id=c._id"
                        + "  ORDER BY m._id DESC LIMIT 1) AS preview"
                        + " FROM conversations c WHERE c._id=? LIMIT 1",
                new String[]{String.valueOf(id)});
        try {
            if (c.moveToFirst()) {
                Conv conv = new Conv();
                conv.id = c.getLong(0);
                conv.title = c.getString(1);
                conv.updatedAt = c.getLong(2);
                conv.preview = cleanPreview(c.getString(3));
                return conv;
            }
        } finally {
            c.close();
        }
        return null;
    }

    List<Conv> conversations() {
        List<Conv> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT c._id, c.title, c.updated_at,"
                        + " (SELECT content FROM messages m WHERE m.conv_id=c._id"
                        + "  ORDER BY m._id DESC LIMIT 1) AS preview"
                        + " FROM conversations c ORDER BY c.updated_at DESC", null);
        try {
            while (c.moveToNext()) {
                Conv conv = new Conv();
                conv.id = c.getLong(0);
                conv.title = c.getString(1);
                conv.updatedAt = c.getLong(2);
                conv.preview = cleanPreview(c.getString(3));
                out.add(conv);
            }
        } finally {
            c.close();
        }
        return out;
    }

    void deleteConversation(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("messages", "conv_id=?", new String[]{String.valueOf(id)});
            db.delete("conversations", "_id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    void clearAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("messages", null, null);
            db.delete("conversations", null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---------------------------------------------------------------- 消息

    long addMessage(long convId, String role, String content, String reasoning) {
        return addMessage(convId, role, content, reasoning, 0, 0, 0, 0);
    }

    long addMessage(long convId, String role, String content, String reasoning,
                    int cacheHit, int cacheMiss, int promptTokens, int completionTokens) {
        ContentValues v = new ContentValues();
        v.put("conv_id", convId);
        v.put("role", role);
        v.put("content", content == null ? "" : content);
        v.put("reasoning", reasoning == null ? "" : reasoning);
        v.put("cache_hit", cacheHit);
        v.put("cache_miss", cacheMiss);
        v.put("prompt_tokens", promptTokens);
        v.put("completion_tokens", completionTokens);
        v.put("created_at", System.currentTimeMillis());
        long id = getWritableDatabase().insert("messages", null, v);
        touchConversation(convId);
        return id;
    }

    void updateMessage(long id, String content, String reasoning) {
        ContentValues v = new ContentValues();
        v.put("content", content == null ? "" : content);
        v.put("reasoning", reasoning == null ? "" : reasoning);
        getWritableDatabase().update("messages", v, "_id=?",
                new String[]{String.valueOf(id)});
    }

    void deleteMessage(long id) {
        getWritableDatabase().delete("messages", "_id=?", new String[]{String.valueOf(id)});
    }

    List<Msg> messages(long convId) {
        List<Msg> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("messages",
                new String[]{"_id", "conv_id", "role", "content", "reasoning",
                        "cache_hit", "cache_miss", "prompt_tokens", "completion_tokens",
                        "created_at"},
                "conv_id=?", new String[]{String.valueOf(convId)}, null, null, "_id ASC");
        try {
            while (c.moveToNext()) {
                out.add(readMsg(c));
            }
        } finally {
            c.close();
        }
        return out;
    }

    /** 最近一条助手消息，用于“重试”。 */
    Msg lastAssistant(long convId) {
        Cursor c = getReadableDatabase().query("messages",
                new String[]{"_id", "conv_id", "role", "content", "reasoning",
                        "cache_hit", "cache_miss", "prompt_tokens", "completion_tokens",
                        "created_at"},
                "conv_id=? AND role='assistant'", new String[]{String.valueOf(convId)},
                null, null, "_id DESC", "1");
        try {
            if (c.moveToFirst()) {
                return readMsg(c);
            }
        } finally {
            c.close();
        }
        return null;
    }

    /** {cacheHit, promptTokens, completionTokens, assistantCount} */
    int[] cacheTotals() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT SUM(cache_hit), SUM(prompt_tokens), SUM(completion_tokens), COUNT(*)"
                        + " FROM messages WHERE role='assistant'", null);
        try {
            if (c.moveToFirst()) {
                return new int[]{(int) c.getLong(0), (int) c.getLong(1),
                        (int) c.getLong(2), (int) c.getLong(3)};
            }
        } finally {
            c.close();
        }
        return new int[]{0, 0, 0, 0};
    }

    private static Msg readMsg(Cursor c) {
        Msg m = new Msg();
        m.id = c.getLong(0);
        m.convId = c.getLong(1);
        m.role = c.getString(2);
        m.content = c.getString(3);
        m.reasoning = c.getString(4);
        m.cacheHit = c.getInt(5);
        m.cacheMiss = c.getInt(6);
        m.promptTokens = c.getInt(7);
        m.completionTokens = c.getInt(8);
        m.createdAt = c.getLong(9);
        return m;
    }

    /** 首条用户消息生成会话标题。 */
    static String titleFrom(String content) {
        if (content == null) return "新对话";
        String s = content.replace('\n', ' ').replace('\r', ' ').trim();
        if (s.isEmpty()) return "新对话";
        if (s.length() > 18) s = s.substring(0, 18) + "…";
        return s;
    }

    private static String cleanPreview(String s) {
        if (s == null) return "";
        s = s.replace("•", " ").replace("・", " ").replace("·", " ")
                .replace("**", "").replace("`", "")
                .replace('\n', ' ').replace('\r', ' ');
        while (s.contains("  ")) s = s.replace("  ", " ");
        s = s.trim();
        if (s.length() > 42) s = s.substring(0, 42) + "…";
        return s;
    }
}
