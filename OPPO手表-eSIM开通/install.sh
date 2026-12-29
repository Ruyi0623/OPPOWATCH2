#!/usr/bin/env bash
# 安装 com.zcode.esimctl 到 /system/priv-app（需 root），装完自动重启
set -euo pipefail
ADB="${ADB:-$HOME/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/esim-ctl.apk"
[ -f "$APK" ] || { echo "缺少 $APK，先跑 app/build.sh"; exit 1; }

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
"$ADB" shell mount -o remount,rw /system
"$ADB" shell mkdir -p /system/priv-app/EsimCtl
"$ADB" push "$APK" /system/priv-app/EsimCtl/esim-ctl.apk
"$ADB" shell 'chown root:root /system/priv-app/EsimCtl /system/priv-app/EsimCtl/esim-ctl.apk
chmod 755 /system/priv-app/EsimCtl
chmod 644 /system/priv-app/EsimCtl/esim-ctl.apk
chcon u:object_r:system_file:s0 /system/priv-app/EsimCtl /system/priv-app/EsimCtl/esim-ctl.apk
sync'
echo "已写入 /system/priv-app/EsimCtl/，重启生效…"
"$ADB" reboot
