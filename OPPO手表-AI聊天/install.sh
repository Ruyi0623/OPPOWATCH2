#!/usr/bin/env bash
# Installs 深聊 (DeepChat) on the watch.
set -euo pipefail

ADB="${ADB:-${HOME}/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/deepchat-watch.apk"

if [[ ! -f "${APK}" ]]; then
  echo "APK not found: ${APK}"
  echo "Run ./app/build.sh first."
  exit 1
fi

"${ADB}" wait-for-device
"${ADB}" install -r -d "${APK}"
"${ADB}" shell pm grant com.zcode.deepchat android.permission.RECORD_AUDIO 2>/dev/null || true
"${ADB}" shell am force-stop com.zcode.deepchat || true
"${ADB}" shell am start -n com.zcode.deepchat/.SplashActivity
