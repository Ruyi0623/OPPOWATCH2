# OPPO Watch OW20W2 工具集

围绕 **OPPO Watch OW20W2** 的系统改造、root、模块链路与原生手表应用集合。

本仓库的起点是 **ShellRoot**：这台手表没有 fastboot，也不能刷 Magisk，于是通过 init 守护进程 + 纯 shell 客户端，实现了真正的 `uid=0` root shell。此后在它之上逐步完成了系统维护、systemless 模块链路、WiFi 认证修复、eSIM 开通、省电调度，以及多个原生手表应用。

> ⚠️ 本仓库内容仅用于个人设备的研究、学习与维护。改写 `/system`、操作分区与 eUICC 存在风险，请自行承担后果。

## 项目总览

| 项目 | 包名 / 入口 | 说明 |
| --- | --- | --- |
| [OPPO手表-系统维护](./OPPO手表-系统维护/README.md) | `zcodesu` / `com.zcode.sumgr` | **ShellRoot 自建 su 守护进程**、Root 管理器、低电守护、官方 recovery 恢复与 boot 备份 |
| [OPPO手表-模块链路](./OPPO手表-模块链路/README.md) | `com.zcode.zmod` | **zmod**：Magisk 风格 systemless 模块链路，支持开机两阶段脚本、启停、日志与 zip 安装 |
| [OPPO手表-WiFi认证修复](./OPPO手表-WiFi认证修复/README.md) | `com.zcode.captivebridge` | 修复网页认证（captive portal）WiFi 被系统断网的问题，persistent priv-app |
| [OPPO手表-省电调度](./OPPO手表-省电调度/README.md) | `power.sh` / `com.zcode.powerctl` | CPU/亮度/无线电档位脚本 + 表端实时调度面板 |
| [OPPO手表-番茄下载](./OPPO手表-番茄下载/README.md) | `com.zcode.fanqie` | FanQie Downloader：搜索、书架、多线程断点下载、TXT/MD/EPUB 导出 |
| [OPPO手表-AI聊天](./OPPO手表-AI聊天/README.md) | `com.zcode.deepchat` | 深聊 DeepChat：OpenAI 兼容多供应商、流式思考、语音输入/朗读、联网搜索 |
| [OPPO手表-eSIM开通](./OPPO手表-eSIM开通/README.md) | `com.zcode.esimctl` | 自建 eSIM 开通链路：HeyLPA `AgentService` 下载 profile + Telephony 逻辑通道管理 ES10 |

### 亮点速览

- **ShellRoot（自建 su）** — init 以 root 运行 `zcode.SuDaemon`，监听 `127.0.0.1:54321`；`/system/bin/su` 是 `toybox nc` 纯 shell 客户端；通过 `/proc/net/tcp` 完整四元组反查客户端 uid 鉴权，默认拒绝第三方应用，策略文件为 `/data/adb/zcodesu/policy`。
- **zmod 模块链路** — 模块放在 `/data/adb/modules/<id>/`，开机 `post-fs-data` 阶段用 bind / tmpfs 镜像覆盖 `/system`、`/vendor`，不改动 mirror 源；带 `zmod safe on` 与 `zmod unmount` 急救。
- **低电守护与 recovery** — 电量 ≤5% 且未充电时 `sync` 后受控关机；保留官方 recovery 恢复脚本与 TWRP/boot 镜像备份。
- **网页认证 WiFi 修复** — 关闭系统 captive portal 检查，由 persistent priv-app 自行探测并弹出登录 WebView。
- **eSIM 开通** — 下载与 ES10 管理均已跑通，目前只差真实激活码。
- **省电调度** — `smooth / balanced / extreme / turbo / normal / status` 档位，以及表端面板。
- **FanQie Downloader** — 直连番茄官方 App 匿名阅读协议，多身份并发、断点续传与多格式导出。
- **深聊 DeepChat** — 手表端 AI 聊天客户端，支持多模型、流式思考、语音输入/朗读、联网搜索与上下文缓存统计。

## 目录结构

```
.
├── README.md                       本文件
├── LICENSE                         MIT License
├── AGENTS.md                       开发/维护详细笔记（根因分析、实测数据与注意事项）
├── OPPO手表-系统维护/
│   ├── su-daemon/                  ShellRoot：自建 su 守护进程与 shell 客户端
│   ├── root-manager/               Root 管理器 com.zcode.sumgr
│   ├── lowbat.sh / lowbat.rc       低电守护
│   ├── install-su.sh               安装/更新 su
│   ├── install-lowbat.sh           安装低电守护
│   ├── restore-stock-recovery.sh   恢复官方 recovery
│   └── magisk-backup/              boot 备份等留档
├── OPPO手表-模块链路/
│   ├── zmod/                       zmod 主引擎 + init rc + installer 兼容层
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
│   ├── docs/                       设计/计划文档
│   └── install.sh
└── OPPO手表-eSIM开通/
    ├── app/                        priv-app com.zcode.esimctl（ES10 APDU）
    ├── tools/                      heyagent.dex（HeyLPA AgentService 辅助器）
    ├── esim.sh                     命令行入口
    ├── install.sh
    └── revert.sh
```

