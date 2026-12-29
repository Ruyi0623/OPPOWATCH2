# 深聊 · 联网搜索 Implementation Plan

> **For agentic workers:** 本计划按任务顺序实现；每个任务结束必须能独立验证。项目不是 git 仓库，**没有 commit 步骤**，用 `./app/build.sh` 编译通过作为该任务的回归门。

**Goal:** 给 DeepChat 加一个输入栏「联网」开关，开启后提问先在手表上做一次互联网搜索，把压缩后的网页摘要作为本轮上下文交给 DeepSeek，关闭时行为与旧版完全一致。

**Architecture:** 新增纯 Java 的 `WebSearch`（不 import `android.*`，可用桌面 JDK 直接跑解析测试），主通道抓 `cn.bing.com` 的 HTML、备用通道走可选 API key 的 JSON 接口；搜索结果只在本次请求的 messages 副本末尾追加一条 `role=system` 消息，不进数据库、不进历史，从而保住 `cacheFriendlyStart` 的前缀缓存。

**Tech Stack:** Java 8 源码级、Android API 27、`HttpURLConnection`、无 AndroidX / Gradle（`app/build.sh` 用 aapt2 + javac + d8 + apksigner）。

**Spec:** 本文件即设计（对应 2026-12-13 对话中已确认的方案：免费 Bing 默认 + 可选 API key 兜底、C 方案显式开关、结果 ≤5 条 / 摘要 120 字 / 总 ≤1.2KB / 同域名 ≤2 条）。

## Global Constraints

- 包名 `com.zcode.deepchat`，全部类保持 `final class` + 包内可见（与现有代码一致），不加新依赖。
- `WebSearch.java` **不得 import 任何 `android.*`**（要能用桌面 javac 独立编译测试）。
- 搜索结果只在本轮请求中出现，**不得写入 `library` 历史、不得写 `library.db`**。
- 关闭开关时**不得发出任何额外网络请求**。
- 上屏文本沿用现有声呐配色：搜索状态用 `R.color.md_sonar`，不要引入新颜色。
- 新建 UI 文案全部走 `res/values/strings.xml`，不硬编码中文。
- 每次改完执行 `cd app && ./build.sh`，产物 `deepchat-watch.apk` 必须能被 `apksigner verify` 通过。

## Review Focus

1. **无网络 / WiFi 关闭（`power.sh smooth` 会关 WiFi）**：开联网发送时必须提示失败并**照常给出普通回答**，不能卡在「正在搜索…」。
2. **Bing 反爬页 / 0 结果**：不得把空块或验证页正文拼进 prompt，也不得中断对话。
3. **摘要里的 HTML**：实体解码 + 标签剥离必须做；残留 `<`、`&` 或脚本片段进 prompt 会污染输出。
4. **连发两条消息**：第一个搜索线程的结果不得覆盖第二次请求（沿用 `if (client != c) return;` 保护）。
5. **开关关闭**：请求体与旧版逐字节一致（键顺序、无新增字段），缓存命中率不应下降。

---

### Task 1: `WebSearch` 核心（纯 Java）

**Files:**
- Create: `app/src/com/zcode/deepchat/WebSearch.java`
- Create: `app/tools/SearchParseTest.java`
- Fixture: `app/tools/fixtures/bing_weather.html`（已存在，勿改）

**Interfaces:**
- Consumes: 无
- Produces:
  - `static final class Hit { String title; String url; String snippet; }`
  - `static final class Result { java.util.List<Hit> hits; boolean fromApi; String error; }`
  - `static final int MAX_HITS = 5; MAX_SNIPPET = 120; MAX_BYTES = 1200; MAX_PER_DOMAIN = 2;`
  - `static Result search(String query, String apiKey, String provider)`
  - `static java.util.List<Hit> parseBing(String html)`
  - `static java.util.List<Hit> parseJson(String json)`（Tavily / 博查 共用）
  - `static String buildContext(java.util.List<Hit> hits)`（空结果返回 `""`）
  - `static String plain(String html)`（解实体 + 去标签 + 压空白）

- [ ] **Step 1: 写失败测试**

`app/tools/SearchParseTest.java`（`public final class SearchParseTest`，自带 `main`，失败用 `throw new AssertionError`）：

