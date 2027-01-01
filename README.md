# OPPO Watch OW20W2 工具集

![OPPO Watch OW20W2 工具集](./assets/promo.svg)

## 概述

本项目集面向 OPPO Watch OW20W2，收录该系统上的 root、系统维护、模块链路、网络认证修复、eSIM 开通、省电调度及原生手表应用。

项目的初始基础为 ShellRoot：由于设备不具备 fastboot，且无法通过 Magisk 修改 boot，项目采用 init 守护进程配合纯 shell 客户端实现 `uid=0` 的 root shell。此后在 ShellRoot 的基础上完成了系统维护、systemless 模块链路、WiFi 认证修复、eSIM 开通、省电调度以及多个原生手表应用。

本仓库内容仅用于个人设备的研究、学习与维护。修改 `/system`、操作分区及 eUICC 均存在风险，使用前应完整阅读对应项目的说明文档。

## 项目组成

| 项目 | 主要组件 / 包名 | 功能说明 |
| --- | --- | --- |
| [OPPO手表-一键Root](./OPPO手表-一键Root/README.md) | — | 前置步骤：fastrpc 漏洞链一键永久 Root（并入 lokkl-LZY/oppowatch2-root，Apache-2.0；面向 OW20W1 A.89/A.92，含 boot/TWRP 镜像） |
| [OPPO手表-系统维护](./OPPO手表-系统维护/README.md) | `zcodesu`、`com.zcode.sumgr` | ShellRoot 自建 su 守护进程、Root 管理器、低电守护、官方 recovery 恢复脚本及 boot 分区备份 |
| [OPPO手表-模块链路](./OPPO手表-模块链路/README.md) | `com.zcode.zmod` | zmod：Magisk 风格 systemless 模块链路，支持开机两阶段脚本、模块启停、日志查看与 zip 安装 |
| [OPPO手表-WiFi认证修复](./OPPO手表-WiFi认证修复/README.md) | `com.zcode.captivebridge` | 修复网页认证 WiFi 被系统断网的问题，以 persistent priv-app 形式运行 |
| [OPPO手表-省电调度](./OPPO手表-省电调度/README.md) | `power.sh`、`com.zcode.powerctl` | CPU、亮度与无线电的档位调度脚本，以及表端实时控制面板 |
| [OPPO手表-番茄下载](./OPPO手表-番茄下载/README.md) | `com.zcode.fanqie` | FanQie Downloader：搜索、书架管理、多线程断点续传及 TXT、Markdown、EPUB 导出 |
| [OPPO手表-AI聊天](./OPPO手表-AI聊天/README.md) | `com.zcode.deepchat` | 深聊 DeepChat：OpenAI 兼容多供应商客户端，支持流式思考、语音输入与朗读、联网搜索 |
| [OPPO手表-eSIM开通](./OPPO手表-eSIM开通/README.md) | `com.zcode.esimctl` | 自建 eSIM 开通链路：通过 HeyLPA `AgentService` 下载 profile，并通过 Telephony 逻辑通道执行 ES10 管理 |

### 功能概要

- **ShellRoot**：位于 `OPPO手表-系统维护/su-daemon/`。init 以 root 身份运行 `zcode.SuDaemon` 并监听 `127.0.0.1:54321`；`/system/bin/su` 为基于 `toybox nc` 的纯 shell 客户端；守护进程通过 `/proc/net/tcp` 中的完整四元组反查客户端 uid 完成鉴权，默认拒绝第三方应用，策略文件为 `/data/adb/zcodesu/policy`。
- **zmod 模块链路**：模块存放于 `/data/adb/modules/<id>/`。系统在开机 `post-fs-data` 阶段通过 bind 挂载或 tmpfs 镜像覆盖 `/system` 与 `/vendor`，不修改系统分区中的原始文件；提供 `zmod safe on` 与 `zmod unmount` 作为应急恢复手段。
- **低电守护与 recovery**：电量不高于 5% 且未接入充电器时，执行 `sync` 后受控关机；仓库保留官方 recovery 恢复脚本，TWRP、boot 分区镜像已移出仓库（只留 SHA-256 校验值，见系统维护 README）。
- **网页认证 WiFi 修复**：关闭系统自带的 captive portal 检查，由 persistent priv-app 自行探测网络状态并显示登录 WebView。
- **eSIM 开通**：profile 下载与 ES10 管理流程均已验证，当前仅缺少可用于实际开通的激活码。
- **省电调度**：提供 `smooth`、`balanced`、`extreme`、`turbo`、`normal`、`status` 档位，并提供表端控制面板。
- **FanQie Downloader**：直接对接番茄官方 App 匿名阅读协议，支持多设备身份并发、断点续传与多格式导出。
- **深聊 DeepChat**：手表端 AI 聊天客户端，支持多模型配置、流式思考过程、语音输入与朗读、联网搜索及上下文缓存统计。