## 设备与构建环境

- **设备**：OPPO OW20W2（Android 8.1 / API 27，Snapdragon SDM429W，372×430 分辨率，320dpi）。
- **轻智能模式**：运行在独立 MCU 的 RTOS 上，Android APK 无法在轻智能 / 长续航模式下运行。
- **root**：`adb root` 可用；系统原有 `su` 已替换为仓库内的自建 `su`（`/system/bin/su` + init 服务 `zcodesu`）。第三方应用需要先加入 `/data/adb/zcodesu/policy` 放行列表（用 Root 管理器点选）。
- **系统分区**：root 下可 `mount -o remount,rw /system`，无 dm-verity 强制校验。
- **构建环境**：
  - JDK 17（`~/opt/jdk-17.0.21+9`）
  - Android SDK：`~/Android/Sdk`
  - build-tools 36.0.0、platform `android-36/android.jar`
  - 所有脚本支持 `ADB=/path/to/adb` 环境变量覆盖
- **adb**：`~/Android/Sdk/platform-tools/adb`

## 快速开始

```bash
# 1. 自建 su（ShellRoot）+ Root 管理器（需 adb root）
cd OPPO手表-系统维护
./install-su.sh
./root-manager/install.sh

# 2. 系统维护：低电守护 / 恢复官方 recovery
./install-lowbat.sh
./restore-stock-recovery.sh "/path/to/recovery_原厂_A92.img"

# 3. zmod 模块链路
cd ../OPPO手表-模块链路
./install-zmod.sh                  # 安装引擎（需 root，重启生效）
cd app && ./build.sh && cd ..
./install.sh                       # 安装管理器
./install-module.sh module.zip     # 安装模块 zip

# 4. WiFi 认证修复（persistent priv-app，需 root）
cd ../OPPO手表-WiFi认证修复
./install.sh

# 5. 省电调度
cd ../OPPO手表-省电调度
./power.sh smooth                  # 推荐档位：4 核 + schedutil + 960–1497MHz
./power.sh status
./panel/install.sh                 # 安装表端面板（自动放行 su uid）

# 6. 表端应用（普通 /data 应用，adb install 即可）
cd ../OPPO手表-番茄下载/app && ./build.sh && cd .. && ./install.sh
cd ../OPPO手表-AI聊天/app && ./build.sh && cd .. && ./install.sh

# 7. eSIM 开通（需 root）
cd ../OPPO手表-eSIM开通
./install.sh                       # 安装 priv-app 并重启
./esim.sh eid
./esim.sh profiles
./esim.sh add "LPA:1\$smdp\$token"
./esim.sh enable <iccid-hex>
```

验证 root 是否可用：

```bash
adb shell getprop init.svc.zcodesu   # running
adb shell 'su -c id'                 # uid=0
```

## 重要提醒

1. **没有 fastboot**：`adb reboot bootloader` 会直接回到 Android。不要在这台手表上刷 Magisk / APatch / KernelSU，刷坏 boot 没有回滚手段；原厂 boot 备份仅作留档。
2. **不要低电重启**：电量 <15% 不要重启或强制关机；≤5% 时低电守护会 `sync` 后受控关机。电量耗尽可能损坏 `/data`（ext4 `noauto_da_alloc`）。
3. **常驻应用必须走 persistent priv-app**：ColorOS 会 force-stop `/data` 安装的后台应用并过滤广播，`/system/priv-app` + `android:persistent="true"` 才能可靠自启。
4. **通过自建 su 执行 root 操作的应用必须声明 `android.permission.INTERNET`**：`su` 客户端通过 `toybox nc` 连接 `127.0.0.1:54321`，没有网络权限时 socket 会被拒绝。
5. **流畅优先于省电**：卡顿主要来自关核而非降频，日常使用保持 4 核在线；CPU sysfs 设置重启后失效，屏幕/无线电设置会保留。
6. **eSIM 危险操作**：严禁误调用 `/reseteuicc` 或 `es10_delete`；`gsm.sim.state=NOT_READY` + ServiceState POWER_OFF 在无 profile 时属于正常状态。
7. **OTA / 恢复出厂会清掉 `/system` 中的改动**，重新运行对应项目的 `install.sh` 即可。

## 文档

- 各子项目根目录的 `README.md`：功能说明、构建/安装、实测数据与注意事项。
- [AGENTS.md](./AGENTS.md)：按项目汇总的详细技术笔记、根因分析、命令速查与踩坑记录。

## 贡献者

- **Ruyi** — 作者与维护者
- **[ZCODE](https://github.com/zai-org/ZCode)** — 贡献者（AI 编程协作、项目整理与文档重写）

各子项目 README 中提及的开源参考项目，同样向原作者致谢。

## 许可证

本项目采用 [MIT License](./LICENSE)。
