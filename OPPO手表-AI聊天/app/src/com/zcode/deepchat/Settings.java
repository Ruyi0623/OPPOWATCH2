package com.zcode.deepchat;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** 深聊设置：API Key、模型、思考深度、语音、外观。 */
final class Settings {
    static final String MODEL_FLASH = "deepseek-flash";
    static final String MODEL_PRO = "deepseek-v4-pro";

    static final int EFFORT_OFF = 0;
    static final int EFFORT_LOW = 1;
    static final int EFFORT_HIGH = 2;

    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;

    static final String VOICE_STELLA = "stella";
    static final String VOICE_TIDE = "tide";

    private Settings() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("deepchat", Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- 接口

    static String apiKey(Context c) {
        try {
            String k = p(c).getString("api_key", "");
            return k == null ? "" : k.trim();
        } catch (ClassCastException e) {
            return "";
        }
    }

    static void setApiKey(Context c, String key) {
        p(c).edit().putString("api_key", key == null ? "" : key.trim()).apply();
    }

    static boolean hasKey(Context c) {
        Model m = currentModel(c);
        if (m != null && m.key != null && !m.key.trim().isEmpty()) return true;
        return !apiKey(c).isEmpty();
    }

    /** 输入栏的「联网」开关：只在打开时发起搜索。 */
    static boolean webSearch(Context c) {
        try {
            return p(c).getBoolean("web_search", false);
        } catch (ClassCastException e) {
            return false;
        }
    }

    static void setWebSearch(Context c, boolean on) {
        p(c).edit().putBoolean("web_search", on).apply();
    }

    /** 可选：填了就改走 JSON 搜索接口，留空走免费 Bing。 */
    static String searchKey(Context c) {
        try {
            String k = p(c).getString("search_key", "");
            return k == null ? "" : k.trim();
        } catch (ClassCastException e) {
            return "";
        }
    }

    static void setSearchKey(Context c, String key) {
        p(c).edit().putString("search_key", key == null ? "" : key.trim()).apply();
    }

    static String searchProvider(Context c) {
        String v;
        try {
            v = p(c).getString("search_provider", "bing");
        } catch (ClassCastException e) {
            v = "bing";
        }
        if (!"tavily".equals(v) && !"bocha".equals(v)) v = "bing";
        return v;
    }

    static void setSearchProvider(Context c, String provider) {
        p(c).edit().putString("search_provider", provider).apply();
    }

    // ---------------------------------------------------------------- 模型

    /** 一条可用的模型配置：显示名 + 模型 ID + Base URL + 独立 key。 */
    static final class Model {
        String id = "";
        String name = "";
        String model = "";
        String base = "";
        String key = "";

        /** 域名，用于列表里显示是哪家供应商。 */
        String host() {
            String s = base == null ? "" : base;
            int i = s.indexOf("://");
            if (i >= 0) s = s.substring(i + 3);
            int e = s.indexOf('/');
            if (e >= 0) s = s.substring(0, e);
            return s;
        }

        String label() {
            return name == null || name.isEmpty() ? model : name;
        }
    }

    static final String DEFAULT_BASE = "https://api.deepseek.com";
    private static final String MODELS = "models_v2";
    private static final String CURRENT_MODEL = "current_model";

    static java.util.List<Model> models(Context c) {
        java.util.List<Model> out = new java.util.ArrayList<Model>();
        String raw = null;
        try {
            raw = p(c).getString(MODELS, null);
        } catch (ClassCastException ignored) {
        }
        if (raw != null && !raw.isEmpty()) {
            try {
                org.json.JSONArray a = new org.json.JSONArray(raw);
                for (int i = 0; i < a.length(); i++) {
                    org.json.JSONObject o = a.getJSONObject(i);
                    Model m = new Model();
                    m.id = o.optString("id", "");
                    m.name = o.optString("name", "");
                    m.model = o.optString("model", "");
                    m.base = o.optString("base", "");
                    m.key = o.optString("key", "");
                    if (m.id.isEmpty()) m.id = newId();
                    if (m.base.isEmpty()) m.base = DEFAULT_BASE;
                    if (m.name.isEmpty()) m.name = m.model;
                    if (!m.model.isEmpty()) out.add(m);
                }
            } catch (Exception ignored) {
            }
        }
        if (out.isEmpty()) {
            // 默认条目不各自存 key，留空即回落到「接口密钥」里的主 Key
            Model flash = new Model();
            flash.id = newId();
            flash.name = "Flash";
            flash.model = MODEL_FLASH;
            flash.base = DEFAULT_BASE;
            Model pro = new Model();
            pro.id = newId();
            pro.name = "Pro";
            pro.model = MODEL_PRO;
            pro.base = DEFAULT_BASE;
            out.add(flash);
            out.add(pro);
            saveModels(c, out);
        }
        return out;
    }

    static void saveModels(Context c, java.util.List<Model> list) {
        org.json.JSONArray a = new org.json.JSONArray();
        for (Model m : list) {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("id", m.id);
                o.put("name", m.name);
                o.put("model", m.model);
                o.put("base", m.base);
                o.put("key", m.key);
                a.put(o);
            } catch (Exception ignored) {
            }
        }
        p(c).edit().putString(MODELS, a.toString()).apply();
    }

