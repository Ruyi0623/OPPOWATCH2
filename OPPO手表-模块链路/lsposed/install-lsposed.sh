#!/usr/bin/env bash
# 在 OPPO Watch OW20W2 上安装 LSPosed v1.9.2（官方最后支持 Android 8.1 的版本）。
# 依赖：
#   - 已安装自写 Zygisk 兼容加载器（../zygisk/install-zygisk.sh，重启生效）
#   - 已安装 zmod（/system/bin/zmod 与 /data/adb/modules/，daemon 靠 zmod boot-early 启动）与 adb root
#   - 主机有 curl/wget、unzip、sha256sum
# 用法：
#   ./install-lsposed.sh              安装模块并推送（重启后生效）
#   ./install-lsposed.sh --reboot     安装后立即重启（电量 < 15% 拒绝重启）
#   ./install-lsposed.sh --no-manager 不安装 LSPosed 管理器 APK
# 可用 LSPOSED_ZIP=/path/to/LSPosed-v1.9.2-7024-zygisk-release.zip 指定本地安装包。
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"

LSPOSED_VERSION="v1.9.2 (7024)"
LSPOSED_ZIP_URL="https://github.com/LSPosed/LSPosed/releases/download/v1.9.2/LSPosed-v1.9.2-7024-zygisk-release.zip"
LSPOSED_ZIP_SHA256="0ebc6bcb465d1c4b44b7220ab5f0252e6b4eb7fe43da74650476d2798bb29622"

ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  for c in "$HOME/Android/Sdk/platform-tools/adb" /usr/lib/android-sdk/platform-tools/adb /opt/android-sdk/platform-tools/adb; do
    [ -x "$c" ] && ADB="$c" && break
  done
fi
[ -x "$(command -v "$ADB" 2>/dev/null || true)" ] || { echo "未找到 adb，请设置 ADB 环境变量" >&2; exit 1; }

for tool in sha256sum unzip; do
  command -v "$tool" >/dev/null 2>&1 || { echo "主机缺少 $tool，请先安装（macOS 可用 brew install coreutils unzip，或设置 LSPOSED_ZIP 仍需 sha256sum 校验）" >&2; exit 1; }
done

REBOOT=0
INSTALL_MANAGER=1
for arg in "$@"; do
  case "$arg" in
    --reboot) REBOOT=1 ;;
    --no-manager) INSTALL_MANAGER=0 ;;
    *) echo "usage: $0 [--reboot] [--no-manager]" >&2; exit 1 ;;
  esac
done

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

"$ADB" root >/dev/null 2>&1 || true
"$ADB" wait-for-device
[ "$("$ADB" shell id -u 2>/dev/null | tr -d '\r')" = "0" ] || { echo "adb 不是 root，先 adb root" >&2; exit 1; }

SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
ABI="$("$ADB" shell getprop ro.product.cpu.abi | tr -d '\r')"
[ "$SDK" = "27" ] || { echo "本脚本面向 Android 8.1 (API 27)，当前 SDK=$SDK" >&2; exit 1; }
[ "$ABI" = "armeabi-v7a" ] || { echo "本脚本面向 armeabi-v7a，当前 ABI=$ABI" >&2; exit 1; }

if ! "$ADB" shell '[ -f /system/lib/libzygisk.so ]' || \
   [ "$("$ADB" shell getprop ro.dalvik.vm.native.bridge | tr -d '\r')" != "libzygisk.so" ]; then
  echo "未检测到 Zygisk 兼容加载器。请先运行 ../zygisk/install-zygisk.sh 并重启。" >&2
  exit 1
fi
if ! "$ADB" shell '[ -x /system/bin/zmod ] && [ -d /data/adb/modules ]'; then
  echo "未检测到 zmod（/system/bin/zmod 或 /data/adb/modules 不存在）。LSPosed daemon 靠 zmod boot-early 启动，请先安装 zmod。" >&2
  exit 1
fi
ENFORCE="$("$ADB" shell getenforce 2>/dev/null | tr -d '\r')"
if [ "$ENFORCE" != "Permissive" ]; then
  echo "当前 SELinux 为 $ENFORCE，本项目依赖 Permissive，拒绝安装。" >&2
  exit 1
fi

ZIP="${LSPOSED_ZIP:-$TMPDIR/lsposed-v1.9.2-7024-zygisk-release.zip}"
if [ -z "${LSPOSED_ZIP:-}" ]; then
  echo "== 下载 LSPosed $LSPOSED_VERSION"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 -o "$ZIP" "$LSPOSED_ZIP_URL"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ZIP" "$LSPOSED_ZIP_URL"
  else
    echo "需要 curl 或 wget 下载安装包，或通过 LSPOSED_ZIP 指定本地 zip" >&2
    exit 1
  fi
