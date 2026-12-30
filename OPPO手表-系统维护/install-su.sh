#!/usr/bin/env bash
# 安装自建 su 守护进程到 /system（需要 adb root）。
#   ./install-su.sh          构建、安装并热重启守护进程（校验 su 可用）
#   ./install-su.sh --reboot 安装后重启手表（init rc 变更时建议）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SUDIR="${HERE}/su-daemon"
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

echo "== 构建 su.dex"
( cd "$SUDIR" && ./build.sh )

echo "== 挂载 /system 读写"
"$ADB" shell 'mount -o remount,rw /system'
"$ADB" shell 'mkdir -p /system/etc/zcode-su'

OLD_RC="$(mktemp)"
"$ADB" shell 'cat /system/etc/init/zcodesu.rc' > "$OLD_RC" 2>/dev/null || true
RC_CHANGED=0
if ! cmp -s "$OLD_RC" "$SUDIR/zcodesu.rc"; then
  RC_CHANGED=1
fi
rm -f "$OLD_RC"

echo "== 推送文件"
"$ADB" push "$SUDIR/su.dex" /system/etc/zcode-su/su.dex
"$ADB" push "$SUDIR/su.sh" /system/bin/su
"$ADB" push "$SUDIR/zcodesu.sh" /system/bin/zcodesu.sh
"$ADB" push "$SUDIR/zcodesu.rc" /system/etc/init/zcodesu.rc

echo "== 权限 / SELinux 上下文"
"$ADB" shell 'chown root:root /system/etc/zcode-su /system/etc/zcode-su/su.dex \
                     /system/bin/su /system/bin/zcodesu.sh /system/etc/init/zcodesu.rc
              chmod 755 /system/etc/zcode-su /system/bin/su /system/bin/zcodesu.sh
              chmod 644 /system/etc/zcode-su/su.dex /system/etc/init/zcodesu.rc
              chcon u:object_r:system_file:s0 /system/etc/zcode-su /system/etc/zcode-su/su.dex \
                    /system/bin/su /system/bin/zcodesu.sh /system/etc/init/zcodesu.rc
              ls -lZ /system/bin/su /system/bin/zcodesu.sh /system/etc/init/zcodesu.rc'

"$ADB" shell 'mount -o remount,ro /system; sync' 2>/dev/null || true

echo "== 清理旧 dex 缓存"
"$ADB" shell 'rm -f /data/dalvik-cache/*/system@etc@zcode-su@su.dex \
                    /data/dalvik-cache/*/system@etc@zcode-su@su.vdex'

echo "== 热重启守护进程"
"$ADB" shell 'setprop ctl.restart zcodesu' || true
OK=0
for _ in 1 2 3 4 5 6 7 8; do
  if "$ADB" shell 'su -c id' 2>/dev/null | tr -d '\r' | grep -q 'uid=0'; then
    OK=1
    break
  fi
  sleep 1
done

if [ "$OK" -eq 1 ]; then
  echo "== 已生效：init.svc.zcodesu=$("$ADB" shell getprop init.svc.zcodesu | tr -d '\r')"
  echo "   $("$ADB" shell 'su -c id' | tr -d '\r')"
  # 退出码回传校验（CMD2 协议）：su -c 'exit 3' 应以 3 退出
  "$ADB" shell "su -c 'exit 3'" >/dev/null 2>&1 && SU_RC=0 || SU_RC=$?
  if [ "$SU_RC" -eq 3 ]; then
    echo "   退出码回传 OK（su -c 'exit 3' -> 3）"
  else
    echo "   !! 退出码回传异常：su -c 'exit 3' -> $SU_RC（期望 3；adb shell 本身也可能不透传退出码）" >&2
  fi
else
  echo "== 热重启后 su 校验失败，需要重启手表" >&2
fi

if [ "$REBOOT" -eq 1 ] || [ "$OK" -ne 1 ]; then
  echo "== 重启生效"
  "$ADB" reboot
elif [ "$RC_CHANGED" -eq 1 ]; then
  echo "提示：init rc 已更新（如 group 等），重启手表后完整生效；当前 su 已可用。"
fi
