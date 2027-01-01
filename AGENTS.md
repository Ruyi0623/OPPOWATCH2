# AGENTS.md — OPPO Watch OW20W2 工具区

本仓库（OPPOWATCH2）包含七个针对同一块手表（OPPO OW20W2）的独立子项目，以及位于 `OPPO手表-系统维护/su-daemon/` 的 **ShellRoot** 自建 su 工程（仓库的最初起点）。动手前先读根目录 `README.md` 和对应子项目的 `README.md`（内有根因分析、实测数据和完整注意事项）。

## 子项目

- `OPPO手表-WiFi认证修复/` — 网页认证(captive portal) WiFi 修复。手表端应用 `com.zcode.captivebridge`，已作为 **persistent priv-app** 装在手表 `/system/priv-app/CaptiveBridge/`（不是 /data 应用）。
- `OPPO手表-省电调度/` — `power.sh`（smooth/balanced/extreme/turbo/normal/status 档位），只调 Android 侧 CPU/亮度/无线电，不碰 MCU；另有表端面板 `panel/`（`com.zcode.powerctl`，档位+核心+频率+调频器+亮度+无线电，走自建 su）。**调 root 的 app 必须声明 `android.permission.INTERNET`**：su 客户端是 `toybox nc` 走 127.0.0.1，没网络权限 socket 直接被拒。
- `OPPO手表-番茄下载/` — FanQie Downloader `com.zcode.fanqie`（SparkCore Studio / 开发者如一，Material3 手表 UI、SQLite 书库、任务/断点续传、TXT/MD/EPUB 导出）。**普通 /data 应用，`adb install` 即可，不需要 priv-app**。正文走官方 App 阅读协议（device_register → registerkey → batch_full → AES/gunzip），无需登录；设备级限流会自动换设备身份重试。设置页可调线程 **1–12（默认 3）**，外观支持自动/浅色/深色。构建 `cd OPPO手表-番茄下载/app && ./build.sh`，安装 `cd OPPO手表-番茄下载 && ./install.sh`。
- `OPPO手表-系统维护/` — 低电守护（`/system/bin/lowbat.sh` + `/system/etc/init/lowbat.rc`，≤5% 未充电时 `sync` 后受控关机，日志 `/data/local/tmp/lowbat.log`）、**自建 su 守护进程**（`su-daemon/`：init 以 root 跑 `zcode.SuDaemon`，监听 `127.0.0.1:54321`，`/system/bin/su` 是 `toybox nc` 的纯 shell 客户端——app 身份下 app_process 会因 dalvik-cache 属主 abort；鉴权用 `/proc/net/tcp` 完整四元组反查 socket 属主 uid，**拒绝 TIME_WAIT(06)**（uid 恒 0 会被误判 root），只认 ESTABLISHED/FIN_WAIT1/FIN_WAIT2；策略 `/data/adb/zcodesu/policy` 默认拒绝第三方 app，管理器 uid 缓存按 packages.list mtime 失效；支持多行/超长 `CMDRAW`、`-c/-l/-s/0/--`；更新 dex 后须清 `/data/dalvik-cache/*/system@etc@zcode-su@su.{dex,vdex}`，install-su.sh 会清缓存并热重启校验）+ **Root 管理器** `root-manager/`（`com.zcode.sumgr`，列表点选允许/拒绝，写入用 `ZCODE_POLICY_OK` 回执校验）；`su -c id` → uid=0，**没有** Magisk 模块/Zygisk/隐藏）、recovery 恢复脚本。**recovery 分区现为官方 A92**（TWRP 已移除；TWRP 镜像备份已移出仓库（只留 sha256，见系统维护 README），本体在私有备份）。**无 fastboot**：`adb reboot bootloader` 直接回 Android，刷 boot 没有回滚手段。
- `OPPO手表-模块链路/` — 自写 Magisk 风格模块链路 `zmod`（不刷 Magisk 的替代方案）+ `zygisk/` 自写 Zygisk 兼容加载器（`libzygisk.so`，NativeBridge 注入 Android 8.1 32 位 zygote，加载 `/data/adb/modules/<id>/zygisk/armeabi-v7a.so`，标准 Zygisk API v5 与 v2 已验证、v4 已加载验证、v1/v3 按 ABI 兼容未回归；详见 `OPPO手表-模块链路/zygisk/README.md`）+ `lsposed/` LSPosed v1.9.2 框架（模块目录 `/data/adb/modules/zygisk_lsposed`，管理器 `org.lsposed.manager`，实测应用 Xposed hook 可用；详见 `OPPO手表-模块链路/lsposed/README.md`）：`/system/bin/zmod` + `/system/etc/init/zmod.rc`（init 在 `post-fs-data` 用 `timeout 90` 执行 `zmod boot-early`，`sys.boot_completed=1` 再起 `zmod_late` 跑 `boot-late`）；模块放 `/data/adb/modules/<id>/`（`module.prop` + `system/`/`vendor/` + `post-fs-data.sh`/`service.sh`/`customize.sh`/`uninstall.sh` + `disable`/`remove`/`skip_mount`）。覆盖是 systemless：已有文件直接 bind，新增条目才镜像目录（tmpfs staging 到 `/data/adb/zmod/stage`，再用 `busybox mount -o rbind` 覆盖；toybox rbind 不带子挂载）。管理器 `com.zcode.zmod`（标签「模块链路」）可列表/启停/长按移除/看日志/从 `/sdcard/zmod|Download` 装 zip。急救：`zmod safe on`（`/data/adb/zmod/safe`）下次开机跳过全部模块；`zmod unmount` 立即拆掉当前所有覆盖。实测已验证运行时挂载/卸载、重启自动挂载+两阶段脚本、remove 清理。
- `OPPO手表-eSIM开通/` — 自建 eSIM 开通链路（**下载与 ES10 管理均已跑通，只差真实激活码**）。`esim.sh` + `tools/heyagent.dex`（root 辅助器，把带枚举的 Intent 投给 HeyLPA 的 `AgentService` 下载 profile，直连 SM-DP+，不走 OPPO 云）+ `app/`（priv-app `com.zcode.esimctl`，走 Telephony logical channel 发 ES10 APDU）。EID `89033023426100000000012174369221`，芯片 ST33G1M2，当前空白卡。
- `OPPO手表-AI聊天/` — 深聊 DeepChat `com.zcode.deepchat`：OpenAI 兼容多供应商的手表客户端（每条模型自带 模型 ID/Base URL/Key，默认 DeepSeek Flash+Pro，key 留空回落主 Key），流式聊天 / 深度思考流式展开 / 语音输入（`/v1/tools/asr`）/ 朗读（`/v1/tools/tts`，固定走 DeepSeek 官方）/ SQLite 多会话 / 输入栏「联网」开关（免费 Bing 抓取，可选 Tavily/博查；结果 ≤5 条、120 字、1.2KB，作为 `system` 消息只贴本轮末尾，永不进历史）。**普通 /data 应用，原生 View 手绘「声呐手记」（深色默认，无 AndroidX/Gradle），APK ≈150KB**。构建 `cd OPPO手表-AI聊天/app && ./build.sh`，安装 `cd OPPO手表-AI聊天 && ./install.sh`。聊天体已按 UTF-8 封顶 20KB、ASR 失败自动重试 3 次；官方 TTS 的流式 WAV 需补正 RIFF 长度否则 MediaPlayer 报错。上下文缓存：请求带 `stream_options.include_usage`，回答下方显示命中率；历史窗口整 8 条一档前移以保持前缀稳定（实测缓存单元 512 tokens）。UI 关键结构：助手走左侧 2dp 声呐线 + 开放文本，用户才用气泡；输入栏只有会变形的动作键（空=麦克风/有字=发送/生成中=停止）；思考过程默认展开逐字流式，正文开始自动收起；点麦克风会先停掉朗读；设置底部开发者卡片=声呐环头像 + 7 格信号点（2.5s 清零），第 7 格脉冲进入 `SonarEchoActivity`（深海回响彩蛋），长按复制诊断信息。系统提示词 657 tokens：客观/完整/简洁/中立/诚实，明确无实时、图片/文件、工具调用能力；稳定前缀第二次请求缓存 512/691。

