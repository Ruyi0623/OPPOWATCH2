package com.zcode.fanqie;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 本地书库（参考 FanqieNovelDownloader 的 library_store）：
 * 书籍、章节正文、下载任务全部落 SQLite，支持断点续传与补全缺失。
 */
final class Library extends SQLiteOpenHelper {
    static final int PENDING = 0;
    static final int READY = 1;
    static final int FAILED = 2;
    static final int SKIPPED = 3;

    static final String TASK_WAITING = "waiting";
    static final String TASK_RUNNING = "running";
    static final String TASK_PAUSED = "paused";
    static final String TASK_FINISHED = "finished";
    static final String TASK_ERROR = "error";

    private static Library instance;

    static synchronized Library get(Context c) {
        if (instance == null) instance = new Library(c.getApplicationContext());
        return instance;
    }

    private Library(Context c) {
        super(c, "library.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE books(" +
                "id TEXT PRIMARY KEY, name TEXT NOT NULL, author TEXT NOT NULL DEFAULT ''," +
                "abstract TEXT NOT NULL DEFAULT '', cover TEXT NOT NULL DEFAULT ''," +
                "words INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT ''," +
                "chapter_count INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE chapters(" +
                "id TEXT PRIMARY KEY, book_id TEXT NOT NULL, ord INTEGER NOT NULL," +
                "title TEXT NOT NULL, content TEXT, state INTEGER NOT NULL DEFAULT 0," +
                "error TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_chapters_book ON chapters(book_id, ord)");
        db.execSQL("CREATE TABLE tasks(" +
                "id TEXT PRIMARY KEY, book_id TEXT NOT NULL, title TEXT NOT NULL," +
                "total INTEGER NOT NULL DEFAULT 0, done INTEGER NOT NULL DEFAULT 0," +
                "ok INTEGER NOT NULL DEFAULT 0, failed INTEGER NOT NULL DEFAULT 0," +
                "skipped INTEGER NOT NULL DEFAULT 0, state TEXT NOT NULL," +
                "path TEXT NOT NULL DEFAULT '', fmt TEXT NOT NULL DEFAULT 'txt'," +
                "chapter_ids TEXT NOT NULL DEFAULT ''," +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 暂无历史版本
    }

    // ---------------------------------------------------------------- 书 + 章节

    static final class ChapterRow {
        String id = "";
        String title = "";
        String content;
        String error = "";
        int ord;
        int state;
    }

    static final class BookRow {
        String id = "";
        String name = "";
        String author = "";
        String abstractText = "";
        String cover = "";
        String status = "";
        long words;
        int chapterCount;
        int ready;
        int failed;
        int skipped;

        int pending() {
            return Math.max(0, chapterCount - ready - failed - skipped);
        }

        int doneCount() {
            return ready;
        }
    }

    static final class TaskRow {
        String id = "";
        String bookId = "";
        String title = "";
        String state = TASK_WAITING;
        String path = "";
        String fmt = "txt";
        String chapterIds = "";
        int total;
        int done;
        int ok;
        int failed;
        int skipped;
        long createdAt;
        long updatedAt;

        boolean active() {
            return TASK_RUNNING.equals(state) || TASK_PAUSED.equals(state)
                    || TASK_WAITING.equals(state);
        }
    }

    void upsertBook(Models.Book b) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("name", b.name);
            v.put("author", b.author);
            v.put("abstract", b.abstractText);
            v.put("cover", b.coverUrl);
            v.put("words", b.wordCount);
            v.put("status", b.status);
            v.put("chapter_count", b.allChapters().size());
            v.put("updated_at", System.currentTimeMillis());
            int updated = db.update("books", v, "id=?", new String[]{b.id});
            if (updated == 0) {
                v.put("id", b.id);
                db.insert("books", null, v);
            }
            int ord = 0;
            for (Models.Chapter c : b.allChapters()) {
                ContentValues cv = new ContentValues();
                cv.put("book_id", b.id);
                cv.put("ord", ord++);
                cv.put("title", c.title);
                cv.put("updated_at", System.currentTimeMillis());
                int n = db.update("chapters", cv, "id=?", new String[]{c.id});
                if (n == 0) {
                    cv.put("id", c.id);
                    cv.put("state", PENDING);
                    db.insert("chapters", null, cv);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    BookRow book(String bookId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT b.id,b.name,b.author,b.abstract,b.cover,b.words,b.status," +
                "b.chapter_count," +
                "(SELECT COUNT(*) FROM chapters WHERE book_id=b.id AND state=1)," +
                "(SELECT COUNT(*) FROM chapters WHERE book_id=b.id AND state=2)," +
                "(SELECT COUNT(*) FROM chapters WHERE book_id=b.id AND state=3) " +
                "FROM books b WHERE b.id=?", new String[]{bookId});
        try {
            if (!c.moveToFirst()) return null;
            BookRow r = new BookRow();
            r.id = c.getString(0);
            r.name = c.getString(1);
            r.author = c.getString(2);
            r.abstractText = c.getString(3);
            r.cover = c.getString(4);
            r.words = c.getLong(5);
            r.status = c.getString(6);
            r.chapterCount = c.getInt(7);
            r.ready = c.getInt(8);
            r.failed = c.getInt(9);
            r.skipped = c.getInt(10);
            return r;
        } finally {
            c.close();
        }
    }

    List<BookRow> books() {
        List<BookRow> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id FROM books ORDER BY updated_at DESC", null);
        try {
            while (c.moveToNext()) {
                BookRow b = book(c.getString(0));
                if (b != null) out.add(b);
            }
        } finally {
            c.close();
        }
        return out;
    }

    List<ChapterRow> chapters(String bookId) {
        List<ChapterRow> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id,ord,title,content,state,error FROM chapters " +
                "WHERE book_id=? ORDER BY ord", new String[]{bookId});
        try {
            while (c.moveToNext()) {
                ChapterRow r = new ChapterRow();
                r.id = c.getString(0);
                r.ord = c.getInt(1);
                r.title = c.getString(2);
                r.content = c.isNull(3) ? null : c.getString(3);
                r.state = c.getInt(4);
                r.error = c.getString(5);
                out.add(r);
            }
        } finally {
            c.close();
        }
        return out;
    }

    ChapterRow chapter(String id) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id,ord,title,content,state,error FROM chapters WHERE id=?",
                new String[]{id});
        try {
            if (!c.moveToFirst()) return null;
            ChapterRow r = new ChapterRow();
            r.id = c.getString(0);
            r.ord = c.getInt(1);
            r.title = c.getString(2);
            r.content = c.isNull(3) ? null : c.getString(3);
            r.state = c.getInt(4);
            r.error = c.getString(5);
            return r;
        } finally {
            c.close();
        }
    }

    void saveChapter(String id, String content) {
        ContentValues v = new ContentValues();
        v.put("content", content);
        v.put("state", READY);
        v.put("error", "");
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("chapters", v, "id=?", new String[]{id});
    }

    void markChapter(String id, int state, String error) {
        ContentValues v = new ContentValues();
        v.put("state", state);
        v.put("error", error == null ? "" : error);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("chapters", v, "id=?", new String[]{id});
    }

    /** 需要下载的章节：待下或失败。 */
    List<ChapterRow> missing(String bookId) {
        List<ChapterRow> out = new ArrayList<>();
        for (ChapterRow r : chapters(bookId)) {
            if (r.state == PENDING || r.state == FAILED
                    || (r.state == SKIPPED && !r.error.contains("101002"))) {
                out.add(r);
            }
        }
        return out;
    }

    void touchBook(String bookId) {
        ContentValues v = new ContentValues();
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("books", v, "id=?", new String[]{bookId});
    }

    // ---------------------------------------------------------------- 任务

    TaskRow createTask(String bookId, String title, java.util.List<String> chapterIds, String fmt) {
        TaskRow t = new TaskRow();
        t.id = UUID.randomUUID().toString();
        t.bookId = bookId;
        t.title = title;
        t.total = chapterIds.size();
        t.fmt = fmt;
        StringBuilder ids = new StringBuilder();
        for (String id : chapterIds) {
            if (ids.length() > 0) ids.append(',');
            ids.append(id);
        }
        t.chapterIds = ids.toString();
        t.state = TASK_WAITING;
        long now = System.currentTimeMillis();
        t.createdAt = now;
        t.updatedAt = now;
        ContentValues v = new ContentValues();
        v.put("id", t.id);
        v.put("book_id", bookId);
        v.put("title", title);
        v.put("total", t.total);
        v.put("state", t.state);
        v.put("fmt", fmt);
        v.put("chapter_ids", t.chapterIds);
        v.put("created_at", now);
        v.put("updated_at", now);
        getWritableDatabase().insert("tasks", null, v);
        return t;
    }

    TaskRow task(String id) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id,book_id,title,total,done,ok,failed,skipped,state,path," +
                "fmt,chapter_ids,created_at,updated_at FROM tasks WHERE id=?", new String[]{id});
        try {
            if (!c.moveToFirst()) return null;
            return readTask(c);
        } finally {
            c.close();
        }
    }

    List<TaskRow> tasks() {
        List<TaskRow> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id,book_id,title,total,done,ok,failed,skipped,state,path," +
                "fmt,chapter_ids,created_at,updated_at FROM tasks ORDER BY created_at DESC", null);
        try {
            while (c.moveToNext()) out.add(readTask(c));
        } finally {
            c.close();
        }
        return out;
    }

    private static TaskRow readTask(Cursor c) {
        TaskRow t = new TaskRow();
        t.id = c.getString(0);
        t.bookId = c.getString(1);
        t.title = c.getString(2);
        t.total = c.getInt(3);
        t.done = c.getInt(4);
        t.ok = c.getInt(5);
        t.failed = c.getInt(6);
        t.skipped = c.getInt(7);
        t.state = c.getString(8);
        t.path = c.getString(9);
        t.fmt = c.getString(10);
        t.chapterIds = c.getString(11);
        t.createdAt = c.getLong(12);
        t.updatedAt = c.getLong(13);
        return t;
    }

    void updateTask(TaskRow t) {
        ContentValues v = new ContentValues();
        v.put("total", t.total);
        v.put("done", t.done);
        v.put("ok", t.ok);
        v.put("failed", t.failed);
        v.put("skipped", t.skipped);
        v.put("state", t.state);
        v.put("path", t.path);
        v.put("fmt", t.fmt);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("tasks", v, "id=?", new String[]{t.id});
    }

    void deleteTask(String id) {
        getWritableDatabase().delete("tasks", "id=?", new String[]{id});
    }

    void deleteBook(String bookId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("chapters", "book_id=?", new String[]{bookId});
        db.delete("tasks", "book_id=?", new String[]{bookId});
        db.delete("books", "id=?", new String[]{bookId});
    }

    /** 上次未完成、可恢复的任务。 */
    TaskRow recoverableTask() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id,book_id,title,total,done,ok,failed,skipped,state,path," +
                "fmt,chapter_ids,created_at,updated_at FROM tasks WHERE state IN ('running','paused','waiting') " +
                "ORDER BY created_at DESC LIMIT 1", null);
        try {
            return c.moveToFirst() ? readTask(c) : null;
        } finally {
            c.close();
        }
    }
}
