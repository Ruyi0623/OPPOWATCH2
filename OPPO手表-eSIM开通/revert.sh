#!/usr/bin/env bash
# 从 /system 删除 com.zcode.esimctl（不动 eUICC 里的任何东西）
set -euo pipefail
ADB="${ADB:-$HOME/Android/Sdk/platform-tools/adb}"
"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
"$ADB" shell mount -o remount,rw /system
"$ADB" shell rm -rf /system/priv-app/EsimCtl
"$ADB" shell sync
echo "已删除，重启后生效…"
"$ADB" reboot
