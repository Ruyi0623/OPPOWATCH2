#!/usr/bin/env bash
# 构建 heyagent.dex——以 root 身份把带枚举的 Intent 投递给 HeyLPA 的 AgentService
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
mkdir -p "${BUILD}/classes" "${BUILD}/dex"

find "${HERE}/src" -name '*.java' > "${BUILD}/sources.txt"
javac -source 8 -target 8 -bootclasspath "${PLATFORM}" -d "${BUILD}/classes" @"${BUILD}/sources.txt"
find "${BUILD}/classes" -name '*.class' > "${BUILD}/classes.txt"
d8 --min-api 27 --lib "${PLATFORM}" --output "${BUILD}/dex" @"${BUILD}/classes.txt"
cp "${BUILD}/dex/classes.dex" "${HERE}/heyagent.dex"
echo "OK: ${HERE}/heyagent.dex"