## 目录结构

```
.
├── README.md                       项目说明
├── LICENSE                         MIT License
├── AGENTS.md                       开发与维护笔记（根因分析、实测数据与注意事项）
├── OPPO手表-系统维护/
│   ├── su-daemon/                  ShellRoot：自建 su 守护进程与 shell 客户端
│   ├── root-manager/               Root 管理器 com.zcode.sumgr
│   ├── lowbat.sh / lowbat.rc       低电守护
│   ├── install-su.sh               安装或更新 su
│   ├── install-lowbat.sh           安装低电守护
│   ├── restore-stock-recovery.sh   恢复官方 recovery
│   └── magisk-backup/              boot 备份校验值说明（镜像本体不在仓库）
├── OPPO手表-模块链路/
│   ├── zmod/                       zmod 主引擎、init rc 与 installer 兼容层
│   ├── app/                        管理器 com.zcode.zmod
│   ├── examples/zmod-demo/         示例模块
│   ├── install-zmod.sh             安装引擎
│   ├── install-module.sh           安装模块 zip
│   └── install.sh                  安装管理器
├── OPPO手表-WiFi认证修复/
│   ├── app/                        com.zcode.captivebridge
│   ├── tools/fake-portal/          本地假门户测试服务
│   ├── install.sh
│   └── revert.sh
├── OPPO手表-省电调度/
│   ├── power.sh                    档位调度脚本
│   └── panel/                      表端面板 com.zcode.powerctl
├── OPPO手表-番茄下载/
│   ├── app/                        com.zcode.fanqie 源码与 APK
│   └── install.sh
├── OPPO手表-AI聊天/
│   ├── app/                        com.zcode.deepchat 源码与 APK
│   ├── docs/                       设计及计划文档
│   └── install.sh
└── OPPO手表-eSIM开通/
    ├── app/                        priv-app com.zcode.esimctl（ES10 APDU）
    ├── tools/                      heyagent.dex（HeyLPA AgentService 辅助器）
    ├── esim.sh                     命令行入口
    ├── install.sh
    └── revert.sh
```

## 运行与构建环境

- 设备：OPPO OW20W2，Android 8.1（API 27），Qualcomm Snapdragon SDM429W，分辨率 372×430，密度 320 dpi。
- 轻智能模式：运行于独立 MCU 的 RTOS，Android APK 无法在该模式下运行。
- root：`adb root` 可用。系统原有 `su` 已替换为仓库内的自建实现（`/system/bin/su` 及 init 服务 `zcodesu`）。第三方应用调用 root 前，须将其 uid 加入 `/data/adb/zcodesu/policy` 放行列表，可通过 Root 管理器操作。
- 系统分区：root 权限下可执行 `mount -o remount,rw /system`，当前设备无 dm-verity 强制校验。
- 构建环境（各 `build.sh` 均可通过环境变量覆盖，不必改脚本）：
  - JDK 17：`JAVA_HOME`（默认 `~/opt/jdk-17.0.21+9`，存在才用，否则用 PATH 里的 javac）
  - Android SDK：`ANDROID_SDK_ROOT` / `ANDROID_HOME`（默认 `~/Android/Sdk`）
  - build-tools：`ANDROID_BUILD_TOOLS`（默认 `<SDK>/build-tools/36.0.0`）
  - platform：`ANDROID_PLATFORM_JAR`（默认 `<SDK>/platforms/android-36/android.jar`）
  - adb：`~/Android/Sdk/platform-tools/adb`
  - 签名 keystore 不进仓库：`KEYSTORE` / `KEYSTORE_PASS` / `KEY_PASS` / `KEY_ALIAS`
    环境变量或各 App 目录下的本地 `debug.keystore`（已被 `.gitignore` 忽略）；
    缺失时 build.sh 生成本地 debug keystore 并警告——新签名与已装版本不同，
    覆盖安装会被拒，需先卸载旧版或恢复私有 keystore。
