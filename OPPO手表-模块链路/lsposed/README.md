# LSPosed / Xposed 框架 — OPPO Watch OW20W2

在无 fastboot、无 Magisk、Android 8.1（API 27）纯 32 位手表上，基于本仓库自写的 Zygisk 兼容加载器（[../zygisk](../zygisk/README.md)）运行 Xposed / LSPosed 框架。

- 选用 **官方 LSPosed v1.9.2 (7024) zygisk 版**：官方最后一个支持 Android 8.1 的版本（v2.2.3 起安装脚本要求 API >= 28）。
- 实测可用：zygote/system_server 正常启动，无 crash；应用进程可加载模块并执行 Xposed hook（测试模块在 `com.zcode.deepchat` 成功 hook `Activity.onCreate`）。
- 依赖：`../zygisk/install-zygisk.sh` 已安装并生效（`/system/lib/libzygisk.so` + `ro.dalvik.vm.native.bridge=libzygisk.so`）、已安装 zmod（`/system/bin/zmod` + `/data/adb/modules/`，daemon 靠 zmod `boot-early` 启动）、SELinux Permissive（非 Permissive 时安装脚本拒绝执行）、adb root。主机需 `sha256sum` 与 `unzip`。
- NOTICE：LSPosed 为 GPL-3.0 项目，上游 https://github.com/LSPosed/LSPosed ；本目录仅含适配脚本与文档，不分发上游二进制（安装时从官方 Release 下载并校验 SHA-256）。`test-module/stubs/` 为手写编译期 Xposed API 桩，非上游源码，不打进 APK。

## 为什么不使用 Vector（JingMatrix 的 LSPosed 分支）

Vector v2.2 (3080) 声明支持 Android 8.1～17，Zygisk API v4，自带 root CLI，但 2027-01-01 在 OW20W2 上实测不可用：

- daemon、模块加载、system_server 注入均能跑通（日志出现 `Injected Vector framework into system_server`、`Successfully hooked Activity Supervisor for Manager redirection`）；
- 随后 `system_server` 在 WiFi 初始化阶段稳定崩溃并循环重启，tombstone 指向 `com.android.server.wifi.WifiNative.registerNatives`（native 方法跳转到非可执行匿名映射），关掉模块即恢复；
- 另外 Vector v2.2 在 API 27 还有已报告但未合入发布版的兼容问题（`PackageInfo.getLongVersionCode()`、`getContentProviderExternal` 4 参重载等）。

因此本机当前方案使用官方 v1.9.2。Vector 的 system_server 崩溃疑似 32 位 Android 8.1 下的 LSPlant/ART 兼容问题，后续上游修复后可再评估。

## 目录

```
lsposed/
├── README.md
├── install-lsposed.sh      # 下载/校验 LSPosed v1.9.2、生成适配脚本、推送模块、装管理器
├── restore-lsposed.sh      # 删除模块与 /data/adb/lspd（可选卸载管理器）
└── test-module/            # 最小 legacy Xposed 测试模块（API 82，无 Gradle/AndroidX）
    ├── AndroidManifest.xml
    ├── assets/xposed_init
    ├── src/com/zcode/vectortest/TestModule.java
    ├── stubs/              # 编译期 Xposed API 桩，不打进 APK
    └── build.sh            # 产物 build/vectortest.apk
```

## 安装与恢复

```bash
# 前置：Zygisk 加载器已安装并重启生效
cd OPPO手表-模块链路/zygisk && ./install-zygisk.sh --reboot

# 安装 LSPosed v1.9.2（需 adb root，电量 < 15% 拒绝重启）
cd ../lsposed && ./install-lsposed.sh --reboot

# 卸载（不删 Zygisk 加载器；会删除 /data/adb/lspd，作用域配置丢失，lspd.bak-* 备份保留）
./restore-lsposed.sh --reboot
./restore-lsposed.sh --uninstall-manager --reboot
```

`install-lsposed.sh` 会：

1. 校验安装包 SHA-256（`0ebc6bcb465d1c4b44b7220ab5f0252e6b4eb7fe43da74650476d2798bb29622`），只解包 API 27 所需文件，不执行官方 `customize.sh`（依赖 Magisk 环境）；
2. 生成适配 zmod 的 `post-fs-data.sh` / `service.sh`（见下）；
3. 先推送到临时目录 `zygisk_lsposed.tmp` 并校验关键文件齐全，再原子替换 `/data/adb/modules/zygisk_lsposed/`（失败保留旧模块），目录/可执行位归一化；
4. 旧 `/data/adb/lspd` 改名备份为 `/data/adb/lspd.bak-<日期时间>`（模块启用状态/作用域配置在其中，重装后需在管理器重新勾选，或手动把备份改回）；检测到 `/data/adb/zmod/safe` 会醒目警告后关闭（这会重新启用全部模块）；
5. `adb install -r` 安装管理器 `org.lsposed.manager`（`--no-manager` 可跳过）。

## 模块布局

`/data/adb/modules/zygisk_lsposed/`：

