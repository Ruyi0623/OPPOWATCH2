# OPPO Watch 系统维护

OW20W2（Android 8.1，A92 固件）的系统级改动：**ShellRoot 自建 su 守护进程** + 低电守护 + 官方 recovery 恢复。

## 1. 低电守护（lowbat）

**背景**：这块表会一路用到 1% 然后硬断。`/data` 是 ext4 `noauto_da_alloc`，
硬断时未落盘的写入会丢，表现为设置/应用数据回退、重启卡第二屏或卡表盘。
所以要在电量耗尽前做一次受控关机（先 `sync` 再 `reboot -p`）。

**实现**：`lowbat.sh` 由 init 以 root 启动（`/system/etc/init/lowbat.rc`，
`class late_start`），每 60 秒读一次
`/sys/class/power_supply/battery/{capacity,status}`：

- 电量 ≤5% 且没有任何充电器在线，连续 3 次（约 3 分钟）→ `sync` ×2 → `reboot -p`；
- 只要 `ac/usb/dc/wireless/pc_port` 任一 online，或电池状态是 Charging/Full，就绝不关机；
- 日志：`/data/local/tmp/lowbat.log`；进程：`getprop init.svc.lowbat`（应为 running）。

**安装 / 更新**（需要 adb root）：

```
./install-lowbat.sh
adb reboot
```

**验证**：

```
adb shell getprop init.svc.lowbat        # running
adb shell cat /data/local/tmp/lowbat.log # lowbat start / boot completed, monitoring
```

**撤销**：

```
adb root; adb shell 'mount -o remount,rw /system
  rm -f /system/bin/lowbat.sh /system/etc/init/lowbat.rc
  mount -o remount,ro /system'
adb reboot
```

**注意**：OTA 或恢复出厂会清掉 `/system` 里的这两个文件，之后重跑
`install-lowbat.sh` 即可。`/system/bin/lowbat.sh` 的权限必须是
`root:root 0755 + u:object_r:system_file:s0`（脚本已经设好）。

## 1.5 ShellRoot — 自建 su 守护进程（系统模式 root）

**背景**：这台表 `adbd` 是 root，但系统里没有 `su`，app 进程又带
`PR_SET_NO_NEW_PRIVS`，所以塞个 setuid-root 二进制没用。Magisk 要改 boot
分区，而这台表**没有 fastboot 兜底**（`adb reboot bootloader` 直接回 Android），
刷坏就是砖，所以走 init 起守护进程这条路。

**实现**（`su-daemon/` + `root-manager/`）：

- `/system/etc/init/zcodesu.rc` → init 以 `user root` 启动 `/system/bin/zcodesu.sh`，
  后者用 `app_process` 跑 `zcode.SuDaemon`，监听 `127.0.0.1:54321`；
  服务带 `input log adb sdcard_rw sdcard_r inet net_bt_admin net_bt net_bw_stats readproc uhid`
  附加组，子 shell 与 `adb shell` 权限组一致；
- `/system/bin/su` 是**纯 shell 客户端**（`toybox nc`）。**不能用 app_process 做客户端**：
  app 身份下 ART 改不了 dalvik-cache 属主，直接 abort；
  支持 `-c CMD`、交互 shell、`-l/-`、`-s`（忽略）、`-v/--version`、`su 0 cmd`、`--`；
  多行或超过 3000 字符的命令走 `CMDRAW2` 协议，不再被行截断；
  客户端用 `CMD2`/`CMDRAW2`/`SHELL2` 协议，守护进程在输出末尾回传
  退出码行，`su -c 'exit 3'; echo $?` 输出 3（拒绝/超限为 126，
  守护进程未运行或对端是旧版时为 125）；新客户端与新守护进程须配套
  部署（install-su.sh 两端一起装），旧客户端仍可连接但拿不到退出码；
  客户端不再给 `nc` 加 `-w 5`（那会掐断长时间无输出的命令），守护进程
  对第一行（10s）与 CMDRAW 正文（30s 空闲）设读超时、命令执行后不设
  超时，并用有界线程池处理连接；第一行超过 64KiB 或 CMDRAW 正文
  超过 1MiB 时明确报错拒绝执行，绝不截断后执行；
  `su -c` 的命令经 `HOME=/`、`USER/LOGNAME=root`、`SHELL=/system/bin/sh` 环境运行；
- 鉴权：守护进程拿客户端端口去 `/proc/net/tcp` 反查**完整四元组**
  （`0100007F:<port> → 0100007F:D431`）并校验状态为 ESTABLISHED/FIN_WAIT1/FIN_WAIT2
  （客户端 `printf | nc` 会立刻半关闭，所以常是 FIN_WAIT；**绝不接受 TIME_WAIT(06)**，
  它的 uid 字段恒为 0 会被误判成 root）；
  `root(0)` / `shell(2000)` / `< 10000` 的系统进程永远放行，管理器隐含放行
  （`packages.list` 缓存按 mtime+size 失效，重装换 uid 后仍可用），
  其余 app 必须在 `/data/adb/zcodesu/policy` 里列出 uid（默认拒绝）；