- 所有脚本均支持通过 `ADB=/path/to/adb` 环境变量覆盖 adb 路径。

## 安装与使用

### 系统维护

```bash
cd OPPO手表-系统维护
./install-su.sh
./root-manager/install.sh
./install-lowbat.sh
./restore-stock-recovery.sh "/path/to/recovery_原厂_A92.img"
```

### 模块链路

```bash
cd OPPO手表-模块链路
./install-zmod.sh                  # 安装引擎，需 root，重启后生效
cd app && ./build.sh && cd ..
./install.sh                       # 安装管理器
./install-module.sh module.zip     # 安装模块 zip
```

### 网页认证 WiFi 修复

```bash
cd OPPO手表-WiFi认证修复
./install.sh
```

### 省电调度

```bash
cd OPPO手表-省电调度
./power.sh smooth                  # 推荐档位：4 核，schedutil，960–1497MHz
./power.sh status
./panel/install.sh                 # 安装表端面板，自动写入 su 放行列表
```

### 手表应用

```bash
cd OPPO手表-番茄下载/app && ./build.sh && cd .. && ./install.sh
cd OPPO手表-AI聊天/app && ./build.sh && cd .. && ./install.sh
```

### eSIM 开通

```bash
cd OPPO手表-eSIM开通
./install.sh                       # 安装 priv-app 并重启
./esim.sh eid
./esim.sh profiles
./esim.sh add "LPA:1\$smdp\$token"
./esim.sh enable <iccid-hex>
```

### 验证 root

```bash
adb shell getprop init.svc.zcodesu   # running
adb shell 'su -c id'                 # uid=0
```

## 注意事项

1. 设备不支持 fastboot：执行 `adb reboot bootloader` 会直接返回 Android。不得在该设备上刷入 Magisk、APatch 或 KernelSU，boot 分区损坏后没有回滚手段。原厂 boot 备份仅作留档。
2. 避免低电量重启：电量低于 15% 时不应重启或强制关机。电量不高于 5% 时低电守护会执行 `sync` 后受控关机。电量耗尽可能导致 `/data` 数据损坏（ext4 `noauto_da_alloc`）。
3. 常驻应用须使用 persistent priv-app：ColorOS 会 force-stop 安装在 `/data` 的后台应用并过滤其广播。需要开机自启或常驻的应用应安装至 `/system/priv-app` 并声明 `android:persistent="true"`。
4. 通过自建 su 执行 root 操作的应用必须声明 `android.permission.INTERNET`：`su` 客户端通过 `toybox nc` 连接 `127.0.0.1:54321`，缺少网络权限时 socket 创建会被拒绝。
5. 流畅性优先于省电：卡顿主要来源于关闭 CPU 核心，而非降频。日常使用应保持 4 核在线；CPU sysfs 设置重启后失效，屏幕与无线电设置会保留。
6. eSIM 相关操作须严格遵循项目文档，禁止调用 `/reseteuicc` 与 `es10_delete`。无 profile 时 `gsm.sim.state=NOT_READY` 与 ServiceState POWER_OFF 属于正常状态。
7. OTA 升级或恢复出厂设置会清除 `/system` 中的改动，完成后重新运行对应项目的 `install.sh` 即可。

## 文档

- 各子项目根目录的 `README.md`：功能说明、构建与安装方法、实测数据及注意事项。
- [AGENTS.md](./AGENTS.md)：按项目汇总的技术笔记、根因分析、命令速查与已知问题。

## Contributors

- **Ruyi** — 项目作者与维护者
- **[ZCODE](https://github.com/zai-org/ZCode)** — 贡献者（项目整理、文档重写与开发协作）
- **[zai-org](https://github.com/zai-org)** — 贡献者（项目支持）

各子项目 README 中引用的开源参考项目，其版权归原作者所有。

## 许可证

本项目采用 [MIT License](./LICENSE)。
