#!/usr/bin/env bash
# 把自写模块链路（zmod 引擎 + init rc + 安装器 helper）安装到手表 /system。
# 需要 adb root。
#   ./install-zmod.sh          安装到 /system（重启后 init 才会调用）
#   ./install-zmod.sh --reboot 安装后立即重启（确认电量 >= 15%）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi

REBOOT=0
[ "${1:-}" = "--reboot" ] && REBOOT=1

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u | tr -d '\r')" = "0" ] || { echo "adb 不是 root，先 adb root" >&2; exit 1; }

echo "== 挂载 /system 读写"
"$ADB" shell 'mount -o remount,rw /system'

echo "== 推送文件"
"$ADB" shell 'mkdir -p /system/etc/zmod /data/adb/modules /data/adb/zmod/log'
"$ADB" push "$HERE/zmod/zmod" /system/bin/zmod
"$ADB" push "$HERE/zmod/installer.sh" /system/etc/zmod/installer.sh
"$ADB" push "$HERE/zmod/zmod.rc" /system/etc/init/zmod.rc

echo "== 权限 / SELinux 上下文"
"$ADB" shell 'chown root:root /system/bin/zmod /system/etc/zmod /system/etc/zmod/installer.sh /system/etc/init/zmod.rc
              chmod 755 /system/bin/zmod
              chmod 644 /system/etc/zmod/installer.sh /system/etc/init/zmod.rc
              chmod 755 /system/etc/zmod
              chcon u:object_r:system_file:s0 /system/bin/zmod /system/etc/zmod /system/etc/zmod/installer.sh /system/etc/init/zmod.rc
              ls -lZ /system/bin/zmod /system/etc/init/zmod.rc /system/etc/zmod/installer.sh'

"$ADB" shell 'mount -o remount,ro /system; sync' 2>/dev/null || true

echo "== 已安装到 /system；init rc 需重启后生效"
"$ADB" shell '/system/bin/zmod status'

if [ "$REBOOT" -eq 1 ]; then
  LEVEL="$("$ADB" shell dumpsys battery | tr -d '\r' | sed -n 's/.*level: //p' | head -1)"
  if [ -n "$LEVEL" ] && [ "$LEVEL" -lt 15 ] 2>/dev/null; then
    echo "电量 ${LEVEL}% < 15%，按约束不重启" >&2
    exit 1
  fi
  "$ADB" reboot
fi
