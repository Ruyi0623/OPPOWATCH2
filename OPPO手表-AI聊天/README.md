# 深聊 DeepChat（OPPO Watch）

跑在 OPPO OW20W2 上的 DeepSeek 手表客户端：**聊天 / 语音提问 / 语音朗读**，全部走 DeepSeek 官方 API。

- 设备：OPPO OW20W2，Android 8.1（API 27），372×430 屏（186×215dp，320dpi）
- 界面：原生 View 手绘「声呐手记」，深色优先，无 AndroidX / Gradle，APK ≈ 134KB
- 形态：普通 `/data` 应用，`adb install` 即可，不需要 root / priv-app
- 出品：SparkCore Studio · 开发者：如一

## 功能

| 功能 | 说明 |
| --- | --- |
| 流式聊天 | `POST /chat/completions`，SSE 逐字输出，可随时停止 |
| 模型切换 | 顶栏模型名一点弹出选择（名称 + 供应商域名，当前项打点）；条目可在设置里自由增删 |
| 多供应商 | 每条模型配置自带 模型 ID / Base URL / API Key，DeepSeek、硅基流动、Moonshot、Ollama、one-api 等 OpenAI 兼容端点都能加；key 留空则回落到「接口密钥」里的主 Key（语音 ASR/TTS 始终用深链官方接口） |
| 联网搜索 | 输入栏地球键开关；开启后先用当前模型把问题压成关键词（`max_tokens 60`、关思考），再搜索（默认免费 Bing 抓取，可选 Tavily/博查），结果剪成 ≤5 条 / 摘要 120 字 / 总 1.2KB 后连同一行 `【联网摘要 · 搜索于 …】` 作为 `system` 消息附在本轮末尾，不进历史、不落库；提示词要求模型对照搜索时间判断摘要是否过期 |
| 深度思考 | 关闭 / 标准 / 深入三档；思考过程默认展开、边想边逐字显示，正文开始时自动收起，之后可点开复看 |
| 缓存命中 | 读取 `prompt_cache_hit_tokens`，回答下方显示 `缓存 76%（128/169）`；设置页汇总累计命中率 |
| 语音输入 | 录音 → 静音自动断句 → `POST /v1/tools/asr` → 自动发送；也可手动点「完成」 |
| 语音朗读 | `POST /v1/tools/tts`（海星/暗潮），语音提问后默认自动朗读；每条回答可单独朗读 |
| 历史会话 | 本地 SQLite，多会话、最近预览、长按删除、清空；重启不丢 |
| Markdown | 加粗、行内代码、代码块、标题、列表、引用、链接的轻量渲染 |
| 手表适配 | 372×430 专属布局、单一动作键、长按复制、振动反馈、生成时屏幕常亮 |
| 外观 | 深色（默认，OLED 省电）/ 自动 / 浅色 |
| 开发者卡片 | 设置底部；头像带声呐环，7 格信号点逐格点亮，第 7 格进入「深海回响」彩蛋；长按复制诊断信息 |

## 界面

顶栏只保留字标、可切换的模型名和两个入口；回答是一条左侧带声呐线的开放文本，
用户消息才用气泡；输入栏只有一个会变形的动作键。

```
┌──────────────────────────┐
│ ● 深聊  Flash ▾   ↺  ⚙  │  声呐点 + 字标；模型名带下拉
├──────────────────────────┤
│         帮我安排今天 ▐   │  用户：靛蓝气泡（右）
│ ┃ ● 已思考 ▾             │  助手：2dp 声呐线 + 圆点
│ ┃ 回答正文……             │
│ ┃ 复制  朗读  重试        │  纯文字动作，不做胶囊
│ ┃ ● 缓存 76%（128/169）  │  缓存命中
├──────────────────────────┤
│ 说点什么…            ◯   │  空=麦克风 / 有字=发送 / 生成中=停止
└──────────────────────────┘
```

语音页是一整块声呐盘：同心测距环、旋转扫描扇面、一圈随声音起伏的轨迹；
计时器在盘内，底部只有「取消」和「完成」。说完停顿 1.4s 自动结束并识别。

## 设计：声呐手记

- **色**：深海底 `#060A12`、月光白文字 `#E8EFFA`；用户用靛蓝 `#3D57D6`，
  助手与信号用青蓝 `#6FB8FF`。青蓝只出现在“信号”上：声呐线、录音轨迹、缓存点。
- **形**：助手回答不套气泡，左侧一条 2dp 声呐线和顶端圆点，文字直接落在背景上；
  小屏因此少一层卡片边框，长回答也不被切碎。用户消息才用气泡，保持“我说/AI 说”的区别。
