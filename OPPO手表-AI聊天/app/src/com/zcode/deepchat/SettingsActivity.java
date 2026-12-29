package com.zcode.deepchat;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** 设置：开放分节，不做“卡片堆叠”。 */
public class SettingsActivity extends ThemedActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());

    private EditText keyInput;
    private TextView keyStatus;
    private TextView showKeyBtn;
    private TextView testBtn;
    private LinearLayout keyCollapsed;
    private LinearLayout keyEditor;
    private boolean showKey;
    private boolean keyExpanded;

    private final java.util.ArrayList<Object[]> modelDots = new java.util.ArrayList<Object[]>();

    private LinearLayout effortBox;
    private LinearLayout toneBox;
    private LinearLayout themeBox;
    private LinearLayout searchBox;
    private LinearLayout searchKeyRow;

    private TextView cacheSummary;
    private TextView cacheHitValue;
    private TextView cacheMissValue;
    private ProgressBar cacheBar;

    private int onSurface;
    private int variant;
    private int accent;
    private int sonar;
    private int line;
    private int devTaps;
    private boolean devLaunching;
    private LinearLayout devPips;
    private final Runnable devReset = new Runnable() {
        @Override
        public void run() {
            devTaps = 0;
            updatePips();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        onSurface = Ui.color(this, R.color.md_on_surface);
        variant = Ui.color(this, R.color.md_on_surface_variant);
        accent = Ui.color(this, R.color.md_primary);
        sonar = Ui.color(this, R.color.md_sonar);
        line = Ui.color(this, R.color.md_outline_variant);
        keyExpanded = !Settings.hasKey(this);
        buildUi();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void buildUi() {
        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.color(this, R.color.md_surface));
        page.addView(Ui.topBar(this, getString(R.string.settings_title), true, null));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout content = Ui.column(this);
        content.setPadding(dp(12), dp(0), dp(12), dp(18));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));

        buildKeySection(content);
        buildModelSection(content);
        buildEffortSection(content);
        buildVoiceSection(content);
        buildSearchSection(content);
        buildAppearanceSection(content);
        buildCacheSection(content);
        buildDataSection(content);
        buildDeveloperSection(content);

        setContentView(page);
        refreshOptions();
        refreshCacheStats();
    }

    // ---------------------------------------------------------------- 分节

    private void section(LinearLayout parent, String label) {
        TextView t = Ui.text(this, label, 9, variant, true);
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(2);
        parent.addView(t, lp);
    }

    private void rule(LinearLayout parent) {
        View h = Ui.hairline(this);
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2);
        lp.topMargin = dp(12);
        parent.addView(h, lp);
    }

    private void buildKeySection(LinearLayout content) {
        section(content, "接口密钥");

        keyCollapsed = Ui.row(this);
        keyCollapsed.setPadding(0, dp(8), 0, dp(8));
        keyCollapsed.setClickable(true);
        keyCollapsed.setBackground(Ui.borderless(this));
        keyCollapsed.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                keyExpanded = true;
                updateKeyState();
            }
        });
        keyCollapsed.addView(Ui.dot(this, sonar, 5));
        TextView set = Ui.text(this, "已设置", 10.5f, onSurface, false);
        Ui.margins(set, 8, 0, 0, 0);
        keyCollapsed.addView(set);
        View sp = new View(this);
        keyCollapsed.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        keyCollapsed.addView(Ui.text(this, "更换", 9.5f, accent, true));
        content.addView(keyCollapsed);

        keyEditor = Ui.column(this);
        content.addView(keyEditor);

        keyInput = Ui.field(this, getString(R.string.api_key_hint));
        keyInput.setText(Settings.apiKey(this));
        keyInput.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f);
        keyInput.setTypeface(Typeface.MONOSPACE);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setBackground(Ui.round(this,
                Ui.color(this, R.color.md_surface_container_high), 10));
        LinearLayout.LayoutParams klp = Ui.lp(this, -1, -2);
        klp.topMargin = dp(4);
        keyEditor.addView(keyInput, klp);

        LinearLayout actions = Ui.row(this);
        LinearLayout.LayoutParams alp = Ui.lp(this, -1, -2);
        alp.topMargin = dp(2);
        keyEditor.addView(actions, alp);

        showKeyBtn = Ui.link(this, "显示", variant, 9.5f);
        showKeyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleShowKey();
            }
        });
        actions.addView(showKeyBtn);

        View spacer = new View(this);
        actions.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        testBtn = Ui.link(this, getString(R.string.test_connection), accent, 9.5f);
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testKey();
            }
        });
        actions.addView(testBtn);

        TextView save = Ui.link(this, getString(R.string.save), accent, 9.5f);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String key = keyInput.getText().toString().trim();
                if (key.isEmpty()) {
                    Ui.toast(SettingsActivity.this, getString(R.string.key_missing));
                    return;
                }
                Settings.setApiKey(SettingsActivity.this, key);
                keyInput.setText(key);
                keyExpanded = false;
                updateKeyState();
                Ui.toast(SettingsActivity.this, getString(R.string.key_saved));
            }
        });
        actions.addView(save);

        keyStatus = Ui.text(this, "", 9, variant, false);
        LinearLayout.LayoutParams kslp = Ui.lp(this, -1, -2);
        kslp.topMargin = dp(2);
        keyEditor.addView(keyStatus, kslp);
        updateKeyState();
        rule(content);
    }

    private void updateKeyState() {
        boolean has = Settings.hasKey(this);
        if (keyCollapsed != null) {
            keyCollapsed.setVisibility(has && !keyExpanded ? View.VISIBLE : View.GONE);
        }
        if (keyEditor != null) {
            keyEditor.setVisibility(!has || keyExpanded ? View.VISIBLE : View.GONE);
        }
    }

    private void buildModelSection(LinearLayout content) {
        section(content, getString(R.string.model));
        Settings.Model cur = Settings.currentModel(this);
        modelDots.clear();
        for (Settings.Model m : Settings.models(this)) {
            content.addView(modelRow(m, m.id.equals(cur.id)));
        }
        LinearLayout add = Ui.row(this);
        add.setPadding(0, dp(9), 0, dp(9));
        add.setBackground(Ui.borderless(this));
        add.setClickable(true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent it = new Intent(SettingsActivity.this, ModelEditActivity.class);
                startActivity(it);
            }
        });
        add.addView(Ui.text(this, getString(R.string.model_add), 10.5f, accent, true));
        content.addView(add);
        rule(content);
    }

    private LinearLayout modelRow(final Settings.Model m, boolean selected) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(7), 0, dp(7));
        row.setBackground(Ui.borderless(this));
        row.setClickable(true);

        final View dot = radioDot(selected);
        Ui.margins(dot, 0, 0, 9, 0);
        row.addView(dot);
        modelDots.add(new Object[]{m.id, dot});

        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, m.label(), 11, onSurface, true));
        TextView host = Ui.text(this, m.host(), 9, variant, false);
        LinearLayout.LayoutParams dlp = Ui.lp(this, -1, -2);
        dlp.topMargin = dp(1);
        col.addView(host, dlp);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView edit = Ui.text(this, getString(R.string.model_edit), 9.5f, accent, true);
        edit.setPadding(dp(8), dp(6), dp(4), dp(6));
        edit.setBackground(Ui.borderless(this));
        edit.setClickable(true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent it = new Intent(SettingsActivity.this, ModelEditActivity.class);
                it.putExtra(ModelEditActivity.EXTRA_ID, m.id);
                startActivity(it);
            }
        });
        row.addView(edit);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Settings.setCurrentModel(SettingsActivity.this, m.id);
                refreshOptions();
            }
        });
        return row;
    }

    private LinearLayout modelOption(String title, String desc, View.OnClickListener click) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(7), 0, dp(7));
        row.setClickable(true);
        row.setBackground(Ui.borderless(this));
        row.setOnClickListener(click);

        View dot = radioDot(false);
        Ui.margins(dot, 0, 0, 9, 0);
        row.addView(dot);

        LinearLayout col = Ui.column(this);
        TextView t = Ui.text(this, title, 11, onSurface, true);
        col.addView(t);
        TextView d = Ui.text(this, desc, 9, variant, false);
        LinearLayout.LayoutParams dlp = Ui.lp(this, -1, -2);
        dlp.topMargin = dp(1);
        col.addView(d, dlp);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private View radioDot(boolean selected) {
        View v = new View(this);
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (selected) {
            d.setColor(sonar);
        } else {
            d.setColor(0x00000000);
            d.setStroke(Math.max(1, dp(0.8f)), line);
        }
        v.setBackground(d);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(7), dp(7)));
        return v;
    }

    private void buildEffortSection(LinearLayout content) {
        section(content, getString(R.string.reasoning_level));
        String[] labels = {getString(R.string.reasoning_off),
                getString(R.string.reasoning_low), getString(R.string.reasoning_high)};
        effortBox = segment(labels, new SegmentListener() {
            @Override
            public void onPick(int index) {
                Settings.setEffort(SettingsActivity.this, index);
                refreshOptions();
            }
        });
        content.addView(effortBox);
        rule(content);
    }

    private interface SegmentListener {
        void onPick(int index);
    }

    private LinearLayout segment(String[] labels, final SegmentListener listener) {
        LinearLayout row = Ui.row(this);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout col = Ui.column(this);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(0, dp(6), 0, 0);
            col.setClickable(true);
            col.setBackground(Ui.borderless(this));
            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    listener.onPick(index);
                }
            });

            TextView t = Ui.text(this, labels[i], 10.5f, variant, false);
            t.setGravity(Gravity.CENTER);
            col.addView(t);

            View underline = new View(this);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    dp(18), Math.max(1, dp(1.6f)));
            ulp.topMargin = dp(5);
            underline.setLayoutParams(ulp);
            underline.setBackgroundColor(0x00000000);
            col.addView(underline);

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) clp.leftMargin = dp(6);
            row.addView(col, clp);
        }
        return row;
    }

    private void styleSegment(LinearLayout box, int selected) {
        for (int i = 0; i < box.getChildCount(); i++) {
            LinearLayout col = (LinearLayout) box.getChildAt(i);
            TextView t = (TextView) col.getChildAt(0);
            View underline = col.getChildAt(1);
            boolean on = i == selected;
            t.setTextColor(on ? onSurface : variant);
            t.setTypeface(Typeface.create(on
                    ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            underline.setBackgroundColor(on ? sonar : 0x00000000);
        }
    }

    private void buildVoiceSection(LinearLayout content) {
        section(content, getString(R.string.voice_section));

        Switch autoSend = new Switch(this);
        autoSend.setChecked(Settings.autoSend(this));
        tintSwitch(autoSend);
        autoSend.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Settings.setAutoSend(SettingsActivity.this, on);
            }
        });
        content.addView(switchRow(getString(R.string.auto_send), autoSend));

        Switch autoSpeak = new Switch(this);
        autoSpeak.setChecked(Settings.autoSpeak(this));
        tintSwitch(autoSpeak);
        autoSpeak.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Settings.setAutoSpeak(SettingsActivity.this, on);
            }
        });
        content.addView(switchRow(getString(R.string.auto_speak), autoSpeak));

        TextView tone = Ui.text(this, getString(R.string.tts_voice), 9, variant, false);
        LinearLayout.LayoutParams tlp = Ui.lp(this, -1, -2);
        tlp.topMargin = dp(8);
        content.addView(tone, tlp);

        String[] labels = {getString(R.string.voice_stella), getString(R.string.voice_tide)};
        toneBox = segment(labels, new SegmentListener() {
            @Override
            public void onPick(int index) {
                Settings.setTtsVoice(SettingsActivity.this,
                        index == 0 ? Settings.VOICE_STELLA : Settings.VOICE_TIDE);
                refreshOptions();
            }
        });
        content.addView(toneBox);
        rule(content);
    }

    private void buildSearchSection(LinearLayout content) {
        section(content, getString(R.string.search_section));

        Switch on = new Switch(this);
        on.setChecked(Settings.webSearch(this));
        tintSwitch(on);
        on.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                Settings.setWebSearch(SettingsActivity.this, checked);
            }
        });
        content.addView(switchRow(getString(R.string.search_toggle), on));

        String[] labels = {getString(R.string.search_provider_bing),
                getString(R.string.search_provider_tavily),
                getString(R.string.search_provider_bocha)};
        searchBox = segment(labels, new SegmentListener() {
            @Override
            public void onPick(int index) {
                Settings.setSearchProvider(SettingsActivity.this,
                        index == 0 ? "bing" : index == 1 ? "tavily" : "bocha");
                refreshOptions();
            }
        });
        content.addView(searchBox);

        searchKeyRow = Ui.column(this);
        EditText key = new EditText(this);
        key.setSingleLine(true);
        key.setHint(getString(R.string.search_key_hint));
        key.setText(Settings.searchKey(this));
        key.setTextSize(11);
        key.setTextColor(onSurface);
        key.setHintTextColor(variant);
        key.setPadding(dp(10), dp(6), dp(10), dp(6));
        key.setBackground(Ui.round(this, Ui.color(this,
                R.color.md_surface_container_high), 10));
        key.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                Settings.setSearchKey(SettingsActivity.this, s.toString());
            }
        });
        LinearLayout.LayoutParams klp = Ui.lp(this, -1, -2);
        klp.topMargin = dp(8);
        searchKeyRow.addView(key, klp);
        content.addView(searchKeyRow);

        TextView hint = Ui.text(this, getString(R.string.search_hint), 9, variant, false);
        LinearLayout.LayoutParams hlp = Ui.lp(this, -1, -2);
        hlp.topMargin = dp(6);
        content.addView(hint, hlp);
        rule(content);
    }

    private void updateSearchKeyRow() {
        if (searchKeyRow == null) return;
        searchKeyRow.setVisibility("bing".equals(Settings.searchProvider(this))
                ? View.GONE : View.VISIBLE);
    }

    private LinearLayout switchRow(String label, Switch sw) {        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView t = Ui.text(this, label, 10.5f, onSurface, false);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    private void tintSwitch(Switch sw) {
        sw.setThumbTintList(ColorStateList.valueOf(accent));
        sw.setTrackTintList(ColorStateList.valueOf(Ui.color(this,
                R.color.md_surface_variant)));
    }

    private void buildAppearanceSection(LinearLayout content) {
        section(content, getString(R.string.appearance));
        String[] labels = {getString(R.string.theme_auto),
                getString(R.string.theme_light), getString(R.string.theme_dark)};
        themeBox = segment(labels, new SegmentListener() {
            @Override
            public void onPick(int index) {
                if (Settings.theme(SettingsActivity.this) == index) return;
                Settings.setTheme(SettingsActivity.this, index);
                Settings.bumpThemeGeneration(SettingsActivity.this);
                recreate();
            }
        });
        content.addView(themeBox);
        rule(content);
    }

    private void buildCacheSection(LinearLayout content) {
        section(content, getString(R.string.cache_section));

        cacheSummary = Ui.text(this, getString(R.string.cache_empty), 9, variant, false);
        LinearLayout.LayoutParams slp = Ui.lp(this, -1, -2);
        slp.topMargin = dp(4);
        content.addView(cacheSummary, slp);

        LinearLayout stats = Ui.row(this);
        LinearLayout.LayoutParams stlp = Ui.lp(this, -1, -2);
        stlp.topMargin = dp(6);
        content.addView(stats, stlp);

        LinearLayout left = Ui.column(this);
        stats.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        left.addView(Ui.text(this, "命中", 8.5f, variant, false));
        cacheHitValue = Ui.text(this, "0", 13, onSurface, true);
        left.addView(cacheHitValue);

        LinearLayout right = Ui.column(this);
        stats.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));
        right.addView(Ui.text(this, "累计输入", 8.5f, variant, false));
        cacheMissValue = Ui.text(this, "0", 13, onSurface, true);
        right.addView(cacheMissValue);

        cacheBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        cacheBar.setMax(100);
        cacheBar.setProgressTintList(ColorStateList.valueOf(sonar));
        cacheBar.setProgressBackgroundTintList(ColorStateList.valueOf(line));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(3));
        blp.topMargin = dp(7);
        content.addView(cacheBar, blp);

        TextView hint = Ui.text(this, getString(R.string.cache_hint), 8.5f, variant, false);
        LinearLayout.LayoutParams hlp = Ui.lp(this, -1, -2);
        hlp.topMargin = dp(5);
        content.addView(hint, hlp);
        rule(content);
    }

    private void buildDataSection(LinearLayout content) {
        section(content, getString(R.string.data_section));
        TextView clear = Ui.text(this, getString(R.string.clear_all), 10.5f,
                Ui.color(this, R.color.md_error), true);
        clear.setPadding(0, dp(8), 0, dp(8));
        clear.setClickable(true);
        clear.setBackground(Ui.borderless(this));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        });
        content.addView(clear);
        rule(content);
    }

    private void buildDeveloperSection(LinearLayout content) {
        section(content, getString(R.string.developer_section));

        final LinearLayout card = Ui.row(this);
        card.setPadding(dp(10), dp(9), dp(12), dp(9));
        card.setBackground(Ui.ripple(this, Ui.stroke(this,
                Ui.color(this, R.color.md_surface_container),
                Ui.color(this, R.color.md_outline_variant), 14)));
        card.setClickable(true);
        card.setContentDescription(getString(R.string.dev_card_desc));

        // 头像外一圈声呐测距环
        final FrameLayout avatarWrap = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x00000000);
        int sc = Ui.color(this, R.color.md_sonar);
        ring.setStroke(Math.max(1, dp(0.9f)),
                android.graphics.Color.argb(105,
                        android.graphics.Color.red(sc),
                        android.graphics.Color.green(sc),
                        android.graphics.Color.blue(sc)));
        avatarWrap.setBackground(ring);
        card.addView(avatarWrap, new LinearLayout.LayoutParams(dp(48), dp(48)));

        ImageView avatar = new ImageView(this);
        avatar.setImageResource(R.drawable.dev_avatar);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(Ui.round(this,
                Ui.color(this, R.color.md_surface_container_high), 21));
        avatar.setClipToOutline(true);
        avatarWrap.addView(avatar, new FrameLayout.LayoutParams(
                dp(42), dp(42), Gravity.CENTER));

        LinearLayout info = Ui.column(this);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        ilp.leftMargin = dp(10);
        card.addView(info, ilp);

        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.text(this, getString(R.string.dev_name), 14, onSurface, true));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.studio_mark);
        mark.setColorFilter(accent);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(15), dp(15));
        mlp.leftMargin = dp(5);
        nameRow.addView(mark, mlp);
        info.addView(nameRow);

        info.addView(Ui.text(this, getString(R.string.dev_studio), 9, variant, false));

        LinearLayout metaRow = Ui.row(this);
        LinearLayout.LayoutParams mtlp = Ui.lp(this, -1, -2);
        mtlp.topMargin = dp(2);
        info.addView(metaRow, mtlp);
        metaRow.addView(Ui.text(this, "深聊 v" + versionName(), 8, accent, false));
        View spacer = new View(this);
        metaRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        // 7 格信号点：轻点时逐个点亮，第 7 格进入彩蛋
        devPips = Ui.row(this);
        for (int i = 0; i < 7; i++) {
            View pip = new View(this);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(3), dp(3));
            plp.leftMargin = dp(3);
            pip.setLayoutParams(plp);
            devPips.addView(pip);
        }
        metaRow.addView(devPips);
        updatePips();

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (devLaunching) return;
                if (devTaps < 7) devTaps++;
                updatePips();
                haptic(devTaps >= 7 ? 18 : 5);
                ui.removeCallbacks(devReset);
                if (devTaps >= 7) {
                    devLaunching = true;
                    pulse(avatarWrap);
                    ui.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            devLaunching = false;
                            devTaps = 0;
                            updatePips();
                            startActivity(new Intent(SettingsActivity.this,
                                    SonarEchoActivity.class));
                            overridePendingTransition(android.R.anim.fade_in,
                                    android.R.anim.fade_out);
                        }
                    }, 170);
                } else {
                    ui.postDelayed(devReset, 2500);
                }
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copyDiagnostics();
                return true;
            }
        });

        LinearLayout.LayoutParams clp = Ui.lp(this, -1, -2);
        clp.topMargin = dp(5);
        content.addView(card, clp);
    }

    private void updatePips() {
        if (devPips == null) return;
        int sonarColor = Ui.color(this, R.color.md_sonar);
        int lineColor = Ui.color(this, R.color.md_outline_variant);
        for (int i = 0; i < devPips.getChildCount(); i++) {
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            if (i < devTaps) {
                d.setColor(sonarColor);
            } else {
                d.setColor(0x00000000);
                d.setStroke(Math.max(1, dp(0.8f)), lineColor);
            }
            devPips.getChildAt(i).setBackground(d);
        }
    }

    private void pulse(View v) {
        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(110)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                    }
                }).start();
    }

    private String versionName() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return v == null ? "1.0" : v;
        } catch (Throwable e) {
            return "1.0";
        }
    }

    /** 长按复制一份排查用信息，省得来回问版本/机型/配置。 */
    private void copyDiagnostics() {
        int[] t = ChatDb.get(this).cacheTotals();
        String effort = new String[]{"关闭", "标准", "深入"}[Settings.effort(this)];
        String theme = new String[]{"自动", "浅色", "深色"}[Settings.theme(this)];
        String model = Settings.modelLabel(this);
        String text = "深聊 v" + versionName() + " (" + getPackageName() + ")\n"
                + Build.MODEL + " · Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "模型 " + model + " · 思考 " + effort + "\n"
                + "主题 " + theme + " · 自动朗读 "
                + (Settings.autoSpeak(this) ? "开" : "关") + "\n"
                + "缓存 " + t[0] + "/" + t[1] + " tokens";
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("deepchat-diagnostics", text));
            Ui.toast(this, getString(R.string.diag_copied));
            haptic(8);
        }
    }

    // ---------------------------------------------------------------- 状态

    private void refreshOptions() {
        String curId = Settings.currentModel(this).id;
        for (Object[] pair : modelDots) {
            View dot = (View) pair[1];
            if (dot != null) dot.setBackground(radioBackground(curId.equals(pair[0])));
        }

        styleSegment(effortBox, Settings.effort(this));
        styleSegment(toneBox, Settings.VOICE_STELLA.equals(Settings.ttsVoice(this)) ? 0 : 1);
        styleSegment(themeBox, Settings.theme(this));
        if (searchBox != null) {
            String p = Settings.searchProvider(this);
            styleSegment(searchBox, "tavily".equals(p) ? 1 : "bocha".equals(p) ? 2 : 0);
            updateSearchKeyRow();
        }
        updateKeyState();
    }

    private android.graphics.drawable.GradientDrawable radioBackground(boolean selected) {
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (selected) {
            d.setColor(sonar);
        } else {
            d.setColor(0x00000000);
            d.setStroke(Math.max(1, dp(0.8f)), line);
        }
        return d;
    }

    private void refreshCacheStats() {
        if (cacheSummary == null) return;
        int[] t = ChatDb.get(this).cacheTotals();
        int hit = t[0], prompt = t[1], completion = t[2], count = t[3];
        if (count == 0 || prompt == 0) {
            cacheSummary.setTextColor(variant);
            cacheSummary.setText(getString(R.string.cache_empty));
            cacheHitValue.setText("0");
            cacheMissValue.setText("0");
            cacheBar.setProgress(0);
            return;
        }
        int pct = Math.round(hit * 100f / prompt);
        cacheSummary.setTextColor(variant);
        cacheSummary.setText(count + " 次回答");
        cacheHitValue.setTextColor(hit > 0 ? sonar : onSurface);
        if (hit > 0) {
            cacheHitValue.setText(fmtTokens(hit) + "  " + pct + "%");
        } else {
            cacheHitValue.setText("未命中");
        }
        cacheMissValue.setText(fmtTokens(prompt));
        cacheBar.setProgress(pct);
    }

    private static String fmtTokens(int n) {
        if (n >= 1000) {
            return String.format(java.util.Locale.US, "%.1fK", n / 1000f);
        }
        return String.valueOf(n);
    }

    private void toggleShowKey() {
        showKey = !showKey;
        int type = InputType.TYPE_CLASS_TEXT | (showKey
                ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                : InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setInputType(type);
        keyInput.setTypeface(Typeface.MONOSPACE);
        keyInput.setSelection(keyInput.getText().length());
        showKeyBtn.setText(showKey ? "隐藏" : "显示");
    }

    private void testKey() {
        final String key = keyInput.getText().toString().trim();
        if (key.isEmpty()) {
            Ui.toast(this, getString(R.string.key_missing));
            return;
        }
        testBtn.setEnabled(false);
        keyStatus.setTextColor(variant);
        keyStatus.setText(getString(R.string.testing));

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final int count = new DeepSeekClient().testKey(key);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            Settings.setApiKey(SettingsActivity.this, key);
                            testBtn.setEnabled(true);
                            keyStatus.setTextColor(Ui.color(SettingsActivity.this,
                                    R.color.md_success));
                            keyStatus.setText(getString(R.string.key_ok, count));
                        }
                    });
                } catch (final DeepSeekClient.ApiException e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            testBtn.setEnabled(true);
                            keyStatus.setTextColor(Ui.color(SettingsActivity.this,
                                    R.color.md_error));
                            keyStatus.setText(friendly(e.messageRes, e.detail));
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            testBtn.setEnabled(true);
                            keyStatus.setTextColor(Ui.color(SettingsActivity.this,
                                    R.color.md_error));
                            keyStatus.setText(getString(R.string.err_generic,
                                    String.valueOf(e.getMessage())));
                        }
                    });
                }
            }
        }, "key-test").start();
    }

    private String friendly(int res, String detail) {
        if (res == R.string.err_generic) {
            return getString(res, detail == null ? "" : detail);
        }
        return getString(res);
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.confirm_clear))
                .setNegativeButton(getString(R.string.cancel), null)
                .setPositiveButton(getString(R.string.clear_all),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ChatDb.get(SettingsActivity.this).clearAll();
                                Ui.toast(SettingsActivity.this,
                                        getString(R.string.cleared));
                                setResult(RESULT_OK, new Intent()
                                        .putExtra("cleared", true));
                                refreshCacheStats();
                            }
                        })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshOptions();
        refreshCacheStats();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
