#!/usr/bin/env bash
# 构建 com.zcode.esimctl（priv-app），产物 esim-ctl.apk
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

echo "== javac =="
find "${HERE}/src" -name '*.java' > "${BUILD}/sources.txt"
javac -source 8 -target 8 -bootclasspath "${PLATFORM}" \
      -d "${BUILD}/classes" @"${BUILD}/sources.txt"

echo "== d8 =="
find "${BUILD}/classes" -name '*.class' > "${BUILD}/classes.txt"
d8 --min-api 27 --lib "${PLATFORM}" --output "${BUILD}/dex" @"${BUILD}/classes.txt"

echo "== aapt2 link =="
aapt2 link -o "${BUILD}/base.apk" -I "${PLATFORM}" \
      --manifest "${HERE}/AndroidManifest.xml" \
      --min-sdk-version 27 --target-sdk-version 27

echo "== package =="
cp "${BUILD}/base.apk" "${BUILD}/unsigned.apk"
( cd "${BUILD}/dex" && zip -q "${BUILD}/unsigned.apk" classes.dex )

zipalign -f 4 "${BUILD}/unsigned.apk" "${BUILD}/aligned.apk"

echo "== sign =="
apksigner sign --ks "${HERE}/debug.keystore" \
          --ks-pass pass:android --key-pass pass:android \
          --ks-key-alias androiddebugkey \
          --min-sdk-version 27 \
          --out "${HERE}/esim-ctl.apk" "${BUILD}/aligned.apk"

apksigner verify "${HERE}/esim-ctl.apk" && echo "OK: ${HERE}/esim-ctl.apk"
