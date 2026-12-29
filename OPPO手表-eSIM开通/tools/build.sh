#!/usr/bin/env bash
# 构建 heyagent.dex——以 root 身份把带枚举的 Intent 投递给 HeyLPA 的 AgentService
set -euo pipefail
SDK="${HOME}/Android/Sdk"
BT="${SDK}/build-tools/36.0.0"
PLATFORM="${SDK}/platforms/android-36/android.jar"
JAVA_HOME="${HOME}/opt/jdk-17.0.21+9"
export JAVA_HOME
PATH="${JAVA_HOME}/bin:${BT}:${PATH}"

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
