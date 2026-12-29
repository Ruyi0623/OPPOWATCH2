# OPPO Watch 阅读省电调度

设备：OPPO `OW20W2`（SDM429W，4×A53 960MHz–2016MHz），已 root，adb 可用。

轻智能/长续航模式跑在独立 MCU 的 RTOS 上，装不了 Android 阅读器。
这个项目不碰 MCU，只调 Android 侧的 CPU 调度和屏幕/无线电，让智能模式下看小说尽量省电。

## 档位

| 命令 | CPU | 说明 |
|---|---|---|
| `./power.sh smooth` | 4 核，schedutil，960–1497MHz | **推荐**，恢复原厂上限，跟手 |
| `./power.sh balanced` | 4 核，schedutil，960–1305MHz | 折中，少一点峰值性能 |
| `./power.sh extreme` | 仅 cpu0，锁 960MHz powersave | 最省，但明显卡顿（实测启动约 3 秒） |
| `./power.sh turbo` | 4 核，schedutil，960–2016MHz | 解锁原厂高频，发热/耗电增加 |
| `./power.sh normal` | 4 核，schedutil，960–1497MHz | 恢复亮度/动画/息屏/触感等系统设置 |
| `./power.sh status` | — | 查看当前 CPU、亮度、无线电状态 |

所有阅读档位都会同时做：

- 亮度 `10/255`（可用 `BRIGHTNESS=20 ./power.sh smooth` 覆盖）
- 关闭窗口/过渡/动画时长
- 关 WiFi、蓝牙、NFC，关定位
- 息屏 30 分钟、关抬腕亮屏、关常亮显示
- 关触感和按键音

## 实测（同一书架界面连续滑动，仅供参考）

| 调度 | App 启动 | Janky frames |
|---|---|---|
| 4 核 1497MHz schedutil（原厂） | 1.3–1.5 s | ~4.5% |
| 4 核 960MHz powersave | 1.4–1.6 s | ~5.9% |
| 1 核 960MHz powersave | ~3.2 s | 明显卡顿 |

结论：卡顿主要来自关核，不是降频。要保流畅就保持 4 核，
省电靠亮度和无线电；CPU 峰值降频收益很小。

## 2016MHz 解锁实测

- 单核 shell 循环 10 万次：1497MHz 5.67s → 2016MHz 4.2s（约 +25%）
- 四核并行：5.7s → 4.5s
- 阅读器启动：1.3–1.5s → 1.2–1.35s
- CPU 温度：28°C → 35°C（短时测试），电池 24°C 左右

2016MHz 是原厂保留频率，不算真正超频，但已经高于出厂上限；
长期跑会明显更热、更耗电，建议只在对流畅度有要求时临时开。

## 使用

```
cd OPPO手表-省电调度
./power.sh smooth
./power.sh status
```

也可以直接指定 adb：

```
ADB=/path/to/adb ./power.sh smooth
```

## 注意

- **CPU 设置重启后失效**，需要重新运行脚本；屏幕/无线电设置会保留。
- WiFi/蓝牙关闭后，在线阅读器无法加载新章节，只能看已缓存内容。
  需要联网时先 `svc wifi enable`，或运行 `./power.sh normal` 后再开。
- `normal` 不会自动打开 WiFi/蓝牙/NFC（手表原本就处于飞行模式）。
- 亮度 10 很暗，室外可能看不清；用 `BRIGHTNESS=30 ./power.sh smooth` 重跑即可。
- `extreme` 只建议在“插着电/不着急”的场景用，日常会卡。

## 表端手动调度面板（panel/）

有 root 之后可以把上面这套搬到手表上直接点，不用连电脑。

- 包名 `com.zcode.powerctl`，普通 /data 应用，`panel/install.sh` 安装；
- 依赖自建 su（`OPPO手表-系统维护/su-daemon`）：安装脚本会把本应用 uid 写进
  `/data/adb/zcodesu/policy`，否则它调不动 root；
- **必须声明 `android.permission.INTERNET`**：`su` 客户端是 `toybox nc` 走
  127.0.0.1，没有网络权限时 socket 直接被拒（这个坑踩过一次）；

功能：

| 区块 | 操作 |
| --- | --- |
| 档位 | 流畅 / 均衡 / 极致 / 狂飙 / 恢复，对应 `power.sh` 的 smooth/balanced/extreme/turbo/normal 的 CPU 部分 |
| 核心 | CPU0–3 单个开关（CPU0 不能关），写 `cpuN/online` |
| 频率 | 最大/最小按设备可用频率表逐档 +/−，写 `scaling_max_freq` / `scaling_min_freq` |
| 调频器 | schedutil → powersave → performance → ondemand → conservative 循环 |
| 屏幕 | 亮度 ±12（写 settings + lcd-backlight），息屏 15s/30s/1min/5min/30min |
| 无线电 | WiFi / 蓝牙开关（`svc wifi`、`svc bluetooth`） |

顶部状态行显示在线核数、当前调频器、CPU0 实时频率、电量/温度/最大/最小频率。
注意：**刚启动的 2 秒内系统会做交互 boost**（min=max=最高频），面板会在 2.5 秒后
自动刷新一次，那时才是真实策略。

`scaling_min_freq` / `scaling_max_freq` 在所有核上是 `0660 system:system`，普通 app
读不到，所以面板读状态是走一次 `su -c` 批量读，写也走 `su`。
