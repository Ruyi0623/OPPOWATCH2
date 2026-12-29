package com.zcode.fanqie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** 书籍详情：封面、简介、目录入口、下载全书。 */
public class BookActivity extends ThemedActivity {
    private String bookId;
    private Models.Book book;
    private FrameLayout root;
    private ProgressBar spinner;
    private LinearLayout contentBox;
    private TextView errorText;
    private ScrollView scrollView;
    private int shownReady = -1;
    private int shownMissing = -1;
    private LinearLayout bottomBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bookId = getIntent().getStringExtra("book_id");
        if (bookId == null) {
            finish();
            return;
        }
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));
        buildUi();
        Models.Book cached = BookCache.get(bookId);
        if (cached != null) {
            book = cached;
            render();
        } else {
            load();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (book != null && spinner.getVisibility() != View.VISIBLE) {
            Library.BookRow lr = Library.get(this).book(book.id);
            if (lr != null) {
                int missing = lr.chapterCount - lr.ready - lr.skipped;
                if (lr.ready != shownReady || missing != shownMissing) render();
            }
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(Ui.topBar(this, "书籍详情", true, null));

        ScrollView sv = new ScrollView(this);
        scrollView = sv;
        sv.setFillViewport(true);
        contentBox = Ui.column(this);
        contentBox.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 14));
        sv.addView(contentBox, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomBar = Ui.row(this);
        bottomBar.setBackgroundColor(Ui.color(this, R.color.md_surface_container));
        bottomBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        bottomBar.setVisibility(View.GONE);
        page.addView(bottomBar);
        root.addView(page);

        spinner = Ui.spinner(this);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        sp.gravity = Gravity.CENTER;
        spinner.setLayoutParams(sp);
        root.addView(spinner);

        setContentView(root);
    }

    private void load() {
        spinner.setVisibility(View.VISIBLE);
        contentBox.removeAllViews();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final Models.Book b = Api.book(bookId);
                    BookCache.put(b);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            book = b;
                            spinner.setVisibility(View.GONE);
                            render();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            spinner.setVisibility(View.GONE);
                            showError(e.getMessage());
                        }
                    });
                }
            }
        }, "fanqie-book").start();
    }

    private void showError(String message) {
        contentBox.removeAllViews();
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.TOP);
        row.addView(Ui.icon(this, R.drawable.ic_info,
                Ui.color(this, R.color.md_error), 18));
        TextView t = Ui.text(this, "加载失败：" + (message == null ? "网络错误" : message),
                10, Ui.color(this, R.color.md_on_surface), false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        row.addView(t);
        card.addView(row);
        contentBox.addView(card);

        TextView retry = Ui.filledButton(this, "重试");
        LinearLayout.LayoutParams rlp = Ui.lp(this, -1, -2);
        rlp.topMargin = Ui.dp(this, 10);
        retry.setLayoutParams(rlp);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load();
            }
        });
        contentBox.addView(retry);
    }

    private void render() {
        contentBox.removeAllViews();
        Library lib = Library.get(this);
        lib.upsertBook(book);
        Library.BookRow lr = lib.book(book.id);
        int ready = lr == null ? 0 : lr.ready;
        int missing = lr == null ? book.allChapters().size() : (lr.chapterCount - lr.ready - lr.skipped);
        shownReady = ready;
        shownMissing = missing;
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int onVariant = Ui.color(this, R.color.md_on_surface_variant);

        // 头部：封面 + 标题
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.TOP);

        FrameLayout coverWrap = new FrameLayout(this);
        coverWrap.setBackground(Ui.round(this, Ui.color(this, R.color.md_surface_container_high), 8));
        coverWrap.setClipToOutline(true);
        LinearLayout.LayoutParams cwLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 58), Ui.dp(this, 76));
        coverWrap.setLayoutParams(cwLp);

        ImageView placeholder = Ui.icon(this, R.drawable.ic_book, onVariant, 24);
        FrameLayout.LayoutParams phLp = new FrameLayout.LayoutParams(
                Ui.dp(this, 24), Ui.dp(this, 24));
        phLp.gravity = Gravity.CENTER;
        placeholder.setLayoutParams(phLp);
        coverWrap.addView(placeholder);

        ImageView cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        head.addView(coverWrap);
        if (!TextUtils.isEmpty(book.coverUrl)) CoverLoader.load(cover, book.coverUrl);

        LinearLayout info = Ui.column(this);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.leftMargin = Ui.dp(this, 10);
        info.setLayoutParams(infoLp);

        TextView title = Ui.text(this, book.name, 15, onSurface, true);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);

        TextView author = Ui.text(this,
                TextUtils.isEmpty(book.author) ? "未知作者" : book.author, 10, onVariant, false);
        LinearLayout.LayoutParams aLp = Ui.lp(this, -1, -2);
        aLp.topMargin = Ui.dp(this, 3);
        author.setLayoutParams(aLp);
        info.addView(author);

        StringBuilder meta = new StringBuilder();
        meta.append(TextUtils.isEmpty(book.status) ? "连载" : book.status);
        if (!book.wordsLabel().isEmpty()) meta.append(" · ").append(book.wordsLabel());
        if (book.chapterTotal > 0) meta.append(" · ").append(book.chapterTotal).append(" 章");
        TextView metaView = Ui.text(this, meta.toString(), 9, onVariant, false);
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mvLp = Ui.lp(this, -1, -2);
        mvLp.topMargin = Ui.dp(this, 5);
        metaView.setLayoutParams(mvLp);
        info.addView(metaView);
        head.addView(info);
        contentBox.addView(head);

        // 简介
        LinearLayout intro = Ui.card(this);
        LinearLayout.LayoutParams iLp = Ui.lp(this, -1, -2);
        iLp.topMargin = Ui.dp(this, 12);
        intro.setLayoutParams(iLp);
        intro.addView(Ui.section(this, "简介"));
        final TextView abs = Ui.text(this,
                TextUtils.isEmpty(book.abstractText) ? "暂无简介" : book.abstractText,
                10, onVariant, false);
        LinearLayout.LayoutParams abLp = Ui.lp(this, -1, -2);
        abLp.topMargin = Ui.dp(this, 5);
        abs.setLayoutParams(abLp);
        abs.setMaxLines(4);
        abs.setEllipsize(TextUtils.TruncateAt.END);
        intro.addView(abs);
        final TextView toggle = Ui.textButton(this, "展开全文");
        LinearLayout.LayoutParams tgLp = Ui.lp(this, -1, -2);
        tgLp.topMargin = Ui.dp(this, 2);
        toggle.setLayoutParams(tgLp);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (abs.getMaxLines() == 4) {
                    abs.setMaxLines(1000);
                    abs.setEllipsize(null);
                    toggle.setText("收起");
                } else {
                    abs.setMaxLines(4);
                    abs.setEllipsize(TextUtils.TruncateAt.END);
                    toggle.setText("展开全文");
                }
            }
        });
        intro.addView(toggle);
        contentBox.addView(intro);

        // 目录入口
        LinearLayout dirCard = Ui.card(this);
        LinearLayout.LayoutParams dLp = Ui.lp(this, -1, -2);
        dLp.topMargin = Ui.dp(this, 8);
        dirCard.setLayoutParams(dLp);
        LinearLayout dirRow = Ui.row(this);
        LinearLayout dirTexts = Ui.column(this);
        dirTexts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dirTexts.addView(Ui.text(this, "目录", 12, onSurface, true));
        dirTexts.addView(Ui.text(this, "共 " + book.allChapters().size() + " 章",
                9, onVariant, false));
        dirRow.addView(dirTexts);
        TextView viewDir = Ui.textButton(this, "查看");
        viewDir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChapters();
            }
        });
        dirRow.addView(viewDir);
        dirCard.addView(dirRow);
        contentBox.addView(dirCard);

        // 固定底栏：主操作始终可见
        bottomBar.removeAllViews();
        TextView all = Ui.filledButton(this, "下载全书");
        all.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(this, 40), 1f));
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseFormatAndStart(book.allChapters());
            }
        });
        bottomBar.addView(all);
        TextView pick = Ui.tonalButton(this, "选择章节");
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                0, Ui.dp(this, 40), 1f);
        pickLp.leftMargin = Ui.dp(this, 8);
        pick.setLayoutParams(pickLp);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChapters();
            }
        });
        bottomBar.addView(pick);
        bottomBar.setVisibility(View.VISIBLE);

        if (missing > 0 && ready > 0) {
            TextView fill = Ui.tonalButton(this, "补全缺失 " + missing + " 章");
            LinearLayout.LayoutParams fLp = Ui.lp(this, -1, -2);
            fLp.topMargin = Ui.dp(this, 8);
            fill.setLayoutParams(fLp);
            fill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    java.util.List<Models.Chapter> miss = new java.util.ArrayList<>();
                    Library l = Library.get(BookActivity.this);
                    java.util.Set<String> ids = new java.util.HashSet<>();
                    for (Library.ChapterRow r : l.missing(book.id)) ids.add(r.id);
                    for (Models.Chapter ch : book.allChapters()) {
                        if (ids.contains(ch.id)) miss.add(ch);
                    }
                    chooseFormatAndStart(miss);
                }
            });
            contentBox.addView(fill);
        }

        TextView export = Ui.textButton(this, "导出已下载章节（TXT / Markdown / EPUB）");
        LinearLayout.LayoutParams exLp = Ui.lp(this, -1, -2);
        exLp.topMargin = Ui.dp(this, 4);
        export.setGravity(Gravity.CENTER);
        export.setLayoutParams(exLp);
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseFormatAndExport();
            }
        });
        contentBox.addView(export);

        TextView tip = Ui.text(this, "下载会通过官方阅读接口逐章获取，建议连接 WiFi 并保持应用在前台。",
                9, onVariant, false);
        tip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = Ui.lp(this, -1, -2);
        tLp.topMargin = Ui.dp(this, 10);
        tip.setLayoutParams(tLp);
        contentBox.addView(tip);
        scrollView.post(new Runnable() {
            @Override
            public void run() {
                scrollView.scrollTo(0, 0);
            }
        });
    }

    private void openChapters() {
        Intent i = new Intent(this, ChaptersActivity.class);
        i.putExtra("book_id", book.id);
        startActivity(i);
    }

    private void chooseFormatAndStart(final java.util.List<Models.Chapter> chapters) {
        if (chapters == null || chapters.isEmpty()) {
            Ui.toast(this, "没有需要下载的章节");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("下载 " + chapters.size() + " 章")
                .setItems(new String[]{"TXT 文本", "Markdown", "EPUB 电子书"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                String fmt = which == 1 ? "md" : which == 2 ? "epub" : "txt";
                                String tid = DownloadController.createTask(
                                        BookActivity.this, book, chapters, fmt);
                                DownloadController.start(BookActivity.this, tid);
                                startActivity(new Intent(BookActivity.this, DownloadActivity.class));
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void chooseFormatAndExport() {
        new AlertDialog.Builder(this)
                .setTitle("导出格式")
                .setItems(new String[]{"TXT 文本", "Markdown", "EPUB 电子书"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                final String fmt = which == 1 ? "md" : which == 2 ? "epub" : "txt";
                                Ui.toast(BookActivity.this, "正在导出…");
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        try {
                                            final java.io.File f = Exporter.export(
                                                    BookActivity.this, book.id, fmt);
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Ui.toast(BookActivity.this,
                                                            "已导出：" + f.getName());
                                                }
                                            });
                                        } catch (final Exception e) {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Ui.toast(BookActivity.this,
                                                            "导出失败：" + e.getMessage());
                                                }
                                            });
                                        }
                                    }
                                }, "fanqie-export").start();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }
}