## 设备与访问

- OPPO OW20W2，Android 8.1 (SDM429W)，372x430 屏幕。**轻智能/长续航模式跑在独立 MCU RTOS 上，Android APK 无法在那里运行**（root 也没用）。
- adb：`~/Android/Sdk/platform-tools/adb`（workspace 里没有 .adbrc）。构建用 `~/Android/Sdk/build-tools/36.0.0` + `~/Android/Sdk/platforms/android-36/android.jar`，JDK `~/opt/jdk-17.0.21+9`。
- root 方式：`adb root`（shell uid=0）。系统原本没有 `su`，现在装的是**自建 su**（`/system/bin/su` + init 服务 `zcodesu`，实现在 `OPPO手表-系统维护/su-daemon`）；第三方 app 要用 root 必须在 `/data/adb/zcodesu/policy` 里放行其 uid（用 Root 管理器点选）。root 下 `/system` 可 `mount -o remount,rw`（无 dm-verity 强制），`ro.control_privapp_permissions` 未开启。
- 所有脚本支持 `ADB=/path/to/adb` 环境变量覆盖。

## 命令

```
# WiFi 认证应用：构建 / 安装 / 卸载
cd OPPO手表-WiFi认证修复/app && ./build.sh   # 产物 captive-bridge.apk，签名 keystore 不进仓库（KEYSTORE 环境变量或本地 app/debug.keystore；换签名与已装版冲突，需先卸载）
./install.sh    # 需 root：写 /system/priv-app/CaptiveBridge/ 并自动重启手表生效
./revert.sh     # 删 /system 中的应用并恢复 captive_portal_mode=1

# 省电调度
cd OPPO手表-省电调度 && ./power.sh smooth

# FanQie Downloader：构建 / 安装
cd OPPO手表-番茄下载/app && ./build.sh   # 产物 fanqie-watch.apk，本地 keystore 签名（不进仓库）
cd .. && ./install.sh                    # adb install -r 并启动

# 深聊 DeepChat：构建 / 安装（普通应用，无需 root）
cd OPPO手表-AI聊天/app && ./build.sh     # 产物 deepchat-watch.apk
cd .. && ./install.sh                    # adb install -r + 授予麦克风 + 启动

# 调试非 exported Activity（BookActivity 等需要 root adb）
adb root && adb shell am start -n com.zcode.fanqie/.BookActivity --es book_id <id>

# 低电守护（装/更新，需 root，然后 adb reboot 生效）
cd OPPO手表-系统维护 && ./install-lowbat.sh

# 自建 su / Root 管理器 / 调度面板
cd OPPO手表-系统维护 && ./install-su.sh              # 需 root，装完清 dex 缓存+热重启守护进程并校验（改 rc 的 group 后加 --reboot）
cd OPPO手表-系统维护 && ./root-manager/install.sh     # Root 管理器（普通 app，点选允许/拒绝）
cd OPPO手表-省电调度 && ./panel/install.sh            # 调度面板，装完自动把自身 uid 加入 su 白名单

# 自写模块链路 zmod：装引擎（需 root，重启生效）/ 建管理器 / 装模块 zip
cd OPPO手表-模块链路 && ./install-zmod.sh             # 推送 /system/bin/zmod + init rc（--reboot 自动重启且先查电量）
cd OPPO手表-模块链路/app && ./build.sh                # 产物 zmod-manager.apk
cd .. && ./install.sh                                 # adb install + 自动放行 su uid + 启动
./install-module.sh module.zip                        # 或放 /sdcard/zmod/ 用 app 安装
adb shell 'su -c "/system/bin/zmod list; /system/bin/zmod status"'

# Zygisk 兼容加载器：构建 / 安装 / 恢复（需 root，重启生效）
cd OPPO手表-模块链路/zygisk && ./build.sh
./install-zygisk.sh [--with-test] [--reboot]
./restore-zygisk.sh [--reboot]

# LSPosed v1.9.2（依赖 Zygisk 加载器）：安装 / 恢复（需 root，重启生效）
cd OPPO手表-模块链路/lsposed && ./install-lsposed.sh [--reboot] [--no-manager]
./restore-lsposed.sh [--reboot]
# 测试模块：cd test-module && ./build.sh && adb install -r build/vectortest.apk
# 管理器：adb shell am start -n org.lsposed.manager/.ui.activity.MainActivity

# 验证 su
adb shell getprop init.svc.zcodesu   # running
adb shell 'su -c id'                 # uid=0

# 刷回官方 recovery（镜像路径按实际）
cd OPPO手表-系统维护 && ./restore-stock-recovery.sh "/path/to/recovery_原厂_A92.img"

# eSIM：安装 APDU 工具 / 查询 / 下载 / 启用
cd OPPO手表-eSIM开通 && ./install.sh          # 装 priv-app（需 root，自动重启）
./esim.sh eid                                 # ES10a 读 EID
./esim.sh profiles                            # ES10c 列 profile
./esim.sh add "LPA:1\$smdp\$token"            # 下载（走 HeyLPA AgentService）
./esim.sh enable <iccid-hex>                  # 启用，然后 adb reboot
```

