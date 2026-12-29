package com.zcode.deepchat;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 主聊天页：372×430，流式回答、思考折叠、语音输入、朗读。 */
public class ChatActivity extends ThemedActivity {
    private static final int REQ_VOICE = 11;
    private static final int REQ_HISTORY = 12;
    private static final int REQ_SETTINGS = 13;
    private static final int MAX_RENDER = 80;
    private static final long NO_CONV = -99L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Msg> messages = new ArrayList<>();
    private final TtsPlayer tts = new TtsPlayer();

    private ChatDb db;
    private long convId = -1;

    private LinearLayout welcome;
    private TextView welcomeTitle;
    private TextView welcomeSub;
    private LinearLayout welcomePrompts;
    private LinearLayout welcomeKey;
    private LinearLayout messageBox;
    private ScrollView scroll;
    private EditText input;
    private ImageView actionBtn;
    private TextView modelChip;

    private DeepSeekClient client;
    private boolean generating;

    private StringBuilder liveContent;
    private StringBuilder liveReasoning;
    private LinearLayout liveOuter;
    private LinearLayout liveReasonCard;
    private TextView liveReasonText;
    private TextView liveReasonLabel;
    private ImageView liveReasonChevron;
    private TextView liveBody;
    private ImageView searchBtn;
    private boolean webOn;
    /** 本轮搜索结果的来源域名，回答渲染后显示一行，不存库。 */
    private volatile String pendingSources = "";
    private boolean liveReasonExpanded;
    private boolean liveReasonAuto;
    private boolean liveLabelDone;
    private boolean contentDirty;
    private boolean reasonDirty;
    private boolean flushScheduled;
    private boolean liveAppeared;

