package com.zcode.fanqie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 任务列表：进行中 / 已暂停 / 已完成，可继续或删除。 */
public class TasksActivity extends ThemedActivity {
    private final List<Library.TaskRow> tasks = new ArrayList<>();
    private TaskAdapter adapter;
    private LinearLayout emptyBox;
    private ListView list;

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
        page.addView(Ui.topBar(this, "下载任务", true, null));

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 10));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new TaskAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= tasks.size()) return;
                Library.TaskRow t = tasks.get(position);
                if (t.active()) {
                    startActivity(new Intent(TasksActivity.this, DownloadActivity.class));
                } else {
                    Intent i = new Intent(TasksActivity.this, BookActivity.class);
                    i.putExtra("book_id", t.bookId);
                    startActivity(i);
                }
            }
        });
        page.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        emptyBox = Ui.empty(this, R.drawable.ic_list, "还没有下载任务");
        FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.gravity = Gravity.CENTER;
        emptyBox.setLayoutParams(eLp);
        root.addView(page);
        root.addView(emptyBox);
        setContentView(root);
    }

    private void refresh() {
        tasks.clear();
        tasks.addAll(Library.get(this).tasks());
        adapter.notifyDataSetChanged();
        emptyBox.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String stateLabel(Library.TaskRow t) {
        DownloadController.Snapshot s = DownloadController.snapshot();
        if (s.running && s.taskId.equals(t.id)) return "下载中";
        if (s.paused && s.taskId.equals(t.id) && !s.finished) return "已暂停";
        if (Library.TASK_RUNNING.equals(t.state)) return "下载中";
        if (Library.TASK_PAUSED.equals(t.state)) return "已暂停";
        if (Library.TASK_FINISHED.equals(t.state)) return "已完成";
        if (Library.TASK_ERROR.equals(t.state)) return "失败";
        return "等待中";
    }

    private void confirmDelete(final Library.TaskRow t) {
        new AlertDialog.Builder(this)
                .setTitle("删除任务")
                .setMessage("删除《" + t.title + "》的下载记录？已入库的章节会保留在书架。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        DownloadController.Snapshot s = DownloadController.snapshot();
                        if (s.running && s.taskId.equals(t.id)) {
                            DownloadController.cancel(TasksActivity.this);
                        }
                        Library.get(TasksActivity.this).deleteTask(t.id);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private final class TaskAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return tasks.size();
        }

        @Override
        public Object getItem(int position) {
            return tasks.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final Library.TaskRow t = tasks.get(position);
            LinearLayout wrap = Ui.column(TasksActivity.this);
            wrap.setPadding(0, 0, 0, Ui.dp(TasksActivity.this, 8));

            LinearLayout card = Ui.card(TasksActivity.this);
            card.setBackground(Ui.ripple(TasksActivity.this, Ui.round(TasksActivity.this,
                    Ui.color(TasksActivity.this, R.color.md_surface_container_low), 14)));

            TextView title = Ui.text(TasksActivity.this, t.title, 11,
                    Ui.color(TasksActivity.this, R.color.md_on_surface), true);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(title);

            String meta = stateLabel(t) + " · " + t.done + "/" + t.total + " 章"
                    + (t.skipped > 0 ? " · 跳过 " + t.skipped : "")
                    + (t.failed > 0 ? " · 失败 " + t.failed : "");
            TextView m = Ui.text(TasksActivity.this, meta, 9,
                    Ui.color(TasksActivity.this, R.color.md_on_surface_variant), false);
            card.addView(m);

            ProgressView pv = new ProgressView(TasksActivity.this,
                    Ui.color(TasksActivity.this, R.color.md_surface_container_highest),
                    Ui.color(TasksActivity.this, R.color.md_primary));
            LinearLayout.LayoutParams plp = Ui.lp(TasksActivity.this, -1, 4);
            plp.topMargin = Ui.dp(TasksActivity.this, 5);
            pv.setLayoutParams(plp);
            pv.setProgress(t.total > 0 ? (float) t.done / t.total : 0f);
            card.addView(pv);

            LinearLayout actions = Ui.row(TasksActivity.this);
            LinearLayout.LayoutParams al = Ui.lp(TasksActivity.this, -1, -2);
            al.topMargin = Ui.dp(TasksActivity.this, 6);
            actions.setLayoutParams(al);

            if (t.active()) {
                if (Library.TASK_PAUSED.equals(t.state)) {
                    TextView resume = Ui.textButton(TasksActivity.this, "继续");
                    resume.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            DownloadController.Snapshot s = DownloadController.snapshot();
                            if (s.paused && s.taskId.equals(t.id)) {
                                DownloadController.resume(TasksActivity.this);
                            } else {
                                DownloadController.start(TasksActivity.this, t.id);
                            }
                            startActivity(new Intent(TasksActivity.this, DownloadActivity.class));
                        }
                    });
                    actions.addView(resume);
                } else {
                    TextView pause = Ui.textButton(TasksActivity.this, "暂停");
                    pause.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            DownloadController.pause(TasksActivity.this);
                            refresh();
                        }
                    });
                    actions.addView(pause);
                }
                TextView stop = Ui.textButton(TasksActivity.this, "停止");
                stop.setTextColor(Ui.color(TasksActivity.this, R.color.md_error));
                stop.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        DownloadController.cancel(TasksActivity.this);
                        refresh();
                    }
                });
                actions.addView(stop);
            } else {
                if (!TextUtils.isEmpty(t.path)) {
                    TextView open = Ui.textButton(TasksActivity.this, "打开文件");
                    open.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivity(new Intent(TasksActivity.this, FilesActivity.class));
                        }
                    });
                    actions.addView(open);
                }
                TextView del = Ui.textButton(TasksActivity.this, "删除");
                del.setTextColor(Ui.color(TasksActivity.this, R.color.md_error));
                del.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmDelete(t);
                    }
                });
                actions.addView(del);
            }
            card.addView(actions);
            wrap.addView(card);
            return wrap;
        }
    }
}
