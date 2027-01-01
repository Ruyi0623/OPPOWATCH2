#!/usr/bin/env bash
# OPPOWATCH2 统一入口（Linux / macOS / Git Bash）
# 用法: ./tools/watch2.sh <命令>
# 命令: root | su | lowbat | zmod | wifi | power <档位> | fanqie | ai | esim | verify
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cmd="${1:-help}"; shift || true
case "$cmd" in
  root)   cd "$ROOT/OPPO手表-一键Root" && bash auto_root.sh "$@" ;;
  su)     cd "$ROOT/OPPO手表-系统维护" && ./install-su.sh && ./root-manager/install.sh ;;
  lowbat) cd "$ROOT/OPPO手表-系统维护" && ./install-lowbat.sh ;;
  zmod)   cd "$ROOT/OPPO手表-模块链路" && ./install-zmod.sh && ./install.sh ;;
  wifi)   cd "$ROOT/OPPO手表-WiFi认证修复" && ./install.sh ;;
  power)  cd "$ROOT/OPPO手表-省电调度" && ./power.sh "${1:-status}" ;;
  fanqie) cd "$ROOT/OPPO手表-番茄下载/app" && ./build.sh && cd .. && ./install.sh ;;
  ai)     cd "$ROOT/OPPO手表-AI聊天/app" && ./build.sh && cd .. && ./install.sh ;;
  esim)   cd "$ROOT/OPPO手表-eSIM开通" && ./install.sh ;;
  verify) adb shell getprop init.svc.zcodesu; adb shell 'su -c id' ;;
  *) echo "用法: $0 <root|su|lowbat|zmod|wifi|power 档位|fanqie|ai|esim|verify>"; exit 1 ;;
esac
