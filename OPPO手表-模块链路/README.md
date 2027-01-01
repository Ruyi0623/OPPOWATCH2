# 自写模块链路（zmod）— OPPO Watch OW20W2

在没有 fastboot、不能刷 Magisk 的手表上，自己实现一条 **Magisk 风格模块链路**：
安装 Magisk 格式模块 → 开机在 `post-fs-data` 阶段 systemless 覆盖 `/system`、`/vendor` → 执行模块脚本 → app 管理器查看/启停/安装。

- **不改 `/system` 分区内容**（除了本链路自己的 3 个文件），模块文件全部从 `/data/adb/modules/` bind 挂载，重启自动还原。
- 与 Magisk Alpha app（`io.github.vvb2060.magisk`）无关；它没有 magiskd，装不上模块，本链路完全独立。
- 前置：已是 root（`adb root`，启动 ramdisk 已改），SELinux Permissive（当前设备状态）。挂载/脚本全部在 init 的 root 上下文完成。

## 目录

```
OPPO手表-模块链路/
├── zmod/
│   ├── zmod            # 主引擎（/system/bin/zmod，sh 脚本，~21KB）
│   ├── zmod.rc         # init 集成（/system/etc/init/zmod.rc）
│   └── installer.sh    # customize.sh 兼容层（/system/etc/zmod/installer.sh）
├── examples/zmod-demo/ # 示例模块（新增 /system/etc/zmod_demo.txt + 两个开机脚本）
├── app/                # 管理器 APK 源码：com.zcode.zmod（手写 Material3 深色）
├── zygisk/             # Zygisk 兼容加载器（libzygisk.so、构建/安装/恢复脚本、测试模块）
├── lsposed/            # LSPosed v1.9.2 框架（基于 zygisk，适配脚本、安装/恢复脚本与测试模块）
├── install-zmod.sh     # 装 /system 组件（需 adb root，重启后生效）
├── install-module.sh   # 从电脑推送并安装模块 zip
└── install.sh          # 安装管理器 app 并自动放行 su uid
```

## 开机链路

1. **post-fs-data**（zygote 启动前，init 中执行，最长 90s）：
   ```
   exec u:r:shell:s0 root root -- /system/bin/timeout 90 /system/bin/zmod boot-early
   ```
   `boot-early` 顺序：
   - 初始化 `/data/adb/zmod/{run,log,stage}`，`boot.log` 轮转为 `boot.prev.log`
   - 清理带 `remove` 标记的模块（先跑其 `uninstall.sh`，再 `rm -rf`）
   - 若存在 `/data/adb/zmod/safe`（安全模式）→ 跳过全部模块直接返回
   - 按目录名排序，对所有启用模块（有 `module.prop`、无 `disable`）做 system/vendor 覆盖挂载
   - 依次执行每个启用模块的 `post-fs-data.sh`（单脚本 `timeout 10`，环境 `MODDIR=<模块目录> ZMOD=1`）
2. **sys.boot_completed=1**：init 启动 oneshot service `zmod_late` → `/system/bin/zmod boot-late`，执行各模块 `service.sh`（单脚本 `timeout 20`）。

挂载失败只记日志不阻塞（`zmod` 脚本对单条失败会继续）；即使脚本死循环，外层 `timeout 90` 也会放行开机。无模块时开机过程是毫秒级空跑。

## 模块格式（Magisk 兼容子集）

`/data/adb/modules/<id>/`：

| 路径 | 作用 |
|---|---|
| `module.prop` | 必填：`id`（字母数字 `._-`）、`name`、`version`、`versionCode`、`author`、`description` |
| `system/...` | 映射到 `/system/...`（`system/vendor/...` 自动映射到 `/vendor/...`） |
| `vendor/...` | 映射到 `/vendor/...` |
| `post-fs-data.sh` | 挂载完成后、zygote 前执行（最长 10s） |
| `service.sh` | 开机完成后执行（最长 20s） |
| `customize.sh` | 安装时执行，已提供 `ui_print/abort/set_perm/set_perm_recursive/set_metadata*` 等最小兼容函数 |
| `uninstall.sh` | `remove`/`uninstall` 时执行（最长 10s） |
| `disable` | 存在则停用（管理器点一下模块切换） |
| `remove` | 存在则下次开机清理（管理器长按移除） |
| `skip_mount` | 存在则只跑脚本、不挂载 system/vendor |

