package com.zcode.fanqie;

import java.util.ArrayList;
import java.util.List;

/** 数据模型（全部为包内可见，避免引入额外依赖）。 */
final class Models {

    static final class Chapter {
        final String id;
        final String title;
        final int pay;

        Chapter(String id, String title, int pay) {
            this.id = id;
            this.title = title;
            this.pay = pay;
        }

        boolean locked() {
            return pay > 0;
        }
    }

    static final class Volume {
        final String name;
        final List<Chapter> chapters = new ArrayList<>();

        Volume(String name) {
            this.name = name;
        }
    }

    static final class Book {
        String id = "";
        String name = "";
        String author = "";
        String abstractText = "";
        String coverUrl = "";
        String status = "";
        long wordCount;
        int readers;
        int chapterTotal;
        final List<Volume> volumes = new ArrayList<>();

        List<Chapter> allChapters() {
            List<Chapter> out = new ArrayList<>();
            for (Volume v : volumes) out.addAll(v.chapters);
            return out;
        }

        List<Chapter> freeChapters() {
            List<Chapter> out = new ArrayList<>();
            for (Chapter c : allChapters()) if (!c.locked()) out.add(c);
            return out;
        }

        int freeCount() {
            int n = 0;
            for (Chapter c : allChapters()) if (!c.locked()) n++;
            return n;
        }

        int paidCount() {
            return allChapters().size() - freeCount();
        }

        String wordsLabel() {
            if (wordCount <= 0) return "";
            if (wordCount >= 10000) return String.format(java.util.Locale.US, "%.1f 万字", wordCount / 10000f);
            return wordCount + " 字";
        }
    }

    static final class SearchResult {
        String id = "";
        String title = "";
        String author = "";
        String abstractText = "";
        String category = "";
        String status = "";
        String coverUrl = "";
    }

    static final class SearchPage {
        final List<SearchResult> items = new ArrayList<>();
        boolean hasMore;
        int nextOffset;
    }

    static final class ChapterText {
        String title = "";
        String text = "";
        int wordNumber;
        boolean locked;
    }

    private Models() {}
}
