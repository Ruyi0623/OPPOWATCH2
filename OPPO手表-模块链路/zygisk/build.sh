#!/usr/bin/env bash
# 构建 Zygisk 兼容加载器 libzygisk.so 与测试模块（ARM32 / Android 8.1 API 27）
# 需要 Android NDK（默认查找 ~/Android/Sdk/ndk 下最新版本，可用 ANDROID_NDK_HOME 覆盖）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"

NDK="${ANDROID_NDK_HOME:-${NDK_HOME:-}}"
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  NDK=""
  for d in "$HOME/Android/Sdk/ndk"/*; do
    if [ -d "$d/toolchains/llvm/prebuilt" ]; then
      NDK="$d"
    fi
  done
fi
[ -n "$NDK" ] || { echo "未找到 Android NDK，请设置 ANDROID_NDK_HOME" >&2; exit 1; }

CXX="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/armv7a-linux-androideabi27-clang++"
[ -x "$CXX" ] || { echo "未找到 $CXX" >&2; exit 1; }

CXXFLAGS=(
  -shared -fPIC -O2
  -funwind-tables -fno-omit-frame-pointer
  -fno-exceptions -fno-rtti -nostdlib++
  -Wall -Wextra
)

OUT="$HERE/build"
mkdir -p "$OUT/zygisk-test/zygisk"

echo "== 编译 libzygisk.so"
"$CXX" "${CXXFLAGS[@]}" -Wl,-soname,libzygisk.so \
  -o "$OUT/libzygisk.so" "$HERE/src/zygisk.cpp" -llog -ldl

echo "== 编译测试模块 zygisk-test"
"$CXX" "${CXXFLAGS[@]}" -std=c++17 -I"$HERE/include" \
  -o "$OUT/zygisk-test/zygisk/armeabi-v7a.so" "$HERE/test/test_module.cpp" -llog
cp "$HERE/test/module.prop" "$OUT/zygisk-test/module.prop"

echo "== 产物"
ls -l "$OUT/libzygisk.so" "$OUT/zygisk-test/zygisk/armeabi-v7a.so"
readelf -d "$OUT/libzygisk.so" | grep NEEDED || true
