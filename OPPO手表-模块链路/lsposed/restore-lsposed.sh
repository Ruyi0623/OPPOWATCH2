#!/usr/bin/env bash
# 卸载 LSPosed v1.9.2 模块：删除 /data/adb/modules/zygisk_lsposed 与 /data/adb/lspd。
# 不会移除 Zygisk 兼容加载器（/system/lib/libzygisk.so 与 /vendor/default.prop）或 zmod。
#   ./restore-lsposed.sh                     卸载模块与本项目数据
#   ./restore-lsposed.sh --uninstall-manager 同时卸载管理器 org.lsposed.manager
#   ./restore-lsposed.sh --reboot            卸载后立即重启（电量 < 15% 拒绝重启）
set -euo pipefail

ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi
[ -x "$(command -v "$ADB" 2>/dev/null || true)" ] || { echo "未找到 adb，请设置 ADB 环境变量" >&2; exit 1; }

REBOOT=0
UNINSTALL_MANAGER=0
for arg in "$@"; do
  case "$arg" in
    --reboot) REBOOT=1 ;;
    --uninstall-manager) UNINSTALL_MANAGER=1 ;;
    *) echo "usage: $0 [--uninstall-manager] [--reboot]" >&2; exit 1 ;;
  esac
done

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u 2>/dev/null | tr -d '\r')" = "0" ] || { echo "adb 不是 root，先 adb root" >&2; exit 1; }

SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
ABI="$("$ADB" shell getprop ro.product.cpu.abi | tr -d '\r')"
[ "$SDK" = "27" ] || { echo "本脚本面向 Android 8.1 (API 27)，当前 SDK=$SDK，拒绝执行以免误删其他设备" >&2; exit 1; }
[ "$ABI" = "armeabi-v7a" ] || { echo "本脚本面向 armeabi-v7a，当前 ABI=$ABI，拒绝执行以免误删其他设备" >&2; exit 1; }

echo "警告：将删除 /data/adb/lspd，LSPosed 的模块启用状态、作用域配置与日志会一并丢失（install 时的 lspd.bak-* 备份不受影响）。" >&2
echo "== 删除 LSPosed 模块与 /data/adb/lspd"
"$ADB" shell 'rm -rf /data/adb/modules/zygisk_lsposed /data/adb/lspd'
if [ "$UNINSTALL_MANAGER" -eq 1 ]; then
  echo "== 卸载 LSPosed 管理器"
  "$ADB" uninstall org.lsposed.manager >/dev/null 2>&1 || true
fi

echo "== 已卸载；重启后生效"

if [ "$REBOOT" -eq 1 ]; then
  LEVEL="$("$ADB" shell dumpsys battery | tr -d '\r' | sed -n 's/.*level: //p' | head -1)"
  if [ -z "$LEVEL" ]; then
    echo "读不到电量，拒绝自动重启，请确认电量充足后手动重启" >&2
    exit 1
  fi
  if [ "$LEVEL" -lt 15 ] 2>/dev/null; then
    echo "电量 ${LEVEL}% < 15%，按约束不重启" >&2
    exit 1
  fi
  "$ADB" reboot
fi
