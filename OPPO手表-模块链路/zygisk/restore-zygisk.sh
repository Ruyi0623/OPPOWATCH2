#!/usr/bin/env bash
# 恢复 Zygisk 安装：还原 /vendor/default.prop 的 native bridge 属性并移除 /system/lib/libzygisk.so。
# 模块目录 /data/adb/modules/ 下的模块数据不会被删除。
#   ./restore-zygisk.sh          立即恢复（重启后生效）
#   ./restore-zygisk.sh --reboot 恢复后立即重启（确认电量 >= 15%）
set -euo pipefail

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

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

echo "== 恢复 /vendor/default.prop"
"$ADB" shell cat /vendor/default.prop > "$TMPDIR/vendor_default.prop.cur"
tr -d '\r' < "$TMPDIR/vendor_default.prop.cur" > "$TMPDIR/vendor_default.prop.tmp" && mv "$TMPDIR/vendor_default.prop.tmp" "$TMPDIR/vendor_default.prop.cur"
if "$ADB" shell '[ -f /data/adb/zygisk/vendor_default.prop.orig ]'; then
  "$ADB" pull /data/adb/zygisk/vendor_default.prop.orig "$TMPDIR/vendor_default.prop.orig" >/dev/null
else
  sed 's/^ro\.dalvik\.vm\.native\.bridge=.*/ro.dalvik.vm.native.bridge=0/' \
    "$TMPDIR/vendor_default.prop.cur" > "$TMPDIR/vendor_default.prop.orig"
  grep -q '^ro\.dalvik\.vm\.native\.bridge=' "$TMPDIR/vendor_default.prop.orig" || \
    printf '\nro.dalvik.vm.native.bridge=0\n' >> "$TMPDIR/vendor_default.prop.orig"
fi
if [ ! -s "$TMPDIR/vendor_default.prop.orig" ] || ! grep -q '^ro\.dalvik\.vm\.native\.bridge=' "$TMPDIR/vendor_default.prop.orig"; then
  echo "备份 default.prop 为空或缺少 native bridge 行，拒绝还原以免写坏 /vendor/default.prop" >&2
  exit 1
fi
"$ADB" push "$TMPDIR/vendor_default.prop.orig" /data/local/tmp/zygisk_vendor_default.prop.orig >/dev/null

"$ADB" shell 'set -e
  trap "mount -o remount,ro /system 2>/dev/null; mount -o remount,ro /vendor 2>/dev/null; true" EXIT
  mount -o remount,rw /vendor
  cat /data/local/tmp/zygisk_vendor_default.prop.orig > /vendor/default.prop
  sync
  mount -o remount,rw /system
  rm -f /system/lib/libzygisk.so
  sync
  rm -f /data/local/tmp/zygisk_vendor_default.prop.orig
  grep -n "ro.dalvik.vm.native.bridge" /vendor/default.prop
  ls -l /system/lib/libzygisk.so 2>&1 || true'

echo "== 已恢复；重启后生效"

if [ "$REBOOT" -eq 1 ]; then
  LEVEL="$("$ADB" shell dumpsys battery | tr -d '\r' | sed -n 's/.*level: //p' | head -1)"
  if [ -n "$LEVEL" ] && [ "$LEVEL" -lt 15 ] 2>/dev/null; then
    echo "电量 ${LEVEL}% < 15%，按约束不重启" >&2
    exit 1
  fi
  "$ADB" reboot
fi
