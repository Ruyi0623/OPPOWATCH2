#!/usr/bin/env bash
# su.sh 客户端退出码协议的主机侧测试：用桩件冒充 toybox nc / getprop，
# 不需要手表和 Android SDK。CI 与本地都可直接运行：
#   bash OPPO手表-系统维护/su-daemon/test-su-client.sh
set -u

HERE="$(cd "$(dirname "$0")" && pwd)"
SU="${HERE}/su.sh"
STUB="$(mktemp -d)"
trap 'rm -rf "${STUB}"' EXIT

cat > "${STUB}/toybox" <<'EOF'
#!/bin/sh
# 桩件：toybox nc 127.0.0.1 54321，读请求后回放守护进程式响应。
req=$(cat)
case "$req" in
  CMD2\ *exit\ 3*)  printf 'hello\n\n__ZCODE_SU_EXIT__=3\n' ;;
  CMD2\ *false*)    printf '\n__ZCODE_SU_EXIT__=1\n' ;;
  CMD2\ *denied*)   printf 'su: permission denied for uid 10123\n\n__ZCODE_SU_EXIT__=126\n' ;;
  CMD2\ *blank*)    printf 'a\n\n\n__ZCODE_SU_EXIT__=0\n' ;;
  CMD2\ *nonl*)     printf 'no-newline\n__ZCODE_SU_EXIT__=0\n' ;;
  CMD2\ *nomarker*) printf 'plain output\n' ;;
  CMDRAW2*)         printf 'raw-out\n\n__ZCODE_SU_EXIT__=7\n' ;;
  SHELL2*)          printf 'shell-out\n\n__ZCODE_SU_EXIT__=5\n' ;;
  *)                printf '\n__ZCODE_SU_EXIT__=0\n' ;;
esac
EOF
cat > "${STUB}/getprop" <<'EOF'
#!/bin/sh
echo running
EOF
chmod +x "${STUB}/toybox" "${STUB}/getprop"

fail=0
check() {
    # check <名称> <期望退出码> <期望stdout> <实际退出码> <实际stdout>
    if [ "$2" = "$4" ] && [ "$3" = "$5" ]; then
        echo "ok: $1"
    else
        echo "FAIL: $1 (want rc=$2 out=[$3], got rc=$4 out=[$5])" >&2
        fail=1
    fi
}

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'exit 3' 2>/dev/null); rc=$?
check "exit 3 回传" 3 "hello" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'false' 2>/dev/null); rc=$?
check "false 回传 1 且无多余空行" 1 "" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'denied' 2>/dev/null); rc=$?
check "拒绝回传 126" 126 "su: permission denied for uid 10123" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'blank' 2>/dev/null); rc=$?
check "输出结尾空行保留一行" 0 "$(printf 'a\n')" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'nonl' 2>/dev/null); rc=$?
check "输出无结尾换行" 0 "no-newline" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'nomarker' 2>/dev/null); rc=$?
check "无退出码行返回 125" 125 "plain output" "$rc" "$out"

out=$(PATH="${STUB}:${PATH}" sh "${SU}" -c 'a=1
echo $a' 2>/dev/null); rc=$?
check "CMDRAW2 多行命令" 7 "raw-out" "$rc" "$out"

out=$(echo id | PATH="${STUB}:${PATH}" sh "${SU}" 2>/dev/null); rc=$?
check "SHELL2 交互会话" 5 "shell-out" "$rc" "$out"

if [ "$fail" -eq 0 ]; then
    echo "all su client tests passed"
else
    echo "su client tests FAILED" >&2
fi
exit "$fail"
