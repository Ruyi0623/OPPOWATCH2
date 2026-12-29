package com.zcode.powerctl;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 手表端手动调度：档位 + 核心/频率/调频器/亮度/无线电。
 *
 * 所有写操作都走 /system/bin/su（需要在 Root 管理里允许本应用）；
 * 读操作直接读 sysfs / settings，不经过 su，所以刷新很快。
 * 界面为手写的 Material 3 深色布局（卡片 + filter chip + tonal button，无 AndroidX）。
 */
public class MainActivity extends Activity {

    private static final String CPU = "/sys/devices/system/cpu";
    private static final String[] GOVERNORS = {"schedutil", "powersave", "performance", "ondemand", "conservative"};
    private static final int[] TIMEOUTS = {15000, 30000, 60000, 300000, 1800000};
    private static final String[] TIMEOUT_LABELS = {"15 秒", "30 秒", "1 分钟", "5 分钟", "30 分钟"};

    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout content;
    private TextView statusFreq;
    private TextView statusMeta;
    private TextView statusRange;
    private TextView batteryChip;
    private TextView tempChip;

    private final List<Integer> freqs = new ArrayList<Integer>();
    private boolean[] online = new boolean[4];
    private String governor = "";
    private int maxFreq = 0;
    private int minFreq = 0;
    private int curFreq = 0;
    private int brightness = 0;
    private int timeout = 0;
    private int activeProfile = -1;

