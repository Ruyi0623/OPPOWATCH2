package com.zcode.fanqie;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 番茄 App 阅读协议的 Java 实现（纯 JDK，可在桌面验证）：
 * device_register -> registerkey -> batch_full -> AES/gunzip。
 */
final class FqProto {
    static final String HOST_REGISTERKEY = "https://api5-normal-sinfonlinec.fqnovel.com";
    static final String HOST_BATCH = "https://api5-normal-sinfonlineb.fqnovel.com";

    private static final String UA =
            "com.dragon.read.oversea.gp/73733 (Linux; U; Android 12; zh_CN; P30; "
                    + "Build/S643.217451.03386707;tt-ok/3.12.13.4-tiktok)";
    private static final String ACCEPT = "application/json; charset=utf-8,application/x-protobuf";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String[] ORDER = {
            "iid", "device_id", "ac", "channel", "aid", "app_name", "version_code",
            "version_name", "device_platform", "os", "ssmix", "device_type", "device_brand",
            "language", "os_api", "os_version", "manifest_version_code", "resolution",
            "dpi", "update_version_code", "_rticket", "host_abi", "cdid", "openudid"
    };

    private FqProto() {}

    static final class Device {
        String deviceId = "";
        String installId = "";
        String cdid = UUID.randomUUID().toString();
        String openudid = hex8();
        String clientudid = UUID.randomUUID().toString();
        String channel = "43536163a";
        String versionCode = "73733";
        String versionName = "7.3.7.33";
        String deviceType = "P30";
        String deviceBrand = "HUAWEI";
        String osApi = "31";
        String osVersion = "12";
        String resolution = "1280*720";
        String dpi = "240";
        String hostAbi = "arm64-v8a";
        String romVersion = "S643.217451.03386707";

        boolean valid() {
            return deviceId != null && deviceId.matches("\\d{6,20}")
                    && installId != null && installId.matches("\\d{6,20}");
        }
    }

    /** 注册被墙时的兜底身份（公开协议实现中使用的匿名设备对）。 */
    static Device fallbackDevice() {
        Device d = new Device();
        d.deviceId = "2187355326004404";
        d.installId = "2187355326270644";
        return d;
    }

    // ---------------------------------------------------------------- 设备注册

    static Device registerDevice() throws IOException {
        Device d = new Device();
        long now = System.currentTimeMillis();
        String qs = "ac=wifi"
                + "&channel=" + enc(d.channel)
                + "&aid=1967"
                + "&app_name=novelapp"
                + "&version_code=" + enc(d.versionCode)
                + "&version_name=" + enc(d.versionName)
                + "&device_platform=android"
                + "&ssmix=a"
                + "&device_type=" + enc(d.deviceType)
                + "&device_brand=" + enc(d.deviceBrand)
                + "&language=zh"
                + "&os_api=" + enc(d.osApi)
                + "&os_version=" + enc(d.osVersion)
                + "&openudid=" + enc(d.openudid)
                + "&manifest_version_code=" + enc(d.versionCode)
                + "&resolution=" + enc(d.resolution)
                + "&dpi=" + enc(d.dpi)
                + "&update_version_code=" + enc(d.versionCode)
                + "&_rticket=" + now
                + "&cdid=" + enc(d.cdid);
        String url = "https://log.snssdk.com/service/2/device_register/?" + qs;

        StringBuilder b = new StringBuilder(1024);
        b.append("{\"magic_tag\":\"ss_app_log\",\"header\":{");
        b.append("\"display_name\":\"番茄小说\",");
        b.append("\"update_version_code\":73733,");
        b.append("\"manifest_version_code\":73733,");
        b.append("\"aid\":1967,");
        b.append("\"channel\":").append(jstr(d.channel)).append(',');
        b.append("\"package\":\"com.dragon.read\",");
        b.append("\"app_version\":").append(jstr(d.versionName)).append(',');
        b.append("\"version_code\":73733,");
        b.append("\"sdk_version\":\"3.7.2.cn\",");
        b.append("\"os\":\"Android\",");
        b.append("\"os_version\":").append(jstr(d.osVersion)).append(',');
        b.append("\"os_api\":31,");
        b.append("\"device_model\":").append(jstr(d.deviceType)).append(',');
        b.append("\"device_brand\":").append(jstr(d.deviceBrand)).append(',');
        b.append("\"device_manufacturer\":").append(jstr(d.deviceBrand)).append(',');
        b.append("\"cpu_abi\":").append(jstr(d.hostAbi)).append(',');
        b.append("\"density_dpi\":240,");
        b.append("\"resolution\":").append(jstr(d.resolution.replace('*', 'x'))).append(',');
        b.append("\"language\":\"zh\",");
        b.append("\"timezone\":8,\"access\":\"wifi\",\"not_request_sender\":0,");
        b.append("\"rom_version\":").append(jstr(d.romVersion)).append(',');
        b.append("\"cdid\":").append(jstr(d.cdid)).append(',');
        b.append("\"openudid\":").append(jstr(d.openudid)).append(',');
        b.append("\"clientudid\":").append(jstr(d.clientudid)).append(',');
        b.append("\"region\":\"CN\",\"tz_name\":\"Asia/Shanghai\",\"tz_offset\":28800,");
        b.append("\"sim_region\":\"cn\",\"req_id\":").append(jstr(UUID.randomUUID().toString())).append(',');
        b.append("\"apk_first_install_time\":").append(now - 86400000L).append(',');
        b.append("\"is_system_app\":0,\"sdk_flavor\":\"china\"},");
        b.append("\"_gen_time\":").append(now).append('}');

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("User-Agent", UA);
        headers.put("Accept-Encoding", "identity");

        byte[] resp = Net.post(url, headers, b.toString().getBytes(StandardCharsets.UTF_8));
        String text = new String(resp, StandardCharsets.UTF_8);
        String did = find(text, "\"device_id_str\"\\s*:\\s*\"(\\d+)\"");
        if (did == null) did = find(text, "\"device_id\"\\s*:\\s*\"?(\\d{6,20})");
        String iid = find(text, "\"install_id_str\"\\s*:\\s*\"(\\d+)\"");
        if (iid == null) iid = find(text, "\"install_id\"\\s*:\\s*\"?(\\d{6,20})");
        if (did == null || iid == null) throw new IOException("设备注册未返回 ID");
        d.deviceId = did;
        d.installId = iid;
        return d;
    }

