#!/usr/bin/env bash
# 从电脑安装一个 Magisk 格式模块 zip 到手表（需要 adb root，且已安装 zmod）。
#   ./install-module.sh path/to/module.zip
# 安装完需重启手表才会挂载。
set -euo pipefail

ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi

SRC="${1:-}"
[ -n "$SRC" ] && [ -f "$SRC" ] || { echo "usage: $0 <module.zip>" >&2; exit 1; }

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u | tr -d '\r')" = "0" ] || { echo "adb 不是 root" >&2; exit 1; }

REMOTE="/data/local/tmp/zmod-install-$$.zip"
"$ADB" push "$SRC" "$REMOTE" >/dev/null
"$ADB" shell "/system/bin/zmod install '$REMOTE'; rc=\$?; rm -f '$REMOTE'; exit \$rc"
echo "提示：重启手表后模块生效。"