    private long speakingId = -1;
    private boolean speakNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = ChatDb.get(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        buildUi();

        long id = getIntent().getLongExtra("conv_id", NO_CONV);
        if (id == NO_CONV) {
            ChatDb.Conv latest = db.latestConversation();
            id = latest == null ? -1 : latest.id;
        }
        loadConversation(id);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ---------------------------------------------------------------- 界面

    private void buildUi() {
        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(surface);

        // 顶栏：一个声呐点 + 字标，模型名是安静的次级信息
        LinearLayout bar = Ui.row(this);
        bar.setPadding(dp(10), 0, dp(4), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(40)));

        View sonar = Ui.dot(this, Ui.color(this, R.color.md_sonar), 5);
        Ui.margins(sonar, 0, 0, 7, 0);
        bar.addView(sonar);

        TextView title = Ui.text(this, "深聊", 15, onSurface, true);
        bar.addView(title);

        modelChip = Ui.text(this, Settings.modelLabel(this), 9.5f,
                Ui.color(this, R.color.md_primary), true);
        modelChip.setPadding(dp(5), dp(9), dp(1), dp(9));
        modelChip.setClickable(true);
        modelChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleModel();
            }
        });
        bar.addView(modelChip);

        ImageView modelArrow = new ImageView(this);
        modelArrow.setImageResource(R.drawable.ic_chevron_down);
        modelArrow.setColorFilter(Ui.color(this, R.color.md_primary));
        modelArrow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleModel();
            }
        });
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(dp(11), dp(11));
        arrowLp.rightMargin = dp(2);
        bar.addView(modelArrow, arrowLp);

        View spacer = new View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        ImageView history = Ui.iconButton(this, R.drawable.ic_history, variant);
        history.setContentDescription(getString(R.string.history));
        history.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(ChatActivity.this, HistoryActivity.class),
                        REQ_HISTORY);
            }
        });
        bar.addView(history);

        ImageView settings = Ui.iconButton(this, R.drawable.ic_settings, variant);
        settings.setContentDescription(getString(R.string.settings));
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings();
            }
        });
        bar.addView(settings);
        page.addView(bar);

        // 聊天滚动区
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout container = Ui.column(this);
        container.setPadding(dp(10), dp(2), dp(10), dp(4));
        scroll.addView(container, new FrameLayout.LayoutParams(-1, -2));

        welcome = buildWelcome();
        container.addView(welcome);

        messageBox = Ui.column(this);
        container.addView(messageBox);

        page.addView(buildInputBar());
        setContentView(page);
    }

    private LinearLayout buildWelcome() {
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);
        int accent = Ui.color(this, R.color.md_primary);
        int sonar = Ui.color(this, R.color.md_sonar);

        LinearLayout box = Ui.column(this);
        box.setPadding(dp(2), dp(4), dp(2), dp(2));

        welcomeTitle = Ui.light(this, "", 20, onSurface);
        box.addView(welcomeTitle);

        welcomeSub = Ui.text(this, "", 9, variant, false);
        LinearLayout.LayoutParams slp = Ui.lp(this, -1, -2);
        slp.topMargin = dp(2);
        box.addView(welcomeSub, slp);

        // 没设置 Key 时，欢迎页只留一个明确动作
        welcomeKey = Ui.row(this);
        welcomeKey.setPadding(dp(2), dp(8), dp(2), dp(8));
        welcomeKey.setClickable(true);
        welcomeKey.setBackground(Ui.borderless(this));
        welcomeKey.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings();
            }
        });
        ImageView keyIcon = new ImageView(this);
        keyIcon.setImageResource(R.drawable.ic_key);
        keyIcon.setColorFilter(accent);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(dp(15), dp(15));
        klp.rightMargin = dp(8);
        welcomeKey.addView(keyIcon, klp);
        TextView keyLabel = Ui.text(this, getString(R.string.setup_key), 10.5f, accent, true);
        welcomeKey.addView(keyLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams keyOuter = Ui.lp(this, -1, -2);
        keyOuter.topMargin = dp(2);
        box.addView(welcomeKey, keyOuter);

        // 有 Key 时：像潜航日志一样列出三个入口
        welcomePrompts = Ui.column(this);
        LinearLayout.LayoutParams plp = Ui.lp(this, -1, -2);
        plp.topMargin = dp(4);
        box.addView(welcomePrompts, plp);
        welcomePrompts.addView(promptRow(getString(R.string.quick_1), sonar, false));
        welcomePrompts.addView(promptRow(getString(R.string.quick_2), sonar, false));
        welcomePrompts.addView(promptRow(getString(R.string.quick_3), sonar, true));
        return box;
    }

    private LinearLayout promptRow(final String text, int sonar, boolean last) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(2), dp(7), dp(2), dp(7));
        row.setClickable(true);
        row.setBackground(Ui.borderless(this));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send(text);
            }
        });
        View dot = Ui.dot(this, sonar, 4);
        Ui.margins(dot, 0, 0, 8, 0);
        row.addView(dot);
        TextView t = Ui.text(this, text, 10.5f,
                Ui.color(this, R.color.md_on_surface), false);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout wrap = Ui.column(this);
        wrap.addView(row);
        if (!last) wrap.addView(Ui.hairline(this));
        return wrap;
    }

    private void updateWelcomeState() {
        boolean hasKey = Settings.hasKey(this);
        if (welcomeTitle != null) {
            welcomeTitle.setText(hasKey
                    ? getString(R.string.welcome_title_ready)
                    : getString(R.string.welcome_title_key));
        }
        if (welcomeSub != null) {
            welcomeSub.setText(hasKey
                    ? getString(R.string.welcome_sub_ready)
                    : getString(R.string.welcome_sub_key));
        }
        if (welcomePrompts != null) {
            welcomePrompts.setVisibility(hasKey ? View.VISIBLE : View.GONE);
        }
        if (welcomeKey != null) {
            welcomeKey.setVisibility(hasKey ? View.GONE : View.VISIBLE);
        }
    }

    private LinearLayout buildInputBar() {
        int surface = Ui.color(this, R.color.md_surface);
        int primary = Ui.color(this, R.color.md_primary);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(surface);
        bar.setPadding(dp(8), dp(4), dp(8), dp(6));

        input = new EditText(this);
        input.setHint(getString(R.string.input_hint));
        input.setHintTextColor(Ui.color(this, R.color.md_on_surface_variant));
        input.setTextColor(Ui.color(this, R.color.md_on_surface));
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        input.setBackground(Ui.round(this,
                Ui.color(this, R.color.md_surface_container_high), 14));
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        input.setMinHeight(dp(36));
        input.setMaxLines(3);
        input.setSingleLine(false);
        input.setIncludeFontPadding(false);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    send(input.getText().toString());
                    return true;
                }
                return false;
            }
        });
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                updateActionButton();
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
        bar.addView(input, ilp);

        // 联网开关：默认关，开启时本轮提问先搜一次
        webOn = Settings.webSearch(this);
        searchBtn = Ui.iconButton(this, R.drawable.ic_globe, 0);
        searchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webOn = !webOn;
                Settings.setWebSearch(ChatActivity.this, webOn);
                updateSearchButton();
                haptic(6);
                Ui.toast(ChatActivity.this, getString(
                        webOn ? R.string.search_on : R.string.search_off));
            }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(32), dp(32));
        glp.leftMargin = dp(6);
        bar.addView(searchBtn, glp);
        updateSearchButton();

        // 只有一个动作键：空=说话，有字=发送，生成中=停止
        actionBtn = new ImageView(this);
        actionBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        actionBtn.setContentDescription(getString(R.string.voice_listening));
        actionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (generating) {
                    stopGeneration();
                } else if (input.getText().toString().trim().isEmpty()) {
                    openVoice();
                } else {
                    send(input.getText().toString());
                }
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(42), dp(42));
        slp.leftMargin = dp(8);
        bar.addView(actionBtn, slp);
        updateActionButton();
        return bar;
    }

    private void updateSearchButton() {
        if (searchBtn == null) return;
        if (webOn) {
            searchBtn.setColorFilter(Ui.color(this, R.color.md_sonar));
            searchBtn.setAlpha(1f);
            searchBtn.setContentDescription(getString(R.string.search_on));
        } else {
            searchBtn.setColorFilter(Ui.color(this, R.color.md_on_surface_variant));
            searchBtn.setAlpha(0.55f);
            searchBtn.setContentDescription(getString(R.string.search_off));
        }
    }

    private void updateActionButton() {
        if (actionBtn == null) return;
        int primary = Ui.color(this, R.color.md_primary);
        int surface = Ui.color(this, R.color.md_surface);
        if (generating) {
            actionBtn.setImageResource(R.drawable.ic_stop);
            actionBtn.setColorFilter(Ui.color(this, R.color.md_error));
            actionBtn.setBackground(Ui.ripple(this, Ui.stroke(this, surface,
                    Ui.color(this, R.color.md_error), 21)));
            actionBtn.setContentDescription(getString(R.string.stop));
        } else if (input != null && !input.getText().toString().trim().isEmpty()) {
            actionBtn.setImageResource(R.drawable.ic_send);
            actionBtn.setColorFilter(Ui.color(this, R.color.md_on_primary));
            actionBtn.setBackground(Ui.ripple(this,
                    Ui.round(this, primary, 21)));
            actionBtn.setContentDescription(getString(R.string.send));
        } else {
            actionBtn.setImageResource(R.drawable.ic_mic);
            actionBtn.setColorFilter(primary);
            actionBtn.setBackground(Ui.ripple(this, Ui.stroke(this, surface, primary, 21)));
            actionBtn.setContentDescription(getString(R.string.voice_listening));
        }
    }

    // ---------------------------------------------------------------- 渲染

    private void loadConversation(long id) {
        if (generating) {
            DeepSeekClient old = client;
            client = null;
            generating = false;
            updateActionButton();
            keepScreenOn(false);
            if (old != null) old.cancel();
        }
        convId = id;
        messages.clear();
        if (id > 0) {
            messages.addAll(db.messages(id));
        }
        renderAll();
        if (messages.isEmpty()) {
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.fullScroll(View.FOCUS_UP);
                }
            });
        } else {
            scrollBottomAfterLayout();
        }
    }

    private void newChat() {
        loadConversation(-1);
    }

    private void renderAll() {
        if (messageBox == null) return;
        messageBox.removeAllViews();
        boolean empty = messages.isEmpty();
        welcome.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) updateWelcomeState();
        if (!empty) {
            int start = Math.max(0, messages.size() - MAX_RENDER);
            if (start > 0) {
                TextView more = Ui.text(this, "仅显示最近 " + MAX_RENDER + " 条",
                        8.5f, Ui.color(this, R.color.md_outline), false);
                more.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams mlp = Ui.lp(this, -1, -2);
                mlp.bottomMargin = dp(6);
                messageBox.addView(more, mlp);
            }
            for (int i = start; i < messages.size(); i++) {
                Msg m = messages.get(i);
                boolean last = i == messages.size() - 1 && !generating;
                messageBox.addView(messageRow(m, last));
            }
        }
        updateActionButton();
    }

    private LinearLayout messageRow(Msg m, boolean last) {
        LinearLayout outer = Ui.column(this);
        outer.setPadding(0, 0, 0, dp(10));

        if (m.isUser()) {
            LinearLayout col = Ui.column(this);
            col.setGravity(Gravity.END);
            col.addView(userBubble(m.content));
            if (last) {
                LinearLayout actions = Ui.row(this);
                actions.setGravity(Gravity.END);
                TextView retry = actionText(getString(R.string.regenerate),
                        Ui.color(this, R.color.md_primary));
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startStream();
                    }
                });
                actions.addView(retry);
                col.addView(actions);
            }
            outer.addView(col);
            return outer;
        }

        // 助手回答不套气泡：左侧一条声呐线，文字直接落在背景上
        LinearLayout block = Ui.column(this);
        block.setBackground(Ui.depthRule(this));
        block.setPadding(dp(11), dp(1), 0, dp(2));

        if (!TextUtils.isEmpty(m.reasoning)) {
            block.addView(reasoningBlock(m.reasoning));
        }
        block.addView(assistantText(Markdown.render(this, m.content)));

        if (last) block.addView(actionRow(m));
        if (last) {
            View stats = cacheLine(m);
            if (stats != null) block.addView(stats);
        }
        outer.addView(block);
        return outer;
    }

    /** 最近一条回答下方的缓存统计；短前缀不展示，避免“未命中”噪音。 */
    private View cacheLine(Msg m) {
        int total = m.promptTokens;
        if (total <= 0) total = m.cacheHit + m.cacheMiss;
        if (total <= 0) return null;
        // 非 DeepSeek 供应商不返回 prompt_cache_* 字段，别把「没这个能力」显示成「未命中」
        if (m.cacheHit <= 0 && m.cacheMiss <= 0) return null;
        if (m.cacheHit <= 0 && total < 512) return null;
        boolean hit = m.cacheHit > 0;
        int pct = Math.round(m.cacheHit * 100f / total);
        String text = hit
                ? "缓存 " + pct + "%（" + fmtTokens(m.cacheHit) + "/" + fmtTokens(total) + "）"
                : "缓存未命中（" + fmtTokens(total) + " 输入）";

        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(4), 0, 0);
        View dot = Ui.dot(this, Ui.color(this, hit
                ? R.color.md_sonar : R.color.md_outline), 3);
        Ui.margins(dot, 0, 0, 5, 0);
        row.addView(dot);
        row.addView(Ui.text(this, text, 8,
                Ui.color(this, R.color.md_on_surface_variant), false));
        return row;
    }

    private static String fmtTokens(int n) {
        if (n >= 1000) {
            return String.format(java.util.Locale.US, "%.1fK", n / 1000f);
        }
        return String.valueOf(n);
    }

    private TextView assistantText(CharSequence text) {
        TextView t = Ui.text(this, text, 12.5f,
                Ui.color(this, R.color.md_on_surface), false);
        t.setLineSpacing(dp(1.9f), 1f);
        t.setPadding(0, dp(2), dp(2), dp(1));
        t.setOnLongClickListener(copyListener());
        return t;
    }

    private TextView userBubble(CharSequence text) {
        TextView b = Ui.text(this, text, 12,
                Ui.color(this, R.color.md_on_user_bubble), false);
        b.setPadding(dp(10), dp(7), dp(10), dp(7));
        b.setBackground(Ui.bubble(this, true));
        b.setLineSpacing(dp(1.6f), 1f);
        b.setMaxWidth(dp(132));
        b.setOnLongClickListener(copyListener());
        return b;
    }

    private View.OnLongClickListener copyListener() {
        return new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copy(((TextView) v).getText().toString());
                return true;
            }
        };
    }

    private LinearLayout reasoningBlock(String reasoning) {
        int sonar = Ui.color(this, R.color.md_sonar);
        int muted = Ui.color(this, R.color.md_on_surface_variant);

        LinearLayout wrap = Ui.column(this);
        LinearLayout head = Ui.row(this);
        head.setPadding(0, dp(2), 0, dp(3));

        View dot = Ui.dot(this, sonar, 3);
        Ui.margins(dot, 0, 0, 5, 0);
        head.addView(dot);

        TextView label = Ui.text(this, getString(R.string.reasoning_short), 9, sonar, true);
        head.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_down);
        chevron.setColorFilter(sonar);
        head.addView(chevron, new LinearLayout.LayoutParams(dp(12), dp(12)));

        TextView body = Ui.text(this, reasoning, 9, muted, false);
        body.setLineSpacing(dp(1.3f), 1f);
        body.setPadding(0, dp(3), dp(4), dp(2));
        body.setVisibility(View.GONE);

        wrap.addView(head);
        wrap.addView(body);

        head.setClickable(true);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                chevron.animate().rotation(show ? 180 : 0).setDuration(150).start();
            }
        });
        return wrap;
    }

    private LinearLayout actionRow(final Msg m) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(2), 0, 0);
        int muted = Ui.color(this, R.color.md_on_surface_variant);

        TextView copy = actionText(getString(R.string.copy), muted);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copy(m.content);
            }
        });
        row.addView(copy);

        boolean speaking = speakingId == m.id && tts.isPlaying();
        TextView speak = actionText(speaking
                ? getString(R.string.stop_speak) : getString(R.string.speak),
                speaking ? Ui.color(this, R.color.md_primary) : muted);
        speak.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleSpeak(m);
            }
        });
        row.addView(speak);

        TextView regen = actionText(getString(R.string.regenerate), muted);
        regen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                regenerate();
            }
        });
        row.addView(regen);
        return row;
    }

    private TextView actionText(CharSequence label, int color) {
        TextView t = Ui.text(this, label, 9, color, true);
        t.setPadding(0, dp(8), dp(14), dp(8));
        t.setBackground(Ui.borderless(this));
        t.setClickable(true);
        return t;
    }

    // ---------------------------------------------------------------- 发送与流式

    private void send(String raw) {
        speakNext = false;
        sendInternal(raw);
    }

    private void sendVoice(String raw) {
        speakNext = true;
        sendInternal(raw);
    }

    private void sendInternal(String raw) {
        if (raw == null) return;
        String text = raw.trim();
        if (text.isEmpty() || generating) return;
        if (!Settings.hasKey(this)) {
            Ui.toast(this, getString(R.string.err_no_key));
            openSettings();
            return;
        }
        hideKeyboard();
        if (tts.isPlaying()) {
            tts.stop();
            speakingId = -1;
        }
        if (convId < 0) {
            convId = db.createConversation(ChatDb.titleFrom(text));
        }
        Msg m = new Msg();
        m.role = "user";
        m.content = text;
        m.id = db.addMessage(convId, "user", text, "");
        m.convId = convId;
        messages.add(m);

        input.setText("");
        generating = true;
        renderAll();
        scrollBottomAfterLayout();
        haptic(8);
        startStreamInternal();
    }

    private void startStream() {
        if (convId < 0 || messages.isEmpty() || generating) return;
        startStreamInternal();
    }

    private void startStreamInternal() {
        final Settings.Model cfg = Settings.currentModel(this);
        final String key = cfg.key == null || cfg.key.trim().isEmpty()
                ? Settings.apiKey(this) : cfg.key.trim();
        if (key.isEmpty()) {
            generating = false;
            updateActionButton();
            Ui.toast(this, getString(R.string.err_no_key));
            return;
        }

        generating = true;
        updateActionButton();
        keepScreenOn(true);

        liveContent = new StringBuilder();
        liveReasoning = new StringBuilder();
        contentDirty = false;
        reasonDirty = false;
        liveReasonExpanded = false;
        liveReasonAuto = true;
        addLiveRow();
        scrollBottomAfterLayout();

        final List<Msg> history = new ArrayList<>(messages);
        final String model = cfg.model;
        final int effort = Settings.effort(this);
        final DeepSeekClient c = new DeepSeekClient();
        final boolean searchOn = webOn;
        pendingSources = "";
        client = c;

        new Thread(new Runnable() {
            @Override
            public void run() {
                if (searchOn) prepareSearch(history, c, cfg.base, key, model);
                if (c.isCancelled()) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            if (client == c) finishCancelled("", "");
                        }
                    });
                    return;
                }
                c.streamChat(cfg.base, key, history, model, effort, new DeepSeekClient.StreamListener() {
                    @Override
                    public void onReasoning(final String full) {
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (client != c) return;
                                liveReasoning.setLength(0);
                                liveReasoning.append(full);
                                if (liveReasonCard.getVisibility() != View.VISIBLE) {
                                    liveReasonCard.setVisibility(View.VISIBLE);
                                    // 思考过程默认展开，边想边显示；正文开始时再自动收起
                                    if (liveReasonAuto) {
                                        liveReasonExpanded = true;
                                        liveReasonText.setVisibility(View.VISIBLE);
                                        if (liveReasonChevron != null) {
                                            liveReasonChevron.setRotation(180);
                                        }
                                    }
                                }
                                if (liveReasonExpanded) {
                                    reasonDirty = true;
                                    scheduleFlush();
                                }
                            }
                        });
                    }

                    @Override
                    public void onContent(final String full) {
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (client != c) return;
                                liveContent.setLength(0);
                                liveContent.append(full);
                                contentDirty = true;
                                if (!liveLabelDone && liveReasonLabel != null
                                        && liveReasonCard.getVisibility() == View.VISIBLE) {
                                    liveLabelDone = true;
                                    liveReasonLabel.setText(getString(R.string.reasoning_short));
                                    if (liveReasonAuto) {
                                        liveReasonExpanded = false;
                                        liveReasonText.setVisibility(View.GONE);
                                        if (liveReasonChevron != null) {
                                            liveReasonChevron.setRotation(0);
                                        }
                                    }
                                }
                                scheduleFlush();
                            }
                        });
                    }

                    @Override
                    public void onDone(final String content, final String reasoning,
                                       final DeepSeekClient.Usage usage) {
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (client != c) return;
                                finishStream(content, reasoning, usage);
                            }
                        });
                    }

                    @Override
                    public void onCancelled(final String content, final String reasoning) {
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (client != c) return;
                                finishCancelled(content, reasoning);
                            }
                        });
                    }

                    @Override
                    public void onError(final int messageRes, final String detail) {
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (client != c) return;
                                finishError(messageRes, detail);
                            }
                        });
                    }
                });
            }
        }, "chat").start();
    }

    /** 本轮提问前先搜一次：结果只追加到本次请求的 history 副本末尾。 */
    private void prepareSearch(List<Msg> history, DeepSeekClient c,
                               String baseUrl, String key, String model) {
        String query = "";
        for (int i = history.size() - 1; i >= 0; i--) {
            Msg m = history.get(i);
            if (m.isUser()) {
                query = m.content == null ? "" : m.content;
                break;
            }
        }
        if (query.trim().isEmpty()) return;

        ui.post(new Runnable() {
            @Override
            public void run() {
                if (liveBody != null && client == c) {
                    liveBody.setText(R.string.search_searching);
                }
            }
        });

        // 先把问题压成关键词：「最近有什么科技新闻」直接去搜会命中叫《最近》的歌
        String searchQuery = c.rewriteQuery(baseUrl, key, model, query);
        if (!usableQuery(searchQuery)) searchQuery = query;
        final WebSearch.Result r = WebSearch.search(searchQuery,
                Settings.searchKey(this), Settings.searchProvider(this));

        // 搜索可能耗时十几秒；期间用户可能点了停止或切换了会话
        if (c.isCancelled() || client != c) return;

        final String body = WebSearch.buildContext(r.hits);
        final String ctx = body.isEmpty() ? "" : WebSearch.header() + "\n" + body;
        final int n = WebSearch.countBlocks(body);

        ui.post(new Runnable() {
            @Override
            public void run() {
                if (liveBody == null || client != c) return;
                if (n > 0) {
                    liveBody.setText(getString(R.string.search_done, n));
                } else if (r.error != null) {
                    liveBody.setText(R.string.search_failed);
                } else {
                    liveBody.setText(R.string.search_none);
                }
            }
        });

        if (!ctx.isEmpty()) {
            Msg sys = new Msg();
            sys.role = "system";
            sys.content = ctx;
            history.add(sys);
        }
        pendingSources = n > 0 ? domains(r.hits) : "";
        android.util.Log.d("DeepChat", "search q=" + searchQuery + " hits=" + r.hits.size()
                + "/" + n + " bytes=" + ctx.length() + " err=" + r.error);
    }

    /** 改写结果的基本体检：太短、纯数字、没有字母/汉字都当失败。 */
    private static boolean usableQuery(String q) {
        if (q == null) return false;
        String s = q.trim();
        if (s.length() < 3) return false;
        boolean hasWord = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetter(ch)) {
                hasWord = true;
                break;
            }
        }
        return hasWord;
    }

    private static String domains(List<WebSearch.Hit> hits) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hits.size() && i < 3; i++) {
            String d = WebSearch.domainOf(hits.get(i).url);
            if (d.isEmpty() || sb.indexOf(d) >= 0) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(d);
        }
        return sb.toString();
    }

    private void finishStream(String content, String reasoning, DeepSeekClient.Usage usage) {
        generating = false;
        client = null;
        updateActionButton();
        keepScreenOn(false);
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) text = getString(R.string.answer_empty);
        String think = reasoning == null ? "" : reasoning;
        int hit = usage == null ? 0 : usage.cacheHit;
        int miss = usage == null ? 0 : usage.cacheMiss;
        int prompt = usage == null ? 0 : usage.prompt;
        int completion = usage == null ? 0 : usage.completion;
        long id = db.addMessage(convId, "assistant", text, think,
                hit, miss, prompt, completion);
        Msg m = new Msg();
        m.id = id;
        m.convId = convId;
        m.role = "assistant";
        m.content = text;
        m.reasoning = think;
        m.cacheHit = hit;
        m.cacheMiss = miss;
        m.promptTokens = prompt;
        m.completionTokens = completion;
        messages.add(m);
        renderAll();
        String src = pendingSources;
        pendingSources = "";
        if (src != null && !src.isEmpty() && messageBox != null) {
            TextView line = Ui.text(this, getString(R.string.search_sources, src), 9,
                    Ui.color(this, R.color.md_sonar), false);
            line.setAlpha(0.7f);
            line.setPadding(dp(11), 0, 0, dp(8));
            messageBox.addView(line);
        }
        scrollBottomAfterLayout();
        android.util.Log.d("DeepChat", "finishStream speakNext=" + speakNext
                + " autoSpeak=" + Settings.autoSpeak(this)
                + " cacheHit=" + hit + " prompt=" + prompt);
        if (speakNext && Settings.autoSpeak(this)
                && !text.equals(getString(R.string.answer_empty))) {
            speak(m);
        }
        speakNext = false;
    }

    private void finishCancelled(String content, String reasoning) {
        generating = false;
        client = null;
        updateActionButton();
        keepScreenOn(false);
        if (content != null && !content.trim().isEmpty()) {
            long id = db.addMessage(convId, "assistant", content.trim(),
                    reasoning == null ? "" : reasoning);
            Msg m = new Msg();
            m.id = id;
            m.convId = convId;
            m.role = "assistant";
            m.content = content.trim();
            m.reasoning = reasoning == null ? "" : reasoning;
            messages.add(m);
        }
        renderAll();
        scrollBottomAfterLayout();
        Ui.toast(this, getString(R.string.err_cancelled));
        speakNext = false;
    }

    private void finishError(int messageRes, String detail) {
        generating = false;
        client = null;
        updateActionButton();
        keepScreenOn(false);
        if (liveContent != null && liveContent.length() > 0) {
            String partial = liveContent.toString().trim();
            if (!partial.isEmpty()) {
                long id = db.addMessage(convId, "assistant", partial,
                        liveReasoning == null ? "" : liveReasoning.toString());
                Msg m = new Msg();
                m.id = id;
                m.convId = convId;
                m.role = "assistant";
                m.content = partial;
                m.reasoning = liveReasoning == null ? "" : liveReasoning.toString();
                messages.add(m);
            }
        }
        renderAll();
        addErrorRow(friendly(messageRes, detail), messageRes == R.string.err_auth);
        scrollBottomAfterLayout();
        speakNext = false;
    }

    private void stopGeneration() {
        if (client != null) client.cancel();
    }

    private void regenerate() {
        if (generating || messages.isEmpty()) return;
        while (!messages.isEmpty() && !messages.get(messages.size() - 1).isUser()) {
            Msg last = messages.remove(messages.size() - 1);
            if (last.id > 0) db.deleteMessage(last.id);
        }
        if (messages.isEmpty() || !messages.get(messages.size() - 1).isUser()) {
            renderAll();
            return;
        }
        generating = true;
        renderAll();
        startStreamInternal();
    }

    // ---------------------------------------------------------------- 流式气泡

    private void addLiveRow() {
        liveOuter = Ui.column(this);
        liveOuter.setPadding(0, 0, 0, dp(10));

        LinearLayout block = Ui.column(this);
        block.setBackground(Ui.depthRule(this));
        block.setPadding(dp(11), dp(1), 0, dp(2));

        liveReasonCard = buildLiveReasonCard();
        liveReasonCard.setVisibility(View.GONE);
        block.addView(liveReasonCard);

        liveBody = assistantText("");
        block.addView(liveBody);

        liveOuter.addView(block);
        messageBox.addView(liveOuter);
        liveAppeared = false;
        liveLabelDone = false;
    }

    private LinearLayout buildLiveReasonCard() {
        int sonar = Ui.color(this, R.color.md_sonar);
        int muted = Ui.color(this, R.color.md_on_surface_variant);

        LinearLayout wrap = Ui.column(this);
        LinearLayout head = Ui.row(this);
        head.setPadding(0, dp(2), 0, dp(3));

        View dot = Ui.dot(this, sonar, 3);
        Ui.margins(dot, 0, 0, 5, 0);
        head.addView(dot);

        TextView label = Ui.text(this, getString(R.string.thinking), 9, sonar, true);
        liveReasonLabel = label;
        head.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_down);
        chevron.setColorFilter(sonar);
        liveReasonChevron = chevron;
        head.addView(chevron, new LinearLayout.LayoutParams(dp(12), dp(12)));

        liveReasonText = Ui.text(this, "", 9, muted, false);
        liveReasonText.setLineSpacing(dp(1.3f), 1f);
        liveReasonText.setPadding(0, dp(3), dp(4), dp(2));
        liveReasonText.setVisibility(View.GONE);

        wrap.addView(head);
        wrap.addView(liveReasonText);
        head.setClickable(true);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                liveReasonAuto = false;
                liveReasonExpanded = !liveReasonExpanded;
                liveReasonText.setVisibility(liveReasonExpanded ? View.VISIBLE : View.GONE);
                if (liveReasonExpanded) {
                    liveReasonText.setText(liveReasoning == null ? "" : liveReasoning);
                }
                chevron.animate().rotation(liveReasonExpanded ? 180 : 0)
                        .setDuration(150).start();
            }
        });
        return wrap;
    }

    private void scheduleFlush() {
        if (flushScheduled) return;
        flushScheduled = true;
        ui.postDelayed(flushRunnable, 60);
    }

    private final Runnable flushRunnable = new Runnable() {
        @Override
        public void run() {
            flushScheduled = false;
            if (liveBody == null) return;
            if (contentDirty) {
                String s = liveContent == null ? "" : liveContent.toString();
                android.text.SpannableStringBuilder sb =
                        new android.text.SpannableStringBuilder(s);
                int start = sb.length();
                sb.append('\u00A0');
                sb.setSpan(new android.text.style.BackgroundColorSpan(
                                Ui.color(ChatActivity.this, R.color.md_sonar)),
                        start, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                liveBody.setText(sb);
                if (!liveAppeared) {
                    liveAppeared = true;
                    liveBody.setAlpha(0f);
                    liveBody.setTranslationY(dp(3));
                    liveBody.animate().alpha(1f).translationY(0f).setDuration(180).start();
                }
                contentDirty = false;
            }
            if (reasonDirty && liveReasonExpanded && liveReasonText != null) {
                liveReasonText.setText(liveReasoning == null ? "" : liveReasoning);
                reasonDirty = false;
            }
            if (nearBottom()) scrollBottom();
        }
    };

    private void addErrorRow(String message, boolean auth) {
        LinearLayout card = Ui.column(this);
        card.setPadding(dp(11), dp(1), dp(0), dp(2));
        card.setBackground(Ui.depthRule(this, R.color.md_error));

        TextView t = Ui.text(this, message, 10.5f,
                Ui.color(this, R.color.md_error), false);
        card.addView(t);

        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams rlp = Ui.lp(this, -1, -2);
        rlp.topMargin = dp(2);
        card.addView(row, rlp);
        if (auth) {
            TextView setup = actionText(getString(R.string.setup_key),
                    Ui.color(this, R.color.md_error));
            setup.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSettings();
                }
            });
            row.addView(setup);
        }
        TextView retry = actionText(getString(R.string.regenerate),
                Ui.color(this, R.color.md_error));
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (messages.isEmpty()) return;
                if (!messages.get(messages.size() - 1).isUser()) return;
                generating = true;
                renderAll();
                startStreamInternal();
            }
        });
        row.addView(retry);

        LinearLayout.LayoutParams clp = Ui.lp(this, -1, -2);
        clp.topMargin = dp(2);
        messageBox.addView(card, clp);
    }

    // ---------------------------------------------------------------- 语音 / 朗读

    private void openVoice() {
        // 语音与朗读互斥：进录音前先掐掉正在合成/播放的朗读
        boolean wasSpeaking = tts.isPlaying() || speakingId >= 0;
        tts.stop();
        if (wasSpeaking) {
            speakingId = -1;
            if (!generating) {
                keepScreenOn(false);
                renderAll();
            }
        }
        if (generating) {
            Ui.toast(this, "正在回答，先停止再说话");
            return;
        }
        if (!Settings.hasKey(this)) {
            Ui.toast(this, getString(R.string.err_no_key));
            openSettings();
            return;
        }
        startActivityForResult(new Intent(this, VoiceActivity.class), REQ_VOICE);
    }

    private void toggleSpeak(Msg m) {
        if (!Settings.hasKey(this)) {
            Ui.toast(this, getString(R.string.err_no_key));
            return;
        }
        if (speakingId == m.id && tts.isPlaying()) {
            tts.stop();
            speakingId = -1;
            Ui.toast(this, "已停止朗读");
            renderAll();
            return;
        }
        speak(m);
    }

    private void speak(final Msg m) {
        speakingId = m.id;
        Ui.toast(this, getString(R.string.speaking));
        tts.speak(this, m.content, Settings.ttsVoice(this), new TtsPlayer.Listener() {
            @Override
            public void onStart() {
                // 保持屏幕常亮，播完即释放
                keepScreenOn(true);
            }

            @Override
            public void onDone() {
                keepScreenOn(false);
                if (speakingId == m.id) speakingId = -1;
                if (!generating) renderAll();
            }

            @Override
            public void onError(int messageRes, String detail) {
                keepScreenOn(false);
                if (speakingId == m.id) speakingId = -1;
                if (messageRes == R.string.err_tts) {
                    Ui.toast(ChatActivity.this, getString(R.string.err_tts,
                            detail == null ? "" : detail));
                } else {
                    Ui.toast(ChatActivity.this, friendly(messageRes, detail));
                }
            }
        });
    }

    // ---------------------------------------------------------------- 其它

    private void toggleModel() {
        if (generating) {
            Ui.toast(this, "正在回答，稍后再切换");
            return;
        }
        final java.util.List<Settings.Model> list = Settings.models(this);
        final Settings.Model cur = Settings.currentModel(this);
        if (list.size() <= 1) {
            Ui.toast(this, "只有 1 个模型，去设置里添加");
            openSettings();
            return;
        }

        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);
        int accent = Ui.color(this, R.color.md_primary);
        int sonar = Ui.color(this, R.color.md_sonar);

        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.round(this,
                Ui.color(this, R.color.md_surface_container), 16));
        box.setPadding(dp(8), dp(8), dp(8), dp(4));
        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this)
                .setView(box).create();

        for (final Settings.Model m : list) {
            LinearLayout row = Ui.row(this);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            row.setBackground(Ui.borderless(this));
            row.setClickable(true);
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, m.label(), 11, onSurface, true));
            col.addView(Ui.text(this, m.host(), 8.5f, variant, false));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            if (m.id.equals(cur.id)) row.addView(Ui.dot(this, sonar, 5));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Settings.setCurrentModel(ChatActivity.this, m.id);
                    modelChip.setText(Settings.modelLabel(ChatActivity.this));
                    haptic(8);
                    dlg.dismiss();
                }
            });
            box.addView(row);
        }

        TextView edit = Ui.text(this, "编辑模型…", 9.5f, accent, true);
        edit.setPadding(dp(8), dp(8), dp(8), dp(6));
        edit.setBackground(Ui.borderless(this));
        edit.setClickable(true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                openSettings();
            }
        });
        box.addView(edit);
        dlg.show();
    }

    private void openSettings() {
        startActivityForResult(new Intent(this, SettingsActivity.class), REQ_SETTINGS);
    }

    private void copy(String text) {
        if (text == null || text.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("deepchat", text));
            Ui.toast(this, getString(R.string.copied));
            haptic(8);
        }
    }

    private String friendly(int res, String detail) {
        if (res == R.string.err_generic || res == R.string.err_asr
                || res == R.string.err_tts) {
            return getString(res, detail == null ? "" : detail);
        }
        return getString(res);
    }

    private boolean nearBottom() {
        View child = scroll.getChildAt(0);
        if (child == null) return true;
        return child.getBottom() - (scroll.getScrollY() + scroll.getHeight()) < dp(56);
    }

    private void scrollBottom() {
        if (scroll == null) return;
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    /** 首次布局还没完成时，单次 fullScroll 可能停在顶部；补一帧再滚。 */
    private void scrollBottomAfterLayout() {
        scrollBottom();
        if (scroll == null) return;
        scroll.postDelayed(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        }, 90);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && input != null) {
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
    }

    private void keepScreenOn(boolean on) {
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            String text = data.getStringExtra("text");
            if (text == null || text.trim().isEmpty()) return;
            text = text.trim();
            input.setText(text);
            if (Settings.autoSend(this)) {
                sendVoice(text);
            } else {
                speakNext = false;
                input.setSelection(input.getText().length());
                input.requestFocus();
            }
            return;
        }
        if (requestCode == REQ_HISTORY && resultCode == RESULT_OK && data != null) {
            long id = data.getLongExtra("conv_id", -1);
            loadConversation(id);
            return;
        }
        if (requestCode == REQ_SETTINGS && resultCode == RESULT_OK && data != null) {
            if (data.getBooleanExtra("cleared", false)) {
                newChat();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (modelChip != null) modelChip.setText(Settings.modelLabel(this));
        webOn = Settings.webSearch(this);
        updateSearchButton();
        if (welcome != null && welcome.getVisibility() == View.VISIBLE) {
            updateWelcomeState();
        }
        if (convId > 0 && !generating && db.conversation(convId) == null) {
            loadConversation(-1);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        DeepSeekClient old = client;
        client = null;
        generating = false;
        if (old != null) old.cancel();
        tts.destroy();
        ui.removeCallbacksAndMessages(null);
    }
}