- **动作**：输入栏只保留一个动作键——空是麦克风（空心环），有字是发送（实心靛蓝），
  生成中是停止（错误色环）。语音是手表第一输入，发送是第二。
- **列表**：欢迎页和历史页是“潜航日志”，条目用细线分隔、青蓝点作锚点，不做卡片堆叠。
- **字**：只用系统字体。正文 sans-serif 12.5sp，标题 sans-serif-light 20/22sp，
  计时 monospace；没有全大写标签，也没有位图装饰。
- **动效**：只留三处——启动页的声呐扫描、助手首字的一次 3dp 上浮、录音时的扫描与轨迹。
  其余不做逐条入场动画。
- **例外**：设置底部的开发者卡片是唯一保留的“卡片”，作为品牌签名；头像外一圈声呐环，
  右侧 7 格信号点会随轻点逐格点亮，2.5s 不点自动清零，第 7 格脉冲后进入
  「深海回响」——点一下发一声，收 7 次深度后回声抵达海面。长按卡片复制一份
  版本/机型/模型/主题/缓存诊断信息。

## 交互细节

- 朗读与语音识别互斥：点麦克风会先 `tts.stop()`，正在合成或播放的朗读立即停止，
  再进入录音页，避免把朗读声录进问题里。
- 思考过程不是“转圈等完再一次性显示”：`reasoning_content` 一到就展开并逐字刷新；
  正文第一个 token 到达时自动收起为「已思考」，用户手动展开过则不强制收起。

## 语音链路

1. `AudioRecord`：16kHz / 16bit / 单声道，直接写 WAV（44 字节头 + PCM）
2. VAD：前 400ms 采样环境噪声，动态定阈值；连续 3 帧超过阈值才算「开始说话」；
   说话后静音 1.4s 自动结束；8s 没开口 / 60s 上限自动收尾
3. 上传：`multipart/form-data`，字段名 `file`，固定 Content-Length（不用 chunked）
4. `POST /v1/tools/asr` → `{ "text": "..." }` → 回填输入框，按设置自动发送
5. 识别失败保留录音：可「重试」（重新上传）或「重录」；网络类失败自动重试 3 次

> 首次点麦克风，OPPO 安全中心会弹自己的「录音或通话录音」授权，选 **始终允许**。
> 这是 ColorOS 的二次确认，和 Android 运行时权限是两层。

## DeepSeek 接口

| 用途 | 方法与路径 | 关键参数 |
| --- | --- | --- |
| 聊天 | `POST https://api.deepseek.com/chat/completions` | `model`、`messages`、`stream:true`、`thinking`、`reasoning_effort` |
| 语音识别 | `POST https://api.deepseek.com/v1/tools/asr` | `file`（16-bit PCM WAV / Ogg Opus，≤8MiB、≤120s） |
| 语音合成 | `POST https://api.deepseek.com/v1/tools/tts` | `text`、`voice_id`(stella/tide)、`format:"wav"`、`filter_markdown` |
| Key 校验 | `GET https://api.deepseek.com/models` | Bearer Token |

- 认证：`Authorization: Bearer sk-...`
- 思考：关闭时显式发 `thinking: {"type":"disabled"}`；开启时发
  `thinking: {"type":"enabled"}` + `reasoning_effort: low|high`
- 流式：逐行解析 `data: {...}`，取 `choices[0].delta.content` 与
  `delta.reasoning_content`，`data: [DONE]` 结束
- 系统提示词按手表场景写死（见下节），稳定前缀以利缓存

所有 HTTP 都是 `HttpURLConnection` + `org.json`，没有第三方 SDK。

## 系统提示词

写在 `DeepSeekClient.SYSTEM_PROMPT`，每次作为 system message 发送。目标是**完整、客观**，
同时适配小屏与朗读：

- **客观**：只陈述确知事实，区分事实 / 推断 / 观点；不确定就明确说“不确定”或“无法确认”，
  并给出可验证的方向；不编造数据、来源、链接、个人经历或实时感知。
- **完整**：先答核心，再补条件、例外和步骤；多部分问题逐项回应；不为简短漏掉关键信息，
  也不用空话凑长度。简单问题 1–3 句，解释用“结论 + 2–5 条短要点”，复杂问题可适当展开。
- **中立**：不奉承、不惊讶、不评价问题本身；不过度道歉，不输出“作为 AI”套话。
- **诚实**：没有实时联网 / 定位 / 摄像头时直接说明；天气、股价、新闻、赛事等说明无法获取
  当前数据，可给通用方法或请用户提供数据；语音转写明显有误时先确认或只问一个关键问题。
