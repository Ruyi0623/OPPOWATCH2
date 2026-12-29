package com.zcode.sumgr;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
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
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Root 管理：列出第三方应用，点一下切换「允许 root」。
 *
 * 真实鉴权在守护进程侧（按内核给的 peer uid），这里只负责维护
 * /data/adb/zcodesu/policy 这个白名单文件。
 * 界面为手写的 Material 3 深色布局（摘要卡片 + 列表卡片，无 AndroidX）。
 */
public class MainActivity extends Activity {

    private static final String POLICY = "/data/adb/zcodesu/policy";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView summaryCount;

    private final List<App> apps = new ArrayList<App>();
    private final Set<Integer> allowed = new HashSet<Integer>();
    private final Object saveLock = new Object();
    private boolean loading = true;

    private static final class App {
        String label;
        String pkg;
        int uid;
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

        TextView note = Ui.text(this, getString(R.string.summary_note), 8.5f,
                Ui.color(this, R.color.md_on_surface_variant), false);
        note.setGravity(Gravity.END);
        row.addView(note);
        card.addView(row);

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

    // ---------------------------------------------------------------- 数据

    private void loadAsync() {
        loading = true;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String policy = readPolicy();
                final List<App> found = loadApps();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        apps.clear();
                        apps.addAll(found);
                        allowed.clear();
                        for (String line : policy.split("\n")) {
                            line = line.trim();
                            if (line.isEmpty() || line.startsWith("#")) continue;
                            try {
                                allowed.add(Integer.parseInt(line));
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        loading = false;
                        render();
                    }
                });
            }
        }, "sumgr-load").start();
    }

    private String readPolicy() {
        // 先直接读（第一次由管理器创建时是 0644），失败再走 su
        try {
            File f = new File(POLICY);
            if (f.canRead()) return readAll(new java.io.FileInputStream(f));
        } catch (Throwable ignored) {
        }
        try {
            return execSu("cat " + POLICY);
        } catch (Throwable t) {
            return "";
        }
    }

    private List<App> loadApps() {
        PackageManager pm = getPackageManager();
        List<App> out = new ArrayList<App>();
        List<ApplicationInfo> all = pm.getInstalledApplications(0);
        Set<String> self = new HashSet<String>();
        self.add(getPackageName());
        for (ApplicationInfo ai : all) {
            if (ai.uid < 10000) continue;
            if (self.contains(ai.packageName)) continue;
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) continue;
            App a = new App();
            a.pkg = ai.packageName;
            a.uid = ai.uid;
            CharSequence cs = pm.getApplicationLabel(ai);
            a.label = cs == null ? ai.packageName : cs.toString();
            out.add(a);
        }
        Collections.sort(out, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    // ---------------------------------------------------------------- 渲染

    private void render() {
        if (summaryCount == null || list == null) return;

        int count = 0;
        for (App a : apps) if (allowed.contains(a.uid)) count++;
        summaryCount.setText(loading && apps.isEmpty()
                ? "— / —" : count + " / " + apps.size());

        list.removeAllViews();

        if (apps.isEmpty()) {
            if (loading) {
                addPlaceholder(getString(R.string.loading));
            } else {
                addPlaceholder(getString(R.string.empty));
            }
            return;
        }

        // 已允许的排在最上面，其余按名称排
        List<App> ordered = new ArrayList<App>(apps);
        Collections.sort(ordered, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                boolean aa = allowed.contains(a.uid);
                boolean bb = allowed.contains(b.uid);
                if (aa != bb) return aa ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });

        for (int idx = 0; idx < ordered.size(); idx++) {
            if (idx > 0) {
                View div = Ui.hairline(this);
                LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) div.getLayoutParams();
                dlp.leftMargin = dp(56);
                list.addView(div);
            }
            final App a = ordered.get(idx);
            final boolean ok = allowed.contains(a.uid);

            LinearLayout row = Ui.row(this);
            row.setPadding(dp(12), dp(8), dp(10), dp(8));
            row.setClickable(true);
            row.setBackground(Ui.rippleOnly(this));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggle(a);
                }
            });

            String first = initial(a.label);
            TextView mono = Ui.text(this, first, 13,
                    Ui.color(this, ok ? R.color.md_primary : R.color.md_on_surface_variant), true);
            mono.setGravity(Gravity.CENTER);
            mono.setSingleLine(true);
            mono.setBackground(Ui.round(this,
                    Ui.color(this, ok ? R.color.md_primary_container
                            : R.color.md_surface_container_high), 17));
            row.addView(mono, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout col = Ui.column(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            clp.leftMargin = dp(10);
            row.addView(col, clp);

            LinearLayout nameRow = Ui.row(this);
            TextView label = Ui.text(this, a.label, 11.5f,
                    Ui.color(this, R.color.md_on_surface), true);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            nameRow.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView uid = Ui.text(this, String.valueOf(a.uid), 8,
                    Ui.color(this, R.color.md_on_surface_variant), false);
            uid.setSingleLine(true);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-2, -2);
            ulp.leftMargin = dp(6);
            nameRow.addView(uid, ulp);
            col.addView(nameRow, new LinearLayout.LayoutParams(-1, -2));

            TextView pkg = Ui.text(this, a.pkg, 8.5f,
                    Ui.color(this, R.color.md_on_surface_variant), false);
            pkg.setSingleLine(true);
            pkg.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
            plp.topMargin = dp(1);
            col.addView(pkg, plp);

            TextView state = Ui.chip(this, ok ? getString(R.string.allow) : getString(R.string.deny), ok);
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

    private void toggle(final App a) {
        if (allowed.contains(a.uid)) {
            allowed.remove(a.uid);
        } else {
            allowed.add(a.uid);
        }
        render();
        final List<Integer> snapshot = new ArrayList<Integer>(allowed);
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok;
                synchronized (saveLock) {
                    ok = savePolicy(snapshot);
                }
                final boolean saved = ok;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(saved ? getString(R.string.saved) : getString(R.string.failed));
                        if (!saved) loadAsync();
                    }
                });
            }
        }, "sumgr-save").start();
    }

    private boolean savePolicy(List<Integer> uids) {
        StringBuilder sb = new StringBuilder();
        sb.append("# zcodesu allow list — managed by com.zcode.sumgr\n");
        List<Integer> sorted = new ArrayList<Integer>(uids);
        Collections.sort(sorted);
        for (Integer uid : sorted) sb.append(uid).append('\n');

        File tmp = new File(getFilesDir(), "policy");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(sb.toString().getBytes("UTF-8"));
            out.close();
        } catch (Throwable t) {
            return false;
        }
        String cmd = "mkdir -p /data/adb/zcodesu; cp " + tmp.getAbsolutePath() + " " + POLICY
                + " && chown root:root " + POLICY + " && chmod 644 " + POLICY
                + " && echo ZCODE_POLICY_OK";
        try {
            String out = execSu(cmd);
            return out != null && out.contains("ZCODE_POLICY_OK");
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- su

    private String execSu(String cmd) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("/system/bin/su", "-c", cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String out = readAll(p.getInputStream());
        p.waitFor();
        return out;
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

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}
