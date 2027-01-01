#!/usr/bin/env bash
# 安装 Zygisk 兼容加载器到手表 /system 并设置 native bridge 属性。
# 需要 adb root（本机 adbd 默认 root）。
#   ./install-zygisk.sh              安装加载器（重启后生效）
#   ./install-zygisk.sh --with-test  同时安装测试模块 /data/adb/modules/zygisk-test
#   ./install-zygisk.sh --reboot     安装后立即重启（确认电量 >= 15%）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi

REBOOT=0
WITH_TEST=0
for arg in "$@"; do
  case "$arg" in
    --reboot) REBOOT=1 ;;
    --with-test) WITH_TEST=1 ;;
    *) echo "usage: $0 [--with-test] [--reboot]" >&2; exit 1 ;;
  esac
done

[ -f "$HERE/build/libzygisk.so" ] || "$HERE/build.sh"

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u | tr -d '\r')" = "0" ] || { echo "adb 不是 root，先 adb root" >&2; exit 1; }

SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
ZYGOTE="$("$ADB" shell getprop ro.zygote | tr -d '\r')"
if [ "$SDK" != "27" ] || [ "$ZYGOTE" != "zygote32" ]; then
  echo "设备不匹配：sdk=$SDK ro.zygote=$ZYGOTE，需要 Android 8.1 (API 27) + zygote32，拒绝安装" >&2
  exit 1
fi

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

echo "== 读取当前 /vendor/default.prop"
"$ADB" shell cat /vendor/default.prop > "$TMPDIR/vendor_default.prop.cur"
tr -d '\r' < "$TMPDIR/vendor_default.prop.cur" > "$TMPDIR/vendor_default.prop.tmp" && mv "$TMPDIR/vendor_default.prop.tmp" "$TMPDIR/vendor_default.prop.cur"

echo "== 备份原始属性文件（仅首次）"
if ! "$ADB" shell '[ -f /data/adb/zygisk/vendor_default.prop.orig ]'; then
  if grep -q '^ro\.dalvik\.vm\.native\.bridge=libzygisk\.so$' "$TMPDIR/vendor_default.prop.cur"; then
    sed 's/^ro\.dalvik\.vm\.native\.bridge=.*/ro.dalvik.vm.native.bridge=0/' \
      "$TMPDIR/vendor_default.prop.cur" > "$TMPDIR/vendor_default.prop.orig"
  else
    cp "$TMPDIR/vendor_default.prop.cur" "$TMPDIR/vendor_default.prop.orig"
  fi
  "$ADB" shell 'mkdir -p /data/adb/zygisk'
  "$ADB" push "$TMPDIR/vendor_default.prop.orig" /data/adb/zygisk/vendor_default.prop.orig >/dev/null
  "$ADB" shell 'chmod 600 /data/adb/zygisk/vendor_default.prop.orig'
else
  "$ADB" pull /data/adb/zygisk/vendor_default.prop.orig "$TMPDIR/vendor_default.prop.orig" >/dev/null
fi

if grep -q '^ro\.dalvik\.vm\.native\.bridge=' "$TMPDIR/vendor_default.prop.cur"; then
  sed 's/^ro\.dalvik\.vm\.native\.bridge=.*/ro.dalvik.vm.native.bridge=libzygisk.so/' \
    "$TMPDIR/vendor_default.prop.cur" > "$TMPDIR/vendor_default.prop.new"
else
  cp "$TMPDIR/vendor_default.prop.cur" "$TMPDIR/vendor_default.prop.new"
  printf '\nro.dalvik.vm.native.bridge=libzygisk.so\n' >> "$TMPDIR/vendor_default.prop.new"
fi

echo "== 推送文件"
LIB_SIZE="$(wc -c < "$HERE/build/libzygisk.so" | tr -d ' ')"
"$ADB" push "$HERE/build/libzygisk.so" /data/local/tmp/zygisk_lib.so >/dev/null
REMOTE_SIZE="$("$ADB" shell 'wc -c < /data/local/tmp/zygisk_lib.so' | tr -d '\r ')"
[ "$REMOTE_SIZE" = "$LIB_SIZE" ] || { echo "libzygisk.so 推送不完整：本地 $LIB_SIZE 字节，设备 $REMOTE_SIZE 字节" >&2; exit 1; }
"$ADB" push "$TMPDIR/vendor_default.prop.new" /data/local/tmp/zygisk_vendor_default.prop >/dev/null

echo "== 安装 /system/lib/libzygisk.so 并设置 native bridge 属性"
"$ADB" shell 'set -e
  trap "mount -o remount,ro /system 2>/dev/null; mount -o remount,ro /vendor 2>/dev/null; true" EXIT
  mount -o remount,rw /system
  cp /data/local/tmp/zygisk_lib.so /system/lib/.libzygisk.so.tmp
  chown root:root /system/lib/.libzygisk.so.tmp
  chmod 644 /system/lib/.libzygisk.so.tmp
  chcon u:object_r:system_file:s0 /system/lib/.libzygisk.so.tmp 2>/dev/null || true
  sync
  mv /system/lib/.libzygisk.so.tmp /system/lib/libzygisk.so
  mount -o remount,rw /vendor
  cat /data/local/tmp/zygisk_vendor_default.prop > /vendor/default.prop
  sync
  grep -n "ro.dalvik.vm.native.bridge" /vendor/default.prop
  ls -lZ /system/lib/libzygisk.so
  rm -f /data/local/tmp/zygisk_lib.so /data/local/tmp/zygisk_vendor_default.prop'

if [ "$WITH_TEST" -eq 1 ]; then
  echo "== 安装测试模块 /data/adb/modules/zygisk-test"
  "$ADB" shell 'rm -rf /data/adb/modules/zygisk-test; mkdir -p /data/adb/modules/zygisk-test/zygisk'
  "$ADB" push "$HERE/build/zygisk-test/module.prop" /data/adb/modules/zygisk-test/module.prop >/dev/null
  "$ADB" push "$HERE/build/zygisk-test/zygisk/armeabi-v7a.so" \
    /data/adb/modules/zygisk-test/zygisk/armeabi-v7a.so >/dev/null
  "$ADB" shell 'chmod 755 /data/adb/modules/zygisk-test /data/adb/modules/zygisk-test/zygisk
                chmod 644 /data/adb/modules/zygisk-test/module.prop /data/adb/modules/zygisk-test/zygisk/armeabi-v7a.so'
fi

echo "== 已安装；重启后生效（恢复使用 ./restore-zygisk.sh）"

if [ "$REBOOT" -eq 1 ]; then
  LEVEL="$("$ADB" shell dumpsys battery | tr -d '\r' | sed -n 's/.*level: //p' | head -1)"
  if [ -n "$LEVEL" ] && [ "$LEVEL" -lt 15 ] 2>/dev/null; then
    echo "电量 ${LEVEL}% < 15%，按约束不重启" >&2
    exit 1
  fi
  "$ADB" reboot
fi