不支持：`resetprop`、`magisk` 命令、Riru、`sepolicy.rule`（当前 Permissive 无意义）、目录 `.replace` 整体替换、overlayfs（内核无）。模块脚本里调 `busybox`/`toybox` 可用（`/vendor/bin/busybox` 自带 unzip/awk 等）。Xposed 通过 `lsposed/` 子项目（基于 `zygisk/`）支持。

### Zygisk 模块（可选）

`zygisk/` 子项目提供自写的 Zygisk 兼容加载器：模块把标准 Zygisk `.so`（API v5 与 v2 已验证，v4 已加载验证，v1/v3 按 ABI 兼容未回归，`armeabi-v7a`）放在 `/data/adb/modules/<id>/zygisk/armeabi-v7a.so`，开机后由 `libzygisk.so` 在 zygote fork 出的每个 app / `system_server` 进程里执行 `onLoad`、`pre*Specialize`、`post*Specialize`。它不依赖 zmod 的挂载：单独用 `zygisk/install-zygisk.sh` 安装、`zygisk/restore-zygisk.sh` 还原；`disable`/`remove` 与 `zmod safe`（`/data/adb/zmod/safe`）同样生效。详见 [zygisk/README.md](./zygisk/README.md)。

### LSPosed / Xposed 框架（可选）

`lsposed/` 子项目在 `zygisk/` 之上安装官方 **LSPosed v1.9.2 (7024)**（官方最后支持 Android 8.1 的版本），模块目录 `/data/adb/modules/zygisk_lsposed/`，管理器为普通应用 `org.lsposed.manager`。`post-fs-data.sh` 用 `/vendor/bin/busybox unshare -m` 提前启动 daemon 并 `setprop dalvik.vm.dex2oat-flags --inline-max-code-units=0`；`service.sh` 只做兜底。实测应用进程 Xposed hook 正常（测试模块在 `com.zcode.deepchat` 成功 hook `Activity.onCreate`）；Vector v2.2 在本机 32 位 Android 8.1 上会导致 system_server 在 `WifiNative.registerNatives` 崩溃，未采用。详见 [lsposed/README.md](./lsposed/README.md)。

### 覆盖挂载实现

- **已存在的目标文件**（如 `/system/etc/hosts`）：直接 `mount <module文件> <目标文件>`，零成本、不改目录。
- **需要在目录里新增条目**（如新增 `/system/priv-app/X/`、`/system/etc/permissions/foo.xml`）：
  目录不能写 → 用 tmpfs 镜像该目录：
  1. 在 `/data/adb/zmod/stage/sN` 挂 tmpfs（沿用原目录 mode/uid/gid），把原目录所有条目 bind 进 staging（符号链接直接重建）
  2. `busybox mount -o rbind <staging> <目标目录>` 一步覆盖（`toybox mount` 的 `-o rbind` 不会带上子挂载，必须用 busybox）
  3. 模块新文件通过 `mkdir/touch + bind` 放进镜像目录
  - 之后在镜像目录里再改深层子目录，会对子目录重复镜像（`writable` 列表去重）
- 多模块按 id 字母序叠加，后挂的覆盖先挂的；`skip_mount` 跳过。
- 模块文件在安装时统一 `root:root`，目录 `755`、文件保留可执行位（`755`）否则 `644`（避免 su 的 `umask 077` 让覆盖文件变成 0600 导致其他进程读不到）。

## 管理器 app（`com.zcode.zmod`，标签「模块链路」）

- 摘要卡：已启用/全部数量、安全模式开关、日志、安装
- 列表：模块名/id/版本/作者/描述；点击切换启用/停用，长按确认标记移除；`待移除` 状态显示
- 安装：扫描 `/sdcard/zmod/*.zip` 与 `/sdcard/Download/*.zip`，点选后调 `zmod install`（设备端 `busybox unzip` 解包）
- 日志：弹窗查看 `boot.log` 最近 80 行
- 需要 `INTERNET` 权限（走 `/system/bin/su` 的 `toybox nc` 127.0.0.1）；`install.sh` 自动把自身 uid 写进 `/data/adb/zcodesu/policy`

## 命令速查

