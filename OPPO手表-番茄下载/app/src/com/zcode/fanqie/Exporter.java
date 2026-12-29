package com.zcode.fanqie;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 导出 TXT / Markdown / EPUB（参考 library_exports.py 的三种格式）。 */
final class Exporter {
    private Exporter() {}

    static File export(Context c, String bookId, String format) throws Exception {
        Library lib = Library.get(c);
        Library.BookRow book = lib.book(bookId);
        if (book == null) throw new Exception("书籍不存在");
        List<Library.ChapterRow> chapters = lib.chapters(bookId);
        int ready = 0;
        for (Library.ChapterRow ch : chapters) if (ch.state == Library.READY) ready++;
        if (ready == 0) throw new Exception("还没有已下载的章节");

        File dir = Store.outputDir(c);
        String name = Store.safeName(book.name);
        File out;
        if ("epub".equals(format)) {
            out = new File(dir, name + ".epub");
            writeEpub(out, book, chapters);
        } else if ("md".equals(format)) {
            out = new File(dir, name + ".md");
            writeMarkdown(out, book, chapters);
        } else {
            out = new File(dir, name + ".txt");
            writeTxt(out, book, chapters);
        }
        return out;
    }

    // ---------------------------------------------------------------- TXT / MD

    private static void writeTxt(File out, Library.BookRow b, List<Library.ChapterRow> chapters)
            throws Exception {
        StringBuilder sb = new StringBuilder(1024 * 128);
        sb.append(b.name).append('\n');
        if (!isEmpty(b.author)) sb.append("作者：").append(b.author).append('\n');
        if (b.words > 0) sb.append("字数：").append(b.words).append('\n');
        sb.append('\n');
        if (!isEmpty(b.abstractText)) sb.append("【简介】\n").append(b.abstractText).append("\n\n");
        for (Library.ChapterRow ch : chapters) {
            if (ch.state != Library.READY || ch.content == null) continue;
            sb.append("\n\n").append(ch.title).append("\n\n").append(ch.content);
        }
        sb.append('\n');
        write(out, sb.toString());
    }

    private static void writeMarkdown(File out, Library.BookRow b, List<Library.ChapterRow> chapters)
            throws Exception {
        StringBuilder sb = new StringBuilder(1024 * 128);
        sb.append("# ").append(b.name).append("\n\n");
        if (!isEmpty(b.author)) sb.append("> 作者：").append(b.author).append("\n\n");
        if (!isEmpty(b.abstractText)) sb.append(b.abstractText).append("\n\n");
        for (Library.ChapterRow ch : chapters) {
            if (ch.state != Library.READY || ch.content == null) continue;
            sb.append("\n## ").append(ch.title).append("\n\n");
            String[] lines = ch.content.split("\n");
            for (String line : lines) {
                String t = line.trim();
                if (!t.isEmpty()) sb.append(t).append("\n\n");
            }
        }
        write(out, sb.toString());
    }

    // ---------------------------------------------------------------- EPUB 3

    private static void writeEpub(File out, Library.BookRow b, List<Library.ChapterRow> chapters)
            throws Exception {
        // 封面随 EPUB 一起保存：内嵌图片 + cover.xhtml 首页 + cover-image 元数据。
        Cover cover = loadCover(b.cover);
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
        try {
            // mimetype 必须是第一个、且不压缩
            byte[] mime = "application/epub+zip".getBytes(StandardCharsets.US_ASCII);
            ZipEntry me = new ZipEntry("mimetype");
            me.setMethod(ZipEntry.STORED);
            me.setSize(mime.length);
            me.setCompressedSize(mime.length);
            CRC32 crc = new CRC32();
            crc.update(mime);
            me.setCrc(crc.getValue());
            zos.putNextEntry(me);
            zos.write(mime);
            zos.closeEntry();

            put(zos, "META-INF/container.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                            "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n" +
                            " <rootfiles><rootfile full-path=\"OEBPS/content.opf\" " +
                            "media-type=\"application/oebps-package+xml\"/></rootfiles>\n" +
                            "</container>");
            put(zos, "OEBPS/style.css",
                    "body{font-family:serif;line-height:1.7;margin:1em}" +
                            "h1{font-size:1.2em;margin:1.4em 0 .8em}p{text-indent:2em;margin:.4em 0}" +
                            "body.cover{text-align:center;margin:0}img.cover{max-width:100%;height:auto}");
            put(zos, "OEBPS/nav.xhtml", nav(b, chapters));
            if (cover != null) {
                putBytes(zos, "OEBPS/cover." + cover.ext, cover.data);
                put(zos, "OEBPS/cover.xhtml", coverXhtml(b, cover.ext));
            }

            int idx = 0;
            StringBuilder manifest = new StringBuilder();
            StringBuilder spine = new StringBuilder();
            for (Library.ChapterRow ch : chapters) {
                if (ch.state != Library.READY || ch.content == null) continue;
                idx++;
                String file = "chap_" + idx + ".xhtml";
                manifest.append("  <item id=\"c").append(idx)
                        .append("\" href=\"").append(file)
                        .append("\" media-type=\"application/xhtml+xml\"/>\n");
                spine.append("  <itemref idref=\"c").append(idx).append("\"/>\n");
                put(zos, "OEBPS/" + file, chapterXhtml(ch.title, ch.content));
            }
            if (idx == 0) throw new Exception("没有可导出的章节");

            String uuid = "urn:uuid:" + UUID.randomUUID();
            String coverMeta = cover == null ? ""
                    : "  <meta name=\"cover\" content=\"cover-image\"/>\n";
            String coverItems = cover == null ? ""
                    : "  <item id=\"cover-image\" href=\"cover." + cover.ext
                    + "\" media-type=\"" + cover.mediaType + "\" properties=\"cover-image\"/>\n"
                    + "  <item id=\"cover-page\" href=\"cover.xhtml\" "
                    + "media-type=\"application/xhtml+xml\"/>\n";
            String coverRef = cover == null ? "" : "  <itemref idref=\"cover-page\"/>\n";
            String opf = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                    "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"bookid\">\n" +
                    " <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n" +
                    "  <dc:identifier id=\"bookid\">" + esc(uuid) + "</dc:identifier>\n" +
                    "  <dc:title>" + esc(b.name) + "</dc:title>\n" +
                    "  <dc:language>zh-CN</dc:language>\n" +
                    (isEmpty(b.author) ? "" : "  <dc:creator>" + esc(b.author) + "</dc:creator>\n") +
                    "  <meta property=\"dcterms:modified\">2026-01-01T00:00:00Z</meta>\n" +
                    coverMeta +
                    " </metadata>\n" +
                    " <manifest>\n" +
                    "  <item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n" +
                    "  <item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>\n" +
                    coverItems +
                    manifest +
                    " </manifest>\n <spine>\n" + coverRef + spine + " </spine>\n</package>";
            put(zos, "OEBPS/content.opf", opf);
        } finally {
            zos.close();
        }
    }

