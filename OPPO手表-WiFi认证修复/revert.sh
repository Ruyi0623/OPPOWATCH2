#!/usr/bin/env bash
# 卸载系统应用并恢复系统默认的门户检查
set -euo pipefail

ADB="${ADB:-adb}"
PKG="com.zcode.captivebridge"
DEST="/system/priv-app/CaptiveBridge"

if ! command -v "$ADB" >/dev/null 2>&1; then
  for candidate in \
    "$HOME/Android/Sdk/platform-tools/adb" \
    "/usr/lib/android-sdk/platform-tools/adb" \
    "/opt/android-sdk/platform-tools/adb"; do
    if [ -x "$candidate" ]; then
      ADB="$candidate"
      break
    fi
  done
fi

if ! command -v "$ADB" >/dev/null 2>&1; then
  echo "未找到 adb。请安装 Android platform-tools，或用 ADB=/path/to/adb $0" >&2
  exit 1
fi

if [ "$("$ADB" shell id -u | tr -d '[:space:]')" != "0" ]; then
  "$ADB" root >/dev/null 2>&1 || true
  "$ADB" wait-for-device
  sleep 2
fi

echo "== 删除 $DEST =="
"$ADB" shell "mount -o remount,rw /system && rm -rf '$DEST'"
"$ADB" shell "mount -o remount,ro /system 2>/dev/null || true"

echo "== 清理可能存在的 /data 安装 =="
"$ADB" uninstall "$PKG" >/dev/null 2>&1 || true
"$ADB" shell "pm uninstall --user 0 '$PKG'" >/dev/null 2>&1 || true

echo "== 恢复 captive_portal_mode = 1 =="
"$ADB" shell settings put global captive_portal_mode 1

echo "== 重启手表（从 /system 卸载的包需要重启才消失） =="
"$ADB" reboot

echo
echo "已恢复原状。"
