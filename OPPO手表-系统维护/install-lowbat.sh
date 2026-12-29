#!/usr/bin/env bash
# Install the low-battery guard into /system (needs adb root).
#   ./install-lowbat.sh          install
#   ./install-lowbat.sh --force  skip the interactive check
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u)" = "0" ] || { echo "adb 不是 root，先 adb root" >&2; exit 1; }

echo "== 挂载 /system 读写"
"$ADB" shell 'mount -o remount,rw /system'

echo "== 推送文件"
"$ADB" push "$HERE/lowbat.sh" /system/bin/lowbat.sh
"$ADB" push "$HERE/lowbat.rc" /system/etc/init/lowbat.rc

echo "== 权限 / SELinux 上下文"
"$ADB" shell 'chown root:root /system/bin/lowbat.sh /system/etc/init/lowbat.rc
              chmod 755 /system/bin/lowbat.sh
              chmod 644 /system/etc/init/lowbat.rc
              chcon u:object_r:system_file:s0 /system/bin/lowbat.sh /system/etc/init/lowbat.rc
              ls -lZ /system/bin/lowbat.sh /system/etc/init/lowbat.rc'

"$ADB" shell 'mount -o remount,ro /system' 2>/dev/null || true

echo "== 已安装。重启后生效："
echo "   $ADB reboot"
echo "   验证：$ADB shell getprop init.svc.lowbat"
echo "         $ADB shell cat /data/local/tmp/lowbat.log"
