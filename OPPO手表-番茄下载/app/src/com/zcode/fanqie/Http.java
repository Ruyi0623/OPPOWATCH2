package com.zcode.fanqie;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * 极简 HTTP 客户端：HttpURLConnection + gzip + 重试 + 全局限速。
 * 番茄的风控对请求频率敏感，所有请求（搜索、目录、正文）共用同一个限速器。
 */
final class Http {
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 10; SMART-TV) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final long MIN_INTERVAL_MS = 320L;
    private static final Object RATE_LOCK = new Object();
    private static long lastRequestAt;

    private static String cookie;
    private static final Random RANDOM = new Random();

    private Http() {}

    static void init(Context context) {
        SharedPreferences sp = context.getSharedPreferences("fanqie", Context.MODE_PRIVATE);
        cookie = sp.getString("novel_web_id", null);
        if (cookie == null || cookie.length() < 10) {
            StringBuilder sb = new StringBuilder("novel_web_id=");
            sb.append(8 + RANDOM.nextInt(2));
            for (int i = 0; i < 18; i++) sb.append((char) ('0' + RANDOM.nextInt(10)));
            cookie = sb.toString();
            sp.edit().putString("novel_web_id", cookie).apply();
        }
    }

    static String get(String url) throws IOException {
        return new String(getBytes(url), "UTF-8");
    }

    static byte[] getBytes(String url) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return request(url, attempt);
            } catch (IOException e) {
                last = e;
                if (attempt < 2) {
                    try {
                        Thread.sleep(700L * (attempt + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("已取消", ie);
                    }
                }
            }
        }
        throw last == null ? new IOException("请求失败") : last;
    }

    private static byte[] request(String url, int attempt) throws IOException {
        synchronized (RATE_LOCK) {
            long wait = lastRequestAt + MIN_INTERVAL_MS - System.currentTimeMillis();
            if (wait > 0) {
                try {
                    Thread.sleep(wait + RANDOM.nextInt(80));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("已取消", e);
                }
            }
            lastRequestAt = System.currentTimeMillis();
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "text/html,application/json,*/*");
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            conn.setRequestProperty("Referer", "https://fanqienovel.com/");
            conn.setRequestProperty("Connection", "keep-alive");
            if (url.contains("fanqienovel.com") && cookie != null) {
                conn.setRequestProperty("Cookie", cookie);
            }

            int code = conn.getResponseCode();
            InputStream in;
            if (code >= 200 && code < 300) {
                in = conn.getInputStream();
            } else {
                in = conn.getErrorStream();
            }
            if (in == null) throw new IOException("HTTP " + code);

            String encoding = conn.getContentEncoding();
            if (encoding != null && encoding.toLowerCase().contains("gzip")) {
                in = new GZIPInputStream(in);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            byte[] data = out.toByteArray();

            if (code < 200 || code >= 300) {
                String body = new String(data, "UTF-8");
                throw new IOException("HTTP " + code + (body.isEmpty() ? "" : " " + body.substring(0, Math.min(80, body.length()))));
            }
            if (data.length == 0) {
                // 番茄风控的典型表现：200 + 空响应
                throw new EmptyResponseException("空响应（可能触发风控）");
            }
            return data;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static final class EmptyResponseException extends IOException {
        EmptyResponseException(String message) {
            super(message);
        }
    }
}
