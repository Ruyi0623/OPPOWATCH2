#!/usr/bin/env bash
# OPPO Watch OW20W2 eSIM 控制脚本
#
# 下载 profile（走 HeyLPA 的 AgentService，直连 SM-DP+，不经过 OPPO 云）：
#   ./esim.sh add "<LPA:1$smdp$token>" [确认码]
#   ./esim.sh log [行数]
#
# 查询 / 管理（走我们自己的 priv-app，直接发 ES10 APDU）：
#   ./esim.sh eid                     ES10a GetEID
#   ./esim.sh profiles                ES10c GetProfiles（芯片视角，权威）
#   ./esim.sh enable <iccid-hex>      ES10c EnableProfile
#   ./esim.sh disable <iccid-hex>     ES10c DisableProfile
#   ./esim.sh delete <iccid-hex>      ES10c DeleteProfile
#   ./esim.sh hey-profiles            走 HeyLPA provider 看 profile（对照用）
#   ./esim.sh dex                     重新构建/推送 root 辅助 dex
#
# 前提：adb root；APDU 相关命令还需先跑 ./install.sh 装 priv-app
set -euo pipefail

ADB="${ADB:-$HOME/Android/Sdk/platform-tools/adb}"
HERE="$(cd "$(dirname "$0")" && pwd)"
DEX="${HERE}/tools/heyagent.dex"
REMOTE_DEX="/data/local/tmp/heyagent.dex"
LPA_URI="content://heytap.wearable.authority.lpa"
OUR_URI="content://com.zcode.esimctl"

ensure_root() {
  "$ADB" root >/dev/null 2>&1 || true
  sleep 1
  "$ADB" wait-for-device
  local id
  id="$("$ADB" shell id 2>/dev/null | tr -d '\r')"
  case "$id" in
    uid=0*) : ;;
    *) echo "需要 root：adb root 失败（id=$id）" >&2; exit 1 ;;
  esac
}

# provider 在开机后可能还没发布，重试几次
call_ours() {
  local method="$1"; shift || true
  local out rc
  for i in 1 2 3 4 5; do
    if [ $# -gt 0 ]; then
      out="$("$ADB" shell "content call --uri ${OUR_URI} --method ${method} --arg '$1'" 2>&1)" || true
    else
      out="$("$ADB" shell "content call --uri ${OUR_URI} --method ${method}" 2>&1)" || true
    fi
    case "$out" in
      *"Could not find provider"*|*"getContentProviderExternal"*) sleep 2 ;;
      *) echo "$out"; return 0 ;;
    esac
  done
  echo "$out"
}

push_dex() {
  [ -f "$DEX" ] || "${HERE}/tools/build.sh"
  "$ADB" push "$DEX" "$REMOTE_DEX" >/dev/null
  "$ADB" shell "chmod 644 $REMOTE_DEX"
}

cmd="${1:-}"
case "$cmd" in
  add)
    shift
    code="${1:-}"; cc="${2:-}"
    [ -n "$code" ] || { echo "用法: ./esim.sh add \"LPA:1\$smdp\$token\" [确认码]" >&2; exit 1; }
    ensure_root; push_dex
    if [ -n "$cc" ]; then
      "$ADB" shell "CLASSPATH=$REMOTE_DEX app_process /system/bin com.zcode.heyagent.Main '$code' '$cc'"
    else
      "$ADB" shell "CLASSPATH=$REMOTE_DEX app_process /system/bin com.zcode.heyagent.Main '$code'"
    fi
    echo "已提交。用 ./esim.sh log 看进度，./esim.sh profiles 看结果。"
    ;;

  log)
    shift || true
    n="${1:-40}"
    "$ADB" shell "logcat -d 2>/dev/null | grep -E 'AgentService|AddProfileJob|MutualAuthJob|HttpJob|OkHttpService|notifyFailure|onProgress' | tail -n $n"
    ;;

  eid)        ensure_root; call_ours /apdu_eid ;;
  profiles)   ensure_root; call_ours /es10_profiles ;;
  enable)     ensure_root; shift; call_ours /es10_enable "${1:?iccid-hex}" ;;
  disable)    ensure_root; shift; call_ours /es10_disable "${1:?iccid-hex}" ;;
  delete)     ensure_root; shift; call_ours /es10_delete "${1:?iccid-hex}" ;;

  hey-profiles)
    ensure_root
    "$ADB" shell "content call --uri ${LPA_URI} --method /getProfiles"
    ;;

  dex)
    "${HERE}/tools/build.sh"
    "$ADB" push "$DEX" "$REMOTE_DEX" >/dev/null
    echo "已推送 $REMOTE_DEX"
    ;;

  *)
    sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'
    exit 1
    ;;
esac
