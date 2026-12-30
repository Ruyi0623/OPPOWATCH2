# FanQie Downloader（OPPO Watch）

设备：OPPO OW20W2（Android 8.1 / API 27，372×430，320dpi）。
界面：原生 View 手写 Material 3 令牌（浅色/深色自动切换），无 AndroidX 依赖。
出品：**SparkCore Studio** · 开发者：**如一**。

参考项目：

- [POf-L/Fanqie-novel-Downloader](https://github.com/POf-L/Fanqie-novel-Downloader) — 下载范围、任务/书架/导出交互参考
- [rainyautumn1/FanqieNovelDownloader](https://github.com/rainyautumn1/FanqieNovelDownloader) — 书库、任务、断点续传、缺失补全、TXT/EPUB 导出结构参考
- [tomotake0101/fanqie-novel-downloader](https://github.com/tomotake0101/fanqie-novel-downloader) — 免签名搜索/目录/网页解析参考
- [TikTok-Encryption](https://github.com/tr4cex/TikTok-Encryption)（MIT）— X-Argus / X-Ladon 协议算法参考

## 功能

- **搜索**：书名 / 作者 / 书号 / 分享链接；结果分页
- **书架**：本地 SQLite 书库，显示每本书已下载进度；重启不丢
- **选章**：全部 / 前 10 / 前 50 / 手动勾选；已下载章节带 ✓ 标记
- **下载**：官方 App 阅读接口，**无需登录**；默认 3 线程并发（设置页可调 1–12），**每个线程独占一份匿名设备身份**（各自 device_register + registerkey，每身份 300ms 限速）；暂停 / 继续 / 停止
- **断点续传**：正文逐章落 SQLite；中途退出/重启后继续，不会重复下载
- **补全缺失**：失败/未下章节一键补下；付费/不可用章节自动标记“跳过”
- **导出**：TXT / Markdown / EPUB 3；任务完成自动导出，也可在书籍页手动导出。EPUB 会**自动内嵌封面**（`cover.jpg/png` + `cover.xhtml` 首页 + `cover-image` 元数据），封面下载失败时自动跳过、不影响导出
- **启动图**：SparkCore Studio 出品，Logo 入场 + 呼吸动画
- **应用图标**：纯色主色（#6750A4）SparkCore 标记；设置内可切换深色模式（自动/浅色/深色）

## 下载原理（核心）

手表端直接实现番茄 App 的匿名阅读链路，不依赖第三方接口：

1. `POST https://log.snssdk.com/service/2/device_register/` — 生成并持久化本机 `device_id` / `install_id`
2. `POST /reading/crypt/registerkey` — AES 交换 16 字节正文密钥（`v1_key`，缓存 7 天）
3. `GET /reading/reader/batch_full/v` — 取章节密文（`X-Argus` / `X-Ladon` / `X-Khronos` 签名）
4. `AES-128-CBC` 解密 + `gunzip` → 正文 HTML → 纯文本 → SQLite

签名与密码学（SM3 / SIMON-128 / AES / protobuf）全部为纯 Java 实现，见
`FqCrypto.java` / `FqSign.java` / `FqProto.java`，可脱离 Android 在桌面 JDK 验证。

搜索、书籍详情、目录走网页公开接口（免签名）：
`novel.snssdk.com/.../search/v1`、`fanqienovel.com/page/{id}`、
`fanqienovel.com/api/reader/directory/detail`。

## 界面

| 页面 | 说明 |
| --- | --- |
| 启动图 | Logo + “SparkCore Studio 出品”，点击可跳过 |
| 首页 | 搜索框、当前任务卡、我的书架（封面 / 进度）、任务入口、已下载文件 |
| 书籍详情 | 封面、作者、字数、简介、目录、下载全书 / 选章 / 补全缺失 / 导出 |
| 选择章节 | 分卷目录、多选、全选/前 10/前 50/清空、已下 ✓、跳过/失败标记 |
| 下载进度 | 进度条、成功/跳过/失败、当前章节、日志、暂停/继续/停止 |
| 下载任务 | 所有任务状态；继续、停止、删除；完成任务可打开文件 |
| 设置 | 下载线程数 1–12（默认 3，省电/推荐/极速预设）；外观 自动/浅色/深色；开发者卡片（如一） |
| 彩蛋 | 设置页开发者卡片连点 **7 次** → 星空点星小游戏（20 秒计分，最高分本地保存） |
| 已下载 | TXT / MD / EPUB 列表；预览、复制路径、删除 |

Material 3 令牌：主色 `#6750A4`（深色 `#D0BCFF`），表面层级
`surface / surfaceContainer / surfaceContainerHigh`，圆角卡片 14dp、
胶囊按钮 20dp、`RippleDrawable` 按压反馈、深浅色资源自动切换。

## 目录

```
OPPO手表-番茄下载/
├── README.md
├── install.sh                 安装到手表并启动
└── app/
    ├── AndroidManifest.xml
    ├── build.sh               构建（aapt2 + javac + d8 + apksigner）
    ├── debug.keystore         本地调试签名（不进仓库）
    ├── fanqie-watch.apk       构建产物
    └── src/com/zcode/fanqie/
        ├── SplashActivity     启动图动画
        ├── MainActivity       搜索 + 书架 + 当前任务
        ├── ResultsActivity    搜索结果
        ├── BookActivity       书籍详情 / 下载范围 / 导出
        ├── ChaptersActivity   章节多选
        ├── DownloadActivity   任务进度 / 暂停 / 继续
        ├── TasksActivity      任务列表
        ├── SettingsActivity   下载线程数 / 外观 / 开发者卡片
        ├── EggGameActivity    彩蛋小游戏（开发者卡片连点 7 次）
        ├── FilesActivity      导出文件
        ├── Settings           线程数等下载设置
        ├── Library            SQLite：books / chapters / tasks
        ├── DownloadService    前台下载服务（4 线程、断点续传）
        ├── DownloadController 任务状态中枢
        ├── Exporter           TXT / Markdown / EPUB 3（EPUB 自动内嵌封面）
        ├── Api                搜索 / 详情 / 目录
        ├── FqProto            设备注册 / registerkey / batch_full
        ├── FqSign             X-Argus / X-Ladon
        ├── FqCrypto           MD5 / SM3 / AES / SIMON
        ├── FontMap            网页正文私用区字体兜底还原表
        ├── Content            HTML → 纯文本
        ├── Ui / ProgressView  Material 3 组件
        ├── CoverLoader        封面异步加载
        ├── Http / Net         HTTP + 限速
        └── Store              设备身份 / 密钥 / 输出目录
```

## 构建 / 安装

```bash
cd app && ./build.sh          # 产物 fanqie-watch.apk
cd .. && ./install.sh         # adb install -r 并启动
```

依赖：`~/Android/Sdk/build-tools/36.0.0`、`~/Android/Sdk/platforms/android-36/android.jar`、
JDK 17（`~/opt/jdk-17.0.21+9`）。手表需开启 USB 调试。

## 使用

1. 首页输入书名/作者/书号/链接 → 搜索
2. 点书籍 → “下载全书” 或 “选择章节”
3. 下载页可暂停/继续；退出应用后任务在“下载任务”里继续/恢复
4. 失败或未下章节在书籍页点“补全缺失”
5. 导出文件在 `/sdcard/Fanqie/`（未授权存储时在应用私有目录）

## 注意

- 正文来自番茄官方 App 阅读接口，**不需要登录**；接口/签名可能随官方版本变化，
  失效时只需更新 `FqProto` 的版本号/算法参数。
- **2026-12-10 签名网关升级**：`batch_full` 对旧版 X-Argus 载荷统一返回
  `{"code":110,"data":{},"message":"ERROR"}`（`device_register` / `registerkey` 仍正常，
  容易误判成设备限流）。修法是 `FqSign.argus` 改用新载荷：字段 20 直接写 738，
  字段 23 为 `{P30, 12, googleplay, 0x48000000}`，并去掉旧的 15/16/21/25 字段。
  出现同样 110 时先核对这里，不要盲目换设备身份。
- 付费/会员章节由官方接口决定，取不到时标记“跳过”，不会反复请求。
- 默认 3 线程（设置页可调 1–12），**每个线程一份独立设备身份**，限速按身份分别计算（300ms），
  不再是全局 300ms。遇到 `code=-1/110` 这类设备级限流会自动重新注册该线程的设备身份并换密钥
  重试（最多 6 次），因此免费书也能稳定下完。
- 多身份实测（同一网络、40 章冷缓存、桌面 JDK 跑同一套协议，2026-12-10）：
  1 身份/3 线程/全局 300ms ≈ **3.4 章/s**；3 身份/3 线程 ≈ **9.8 章/s**；6 身份/6 线程 ≈ **19.4 章/s**，
  均 0 失败。限制确实按 device_id 生效，换身份并发是有效的；但同一 IP 请求过密仍可能被整体限流，
  所以默认 3 线程、每身份 300ms，不建议长期把 12 线程跑满。
- 实测《小山河》362/362 章一次下完，0 失败、0 残留私用区字符；TXT 约 2.8MB。
- 仅供个人学习与阅读，请支持官方正版；不要用于商业用途或高频批量抓取。