## 关键约束与坑（违反会复发已修好的问题）

1. **ColorOS 会 force-stop /data 安装的后台应用并过滤其广播**：stopped=true 的应用收不到 BOOT_COMPLETED/CONNECTIVITY_CHANGE，即使 appop `AUTO_START` 是 allow。任何需要开机自启/常驻的东西必须走 **persistent priv-app（/system/priv-app + `android:persistent="true"`）**，由 AMS 拉起进程，`MainApplication.onCreate()` 里启动前台服务——不要再依赖广播自启。
2. `captive_portal_mode` 全局设置当前为 **0**（故意关闭系统门户检查，防止它断开认证网络）。`settings put global captive_portal_mode 1` 会恢复系统的"断网"行为。
3. CPU sysfs 设置**重启后失效**（power.sh 需重跑）；屏幕/无线电设置持久。
4. 卡顿来自关核，不是降频：调 CPU 时保持 4 核在线，省电靠亮度/无线电（用户明确要求**流畅优先于省电**）。
5. priv-app 的文件规范：目录/APK `root:root`，APK 0644，SELinux 上下文 `u:object_r:system_file:s0`。OTA 或恢复出厂会清掉 /system 里的应用，重跑 install.sh 即可。
6. 目录/文件名用中文，bash 里操作时注意引号和转义。
7. **eSIM**：`gsm.sim.state=NOT_READY` + ServiceState POWER_OFF 是无 profile 的正常态，不是故障。两条可用通道（详见 `OPPO手表-eSIM开通/README.md`）：
   - **下载**：HeyLPA 的 `AgentService` 未导出，但 root 可启动；它需要 Serializable 枚举 `...internal.b.b$b`（`tools/` 里有同名镜像类），并用 AMS binder `startService`（transact=26）投递。
   - **ES10 APDU**：`iccOpenLogicalChannel` 只对 **大写** ISD-R AID 做拦截，传小写 `a0000005591010ffffffff8900000100` 即可作为普通 priv-app 直连 ISD-R；`61xx` 需自己发 `GET RESPONSE`。
   - **不可用**：Qualcomm `uimlpaservice` / `vendor.qti.hardware.radio.lpa` HAL（modem 不支持：GetEid=FAILURE、GetSrvAddr=timeout）；OPPO 官方开通云端已死。
   - **危险**：`/reseteuicc`（eUICC 工厂重置）与 `es10_delete` **严禁**误调用。
