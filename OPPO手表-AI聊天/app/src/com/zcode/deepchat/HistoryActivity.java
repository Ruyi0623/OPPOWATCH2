package com.zcode.deepchat;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 历史会话列表：点开继续聊，垃圾桶删除。 */
public class HistoryActivity extends ThemedActivity {
    private ChatDb db;
    private LinearLayout listBox;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = ChatDb.get(this);
        buildUi();
        reload();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void buildUi() {
        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(surface);

        LinearLayout right = Ui.row(this);
        ImageView plus = Ui.iconButton(this, R.drawable.ic_plus, variant);
        plus.setContentDescription(getString(R.string.new_chat));
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent data = new Intent();
                data.putExtra("conv_id", -1L);
                setResult(RESULT_OK, data);
                finish();
            }
        });
        right.addView(plus);
        page.addView(Ui.topBar(this, getString(R.string.history_title), true, right));

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        listBox = Ui.column(this);
        listBox.setPadding(0, dp(2), 0, dp(14));
        scroll.addView(listBox, new ViewGroup.LayoutParams(-1, -2));

        setContentView(page);
    }

    private void reload() {
        listBox.removeAllViews();
        List<ChatDb.Conv> list = db.conversations();
        if (list.isEmpty()) {
            LinearLayout empty = Ui.empty(this, R.drawable.ic_chat,
                    getString(R.string.history_empty));
            LinearLayout.LayoutParams elp = Ui.lp(this, -1, -2);
            elp.topMargin = dp(36);
            listBox.addView(empty, elp);

            TextView sub = Ui.text(this, getString(R.string.history_empty_sub), 9,
                    Ui.color(this, R.color.md_outline), false);
            sub.setGravity(Gravity.CENTER);
            listBox.addView(sub);
            return;
        }

        TextView count = Ui.text(this, list.size() + " 段对话", 8.5f,
                Ui.color(this, R.color.md_outline), false);
        count.setGravity(Gravity.END);
        count.setPadding(0, dp(4), dp(12), dp(4));
        listBox.addView(count);

        for (int i = 0; i < list.size(); i++) {
            listBox.addView(convRow(list.get(i)));
        }

        TextView hint = Ui.text(this, "长按记录可删除", 8f,
                Ui.color(this, R.color.md_outline), false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = Ui.lp(this, -1, -2);
        hlp.topMargin = dp(8);
        listBox.addView(hint, hlp);
    }

    private LinearLayout convRow(final ChatDb.Conv conv) {
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);

        LinearLayout row = Ui.column(this);
        row.setPadding(dp(18), dp(7), dp(10), dp(8));
        row.setBackground(Ui.ripple(this, Ui.timelineRule(this)));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent data = new Intent();
                data.putExtra("conv_id", conv.id);
                setResult(RESULT_OK, data);
                finish();
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmDelete(conv);
                return true;
            }
        });

        LinearLayout head = Ui.row(this);
        String title = conv.title == null || conv.title.trim().isEmpty()
                ? getString(R.string.new_chat) : conv.title;
        TextView t = Ui.text(this, title, 11.5f, onSurface, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView time = Ui.text(this, timeLabel(conv.updatedAt), 8.5f,
                Ui.color(this, R.color.md_outline), false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = dp(6);
        head.addView(time, tlp);
        row.addView(head);

        if (conv.preview != null && !conv.preview.isEmpty()) {
            TextView p = Ui.text(this, conv.preview, 9.5f, variant, false);
            p.setSingleLine(true);
            p.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams plp = Ui.lp(this, -1, -2);
            plp.topMargin = dp(1);
            row.addView(p, plp);
        }
        return row;
    }

    private void confirmDelete(final ChatDb.Conv conv) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.confirm_delete_chat))
                .setNegativeButton(getString(R.string.cancel), null)
                .setPositiveButton(getString(R.string.delete),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                db.deleteConversation(conv.id);
                                Ui.toast(HistoryActivity.this,
                                        getString(R.string.deleted));
                                reload();
                            }
                        })
                .show();
    }

    private String timeLabel(long time) {
        if (time <= 0) return "";
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(time);

        boolean sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR);
        boolean sameDay = sameYear && now.get(Calendar.DAY_OF_YEAR)
                == then.get(Calendar.DAY_OF_YEAR);
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
        if (sameDay) return "今天 " + hm.format(new Date(time));

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (sameYear && yesterday.get(Calendar.DAY_OF_YEAR)
                == then.get(Calendar.DAY_OF_YEAR)) {
            return "昨天 " + hm.format(new Date(time));
        }
        SimpleDateFormat md = new SimpleDateFormat(sameYear ? "MM-dd" : "yyyy-MM-dd",
                Locale.US);
        return md.format(new Date(time));
    }
}
