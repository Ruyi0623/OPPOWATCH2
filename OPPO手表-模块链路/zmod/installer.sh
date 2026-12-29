# zmod installer helpers — 给模块 zip 里的 customize.sh 用的最小兼容层
# 安装时由 `zmod install` 自动 source。

ui_print() { echo "$@"; }

abort() { echo "$@"; exit 1; }

print_modname() { :; }

require_new_magisk() { :; }

# set_perm <file> <uid> <gid> <mode>
set_perm() {
    chown "$2:$3" "$1" 2>/dev/null
    chmod "$4" "$1" 2>/dev/null
}

# set_perm_recursive <dir> <uid> <gid> <dir-mode> <file-mode>
set_perm_recursive() {
    chown -R "$2:$3" "$1" 2>/dev/null
    find "$1" -type d -exec chmod "$4" {} \; 2>/dev/null
    find "$1" ! -type d -exec chmod "$5" {} \; 2>/dev/null
}

# set_metadata <file> <uid> <gid> <mode> [context]
set_metadata() {
    chown "$2:$3" "$1" 2>/dev/null
    chmod "$4" "$1" 2>/dev/null
}

# set_metadata_recursive <dir> <uid> <gid> <dir-mode> <file-mode> [context]
set_metadata_recursive() {
    set_perm_recursive "$1" "$2" "$3" "$4" "$5"
}