```java
import com.zcode.deepchat.WebSearch;
import java.nio.file.*;
import java.util.List;

public final class SearchParseTest {
    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }

    public static void main(String[] args) throws Exception {
        String html = new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8");

        List<WebSearch.Hit> hits = WebSearch.parseBing(html);
        check(hits.size() >= 3, "bing hits=" + hits.size());
        check(!hits.get(0).title.isEmpty(), "title empty");
        check(hits.get(0).url.startsWith("http"), "url=" + hits.get(0).url);
        check(!hits.get(0).snippet.contains("<"), "snippet still has tag: " + hits.get(0).snippet);
        check(!hits.get(0).title.contains("<strong>"), "title keeps <strong>");

        check(WebSearch.plain("a &amp; b &lt;i&gt; c").equals("a & b <i> c"), "entity decode");
        check(WebSearch.plain("<p>x</p>\n  <b>y</b>").equals("x y"), "tag strip");

        // 截断与预算：构造 12 条超长结果
        java.util.List<WebSearch.Hit> many = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            WebSearch.Hit h = new WebSearch.Hit();
            h.title = "标题" + i;
            h.url = "https://site" + (i % 3) + ".com/p" + i;
            h.snippet = new String(new char[400]).replace('\0', '字');
            many.add(h);
        }
        String ctx = WebSearch.buildContext(many);
        check(ctx.getBytes("UTF-8").length <= WebSearch.MAX_BYTES, "ctx bytes=" + ctx.getBytes("UTF-8").length);
        int lines = 0;
        for (String s : ctx.split("\n")) if (s.matches("^\\d+\\.\\s.*")) lines++;
        check(lines <= WebSearch.MAX_HITS, "lines=" + lines);
        int perDomain = 0;
        for (String s : ctx.split("\n")) if (s.startsWith("1. ") || s.contains("site0.com")) perDomain++;
        check(perDomain <= WebSearch.MAX_PER_DOMAIN + 3, "perDomain=" + perDomain);
        for (String s : ctx.split("\n")) check(s.length() <= 200, "line too long: " + s.length());

        check(WebSearch.buildContext(new java.util.ArrayList<WebSearch.Hit>()).isEmpty(), "empty ctx");
        System.out.println("OK hits=" + hits.size() + " ctx=" + ctx.getBytes("UTF-8").length + "B");
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

```bash
cd /home/ruyi/桌面/watch/OPPO手表-AI聊天/app
~/opt/jdk-17.0.21+9/bin/javac -encoding UTF-8 -d /tmp/wstest src/com/zcode/deepchat/WebSearch.java tools/SearchParseTest.java
```
Expected: `error: cannot find symbol ... class WebSearch`（文件尚不存在）。

- [ ] **Step 3: 实现 `WebSearch.java`**

要点（签名与常量已在 Interfaces 固定）：
- `search()`：`provider` 为 `"tavily"`/`"bocha"` 且 `apiKey` 非空 → POST JSON（`HttpURLConnection`，10s connect/read timeout，`User-Agent: Mozilla/5.0 (Linux; Android 8.1.0) ...`），异常或 0 结果 → 回退 Bing；`provider=bing` 或 key 为空 → `GET https://cn.bing.com/search?q=<URLEncoder UTF-8>&setlang=zh-CN`，头 `Accept-Language: zh-CN`。
- `parseBing()`：按 `<li class="b_algo"` 切块；块内含 `class="b_ad"` 的跳过；`<h2>…</h2>` 取标题并 `plain()`；`href="(http[^"]+)"` 取 URL；`class="b_caption"` 里的 `<p…>…</p>` 取摘要，取不到就退到块内第一个 `<p`。
- `parseJson()`：用最小 JSON 取字段助手 `jstr(json, key, from)`（找 `"key":"`，处理 `\"` 转义）取 `title`/`url`/`content|snippet`；不做完整 JSON 解析（避免引入 android 的 `JSONObject`）。
- `buildContext()`：逐条 `plain()` → 摘要截 120 字 → 同域名（`domainOf(url)`，取 host 去 `www.`）最多 2 条 → 最多 5 条 → 拼 `"1. 标题\n   摘要\n   来源: domain\n"` → 总字节超 1200 就停；全空返回 `""`。
- 任何 IO/解析异常：`Result.error` 记一行简短原因，`hits` 为空，**不抛**。

- [ ] **Step 4: 跑测试确认通过**

```bash
cd /home/ruyi/桌面/watch/OPPO手表-AI聊天/app
~/opt/jdk-17.0.21+9/bin/javac -encoding UTF-8 -d /tmp/wstest src/com/zcode/deepchat/WebSearch.java tools/SearchParseTest.java \
  && ~/opt/jdk-17.0.21+9/bin/java -cp /tmp/wstest SearchParseTest tools/fixtures/bing_weather.html
```
Expected: 以 `OK hits=` 开头、退出码 0。