fi
[ -f "$ZIP" ] || { echo "找不到安装包：$ZIP" >&2; exit 1; }

ACTUAL_SHA="$(sha256sum "$ZIP" | awk '{print $1}')"
if [ "$ACTUAL_SHA" != "$LSPOSED_ZIP_SHA256" ]; then
  echo "安装包 SHA-256 不匹配：$ACTUAL_SHA" >&2
  exit 1
fi

echo "== 解包 LSPosed 模块文件（API 27 路径，不执行 customize.sh）"
EXTRACT="$TMPDIR/extract"
mkdir -p "$EXTRACT"
unzip -q -o "$ZIP" \
  module.prop uninstall.sh sepolicy.rule system.prop \
  daemon daemon.apk manager.apk \
  framework/lspd.dex lib/armeabi-v7a/liblspd.so \
  -d "$EXTRACT"

MOD="$TMPDIR/zygisk_lsposed"
mkdir -p "$MOD/framework" "$MOD/zygisk"
cp "$EXTRACT/module.prop" "$EXTRACT/uninstall.sh" "$EXTRACT/sepolicy.rule" "$EXTRACT/system.prop" \
   "$EXTRACT/daemon" "$EXTRACT/daemon.apk" "$EXTRACT/manager.apk" "$MOD/"
cp "$EXTRACT/framework/lspd.dex" "$MOD/framework/"
cp "$EXTRACT/lib/armeabi-v7a/liblspd.so" "$MOD/zygisk/armeabi-v7a.so"

cat > "$MOD/post-fs-data.sh" <<'EOF'
#!/system/bin/sh
# LSPosed v1.9.2 提前启动脚本，由 zmod boot-early 在 post-fs-data 阶段执行。
# daemon 必须在 zygote/system_server specialization 之前注册 serial 服务，
# 否则 LSPosed 与 system_server 的握手会错过（zmod 的 service.sh 在开机完成后才跑，太晚）。
MODDIR="${0%/*}"
export PATH=/system/bin:/system/xbin:/vendor/bin:/sbin

# Android 8.1 没有 dex2oat wrapper，LSPosed 依赖该属性（等价于模块 system.prop）。
/system/bin/setprop dalvik.vm.dex2oat-flags --inline-max-code-units=0 2>/dev/null

rm -f /data/local/tmp/daemon.apk /data/local/tmp/manager.apk
cd "$MODDIR" || exit 1
LOGDIR=/data/adb/zmod/log
mkdir -p "$LOGDIR" 2>/dev/null
LOG="$LOGDIR/lsposed-daemon.log"
if [ -f "$LOG" ]; then
    sz=$(wc -c < "$LOG" 2>/dev/null)
    if [ -n "$sz" ] && [ "$sz" -gt 262144 ]; then
        cp -f "$LOG" "$LOG.prev" 2>/dev/null
        : > "$LOG"
    fi
fi

# toybox 没有 unshare；busybox 1.27 支持 --propagation slave -m。
# setsid 让 daemon 脱离 zmod timeout 包裹的脚本进程。
/system/bin/setsid /vendor/bin/busybox unshare --propagation slave -m \
    "$MODDIR/daemon" </dev/null >>"$LOG" 2>&1 &
exit 0
EOF

cat > "$MOD/service.sh" <<'EOF'
#!/system/bin/sh
# zmod 的 service.sh 在 sys.boot_completed=1 才执行；若 post-fs-data 阶段 daemon 没起来，
# 这里补一次（--from-service 配合重试）。daemon 正常运行时不重复启动。
MODDIR="${0%/*}"
export PATH=/system/bin:/system/xbin:/vendor/bin:/sbin
if [ -n "$(pidof lspd 2>/dev/null)" ]; then
    exit 0
fi
cd "$MODDIR" || exit 1
LOGDIR=/data/adb/zmod/log
mkdir -p "$LOGDIR" 2>/dev/null
/system/bin/setsid /vendor/bin/busybox unshare --propagation slave -m \
    "$MODDIR/daemon" --from-service --system-server-max-retry=3 </dev/null >>"$LOGDIR/lsposed-daemon.log" 2>&1 &
exit 0
EOF