- 管理器 `com.zcode.sumgr`（普通 /data 应用，`OPPO手表-系统维护/root-manager/`）：
  列出第三方应用（附 uid），点一下切换允许/拒绝，通过 `su` 把策略写回
  `/data/adb/zcodesu/policy`（root:root 0644），写入后用 `ZCODE_POLICY_OK` 回执校验；
- 客户端断开（写回失败）会立刻销毁对应的 root 子进程，避免孤儿 shell 泄漏。

**安装 / 更新**：

```
cd OPPO手表-系统维护 && ./install-su.sh          # 构建 + 安装 + 清理 dex 缓存 + 热重启守护进程
./install-su.sh --reboot                        # 顺带重启手表（改了 zcodesu.rc 的 group 等后生效）
cd OPPO手表-系统维护 && ./root-manager/install.sh  # 管理器（不需要 root）
```

> 更新 `su.dex` 后**必须**清掉 `/data/dalvik-cache/*/system@etc@zcode-su@su.{dex,vdex}`
> （install-su.sh 已做），否则 ART 会报 `Dex checksum does not match`。
> 改 `zcodesu.rc`（如 group 行）要重启手表才完整生效，dex/client 热重启即可。

**验证**：

```
adb shell getprop init.svc.zcodesu   # 应为 running
adb shell 'su -c id'                 # uid 2000 → uid=0
adb shell 'su -c "a=1
echo \$a"'                           # 多行命令
adb shell run-as <某个未允许的调试包> su -c id   # 应输出 permission denied for uid N
```

**能力边界 / 代价**：

- 这是**真 root shell**（uid 0），但**没有** Magisk 的模块、Zygisk、隐藏 root、
  DenyList；OTA 或恢复出厂会清掉，重跑 `install-su.sh` 即可；
- 默认策略是**拒绝所有第三方 app**，只有 init/shell/系统进程和管理器免检；
  要放行谁就在管理器里点一下；
- `su -c` 传递子命令退出码（协议见上）；为剥离退出码行，输出按行
  转发并保留两行延迟，面向文本输出——二进制输出请在命令内部重定向
  到文件，不要经 su 的 stdout 回传；
- Shizuku 已验证：`Starting with root...` 通过 `su` 起服务，`shizuku_server`
  以 root 运行，商店（`com.qx.wysappmarket`）的静默安装可用。

## 2. 官方 recovery

**现状**：recovery 分区已刷回官方 A92 镜像（TWRP 已移除）。

校验依据：`/system/bin/install-recovery.sh` 期望的 recovery SHA1 是
`461098e5b37a03054a57cfb779591cbcbbfd7ec2`，与 `recovery_原厂_A92.img` 完全一致；
其 AVB `recovery_id` 也与设备的 `ro.expect.recovery_id`（`0xd9c306dc…”`）一致。
刷完后开机日志里 `install-recovery.sh` 报 `Recovery image already installed`。

**当前分区 sha256**：`785dffd17825e82cdce481ef1148d927dda76d4b434fb4d173be4c1a3a880c82`

**TWRP 备份**：`twrp-recovery-backup-20261209.img`（64MiB，
sha256 `f45fe4b1225b1f2d0f62cae6fe44d66d84db746b2696dd00625ddd74a52104b4`），
是刷回官方前从 recovery 分区原样 dd 出来的。分区镜像体积大，
**已从仓库移除**（`.gitignore` 忽略该目录下的 `*.img`），本体应放在
私有备份或 Releases，仓库只保留本节的校验值；需要 TWRP 时从私有
备份取回镜像、先核对 sha256，再用同样方式写回。原厂 boot 备份
`magisk-backup/boot-orig.img`（32MiB，sha256
`12fe2a3ea6d969cbfb081c7dd1a0d8a9779ed3f8ef80bb33c0a5d2e622dc25cb`）
同理已移出仓库，见 `magisk-backup/README.md`。
注意：从当前仓库树删除不等于从 Git 历史删除，历史里仍有旧镜像与
旧 keystore；是否用 `git filter-repo` 清理历史（会改写提交历史、
需通知协作者重新克隆）由维护者决定。

**恢复官方 recovery**：

```
./restore-stock-recovery.sh "/path/to/recovery_原厂_A92.img"
```

**恢复 TWRP**（会失去官方充电策略/充电动画）：

```
adb root
adb push /path/to/private-backup/twrp-recovery-backup-20261209.img /data/local/tmp/twrp.img
adb shell 'dd if=/data/local/tmp/twrp.img of=/dev/block/bootdevice/by-name/recovery bs=4096 && sync'
```

**注意**：不要用官方 recovery 的 `wipe data` 之外的方式清 `/data`；官方 recovery
本身就会格式化 /data（等于恢复出厂），它不是用来"修复"用户数据的。

## 3. 使用侧约束（比脚本更重要）

- 电量 <15% 不要重启、不要强制关机；掉电后插充电头等 20–30 分钟（≥30%）再开机。
- 不要在低电时进 recovery/TWRP。
- 关键数据（健康库是 SQLCipher，坏了修不了）建议定期备份
  `/data/user_de/0/com.heytap.wearable.health/databases/health.db`、
  `/data/user_de/0/com.heytap.wearable.launcher/databases/*.db`、
  `/data/system/users/0/settings_*.xml`。