    private final List<TextView> profileChips = new ArrayList<TextView>();
    private final List<TextView> coreChips = new ArrayList<TextView>();
    private TextView maxFreqText;
    private TextView minFreqText;
    private TextView govText;
    private TextView brightnessText;
    private TextView timeoutText;
    private TextView wifiChip;
    private TextView btChip;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        refresh();
        // 刚启动时系统会做交互 boost（min=max=最高频），一秒后回落到真实策略
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 2500);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 2500);
    }

    // ---------------------------------------------------------------- 布局

    private void buildUi() {
        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.color(this, R.color.md_surface));

        TextView refresh = Ui.iconButton(this, "↻", R.color.md_primary, 34, 16);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        page.addView(Ui.topBar(this, getString(R.string.title), refresh));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        content = Ui.column(this);
        content.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 12), Ui.dp(this, 16));
        sv.addView(content, new ScrollView.LayoutParams(-1, -2));

        buildStatus();
        buildProfiles();
        buildCores();
        buildFreq();
        buildScreen();
        buildRadio();

        setContentView(page);
    }

    private void addCard(LinearLayout card) {
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2);
        lp.topMargin = Ui.dp(this, 8);
        content.addView(card, lp);
    }

    private void buildStatus() {
        LinearLayout card = Ui.card(this);
        LinearLayout top = Ui.row(this);

        LinearLayout left = Ui.column(this);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        left.addView(Ui.section(this, getString(R.string.current_freq)));

        statusFreq = Ui.text(this, "—", 26, Ui.color(this, R.color.md_on_surface), true);
        LinearLayout.LayoutParams fLp = Ui.lp(this, -1, -2);
        fLp.topMargin = Ui.dp(this, 4);
        left.addView(statusFreq, fLp);

        statusMeta = Ui.text(this, "—", 10, Ui.color(this, R.color.md_on_surface_variant), false);
        LinearLayout.LayoutParams mLp = Ui.lp(this, -1, -2);
        mLp.topMargin = Ui.dp(this, 2);
        left.addView(statusMeta, mLp);
        top.addView(left);

        LinearLayout right = Ui.column(this);
        right.setGravity(Gravity.END);
        right.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        batteryChip = Ui.labelChip(this, "电量 —");
        right.addView(batteryChip, new LinearLayout.LayoutParams(-2, -2));
        tempChip = Ui.labelChip(this, "—℃");
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-2, -2);
        tLp.topMargin = Ui.dp(this, 5);
        right.addView(tempChip, tLp);
        top.addView(right, new LinearLayout.LayoutParams(-2, -2));
        card.addView(top);

        statusRange = Ui.text(this, "—", 8.5f, Ui.color(this, R.color.md_on_surface_variant), false);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 8);
        card.addView(statusRange, rLp);
        addCard(card);
    }

    private void buildProfiles() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.section(this, getString(R.string.profile)));

        LinearLayout r = Ui.row(this);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 7);
        r.setLayoutParams(rLp);
        String[] labels = {"流畅", "均衡", "极致", "狂飙", "恢复"};
        profileChips.clear();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = Ui.chip(this, labels[i], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(this, 4);
            r.addView(t, lp);
            profileChips.add(t);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeProfile = idx;
                    renderProfileChips();
                    applyProfile(idx);
                }
            });
        }
        card.addView(r);
        addCard(card);
    }

    private void renderProfileChips() {
        for (int i = 0; i < profileChips.size(); i++) {
            Ui.styleChip(this, profileChips.get(i), i == activeProfile);
        }
    }

    private void clearProfileSelection() {
        if (activeProfile == -1) return;
        activeProfile = -1;
        renderProfileChips();
    }

    private void buildCores() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.section(this, getString(R.string.cores)));

        LinearLayout r = Ui.row(this);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 7);
        r.setLayoutParams(rLp);
        coreChips.clear();
        for (int i = 0; i < 4; i++) {
            final int core = i;
            final TextView t = Ui.chip(this, "CPU" + i, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(this, 4);
            r.addView(t, lp);
            coreChips.add(t);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (core == 0) {
                        toast("CPU0 不能离线");
                        return;
                    }
                    boolean on = !online[core];
                    online[core] = on;
                    Ui.styleChip(MainActivity.this, t, on);
                    clearProfileSelection();
                    run("echo " + (on ? 1 : 0) + " > " + CPU + "/cpu" + core + "/online");
                }
            });
        }
        card.addView(r);
        addCard(card);
    }

    private void buildFreq() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.section(this, getString(R.string.freq)));
        card.addView(stepperRow(getString(R.string.max), true));
        card.addView(stepperRow(getString(R.string.min), false));

        LinearLayout govRow = Ui.row(this);
        LinearLayout.LayoutParams gLp = Ui.lp(this, -1, -2);
        gLp.topMargin = Ui.dp(this, 8);
        govRow.setLayoutParams(gLp);
        govRow.addView(Ui.text(this, getString(R.string.governor), 10.5f,
                        Ui.color(this, R.color.md_on_surface), false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        govText = Ui.tonalButton(this, "—  ›");
        govText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = 0;
                for (int i = 0; i < GOVERNORS.length; i++) {
                    if (GOVERNORS[i].equals(governor)) {
                        next = (i + 1) % GOVERNORS.length;
                        break;
                    }
                }
                String g = GOVERNORS[next];
                governor = g;
                govText.setText(g + "  ›");
                clearProfileSelection();
                StringBuilder sb = new StringBuilder();
                for (int c = 0; c < 4; c++) {
                    sb.append("echo ").append(g).append(" > ").append(CPU)
                            .append("/cpu").append(c).append("/cpufreq/scaling_governor 2>/dev/null; ");
                }
                run(sb.toString());
            }
        });
        govRow.addView(govText);
        card.addView(govRow);
        addCard(card);
    }

    private LinearLayout stepperRow(String label, final boolean isMax) {
        LinearLayout r = Ui.row(this);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 8);
        r.setLayoutParams(rLp);
        r.addView(Ui.text(this, label, 10.5f, Ui.color(this, R.color.md_on_surface), false),
                new LinearLayout.LayoutParams(0, -2, 1f));

        TextView minus = Ui.iconButton(this, "−", R.color.md_primary, 32, 16);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stepFreq(isMax, -1);
            }
        });
        r.addView(minus);

        TextView value = Ui.text(this, "—", 11.5f, Ui.color(this, R.color.md_on_surface), true);
        value.setGravity(Gravity.CENTER);
        value.setSingleLine(true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(Ui.dp(this, 86), -2);
        vlp.leftMargin = Ui.dp(this, 4);
        vlp.rightMargin = Ui.dp(this, 4);
        r.addView(value, vlp);

        TextView plus = Ui.iconButton(this, "+", R.color.md_primary, 32, 16);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stepFreq(isMax, 1);
            }
        });
        r.addView(plus);

        if (isMax) maxFreqText = value;
        else minFreqText = value;
        return r;
    }

    private void buildScreen() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.section(this, getString(R.string.screen)));

        LinearLayout b = Ui.row(this);
        LinearLayout.LayoutParams bLp = Ui.lp(this, -1, -2);
        bLp.topMargin = Ui.dp(this, 8);
        b.setLayoutParams(bLp);
        b.addView(Ui.text(this, getString(R.string.brightness), 10.5f,
                        Ui.color(this, R.color.md_on_surface), false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView minus = Ui.iconButton(this, "−", R.color.md_primary, 32, 16);
        minus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setBrightness(brightness - 12);
            }
        });
        b.addView(minus);
        brightnessText = Ui.text(this, "—", 11.5f, Ui.color(this, R.color.md_on_surface), true);
        brightnessText.setGravity(Gravity.CENTER);
        brightnessText.setSingleLine(true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 62), -2);
        blp.leftMargin = Ui.dp(this, 4);
        blp.rightMargin = Ui.dp(this, 4);
        b.addView(brightnessText, blp);
        TextView plus = Ui.iconButton(this, "+", R.color.md_primary, 32, 16);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setBrightness(brightness + 12);
            }
        });
        b.addView(plus);
        card.addView(b);

        LinearLayout t = Ui.row(this);
        LinearLayout.LayoutParams tLp = Ui.lp(this, -1, -2);
        tLp.topMargin = Ui.dp(this, 8);
        t.setLayoutParams(tLp);
        t.addView(Ui.text(this, getString(R.string.timeout), 10.5f,
                        Ui.color(this, R.color.md_on_surface), false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        timeoutText = Ui.tonalButton(this, "—  ›");
        timeoutText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = 0;
                for (int i = 0; i < TIMEOUTS.length; i++) {
                    if (TIMEOUTS[i] == timeout) {
                        next = (i + 1) % TIMEOUTS.length;
                        break;
                    }
                }
                timeout = TIMEOUTS[next];
                timeoutText.setText(TIMEOUT_LABELS[next] + "  ›");
                run("settings put system screen_off_timeout " + timeout);
            }
        });
        t.addView(timeoutText);
        card.addView(t);
        addCard(card);
    }

    private void buildRadio() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.section(this, getString(R.string.radio)));

        LinearLayout r = Ui.row(this);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 7);
        r.setLayoutParams(rLp);

        wifiChip = Ui.chip(this, getString(R.string.wifi) + " —", false);
        wifiChip.setMinHeight(Ui.dp(this, 37));
        wifiChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = !wifiOn();
                wifiChip.setText(getString(R.string.wifi) + " " + (on ? getString(R.string.on) : getString(R.string.off)));
                Ui.styleChip(MainActivity.this, wifiChip, on);
                run("svc wifi " + (on ? "enable" : "disable"));
            }
        });
        r.addView(wifiChip, new LinearLayout.LayoutParams(0, -2, 1f));

        btChip = Ui.chip(this, getString(R.string.bt) + " —", false);
        btChip.setMinHeight(Ui.dp(this, 37));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1f);
        blp.leftMargin = Ui.dp(this, 5);
        btChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = !btOn();
                btChip.setText(getString(R.string.bt) + " " + (on ? getString(R.string.on) : getString(R.string.off)));
                Ui.styleChip(MainActivity.this, btChip, on);
                run("svc bluetooth " + (on ? "enable" : "disable"));
            }
        });
        r.addView(btChip, blp);
        card.addView(r);
        addCard(card);
    }

    // ---------------------------------------------------------------- 动作

    private void applyProfile(int idx) {
        String cmd;
        switch (idx) {
            case 0: // 流畅
                cmd = cores(4) + gov("schedutil") + range(960000, 1497600);
                break;
            case 1: // 均衡
                cmd = cores(4) + gov("schedutil") + range(960000, 1305600);
                break;
            case 2: // 极致：只留 CPU0，锁 960MHz
                cmd = gov("powersave") + fix(960000);
                break;
            case 3: // 狂飙
                cmd = cores(4) + gov("schedutil") + range(960000, 2016000);
                break;
            default: // 恢复
                cmd = cores(4) + gov("schedutil") + range(960000, 2016000);
                break;
        }
        if (idx == 2) {
            cmd += "echo 0 > " + CPU + "/cpu3/online 2>/dev/null; "
                    + "echo 0 > " + CPU + "/cpu2/online 2>/dev/null; "
                    + "echo 0 > " + CPU + "/cpu1/online 2>/dev/null; ";
        }
        run(cmd);
    }

    private String cores(int n) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < 4; c++) {
            sb.append("echo 1 > ").append(CPU)
                    .append("/cpu").append(c).append("/online 2>/dev/null; ");
        }
        return sb.toString();
    }

    private String gov(String g) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < 4; c++) {
            sb.append("echo ").append(g).append(" > ").append(CPU).append("/cpu")
                    .append(c).append("/cpufreq/scaling_governor 2>/dev/null; ");
        }
        return sb.toString();
    }

    private String range(int min, int max) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < 4; c++) {
            String p = CPU + "/cpu" + c + "/cpufreq/";
            sb.append("echo ").append(max).append(" > ").append(p).append("scaling_max_freq 2>/dev/null; ");
            sb.append("echo ").append(min).append(" > ").append(p).append("scaling_min_freq 2>/dev/null; ");
        }
        return sb.toString();
    }

    private String fix(int f) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < 4; c++) {
            String p = CPU + "/cpu" + c + "/cpufreq/";
            sb.append("echo ").append(f).append(" > ").append(p).append("scaling_max_freq 2>/dev/null; ");
            sb.append("echo ").append(f).append(" > ").append(p).append("scaling_min_freq 2>/dev/null; ");
        }
        return sb.toString();
    }

    private void stepFreq(boolean isMax, int dir) {
        if (freqs.isEmpty()) return;
        int cur = isMax ? maxFreq : minFreq;
        int i = freqs.indexOf(cur);
        if (i < 0) i = isMax ? freqs.size() - 1 : 0;
        int next = Math.max(0, Math.min(freqs.size() - 1, i + dir));
        int f = freqs.get(next);
        if (isMax) {
            if (f < minFreq) return;
            maxFreq = f;
            maxFreqText.setText(mhz(f));
            clearProfileSelection();
            run(range(minFreq, f));
        } else {
            if (f > maxFreq) return;
            minFreq = f;
            minFreqText.setText(mhz(f));
            clearProfileSelection();
            run(range(f, maxFreq));
        }
    }

    private void setBrightness(int v) {
        final int val = Math.max(2, Math.min(255, v));
        brightness = val;
        brightnessText.setText(String.valueOf(val));
        run("settings put system screen_brightness " + val
                + "; echo " + val + " > /sys/class/leds/lcd-backlight/brightness 2>/dev/null");
    }

    // ---------------------------------------------------------------- 读写

    private void refresh() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                readState();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        renderState();
                    }
                });
            }
        }, "powerctl-read").start();
    }

    private void readState() {
        // scaling_min/max_freq 是 0660 system:system，普通 app 读不到，
        // 所以这里一次性用 su 批量取，少开几个进程。
        String out = execSu(
                "echo FREQ:$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies);"
              + "echo GOV:$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor);"
              + "echo MIN:$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq);"
              + "echo MAX:$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq);"
              + "echo CUR:$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq);"
              + "echo ON0:$(cat /sys/devices/system/cpu/cpu0/online 2>/dev/null);"
              + "echo ON1:$(cat /sys/devices/system/cpu/cpu1/online 2>/dev/null);"
              + "echo ON2:$(cat /sys/devices/system/cpu/cpu2/online 2>/dev/null);"
              + "echo ON3:$(cat /sys/devices/system/cpu/cpu3/online 2>/dev/null)");

        List<Integer> f = new ArrayList<Integer>();
        for (String s : value(out, "FREQ").split(" ")) {
            try {
                f.add(Integer.parseInt(s.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(f);
        freqs.clear();
        freqs.addAll(f);

        boolean[] on = new boolean[4];
        for (int c = 0; c < 4; c++) {
            String v = value(out, "ON" + c).trim();
            on[c] = c == 0 || !"0".equals(v);
        }
        online = on;

        governor = value(out, "GOV").trim();
        minFreq = parseInt(value(out, "MIN"));
        maxFreq = parseInt(value(out, "MAX"));
        curFreq = parseInt(value(out, "CUR"));

        brightness = Settings.System.getInt(getContentResolver(), "screen_brightness", 0);
        timeout = Settings.System.getInt(getContentResolver(), "screen_off_timeout", 30000);
    }

    /** 从 "KEY:value" 形式的输出里取值。 */
    private static String value(String out, String key) {
        for (String line : out.split("\n")) {
            line = line.trim();
            if (line.startsWith(key + ":")) return line.substring(key.length() + 1);
        }
        return "";
    }

    private String execSu(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"/system/bin/su", "-c", cmd});
            String out = readAll(p.getInputStream());
            p.waitFor();
            return out;
        } catch (Throwable t) {
            return "";
        }
    }

    private void renderState() {
        int cores = 0;
        for (boolean b : online) if (b) cores++;

        if (statusFreq != null) statusFreq.setText(mhz(curFreq));
        if (statusMeta != null) {
            statusMeta.setText(cores + " 核在线 · " + (governor.isEmpty() ? "—" : governor));
        }
        if (statusRange != null) {
            statusRange.setText("最大 " + mhz(maxFreq) + " · 最小 " + mhz(minFreq));
        }
        int bat = batteryLevel();
        int temp = batteryTemp();
        if (batteryChip != null) batteryChip.setText("电量 " + bat + "%");
        if (tempChip != null) tempChip.setText((temp / 10) + "℃");

        for (int i = 0; i < coreChips.size() && i < online.length; i++) {
            TextView t = coreChips.get(i);
            Ui.styleChip(this, t, online[i]);
            t.setText("CPU" + i);
        }
        if (maxFreqText != null) maxFreqText.setText(mhz(maxFreq));
        if (minFreqText != null) minFreqText.setText(mhz(minFreq));
        if (govText != null) {
            govText.setText((governor.isEmpty() ? "—" : governor) + "  ›");
        }
        if (brightnessText != null) brightnessText.setText(String.valueOf(brightness));
        if (timeoutText != null) {
            timeoutText.setText(timeoutLabel(timeout) + "  ›");
        }
        if (wifiChip != null) {
            boolean on = wifiOn();
            wifiChip.setText(getString(R.string.wifi) + " " + (on ? getString(R.string.on) : getString(R.string.off)));
            Ui.styleChip(this, wifiChip, on);
        }
        if (btChip != null) {
            boolean on = btOn();
            btChip.setText(getString(R.string.bt) + " " + (on ? getString(R.string.on) : getString(R.string.off)));
            Ui.styleChip(this, btChip, on);
        }
    }

    private boolean wifiOn() {
        try {
            return Settings.Global.getInt(getContentResolver(), "wifi_on") == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean btOn() {
        try {
            return Settings.Global.getInt(getContentResolver(), "bluetooth_on") == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    private int batteryLevel() {
        try {
            android.content.Intent i = registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            int level = i == null ? -1 : i.getIntExtra("level", -1);
            int scale = i == null ? 100 : i.getIntExtra("scale", 100);
            return level < 0 ? 0 : level * 100 / Math.max(1, scale);
        } catch (Throwable t) {
            return 0;
        }
    }

    private int batteryTemp() {
        return parseInt(read("/sys/class/power_supply/battery/temp"));
    }

    private String timeoutLabel(int ms) {
        for (int i = 0; i < TIMEOUTS.length; i++) {
            if (TIMEOUTS[i] == ms) return TIMEOUT_LABELS[i];
        }
        return ms >= 1000 ? (ms / 1000) + " 秒" : ms + " ms";
    }

    private static String mhz(int khz) {
        if (khz <= 0) return "—";
        return (khz / 1000) + " MHz";
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String read(String path) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(path);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // ---------------------------------------------------------------- su

    private void run(final String cmd) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"/system/bin/su", "-c", cmd});
                    String out = readAll(p.getInputStream());
                    int code = p.waitFor();
                    ok = !out.contains("permission denied") && code == 0;
                } catch (Throwable ignored) {
                }
                final boolean success = ok;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!success) toast(getString(R.string.no_root));
                        refresh();
                    }
                });
            }
        }, "powerctl-write").start();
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
