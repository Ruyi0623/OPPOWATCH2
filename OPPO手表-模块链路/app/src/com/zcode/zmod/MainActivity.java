package com.zcode.zmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 模块链路管理器：列出 /data/adb/modules 下的模块，切换启用/停用、
 * 标记移除、查看启动日志、从 /sdcard 安装模块 zip。
 *
 * 真正的挂载/脚本执行在开机阶段由 /system/bin/zmod（init 调用）完成；
 * 本应用通过自建 su 调 zmod CLI 读写状态。
 */
public class MainActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView summaryCount;
    private TextView safeChip;
    private LinearLayout list;

    private final List<Mod> mods = new ArrayList<Mod>();
    private boolean safeMode = false;
    private boolean loading = true;

    private static final class Mod {
        String id;
        String state;
        String name;
        String version;
        String author;
        String desc;

        boolean enabled() {
            return "enabled".equals(state);
        }

        boolean removed() {
            return "remove".equals(state);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAsync();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ---------------------------------------------------------------- UI

    private void buildUi() {
        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.color(this, R.color.md_surface));

        TextView refresh = Ui.iconButton(this, "↻", R.color.md_primary, 34, 16);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadAsync();
            }
        });
        page.addView(Ui.topBar(this, getString(R.string.title), refresh));

        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(dp(12), dp(0), dp(12), dp(8));
        page.addView(card, clp);

        LinearLayout row = Ui.row(this);
        LinearLayout left = Ui.column(this);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        left.addView(Ui.section(this, getString(R.string.summary_label)));

        LinearLayout countRow = Ui.row(this);
        summaryCount = Ui.text(this, "— / —", 18, Ui.color(this, R.color.md_on_surface), true);
        countRow.addView(summaryCount);
        TextView unit = Ui.text(this, "  " + getString(R.string.summary_unit), 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        countRow.addView(unit);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(-1, -2);
        crLp.topMargin = dp(3);
        left.addView(countRow, crLp);
        row.addView(left);

        safeChip = Ui.chip(this, "", false);
        safeChip.setMinWidth(dp(66));
        safeChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleSafe();
            }
        });
        row.addView(safeChip);
        card.addView(row);

        LinearLayout actions = Ui.row(this);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(9);
        card.addView(actions, alp);

        TextView logBtn = actionChip(getString(R.string.action_log));
        logBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLog();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1f);
        actions.addView(logBtn, blp);

        TextView installBtn = actionChip(getString(R.string.action_install));
        installBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseZip();
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        ilp.leftMargin = dp(6);
        actions.addView(installBtn, ilp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout scrollBody = Ui.column(this);
        scrollBody.setPadding(dp(12), dp(0), dp(12), dp(12));
        sv.addView(scrollBody, new ScrollView.LayoutParams(-1, -2));

        list = Ui.column(this);
        list.setBackground(Ui.round(this, Ui.color(this, R.color.md_surface_container), 18));
        list.setClipToOutline(true);
        scrollBody.addView(list, new LinearLayout.LayoutParams(-1, -2));

        setContentView(page);
        render();
    }

    private TextView actionChip(String label) {
        TextView t = Ui.chip(this, label, false);
        t.setMinHeight(dp(32));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        return t;
    }

    // ---------------------------------------------------------------- 数据

    private void loadAsync() {
        loading = true;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String out = execSu("/system/bin/zmod list --porcelain");
                final boolean safe;
                final List<Mod> found = new ArrayList<Mod>();
                boolean s = false;
                for (String line : out.split("\n")) {
                    if (line.isEmpty()) continue;
                    String[] f = line.split("\t", -1);
                    if (f.length < 2) continue;
                    if ("META".equals(f[0])) {
                        for (int i = 1; i < f.length; i++) {
                            if (f[i].startsWith("safe=")) s = "1".equals(f[i].substring(5));
                        }
                    } else if ("MOD".equals(f[0]) && f.length >= 8) {
                        Mod m = new Mod();
                        m.id = f[1];
                        m.state = f[2];
                        m.name = f[3];
                        m.version = f[4];
                        m.author = f[6];
                        m.desc = f[7];
                        found.add(m);
                    } else if ("BROKEN".equals(f[0]) && f.length >= 3) {
                        Mod m = new Mod();
                        m.id = f[1];
                        m.state = f[2];
                        m.name = f[1];
                        m.desc = "module.prop 缺失";
                        found.add(m);
                    }
                }
                safe = s;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        mods.clear();
                        mods.addAll(found);
                        safeMode = safe;
                        loading = false;
                        render();
                    }
                });
            }
        }, "zmod-load").start();
    }

    // ---------------------------------------------------------------- 渲染

    private void render() {
        if (list == null || summaryCount == null) return;

        int enabled = 0;
        for (Mod m : mods) if (m.enabled()) enabled++;

        summaryCount.setText(loading && mods.isEmpty()
                ? "— / —" : enabled + " / " + mods.size());

        safeChip.setText(getString(R.string.safe_label) + " "
                + getString(safeMode ? R.string.safe_on : R.string.safe_off));
        Ui.styleChip(this, safeChip, safeMode);

        list.removeAllViews();
        if (mods.isEmpty()) {
            addPlaceholder(getString(loading ? R.string.loading : R.string.empty));
            return;
        }

        for (int idx = 0; idx < mods.size(); idx++) {
            if (idx > 0) {
                View div = Ui.hairline(this);
                LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) div.getLayoutParams();
                dlp.leftMargin = dp(56);
                list.addView(div);
            }
            final Mod m = mods.get(idx);

            LinearLayout row = Ui.row(this);
            row.setPadding(dp(12), dp(8), dp(10), dp(8));
            row.setClickable(true);
            row.setBackground(Ui.rippleOnly(this));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (m.removed()) {
                        toast(getString(R.string.remove_msg));
                    } else {
                        toggleMod(m);
                    }
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmRemove(m);
                    return true;
                }
            });

            String first = initial(m.name);
            TextView mono = Ui.text(this, first, 13,
                    Ui.color(this, m.enabled() ? R.color.md_primary : R.color.md_on_surface_variant), true);
            mono.setGravity(Gravity.CENTER);
            mono.setSingleLine(true);
            mono.setBackground(Ui.round(this,
                    Ui.color(this, m.enabled() ? R.color.md_primary_container
                            : R.color.md_surface_container_high), 17));
            row.addView(mono, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout col = Ui.column(this);
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(0, -2, 1f);
            clp2.leftMargin = dp(10);
            row.addView(col, clp2);

            LinearLayout nameRow = Ui.row(this);
            TextView label = Ui.text(this, m.name, 11.5f,
                    Ui.color(this, R.color.md_on_surface), true);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            nameRow.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            col.addView(nameRow, new LinearLayout.LayoutParams(-1, -2));

            String meta = m.id;
            if (m.version != null && !m.version.isEmpty()) meta += " · v" + m.version;
            if (m.author != null && !m.author.isEmpty()) meta += " · " + m.author;
            TextView metaView = Ui.text(this, meta, 8.5f,
                    Ui.color(this, R.color.md_on_surface_variant), false);
            metaView.setSingleLine(true);
            metaView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(1);
            col.addView(metaView, mlp);

            if (m.desc != null && !m.desc.isEmpty()) {
                TextView desc = Ui.text(this, m.desc, 8.5f,
                        Ui.color(this, R.color.md_on_surface_variant), false);
                desc.setMaxLines(2);
                desc.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(-1, -2);
                dlp2.topMargin = dp(2);
                col.addView(desc, dlp2);
            }

            TextView state = Ui.chip(this, stateLabel(m), m.enabled());
            state.setClickable(false);
            state.setMinWidth(dp(46));
            state.setMinHeight(dp(29));
            state.setPadding(dp(8), dp(5), dp(8), dp(5));
            state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            state.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.leftMargin = dp(6);
            row.addView(state, slp);

            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private String stateLabel(Mod m) {
        if (m.removed()) return getString(R.string.state_remove);
        return getString(m.enabled() ? R.string.state_enabled : R.string.state_disabled);
    }

    private void addPlaceholder(String text) {
        TextView t = Ui.text(this, text, 10, Ui.color(this, R.color.md_on_surface_variant), false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(28), dp(12), dp(28));
        list.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    private static String initial(String label) {
        if (label == null || label.isEmpty()) return "?";
        int cp = label.codePointAt(0);
        if (Character.isLetter(cp)) cp = Character.toUpperCase(cp);
        return new String(Character.toChars(cp));
    }

    // ---------------------------------------------------------------- 操作

    private void toggleMod(final Mod m) {
        final boolean wasEnabled = m.enabled();
        m.state = wasEnabled ? "disabled" : "enabled";
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String cmd = "/system/bin/zmod " + (wasEnabled ? "disable " : "enable ") + shQuote(m.id);
                final String out = execSu(cmd);
                final boolean ok = wasEnabled ? out.contains("disabled") : out.contains("enabled");
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(ok ? getString(R.string.saved) + "，" + getString(R.string.reboot_hint)
                                : getString(R.string.failed));
                        if (!ok) loadAsync();
                    }
                });
            }
        }, "zmod-toggle").start();
    }

    private void confirmRemove(final Mod m) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.remove_title)
                .setMessage(R.string.remove_msg)
                .setPositiveButton(R.string.remove_ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final String out = execSu("/system/bin/zmod remove " + shQuote(m.id));
                                final boolean ok = out.contains("remove");
                                ui.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        toast(ok ? getString(R.string.saved) + "，" + getString(R.string.reboot_hint)
                                                : getString(R.string.failed));
                                        loadAsync();
                                    }
                                });
                            }
                        }, "zmod-remove").start();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void toggleSafe() {
        final boolean target = !safeMode;
        safeMode = target;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String out = execSu("/system/bin/zmod safe " + (target ? "on" : "off"));
                final boolean ok = out.contains("安全模式");
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(ok ? getString(R.string.safe_toggled) : getString(R.string.failed));
                        if (!ok) loadAsync();
                    }
                });
            }
        }, "zmod-safe").start();
    }

    private void showLog() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String out = execSu("tail -80 /data/adb/zmod/log/boot.log 2>/dev/null");
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        String text = out == null ? "" : out.trim();
                        if (text.isEmpty()) text = getString(R.string.log_empty);
                        showTextDialog(getString(R.string.log_title), text);
                    }
                });
            }
        }, "zmod-log").start();
    }

    private void showTextDialog(String title, String text) {
        ScrollView sv = new ScrollView(this);
        TextView tv = Ui.text(this, text, 8, Ui.color(this, R.color.md_on_surface), false);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        tv.setLineSpacing(dp(1), 1f);
        sv.addView(tv, new ScrollView.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void chooseZip() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String out = execSu("ls -1 /sdcard/zmod/*.zip /sdcard/Download/*.zip 2>/dev/null");
                final List<String> paths = new ArrayList<String>();
                for (String line : out.split("\n")) {
                    line = line.trim();
                    if (line.endsWith(".zip")) paths.add(line);
                }
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (paths.isEmpty()) {
                            toast(getString(R.string.install_empty));
                            return;
                        }
                        final String[] labels = new String[paths.size()];
                        for (int i = 0; i < paths.size(); i++) {
                            String p = paths.get(i);
                            int slash = p.lastIndexOf('/');
                            labels[i] = slash >= 0 ? p.substring(slash + 1) : p;
                        }
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(R.string.install_title)
                                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog, int which) {
                                        installZip(paths.get(which));
                                    }
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show();
                    }
                });
            }
        }, "zmod-scan").start();
    }

    private void installZip(final String path) {
        toast(getString(R.string.install_running));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String out = execSu("/system/bin/zmod install " + shQuote(path));
                final boolean ok = out.contains("installed ");
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (ok) {
                            toast(getString(R.string.saved) + "，" + getString(R.string.reboot_hint));
                        } else {
                            String first = out == null ? "" : out.trim();
                            int nl = first.indexOf('\n');
                            toast(getString(R.string.failed) + (first.isEmpty() ? "" : "：" + first.split("\n")[0]));
                        }
                        loadAsync();
                    }
                });
            }
        }, "zmod-install").start();
    }

    // ---------------------------------------------------------------- su

    private String execSu(String cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder("/system/bin/su", "-c", cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out = readAll(p.getInputStream());
            p.waitFor();
            return out;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String readAll(InputStream in) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String shQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}
