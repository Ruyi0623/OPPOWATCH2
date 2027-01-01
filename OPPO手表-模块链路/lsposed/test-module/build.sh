#!/usr/bin/env bash
# 构建最小 legacy Xposed 测试模块（API 82，无 AndroidX/Gradle）。
# 输出 build/vectortest.apk；安装：adb install -r build/vectortest.apk
# 环境变量（可选）：
#   ANDROID_SDK_ROOT / ANDROID_HOME      SDK 根目录（默认 ~/Android/Sdk）
#   ANDROID_BUILD_TOOLS                 build-tools 目录（默认 <SDK>/build-tools/36.0.0）
#   ANDROID_PLATFORM_JAR                android.jar（默认 <SDK>/platforms/android-36/android.jar）
#   JAVA_HOME                           JDK（默认 ~/opt/jdk-17.0.21+9，存在才用）
#   KEYSTORE / KEYSTORE_PASS / KEY_PASS / KEY_ALIAS  签名配置（默认本地 debug.keystore）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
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
[ -f "${PLATFORM}" ] || { echo "android.jar not found: ${PLATFORM}" >&2; exit 1; }
command -v javac >/dev/null 2>&1 || { echo "javac not found; set JAVA_HOME" >&2; exit 1; }

BUILD="${HERE}/build"
rm -rf "${BUILD}"
mkdir -p "${BUILD}/classes-stubs" "${BUILD}/classes-mod" "${BUILD}/dex" "${BUILD}/pkg"

echo "== javac stubs / module"
find "${HERE}/stubs" -name '*.java' > "${BUILD}/stubs.txt"
javac --release 8 -d "${BUILD}/classes-stubs" @"${BUILD}/stubs.txt"
find "${HERE}/src" -name '*.java' > "${BUILD}/src.txt"
javac --release 8 -cp "${PLATFORM}:${BUILD}/classes-stubs" -d "${BUILD}/classes-mod" @"${BUILD}/src.txt"

echo "== d8"
find "${BUILD}/classes-mod" -name '*.class' > "${BUILD}/classes.txt"
d8 --min-api 27 --lib "${PLATFORM}" --output "${BUILD}/dex" @"${BUILD}/classes.txt"

echo "== aapt package"
aapt package -f -M "${HERE}/AndroidManifest.xml" -I "${PLATFORM}" \
  -A "${HERE}/assets" -F "${BUILD}/unsigned.apk"
cp "${BUILD}/dex/classes.dex" "${BUILD}/pkg/classes.dex"
( cd "${BUILD}/pkg" && zip -q "${BUILD}/unsigned.apk" classes.dex )

zipalign -f 4 "${BUILD}/unsigned.apk" "${BUILD}/aligned.apk"

KEYSTORE="${KEYSTORE:-${HERE}/debug.keystore}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-${KEYSTORE_PASS}}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
if [ ! -f "${KEYSTORE}" ]; then
  keytool -genkeypair -keystore "${KEYSTORE}" -storepass "${KEYSTORE_PASS}" \
    -alias "${KEY_ALIAS}" -keypass "${KEY_PASS}" -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
apksigner sign --ks "${KEYSTORE}" --ks-pass "pass:${KEYSTORE_PASS}" \
  --key-pass "pass:${KEY_PASS}" --ks-key-alias "${KEY_ALIAS}" \
  --out "${BUILD}/vectortest.apk" "${BUILD}/aligned.apk"
apksigner verify --verbose "${BUILD}/vectortest.apk" | head -3

echo "== 产物"
ls -l "${BUILD}/vectortest.apk"
