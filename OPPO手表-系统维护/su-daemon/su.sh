#!/system/bin/sh
# su 客户端：把命令/会话转给本地 root 守护进程（zcode.SuDaemon）。
# 鉴权在守护进程侧，按这条 TCP 连接的属主 uid（/proc/net/tcp 四元组反查）判断。
PORT=54321
VERSION="zcodesu 1.1"

usage() {
    echo "usage: su [options] [command]"
    echo "  -c CMD    run CMD via /system/bin/sh -c"
    echo "  -s SHELL  accepted (always /system/bin/sh)"
    echo "  -l, -     interactive shell"
    echo "  -v        print version"
}

cmd=
have_cmd=0
while [ $# -gt 0 ]; do
    case "$1" in
        -c)
            [ $# -ge 2 ] || { echo "su: -c requires an argument" >&2; exit 1; }
            cmd="$2"
            have_cmd=1
            break
            ;;
        -s)
            [ $# -ge 2 ] || { echo "su: -s requires an argument" >&2; exit 1; }
            shift 2
            ;;
        -v|--version)
            echo "$VERSION"
            exit 0
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        -l|--login|-)
            shift
            ;;
        --)
            if [ $# -gt 1 ]; then
                cmd="$2"
                have_cmd=1
            fi
            break
            ;;
        0)
            # 兼容老式 `su 0 cmd`
            shift
            ;;
        -*)
            echo "su: unknown option: $1" >&2
            exit 1
            ;;
        *)
            cmd="$*"
            have_cmd=1
            break
            ;;
    esac
done

if [ "$have_cmd" = "1" ]; then
    newline='
'
    use_raw=0
    case "$cmd" in *"$newline"*) use_raw=1 ;; esac
    if [ ${#cmd} -gt 3000 ]; then use_raw=1; fi
    if [ "$use_raw" = "1" ]; then
        { printf 'CMDRAW\n'; printf '%s' "$cmd"; } | toybox nc -w 5 127.0.0.1 $PORT 2>/dev/null
    else
        printf 'CMD %s\n' "$cmd" | toybox nc -w 5 127.0.0.1 $PORT 2>/dev/null
    fi
else
    { printf 'SHELL\n'; cat; } | toybox nc -w 5 127.0.0.1 $PORT 2>/dev/null
fi
rc=$?
if [ $rc -ne 0 ] && [ "$(getprop init.svc.zcodesu)" != "running" ]; then
    echo "su: zcodesu daemon not running (init.svc.zcodesu=$(getprop init.svc.zcodesu))" >&2
fi
exit $rc
