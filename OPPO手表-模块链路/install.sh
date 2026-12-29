#!/usr/bin/env bash
# 安装「模块链路」管理器（普通 /data 应用），并把 uid 加进 zcodesu 白名单。
# 依赖：zmod 已安装到 /system（./install-zmod.sh）。
set -euo pipefail

ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${HERE}/app/zmod-manager.apk"

[[ -f "${APK}" ]] || { echo "APK not found: ${APK}"; echo "Run ./app/build.sh first."; exit 1; }

"${ADB}" wait-for-device
"${ADB}" install -r -d "${APK}"

"${ADB}" root >/dev/null 2>&1 || true
"${ADB}" wait-for-device
UID_APP="$("${ADB}" shell "grep '^com.zcode.zmod ' /data/system/packages.list | cut -d' ' -f2" | tr -d '\r')"
if [[ -n "${UID_APP}" ]]; then
  "${ADB}" shell "mkdir -p /data/adb/zcodesu
                  if ! grep -qx '${UID_APP}' /data/adb/zcodesu/policy 2>/dev/null; then
                    echo '${UID_APP}' >> /data/adb/zcodesu/policy
                  fi
                  chmod 644 /data/adb/zcodesu/policy"
  echo "已允许 uid ${UID_APP} 使用 su"
fi

if [[ -z "$("${ADB}" shell 'test -x /system/bin/zmod && echo yes' | tr -d '\r')" ]]; then
  echo "警告：/system/bin/zmod 不存在，先运行 ./install-zmod.sh" >&2
fi

"${ADB}" shell am start -n com.zcode.zmod/.MainActivity
