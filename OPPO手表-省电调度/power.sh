#!/usr/bin/env bash
# OPPO Watch（OW20W2）阅读省电调度
#
#   ./power.sh smooth    流畅优先（推荐）：4 核 schedutil，上限 1497MHz
#   ./power.sh balanced  折中：4 核 schedutil，上限 1305MHz
#   ./power.sh extreme   极致：仅 1 核，锁 960MHz powersave（会明显卡顿）
#   ./power.sh turbo     解锁 2016MHz（只改 CPU，不动屏幕/无线电，发热耗电会上去）
#   ./power.sh normal    恢复 CPU/亮度/动画/超时等系统设置
#   ./power.sh status    查看当前状态
#
# 所有档位共用同一套“阅读省电”屏幕与无线电设置：
#   亮度 10/255、关闭动画、关 WiFi/蓝牙/NFC、关定位、息屏 30 分钟、
#   关抬腕亮屏/常亮显示、关触感与按键音。
# 需要 USB 连接且 adb 有 root（本机 adb shell 已是 uid=0）。
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
BRIGHTNESS="${BRIGHTNESS:-10}"

if ! command -v "$ADB" >/dev/null 2>&1; then
  for candidate in \
    "$HOME/Android/Sdk/platform-tools/adb" \
    "/usr/lib/android-sdk/platform-tools/adb" \
    "/opt/android-sdk/platform-tools/adb"; do
    if [ -x "$candidate" ]; then ADB="$candidate"; break; fi
  done
fi

if ! command -v "$ADB" >/dev/null 2>&1; then
  echo "未找到 adb。请安装 Android platform-tools，或用 ADB=/path/to/adb $0" >&2
  exit 1
fi

if ! "$ADB" get-state >/dev/null 2>&1; then
  echo "没有检测到已连接的手表，请确认 USB 调试已打开。" >&2
  exit 1
fi

sh_() { "$ADB" shell "$@"; }

cpu_all() { # $1=governor $2=min $3=max
  sh_ "for c in 0 1 2 3; do
        echo 1 > /sys/devices/system/cpu/cpu\$c/online 2>/dev/null || true
        echo $3 > /sys/devices/system/cpu/cpu\$c/cpufreq/scaling_max_freq
        echo $2 > /sys/devices/system/cpu/cpu\$c/cpufreq/scaling_min_freq
        echo $1 > /sys/devices/system/cpu/cpu\$c/cpufreq/scaling_governor
      done"
}

cpu_single() { # 只留 cpu0，锁 960MHz powersave
  sh_ '
    echo powersave > /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor
    echo 960000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq
    echo 960000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq
    for c in 1 2 3; do echo 1 > /sys/devices/system/cpu/cpu$c/online 2>/dev/null || true; done
    for c in 3 2 1; do echo 0 > /sys/devices/system/cpu/cpu$c/online 2>/dev/null || true; done'
}

screen_saving() {
  sh_ "
    settings put system screen_brightness_mode 0
    settings put system screen_brightness $BRIGHTNESS
    echo $BRIGHTNESS > /sys/class/leds/lcd-backlight/brightness 2>/dev/null || true
    settings put global window_animation_scale 0
    settings put global transition_animation_scale 0
    settings put global animator_duration_scale 0
    settings put system screen_off_timeout 1800000
    settings put secure location_mode 0
    svc wifi disable 2>/dev/null || true
    svc bluetooth disable 2>/dev/null || true
    svc nfc disable 2>/dev/null || true
    settings put secure wake_gesture_enabled 0
    settings put secure doze_always_on 0
    settings put system sound_effects_enabled 0
    settings put system haptic_feedback_enabled 0 2>/dev/null || true
  "
}

screen_normal() {
  sh_ "
    settings put system screen_brightness_mode 0
    settings put system screen_brightness 43
    echo 43 > /sys/class/leds/lcd-backlight/brightness 2>/dev/null || true
    settings put global window_animation_scale 1
    settings put global transition_animation_scale 1
    settings put global animator_duration_scale 1
    settings put system screen_off_timeout 60000
    settings put secure wake_gesture_enabled 1
    settings put secure doze_always_on 0
    settings put system sound_effects_enabled 1
    settings put system haptic_feedback_enabled 1 2>/dev/null || true
  "
}

status() {
  echo "== CPU =="
  sh_ 'cat /sys/devices/system/cpu/online
       for c in 0 1 2 3; do
         echo "cpu$c: $(cat /sys/devices/system/cpu/cpu$c/cpufreq/scaling_governor) \
$(cat /sys/devices/system/cpu/cpu$c/cpufreq/scaling_min_freq)-$(cat /sys/devices/system/cpu/cpu$c/cpufreq/scaling_max_freq)"
       done'
  echo "== 显示 =="
  sh_ 'echo "brightness=$(settings get system screen_brightness) mode=$(settings get system screen_brightness_mode) timeout=$(settings get system screen_off_timeout)"
       echo "anim=$(settings get global window_animation_scale)/$(settings get global transition_animation_scale)/$(settings get global animator_duration_scale) wake_gesture=$(settings get secure wake_gesture_enabled)"'
  echo "== 无线电 =="
  sh_ 'echo "airplane=$(settings get global airplane_mode_on) wifi=$(settings get global wifi_on) bt=$(settings get global bluetooth_on)"'
}

case "${1:-status}" in
  smooth)
    cpu_all schedutil 960000 1497600
    screen_saving
    echo "已切换：流畅优先（4 核 / schedutil / 960-1497MHz）+ 阅读省电屏幕设置"
    ;;
  balanced)
    cpu_all schedutil 960000 1305600
    screen_saving
    echo "已切换：折中（4 核 / schedutil / 960-1305MHz）+ 阅读省电屏幕设置"
    ;;
  extreme)
    cpu_single
    screen_saving
    echo "已切换：极致（1 核 / 锁 960MHz）+ 阅读省电屏幕设置（会明显卡顿）"
    ;;
  turbo)
    cpu_all schedutil 960000 2016000
    echo "已解锁：4 核 / schedutil / 960-2016MHz（只改 CPU，屏幕和无线电保持当前状态）"
    ;;
  normal)
    cpu_all schedutil 960000 1497600
    screen_normal
    echo "已恢复：CPU 四核 schedutil / 亮度 43 / 动画开 / 息屏 60s"
    echo "注意：WiFi/蓝牙/NFC 不会自动打开；需要时在设置里或 svc wifi enable 打开。"
    ;;
  status)
    status
    ;;
  *)
    echo "用法: $0 {smooth|balanced|extreme|normal|status}" >&2
    exit 1
    ;;
esac