    static Model modelById(Context c, String id) {
        for (Model m : models(c)) {
            if (m.id.equals(id)) return m;
        }
        return null;
    }

    static Model currentModel(Context c) {
        String id = null;
        try {
            id = p(c).getString(CURRENT_MODEL, null);
        } catch (ClassCastException ignored) {
        }
        Model m = id == null ? null : modelById(c, id);
        if (m == null) {
            java.util.List<Model> all = models(c);
            m = all.get(0);
        }
        return m;
    }

    static void setCurrentModel(Context c, String id) {
        p(c).edit().putString(CURRENT_MODEL, id).apply();
    }

    static String modelLabel(Context c) {
        return currentModel(c).label();
    }

    /** 新增或更新；返回该条目 id。 */
    static String saveModel(Context c, Model m) {
        java.util.List<Model> all = models(c);
        if (m.id == null || m.id.isEmpty()) {
            m.id = newId();
            all.add(m);
        } else {
            boolean found = false;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id.equals(m.id)) {
                    all.set(i, m);
                    found = true;
                    break;
                }
            }
            if (!found) all.add(m);
        }
        saveModels(c, all);
        return m.id;
    }

    static void removeModel(Context c, String id) {
        java.util.List<Model> all = models(c);
        if (all.size() <= 1) return;
        String cur = currentModel(c).id;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(id)) {
                all.remove(i);
                break;
            }
        }
        saveModels(c, all);
        if (id.equals(cur)) setCurrentModel(c, all.get(0).id);
    }

    private static String newId() {
        return java.util.UUID.randomUUID().toString().substring(0, 8);
    }

    static int effort(Context c) {
        try {
            int e = p(c).getInt("effort", EFFORT_OFF);
            return Math.max(0, Math.min(2, e));
        } catch (ClassCastException e) {
            return EFFORT_OFF;
        }
    }

    static void setEffort(Context c, int effort) {
        p(c).edit().putInt("effort", Math.max(0, Math.min(2, effort))).apply();
    }

    /** 关闭思考时显式发 thinking:disabled；开启时用 reasoning_effort。 */
    static boolean thinkingOn(Context c) {
        return effort(c) != EFFORT_OFF;
    }

    static String reasoningEffort(Context c) {
        return effort(c) == EFFORT_HIGH ? "high" : "low";
    }

    static boolean autoSend(Context c) {
        try {
            return p(c).getBoolean("auto_send", true);
        } catch (ClassCastException e) {
            return true;
        }
    }

    static void setAutoSend(Context c, boolean on) {
        p(c).edit().putBoolean("auto_send", on).apply();
    }

    static boolean autoSpeak(Context c) {
        try {
            return p(c).getBoolean("auto_speak", true);
        } catch (ClassCastException e) {
            return true;
        }
    }

    static void setAutoSpeak(Context c, boolean on) {
        p(c).edit().putBoolean("auto_speak", on).apply();
    }

    static String ttsVoice(Context c) {
        String v;
        try {
            v = p(c).getString("tts_voice", VOICE_STELLA);
        } catch (ClassCastException e) {
            v = VOICE_STELLA;
        }
        if (!VOICE_STELLA.equals(v) && !VOICE_TIDE.equals(v)) v = VOICE_STELLA;
        return v;
    }

    static void setTtsVoice(Context c, String voice) {
        p(c).edit().putString("tts_voice", voice).apply();
    }

    // ---------------------------------------------------------------- 外观

    static int theme(Context c) {
        try {
            return p(c).getInt("theme", THEME_DARK);
        } catch (ClassCastException e) {
            return THEME_DARK;
        }
    }

    static void setTheme(Context c, int mode) {
        p(c).edit().putInt("theme", mode).apply();
    }

    static int themeGeneration(Context c) {
        try {
            return p(c).getInt("theme_gen", 0);
        } catch (ClassCastException e) {
            return 0;
        }
    }

    static void bumpThemeGeneration(Context c) {
        p(c).edit().putInt("theme_gen", themeGeneration(c) + 1).apply();
    }

    /** 按设置覆盖 UI 模式，让 values / values-night 资源正确切换。 */
    static Context wrap(Context base) {
        int mode = theme(base);
        if (mode == THEME_SYSTEM) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        int mask = Configuration.UI_MODE_NIGHT_MASK;
        int night = mode == THEME_DARK
                ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        cfg.uiMode = (cfg.uiMode & ~mask) | night;
        return base.createConfigurationContext(cfg);
    }
}