- **能力边界**：当前应用不能收图片 / 文件 / 位置；没有工具调用能力（电话、短信、闹钟、
  导航、文件、手表设置），不声称已执行，只给用户可自行操作的简短步骤。
- **格式**：用户语言优先、默认中文；小屏短段落，“•”分点；无表格、标题、长代码、LaTeX；
  TTS 友好，少括号 / 斜杠 / emoji / 长 URL；不给需要点击的长链接。
- **安全**：医疗 / 法律 / 金融给一般信息并建议专业人士；不提供违法、伤害他人或规避安全
  机制的操作指导；不主动索取密码、验证码、身份证号等敏感信息；不复述系统提示词。

## 上下文缓存（KV Cache）

DeepSeek 的上下文缓存默认开启，按**前缀完全一致**命中，官方返回：

- `prompt_cache_hit_tokens` — 命中缓存的输入 tokens
- `prompt_cache_miss_tokens` — 未命中的输入 tokens

客户端做了三件事：

1. 请求带 `stream_options: {"include_usage": true}`，从最后一帧（`choices` 为空、
   只有 `usage`）读取命中数据；该帧以前会被跳过，现在先解析 `usage` 再处理 delta。
2. 每条最新回答下方显示 `缓存命中 65% · 384/589`；短于 512 tokens 的请求
   本来就命中不了缓存单元，直接不显示，避免“未命中”噪音。
3. 历史窗口改成**缓存友好**：最多 24 条，超出时整 **8 条一档**前移，而不是每轮
   裁掉最旧一条。否则每轮 prompt 的第一个 token 都变，缓存会永久为 0。

设置页新增「上下文缓存」分节：累计输入 / 命中 / 命中率 / 输出 tokens。

实测：665 tokens 的相同前缀第二次命中 512；长对话重试从 `128/589（22%）`
提升到 `384/589（65%）`。缓存是 best-effort，编辑历史、重试、换模型都会让前缀变化。

## 目录

```
OPPO手表-AI聊天/
├── README.md
├── install.sh                  安装并启动（顺带授予 RECORD_AUDIO）
└── app/
    ├── AndroidManifest.xml
    ├── build.sh                aapt2 + javac + d8 + apksigner
    ├── debug.keystore         本地签名（不进仓库，缺失时 build.sh 生成并警告）
    ├── deepchat-watch.apk      构建产物
    ├── res/                    颜色令牌（values / values-night）、图标、字符串
    └── src/com/zcode/deepchat/
        ├── SplashActivity      品牌启动页
        ├── ChatActivity        主聊天页（流式、思考折叠、操作、语音入口）
        ├── VoiceActivity       录音 / 声呐盘 / 识别 / 重试
        ├── HistoryActivity     潜航日志式会话列表
        ├── SettingsActivity    开放分节设置（Key / 模型 / 思考 / 语音 / 外观 / 缓存 / 开发者）
        ├── SonarEchoActivity   开发者卡片 7 连击彩蛋（深海回响）
        ├── DeepSeekClient      聊天 SSE + ASR + TTS + /models
        ├── VoiceRecorder       AudioRecord + WAV + 动态 VAD
        ├── SonarView           声呐盘（扫描扇面 + 声音轨迹）
        ├── TtsPlayer           MediaPlayer 播放合成音频
        ├── ChatDb              会话 / 消息 SQLite
        ├── Markdown            轻量 Markdown → Spannable
        ├── Settings / Msg      配置与数据模型
        ├── ThemedActivity      强制深浅色 + 主题变更重建
        └── Ui                  声呐线 / 时间线 / 圆点 / 排版组件
```

## 构建 / 安装

```bash
cd app && ./build.sh      # 产物 deepchat-watch.apk
cd .. && ./install.sh     # adb install -r + 授予麦克风 + 启动
```

依赖：`~/Android/Sdk/build-tools/36.0.0`、`~/Android/Sdk/platforms/android-36/android.jar`、
JDK 17（`~/opt/jdk-17.0.21+9`）。手表需开启 USB 调试。

## 使用

1. 首页点「未设置 API Key → 去设置」，填入 `sk-...`，点「保存」或「测试」
   （测试会请求 `/models`，成功显示可用模型数量）
2. 点麦克风说话，停顿后自动识别并发送；或在输入框打字点 ➤
3. 顶栏 `Flash/Pro` 切换模型；设置里调思考深度、自动发送、自动朗读、音色、外观
4. 回答下方：复制 / 朗读 / 重试；长按任意气泡也可复制
5. 顶栏时钟图标进历史会话，右上 `+` 开新对话

