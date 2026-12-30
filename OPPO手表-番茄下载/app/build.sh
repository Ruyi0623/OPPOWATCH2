#!/usr/bin/env bash
# Builds the Fanqie novel downloader APK for the OPPO Watch (API 27).
set -euo pipefail

# 构建环境可用环境变量覆盖（CI / 换机器时不用改脚本）：
#   ANDROID_SDK_ROOT / ANDROID_HOME  SDK 根目录（默认 ~/Android/Sdk）
#   ANDROID_BUILD_TOOLS              build-tools 目录（默认 <SDK>/build-tools/36.0.0）
#   ANDROID_PLATFORM_JAR             android.jar（默认 <SDK>/platforms/android-36/android.jar）
#   JAVA_HOME                        JDK 17（默认 ~/opt/jdk-17.0.21+9，存在才用；
#                                    否则用 PATH 里的 javac）
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-${HOME}/Android/Sdk}}"
BT="${ANDROID_BUILD_TOOLS:-${SDK}/build-tools/36.0.0}"
PLATFORM="${ANDROID_PLATFORM_JAR:-${SDK}/platforms/android-36/android.jar}"
if [[ -z "${JAVA_HOME:-}" && -x "${HOME}/opt/jdk-17.0.21+9/bin/javac" ]]; then
  JAVA_HOME="${HOME}/opt/jdk-17.0.21+9"
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
  export JAVA_HOME
  PATH="${JAVA_HOME}/bin:${BT}:${PATH}"
else
  PATH="${BT}:${PATH}"
fi
if [[ ! -f "${PLATFORM}" ]]; then
  echo "error: android.jar not found: ${PLATFORM}" >&2
  echo "       set ANDROID_SDK_ROOT / ANDROID_HOME / ANDROID_PLATFORM_JAR" >&2
  exit 1
fi
if ! command -v javac >/dev/null 2>&1; then
  echo "error: javac not found; install JDK 17 or set JAVA_HOME" >&2
  exit 1
fi

HERE="$(cd "$(dirname "$0")" && pwd)"
BUILD="${HERE}/build"
rm -rf "${BUILD}"
mkdir -p "${BUILD}/classes" "${BUILD}/dex" "${BUILD}/gen" "${BUILD}/res"

echo "== aapt2 compile =="
aapt2 compile --dir "${HERE}/res" -o "${BUILD}/res/res.zip"

echo "== aapt2 link =="
aapt2 link -o "${BUILD}/base.apk" -I "${PLATFORM}" \
      --manifest "${HERE}/AndroidManifest.xml" \
      -R "${BUILD}/res/res.zip" \
      --java "${BUILD}/gen" \
      --min-sdk-version 27 --target-sdk-version 27 \
      --auto-add-overlay

echo "== javac =="
find "${HERE}/src" "${BUILD}/gen" -name '*.java' > "${BUILD}/sources.txt"
javac -source 8 -target 8 -encoding UTF-8 -nowarn \
      -bootclasspath "${PLATFORM}" \
      -d "${BUILD}/classes" @"${BUILD}/sources.txt"

echo "== d8 =="
find "${BUILD}/classes" -name '*.class' > "${BUILD}/classes.txt"
d8 --min-api 27 --lib "${PLATFORM}" --output "${BUILD}/dex" @"${BUILD}/classes.txt"

echo "== package =="
cp "${BUILD}/base.apk" "${BUILD}/unsigned.apk"
( cd "${BUILD}/dex" && zip -q "${BUILD}/unsigned.apk" classes.dex )

zipalign -f 4 "${BUILD}/unsigned.apk" "${BUILD}/aligned.apk"

# 签名 keystore 不进仓库（.gitignore 已忽略 *.keystore）。
#   KEYSTORE       keystore 路径（默认本目录 debug.keystore，仅本地文件）
#   KEYSTORE_PASS  keystore 密码（默认 android，仅适用于本地生成的 debug keystore）
#   KEY_PASS       密钥密码（默认同 KEYSTORE_PASS）
#   KEY_ALIAS      密钥别名（默认 androiddebugkey）
# 显式设置了 KEYSTORE 但文件不存在时直接报错，避免悄悄换签名；
# 未设置且本地文件不存在时生成一份本地 debug keystore 并警告：
# 新签名与手表上已装版本不同，覆盖安装会被拒，需先卸载旧版，
# 或把原来的私有 keystore 放回本目录 / 用 KEYSTORE 指向它。
KEYSTORE_EXPLICIT="${KEYSTORE:-}"
KEYSTORE="${KEYSTORE:-${HERE}/debug.keystore}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-${KEYSTORE_PASS}}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
if [[ ! -f "${KEYSTORE}" ]]; then
  if [[ -n "${KEYSTORE_EXPLICIT}" ]]; then
    echo "error: KEYSTORE not found: ${KEYSTORE}" >&2
    exit 1
  fi
  echo "== keystore ==" >&2
  echo "warning: generating a NEW local debug keystore at ${KEYSTORE}" >&2
  echo "warning: its signature differs from previously installed builds;" >&2
  echo "warning: uninstall the old app first, or restore your private keystore." >&2
  echo "warning: never commit a keystore to the repository." >&2
  keytool -genkeypair -keystore "${KEYSTORE}" \
          -storepass "${KEYSTORE_PASS}" -keypass "${KEY_PASS}" -alias "${KEY_ALIAS}" \
          -dname "CN=Android Debug,O=Android,C=US" \
          -keyalg RSA -keysize 2048 -validity 10000 >/dev/null
  chmod 600 "${KEYSTORE}"
fi

echo "== sign =="
apksigner sign --ks "${KEYSTORE}" \
          --ks-pass "pass:${KEYSTORE_PASS}" --key-pass "pass:${KEY_PASS}" \
          --ks-key-alias "${KEY_ALIAS}" \
          --min-sdk-version 27 \
          --out "${HERE}/fanqie-watch.apk" "${BUILD}/aligned.apk"

apksigner verify --verbose "${HERE}/fanqie-watch.apk" | head -5
ls -l "${HERE}/fanqie-watch.apk"