- [ ] **Step 5: 构建**

`cd app && ./build.sh` → 末行 `apksigner verify` 无 ERROR。

---

### Task 2: 字符串与图标资源

**Files:**
- Modify: `app/res/values/strings.xml`
- Create: `app/res/drawable/ic_globe.xml`

**Interfaces:**
- Produces: `R.string.search_toggle` / `search_on` / `search_off` / `search_searching` / `search_done`(`%1$d`) / `search_none` / `search_failed` / `search_sources`(`%1$s`) / `search_section` / `search_provider_bing` / `search_provider_tavily` / `search_provider_bocha` / `search_key_hint` / `search_hint` / `R.drawable.ic_globe`

- [ ] **Step 1: 加字符串**（`strings.xml` 同风格 `translatable` 缺省，中文）

```
search_toggle = 联网
search_on = 联网 · 开
search_off = 联网 · 关
search_searching = 正在搜索…
search_done = 已获取 %1$d 条
search_none = 没搜到相关结果
search_failed = 搜索失败，直接回答
search_sources = 来源 %1$s
search_section = 联网搜索
search_provider_bing = 免费 Bing
search_provider_tavily = Tavily
search_provider_bocha = 博查
search_key_hint = 搜索 API Key（可留空）
search_hint = 只在开关打开时搜索；结果仅用于本次回答
```

- [ ] **Step 2: 加图标** `ic_globe.xml`：24dp viewport 的线框地球（两段 path：圆 + 一条经线一条纬线），`android:fillColor="#00000000"` + `strokeColor="#FFFFFFFF"`、`strokeWidth` 1.6，与 `ic_history.xml` 一致的写法。

- [ ] **Step 3: 构建** `cd app && ./build.sh`，Expected: 通过（资源未引用也不报错）。

---

### Task 3: `Settings` 新增联网键

**Files:**
- Modify: `app/src/com/zcode/deepchat/Settings.java`（在「接口」区末尾，`hasKey` 之后）

**Interfaces:**
- Produces:
  - `static boolean webSearch(Context c)` — 默认 `false`
  - `static void setWebSearch(Context c, boolean on)`
  - `static String searchKey(Context c)` — 默认 `""`，`trim()` 过
  - `static void setSearchKey(Context c, String key)`
  - `static String searchProvider(Context c)` — `"bing"|"tavily"|"bocha"`，默认 `"bing"`
  - `static void setSearchProvider(Context c, String provider)`

- [ ] **Step 1: 实现** 六个方法，全部沿用文件里已有的 `p(c).getString/getBoolean` + `ClassCastException` 兜底写法；`searchProvider` 对未知值回落到 `"bing"`。
- [ ] **Step 2: 构建** `cd app && ./build.sh`，Expected: 通过。

---

### Task 4: `ChatActivity` 接线

**Files:**
- Modify: `app/src/com/zcode/deepchat/ChatActivity.java`

**Interfaces:**
- Consumes: `Settings.webSearch/searchKey/searchProvider`、`WebSearch.search/buildContext`
- Produces: 无对外接口；内部新增 `private ImageView searchBtn;`、`private boolean webOn;`、`private void updateSearchButton()`、`private String runSearch(String query)`

- [ ] **Step 1: 输入栏加按钮**

在 `buildInputBar` 里 `bar.addView(actionBtn, slp)` **之前**插入 `searchBtn`：`Ui.iconButton(this, R.drawable.ic_globe, color)`，尺寸沿用 36dp，点击 → 取反 `Settings.setWebSearch`、`updateSearchButton()`、`haptic(6)`、`Ui.toast` 显示 `search_on`/`search_off`。

- [ ] **Step 2: 按钮状态**

`updateSearchButton()`：开 → `ColorFilter` 用 `Ui.color(this, R.color.md_sonar)`、`setAlpha(1f)`、contentDescription `search_on`；关 → `md_on_surface_variant` 色、`alpha 0.55f`、`search_off`。`onResume()` 与 `onCreate` 末尾都调用一次（设置页可能改过）。

- [ ] **Step 3: 搜索前置**

把现有 `startStreamInternal()` 的线程体拆成 `private void runRequest(final DeepSeekClient c, final List<Msg> history, final String key, final String model, final int effort)`，线程里改为：

```
String ctx = "";
if (webOn) {
    ui.post(() -> { if (client == c) liveBody.setText(R.string.search_searching); });
    ctx = runSearch(lastUserText);      // 阻塞，内部已 try/catch，永不为 null
    final int n = ...;                  // 交给 list 里的回调计数
}
if (!ctx.isEmpty()) { Msg s = new Msg(); s.role = "system"; s.content = ctx; history.add(s); }
runRequest(c, history, key, model, effort);
```

