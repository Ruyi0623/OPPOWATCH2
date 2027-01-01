# Zygisk 兼容加载器 — OPPO Watch OW20W2

在无 fastboot、无 Magisk、Android 8.1（API 27）纯 32 位（`ro.zygote=zygote32`）的手表上，自实现的 Zygisk 兼容运行时。通过 Android 原生 NativeBridge 机制把 `libzygisk.so` 注入 zygote，随后在每个应用进程与 `system_server` fork 后、specialization 前后执行标准 Zygisk 模块（API v5 与 v2 已验证，v4 已加载验证，v1/v3 按 ABI 兼容未回归，`armeabi-v7a`）。

- 依赖设备状态：`adb root` 可用、SELinux Permissive（`getenforce` 为 Permissive）、`/system` 与 `/vendor` 可 remount rw、无 dm-verity 强制校验。
- 与 `zmod` 共用 `/data/adb/modules/`：模块目录里的 `zygisk/armeabi-v7a.so` 由本加载器加载，`disable`/`remove` 与 `zmod safe`（`/data/adb/zmod/safe`）语义保持一致。

## 目录

```
zygisk/
├── include/zygisk.hpp      # Zygisk 公开模块 API v5 头（来自 topjohnwu/zygisk-module-sample，ISC）
├── src/zygisk.cpp          # libzygisk.so 加载器（NativeBridge 引导、Zygote JNI 钩子、模块运行时）
├── test/test_module.cpp    # 测试模块：onLoad/pre/post、companion、fd 豁免
├── test/module.prop        # 测试模块 module.prop
├── build.sh                # 交叉编译 libzygisk.so 与测试模块（需 Android NDK）
├── install-zygisk.sh       # 安装 /system/lib/libzygisk.so 并设置 native bridge 属性
├── restore-zygisk.sh       # 还原 /vendor/default.prop 并移除 libzygisk.so
└── README.md
```

## 注入原理

1. `/vendor/default.prop` 中的 `ro.dalvik.vm.native.bridge` 设为 `libzygisk.so`（原值为 `0`）。
   AndroidRuntime 在启动 ART 时读取该属性并追加 `-XX:NativeBridge=libzygisk.so`，`Runtime::Init()` 经 `libnativebridge.so` 的 `LoadNativeBridge()` 加载 `/system/lib/libzygisk.so`。
2. `libzygisk.so` 导出 `NativeBridgeItf`（`version=2`，布局为 `uint32_t version` + 5 个保留指针 + `isCompatibleWith`）。在 `isCompatibleWith(3)` 中：
   - 解析已加载 ELF 的 `.dynamic`/重定位表，改写 `libnativebridge.so` 的 `dlclose`、`libandroid_runtime.so` 的 `fork` 与 `strdup` 的 GOT 槽（临时 `mprotect` 放开 RELRO 页后还原）。
   - 返回 `false`。Android 8.1 的 `Runtime::Init()` 不因 `LoadNativeBridge` 失败中止，zygote 正常继续启动；`LoadNativeBridge` 随后的 `dlclose(handle)` 被钩子拦截并返回 0，使加载器保持映射。
3. `dlclose` 钩子中用 `_Unwind_Backtrace` 在 `libnativebridge.so` 栈帧的 `r4` 寄存器取出 `NativeBridgeRuntimeCallbacks*`（失败时回退为扫描当前栈内存），后续用它读取 `com/android/internal/os/Zygote` 的 native 方法表。
4. `strdup("com.android.internal.os.ZygoteInit")` 在 `AndroidRuntime::start` 注册完 JNI 后触发：
   - 通过 `JNI_GetCreatedJavaVMs` 取得 `JavaVM`/`JNIEnv`；
   - 读取 Zygote 的 native 方法表，保存原始函数指针，并用 `RegisterNatives` 替换 `nativeForkAndSpecialize` 与 `nativeForkSystemServer`（Android 8.1 / API 27 签名）。
