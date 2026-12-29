#!/usr/bin/env bash
# 安装调度面板，并把它的 uid 加进 zcodesu 白名单（需要 adb root）。
set -euo pipefail
ADB="${ADB:-${HOME}/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/powerctl.apk"

[[ -f "${APK}" ]] || { echo "APK not found: ${APK}"; echo "Run ./app/build.sh first."; exit 1; }

"${ADB}" wait-for-device
"${ADB}" install -r -d "${APK}"

"${ADB}" root >/dev/null 2>&1 || true
"${ADB}" wait-for-device
UID_APP="$("${ADB}" shell "grep '^com.zcode.powerctl ' /data/system/packages.list | cut -d' ' -f2" | tr -d '\r')"
if [[ -n "${UID_APP}" ]]; then
  "${ADB}" shell "mkdir -p /data/adb/zcodesu
                  if ! grep -qx '${UID_APP}' /data/adb/zcodesu/policy 2>/dev/null; then
                    echo '${UID_APP}' >> /data/adb/zcodesu/policy
                  fi
                  chmod 644 /data/adb/zcodesu/policy"
  echo "已允许 uid ${UID_APP} 使用 su"
fi

"${ADB}" shell am start -n com.zcode.powerctl/.MainActivity