`runSearch()` 内部：调 `WebSearch.search(lastUserText, Settings.searchKey(/*context*/), Settings.searchProvider(/*context*/))`，用 `ui.post` 把状态写进 `liveBody`：有结果 → `search_done` 带条数；0 条 → `search_none`；`error` 非空 → `search_failed`。追加的消息必须是 **history 副本的末尾**，不能进 `messages`。

- [ ] **Step 4: 来源行**

`onDone` 里若本轮有搜索结果，在缓存行上方插一行 `TextView`（`Ui.text(this, getString(R.string.search_sources, domains), 9, sonarColor, false)`，`alpha 0.7`）；`domains` 取前 3 个 host 用 `·` 连。只渲染一次，不存库。

- [ ] **Step 5: 关闭开关零开销验证**

在 `sendInternal()` 里 `webOn == false` 时走原路径，`runSearch` 完全不被调用。

- [ ] **Step 6: 构建** `cd app && ./build.sh`，Expected: 通过；APK 体积增长应 < 30KB。

---

### Task 5: `SettingsActivity` 联网搜索分组

**Files:**
- Modify: `app/src/com/zcode/deepchat/SettingsActivity.java`（在 `buildVoiceSection` 之后插入 `buildSearchSection`，并在 `buildUi()` 里按现有顺序调用）

**Interfaces:**
- Consumes: Task 3 的 Settings 方法、Task 2 的字符串

- [ ] **Step 1: 开关行**

`Switch sw = new Switch(this); sw.setChecked(Settings.webSearch(this)); sw.setOnCheckedChangeListener(...)` → `setWebSearch` + `updateSearchRowState()`；用现有 `switchRow(label, sw)` 加进分组。

- [ ] **Step 2: 服务商分段**

复用现有 `segment(String[] labels, SegmentListener)`：`{免费 Bing, Tavily, 博查}`，选择后 `Settings.setSearchProvider`，并在 `"bing"` 时隐藏 key 输入行。

- [ ] **Step 3: 可选 key 输入**

一个 `EditText`（单行、`TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_PASSWORD`、hint `search_key_hint`、现有 `keyInput` 的样式复用），`TextWatcher` 失焦/回车时 `Settings.setSearchKey`；上方一行说明 `search_hint`（`md_on_surface_variant`，10sp）。

- [ ] **Step 4: 构建** `cd app && ./build.sh`，Expected: 通过。

---

### Task 6: 装机实测

**Files:** 无

**Interfaces:** 无

- [ ] **Step 1: 安装** `cd app && ./build.sh && cd .. && ./install.sh`（`install.sh` 会 `adb install -r` + 授权麦克风 + 启动）。
- [ ] **Step 2: 打开 WiFi**（`power.sh smooth` 会关掉）：`adb shell svc wifi enable`；确认 `adb shell dumpsys connectivity | grep "NetworkAgentInfo.*CONNECTED"` 有输出。
- [ ] **Step 3: 手表端手测**（逐条记录结果）：
  1. 关开关 → 问「今天北京天气」→ 应得到旧版的「无法获取」式回答，日志无 bing 请求。
  2. 开开关 → 同问题 → 应显示「正在搜索…」→「已获取 N 条」→ 回答里含温度/天气且带「来源 …」。
  3. 开开关 + 断网（`adb shell svc wifi disable`）→ 应提示 `search_failed` 并照常回答。
  4. 搜一个无结果词（例如随机字符串）→ `search_none`，对话继续。
  5. 连续发两条 → 第二条的答案不被第一条的搜索结果污染。
- [ ] **Step 4: 缓存回归**：同一会话连问两次普通问题，第二条仍显示缓存命中（数值可下降但非 0）。

---

## 自检

- 覆盖：开关（Task 4）、Bing 抓取（1）、API key 兜底（1、5）、预算/剪枝（1）、不落库（4 Step 3）、状态与来源展示（4）、设置入口（5）、实测（6）。无遗漏。
- 类型一致：`WebSearch.Hit/Result`、`buildContext`、`MAX_*` 常量在 Task 1 定义后被 4、6 引用；`Settings.webSearch/searchKey/searchProvider` 在 Task 3 定义后被 4、5 引用。
- Review Focus 五项分别落在 Task 4 Step 3/6、Task 1 Step 3（plain/异常吞掉）、Task 4 Step 1（client 保护）、Task 4 Step 5。
