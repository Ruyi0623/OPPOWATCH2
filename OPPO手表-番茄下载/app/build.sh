#!/usr/bin/env bash
# Builds the Fanqie novel downloader APK for the OPPO Watch (API 27).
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

if [[ ! -f "${HERE}/debug.keystore" ]]; then
  echo "== keystore =="
  keytool -genkeypair -keystore "${HERE}/debug.keystore" \
          -storepass android -keypass android -alias androiddebugkey \
          -dname "CN=Android Debug,O=Android,C=US" \
          -keyalg RSA -keysize 2048 -validity 10000 >/dev/null
fi

echo "== sign =="
apksigner sign --ks "${HERE}/debug.keystore" \
          --ks-pass pass:android --key-pass pass:android \
          --ks-key-alias androiddebugkey \
          --min-sdk-version 27 \
          --out "${HERE}/fanqie-watch.apk" "${BUILD}/aligned.apk"

apksigner verify --verbose "${HERE}/fanqie-watch.apk" | head -5
ls -l "${HERE}/fanqie-watch.apk"
