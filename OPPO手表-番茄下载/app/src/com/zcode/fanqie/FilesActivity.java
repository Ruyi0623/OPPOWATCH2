package com.zcode.fanqie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 已下载 TXT 文件列表：预览 / 复制路径 / 删除。 */
public class FilesActivity extends ThemedActivity {
    private final List<File> files = new ArrayList<>();
    private FileAdapter adapter;
    private LinearLayout emptyBox;
    private FrameLayout content;
    private TextView pathHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView refresh = Ui.iconButton(this, R.drawable.ic_refresh,
                Ui.color(this, R.color.md_on_surface));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        page.addView(Ui.topBar(this, "已下载", true, refresh));

        pathHint = Ui.text(this, Store.outputDir(this).getAbsolutePath(), 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        pathHint.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 6));
        pathHint.setSingleLine(true);
        pathHint.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        page.addView(pathHint);

        content = new FrameLayout(this);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 10));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new FileAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < files.size()) showActions(files.get(position));
            }
        });
        content.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emptyBox = Ui.empty(this, R.drawable.ic_folder, "还没有下载的文件");
        FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.gravity = Gravity.CENTER;
        emptyBox.setLayoutParams(eLp);
        content.addView(emptyBox);
        page.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(page);
        setContentView(root);
    }

    private void refresh() {
        files.clear();
        File dir = Store.outputDir(this);
        File[] arr = dir.listFiles();
        if (arr != null) {
            for (File f : arr) {
                String n = f.getName().toLowerCase(Locale.US);
                if (f.isFile() && (n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".epub"))) {
                    files.add(f);
                }
            }
            files.sort(new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });
        }
        adapter.notifyDataSetChanged();
        emptyBox.setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
        pathHint.setText(dir.getAbsolutePath());
    }

    private void showActions(final File f) {
        String[] items = {"预览", "复制路径", "删除"};
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) preview(f);
                        else if (which == 1) copyPath(f);
                        else confirmDelete(f);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void preview(File f) {
        String text;
        try {
            text = readHead(f, 24000);
        } catch (Exception e) {
            Ui.toast(this, "读取失败");
            return;
        }
        ScrollView sv = new ScrollView(this);
        TextView tv = Ui.text(this, text, 10,
                Ui.color(this, R.color.md_on_surface), false);
        tv.setTypeface(Typeface.SANS_SERIF);
        tv.setTextIsSelectable(true);
        tv.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 8));
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setView(sv)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void copyPath(final File f) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("path", f.getAbsolutePath()));
        Ui.toast(this, "路径已复制");
    }

    private void confirmDelete(final File f) {
        new AlertDialog.Builder(this)
                .setTitle("删除文件")
                .setMessage("确定删除《" + f.getName() + "》？")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (f.delete()) {
                            Ui.toast(FilesActivity.this, "已删除");
                            refresh();
                        } else {
                            Ui.toast(FilesActivity.this, "删除失败");
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static String readHead(File f, int maxChars) throws Exception {
        FileInputStream in = new FileInputStream(f);
        InputStreamReader r = new InputStreamReader(in, "UTF-8");
        char[] buf = new char[Math.min(maxChars, 8192)];
        StringBuilder sb = new StringBuilder();
        int n;
        while (sb.length() < maxChars && (n = r.read(buf)) > 0) {
            sb.append(buf, 0, n);
        }
        r.close();
        if (sb.length() >= maxChars) sb.append("\n\n……（预览已截断）");
        return sb.toString();
    }

    private final class FileAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return files.size();
        }

        @Override
        public Object getItem(int position) {
            return files.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            File f = files.get(position);
            LinearLayout wrap = Ui.column(FilesActivity.this);
            wrap.setPadding(0, 0, 0, Ui.dp(FilesActivity.this, 8));

            LinearLayout card = Ui.card(FilesActivity.this);
            card.setBackground(Ui.ripple(FilesActivity.this, Ui.round(FilesActivity.this,
                    Ui.color(FilesActivity.this, R.color.md_surface_container_low), 14)));

            LinearLayout line = Ui.row(FilesActivity.this);
            LinearLayout texts = Ui.column(FilesActivity.this);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String name = f.getName().replaceAll("\\.(txt|md|epub)$", "");
            TextView title = Ui.text(FilesActivity.this, name, 11,
                    Ui.color(FilesActivity.this, R.color.md_on_surface), true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);

            String date = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                    .format(new Date(f.lastModified()));
            TextView meta = Ui.text(FilesActivity.this,
                    Ui.sizeLabel(f.length()) + " · " + date, 9,
                    Ui.color(FilesActivity.this, R.color.md_on_surface_variant), false);
            texts.addView(meta);
            line.addView(texts);
            line.addView(Ui.icon(FilesActivity.this, R.drawable.ic_chevron,
                    Ui.color(FilesActivity.this, R.color.md_on_surface_variant), 18));
            card.addView(line);
            wrap.addView(card);
            return wrap;
        }
    }
}