```bash
# 安装引擎（需 adb root；改 init rc 后需重启）
cd OPPO手表-模块链路 && ./install-zmod.sh [--reboot]

# 构建 / 安装管理器
cd OPPO手表-模块链路/app && ./build.sh
cd .. && ./install.sh

# 安装模块 zip（电脑侧；或直接放 /sdcard/zmod/ 用 app 安装）
cd OPPO手表-模块链路 && ./install-module.sh module.zip

# Zygisk 兼容加载器（需 adb root；重启生效；恢复用 ./zygisk/restore-zygisk.sh）
cd OPPO手表-模块链路/zygisk && ./build.sh && ./install-zygisk.sh [--with-test] [--reboot]

# LSPosed v1.9.2（依赖上面的 Zygisk 加载器；需 adb root；重启生效；恢复用 ./lsposed/restore-lsposed.sh）
cd OPPO手表-模块链路/lsposed && ./install-lsposed.sh [--reboot] [--no-manager]

# 表端 CLI（root shell 或 su）
zmod list [--porcelain]     # 模块列表
zmod status                 # safe/挂载/日志摘要
zmod enable <id>            # 启用（重启生效）
zmod disable <id>           # 停用（重启生效）
zmod remove <id>            # 标记移除（重启清理）
zmod uninstall <id>         # 立即删目录
zmod install <dir|zip>      # 安装
zmod mount / zmod unmount   # 运行时立即挂载/卸载全部覆盖（调试/急救；已启动 app 看不到新挂载）
zmod safe [on|off|status]   # 安全模式
```

示例模块：

```bash
cd examples/zmod-demo && zip -qr /tmp/zmod-demo.zip . && cd ../..
./install-module.sh /tmp/zmod-demo.zip    # 重启后：/system/etc/zmod_demo.txt 出现，demo.log 记录两阶段脚本
```

## 安全与恢复

- **安全模式**：`touch /data/adb/zmod/safe`（或 `zmod safe on`、app 里点安全模式），下次开机跳过全部模块覆盖、脚本与 Zygisk 模块加载。
- **运行时卸载**：`zmod unmount` 拆掉 `/system/*`、`/vendor/*` 下所有覆盖和 staging 挂载，立即恢复原分区视图（已加载进内存的进程不受影响）。
- **防卡开机**：init 用 `timeout 90` 包住 `boot-early`；模块脚本各自有 10/20s 超时；挂载失败只写日志。
- **电量约束**：与仓库约定一致——电量 < 15% 不重启；`install-zmod.sh --reboot` 会先检查电量。
- 重启后时间同步前 RTC 可能不准（日志里会出现 1970/01-02 之类时间戳），属设备正常现象，不影响启动顺序。

## 实测记录（2026-12-29，OW20W2 / Android 8.1 / kernel 4.9）

- 运行时 `zmod mount` + `zmod unmount`：示例模块新增文件 `/system/etc/zmod_demo.txt`，`/system/etc` 61 项 → 62 项，原 `hosts` 等可读；卸载后恢复 61 项、无残留挂载。
- 新目录 + `system/vendor` 映射：`/system/etc/zmodtestdir/a.txt`、`/vendor/etc/zmod_vendor_test.txt`（经 `/system/vendor` 软链也可读），`mirrored=3 files=3`。
- 直接覆盖已存在文件：bind 到只读 `/system/etc/hosts` 成功并正常读回。
- 重启实测（装机模块）：`boot-early` 镜像 `/system/etc` + `/vendor/etc`（约 4–6s），`post-fs-data.sh` 与 `boot-late` 的 `service.sh` 均执行成功（`boot.log` 记录完整）；清空模块后空跑开机正常。
- `remove` 标记重启清理：两个测试模块目录被删除、覆盖文件消失、无残留挂载，`zcodesu` 与 `zmod_late` 均正常。
- `customize.sh`：`ui_print`/`set_perm`/`set_perm_recursive` 生成文件并落盘成功。
- 管理器 app：列表/切换启停/长按移除/日志弹窗/安装弹窗/空状态均实机验证；从 app 经 su 安装 zip 后模块文件权限为 644/755。
- Zygisk 兼容加载器（`zygisk/`）：真实重启后注入 zygote，API v5 测试模块在 `system_server` 与全部启动应用完成 `onLoad`/`pre`/`post`，companion 返回 uid=0，`exemptFd`/模块目录 fd/companion socket 跨 specialization 存活；详见 [zygisk/README.md](./zygisk/README.md)。
- LSPosed（`lsposed/`）：官方 v1.9.2 真实重启后正常启动（系统无 crash，`lspd` 存活），管理器正常打开并识别模块；测试模块 `com.zcode.vectortest` 在 `com.zcode.deepchat` 完成 `HANDLE_LOAD`/`HOOK_INSTALLED`/`HOOKED_ONCREATE`（`SplashActivity` 与 `ChatActivity`）；`getprop dalvik.vm.dex2oat-flags` 为 `--inline-max-code-units=0`。Vector v2.2 (3080) 在本机 32 位 Android 8.1 上注入 system_server 后于 `WifiNative.registerNatives` 崩溃，已弃用；详见 [lsposed/README.md](./lsposed/README.md)。