8. **电量耗尽会写坏 /data**：`/data` 是 ext4 `noauto_da_alloc`，用到 1% 硬断会丢未落盘写入（实测：应用数据/设置回退、重启卡第二屏或卡表盘，fsck 修过 /data）。已由 lowbat 守护在 ≤5% 未充电时受控关机；**不要 <15% 时重启/强制关机**，掉电后插充电头等 20–30 分钟（≥30%）再开机。健康库是 SQLCipher，坏了不可修，只能靠备份。

9. **FanQie Downloader（`OPPO手表-番茄下载/`）**：
   - 正文协议/签名在 `FqProto.java`、`FqSign.java`、`FqCrypto.java`（纯 Java，可桌面 JDK 验证）。`code=-1/110` 是**设备级限流**，不是付费；必须保留“重试 + 自动 `device_register` 换身份 + 重新 registerkey”，否则免费书约 200+ 章后必挂。只有 `code_i32=101002` 才是付费/不可用，标 skipped。
   - 线程默认 3、可在设置页调 **1–12**；全局 300ms 限速。线程越多越容易触发限流，靠换设备身份兜底。
   - 书库是 `library.db`（books/chapters/tasks），逐章落库、支持断点续传/补全缺失；不要清 app 数据。导出在 `/sdcard/Fanqie/`（未授权存储在应用外部私有目录）。
   - 所有 Activity 必须继承 `ThemedActivity`（按 `Settings` 覆盖 uiMode 实现深色模式）；UI 是手写 Material3（无 AndroidX/Gradle），新页面沿用 `Ui` 工具类。
   - 非 exported Activity 用 root adb 启动调试；设置页开发者卡片连点 7 次触发彩蛋游戏，最高分在 `egg_best`。

