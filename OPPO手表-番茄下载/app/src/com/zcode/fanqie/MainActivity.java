package com.zcode.fanqie;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 首页：搜索 + 最近下载。 */
public class MainActivity extends ThemedActivity {
    private EditText input;
    private LinearLayout historyBox;
    private ScrollView scrollView;
    private boolean historyLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Http.init(this);
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        buildUi();
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderShelf();
    }

    private void buildUi() {
        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int onVariant = Ui.color(this, R.color.md_on_surface_variant);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(surface);

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout topActions = Ui.row(this);
        ImageView tasks = Ui.iconButton(this, R.drawable.ic_list, onSurface);
        tasks.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TasksActivity.class));
            }
        });
        topActions.addView(tasks);
        ImageView settings = Ui.iconButton(this, R.drawable.ic_settings, onSurface);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        topActions.addView(settings);
        page.addView(Ui.topBar(this, "FanQie", false, topActions));

        ScrollView sv = new ScrollView(this);
        scrollView = sv;
        sv.setFillViewport(true);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 10), Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 12));
        sv.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 搜索卡片
        LinearLayout hero = Ui.card(this);
        LinearLayout searchRow = Ui.row(this);
        searchRow.setLayoutParams(Ui.lp(this, -1, -2));
        input = Ui.field(this, "书名/作者/书号");
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        input.setLayoutParams(inLp);
        searchRow.addView(input);

        final ImageView go = new ImageView(this);
        go.setImageResource(R.drawable.ic_search);
        go.setColorFilter(Ui.color(this, R.color.md_on_primary));
        go.setPadding(Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9));
        go.setBackground(Ui.ripple(this, Ui.round(this, Ui.color(this, R.color.md_primary), 19)));
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
        goLp.leftMargin = Ui.dp(this, 8);
        go.setLayoutParams(goLp);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doSearch();
            }
        });
        searchRow.addView(go);
        hero.addView(searchRow);

        TextView hint = Ui.text(this, "书号 / 链接可直接打开", 8.5f, onVariant, false);
        LinearLayout.LayoutParams hLp = Ui.lp(this, -1, -2);
        hLp.topMargin = Ui.dp(this, 4);
        hint.setLayoutParams(hLp);
        hero.addView(hint);
        body.addView(hero);

        // 最近下载
        LinearLayout recentHead = Ui.row(this);
        LinearLayout.LayoutParams rhLp = Ui.lp(this, -1, -2);
        rhLp.topMargin = Ui.dp(this, 10);
        rhLp.bottomMargin = Ui.dp(this, 6);
        recentHead.setLayoutParams(rhLp);
        TextView recentLabel = Ui.section(this, "我的书架");
        recentLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        recentHead.addView(recentLabel);
        TextView filesBtn = Ui.textButton(this, "全部文件");
        filesBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, FilesActivity.class));
            }
        });
        recentHead.addView(filesBtn);
        body.addView(recentHead);

        historyBox = Ui.column(this);
        body.addView(historyBox);

        // 说明
        LinearLayout note = Ui.card(this);
        LinearLayout.LayoutParams nLp = Ui.lp(this, -1, -2);
        nLp.topMargin = Ui.dp(this, 14);
        note.setLayoutParams(nLp);
        LinearLayout noteRow = Ui.row(this);
        noteRow.setGravity(Gravity.TOP);
        noteRow.addView(Ui.icon(this, R.drawable.ic_info, onVariant, 16));
        TextView noteText = Ui.text(this,
                "正文走官方阅读接口，无需登录。付费/会员章节是否可下载取决于官方接口；请仅作个人学习使用。",
                9, onVariant, false);
        LinearLayout.LayoutParams ntLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ntLp.leftMargin = Ui.dp(this, 6);
        noteText.setLayoutParams(ntLp);
        noteRow.addView(noteText);
        note.addView(noteRow);
        body.addView(note);

        page.addView(sv);
        root.addView(page);
        setContentView(root);
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        sv.post(new Runnable() {
            @Override
            public void run() {
                sv.scrollTo(0, 0);
            }
        });
    }

    private void doSearch() {
        String q = input.getText() == null ? "" : input.getText().toString().trim();
        if (TextUtils.isEmpty(q)) {
            Ui.toast(this, "请输入书名、作者或书号");
            return;
        }
        String id = extractBookId(q);
        if (id != null) {
            Intent i = new Intent(this, BookActivity.class);
            i.putExtra("book_id", id);
            startActivity(i);
            return;
        }
        Intent i = new Intent(this, ResultsActivity.class);
        i.putExtra("query", q);
        startActivity(i);
    }

    static String extractBookId(String q) {
        if (q.matches("\\d{6,20}")) return q;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("/page/(\\d{6,20})").matcher(q);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("book[_/]?(\\d{8,20})").matcher(q);
        if (m.find()) return m.group(1);
        return null;
    }

    private void renderShelf() {
        if (historyBox == null) return;
        historyBox.removeAllViews();
        Library lib = Library.get(this);

        // 当前任务
        DownloadController.Snapshot snap = DownloadController.snapshot();
        if (snap.running || snap.paused || (snap.finished && snap.path != null && !snap.path.isEmpty())) {
            LinearLayout card = Ui.card(this);
            card.setBackground(Ui.ripple(this, Ui.round(this,
                    Ui.color(this, R.color.md_primary_container), 14)));
            LinearLayout line = Ui.row(this);
            LinearLayout texts = Ui.column(this);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = Ui.text(this, "当前任务：" + snap.bookName, 11,
                    Ui.color(this, R.color.md_on_primary_container), true);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(t);
            String sub = snap.state + (snap.total > 0
                    ? " · " + snap.done + "/" + snap.total + " 章" : "");
            TextView m = Ui.text(this, sub, 9,
                    Ui.color(this, R.color.md_on_primary_container), false);
            m.setAlpha(0.8f);
            texts.addView(m);
            line.addView(texts);
            line.addView(Ui.icon(this, R.drawable.ic_chevron,
                    Ui.color(this, R.color.md_on_primary_container), 18));
            card.addView(line);
            if (snap.total > 0) {
                ProgressView pv = new ProgressView(this,
                        Ui.color(this, R.color.md_primary_container),
                        Ui.color(this, R.color.md_primary));
                LinearLayout.LayoutParams plp = Ui.lp(this, -1, 5);
                plp.topMargin = Ui.dp(this, 6);
                pv.setLayoutParams(plp);
                pv.setProgress((float) snap.done / snap.total);
                card.addView(pv);
            }
            card.setFocusable(false);
            card.setFocusableInTouchMode(false);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, DownloadActivity.class));
                }
            });
            LinearLayout.LayoutParams clp = Ui.lp(this, -1, -2);
            clp.topMargin = Ui.dp(this, 6);
            card.setLayoutParams(clp);
            historyBox.addView(card);
        }

        if (!(snap.running || snap.paused) && (snap.bookName == null || snap.bookName.isEmpty())) {
            final Library.TaskRow rt = lib.recoverableTask();
            Library.BookRow rb = rt == null ? null : lib.book(rt.bookId);
            if (rt != null && (rb == null || rb.ready < rb.chapterCount)) {
                LinearLayout card = Ui.card(this);
                card.setBackground(Ui.ripple(this, Ui.round(this,
                        Ui.color(this, R.color.md_primary_container), 14)));
                LinearLayout line = Ui.row(this);
                LinearLayout texts = Ui.column(this);
                texts.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                texts.addView(Ui.text(this, "继续任务：" + rt.title, 11,
                        Ui.color(this, R.color.md_on_primary_container), true));
                texts.addView(Ui.text(this, rt.done + "/" + rt.total + " 章 · "
                                + (Library.TASK_PAUSED.equals(rt.state) ? "已暂停" : "等待中"),
                        9, Ui.color(this, R.color.md_on_primary_container), false));
                line.addView(texts);
                line.addView(Ui.icon(this, R.drawable.ic_chevron,
                        Ui.color(this, R.color.md_on_primary_container), 18));
                card.addView(line);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        DownloadController.start(MainActivity.this, rt.id);
                        startActivity(new Intent(MainActivity.this, DownloadActivity.class));
                    }
                });
                LinearLayout.LayoutParams clp = Ui.lp(this, -1, -2);
                clp.topMargin = Ui.dp(this, 6);
                card.setLayoutParams(clp);
                historyBox.addView(card);
            }
        }

        List<Library.BookRow> books = lib.books();
        if (books.isEmpty()) {
            LinearLayout empty = Ui.empty(this, R.drawable.ic_book, "书架还是空的，搜一本书吧");
            empty.setBackground(Ui.round(this, Ui.color(this, R.color.md_surface_container_low), 14));
            LinearLayout.LayoutParams elp = Ui.lp(this, -1, -2);
            if (historyBox.getChildCount() > 0) elp.topMargin = Ui.dp(this, 6);
            historyBox.addView(empty, elp);
            return;
        }
        int limit = Math.min(6, books.size());
        for (int i = 0; i < limit; i++) {
            final Library.BookRow b = books.get(i);
            LinearLayout card = Ui.card(this);
            card.setBackground(Ui.ripple(this, Ui.round(this,
                    Ui.color(this, R.color.md_surface_container_low), 14)));
            LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2);
            if (i > 0 || historyBox.getChildCount() > 0) lp.topMargin = Ui.dp(this, 6);
            card.setLayoutParams(lp);

            LinearLayout line = Ui.row(this);
            FrameLayout coverWrap = new FrameLayout(this);
            coverWrap.setBackground(Ui.round(this, Ui.color(this, R.color.md_surface_container_high), 6));
            coverWrap.setClipToOutline(true);
            coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
                    Ui.dp(this, 34), Ui.dp(this, 46)));
            ImageView ph = Ui.icon(this, R.drawable.ic_book,
                    Ui.color(this, R.color.md_on_surface_variant), 15);
            FrameLayout.LayoutParams phLp = new FrameLayout.LayoutParams(
                    Ui.dp(this, 15), Ui.dp(this, 15));
            phLp.gravity = Gravity.CENTER;
            ph.setLayoutParams(phLp);
            coverWrap.addView(ph);
            ImageView cover = new ImageView(this);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            coverWrap.addView(cover, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (b.cover != null && !b.cover.isEmpty()) CoverLoader.load(cover, b.cover);
            line.addView(coverWrap);

            LinearLayout texts = Ui.column(this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Ui.dp(this, 8);
            texts.setLayoutParams(tlp);
            TextView name = Ui.text(this, b.name, 11,
                    Ui.color(this, R.color.md_on_surface), true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            String sub = (b.author == null || b.author.isEmpty() ? "" : b.author + " · ")
                    + "已下 " + b.ready + "/" + b.chapterCount + " 章";
            if (b.failed > 0) sub += " · 缺 " + (b.failed + b.pending()) + " 章";
            TextView meta = Ui.text(this, sub, 9,
                    Ui.color(this, R.color.md_on_surface_variant), false);
            texts.addView(meta);
            ProgressView pv = new ProgressView(this,
                    Ui.color(this, R.color.md_surface_container_highest),
                    Ui.color(this, R.color.md_primary));
            LinearLayout.LayoutParams plp = Ui.lp(this, -1, 4);
            plp.topMargin = Ui.dp(this, 4);
            pv.setLayoutParams(plp);
            pv.setProgress(b.chapterCount > 0 ? (float) b.ready / b.chapterCount : 0f);
            texts.addView(pv);
            line.addView(texts);
            line.addView(Ui.icon(this, R.drawable.ic_chevron,
                    Ui.color(this, R.color.md_on_surface_variant), 16));
            card.addView(line);

            card.setFocusable(false);
            card.setFocusableInTouchMode(false);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(MainActivity.this, BookActivity.class);
                    i.putExtra("book_id", b.id);
                    startActivity(i);
                }
            });
            historyBox.addView(card);
        }
        if (scrollView != null) {
            scrollView.post(new Runnable() {
                @Override
                public void run() {
                    scrollView.scrollTo(0, 0);
                }
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 1 && results.length > 0
                && results[0] != PackageManager.PERMISSION_GRANTED) {
            Ui.toast(this, "未授权存储，文件将保存到应用私有目录");
        }
    }
}
