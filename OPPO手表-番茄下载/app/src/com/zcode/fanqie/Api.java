package com.zcode.fanqie;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.util.List;

/**
 * 番茄网页侧接口（免签名）：搜索 / 书籍详情 / 目录。
 * 正文由 {@link FqProto} 走 App 阅读协议获取。
 */
final class Api {
    private static final String SEARCH_API =
            "https://novel.snssdk.com/api/novel/channel/homepage/search/search/v1/";
    private static final String PAGE_URL = "https://fanqienovel.com/page/";
    private static final String DIRECTORY_API =
            "https://fanqienovel.com/api/reader/directory/detail?bookId=";

    private Api() {}

    static Models.SearchPage search(String key, int offset) throws IOException {
        String url = SEARCH_API + "?aid=1967&q=" + Http.encode(key) + "&offset=" + offset;
        JSONObject root;
        try {
            root = new JSONObject(read(url));
        } catch (org.json.JSONException e) {
            throw new IOException("搜索接口返回格式异常");
        }
        Models.SearchPage page = new Models.SearchPage();
        JSONObject data = root.optJSONObject("data");
        if (data == null) return page;
        JSONArray arr = data.optJSONArray("ret_data");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Models.SearchResult r = new Models.SearchResult();
                r.id = o.optString("book_id", "").trim();
                r.title = o.optString("title", o.optString("book_name", "")).trim();
                r.author = o.optString("author", "").trim();
                r.abstractText = o.optString("abstract", "").trim();
                r.category = o.optString("category", "").trim();
                r.status = "0".equals(o.optString("creation_status")) ? "完结" : "连载";
                r.coverUrl = o.optString("thumb_url", "");
                if (!r.id.isEmpty() && !r.title.isEmpty()) page.items.add(r);
            }
        }
        page.hasMore = data.optBoolean("has_more");
        page.nextOffset = data.optInt("offset", offset + page.items.size());
        return page;
    }

    static Models.Book book(String bookId) throws IOException {
        String html = Http.get(PAGE_URL + bookId);
        JSONObject state = state(html);
        JSONObject page = state == null ? null : state.optJSONObject("page");
        if (page == null || page.optString("bookName").isEmpty()) {
            throw new IOException("书籍页解析失败，可能需要重试");
        }
        Models.Book book = new Models.Book();
        book.id = bookId;
        book.name = page.optString("bookName");
        book.author = page.optString("authorName", page.optString("author"));
        book.abstractText = page.optString("abstract").trim();
        String cover = page.optString("thumbUrl", "");
        if (cover.isEmpty()) {
            String uri = page.optString("thumbUri", "");
            if (uri.startsWith("http")) cover = uri;
            else if (!uri.isEmpty()) cover = "https://p3-novel.byteimg.com/origin/" + uri;
        }
        book.coverUrl = cover;
        book.wordCount = page.optLong("wordNumber");
        book.readers = page.optInt("readCount");
        book.chapterTotal = page.optInt("chapterTotal");
        book.status = "0".equals(page.optString("creationStatus")) ? "完结" : "连载";

        JSONArray vols = page.optJSONArray("chapterListWithVolume");
        JSONArray names = page.optJSONArray("volumeNameList");
        if (vols == null || vols.length() == 0 || vols.optJSONArray(0) == null
                || vols.optJSONArray(0).length() == 0) {
            parseDirectory(bookId, book);
        } else {
            readVolumes(book, vols, names);
        }
        if (book.volumes.isEmpty()) {
            throw new IOException("目录为空，可能需要重试");
        }
        if (book.chapterTotal <= 0) book.chapterTotal = book.allChapters().size();
        return book;
    }

    static void parseDirectory(String bookId, Models.Book book) throws IOException {
        JSONObject root;
        try {
            root = new JSONObject(read(DIRECTORY_API + bookId));
        } catch (org.json.JSONException e) {
            throw new IOException("目录接口返回格式异常");
        }
        JSONObject data = root.optJSONObject("data");
        if (data == null) throw new IOException("目录接口无数据");
        JSONArray vols = data.optJSONArray("chapterListWithVolume");
        if (vols == null || vols.length() == 0) throw new IOException("目录为空");
        readVolumes(book, vols, data.optJSONArray("volumeNameList"));
    }

    private static void readVolumes(Models.Book book, JSONArray vols, JSONArray names) {
        for (int i = 0; i < vols.length(); i++) {
            JSONArray arr = vols.optJSONArray(i);
            if (arr == null || arr.length() == 0) continue;
            String vn = names != null && i < names.length() ? names.optString(i, "") : "";
            if (vn.isEmpty()) vn = "第 " + (i + 1) + " 卷";
            Models.Volume volume = new Models.Volume(vn);
            for (int j = 0; j < arr.length(); j++) {
                JSONObject o = arr.optJSONObject(j);
                if (o == null) continue;
                String id = o.optString("itemId", "").trim();
                String title = o.optString("title", "").trim();
                if (id.isEmpty()) continue;
                int pay = o.optInt("needPay", 0);
                volume.chapters.add(new Models.Chapter(id, title.isEmpty() ? "未命名章节" : title, pay));
            }
            if (!volume.chapters.isEmpty()) book.volumes.add(volume);
        }
    }

    static JSONObject state(String html) {
        int i = html.indexOf("window.__INITIAL_STATE__");
        if (i < 0) return null;
        int eq = html.indexOf('=', i);
        if (eq < 0) return null;
        String rest = html.substring(eq + 1).trim();
        try {
            Object value = new JSONTokener(rest).nextValue();
            return value instanceof JSONObject ? (JSONObject) value : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String read(String url) throws IOException {
        return Http.get(url);
    }

    static List<Models.Chapter> all(Models.Book book) {
        return book.allChapters();
    }
}
