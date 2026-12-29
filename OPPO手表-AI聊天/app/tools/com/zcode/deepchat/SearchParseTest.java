package com.zcode.deepchat;


import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** 桌面测试：只用 JDK 跑 WebSearch 的纯函数部分（不碰网络）。 */
final class SearchParseTest {

    static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    public static void main(String[] args) throws Exception {
        String html = new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8");

        List<WebSearch.Hit> hits = WebSearch.parseBing(html);
        check(hits.size() >= 3, "bing hits=" + hits.size());
        check(!hits.get(0).title.isEmpty(), "title empty");
        check(hits.get(0).url.startsWith("http"), "url=" + hits.get(0).url);
        check(!hits.get(0).snippet.contains("<"), "snippet still has tag: " + hits.get(0).snippet);
        check(!hits.get(0).title.contains("<strong>"), "title keeps <strong>: " + hits.get(0).title);
        for (WebSearch.Hit h : hits) {
            check(!h.snippet.contains("class="), "snippet keeps attrs: " + h.snippet);
            check(!h.snippet.startsWith(">"), "snippet starts with '>': " + h.snippet);
            check(!h.title.startsWith(">"), "title starts with '>': " + h.title);
            check(h.snippet.length() <= WebSearch.MAX_SNIPPET,
                    "snippet len=" + h.snippet.length());
        }

        check(WebSearch.plain("a &amp; b &lt;i&gt; c").equals("a & b <i> c"), "entity decode");
        check(WebSearch.plain("<p>x</p>\n  <b>y</b>").equals("x y"), "tag strip");

        List<WebSearch.Hit> many = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            WebSearch.Hit h = new WebSearch.Hit();
            h.title = "标题" + i;
            h.url = "https://site" + (i % 3) + ".com/p" + i;
            h.snippet = repeat('字', 400);
            many.add(h);
        }
        String ctx = WebSearch.buildContext(many);
        check(ctx.getBytes("UTF-8").length <= WebSearch.MAX_BYTES,
                "ctx bytes=" + ctx.getBytes("UTF-8").length);
        int lines = 0;
        int site0 = 0;
        for (String s : ctx.split("\n")) {
            if (s.matches("^\\d+\\.\\s.*")) lines++;
            if (s.contains("site0.com")) site0++;
            check(s.length() <= 200, "line too long: " + s.length());
        }
        check(lines <= WebSearch.MAX_HITS, "lines=" + lines);
        check(site0 <= WebSearch.MAX_PER_DOMAIN, "site0 lines=" + site0);

        check(WebSearch.buildContext(new ArrayList<WebSearch.Hit>()).isEmpty(), "empty ctx");

        System.out.println("OK hits=" + hits.size() + " ctx=" + ctx.getBytes("UTF-8").length + "B");
    }

    static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
