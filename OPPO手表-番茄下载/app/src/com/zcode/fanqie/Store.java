package com.zcode.fanqie;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 本地持久化：设备身份、内容密钥、下载历史、输出目录。 */
final class Store {
    private static final String PREF = "fanqie";
    private static final long V1_TTL_MS = 7L * 24 * 3600 * 1000;

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- 目录

    static File outputDir(Context c) {
        File dir = null;
        try {
            if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())
                    && c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                dir = new File(Environment.getExternalStorageDirectory(), "Fanqie");
            }
        } catch (Exception ignored) {
        }
        if (dir == null) dir = new File(c.getExternalFilesDir(null), "Fanqie");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static File cacheDir(Context c, String bookId) {
        File dir = new File(c.getFilesDir(), "chapters/" + bookId);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static String safeName(String name) {
        if (name == null || name.trim().isEmpty()) return "未命名";
        String s = name.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
        if (s.length() > 80) s = s.substring(0, 80);
        return s;
    }

    // ---------------------------------------------------------------- 设备身份

    static FqProto.Device loadDevice(Context c) {
        SharedPreferences p = prefs(c);
        String did = p.getString("dev_id", "");
        String iid = p.getString("dev_iid", "");
        if (did == null || did.isEmpty() || iid == null || iid.isEmpty()) return null;
        FqProto.Device d = new FqProto.Device();
        d.deviceId = did;
        d.installId = iid;
        d.cdid = p.getString("dev_cdid", d.cdid);
        d.openudid = p.getString("dev_openudid", d.openudid);
        d.clientudid = p.getString("dev_clientudid", d.clientudid);
        return d;
    }

    static void saveDevice(Context c, FqProto.Device d) {
        prefs(c).edit()
                .putString("dev_id", d.deviceId)
                .putString("dev_iid", d.installId)
                .putString("dev_cdid", d.cdid)
                .putString("dev_openudid", d.openudid)
                .putString("dev_clientudid", d.clientudid)
                .apply();
    }

    /** 有缓存就用缓存，否则注册；注册失败退回内置匿名设备。 */
    static FqProto.Device ensureDevice(Context c) {
        FqProto.Device d = loadDevice(c);
        if (d != null && d.valid()) return d;
        try {
            d = FqProto.registerDevice();
            saveDevice(c, d);
            return d;
        } catch (Exception e) {
            d = FqProto.fallbackDevice();
            saveDevice(c, d);
            return d;
        }
    }

    // ---------------------------------------------------------------- 内容密钥

    static String cachedV1(Context c, String deviceId) {
        SharedPreferences p = prefs(c);
        String key = p.getString("v1_key", null);
        String did = p.getString("v1_device", null);
        long ts = p.getLong("v1_ts", 0);
        if (key == null || !deviceId.equals(did)) return null;
        if (System.currentTimeMillis() - ts > V1_TTL_MS) return null;
        return key;
    }

    static void saveV1(Context c, String key, String deviceId) {
        prefs(c).edit()
                .putString("v1_key", key)
                .putString("v1_device", deviceId)
                .putLong("v1_ts", System.currentTimeMillis())
                .apply();
    }

    static void clearV1(Context c) {
        prefs(c).edit().remove("v1_key").remove("v1_device").remove("v1_ts").apply();
    }

    // ---------------------------------------------------------------- 历史

    static final class HistoryItem {
        String id;
        String name;
        String author;
        String path;
        long time;
        int total;
        int done;
    }

    static List<HistoryItem> history(Context c) {
        List<HistoryItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("history", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                HistoryItem h = new HistoryItem();
                h.id = o.optString("id");
                h.name = o.optString("name");
                h.author = o.optString("author");
                h.path = o.optString("path");
                h.time = o.optLong("time");
                h.total = o.optInt("total");
                h.done = o.optInt("done");
                if (!h.id.isEmpty() && !h.name.isEmpty()) out.add(h);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void addHistory(Context c, String id, String name, String author,
                           String path, int total, int done) {
        List<HistoryItem> items = history(c);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id.equals(id)) items.remove(i);
        }
        HistoryItem h = new HistoryItem();
        h.id = id;
        h.name = name;
        h.author = author;
        h.path = path;
        h.time = System.currentTimeMillis();
        h.total = total;
        h.done = done;
        items.add(0, h);
        while (items.size() > 30) items.remove(items.size() - 1);
        JSONArray arr = new JSONArray();
        try {
            for (HistoryItem it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("author", it.author);
                o.put("path", it.path);
                o.put("time", it.time);
                o.put("total", it.total);
                o.put("done", it.done);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("history", arr.toString()).apply();
    }

    static void removeHistory(Context c, String id) {
        List<HistoryItem> items = history(c);
        JSONArray arr = new JSONArray();
        try {
            for (HistoryItem it : items) {
                if (it.id.equals(id)) continue;
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("author", it.author);
                o.put("path", it.path);
                o.put("time", it.time);
                o.put("total", it.total);
                o.put("done", it.done);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("history", arr.toString()).apply();
    }
}
