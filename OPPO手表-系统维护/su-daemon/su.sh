#!/system/bin/sh
# su 客户端：把命令/会话转给本地 root 守护进程（zcode.SuDaemon）。
# 鉴权在守护进程侧，按这条 TCP 连接的属主 uid（/proc/net/tcp 四元组反查）判断。
#
# 退出码：使用 CMD2 / CMDRAW2 / SHELL2 协议，守护进程在输出末尾追加一行
# "__ZCODE_SU_EXIT__=<退出码>"，本客户端剥掉这一行并以该退出码退出，
# 所以 `su -c 'exit 3'; echo $?` 输出 3。守护进程拒绝/超限时退出码为 126；
# 完全没收到退出码行（守护进程未运行、连接被拒、或对端是旧版守护进程）时
# 退出码为 125。新客户端必须与新守护进程配套部署（install-su.sh 两端一起装）；
# 旧客户端仍可用旧动词连接新守护进程，只是拿不到退出码。
#
# 超时：不再给 nc 加 -w。toybox nc 的 -w 是 stdin EOF 后等剩余网络数据的
# 时限，-c 模式 stdin 立刻 EOF，长时间无输出的命令会被它在 5 秒后掐断。
# 守护进程在子进程结束后主动关连接，nc 随之正常退出；守护进程没运行时
# 连接会被立刻拒绝，不会挂住。
#
# 注意：为剥离退出码行，输出按行转发（保留一行延迟），面向文本输出；
# 二进制输出请在命令内部重定向到文件，不要经 su 的 stdout 回传。
PORT=54321
VERSION="zcodesu 1.2"
EXIT_MARKER='__ZCODE_SU_EXIT__='
MAX_CMD_CHARS=1048576

usage() {
    echo "usage: su [options] [command]"
    echo "  -c CMD    run CMD via /system/bin/sh -c"
    echo "  -s SHELL  accepted (always /system/bin/sh)"
    echo "  -l, -     interactive shell"
    echo "  -v        print version"
}

# 按行转发 stdin 到 stdout，剥掉最后一行的退出码标记，
# 并以标记里的退出码作为本函数的返回值（管道末段的退出状态）。
# 没有标记行时原样输出并返回 125（传输层失败）。
# 守护进程在标记前固定加一个换行，所以标记前若有一行空行要一并剥掉，
# 因此这里保留两行延迟再输出。
filter_exit() {
    _p1=
    _p2=
    _have=0
    while IFS= read -r _line || [ -n "$_line" ]; do
        if [ "$_have" -ge 2 ]; then
            printf '%s\n' "$_p2"
        fi
        _p2="$_p1"
        _p1="$_line"
        _have=$((_have + 1))
    done
    case "$_p1" in
        "$EXIT_MARKER"*)
            _code=${_p1#"$EXIT_MARKER"}
            case "$_code" in
                ''|*[!0-9]*)
                    if [ "$_have" -ge 2 ]; then printf '%s\n' "$_p2"; fi
                    printf '%s\n' "$_p1"
                    return 125
                    ;;
            esac
            # _p2 是标记前的最后一行；为空行时是守护进程加的分隔换行，剥掉。
            # 非空时是命令输出的最后一行（无结尾换行），补换行输出。
            if [ "$_have" -ge 2 ] && [ -n "$_p2" ]; then
                printf '%s\n' "$_p2"
            fi
            if [ "$_code" -gt 255 ]; then
                return 255
            fi
            return "$_code"
            ;;
        *)
            if [ "$_have" -ge 2 ]; then printf '%s\n' "$_p2"; fi
            if [ "$_have" -ge 1 ]; then printf '%s\n' "$_p1"; fi
            return 125
            ;;
    esac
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
    if [ ${#cmd} -gt $MAX_CMD_CHARS ]; then
        echo "su: command too large (limit $MAX_CMD_CHARS bytes), refused" >&2
        exit 126
    fi
    newline='
'
    use_raw=0
    case "$cmd" in *"$newline"*) use_raw=1 ;; esac
    if [ ${#cmd} -gt 3000 ]; then use_raw=1; fi
    if [ "$use_raw" = "1" ]; then
        { printf 'CMDRAW2\n'; printf '%s' "$cmd"; } | toybox nc 127.0.0.1 $PORT 2>/dev/null | filter_exit
    else
        printf 'CMD2 %s\n' "$cmd" | toybox nc 127.0.0.1 $PORT 2>/dev/null | filter_exit
    fi
else
    { printf 'SHELL2\n'; cat; } | toybox nc 127.0.0.1 $PORT 2>/dev/null | filter_exit
fi
rc=$?
if [ $rc -eq 125 ]; then
    # 没拿到退出码行：多半是守护进程没在跑（命令本身以 125 退出时
    # 标记行存在，不会走到这里）。
    svc=
    if command -v getprop >/dev/null 2>&1; then
        svc=$(getprop init.svc.zcodesu 2>/dev/null)
    fi
    if [ "$svc" != "running" ]; then
        echo "su: zcodesu daemon not running (init.svc.zcodesu=$svc)" >&2
    else
        echo "su: no exit status from zcodesu daemon (old daemon? upgrade both ends)" >&2
    fi
fi
exit $rc