chmod 755 "$MOD/daemon" "$MOD/post-fs-data.sh" "$MOD/service.sh"
chmod 644 "$MOD/module.prop" "$MOD/daemon.apk" "$MOD/manager.apk" \
          "$MOD/uninstall.sh" "$MOD/sepolicy.rule" "$MOD/system.prop" \
          "$MOD/framework/lspd.dex" "$MOD/zygisk/armeabi-v7a.so"

echo "== 推送模块到 /data/adb/modules/zygisk_lsposed（临时目录校验后原子替换）"
# 先 push 到临时目录并校验关键文件，成功才替换旧模块；失败清理临时目录、保留旧模块。
"$ADB" shell 'rm -rf /data/adb/modules/zygisk_lsposed.tmp /data/adb/modules/zygisk_lsposed.old'
if ! "$ADB" push "$MOD" /data/adb/modules/zygisk_lsposed.tmp >/dev/null; then
  "$ADB" shell 'rm -rf /data/adb/modules/zygisk_lsposed.tmp' || true
  echo "推送失败，旧模块未改动" >&2
  exit 1
fi
# adb push 目录到不存在的目标时会把内容直接放进目标目录；若多套一层则摊平。
"$ADB" shell 'set -e
  T=/data/adb/modules/zygisk_lsposed.tmp
  if [ -d "$T/zygisk_lsposed" ]; then mv "$T/zygisk_lsposed"/* "$T"/ && rmdir "$T/zygisk_lsposed"; fi
  for f in module.prop daemon daemon.apk manager.apk post-fs-data.sh service.sh framework/lspd.dex zygisk/armeabi-v7a.so; do
    [ -s "$T/$f" ] || { echo "临时模块缺少 $f" >&2; exit 1; }
  done
  chown -R 0:0 "$T"
  find "$T" -type d -exec chmod 755 {} +
  find "$T" -type f -exec chmod 644 {} +
  chmod 755 "$T/daemon" "$T/post-fs-data.sh" "$T/service.sh"' || {
  "$ADB" shell 'rm -rf /data/adb/modules/zygisk_lsposed.tmp' || true
  echo "临时模块校验失败，旧模块未改动" >&2
  exit 1
}
"$ADB" shell 'set -e
  M=/data/adb/modules/zygisk_lsposed
  T=/data/adb/modules/zygisk_lsposed.tmp
  if [ -e "$M" ]; then mv "$M" /data/adb/modules/zygisk_lsposed.old; fi
  if ! mv "$T" "$M"; then
    [ -e /data/adb/modules/zygisk_lsposed.old ] && mv /data/adb/modules/zygisk_lsposed.old "$M"
    exit 1
  fi
  rm -rf /data/adb/modules/zygisk_lsposed.old
  if [ -e /data/adb/lspd ]; then
    BAK="/data/adb/lspd.bak-$(date +%Y%m%d%H%M%S)"
    mv /data/adb/lspd "$BAK"
    echo "旧 /data/adb/lspd 已备份到 $BAK（模块启用状态/作用域配置在其中；如需保留配置请手动合并或改回）"
  fi
  ls -l "$M" "$M/framework" "$M/zygisk"'

if "$ADB" shell '[ -e /data/adb/zmod/safe ]'; then
  echo "警告：检测到 zmod 安全模式，正在关闭——这会重新启用全部 zmod/Zygisk 模块（不只是 LSPosed）。若 safe 是因其他模块 bootloop 开启的，重启后可能再次 bootloop。" >&2
  "$ADB" shell '/system/bin/zmod safe off >/dev/null 2>&1 || rm -f /data/adb/zmod/safe'
fi

if [ "$INSTALL_MANAGER" -eq 1 ]; then
  echo "== 安装 LSPosed 管理器 APK（org.lsposed.manager）"
  "$ADB" install -r "$EXTRACT/manager.apk" >/dev/null || echo "警告：管理器安装失败，可稍后手动 adb install manager.apk" >&2
fi

echo "== 安装完成，重启后生效（恢复用 ./restore-lsposed.sh）"

if [ "$REBOOT" -eq 1 ]; then
  LEVEL="$("$ADB" shell dumpsys battery | tr -d '\r' | sed -n 's/.*level: //p' | head -1)"
  if [ -z "$LEVEL" ]; then
    echo "读不到电量，拒绝自动重启，请确认电量充足后手动重启" >&2
    exit 1
  fi
  if [ "$LEVEL" -lt 15 ] 2>/dev/null; then
    echo "电量 ${LEVEL}% < 15%，按约束不重启" >&2
    exit 1
  fi
  "$ADB" reboot
fi
