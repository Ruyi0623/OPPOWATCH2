# OPPOWATCH2 工具使用教程

从一台原厂 OPPO Watch 2 到全套工具可用，完整流程如下。每一步的细节见对应子项目 README。

全平台统一入口在 `tools/`：Linux / macOS 用 `./tools/watch2.sh <命令>`，Windows 用 `tools\watch2.bat <命令>`（安装类脚本经 Git Bash 执行，需先装 Git for Windows）。命令：`root`、`su`、`lowbat`、`zmod`、`wifi`、`power <档位>`、`fanqie`、`ai`、`esim`、`verify`。

## 第 0 步：准备

- 设备：OPPO Watch 2（OW20W1 / OW20W2），固件 A.89 或 A.92，boot 为原厂，BL 已解锁（`orange`）
- 电脑：Windows / Linux / macOS，装好 `adb`；手表开启 USB 调试并授权本机 adb 密钥
- 确认固件版本：`adb shell getprop ro.build.display.id`
- 电量保持 50% 以上，全程不要拔线；电量低于 15% 不要重启

## 第 1 步：一键 Root（获取 adb root）

对应命令：`watch2 root`，细节见 [OPPO手表-一键Root](./OPPO手表-一键Root/README.md)（并入 lokkl-LZY/oppowatch2-root，Apache-2.0）。

1. 从 [Release](https://github.com/Ruyi0623/OPPOWATCH2/releases/tag/onekey-root-v8) 下载镜像与二进制，放回 `OPPO手表-一键Root/` 目录（原厂 recovery 附件名中的 `.` 改回 `原厂`）
2. Windows 双击 `一键Root.bat`；Linux / macOS 运行 `bash auto_root.sh`
3. 脚本自动检测固件版本、预置载体 App 并开始磨机（平均 35–45 分钟命中，期间手表反复复位是正常现象，不要拔线）；第 25 轮按提示做一次电池冷启动
4. 命中后自动刷入 v7 boot（永久 adb root + 无线 adb + 开机 Permissive）与 TWRP v8 recovery 并重启
5. 验证：`adb shell id` 应为 `uid=0`；`adb shell getenforce` 应为 `Permissive`

注意：已是 root 时脚本会直接停止（退出码 6），不要重复刷。回滚方法见一键Root README。原项目面向 OW20W1，OW20W2 刷前请自行确认镜像匹配。

## 第 2 步：安装 ShellRoot（常驻 su）

对应命令：`watch2 su`（含 Root 管理器），可选 `watch2 lowbat`。

adb root 只给电脑用；让手表 App 也能申请 root，需要 ShellRoot：

```bash
cd OPPO手表-系统维护
./install-su.sh            # 安装 su 守护进程（需 adb root）
./root-manager/install.sh  # 安装 Root 管理器
./install-lowbat.sh        # 可选：低电守护
adb shell 'su -c id'       # 验证 uid=0，或用 watch2 verify
```

第三方 App 调用 su 前，在 Root 管理器里点选放行（写入 `/data/adb/zcodesu/policy`），且 App 必须声明 `INTERNET` 权限。

## 第 3 步：安装模块链路（可选）

对应命令：`watch2 zmod`。

```bash
cd OPPO手表-模块链路
./install-zmod.sh          # 安装 zmod 引擎，重启后生效
./install.sh               # 安装管理器
./install-module.sh module.zip
```

急救：`zmod safe on` 下次开机跳过全部模块；`zmod unmount` 立即拆掉所有覆盖。

同一目录的 `zygisk/` 子项目提供 Zygisk 兼容加载器（可选，需 Android NDK 构建）：

```bash
cd OPPO手表-模块链路/zygisk
./build.sh
./install-zygisk.sh --reboot   # 恢复用 ./restore-zygisk.sh --reboot
```

LSPosed / Xposed 框架在同一目录的 `lsposed/` 下（依赖上面的 Zygisk 加载器）：

```bash
cd OPPO手表-模块链路/lsposed
./install-lsposed.sh --reboot  # 恢复用 ./restore-lsposed.sh --reboot
```

## 第 4 步：按需安装其余工具

| 工具 | 入口命令 | 手动命令 | 说明 |
| --- | --- | --- | --- |
| WiFi 认证修复 | `watch2 wifi` | `cd OPPO手表-WiFi认证修复 && ./install.sh` | 修复网页认证 WiFi 被断网 |
| 省电调度 | `watch2 power smooth` | `cd OPPO手表-省电调度 && ./power.sh smooth` | 档位调度；`./panel/install.sh` 装表端面板 |
| 番茄下载 | `watch2 fanqie` | `cd OPPO手表-番茄下载/app && ./build.sh && cd .. && ./install.sh` | 搜索、书架、断点续传、多格式导出 |
| AI 聊天 | `watch2 ai` | `cd OPPO手表-AI聊天/app && ./build.sh && cd .. && ./install.sh` | 多供应商流式聊天、语音、联网搜索 |
| eSIM 开通 | `watch2 esim` | `cd OPPO手表-eSIM开通 && ./install.sh` 后用 `./esim.sh` | 需自备激活码，严格按子项目文档操作 |

构建手表 App 需要 JDK 17 与 Android SDK，环境变量说明见根 README「运行与构建环境」。

## 第 5 步：日常维护

- OTA 升级或恢复出厂会清除 `/system` 改动：重新跑第 2 步起的 install 脚本即可（adb root 若丢失，先重跑第 1 步）
- 恢复官方 recovery：`cd OPPO手表-系统维护 && ./restore-stock-recovery.sh "/path/to/recovery_原厂_A92.img"`
- 不要刷 Magisk/APatch/KernelSU：设备无 fastboot，boot 损坏无回滚手段
- 常驻 App 须用 persistent priv-app，ColorOS 会 force-stop `/data` 后台应用

## 常见问题

- 磨机中手表反复复位：正常现象，失败轮次多以 DSP 异常复位收场，不要拔线
- `INSTALL_FAILED_UPDATE_INCOMPATIBLE`：`adb uninstall com.gc.p2` 后重装载体 App
- 设备 offline 几分钟又回来：USB 枚举抖动，30–60 秒自愈
- App 调用 su 无反应：检查 Root 管理器是否放行、App 是否声明 `INTERNET` 权限
- 更多故障速查见一键Root README 与根目录 AGENTS.md