    private static String nav(Library.BookRow b, List<Library.ChapterRow> chapters) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<html xmlns=\"http://www.w3.org/1999/xhtml\" ")
                .append("xmlns:epub=\"http://www.idpf.org/2007/ops\">\n<head><title>")
                .append(esc(b.name)).append("</title></head>\n<body>\n")
                .append("<nav epub:type=\"toc\" id=\"toc\"><h1>目录</h1><ol>\n");
        int idx = 0;
        for (Library.ChapterRow ch : chapters) {
            if (ch.state != Library.READY || ch.content == null) continue;
            idx++;
            sb.append("<li><a href=\"chap_").append(idx).append(".xhtml\">")
                    .append(esc(ch.title)).append("</a></li>\n");
        }
        sb.append("</ol></nav>\n</body>\n</html>");
        return sb.toString();
    }

    private static String chapterXhtml(String title, String content) {
        StringBuilder sb = new StringBuilder(content.length() + 512);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<html xmlns=\"http://www.w3.org/1999/xhtml\">\n<head><title>")
                .append(esc(title)).append("</title>")
                .append("<link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head>\n<body>\n")
                .append("<h1>").append(esc(title)).append("</h1>\n");
        for (String line : content.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) sb.append("<p>").append(esc(t)).append("</p>\n");
        }
        sb.append("</body>\n</html>");
        return sb.toString();
    }

    private static final class Cover {
        byte[] data;
        String ext;
        String mediaType;
    }

    /** 从书籍详情里的封面地址取图；失败/非图片时返回 null，EPUB 照常导出。 */
    private static Cover loadCover(String url) {
        if (isEmpty(url)) return null;
        try {
            byte[] data = Http.getBytes(url);
            if (data == null || data.length < 128) return null;
            String ext;
            String type;
            if (isJpeg(data)) {
                ext = "jpg";
                type = "image/jpeg";
            } else if (isPng(data)) {
                ext = "png";
                type = "image/png";
            } else if (isGif(data)) {
                ext = "gif";
                type = "image/gif";
            } else if (isWebp(data)) {
                ext = "webp";
                type = "image/webp";
            } else {
                return null;
            }
            Cover cover = new Cover();
            cover.data = data;
            cover.ext = ext;
            cover.mediaType = type;
            return cover;
        } catch (Exception e) {
            return null;
        }
    }

    private static String coverXhtml(Library.BookRow b, String ext) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<html xmlns=\"http://www.w3.org/1999/xhtml\">\n<head><title>封面</title>" +
                "<link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head>\n" +
                "<body class=\"cover\"><div><img class=\"cover\" src=\"cover." + ext +
                "\" alt=\"" + esc(b.name) + "\"/></div></body>\n</html>";
    }

    private static boolean isJpeg(byte[] d) {
        return d.length > 3 && (d[0] & 0xff) == 0xFF && (d[1] & 0xff) == 0xD8;
    }

    private static boolean isPng(byte[] d) {
        return d.length > 8 && (d[0] & 0xff) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
    }

    private static boolean isGif(byte[] d) {
        return d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F';
    }

    private static boolean isWebp(byte[] d) {
        return d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P';
    }

    private static void putBytes(ZipOutputStream zos, String name, byte[] data) throws Exception {
        ZipEntry e = new ZipEntry(name);
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static void put(ZipOutputStream zos, String name, String text) throws Exception {
        ZipEntry e = new ZipEntry(name);
        zos.putNextEntry(e);
        zos.write(text.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static void write(File out, String text) throws Exception {
        FileOutputStream fos = new FileOutputStream(out);
        fos.write(text.getBytes(StandardCharsets.UTF_8));
        fos.close();
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
