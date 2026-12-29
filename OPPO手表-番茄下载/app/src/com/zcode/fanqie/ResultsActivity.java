package com.zcode.fanqie;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 搜索结果列表。 */
public class ResultsActivity extends ThemedActivity {
    private final List<Models.SearchResult> data = new ArrayList<>();
    private String query = "";
    private int offset;
    private boolean hasMore;
    private boolean loading;

    private ListView list;
    private ResultAdapter adapter;
    private ProgressBar spinner;
    private LinearLayout errorBox;
    private TextView header;
    private View footer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        query = getIntent().getStringExtra("query");
        if (query == null) query = "";
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));
        buildUi();
        load(true);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(Ui.topBar(this, "搜索结果", true, null));

        header = Ui.text(this, "“" + query + "”", 10,
                Ui.color(this, R.color.md_on_surface_variant), false);
        header.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 6));
        header.setSingleLine(true);
        header.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.addView(header);

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 10));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new ResultAdapter();
        footer = buildFooter();
        list.addFooterView(footer, null, false);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= data.size()) return;
                Models.SearchResult r = data.get(position);
                Intent i = new Intent(ResultsActivity.this, BookActivity.class);
                i.putExtra("book_id", r.id);
                startActivity(i);
            }
        });
        page.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(page);

        spinner = Ui.spinner(this);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        sp.gravity = Gravity.CENTER;
        spinner.setLayoutParams(sp);
        root.addView(spinner);

        errorBox = Ui.column(this);
        errorBox.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams eb = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eb.gravity = Gravity.CENTER;
        errorBox.setLayoutParams(eb);
        TextView err = Ui.text(this, "加载失败，请检查网络", 11,
                Ui.color(this, R.color.md_on_surface_variant), false);
        errorBox.addView(err);
        TextView retry = Ui.tonalButton(this, "重试");
        LinearLayout.LayoutParams rp = Ui.lp(this, 100, -2);
        rp.topMargin = Ui.dp(this, 8);
        retry.setLayoutParams(rp);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(true);
            }
        });
        errorBox.addView(retry);
        errorBox.setVisibility(View.GONE);
        root.addView(errorBox);

        setContentView(root);
    }

    private View buildFooter() {
        LinearLayout wrap = Ui.column(this);
        wrap.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        final TextView more = Ui.tonalButton(this, "加载更多");
        more.setLayoutParams(Ui.lp(this, -1, -2));
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(false);
            }
        });
        wrap.addView(more);
        wrap.setVisibility(View.GONE);
        return wrap;
    }

    private void load(final boolean reset) {
        if (loading) return;
        loading = true;
        if (reset) {
            offset = 0;
            hasMore = false;
            data.clear();
            adapter.notifyDataSetChanged();
            errorBox.setVisibility(View.GONE);
        }
        if (data.isEmpty()) spinner.setVisibility(View.VISIBLE);
        footer.setVisibility(View.GONE);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final Models.SearchPage page = Api.search(query, offset);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            spinner.setVisibility(View.GONE);
                            if (reset) data.clear();
                            data.addAll(page.items);
                            hasMore = page.hasMore;
                            offset = page.nextOffset;
                            adapter.notifyDataSetChanged();
                            header.setText("“" + query + "” · " + data.size() + " 本");
                            footer.setVisibility(hasMore && !data.isEmpty() ? View.VISIBLE : View.GONE);
                            if (data.isEmpty()) {
                                errorBox.setVisibility(View.VISIBLE);
                                errorBox.removeAllViews();
                                errorBox.addView(Ui.empty(ResultsActivity.this,
                                        R.drawable.ic_search, "没有找到相关书籍"));
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            spinner.setVisibility(View.GONE);
                            if (data.isEmpty()) errorBox.setVisibility(View.VISIBLE);
                            else Ui.toast(ResultsActivity.this, "加载更多失败");
                        }
                    });
                }
            }
        }, "fanqie-search").start();
    }

    private final class ResultAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int position) {
            return data.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Models.SearchResult r = data.get(position);
            LinearLayout wrap = Ui.column(ResultsActivity.this);
            wrap.setPadding(0, 0, 0, Ui.dp(ResultsActivity.this, 8));

            LinearLayout card = Ui.card(ResultsActivity.this);
            card.setBackground(Ui.ripple(ResultsActivity.this, Ui.round(ResultsActivity.this,
                    Ui.color(ResultsActivity.this, R.color.md_surface_container_low), 14)));

            TextView title = Ui.text(ResultsActivity.this, r.title, 12,
                    Ui.color(ResultsActivity.this, R.color.md_on_surface), true);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(title);

            LinearLayout metaRow = Ui.row(ResultsActivity.this);
            LinearLayout.LayoutParams mrLp = Ui.lp(ResultsActivity.this, -1, -2);
            mrLp.topMargin = Ui.dp(ResultsActivity.this, 3);
            metaRow.setLayoutParams(mrLp);

            String metaText = (r.author == null || r.author.isEmpty()) ? "" : r.author;
            TextView author = Ui.text(ResultsActivity.this, metaText, 9,
                    Ui.color(ResultsActivity.this, R.color.md_on_surface_variant), false);
            author.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            author.setSingleLine(true);
            author.setEllipsize(android.text.TextUtils.TruncateAt.END);
            metaRow.addView(author);

            if (r.category != null && !r.category.isEmpty()) {
                TextView chip = Ui.chip(ResultsActivity.this, r.category);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.leftMargin = Ui.dp(ResultsActivity.this, 4);
                chip.setLayoutParams(clp);
                metaRow.addView(chip);
            }
            TextView status = Ui.chip(ResultsActivity.this,
                    r.status == null || r.status.isEmpty() ? "连载" : r.status);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = Ui.dp(ResultsActivity.this, 4);
            status.setLayoutParams(slp);
            metaRow.addView(status);
            card.addView(metaRow);

            if (r.abstractText != null && !r.abstractText.isEmpty()) {
                TextView abs = Ui.text(ResultsActivity.this,
                        r.abstractText.replace('\n', ' '), 9,
                        Ui.color(ResultsActivity.this, R.color.md_on_surface_variant), false);
                abs.setMaxLines(2);
                abs.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams alp = Ui.lp(ResultsActivity.this, -1, -2);
                alp.topMargin = Ui.dp(ResultsActivity.this, 4);
                abs.setLayoutParams(alp);
                card.addView(abs);
            }
            wrap.addView(card);
            return wrap;
        }
    }
}
