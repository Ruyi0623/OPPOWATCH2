package com.zcode.fanqie;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** 下载任务状态中枢 + 任务创建/控制入口。 */
final class DownloadController {
    interface Listener {
        void onState(Snapshot state);
    }

    static final class Snapshot {
        boolean running;
        boolean paused;
        boolean finished;
        String taskId = "";
        String bookId = "";
        String bookName = "";
        String state = "";
        String current = "";
        String path = "";
        String error = "";
        String fmt = "txt";
        int total;
        int done;
        int ok;
        int failed;
        int skipped;
        int threads;
        long startedAt;
        final List<String> logs = new ArrayList<>();

        Snapshot copy() {
            Snapshot s = new Snapshot();
            s.running = running;
            s.paused = paused;
            s.finished = finished;
            s.taskId = taskId;
            s.bookId = bookId;
            s.bookName = bookName;
            s.state = state;
            s.current = current;
            s.path = path;
            s.error = error;
            s.fmt = fmt;
            s.total = total;
            s.done = done;
            s.ok = ok;
            s.failed = failed;
            s.skipped = skipped;
            s.threads = threads;
            s.startedAt = startedAt;
            s.logs.addAll(logs);
            return s;
        }
    }

    private static final Object LOCK = new Object();
    private static final Snapshot STATE = new Snapshot();
    private static final ArrayDeque<String> LOGS = new ArrayDeque<>();
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile DownloadService service;

    private DownloadController() {}

    static Snapshot snapshot() {
        synchronized (LOCK) {
            STATE.logs.clear();
            STATE.logs.addAll(LOGS);
            return STATE.copy();
        }
    }

    static void addListener(Listener l) {
        LISTENERS.addIfAbsent(l);
    }

    static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    static void bindService(DownloadService s) {
        service = s;
    }

    static void unbindService(DownloadService s) {
        if (service == s) service = null;
    }

    // ---------------------------------------------------------------- 任务入口

    /** 建任务（书籍与目录先入库），返回 taskId。 */
    static String createTask(Context c, Models.Book book, List<Models.Chapter> chapters,
                             String fmt) {
        Library lib = Library.get(c);
        lib.upsertBook(book);
        List<String> ids = new ArrayList<>();
        if (chapters != null) {
            for (Models.Chapter ch : chapters) ids.add(ch.id);
        } else {
            for (Models.Chapter ch : book.allChapters()) ids.add(ch.id);
        }
        Library.TaskRow t = lib.createTask(book.id, book.name, ids,
                fmt == null ? "txt" : fmt);
        return t.id;
    }

    static void start(Context c, String taskId) {
        Intent i = new Intent(c, DownloadService.class);
        i.putExtra("task_id", taskId);
        if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
        markQueued(taskId);
    }

    static void pause(Context c) {
        DownloadService s = service;
        if (s != null) s.requestPause();
    }

    static void resume(Context c) {
        DownloadService s = service;
        if (s != null) s.requestResume();
        else {
            Library.TaskRow t = Library.get(c).recoverableTask();
            if (t != null) start(c, t.id);
        }
    }

    static void cancel(Context c) {
        DownloadService s = service;
        if (s != null) s.requestCancel();
    }

    private static void markQueued(String taskId) {
        synchronized (LOCK) {
            if (STATE.taskId.equals(taskId) && STATE.running) return;
            STATE.taskId = taskId;
            STATE.running = true;
            STATE.paused = false;
            STATE.finished = false;
            STATE.state = "排队中";
            STATE.error = "";
        }
        publish();
    }

    // ---------------------------------------------------------------- 供 Service 调用

    static void taskStarted(Library.TaskRow t, int ok, int done, int failed, int skipped,
                            int threads) {
        synchronized (LOCK) {
            STATE.taskId = t.id;
            STATE.bookId = t.bookId;
            STATE.bookName = t.title;
            STATE.fmt = t.fmt;
            STATE.total = t.total;
            STATE.ok = ok;
            STATE.done = done;
            STATE.failed = failed;
            STATE.skipped = skipped;
            STATE.running = true;
            STATE.paused = false;
            STATE.finished = false;
            STATE.state = "下载中 · " + threads + " 线程";
            STATE.threads = threads;
            STATE.current = "";
            STATE.path = "";
            STATE.error = "";
            STATE.startedAt = System.currentTimeMillis();
            LOGS.clear();
        }
        publish();
    }

    static void progress(int done, int ok, int failed, int skipped, String current) {
        synchronized (LOCK) {
            STATE.done = done;
            STATE.ok = ok;
            STATE.failed = failed;
            STATE.skipped = skipped;
            STATE.current = current;
        }
        publish();
    }

    static void paused() {
        synchronized (LOCK) {
            STATE.paused = true;
            STATE.running = false;
            STATE.state = "已暂停";
        }
        publish();
    }

    static void resumed() {
        synchronized (LOCK) {
            STATE.paused = false;
            STATE.running = true;
            STATE.state = "下载中";
        }
        publish();
    }

    static void log(String line) {
        synchronized (LOCK) {
            LOGS.addLast(line);
            while (LOGS.size() > 80) LOGS.removeFirst();
        }
        publish();
    }

    static void finish(String path, int ok, int failed, int skipped, boolean cancelled) {
        synchronized (LOCK) {
            STATE.running = false;
            STATE.paused = cancelled;
            STATE.finished = !cancelled;
            STATE.state = cancelled ? "已停止" : "已完成";
            STATE.path = path == null ? "" : path;
            STATE.ok = ok;
            STATE.failed = failed;
            STATE.skipped = skipped;
            STATE.done = STATE.total;
        }
        publish();
    }

    static void fail(String message) {
        synchronized (LOCK) {
            STATE.running = false;
            STATE.paused = false;
            STATE.finished = false;
            STATE.state = "失败";
            STATE.error = message == null ? "未知错误" : message;
        }
        publish();
    }

    private static void publish() {
        final Snapshot snapshot = snapshot();
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                for (Listener l : LISTENERS) l.onState(snapshot);
            }
        });
    }
}