5. `nativeForkAndSpecialize` / `nativeForkSystemServer` 包装流程：
   - 包装器先自行 `fork()`（`libandroid_runtime` 的 `fork` 钩子在子流程中返回缓存 pid，原 native 函数不会二次 fork）；
   - 子进程仍为 `uid=0`、处于 zygote 上下文，扫描 `/data/adb/modules/*/zygisk/armeabi-v7a.so`，`dlopen` 后调用 `zygisk_module_entry`（`onLoad`），再调用 `preAppSpecialize` / `preServerSpecialize`；
   - **文件描述符清理**：记录 fork 时的基线 fd，关闭模块/加载器新开的 fd；保留基线 fd、模块调用 `exemptFd` 的 fd，以及加载器自动豁免的 `connectCompanion`/`getModuleDir` 返回 fd，并把豁免 fd 追加到 `fds_to_ignore` JNI `int[]`。这是 Android 8.1 zygote `FileDescriptorTable` 校验的必要条件，否则原 `ForkAndSpecializeCommon` 会因未白名单 fd 直接 abort；
   - 调用原始 native specialization 完成 uid/gid、SELinux 上下文、seccomp、挂载等沙箱化；
   - 回到子进程执行 `postAppSpecialize` / `postServerSpecialize`，之后释放上下文。
6. 模块加载失败会在模块目录写入 `zygisk/unloaded` 标记；`disable`/`remove` 文件与 `/data/adb/zmod/safe` 存在时跳过加载。

## 模块格式与 API

模块目录与 zmod 相同：`/data/adb/modules/<id>/`

| 路径 | 作用 |
|---|---|
| `module.prop` | 模块元数据（与 zmod 一致） |
| `zygisk/armeabi-v7a.so` | Zygisk 模块库，导出 `zygisk_module_entry`，可选 `zygisk_companion_entry` |
| `disable` / `remove` | 存在则跳过 Zygisk 加载（zmod 原有语义） |
| `zygisk/unloaded` | 加载失败标记（加载器写入，供排查） |

运行时为模块构造 `api_table`（按 `module_abi.api_version` 适配 v1–v3 与 v4/v5 两套布局；v5 与 v2 已验证，v4 已加载验证，v1/v3 按 ABI 兼容未回归）：

- `hookJniNativeMethods`：通过 `NativeBridgeRuntimeCallbacks` 读取并替换 JNI 原生方法表。
- `pltHookRegister` / `pltHookExclude` / `pltHookCommit`：v1/v2 正则路径匹配与 v4 dev/inode 匹配均支持，提交时批量改写匹配 ELF 的 GOT/PLT 槽。
- `connectCompanion`：在 pre 阶段（root）按需 `fork` 一个 root 伴生进程执行模块的 `zygisk_companion_entry`，通过 `socketpair` 通信；返回的 fd 自动豁免。post 阶段返回已缓存连接的 `dup()`（模块需在 pre 阶段建立连接）。伴生进程名为 `zygisk-comp`，handler 返回/对端关闭后退出。
- `getModuleDir`：返回模块目录 fd 的 `dup()`（自动豁免）；pre 阶段后内部 dirfd 关闭，post 返回 -1。
- `exemptFd`：把 fd 加入豁免列表，随 `fds_to_ignore` 传给原 specialization。
- `setOption`：支持 `DLCLOSE_MODULE_LIBRARY`（post 后 `dlclose`）；`FORCE_DENYLIST_UNMOUNT` 忽略。
- `getFlags`：当前固定返回 0（未实现 denylist / root 标记）。

### 已知限制

