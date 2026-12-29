package com.zcode.fanqie;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 下载进度页：暂停/继续/停止，任务完成后给出文件路径。 */
public class DownloadActivity extends ThemedActivity implements DownloadController.Listener {
    private ProgressView progress;
    private TextView state;
    private TextView count;
    private TextView current;
    private TextView statOk;
    private TextView statSkip;
    private TextView statFail;
    private TextView log;
    private TextView path;
    private LinearLayout actions;
    private ScrollView scrollView;
    private TextView bookNameText;
    private String lastKey = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));
        buildUi();
        DownloadController.addListener(this);
        onState(DownloadController.snapshot());
    }

    @Override
    protected void onDestroy() {
        DownloadController.removeListener(this);
        super.onDestroy();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView close = Ui.textButton(this, "关闭");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        page.addView(Ui.topBar(this, "下载", true, close));

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        LinearLayout contentBox = Ui.column(this);
        contentBox.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 14));
        scrollView.addView(contentBox, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(page);
        setContentView(root);

        // 进度卡片
        LinearLayout card = Ui.card(this);
        bookNameText = Ui.text(this, "下载", 13,
                Ui.color(this, R.color.md_on_surface), true);
        bookNameText.setMaxLines(2);
        bookNameText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(bookNameText);

        state = Ui.text(this, "准备中", 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        LinearLayout.LayoutParams pLp = Ui.lp(this, -1, -2);
        pLp.topMargin = Ui.dp(this, 2);
        state.setLayoutParams(pLp);
        card.addView(state);

        progress = new ProgressView(this,
                Ui.color(this, R.color.md_surface_container_highest),
                Ui.color(this, R.color.md_primary));
        LinearLayout.LayoutParams prLp = Ui.lp(this, -1, 6);
        prLp.topMargin = Ui.dp(this, 8);
        progress.setLayoutParams(prLp);
        card.addView(progress);

        count = Ui.text(this, "0 / 0 章", 10,
                Ui.color(this, R.color.md_on_surface), true);
        LinearLayout.LayoutParams cLp = Ui.lp(this, -1, -2);
        cLp.topMargin = Ui.dp(this, 6);
        count.setLayoutParams(cLp);
        card.addView(count);

        current = Ui.text(this, "", 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        current.setSingleLine(true);
        current.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cuLp = Ui.lp(this, -1, -2);
        cuLp.topMargin = Ui.dp(this, 2);
        current.setLayoutParams(cuLp);
        card.addView(current);
        contentBox.addView(card);

        // 统计
        LinearLayout stats = Ui.card(this);
        LinearLayout.LayoutParams sLp = Ui.lp(this, -1, -2);
        sLp.topMargin = Ui.dp(this, 8);
        stats.setLayoutParams(sLp);
        LinearLayout statsRow = Ui.row(this);
        statOk = addStat(statsRow, "成功");
        statSkip = addStat(statsRow, "跳过");
        statFail = addStat(statsRow, "失败");
        stats.addView(statsRow);
        contentBox.addView(stats);

        path = Ui.text(this, "", 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        path.setVisibility(View.GONE);
        LinearLayout.LayoutParams pathLp = Ui.lp(this, -1, -2);
        pathLp.topMargin = Ui.dp(this, 8);
        path.setLayoutParams(pathLp);
        contentBox.addView(path);

        // 日志
        LinearLayout logCard = Ui.card(this);
        LinearLayout.LayoutParams lLp = Ui.lp(this, -1, -2);
        lLp.topMargin = Ui.dp(this, 8);
        logCard.setLayoutParams(lLp);
        logCard.addView(Ui.section(this, "日志"));
        log = Ui.text(this, "", 8.5f,
                Ui.color(this, R.color.md_on_surface_variant), false);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setMaxLines(10);
        LinearLayout.LayoutParams logLp = Ui.lp(this, -1, -2);
        logLp.topMargin = Ui.dp(this, 4);
        log.setLayoutParams(logLp);
        logCard.addView(log);
        contentBox.addView(logCard);

        actions = Ui.column(this);
        LinearLayout.LayoutParams aLp = Ui.lp(this, -1, -2);
        aLp.topMargin = Ui.dp(this, 12);
        actions.setLayoutParams(aLp);
        contentBox.addView(actions);

        scrollView.post(new Runnable() {
            @Override
            public void run() {
                scrollView.scrollTo(0, 0);
            }
        });
    }

    private TextView addStat(LinearLayout row, String label) {
        LinearLayout col = Ui.column(this);
        col.setGravity(Gravity.CENTER);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = Ui.text(this, "0", 16,
                Ui.color(this, R.color.md_on_surface), true);
        value.setGravity(Gravity.CENTER);
        col.addView(value);
        TextView l = Ui.text(this, label, 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        l.setGravity(Gravity.CENTER);
        col.addView(l);
        row.addView(col);
        return value;
    }

    @Override
    public void onState(DownloadController.Snapshot s) {
        if (s == null || progress == null) return;

        if (s.running) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        bookNameText.setText(s.bookName == null || s.bookName.isEmpty() ? "下载" : s.bookName);
        state.setText(s.state == null ? "" : s.state);
        progress.setProgress(s.total > 0 ? (float) s.done / s.total : 0f);
        int pct = s.total > 0 ? Math.round(100f * s.done / s.total) : 0;
        count.setText(s.done + " / " + s.total + " 章 · " + pct + "%");
        current.setText(s.current == null ? "" : s.current);
        statOk.setText(String.valueOf(s.ok));
        statSkip.setText(String.valueOf(s.skipped));
        statFail.setText(String.valueOf(s.failed));

        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, s.logs.size() - 8);
        for (int i = start; i < s.logs.size(); i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s.logs.get(i));
        }
        log.setText(sb.toString());

        if (s.path != null && !s.path.isEmpty()) {
            path.setVisibility(View.VISIBLE);
            path.setText("文件：" + s.path);
        } else {
            path.setVisibility(View.GONE);
        }

        String key = (s.running ? "run" : s.paused ? "pause" : s.finished ? "done" : "idle")
                + "|" + s.state + "|" + (s.error == null ? "" : s.error);
        if (!key.equals(lastKey)) {
            lastKey = key;
            rebuildActions(s);
        }
    }

    private void rebuildActions(final DownloadController.Snapshot s) {
        actions.removeAllViews();

        if (s.running) {
            LinearLayout row = Ui.row(this);
            TextView pause = Ui.tonalButton(this, "暂停");
            pause.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f));
            pause.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    DownloadController.pause(DownloadActivity.this);
                }
            });
            row.addView(pause);
            TextView stop = Ui.tonalButton(this, "停止");
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f);
            slp.leftMargin = Ui.dp(this, 8);
            stop.setLayoutParams(slp);
            stop.setBackground(Ui.ripple(this, Ui.round(this,
                    Ui.color(this, R.color.md_error_container), 20)));
            stop.setTextColor(Ui.color(this, R.color.md_on_error_container));
            stop.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    DownloadController.cancel(DownloadActivity.this);
                }
            });
            row.addView(stop);
            actions.addView(row);
            return;
        }

        if (s.paused && !s.finished) {
            LinearLayout row = Ui.row(this);
            TextView resume = Ui.filledButton(this, "继续");
            resume.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f));
            resume.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    DownloadController.resume(DownloadActivity.this);
                }
            });
            row.addView(resume);
            TextView done = Ui.tonalButton(this, "完成");
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f);
            slp.leftMargin = Ui.dp(this, 8);
            done.setLayoutParams(slp);
            done.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            row.addView(done);
            actions.addView(row);
            return;
        }

        if (!s.error.isEmpty()) {
            LinearLayout err = Ui.card(this);
            err.setBackground(Ui.round(this, Ui.color(this, R.color.md_error_container), 14));
            TextView t = Ui.text(this, "下载失败：" + s.error, 10,
                    Ui.color(this, R.color.md_on_error_container), false);
            err.addView(t);
            actions.addView(err);
        } else if (!s.finished && !s.paused) {
            actions.addView(Ui.empty(this, R.drawable.ic_download, "没有进行中的任务"));
        }

        if (s.finished || s.paused) {
            TextView done = Ui.filledButton(this, "完成");
            LinearLayout.LayoutParams dLp = Ui.lp(this, -1, -2);
            dLp.topMargin = Ui.dp(this, 10);
            done.setLayoutParams(dLp);
            done.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            actions.addView(done);

            TextView files = Ui.tonalButton(this, "查看已下载");
            LinearLayout.LayoutParams fLp = Ui.lp(this, -1, -2);
            fLp.topMargin = Ui.dp(this, 8);
            files.setLayoutParams(fLp);
            files.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(DownloadActivity.this, FilesActivity.class));
                }
            });
            actions.addView(files);
        } else if (!s.error.isEmpty()) {
            TextView back = Ui.tonalButton(this, "返回");
            back.setLayoutParams(Ui.lp(this, -1, -2));
            back.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            actions.addView(back);
        }
    }
}
