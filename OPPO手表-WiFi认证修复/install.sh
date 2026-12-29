#!/usr/bin/env bash
# 一键安装 / 更新手表端应用（安装为 persistent 系统应用）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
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

if ! "$ADB" get-state >/dev/null 2>&1; then
  echo "没有检测到已连接的手表，请确认 USB 调试已打开。" >&2
  exit 1
fi

# 需要 root 才能写 /system
if [ "$("$ADB" shell id -u | tr -d '[:space:]')" != "0" ]; then
  echo "== 0/4 adb root =="
  "$ADB" root >/dev/null 2>&1 || true
  "$ADB" wait-for-device
  sleep 2
  if [ "$("$ADB" shell id -u | tr -d '[:space:]')" != "0" ]; then
    echo "无法获得 root（shell uid 不是 0），无法安装到 /system。" >&2
    exit 1
  fi
fi

echo "== 1/4 关闭系统 captive portal 检查 =="
"$ADB" shell settings put global captive_portal_mode 0

echo "== 2/4 移除旧的 /data 安装（如有） =="
"$ADB" uninstall "$PKG" >/dev/null 2>&1 || true

echo "== 3/4 安装到 $DEST =="
"$ADB" shell "mount -o remount,rw /system && mkdir -p '$DEST'"
"$ADB" push "$HERE/app/captive-bridge.apk" "$DEST/CaptiveBridge.apk" >/dev/null
"$ADB" shell "chmod 644 '$DEST/CaptiveBridge.apk' && \
              chown root:root '$DEST' '$DEST/CaptiveBridge.apk' && \
              chcon u:object_r:system_file:s0 '$DEST/CaptiveBridge.apk'"
"$ADB" shell "mount -o remount,ro /system 2>/dev/null || true"

echo "== 4/4 重启手表 =="
echo "系统应用需要重启后才会被识别；应用会随开机自动启动，无需手动拉起。"
sleep 2
"$ADB" reboot

echo
echo "重启完成后，连接需要网页认证的 WiFi，手表会自动弹出登录页。"
