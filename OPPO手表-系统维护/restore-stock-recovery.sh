#!/usr/bin/env bash
# Flash the stock OPPO recovery (A92) back over TWRP.
#   ./restore-stock-recovery.sh /path/to/recovery_原厂_A92.img
#
# The A92 image is the exact one this firmware expects: its SHA1
# 461098e5b37a03054a57cfb779591cbcbbfd7ec2 is what /system/bin/install-recovery.sh
# checks, and its AVB recovery_id matches ro.expect.recovery_id.
#
# The TWRP image that was on the watch (twrp-recovery-backup-20261209.img,
# sha256 f45fe4b1225b1f2d0f62cae6fe44d66d84db746b2696dd00625ddd74a52104b4)
# is no longer kept in this repository; take it from the private backup,
# verify the hash, and flash it back the same way if you need TWRP again.
set -euo pipefail

IMG="${1:?用法: $0 /path/to/recovery_原厂_A92.img}"
HERE="$(cd "$(dirname "$0")" && pwd)"
ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u)" = "0" ] || { echo "adb 不是 root" >&2; exit 1; }

want=$(sha256sum "$IMG" | cut -d' ' -f1)
echo "== 本地镜像 sha256: $want"

"$ADB" push "$IMG" /data/local/tmp/stock-recovery.img
echo "== 写入 recovery 分区"
"$ADB" shell 'dd if=/data/local/tmp/stock-recovery.img of=/dev/block/bootdevice/by-name/recovery bs=4096 && sync && rm -f /data/local/tmp/stock-recovery.img'

echo "== 回读校验"
got=$("$ADB" exec-out 'dd if=/dev/block/bootdevice/by-name/recovery bs=4096 2>/dev/null' | sha256sum | cut -d' ' -f1)
echo "   分区 sha256: $got"
[ "$want" = "$got" ] && echo "== OK: recovery 已是官方镜像" || { echo "!! 校验不一致" >&2; exit 1; }
