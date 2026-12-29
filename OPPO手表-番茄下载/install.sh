#!/usr/bin/env bash
# Installs the Fanqie novel downloader on the watch.
set -euo pipefail

ADB="${ADB:-${HOME}/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/fanqie-watch.apk"

if [[ ! -f "${APK}" ]]; then
  echo "APK not found: ${APK}"
  echo "Run ./app/build.sh first."
  exit 1
fi

"${ADB}" wait-for-device
"${ADB}" install -r -d "${APK}"
"${ADB}" shell am force-stop com.zcode.fanqie || true
"${ADB}" shell am start -n com.zcode.fanqie/.MainActivity