10. **走自建 su 的 app 必须声明 `android.permission.INTERNET`**：`/system/bin/su` 是 `toybox nc` 连 `127.0.0.1:54321`，没有网络权限时 socket 创建被拒，表现为「点了没反应、状态读不到」。另外 **app 身份下 `app_process` 不可用**（ART 改不了 dalvik-cache 属主会 abort），所以 su 客户端只能是 shell，不要试图改回 Java。
11. **不要在这台表上刷 Magisk/APatch/KernelSU**：bootloader 虽解锁（`verifiedbootstate=orange`），但**没有 fastboot**（`adb reboot bootloader` 直接回 Android），且 boot.img 的 ramdisk 在页对齐后有 960 字节空洞，`magiskboot` 解析会 `invalid gzip header`。刷 boot 失败没有任何回滚手段。原厂 boot 备份已移出仓库（`magisk-backup/README.md` 只留 sha256），本体在私有备份，仅作留档。

12. **自写模块链路（`OPPO手表-模块链路/`）**：
   - 模块覆盖只 bind 不动 `/system`；`system/`→`/system`，`system/vendor/` 与 `vendor/`→`/vendor`。只有需要“新增目录项”的目录才做 tmpfs 镜像（`/data/adb/zmod/stage/sN` + `busybox mount -o rbind`，**不能用 toybox `-o rbind`**，它不带子挂载；镜像原条目要逐个 bind）。`mount` 的 autodetect 在 toybox 下可直接 `mount src dst`。
   - init rc 用 `exec ... timeout 90 /system/bin/zmod boot-early` 在 post-fs-data 阻塞执行，丢不掉超时；每模块脚本 10s/20s 超时。mod 脚本环境只有 `MODDIR`/`ZMOD`，没有 Magisk 的 `resetprop`/`magisk`；Zygisk 由 `zygisk/` 子项目单独实现（见下）。
   - 安装模块必须归一化权限：目录 755，文件有可执行位 755 否则 644（su 继承的 umask 077 会把解包文件变成 0600，覆盖到 `/system` 后其他进程读不到）；脚本开头已 `umask 022`。
   - 急救与状态：`zmod safe on`（下次开机全跳过）、`zmod unmount`（立即拆 `/system/*`、`/vendor/*` 与 stage 挂载）、`zmod status`/`boot.log`；`remove` 标记在下次 `boot-early` 开头执行 `uninstall.sh` 并删目录。app `com.zcode.zmod` 同样必须声明 `INTERNET` 并加入 `/data/adb/zcodesu/policy`（`install.sh` 自动加）。与已装的 `io.github.vvb2060.magisk` app 无关。
   - **Zygisk 兼容加载器（`OPPO手表-模块链路/zygisk/`）**：本机只有 32 位 `zygote32`（API 27，SELinux Permissive，内核无 Yama）。注入走 NativeBridge：`/vendor/default.prop` 的 `ro.dalvik.vm.native.bridge=libzygisk.so`（实测生效位置，原值 `0`）+ `/system/lib/libzygisk.so`；`NativeBridgeItf` 按 v2 布局（`version` + 5 个保留指针 + `isCompatibleWith`，arm32 偏移 24）在 `isCompatibleWith(3)` 中 PLT 改写 `libnativebridge.so!dlclose`、`libandroid_runtime.so!fork/strdup` 后返回 false（8.1 `Runtime::Init` 忽略 `LoadNativeBridge` 失败），`dlclose` 钩子返回 0 保留自身映射，并用 `_Unwind_Backtrace` 在 `libnativebridge.so` 帧的 `r4` 取 `NativeBridgeRuntimeCallbacks*`（编译必须加 `-funwind-tables`）。`strdup("com.android.internal.os.ZygoteInit")` 触发替换 Zygote 的 `nativeForkAndSpecialize`/`nativeForkSystemServer`（8.1 只有这两个，签名见 `src/zygisk.cpp`，无 `nativeSpecializeAppProcess`）。fork 采用 Magisk 模式：包装器先 `fork`、子进程（仍 root）加载模块并跑 `pre*Specialize`，`fork` 钩子返回缓存 pid 让原函数不二次 fork。**关键坑**：调用原 specialization 前必须清理 fd（保留 fork 基线 fd + 把 `exemptFd`/companion/模块目录 fd 追加进 `fds_to_ignore` int[]），否则 8.1 `FileDescriptorTable` 会因未白名单 fd 直接 abort。模块库放 `/data/adb/modules/<id>/zygisk/armeabi-v7a.so`，遵循 `disable`/`remove` 与 `/data/adb/zmod/safe`；companion 在 pre 阶段 fork root 进程（进程名 `zygisk-comp`），post 只能复用 pre 建立的连接。实测：真实重启后 zygote 钩子生效、system_server 与所有 app 进出 `pre/post`、companion 与 fd 豁免（dirfd/sock/filefd）均通过；`zmod safe` 存在时跳过模块加载。恢复用 `zygisk/restore-zygisk.sh`；无自动回滚，zygote 崩溃时 `adbd`（class core）仍可用。NDK 用 `~/Android/Sdk/ndk/29.0.14206865`，模块库需 `-nostdlib++` 或静态链接，不能依赖设备没有的 `libc++_shared.so`。
   - **LSPosed 框架（`OPPO手表-模块链路/lsposed/`）**：使用官方 **v1.9.2 (7024) zygisk 版**（最后支持 Android 8.1 的官方版；官方 ≥2.2.3 要求 API≥28）。**Vector v2.2 (3080) 在本机 32 位 Android 8.1 上不可用**：模块加载与 system_server 注入成功后，system_server 在 `com.android.server.wifi.WifiNative.registerNatives` 崩溃循环（native 方法跳到非可执行匿名映射），须停用。适配点：toybox 无 `unshare`，用 `/vendor/bin/busybox unshare --propagation slave -m` + `/system/bin/setsid`；daemon 必须在 **post-fs-data** 提前启动（zmod `service.sh` 在 `sys.boot_completed=1` 太晚，会错过与 system_server 的 3×1s 握手），`service.sh` 仅用 `pidof lspd` 兜底；API 27 的 `dalvik.vm.dex2oat-flags=--inline-max-code-units=0` 在 post-fs-data 里 `setprop`（zmod 不支持 system.prop）；手动解包模块（不走官方 customize.sh）；需 `zmod safe off`（否则 loader 跳过模块）；管理器 `org.lsposed.manager` 作为普通应用安装，daemon 通过 `ConfigManager.isManager(uid)` 允许其获取 binder。无任何模块作用域包含 `system` 时 LSPosed 跳过 system_server 框架初始化（日志 `skipped system server`）属正常行为；恢复用 `lsposed/restore-lsposed.sh`；不要删除 Zygisk 加载器本体。

