package com.zcode.deepchat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 联网搜索：默认抓 cn.bing.com 的结果页（免费、无 key、国内可直连），
 * 设置里填了 API key 时改走 Tavily / 博查 的 JSON 接口，失败自动回退 Bing。
 *
 * 这个类刻意不 import 任何 android.*，因此可以在桌面 JDK 上用
 * tools/com/zcode/deepchat/SearchParseTest.java 直接验证解析与剪枝逻辑。
 */
final class WebSearch {

    static final int MAX_HITS = 5;
    static final int MAX_SNIPPET = 120;
    static final int MAX_BYTES = 1200;
    static final int MAX_PER_DOMAIN = 2;

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 8.1.0; OW20W2) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/110.0 Mobile Safari/537.36";
    private static final int TIMEOUT_MS = 10000;

    static final class Hit {
        String title = "";
        String url = "";
        String snippet = "";
    }

    static final class Result {
        final List<Hit> hits = new ArrayList<Hit>();
        boolean fromApi;
        String error;
    }

    private WebSearch() {
    }

    // ------------------------------------------------------------ 对外入口

    static Result search(String query, String apiKey, String provider) {
        Result r = new Result();
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            r.error = "empty query";
            return r;
        }
        // 问「最近/最新」类问题时，把年月带进查询，避免搜到几个月前的老页面
        String qq = wantsFresh(q) ? q + " " + yearMonth() : q;
        String key = apiKey == null ? "" : apiKey.trim();
        boolean useApi = !key.isEmpty()
                && ("tavily".equals(provider) || "bocha".equals(provider));
        if (useApi) {
            try {
                String json = apiJson(provider, qq, key);
                r.hits.addAll(parseJson(json));
                r.fromApi = true;
                if (!r.hits.isEmpty()) return r;
                r.fromApi = false;
            } catch (Throwable t) {
                r.error = "api " + t.getClass().getSimpleName();
            }
        }
        try {
            String html = get("https://cn.bing.com/search?q="
                    + URLEncoder.encode(qq, "UTF-8") + "&setlang=zh-CN");
            r.hits.addAll(parseBing(html));
        } catch (Throwable t) {
            if (r.error == null) r.error = "net " + t.getClass().getSimpleName();
        }
        return r;
    }

    // ------------------------------------------------------------ Bing HTML

    static List<Hit> parseBing(String html) {
        List<Hit> out = new ArrayList<Hit>();
        if (html == null) return out;
        int pos = 0;
        while (out.size() < MAX_HITS * 2) {
            int i = html.indexOf("b_algo", pos);
            if (i < 0) break;
            int next = html.indexOf("b_algo", i + 6);
            int end = next < 0 ? Math.min(html.length(), i + 6000) : next;
            String chunk = html.substring(i, Math.min(html.length(), end));
            pos = i + 6;
            if (chunk.contains("b_ad\"")) continue;
            Hit h = new Hit();
            h.title = shorten(plain(inner(chunk, "<h2", "</h2>")), 80);
            if (h.title.isEmpty()) continue;
            h.url = href(chunk);
            if (h.url.isEmpty()) continue;
            h.snippet = plain(caption(chunk));
            out.add(h);
        }
        return out;
    }

    private static String caption(String chunk) {
        int c = chunk.indexOf("b_caption");
        if (c >= 0) {
            String s = inner(chunk.substring(c), "<p", "</p>");
            if (!s.isEmpty()) return s;
        }
        return inner(chunk, "<p", "</p>");
    }

    private static String href(String chunk) {
        int i = chunk.indexOf("href=\"http");
        if (i < 0) return "";
        int from = i + 6;
        int to = chunk.indexOf('"', from);
        return to < 0 ? "" : chunk.substring(from, to);
    }

    // ------------------------------------------------------------ JSON（Tavily / 博查）

    static List<Hit> parseJson(String json) {
        List<Hit> out = new ArrayList<Hit>();
        if (json == null) return out;
        int pos = 0;
        while (out.size() < MAX_HITS * 2) {
            int u = indexOfKey(json, "url", pos);
            if (u < 0) break;
            String url = valueAt(json, u);
            int t = Math.max(json.lastIndexOf("\"title\"", u), json.lastIndexOf("\"name\"", u));
            String title = t < 0 ? "" : valueAt(json, indexOfKeyStart(json, t));
            String snip = "";
            int s = nextKey(json, u, "content", "summary", "snippet");
            if (s >= 0) snip = valueAt(json, s);
            pos = u + 5;
            if (url.isEmpty() || title.isEmpty()) continue;
            Hit h = new Hit();
            h.title = shorten(plain(title), 80);
            h.url = url;
            h.snippet = plain(snip);
            out.add(h);
        }
        return out;
    }

    /** 找 {@code "key":"} 并返回值的起始下标（引号之后）。 */
    private static int indexOfKey(String s, String key, int from) {
        int i = s.indexOf("\"" + key + "\"", from);
        return i < 0 ? -1 : valueStart(s, i);
    }

    private static int indexOfKeyStart(String s, int quotePos) {
        return valueStart(s, quotePos);
    }

    private static int valueStart(String s, int quotePos) {
        int c = s.indexOf(':', quotePos);
        if (c < 0) return -1;
        int q = s.indexOf('"', c);
        return q < 0 ? -1 : q + 1;
    }

    private static int nextKey(String s, int from, String... keys) {
        int best = -1;
        for (String k : keys) {
            int i = s.indexOf("\"" + k + "\"", from);
            if (i >= 0 && (best < 0 || i < best)) best = i;
        }
        if (best < 0) return -1;
        return valueStart(s, best);
    }

    private static String valueAt(String s, int valueStart) {
        if (valueStart <= 0 || valueStart >= s.length()) return "";
        StringBuilder out = new StringBuilder();
        for (int i = valueStart; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n':
                    case 'r':
                    case 't':
                        out.append(' ');
                        break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        break;
                    default:
                        out.append(n);
                }
            } else if (ch == '"') {
                break;
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }

    // ------------------------------------------------------------ 上下文拼装

    static String buildContext(List<Hit> hits) {
        if (hits == null || hits.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        Map<String, Integer> perDomain = new HashMap<String, Integer>();
        int used = 0;
        int n = 0;
        for (Hit h : hits) {
            if (n >= MAX_HITS) break;
            String title = shorten(h.title == null ? "" : h.title.trim(), 80);
            String snip = h.snippet == null ? "" : h.snippet.trim().replace('\n', ' ');
            if (title.isEmpty() && snip.isEmpty()) continue;
            String dom = domainOf(h.url);
            Integer c = perDomain.get(dom);
            if (c != null && c >= MAX_PER_DOMAIN) continue;
            int room = Math.max(24, (MAX_BYTES - used) / 3);
            snip = shorten(snip, Math.min(MAX_SNIPPET, room));
            String block = (n + 1) + ". " + title + "\n   " + snip + "\n   来源: " + dom + "\n";
            int bytes = utf8(block);
            if (used + bytes > MAX_BYTES && n > 0) break;
            sb.append(block);
            used += bytes;
            perDomain.put(dom, c == null ? 1 : c + 1);
            n++;
        }
        return n == 0 ? "" : sb.toString();
    }

    static String domainOf(String url) {
        if (url == null) return "";
        int i = url.indexOf("://");
        String s = i < 0 ? url : url.substring(i + 3);
        int e = s.length();
        for (int k = 0; k < s.length(); k++) {
            char ch = s.charAt(k);
            if (ch == '/' || ch == '?' || ch == '#') {
                e = k;
                break;
            }
        }
        s = s.substring(0, e);
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(0, colon);
        if (s.startsWith("www.")) s = s.substring(4);
        return s;
    }

    // ------------------------------------------------------------ 文本清洗

    /** 去脚本/样式、去标签、解 HTML 实体、压空白。 */
    static String plain(String html) {
        if (html == null || html.isEmpty()) return "";
        String s = html;
        s = stripBlock(s, "<script", "</script>");
        s = stripBlock(s, "<style", "</style>");
        s = s.replaceAll("<[^>]*>", " ");
        s = decode(s);
        s = s.replace('\u00a0', ' ');
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }

    private static String stripBlock(String s, String open, String close) {
        int i = 0;
        while (true) {
            int a = s.indexOf(open, i);
            if (a < 0) return s;
            int b = s.indexOf(close, a);
            if (b < 0) return s.substring(0, a);
            s = s.substring(0, a) + " " + s.substring(b + close.length());
            i = a;
        }
    }

    private static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder out = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c != '&') {
                out.append(c);
                i++;
                continue;
            }
            int semi = s.indexOf(';', i);
            if (semi < 0 || semi - i > 10) {
                out.append(c);
                i++;
                continue;
            }
            String name = s.substring(i + 1, semi);
            String rep = entity(name);
            if (rep == null) {
                out.append(c);
                i++;
            } else {
                out.append(rep);
                i = semi + 1;
            }
        }
        return out.toString();
    }

    private static String entity(String name) {
        if (name.equals("amp")) return "&";
        if (name.equals("lt")) return "<";
        if (name.equals("gt")) return ">";
        if (name.equals("quot")) return "\"";
        if (name.equals("apos") || name.equals("#39") || name.equals("#x27")) return "'";
        if (name.equals("nbsp")) return " ";
        if (name.startsWith("#x") || name.startsWith("#X")) {
            try {
                return String.valueOf((char) Integer.parseInt(name.substring(2), 16));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (name.startsWith("#")) {
            try {
                return String.valueOf((char) Integer.parseInt(name.substring(1)));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** 取开放标签内部的文本：跳过 open 标签自己的 `>`，到 close 为止。 */
    private static String inner(String s, String open, String close) {
        int a = s.indexOf(open);
        if (a < 0) return "";
        int gt = s.indexOf('>', a + open.length());
        if (gt < 0) return "";
        int b = s.indexOf(close, gt + 1);
        if (b < 0) b = s.length();
        return s.substring(gt + 1, b);
    }

    private static String shorten(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        int end = max;
        // 不要切断代理对，否则序列化时会变成孤立的高位代理
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    /** 结果拼进 prompt 前的一行表头：让模型知道这批摘要是什么时候搜的。 */
    static String header() {
        return "【联网摘要 · 搜索于 " + stamp() + "】";
    }

    private static String stamp() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                java.util.Locale.CHINA).format(new java.util.Date());
    }

    private static String yearMonth() {
        return new java.text.SimpleDateFormat("yyyy年M月",
                java.util.Locale.CHINA).format(new java.util.Date());
    }

    /** 「最近/最新/今天」类问题才追加年月，避免搜到几个月前的老页面。 */
    private static boolean wantsFresh(String q) {
        String s = q.toLowerCase(java.util.Locale.ROOT);
        String[] keys = {"最近", "今天", "今日", "最新", "现在", "本周", "本月", "近期",
                "目前", "实时", "latest", "today", "now", "recent", "current"};
        for (String k : keys) {
            if (s.contains(k)) return true;
        }
        return false;
    }

    /** 拼进 prompt 的条目数（用于「已获取 N 条」）。 */
    static int countBlocks(String ctx) {
        if (ctx == null || ctx.isEmpty()) return 0;
        int n = 0;
        for (String line : ctx.split("\n")) {
            if (line.matches("^\\d+\\.\\s.*")) n++;
        }
        return n;
    }

    private static int utf8(String s) {
        try {
            return s.getBytes("UTF-8").length;
        } catch (UnsupportedEncodingException e) {
            return s.length() * 3;
        }
    }

    // ------------------------------------------------------------ HTTP

    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        try {
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) throw new IOException("HTTP " + code);
            String body = readAll(in);
            if (code >= 400) throw new IOException("HTTP " + code);
            return body;
        } finally {
            c.disconnect();
        }
    }

    private static String apiJson(String provider, String q, String key) throws IOException {
        String url;
        String body;
        if ("tavily".equals(provider)) {
            url = "https://api.tavily.com/search";
            body = "{\"api_key\":\"" + escape(key) + "\",\"query\":\""
                    + escape(q) + "\",\"max_results\":" + MAX_HITS + "}";
        } else {
            url = "https://api.bochaai.com/v1/web-search";
            body = "{\"query\":\"" + escape(q) + "\",\"summary\":true,\"count\":" + MAX_HITS + "}";
        }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Authorization", "Bearer " + key);
        try {
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) throw new IOException("HTTP " + code);
            String s = readAll(in);
            if (code >= 400) throw new IOException("HTTP " + code);
            return s;
        } finally {
            c.disconnect();
        }
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                case '\r':
                    out.append(' ');
                    break;
                case '\t':
                    out.append(' ');
                    break;
                default:
                    if (c < 0x20) out.append(' ');
                    else out.append(c);
            }
        }
        return out.toString();
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return new String(out.toByteArray(), "UTF-8");
    }
}