- 仅支持 ARM32 / API 27 / `zygote32`；无 64 位实现。
- 依赖 SELinux Permissive 与 root 保护：模块库从 `/data/adb/modules` 直接 `dlopen`，未做 SELinux 策略、属性隐藏或 Magisk denylist/unmount。
- 注入覆盖 `nativeForkAndSpecialize`（普通应用与 `system_server` 之外的 app 进程）与 `nativeForkSystemServer`；独立的 `webview_zygote32` 服务与已存在的进程不会被回溯注入。
- 每个应用 fork 都会重新 `dlopen` 模块并执行 `onLoad`，开销与 Magisk Zygisk 类似；模块需自行在 `preAppSpecialize` 里按进程名/uid 过滤。
- 模块库必须以 `armeabi-v7a` 构建，且不能依赖设备上不存在的 `libc++_shared.so`（可用 `-nostdlib++` 或静态链接；测试模块使用 `-nostdlib++`）。
- API v5 与 v2（LSPosed）已实机验证，v4 已加载验证；v1/v3 按 ABI 兼容实现，未用旧版头文件模块实机回归。`getFlags`、`FORCE_DENYLIST_UNMOUNT` 未实现。
- 没有自动回滚：若模块导致 zygote / `system_server` 反复崩溃，`adbd` 属于 `class core` 仍可用，直接 `adb push` 或运行 `restore-zygisk.sh` 还原后重启；也可提前执行 `zmod safe on` 跳过全部模块再排查。

## 构建与安装

需要 Android NDK（脚本默认查找 `~/Android/Sdk/ndk` 下最新安装，或用 `ANDROID_NDK_HOME` 指定）。

```bash
cd OPPO手表-模块链路/zygisk
./build.sh                       # 产物 build/libzygisk.so 与 build/zygisk-test/

# 安装加载器（需 adb root；重启后生效）
./install-zygisk.sh --with-test  # --with-test 同时安装测试模块 zygisk-test
adb reboot

# 查看加载器/测试模块日志
adb shell 'logcat -d -s Zygisk ZygiskSample'

# 恢复（还原 /vendor/default.prop、删除 /system/lib/libzygisk.so）
./restore-zygisk.sh --reboot
```

`install-zygisk.sh` 会把原始 `/vendor/default.prop` 备份到 `/data/adb/zygisk/vendor_default.prop.orig`（仅首次），并保持 `/vendor/default.prop` 原 inode 权限（`root:root 0600`）。`--reboot` 会在电量低于 15% 时拒绝重启。

测试模块行为：每个进程记录 `onLoad`/`preApp`/`postApp`（`system_server` 记录 `preServer`/`postServer`）；对 `com.heytap.wearable.clock` 额外测试 `getModuleDir`、`connectCompanion` 与 `exemptFd` 打开的文件 fd 跨 specialization 存活，`post` 阶段输出 `POST CHECK name=... dirfd=1 sock=1 filefd=1`。

## 实测记录（2027-01-01，OW20W2 / Android 8.1 / kernel 4.9）

- 探针阶段（只注入加载 + 透传包装器）：真实重启后 `zygote` 加载 `libnbprobe.so`，`isCompatibleWith(3)`、GOT hook、`NativeBridgeRuntimeCallbacks` 捕获（r4 命中）、Zygote JNI 替换全部成功；`system_server` 与 20+ 应用进程通过包装器 fork，`sys.boot_completed=1`，无异常重启。
- 完整加载器 + API v5 测试模块：zygote 日志 `hooks: dlclose=1 fork=1 strdup=1`、`Zygote JNI hooks installed`；`system_server` 记录 `preServer`/`postServer`；全部启动应用记录 `onLoad`/`preApp`/`postApp`；`com.heytap.wearable.clock` 的 companion 返回 `pong`。
- fd 豁免回归：测试模块在 pre 阶段保留模块目录 fd、companion socket、`exemptFd` 文件 fd，post 阶段校验 `dirfd=1 sock=1 filefd=1`（三项均存活），`FileDescriptorTable` 校验未触发 abort；重启后系统正常（`sys.boot_completed=1`、无 crash buffer 记录）。
- 脚本回归：`restore-zygisk.sh` 还原 `/vendor/default.prop` 至 `ro.dalvik.vm.native.bridge=0` 并删除 `/system/lib/libzygisk.so`；`install-zygisk.sh --with-test` 重新安装、备份与权限/SELinux 上下文（`u:object_r:system_file:s0`）均正确。

## 致谢

- `include/zygisk.hpp` 来自 [topjohnwu/zygisk-module-sample](https://github.com/topjohnwu/zygisk-module-sample)（ISC License），版权归原作者所有。
- 注入思路参考 Magisk Zygisk 的 NativeBridge 引导与 Zygote JNI 替换方案。
