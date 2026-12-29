#!/usr/bin/env bash
# 安装 Root 管理器（普通 /data 应用，不需要 root）。
set -euo pipefail
ADB="${ADB:-${HOME}/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/root-manager.apk"

[[ -f "${APK}" ]] || { echo "APK not found: ${APK}"; echo "Run ./app/build.sh first."; exit 1; }

"${ADB}" wait-for-device
"${ADB}" install -r -d "${APK}"
"${ADB}" shell am start -n com.zcode.sumgr/.MainActivity
