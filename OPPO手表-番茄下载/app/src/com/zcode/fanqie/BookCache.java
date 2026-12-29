package com.zcode.fanqie;

import java.util.HashMap;
import java.util.Map;

/** 进程内书籍缓存，避免目录页与下载页重复请求。 */
final class BookCache {
    private static final Map<String, Models.Book> MAP = new HashMap<>();

    private BookCache() {}

    static void put(Models.Book book) {
        if (book != null && book.id != null) MAP.put(book.id, book);
    }

    static Models.Book get(String id) {
        return MAP.get(id);
    }
}
