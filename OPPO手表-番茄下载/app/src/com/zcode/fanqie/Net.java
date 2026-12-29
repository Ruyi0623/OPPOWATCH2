package com.zcode.fanqie;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** 桌面与 Android 通用的极简 HTTP（HttpURLConnection），带全局限速。 */
final class Net {
    /** 全局最小请求间隔；批量下载时由 DownloadService 改为 0，改按设备身份限速。 */
    private static volatile long minIntervalMs = 300L;
    private static final Object LOCK = new Object();
    private static long lastAt;

    private Net() {}

    static void setMinIntervalMs(long ms) {
        minIntervalMs = Math.max(0L, ms);
    }

    static byte[] get(String url, Map<String, String> headers) throws IOException {
        return request("GET", url, headers, null);
    }

    static byte[] post(String url, Map<String, String> headers, byte[] body) throws IOException {
        return request("POST", url, headers, body);
    }

    private static byte[] request(String method, String url, Map<String, String> headers,
                                  byte[] body) throws IOException {
        synchronized (LOCK) {
            long wait = lastAt + minIntervalMs - System.currentTimeMillis();
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("已取消", e);
                }
            }
            lastAt = System.currentTimeMillis();
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(25000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod(method);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (body != null) {
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(body.length);
                OutputStream os = conn.getOutputStream();
                os.write(body);
                os.close();
            }

            int code = conn.getResponseCode();
            InputStream in = (code >= 200 && code < 300)
                    ? conn.getInputStream() : conn.getErrorStream();
            if (in == null) throw new IOException("HTTP " + code);
            String enc = conn.getContentEncoding();
            if (enc != null && enc.toLowerCase().contains("gzip")) {
                in = new GZIPInputStream(in);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            byte[] data = out.toByteArray();
            if (code < 200 || code >= 300) {
                String text = new String(data, "UTF-8");
                throw new IOException("HTTP " + code + " "
                        + text.substring(0, Math.min(120, text.length())));
            }
            return data;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
