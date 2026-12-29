package com.zcode.fanqie;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 章节多选。 */
public class ChaptersActivity extends ThemedActivity {
    private String bookId;
    private Models.Book book;
    private final Set<String> selected = new HashSet<>();
    private final List<Models.Chapter> flat = new ArrayList<>();
    private final java.util.Map<String, Integer> states = new java.util.HashMap<>();

    private FrameLayout root;
    private ProgressBar spinner;
    private ListView list;
    private ChapterAdapter adapter;
    private TextView countLabel;
    private TextView downloadBtn;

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
            setupList();
        } else {
            load();
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView all = Ui.textButton(this, "全选");
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selected.clear();
                for (Models.Chapter c : flat) selected.add(c.id);
                refreshCount();
                adapter.notifyDataSetChanged();
            }
        });
        page.addView(Ui.topBar(this, "选择章节", true, all));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row(this);
        chips.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 6));
        addChip(chips, "全部", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selected.clear();
                for (Models.Chapter c : flat) selected.add(c.id);
                refreshCount();
                adapter.notifyDataSetChanged();
            }
        });
        addChip(chips, "前 10 章", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectFirst(10);
            }
        });
        addChip(chips, "前 50 章", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectFirst(50);
            }
        });
        addChip(chips, "清空", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selected.clear();
                refreshCount();
                adapter.notifyDataSetChanged();
            }
        });
        hs.addView(chips);
        page.addView(hs);

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 4));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new ChapterAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                Models.Chapter c = flat.get(position);
                if (selected.contains(c.id)) selected.remove(c.id);
                else selected.add(c.id);
                refreshCount();
                adapter.notifyDataSetChanged();
            }
        });
        page.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.color(this, R.color.md_surface_container));
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        countLabel = Ui.text(this, "已选 0 章", 11,
                Ui.color(this, R.color.md_on_surface), true);
        countLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(countLabel);
        downloadBtn = Ui.filledButton(this, "下载");
        downloadBtn.setMinWidth(Ui.dp(this, 96));
        downloadBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDownload();
            }
        });
        bar.addView(downloadBtn);
        page.addView(bar);

        root.addView(page);

        spinner = Ui.spinner(this);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        sp.gravity = Gravity.CENTER;
        spinner.setLayoutParams(sp);
        root.addView(spinner);

        setContentView(root);
        refreshCount();
    }

    private void addChip(LinearLayout parent, String text, View.OnClickListener l) {
        TextView chip = Ui.chip(this, text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.dp(this, 6);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(l);
        parent.addView(chip);
    }

    private void load() {
        spinner.setVisibility(View.VISIBLE);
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
                            setupList();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            spinner.setVisibility(View.GONE);
                            Ui.toast(ChaptersActivity.this, "目录加载失败：" + e.getMessage());
                        }
                    });
                }
            }
        }, "fanqie-chapters").start();
    }

    private void setupList() {
        flat.clear();
        for (Models.Chapter c : book.allChapters()) flat.add(c);
        states.clear();
        for (Library.ChapterRow r : Library.get(this).chapters(book.id)) states.put(r.id, r.state);
        adapter.notifyDataSetChanged();
        refreshCount();
    }

    private void selectFirst(int n) {
        selected.clear();
        for (int i = 0; i < Math.min(n, flat.size()); i++) selected.add(flat.get(i).id);
        refreshCount();
        adapter.notifyDataSetChanged();
    }

    private void refreshCount() {
        if (countLabel == null) return;
        countLabel.setText("已选 " + selected.size() + " 章");
        boolean enabled = !selected.isEmpty();
        downloadBtn.setAlpha(enabled ? 1f : 0.4f);
        downloadBtn.setEnabled(enabled);
    }

    private void startDownload() {
        if (selected.isEmpty()) {
            Ui.toast(this, "请先选择章节");
            return;
        }
        List<Models.Chapter> picked = new ArrayList<>();
        for (Models.Chapter c : flat) if (selected.contains(c.id)) picked.add(c);
        String tid = DownloadController.createTask(this, book, picked, "txt");
        DownloadController.start(this, tid);
        startActivity(new Intent(this, DownloadActivity.class));
        finish();
    }

    private final class ChapterAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return flat.size();
        }

        @Override
        public Object getItem(int position) {
            return flat.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Models.Chapter c = flat.get(position);
            LinearLayout row = Ui.row(ChaptersActivity.this);
            row.setPadding(Ui.dp(ChaptersActivity.this, 8), Ui.dp(ChaptersActivity.this, 7),
                    Ui.dp(ChaptersActivity.this, 8), Ui.dp(ChaptersActivity.this, 7));
            row.setBackground(Ui.ripple(ChaptersActivity.this, Ui.round(ChaptersActivity.this,
                    Ui.color(ChaptersActivity.this, R.color.md_surface), 10)));

            TextView idx = Ui.text(ChaptersActivity.this, String.valueOf(position + 1), 9,
                    Ui.color(ChaptersActivity.this, R.color.md_on_surface_variant), false);
            idx.setGravity(Gravity.CENTER);
            idx.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(ChaptersActivity.this, 26),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(idx);

            TextView title = Ui.text(ChaptersActivity.this, c.title, 11,
                    Ui.color(ChaptersActivity.this, R.color.md_on_surface), false);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(title);

            Integer st = states.get(c.id);
            if (st != null && st == Library.READY) {
                TextView ok = Ui.text(ChaptersActivity.this, "✓", 11,
                        Ui.color(ChaptersActivity.this, R.color.md_success), true);
                ok.setPadding(0, 0, Ui.dp(ChaptersActivity.this, 2), 0);
                row.addView(ok);
            } else if (st != null && st == Library.SKIPPED) {
                TextView sk = Ui.chip(ChaptersActivity.this, "跳过");
                row.addView(sk);
            } else if (st != null && st == Library.FAILED) {
                TextView fa = Ui.chip(ChaptersActivity.this, "失败");
                fa.setTextColor(Ui.color(ChaptersActivity.this, R.color.md_error));
                row.addView(fa);
            }

            CheckBox box = new CheckBox(ChaptersActivity.this);
            box.setClickable(false);
            box.setFocusable(false);
            box.setButtonTintList(ColorStateList.valueOf(
                    Ui.color(ChaptersActivity.this, R.color.md_primary)));
            box.setChecked(selected.contains(c.id));
            box.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    Ui.dp(ChaptersActivity.this, 30), Ui.dp(ChaptersActivity.this, 30));
            blp.leftMargin = Ui.dp(ChaptersActivity.this, 4);
            box.setLayoutParams(blp);
            row.addView(box);
            return row;
        }
    }
}
