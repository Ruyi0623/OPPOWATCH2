package com.zcode.deepchat;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 单个模型条目的编辑页：名称 / 模型 ID / Base URL / API Key。 */
public class ModelEditActivity extends ThemedActivity {

    static final String EXTRA_ID = "model_id";

    private EditText nameInput;
    private EditText modelInput;
    private EditText baseInput;
    private EditText keyInput;
    private TextView deleteBtn;

    private String editingId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        editingId = getIntent().getStringExtra(EXTRA_ID);
        if (editingId == null) editingId = "";
        buildUi();
        load();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void buildUi() {
        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);
        int accent = Ui.color(this, R.color.md_primary);

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(surface);
        page.addView(Ui.topBar(this,
                editingId.isEmpty() ? "添加模型" : "编辑模型", true, null));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout content = Ui.column(this);
        content.setPadding(dp(12), dp(4), dp(12), dp(16));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));

        nameInput = field(content, getString(R.string.model_name), onSurface, variant);
        modelInput = field(content, getString(R.string.model_id), onSurface, variant);
        baseInput = field(content, getString(R.string.model_base), onSurface, variant);
        keyInput = field(content, getString(R.string.model_key), onSurface, variant);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        if (editingId.isEmpty()) {
            LinearLayout presets = Ui.row(this);
            LinearLayout.LayoutParams plp = Ui.lp(this, -1, -2);
            plp.topMargin = dp(10);
            content.addView(presets, plp);
            presets.addView(preset(getString(R.string.model_preset_deepseek),
                    "DeepSeek", "deepseek-chat", Settings.DEFAULT_BASE, accent));
            presets.addView(preset(getString(R.string.model_preset_zhipu),
                    "智谱 GLM", "glm-4.6",
                    "https://open.bigmodel.cn/api/paas/v4", accent));
        }

        TextView save = Ui.text(this, getString(R.string.save), 11, accent, true);
        save.setPadding(dp(4), dp(12), dp(4), dp(12));
        save.setBackground(Ui.borderless(this));
        save.setClickable(true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        content.addView(save);

        deleteBtn = Ui.text(this, getString(R.string.delete), 10.5f,
                Ui.color(this, R.color.md_error), false);
        deleteBtn.setPadding(dp(4), dp(10), dp(4), dp(10));
        deleteBtn.setBackground(Ui.borderless(this));
        deleteBtn.setClickable(true);
        deleteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete();
            }
        });
        content.addView(deleteBtn);

        setContentView(page);
    }

    private EditText field(LinearLayout parent, String label, int onSurface, int variant) {
        TextView t = Ui.text(this, label, 9, variant, false);
        LinearLayout.LayoutParams tlp = Ui.lp(this, -1, -2);
        tlp.topMargin = dp(10);
        tlp.bottomMargin = dp(4);
        parent.addView(t, tlp);

        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(11);
        e.setTextColor(onSurface);
        e.setHintTextColor(variant);
        e.setPadding(dp(10), dp(7), dp(10), dp(7));
        e.setBackground(Ui.round(this, Ui.color(this,
                R.color.md_surface_container_high), 10));
        parent.addView(e, Ui.lp(this, -1, -2));
        return e;
    }

    private TextView preset(String label, final String name, final String model,
                            final String base, int accent) {
        TextView t = Ui.text(this, label, 9.5f, accent, true);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        t.setBackground(Ui.borderless(this));
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (nameInput.getText().toString().trim().isEmpty()) {
                    nameInput.setText(name);
                }
                modelInput.setText(model);
                baseInput.setText(base);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(10);
        t.setLayoutParams(lp);
        return t;
    }

    private void load() {
        if (editingId.isEmpty()) {
            baseInput.setText(Settings.DEFAULT_BASE);
            deleteBtn.setVisibility(View.GONE);
            return;
        }
        Settings.Model m = Settings.modelById(this, editingId);
        if (m == null) {
            deleteBtn.setVisibility(View.GONE);
            return;
        }
        nameInput.setText(m.name);
        modelInput.setText(m.model);
        baseInput.setText(m.base);
        keyInput.setText(m.key);
        deleteBtn.setVisibility(View.VISIBLE);
    }

    private void save() {
        String model = modelInput.getText().toString().trim();
        if (model.isEmpty()) {
            Ui.toast(this, getString(R.string.model_need_id));
            return;
        }
        String base = baseInput.getText().toString().trim();
        if (base.isEmpty()) base = Settings.DEFAULT_BASE;
        if (!base.startsWith("http")) {
            Ui.toast(this, getString(R.string.model_need_base));
            return;
        }
        Settings.Model m = new Settings.Model();
        m.id = editingId;
        m.model = model;
        m.name = nameInput.getText().toString().trim();
        if (m.name.isEmpty()) m.name = model;
        m.base = base;
        m.key = keyInput.getText().toString().trim();
        String id = Settings.saveModel(this, m);
        if (editingId.isEmpty()) Settings.setCurrentModel(this, id);
        haptic(8);
        Ui.toast(this, getString(R.string.model_saved));
        finish();
    }

    private void confirmDelete() {
        if (Settings.models(this).size() <= 1) {
            Ui.toast(this, getString(R.string.model_last));
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete) + " " + modelInput.getText() + "?")
                .setNegativeButton(getString(R.string.cancel), null)
                .setPositiveButton(getString(R.string.delete), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Settings.removeModel(ModelEditActivity.this, editingId);
                        Ui.toast(ModelEditActivity.this, getString(R.string.model_deleted));
                        finish();
                    }
                })
                .show();
    }
}