    // ---------------------------------------------------------------- registerkey

    static String registerKey(Device d) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return registerKeyOnce(d);
            } catch (IOException e) {
                last = e;
                sleep(1200);
            }
        }
        throw last == null ? new IOException("registerkey 失败") : last;
    }

    private static String registerKeyOnce(Device d) throws IOException {
        long now = System.currentTimeMillis();
        String qs = commonQuery(d, now);
        String url = HOST_REGISTERKEY + "/reading/crypt/registerkey?" + qs;
        String content = FqCrypto.buildRegisterContent(d.deviceId, randomIv());
        String body = "{\"content\":\"" + content + "\",\"keyver\":1}";
        Map<String, String> headers = readingHeaders(d, now, url, body, true);
        byte[] resp = Net.post(url, headers, body.getBytes(StandardCharsets.UTF_8));
        String text = new String(resp, StandardCharsets.UTF_8);
        int code = optInt(find(text, "\"code\"\\s*:\\s*(-?\\d+)"), -1);
        String key = find(text, "\"key\"\\s*:\\s*\"([^\"]+)\"");
        if (code != 0 || key == null) {
            throw new IOException("registerkey code=" + code);
        }
        return FqCrypto.decryptServerKey(key);
    }

    // ---------------------------------------------------------------- batch_full

    static byte[] batch(Device d, String v1Key, String bookId, String itemId) throws IOException {
        long now = System.currentTimeMillis();
        String qs = batchQuery(d, bookId, itemId, now);
        String url = HOST_BATCH + "/reading/reader/batch_full/v?" + qs;
        Map<String, String> headers = readingHeaders(d, now, url, null, false);
        byte[] resp = Net.get(url, headers);
        String text = new String(resp, StandardCharsets.UTF_8);

        int code = optInt(find(text, "\"code\"\\s*:\\s*(-?\\d+)"), -1);
        String content = find(text, "\"content\"\\s*:\\s*\"([^\"]+)\"");
        if (content == null) content = find(text, "\"origin_content\"\\s*:\\s*\"([^\"]+)\"");
        int crypt = optInt(find(text, "\"crypt_status\"\\s*:\\s*(\\d+)"), 0);
        if (code != 0 || content == null || content.isEmpty()) {
            String sub = find(text, "\"code_i32\"\\s*:\\s*(-?\\d+)");
            throw new IOException("章节接口 code=" + code
                    + (sub == null ? "" : "/" + sub)
                    + (content == null ? " 无正文" : ""));
        }
        if (crypt == 0 && v1Key != null && !v1Key.isEmpty()) {
            return FqCrypto.decryptContent(content, v1Key);
        }
        return FqCrypto.unb64(content);
    }

    // ---------------------------------------------------------------- 请求参数

    static String commonQuery(Device d, long nowMs) {
        LinkedHashMap<String, String> p = new LinkedHashMap<>();
        p.put("iid", d.installId);
        p.put("device_id", d.deviceId);
        p.put("ac", "wifi");
        p.put("channel", d.channel);
        p.put("aid", "1967");
        p.put("app_name", "novelapp");
        p.put("version_code", d.versionCode);
        p.put("version_name", d.versionName);
        p.put("device_platform", "android");
        p.put("os", "android");
        p.put("ssmix", "a");
        p.put("device_type", d.deviceType);
        p.put("device_brand", d.deviceBrand);
        p.put("language", "zh");
        p.put("os_api", d.osApi);
        p.put("os_version", d.osVersion);
        p.put("manifest_version_code", d.versionCode);
        p.put("resolution", d.resolution);
        p.put("dpi", d.dpi);
        p.put("update_version_code", d.versionCode);
        p.put("_rticket", String.valueOf(nowMs));
        p.put("host_abi", d.hostAbi);
        p.put("cdid", d.cdid);
        p.put("openudid", d.openudid);
        return encode(p, ORDER);
    }

    static String batchQuery(Device d, String bookId, String itemId, long nowMs) {
        LinkedHashMap<String, String> p = new LinkedHashMap<>();
        p.put("iid", d.installId);
        p.put("device_id", d.deviceId);
        p.put("ac", "wifi");
        p.put("channel", d.channel);
        p.put("aid", "1967");
        p.put("app_name", "novelapp");
        p.put("version_code", d.versionCode);
        p.put("version_name", d.versionName);
        p.put("device_platform", "android");
        p.put("os", "android");
        p.put("ssmix", "a");
        p.put("device_type", d.deviceType);
        p.put("device_brand", d.deviceBrand);
        p.put("language", "zh");
        p.put("os_api", d.osApi);
        p.put("os_version", d.osVersion);
        p.put("manifest_version_code", d.versionCode);
        p.put("resolution", d.resolution);
        p.put("dpi", d.dpi);
        p.put("update_version_code", d.versionCode);
        p.put("_rticket", String.valueOf(nowMs));
        p.put("host_abi", d.hostAbi);
        p.put("cdid", d.cdid);
        p.put("openudid", d.openudid);
        p.put("item_ids", itemId);
        p.put("key_register_ts", "0");
        p.put("book_id", bookId);
        p.put("req_type", "1");
        String[] order = new String[ORDER.length + 4];
        System.arraycopy(ORDER, 0, order, 0, ORDER.length);
        order[ORDER.length] = "item_ids";
        order[ORDER.length + 1] = "key_register_ts";
        order[ORDER.length + 2] = "book_id";
        order[ORDER.length + 3] = "req_type";
        return encode(p, order);
    }

    private static String encode(Map<String, String> p, String[] order) {
        StringBuilder sb = new StringBuilder(512);
        for (String k : order) {
            String v = p.get(k);
            if (v == null) continue;
            if (sb.length() > 0) sb.append('&');
            sb.append(enc(k)).append('=').append(enc(v)
                    .replace("%2C", ",")
                    .replace("%2A", "*")
                    .replace("%2B", "+"));
        }
        return sb.toString();
    }

    private static Map<String, String> readingHeaders(Device d, long ts, String url,
                                                      String body, boolean json) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("User-Agent", UA);
        h.put("Accept", ACCEPT);
        h.put("Accept-Encoding", "identity");
        h.put("X-Ss-Req-Ticket", String.valueOf(ts));
        h.put("x-reading-request", ts + "-" + hex4());
        h.put("Cookie", "store-region=cn-zj; store-region-src=did; install_id=" + d.installId);
        if (json) h.put("Content-Type", "application/json");
        Map<String, String> sign = FqSign.headers(url, body == null ? "" : body, ts,
                d.deviceId, d.versionName);
        h.putAll(sign);
        return h;
    }

    // ---------------------------------------------------------------- 工具

    private static String randomIv() {
        String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) sb.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        return sb.toString();
    }

    static String enc(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static int optInt(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    private static String jstr(String s) {
        if (s == null) return "\"\"";
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static String hex8() {
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 8; i++) sb.append(String.format("%02x", RANDOM.nextInt(256)));
        return sb.toString();
    }

    private static String hex4() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 4; i++) sb.append(String.format("%02x", RANDOM.nextInt(256)));
        return sb.toString();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