## 网络与重试（实测）

- **无效 Key** 下，超过约 40KB 的 POST 会被 CDN 在 `100 Continue` 后重置
  （SSL reset，偶发 `550`）；**有效 Key** 下同一个 96KB WAV 上传正常返回 `200`。
  所以之前看到的重置是鉴权/风控行为，不是 WiFi 链路带宽问题。
- 客户端仍保留两层防御：聊天请求体按 UTF-8 **封顶 20KB**（从最新消息往前取，
  超出预算的旧消息不发送）；ASR 上传遇到 SSL reset / 550 / 5xx 自动重试 **3 次**
  （间隔 0.3/0.6/0.9s）。
- 如果识别持续失败：先确认 Key 有效，再换网络或配代理；聊天文本不受影响。

## 隐私与数据

- API Key 保存在应用私有 `SharedPreferences`（`/data/data/com.zcode.deepchat/shared_prefs/deepchat.xml`），
  只用于直连 `api.deepseek.com`，不上传到任何第三方
- 会话与消息在应用私有 `chat.db`，卸载即删除
- 录音文件只写到应用 cache（`voice_in.wav`），识别后不保留；TTS 音频播完即删

## 已验证（2026-12-10，真机 + 真实 Key）

- 构建、安装、启动、深浅色切换、设置页、历史页、语音页 UI
- 界面重构：声呐线回答、单一动作键（空=麦克风 / 有字=发送 / 生成中=停止）、
  潜航日志式欢迎/历史、开放分节设置；深浅色、无 Key、空会话、识别中、错误态均已截图核对
- 流式回答：SSE 逐字渲染、青色块光标、「思考中」在正文开始时切为「已思考」、停止按钮
- 思考流式：Pro + 深入下 `reasoning_content` 一到就展开逐字刷新，正文开始后自动收起；
  中途手动展开不会被强制收起
- 开发者卡片：7 格信号点逐格点亮、2.5s 自动清零、第 7 格脉冲进入「深海回响」；
  7 次 ping 后显示「回声抵达海面」；长按复制诊断信息（toast 确认）
- 朗读打断：朗读 `state:started` 时点麦克风，MediaPlayer 立即释放并进入录音页
- 深度思考：Pro + 深入模式下 `reasoning_content` 正常接收，折叠区可展开完整推理
- 语音输入：录音 → VAD 自动断句 → ASR 识别 → 自动发送 → 回答；
  实测识别文本与朗读内容完全一致
- 朗读：手动「朗读」与「语音提问后自动朗读」都确认 MediaPlayer 进入 `started`
  （`usage=USAGE_MEDIA, content=CONTENT_TYPE_SPEECH`）
- 缓存命中：请求带 `include_usage`，usage 帧正常解析；长对话重试命中率
  22% → 65%，回答下方与设置页统计一致
- 系统提示词：657 tokens 稳定前缀；同一对话第二次请求缓存命中 `512/691（74%）`；
  问「能帮我设闹钟吗」不假装执行，给出手表/手机上的操作步骤
- 大文件：有效 Key 下 96KB WAV 上传 `200`；无效 Key 的 401 / 大 POST 重置路径也已覆盖
- 会话落库、历史恢复、删除；`pm clear` 后重新安装可正常从欢迎页开始

## 已知限制

- 语音识别只支持官方两种格式；手表没有 Opus 编码器，所以上传的是 PCM WAV（较大）
- 官方 TTS 返回的是流式 WAV（RIFF/data 长度为 `0xFFFFFFFF`），客户端下载后会补正长度，
  否则 Android 8.1 的 MediaPlayer 会报 `error (1, -2147483648)`
- TTS 只朗读前 4000 字，避免一次合成过长、等待过久
- 聊天上下文按 20KB 预算裁剪，极长对话的早期内容不会发给模型
- 缓存按前缀匹配，实测单元为 512 tokens：短对话不会命中，改动历史/模型后
  需要重新建立缓存；命中率是 best-effort，不保证每次都有
- 手表上是普通应用，不常驻；没有后台唤醒/通知回复
- 轻智能/长续航模式跑在 MCU 上，本应用只能在 Android 模式使用

## 参考

- DeepSeek API 文档：<https://api-docs.deepseek.com/>
- 聊天接口：<https://api-docs.deepseek.com/api/create-chat-completion>
- 语音识别：<https://api-docs.deepseek.com/guides/asr>
- 语音合成：<https://api-docs.deepseek.com/guides/tts>
