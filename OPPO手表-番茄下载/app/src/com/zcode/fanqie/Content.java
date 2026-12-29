package com.zcode.fanqie;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 番茄正文 HTML -> 纯文本（保留段落缩进）。 */
final class Content {
    private static final Pattern HEADER = Pattern.compile("(?is)<header\\b[^>]*>.*?</header>");
    private static final Pattern FOOTER = Pattern.compile("(?is)<footer\\b[^>]*>.*?</footer>");
    private static final Pattern SCRIPT = Pattern.compile("(?is)<script\\b[^>]*>.*?</script>");
    private static final Pattern STYLE = Pattern.compile("(?is)<style\\b[^>]*>.*?</style>");
    private static final Pattern H1 = Pattern.compile("(?is)<h1\\b[^>]*>.*?</h1>");
    private static final Pattern IMG = Pattern.compile("(?is)<img\\b[^>]*>");
    private static final Pattern BREAK = Pattern.compile("(?i)</p\\s*>|<br\\s*/?>|</div\\s*>|</h\\d\\s*>");
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern SPACES = Pattern.compile("[ \\t\\x0B\\f\\r]+");
    private static final Pattern MANY_NL = Pattern.compile("\\n{3,}");

    private Content() {}

    static String toText(String html) {
        if (html == null || html.isEmpty()) return "";
        String s = html.replace("{{image_domain}}", "");
        s = HEADER.matcher(s).replaceAll("");
        s = FOOTER.matcher(s).replaceAll("");
        s = SCRIPT.matcher(s).replaceAll("");
        s = STYLE.matcher(s).replaceAll("");
        s = H1.matcher(s).replaceAll("\n");
        s = IMG.matcher(s).replaceAll("\n[图片]\n");
        s = BREAK.matcher(s).replaceAll("\n");
        s = TAG.matcher(s).replaceAll("");
        s = unescape(s);
        s = FontMap.decode(s);
        s = s.replace('\u3000', ' ').replace("\u200b", "");

        String[] lines = s.split("\n");
        StringBuilder out = new StringBuilder(s.length());
        for (String line : lines) {
            String t = SPACES.matcher(line).replaceAll(" ").trim();
            if (t.isEmpty()) continue;
            if (out.length() > 0) out.append('\n');
            out.append("　　").append(t);
        }
        return MANY_NL.matcher(out.toString()).replaceAll("\n\n");
    }

    private static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|nbsp|lt|gt|quot|apos|amp);").matcher(s);
        int last = 0;
        while (m.find()) {
            out.append(s, last, m.start());
            String e = m.group(1);
            if (e.startsWith("#x") || e.startsWith("#X")) {
                try {
                    out.appendCodePoint(Integer.parseInt(e.substring(2), 16));
                } catch (Exception ignored) {
                }
            } else if (e.startsWith("#")) {
                try {
                    out.appendCodePoint(Integer.parseInt(e.substring(1)));
                } catch (Exception ignored) {
                }
            } else if (e.equals("nbsp")) {
                out.append(' ');
            } else if (e.equals("lt")) {
                out.append('<');
            } else if (e.equals("gt")) {
                out.append('>');
            } else if (e.equals("quot")) {
                out.append('"');
            } else if (e.equals("apos")) {
                out.append('\'');
            } else {
                out.append('&');
            }
            last = m.end();
        }
        out.append(s, last, s.length());
        return out.toString();
    }
}