| 路径 | 说明 |
|---|---|
| `module.prop` | id `zygisk_lsposed`，v1.9.2 (7024) |
| `zygisk/armeabi-v7a.so` | 来自官方 `lib/armeabi-v7a/liblspd.so`，Zygisk API v2 模块 |
| `daemon` / `daemon.apk` | root app_process 运行的 LSPosed daemon（`org.lsposed.lspd.Main`） |
| `framework/lspd.dex` | 注入目标进程的框架 dex |
| `manager.apk` | 管理器 APK（`org.lsposed.manager`，minSdk 27） |
| `post-fs-data.sh` / `service.sh` | 适配 zmod 的启动脚本 |
| `system.prop` / `sepolicy.rule` / `uninstall.sh` | 官方附带文件（zmod 不处理 `system.prop`/`sepolicy.rule`，属性由启动脚本 `setprop`） |

## 与 Magisk 环境的适配点（关键坑）

1. **unshare 不存在**：toybox 没有 `unshare` applet。启动脚本改用 `/vendor/bin/busybox unshare --propagation slave -m`（BusyBox 1.27 实测支持），并用 `/system/bin/setsid` 让 daemon 脱离 zmod `timeout` 包裹的脚本进程。
2. **daemon 启动时机**：LSPosed 在 `system_server` specialization 的 `postServerSpecialize` 里通过 `serial` 服务找 daemon 握手，最多重试 3 次 × 1s。zmod 的 `service.sh` 在 `sys.boot_completed=1` 才执行，太晚；因此模块新增 `post-fs-data.sh`，由 `zmod boot-early` 在 zygote 启动前拉起 daemon（`daemon` 脚本会等 `/dev/socket/zygote` 出现）。`service.sh` 仅作兜底，检测 `pidof lspd` 后跳过。
3. **dex2oat 属性**：API 27 不使用 dex2oat wrapper，LSPosed 依赖 `dalvik.vm.dex2oat-flags=--inline-max-code-units=0`（官方 `system.prop`）。zmod 不支持 `system.prop`/`resetprop`，因此在 `post-fs-data.sh` 里 `setprop`；重启后 `getprop dalvik.vm.dex2oat-flags` 应包含该值。
4. **手动安装**：不走官方 `customize.sh`（需要 Magisk 的 `magisk --path`、`MAGISK_VER_CODE`、`BOOTMODE` 等）；脚本直接按 API 27 布局解包并设置权限（目录 755、`daemon`/脚本 755、其余 644、`root:root`）。
5. **管理器**：作为普通应用安装 `org.lsposed.manager`；`ConfigManager.isManager(uid)` 会让独立安装的管理器进程拿到 manager binder（日志 `Loaded manager, skipping next steps`）。手表 372x430 屏幕上管理界面可用但渲染较慢；也可以直接点击通知/用 `am start -n org.lsposed.manager/.ui.activity.MainActivity` 打开。
6. **system_server 注入**：LSPosed 1.9.2 在没有任何模块作用域包含 `system` 时会跳过 system_server 的 Java 框架初始化（日志 `skipped system server`），这是正常行为；给模块勾选「系统框架」作用域后需重启才能注入 system_server。

## 测试模块

`test-module/` 是一个最小的 legacy Xposed API 82 模块（`com.zcode.vectortest`）：

- 仅对 `com.android.settings` 和 `com.zcode.deepchat` 生效；
- 调用 `XposedHelpers.findAndHookMethod("android.app.Activity", classLoader, "onCreate", Bundle.class, ...)`；
- 日志 tag 为 `VectorTest`：`HANDLE_LOAD`、`HOOK_INSTALLED`、`HOOKED_ONCREATE <Activity>`。

```bash
cd test-module && ./build.sh
adb install -r build/vectortest.apk
# 在 LSPosed 管理器「模块」页启用 VectorTest，并在作用域中勾选「深聊」或「设置」
adb shell am force-stop com.zcode.deepchat
adb shell am start -n com.zcode.deepchat/.SplashActivity
adb logcat -d -s VectorTest
```

实测输出（2027-01-01）：

```
I/VectorTest( 4503): HANDLE_LOAD package=com.zcode.deepchat process=com.zcode.deepchat
I/VectorTest( 4503): HOOK_INSTALLED package=com.zcode.deepchat
I/VectorTest( 4503): HOOKED_ONCREATE com.zcode.deepchat.SplashActivity
I/VectorTest( 4503): HOOKED_ONCREATE com.zcode.deepchat.ChatActivity
```

## 验证与故障排查

```bash
adb shell getprop sys.boot_completed            # 1
adb shell getprop dalvik.vm.dex2oat-flags       # --inline-max-code-units=0
adb shell pidof lspd                            # daemon 存活
adb logcat -d -s LSPosed LSPosedService Zygisk  # 模块加载/注入日志
ls -la /data/adb/lspd/log/                      # daemon 详细日志、props、kmsg
```

- 若 `Zygisk : zmod safe mode is on, skipping zygisk modules`：执行 `zmod safe off` 后重启。
- 若 daemon 没起来：查看 `/data/adb/zmod/log/boot.log` 与 `lsposed-daemon.log`。
- 若 system_server 反复崩溃：先 `adb shell 'zmod safe on'` 或 `touch /data/adb/modules/zygisk_lsposed/disable`，重启后 adbd 仍可用；恢复框架使用 `restore-lsposed.sh`。
- 不要删除 `/system/lib/libzygisk.so` 或还原 `/vendor/default.prop`；那是 Zygisk 加载器本体。
