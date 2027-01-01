// libzygisk.so - Zygisk-compatible module loader for OPPO Watch OW20W2
// Target: Android 8.1 (API 27), ARM32, SELinux permissive, custom root.
//
// Injection path:
//   ro.dalvik.vm.native.bridge=libzygisk.so
//   -> ART Runtime::Init -> android::LoadNativeBridge()
//   -> NativeBridgeItf.isCompatibleWith(3) installs PLT hooks, returns false
//   -> libnativebridge calls dlclose(handle), our hook prevents unload
//   -> strdup("com.android.internal.os.ZygoteInit") triggers JNI hooking
//   -> nativeForkAndSpecialize / nativeForkSystemServer replaced
//   -> in child (still root): load modules, pre*Specialize, sanitize fds,
//      call original specialization, then post*Specialize.
#include <android/dlext.h>
#include <android/log.h>
#include <dirent.h>
#include <dlfcn.h>
#include <elf.h>
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <link.h>
#include <regex.h>
#include <signal.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/prctl.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <unistd.h>
#include <unwind.h>

#define LOG_TAG "Zygisk"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#ifndef ZYGISK_API_VERSION
#define ZYGISK_API_VERSION 5
#endif
#ifndef MODULE_DIR
#define MODULE_DIR "/data/adb/modules"
#endif

#define MAX_MODULES 32
#define MAX_PENDING_HOOKS 32
#define MAX_EXCLUDES 16
#define MAX_EXEMPT_FDS 64
#define ZYGISK_ABI "armeabi-v7a"

// ---------------------------------------------------------------------------
// Zygisk module ABI (matches topjohnwu/zygisk-module-sample public header)
// ---------------------------------------------------------------------------
struct ZygiskModule;
struct ApiTable;

struct module_abi_v1 {
    long api_version;
    void *impl;
    void (*preAppSpecialize)(void *, void *);
    void (*postAppSpecialize)(void *, const void *);
    void (*preServerSpecialize)(void *, void *);
    void (*postServerSpecialize)(void *, const void *);
};

struct ApiTable {
    void *impl;
    bool (*registerModule)(ApiTable *, long *);
    union {
        struct {
            void (*hookJniNativeMethods)(JNIEnv *, const char *, JNINativeMethod *, int);
            void (*pltHookRegister)(const char *, const char *, void *, void **);
            void (*pltHookExclude)(const char *, const char *);
            bool (*pltHookCommit)();
            int (*connectCompanion)(void *);
            void (*setOption)(void *, int);
            int (*getModuleDir)(void *);
            uint32_t (*getFlags)(void *);
        } v2;
        struct {
            void (*hookJniNativeMethods)(JNIEnv *, const char *, JNINativeMethod *, int);
            void (*pltHookRegister)(dev_t, ino_t, const char *, void *, void **);
            bool (*exemptFd)(int);
            bool (*pltHookCommit)();
            int (*connectCompanion)(void *);
            void (*setOption)(void *, int);
            int (*getModuleDir)(void *);
            uint32_t (*getFlags)(void *);
        } v4;
    } u;
};

struct AppSpecializeArgs_v5 {
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jobjectArray &rlimits;
    jint &mount_external;
    jstring &se_info;
    jstring &nice_name;
    jstring &instruction_set;
    jstring &app_data_dir;
    jintArray *fds_to_ignore;
    jboolean *is_child_zygote;
    jboolean *is_top_app;
    jobjectArray *pkg_data_info_list;
    jobjectArray *whitelisted_data_info_list;
    jboolean *mount_data_dirs;
    jboolean *mount_storage_dirs;
    jboolean *mount_sysprop_overrides;

    AppSpecializeArgs_v5(jint &uid_, jint &gid_, jintArray &gids_, jint &runtime_flags_,
                         jobjectArray &rlimits_, jint &mount_external_, jstring &se_info_,
                         jstring &nice_name_, jstring &instruction_set_, jstring &app_data_dir_)
        : uid(uid_), gid(gid_), gids(gids_), runtime_flags(runtime_flags_), rlimits(rlimits_),
          mount_external(mount_external_), se_info(se_info_), nice_name(nice_name_),
          instruction_set(instruction_set_), app_data_dir(app_data_dir_),
          fds_to_ignore(nullptr), is_child_zygote(nullptr), is_top_app(nullptr),
          pkg_data_info_list(nullptr), whitelisted_data_info_list(nullptr),
          mount_data_dirs(nullptr), mount_storage_dirs(nullptr), mount_sysprop_overrides(nullptr) {}
};

// API v1/v2 argument layout (Android 8.1 era modules)
struct AppSpecializeArgs_v1 {
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jint &mount_external;
    jstring &se_info;
    jstring &nice_name;
    jstring &instruction_set;
    jstring &app_data_dir;
    jboolean *const is_child_zygote;
    jboolean *const is_top_app;
    jobjectArray *const pkg_data_info_list;
    jobjectArray *const whitelisted_data_info_list;
    jboolean *const mount_data_dirs;
    jboolean *const mount_storage_dirs;

    AppSpecializeArgs_v1(const AppSpecializeArgs_v5 *a)
        : uid(a->uid), gid(a->gid), gids(a->gids), runtime_flags(a->runtime_flags),
          mount_external(a->mount_external), se_info(a->se_info), nice_name(a->nice_name),
          instruction_set(a->instruction_set), app_data_dir(a->app_data_dir),
          is_child_zygote(a->is_child_zygote), is_top_app(a->is_top_app),
          pkg_data_info_list(a->pkg_data_info_list),
          whitelisted_data_info_list(a->whitelisted_data_info_list),
          mount_data_dirs(a->mount_data_dirs), mount_storage_dirs(a->mount_storage_dirs) {}
};

struct ServerSpecializeArgs_v1 {
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jlong &permitted_capabilities;
    jlong &effective_capabilities;
    ServerSpecializeArgs_v1(jint &uid_, jint &gid_, jintArray &gids_, jint &runtime_flags_,
                            jlong &permitted_, jlong &effective_)
        : uid(uid_), gid(gid_), gids(gids_), runtime_flags(runtime_flags_),
          permitted_capabilities(permitted_), effective_capabilities(effective_) {}
};

struct ZygiskModule {
    int id;
    char name[64];
    char dirpath[256];
    void *handle;
    void (*entry)(void *, JNIEnv *);
    void (*companion)(int);
    long *mod_api_version;
    module_abi_v1 *abi;
    int dirfd;
    int companion_client_fd;
    bool unload;
    bool valid;
    ApiTable api;
};

static ZygiskModule g_modules[MAX_MODULES];
static int g_module_count;

// ---------------------------------------------------------------------------
// Logging helpers
// ---------------------------------------------------------------------------
// ---------------------------------------------------------------------------
// Minimal ARM32 ELF PLT/GOT patcher
// ---------------------------------------------------------------------------
struct Range {
    uintptr_t start, end;
    int prot;
};

static Range g_art_ranges[64];
static int g_art_n;
static Range g_art_exec[16];
static int g_art_exec_n;

static bool in_range(const Range *arr, int n, uintptr_t p, size_t len) {
    for (int i = 0; i < n; i++) {
        if (p >= arr[i].start && p + len <= arr[i].end) return true;
    }
    return false;
}

static void scan_art_maps() {
    g_art_n = 0;
    g_art_exec_n = 0;
    FILE *f = fopen("/proc/self/maps", "re");
    if (!f) return;
    char line[512];
    while (fgets(line, sizeof(line), f)) {
        unsigned long s = 0, e = 0;
        char perms[8];
        char path[256] = "";
        int got = sscanf(line, "%lx-%lx %7s %*s %*s %*s %255[^\n]", &s, &e, perms, path);
        if (got < 3) continue;
        if (!strstr(path, "/libart.so")) continue;
        Range r;
        r.start = (uintptr_t)s;
        r.end = (uintptr_t)e;
        r.prot = 0;
        if (perms[0] == 'r') r.prot |= PROT_READ;
        if (perms[1] == 'w') r.prot |= PROT_WRITE;
        if (perms[2] == 'x') r.prot |= PROT_EXEC;
        if ((r.prot & PROT_READ) && g_art_n < 64) g_art_ranges[g_art_n++] = r;
        if ((r.prot & PROT_EXEC) && g_art_exec_n < 16) g_art_exec[g_art_exec_n++] = r;
    }
    fclose(f);
}

static bool is_art_exec(uintptr_t p) {
    return in_range(g_art_exec, g_art_exec_n, p & ~(uintptr_t)1, 2);
}

static bool candidate_callbacks(uintptr_t p) {
    if ((p & 3) != 0) return false;
    if (!in_range(g_art_ranges, g_art_n, p, 12)) return false;
    uintptr_t *fp = (uintptr_t *)p;
    if (!is_art_exec(fp[0]) || !is_art_exec(fp[1]) || !is_art_exec(fp[2])) return false;
    return true;
}

static int get_page_prot(uintptr_t addr, int *out_prot) {
    FILE *f = fopen("/proc/self/maps", "re");
    if (!f) return 0;
    char line[512];
    int ok = 0;
    while (fgets(line, sizeof(line), f)) {
        unsigned long s = 0, e = 0;
        char perms[8];
        if (sscanf(line, "%lx-%lx %7s", &s, &e, perms) != 3) continue;
        if (addr >= (uintptr_t)s && addr < (uintptr_t)e) {
            int p = 0;
            if (perms[0] == 'r') p |= PROT_READ;
            if (perms[1] == 'w') p |= PROT_WRITE;
            if (perms[2] == 'x') p |= PROT_EXEC;
            *out_prot = p;
            ok = 1;
            break;
        }
    }
    fclose(f);
    return ok;
}

// Patch one symbol in the ELF object described by info. Returns number of slots patched.
static int patch_elf_symbol(const struct dl_phdr_info *info, const char *sym, void *new_fn,
                            void **old_fn) {
    uintptr_t bias = (uintptr_t)info->dlpi_addr;
    const Elf32_Dyn *dyn = nullptr;
    for (int i = 0; i < info->dlpi_phnum; i++) {
        const Elf32_Phdr &ph = info->dlpi_phdr[i];
        if (ph.p_type == PT_DYNAMIC) {
            dyn = (const Elf32_Dyn *)(bias + ph.p_vaddr);
            break;
        }
    }
    if (!dyn) return 0;

    const Elf32_Sym *symtab = nullptr;
    const char *strtab = nullptr;
    const Elf32_Rel *jmprel = nullptr;
    size_t pltrelsz = 0;
    const Elf32_Rel *rel = nullptr;
    size_t relsz = 0;
    uint64_t pltrel = DT_REL;

    for (const Elf32_Dyn *d = dyn; d->d_tag != DT_NULL; d++) {
        switch (d->d_tag) {
            case DT_SYMTAB:
                symtab = (const Elf32_Sym *)(bias + d->d_un.d_ptr);
                break;
            case DT_STRTAB:
                strtab = (const char *)(bias + d->d_un.d_ptr);
                break;
            case DT_JMPREL:
                jmprel = (const Elf32_Rel *)(bias + d->d_un.d_ptr);
                break;
            case DT_PLTRELSZ:
                pltrelsz = d->d_un.d_val;
                break;
            case DT_PLTREL:
                pltrel = d->d_un.d_val;
                break;
            case DT_REL:
                rel = (const Elf32_Rel *)(bias + d->d_un.d_ptr);
                break;
            case DT_RELSZ:
                relsz = d->d_un.d_val;
                break;
            default:
                break;
        }
    }
    if (!symtab || !strtab) return 0;
    long pagesize = sysconf(_SC_PAGESIZE);
    if (pagesize <= 0) pagesize = 4096;
    int patched = 0;

    auto try_rel = [&](const Elf32_Rel *r, uint32_t symidx, uint32_t type) {
        if (symidx == 0) return;
        const char *sname = strtab + symtab[symidx].st_name;
        if (!sname || strcmp(sname, sym) != 0) return;
        bool is_func_reloc = (pltrel == DT_REL && type == R_ARM_JUMP_SLOT) ||
                             (type == R_ARM_GLOB_DAT);
        if (!is_func_reloc) return;
        uintptr_t slot_addr = bias + r->r_offset;
        void **slot = (void **)slot_addr;
        if (*slot == new_fn) return;
        uintptr_t page = slot_addr & ~(uintptr_t)(pagesize - 1);
        int orig_prot = PROT_READ | PROT_WRITE;
        get_page_prot(slot_addr, &orig_prot);
        if (mprotect((void *)page, pagesize, PROT_READ | PROT_WRITE) != 0) {
            LOGE("mprotect RW failed for %s errno=%d", sym, errno);
            return;
        }
        if (old_fn && *old_fn == nullptr) *old_fn = *slot;
        *slot = new_fn;
        mprotect((void *)page, pagesize, orig_prot);
        patched++;
    };

    if (jmprel && pltrelsz) {
        size_t n = pltrelsz / sizeof(Elf32_Rel);
        for (size_t i = 0; i < n; i++) {
            uint32_t ri = jmprel[i].r_info;
            try_rel(&jmprel[i], ELF32_R_SYM(ri), ELF32_R_TYPE(ri));
        }
    }
    if (rel && relsz) {
        size_t n = relsz / sizeof(Elf32_Rel);
        for (size_t i = 0; i < n; i++) {
            uint32_t ri = rel[i].r_info;
            try_rel(&rel[i], ELF32_R_SYM(ri), ELF32_R_TYPE(ri));
        }
    }
    return patched;
}

struct PatchByNameReq {
    const char *lib_base;
    const char *sym;
    void *new_fn;
    void **old_fn;
    int count;
};

static int patch_by_name_cb(struct dl_phdr_info *info, size_t, void *data) {
    PatchByNameReq *req = (PatchByNameReq *)data;
    const char *name = info->dlpi_name;
    if (!name || !*name) return 0;
    const char *b = strrchr(name, '/');
    b = b ? b + 1 : name;
    if (strcmp(b, req->lib_base) != 0) return 0;
    req->count += patch_elf_symbol(info, req->sym, req->new_fn, req->old_fn);
    return 0;
}

static int patch_symbol_by_libname(const char *lib_base, const char *sym, void *new_fn,
                                   void **old_fn) {
    PatchByNameReq req{lib_base, sym, new_fn, old_fn, 0};
    dl_iterate_phdr(patch_by_name_cb, &req);
    return req.count;
}

// ---------------------------------------------------------------------------
// Module PLT hook API (regex v1/v2 and dev/inode v4)
// ---------------------------------------------------------------------------
struct PendingHook {
    int kind;  // 0 = dev/inode, 1 = regex
    regex_t re;
    bool has_re;
    char regex_str[128];
    char symbol[64];
    dev_t dev;
    ino_t ino;
    void *new_fn;
    void **old_fn;
    bool valid;
};

struct ExcludeItem {
    regex_t re;
    bool has_re;
    char regex_str[128];
    char symbol[64];
    bool valid;
};

static PendingHook g_pending[MAX_PENDING_HOOKS];
static ExcludeItem g_excludes[MAX_EXCLUDES];

static void api_plt_hook_register_v4(dev_t dev, ino_t ino, const char *symbol, void *new_fn,
                                     void **old_fn);
static void api_plt_hook_register_v1(const char *regex, const char *symbol, void *new_fn,
                                     void **old_fn);
static void api_plt_hook_exclude(const char *regex, const char *symbol);
static bool api_plt_hook_commit();

static bool is_excluded(const char *path, const char *symbol) {
    for (int i = 0; i < MAX_EXCLUDES; i++) {
        if (!g_excludes[i].valid || !g_excludes[i].has_re) continue;
        if (regexec(&g_excludes[i].re, path, 0, nullptr, 0) != 0) continue;
        if (g_excludes[i].symbol[0] == 0 || strcmp(g_excludes[i].symbol, symbol) == 0) {
            return true;
        }
    }
    return false;
}

static int commit_cb(struct dl_phdr_info *info, size_t, void *data) {
    int *patched = (int *)data;
    const char *path = info->dlpi_name;
    if (!path || !*path) return 0;
    for (int i = 0; i < MAX_PENDING_HOOKS; i++) {
        PendingHook &h = g_pending[i];
        if (!h.valid) continue;
        bool match = false;
        if (h.kind == 1) {
            if (h.has_re && regexec(&h.re, path, 0, nullptr, 0) == 0) match = true;
        } else {
            struct stat st;
            if (stat(path, &st) == 0 && st.st_ino == h.ino &&
                (h.dev == 0 || st.st_dev == h.dev)) {
                match = true;
            }
        }
        if (!match) continue;
        if (is_excluded(path, h.symbol)) continue;
        int n = patch_elf_symbol(info, h.symbol, h.new_fn, h.old_fn);
        if (n > 0) *patched += n;
    }
    return 0;
}

static void api_plt_hook_register_v4(dev_t dev, ino_t ino, const char *symbol, void *new_fn,
                                     void **old_fn) {
    if (dev == 0 || ino == 0 || !symbol || !new_fn) return;
    for (int i = 0; i < MAX_PENDING_HOOKS; i++) {
        if (g_pending[i].valid) continue;
        PendingHook &h = g_pending[i];
        memset(&h, 0, sizeof(h));
        h.kind = 0;
        h.dev = dev;
        h.ino = ino;
        strncpy(h.symbol, symbol, sizeof(h.symbol) - 1);
        h.new_fn = new_fn;
        h.old_fn = old_fn;
        h.valid = true;
        return;
    }
    LOGE("plt hook registry full");
}

static void api_plt_hook_register_v1(const char *regex, const char *symbol, void *new_fn,
                                     void **old_fn) {
    if (!regex || !symbol || !new_fn) return;
    for (int i = 0; i < MAX_PENDING_HOOKS; i++) {
        if (g_pending[i].valid) continue;
        PendingHook &h = g_pending[i];
        memset(&h, 0, sizeof(h));
        h.kind = 1;
        strncpy(h.regex_str, regex, sizeof(h.regex_str) - 1);
        if (regcomp(&h.re, h.regex_str, REG_EXTENDED | REG_NOSUB) != 0) return;
        h.has_re = true;
        strncpy(h.symbol, symbol, sizeof(h.symbol) - 1);
        h.new_fn = new_fn;
        h.old_fn = old_fn;
        h.valid = true;
        return;
    }
    LOGE("plt hook registry full");
}

static void api_plt_hook_exclude(const char *regex, const char *symbol) {
    if (!regex) return;
    for (int i = 0; i < MAX_EXCLUDES; i++) {
        if (g_excludes[i].valid) continue;
        ExcludeItem &e = g_excludes[i];
        memset(&e, 0, sizeof(e));
        strncpy(e.regex_str, regex, sizeof(e.regex_str) - 1);
        if (regcomp(&e.re, e.regex_str, REG_EXTENDED | REG_NOSUB) != 0) return;
        e.has_re = true;
        if (symbol) strncpy(e.symbol, symbol, sizeof(e.symbol) - 1);
        e.valid = true;
        return;
    }
    LOGW("plt exclude registry full");
}

static bool api_plt_hook_commit() {
    int patched = 0;
    dl_iterate_phdr(commit_cb, &patched);
    bool ok = patched > 0;
    for (int i = 0; i < MAX_PENDING_HOOKS; i++) {
        if (!g_pending[i].valid) continue;
        if (patched == 0) LOGW("plt hook symbol %s not found", g_pending[i].symbol);
        if (g_pending[i].has_re) regfree(&g_pending[i].re);
        g_pending[i].valid = false;
    }
    for (int i = 0; i < MAX_EXCLUDES; i++) {
        if (!g_excludes[i].valid) continue;
        if (g_excludes[i].has_re) regfree(&g_excludes[i].re);
        g_excludes[i].valid = false;
    }
    return ok;
}

// ---------------------------------------------------------------------------
// NativeBridgeRuntimeCallbacks capture via unwind
// ---------------------------------------------------------------------------
struct NativeBridgeRuntimeCallbacks {
    const char *(*getMethodShorty)(JNIEnv *, jmethodID);
    uint32_t (*getNativeMethodCount)(JNIEnv *, jclass);
    uint32_t (*getNativeMethods)(JNIEnv *, jclass, JNINativeMethod *, uint32_t);
};

static const NativeBridgeRuntimeCallbacks *g_callbacks;

static void *unwind_region_start(struct _Unwind_Context *ctx) {
    uintptr_t fp = _Unwind_GetRegionStart(ctx);
#if defined(__arm__)
    uintptr_t pc = _Unwind_GetGR(ctx, 15);
    if (pc & 1) fp |= 1;
#endif
    return (void *)fp;
}

struct UnwindArg {
    int frames;
};

static _Unwind_Reason_Code unwind_cb(struct _Unwind_Context *ctx, void *arg) {
    UnwindArg *ua = (UnwindArg *)arg;
    ua->frames++;
    void *pc = unwind_region_start(ctx);
    Dl_info info;
    memset(&info, 0, sizeof(info));
    if (dladdr(pc, &info) && info.dli_fname && strstr(info.dli_fname, "libnativebridge.so")) {
        for (int r = 4; r <= 10; r++) {
            uintptr_t v = (uintptr_t)_Unwind_GetGR(ctx, r);
            if (candidate_callbacks(v)) {
                g_callbacks = (const NativeBridgeRuntimeCallbacks *)v;
                return _URC_END_OF_STACK;
            }
        }
    }
    return _URC_NO_REASON;
}

static void scan_stack_for_callbacks() {
    uintptr_t sp = 0;
    __asm__ volatile("mov %0, sp" : "=r"(sp));
    uintptr_t stack_end = 0;
    FILE *f = fopen("/proc/self/maps", "re");
    if (f) {
        char line[512];
        while (fgets(line, sizeof(line), f)) {
            unsigned long s = 0, e = 0;
            char perms[8];
            if (sscanf(line, "%lx-%lx %7s", &s, &e, perms) != 3) continue;
            if (sp >= (uintptr_t)s && sp < (uintptr_t)e) {
                stack_end = (uintptr_t)e;
                break;
            }
        }
        fclose(f);
    }
    if (!stack_end) return;
    uintptr_t limit = sp + 0x10000;
    if (limit > stack_end) limit = stack_end;
    for (uintptr_t p = sp; p + 4 <= limit; p += 4) {
        uintptr_t v = *(volatile uintptr_t *)p;
        if (candidate_callbacks(v)) {
            g_callbacks = (const NativeBridgeRuntimeCallbacks *)v;
            return;
        }
    }
}

static void capture_callbacks() {
    scan_art_maps();
    UnwindArg ua{0};
    _Unwind_Backtrace(unwind_cb, &ua);
    if (!g_callbacks) scan_stack_for_callbacks();
}

// ---------------------------------------------------------------------------
// Zygisk context and module loading
// ---------------------------------------------------------------------------
static int (*g_old_fork)(void);
static int (*g_old_dlclose)(void *);
static char *(*g_old_strdup)(const char *);

struct ZygiskContext;
static ZygiskContext *g_ctx_ptr = nullptr;

struct ZygiskContext {
    JNIEnv *env;
    AppSpecializeArgs_v5 *app;
    ServerSpecializeArgs_v1 *server;
    bool is_server;
    jint pid;
    unsigned char *baseline;
    int max_fd;
    int exempt_fds[MAX_EXEMPT_FDS];
    int exempt_n;
    bool sanitized;

    ZygiskContext(JNIEnv *env_, AppSpecializeArgs_v5 *app_)
        : env(env_), app(app_), server(nullptr), is_server(false), pid(-1), baseline(nullptr),
          max_fd(0), exempt_n(0), sanitized(false) {
        g_ctx_ptr = this;
    }
    ZygiskContext(JNIEnv *env_, ServerSpecializeArgs_v1 *server_)
        : env(env_), app(nullptr), server(server_), is_server(true), pid(-1), baseline(nullptr),
          max_fd(0), exempt_n(0), sanitized(false) {
        g_ctx_ptr = this;
    }
    ~ZygiskContext() {
        g_ctx_ptr = nullptr;
        if (baseline) {
            free(baseline);
            baseline = nullptr;
        }
    }

    void add_exempt_fd(int fd) {
        if (fd < 0) return;
        for (int i = 0; i < exempt_n; i++) {
            if (exempt_fds[i] == fd) return;
        }
        if (exempt_n < MAX_EXEMPT_FDS) exempt_fds[exempt_n++] = fd;
    }

    void signal_block(bool block);
    void capture_baseline_fds();
    void load_modules();
    void run_pre_modules();
    void run_post_modules();
    void sanitize_fds();
    void pre_app();
    void post_app();
    void pre_server();
    void post_server();
};

static int fork_hook() {
    if (g_ctx_ptr && g_ctx_ptr->pid >= 0) return g_ctx_ptr->pid;
    if (g_old_fork) return g_old_fork();
    return -1;
}

void ZygiskContext::signal_block(bool block) {
    sigset_t set;
    sigemptyset(&set);
    sigaddset(&set, SIGCHLD);
    sigprocmask(block ? SIG_BLOCK : SIG_UNBLOCK, &set, nullptr);
}

void ZygiskContext::capture_baseline_fds() {
    struct rlimit rl;
    max_fd = 4096;
    if (getrlimit(RLIMIT_NOFILE, &rl) == 0) {
        if (rl.rlim_max > 0 && rl.rlim_max <= 65536) max_fd = (int)rl.rlim_max;
        else if (rl.rlim_max > 65536) max_fd = 65536;
    }
    baseline = (unsigned char *)calloc((size_t)max_fd, 1);
    if (!baseline) return;
    DIR *d = opendir("/proc/self/fd");
    if (!d) return;
    int dfd = dirfd(d);
    struct dirent *e;
    while ((e = readdir(d)) != nullptr) {
        char *end = nullptr;
        long fd = strtol(e->d_name, &end, 10);
        if (!end || *end != '\0') continue;
        if (fd <= 2 || fd == dfd || fd >= max_fd) continue;
        baseline[fd] = 1;
    }
    closedir(d);
}

static bool file_exists(const char *path) {
    return access(path, F_OK) == 0;
}

static int cmp_names(const void *a, const void *b) {
    return strcmp((const char *)a, (const char *)b);
}

static void write_unloaded_marker(const char *dirpath, const char *reason) {
    char path[320];
    snprintf(path, sizeof(path), "%s/zygisk/unloaded", dirpath);
    int fd = open(path, O_WRONLY | O_CREAT | O_CLOEXEC, 0644);
    if (fd >= 0) {
        if (reason) {
            ssize_t r = write(fd, reason, strlen(reason));
            (void)r;
        }
        close(fd);
    }
}

static void *dlopen_module_file(int fd, const char *path) {
    android_dlextinfo info;
    memset(&info, 0, sizeof(info));
    info.flags = ANDROID_DLEXT_USE_LIBRARY_FD;
    info.library_fd = fd;
    void *h = android_dlopen_ext("/jit-cache", RTLD_LAZY, &info);
    if (!h) {
        h = dlopen(path, RTLD_LAZY);
    }
    return h;
}

static bool register_module_impl(ApiTable *table, long *module);

static void reset_api_table(ApiTable *t) {
    memset(t, 0, sizeof(*t));
}

static void load_module_from_dir(const char *name) {
    if (g_module_count >= MAX_MODULES) return;
    char dirpath[256];
    snprintf(dirpath, sizeof(dirpath), MODULE_DIR "/%s", name);
    char flag[300];
    snprintf(flag, sizeof(flag), "%s/disable", dirpath);
    if (file_exists(flag)) return;
    snprintf(flag, sizeof(flag), "%s/remove", dirpath);
    if (file_exists(flag)) return;
    char libpath[320];
    snprintf(libpath, sizeof(libpath), "%s/zygisk/%s.so", dirpath, ZYGISK_ABI);
    int fd = open(libpath, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return;
    int dirfd = open(dirpath, O_RDONLY | O_DIRECTORY | O_CLOEXEC);
    void *h = dlopen_module_file(fd, libpath);
    close(fd);
    if (!h) {
        LOGE("module %s: dlopen failed: %s", name, dlerror());
        write_unloaded_marker(dirpath, "dlopen failed");
        if (dirfd >= 0) close(dirfd);
        return;
    }
    void (*entry)(void *, JNIEnv *) = nullptr;
    *(void **)&entry = dlsym(h, "zygisk_module_entry");
    if (!entry) {
        LOGE("module %s: missing zygisk_module_entry", name);
        write_unloaded_marker(dirpath, "missing entry");
        dlclose(h);
        if (dirfd >= 0) close(dirfd);
        return;
    }
    void (*companion)(int) = nullptr;
    *(void **)&companion = dlsym(h, "zygisk_companion_entry");

    ZygiskModule *m = &g_modules[g_module_count];
    memset(m, 0, sizeof(*m));
    m->id = g_module_count;
    strncpy(m->name, name, sizeof(m->name) - 1);
    strncpy(m->dirpath, dirpath, sizeof(m->dirpath) - 1);
    m->handle = h;
    m->entry = entry;
    m->companion = companion;
    m->dirfd = dirfd;
    m->companion_client_fd = -1;
    reset_api_table(&m->api);
    m->api.impl = m;
    m->api.registerModule = register_module_impl;

    entry(&m->api, g_ctx_ptr ? g_ctx_ptr->env : nullptr);

    bool ok = m->mod_api_version != nullptr && m->abi != nullptr && m->abi->impl &&
              m->abi->preAppSpecialize && m->abi->postAppSpecialize &&
              m->abi->preServerSpecialize && m->abi->postServerSpecialize;
    if (!ok) {
        LOGE("module %s: invalid module_abi", name);
        write_unloaded_marker(dirpath, "invalid abi");
        dlclose(h);
        if (dirfd >= 0) close(dirfd);
        return;
    }
    m->valid = true;
    g_module_count++;
    snprintf(flag, sizeof(flag), "%s/zygisk/unloaded", dirpath);
    unlink(flag);
    LOGI("module %s loaded (abi v%ld)", name, *m->mod_api_version);
}

void ZygiskContext::load_modules() {
    g_module_count = 0;
    if (file_exists("/data/adb/zmod/safe")) {
        LOGI("zmod safe mode is on, skipping zygisk modules");
        return;
    }
    DIR *d = opendir(MODULE_DIR);
    if (!d) return;
    char names[MAX_MODULES][64];
    int n = 0;
    struct dirent *e;
    while ((e = readdir(d)) != nullptr && n < MAX_MODULES) {
        if (e->d_name[0] == '.') continue;
        if (e->d_type == DT_UNKNOWN) {
            char path[320];
            snprintf(path, sizeof(path), MODULE_DIR "/%s", e->d_name);
            struct stat st;
            if (stat(path, &st) != 0 || !S_ISDIR(st.st_mode)) continue;
        } else if (e->d_type != DT_DIR) {
            continue;
        }
        strncpy(names[n], e->d_name, sizeof(names[n]) - 1);
        names[n][sizeof(names[n]) - 1] = 0;
        n++;
    }
    closedir(d);
    qsort(names, (size_t)n, sizeof(names[0]), cmp_names);
    for (int i = 0; i < n; i++) load_module_from_dir(names[i]);
}

void ZygiskContext::run_pre_modules() {
    if (!g_ctx_ptr) return;
    for (int i = 0; i < g_module_count; i++) {
        ZygiskModule *m = &g_modules[i];
        if (!m->valid || !m->abi) continue;
        long ver = *m->mod_api_version;
        if (!is_server) {
            if (ver <= 2) {
                AppSpecializeArgs_v1 a1(app);
                m->abi->preAppSpecialize(m->abi->impl, &a1);
            } else {
                m->abi->preAppSpecialize(m->abi->impl, app);
            }
        } else {
            m->abi->preServerSpecialize(m->abi->impl, server);
        }
    }
}

void ZygiskContext::run_post_modules() {
    for (int i = 0; i < g_module_count; i++) {
        ZygiskModule *m = &g_modules[i];
        if (!m->valid || !m->abi) continue;
        long ver = *m->mod_api_version;
        if (!is_server) {
            if (ver <= 2) {
                AppSpecializeArgs_v1 a1(app);
                m->abi->postAppSpecialize(m->abi->impl, &a1);
            } else {
                m->abi->postAppSpecialize(m->abi->impl, app);
            }
        } else {
            m->abi->postServerSpecialize(m->abi->impl, server);
        }
        if (m->unload) {
            dlclose(m->handle);
            m->valid = false;
        }
    }
}

void ZygiskContext::sanitize_fds() {
    if (sanitized) return;
    sanitized = true;
    // Drop exempt fds that the module already closed.
    {
        int w = 0;
        for (int i = 0; i < exempt_n; i++) {
            int fd = exempt_fds[i];
            if (fd >= 0 && fcntl(fd, F_GETFD) != -1) exempt_fds[w++] = fd;
        }
        exempt_n = w;
    }
    unsigned char *keep = nullptr;
    if (baseline) {
        keep = baseline;
    } else if (max_fd > 0) {
        keep = (unsigned char *)calloc((size_t)max_fd, 1);
        if (keep) baseline = keep;
    }
    if (keep) {
        for (int i = 0; i < exempt_n; i++) {
            int fd = exempt_fds[i];
            if (fd >= 0 && fd < max_fd) keep[fd] = 1;
        }
    }
    // Also keep entries already present in fds_to_ignore, and append exempt fds.
    if (app && app->fds_to_ignore && env) {
        jintArray old = *app->fds_to_ignore;
        int old_len = 0;
        jint *old_vals = nullptr;
        if (old) {
            old_len = env->GetArrayLength(old);
            if (old_len > 0) {
                old_vals = (jint *)malloc(sizeof(jint) * (size_t)old_len);
                if (old_vals) {
                    env->GetIntArrayRegion(old, 0, old_len, old_vals);
                    if (env->ExceptionCheck()) env->ExceptionClear();
                }
            }
        }
        if (exempt_n > 0) {
            jintArray arr = env->NewIntArray(old_len + exempt_n);
            if (env->ExceptionCheck()) env->ExceptionClear();
            if (arr) {
                if (old_len > 0 && old_vals) {
                    env->SetIntArrayRegion(arr, 0, old_len, old_vals);
                }
                jint vals[MAX_EXEMPT_FDS];
                for (int i = 0; i < exempt_n; i++) vals[i] = exempt_fds[i];
                env->SetIntArrayRegion(arr, old_len, exempt_n, vals);
                if (env->ExceptionCheck()) env->ExceptionClear();
                *app->fds_to_ignore = arr;
            }
        }
        if (old_vals) {
            for (int i = 0; i < old_len; i++) {
                int fd = old_vals[i];
                if (keep && fd >= 0 && fd < max_fd) keep[fd] = 1;
            }
            free(old_vals);
        }
    }
    // Close internal module dirfds (module-facing dup'ed fds are exempted separately).
    for (int i = 0; i < g_module_count; i++) {
        if (g_modules[i].dirfd >= 0) {
            close(g_modules[i].dirfd);
            g_modules[i].dirfd = -1;
        }
    }
    // Close every fd that is not baseline/exempt, except stdio and the dirfd we use.
    DIR *d = opendir("/proc/self/fd");
    if (!d) return;
    int dfd = dirfd(d);
    struct dirent *e;
    while ((e = readdir(d)) != nullptr) {
        char *end = nullptr;
        long fd = strtol(e->d_name, &end, 10);
        if (!end || *end != '\0') continue;
        if (fd <= 2 || fd == dfd) continue;
        if (max_fd > 0 && fd < max_fd && keep && keep[fd]) continue;
        if (max_fd > 0 && fd >= max_fd) {
            // Out of tracked range: close to be safe.
        }
        close((int)fd);
    }
    closedir(d);
}

void ZygiskContext::pre_app() {
    signal_block(true);
    if (!g_old_fork) return;
    pid = g_old_fork();
    if (pid == 0) {
        capture_baseline_fds();
        load_modules();
        run_pre_modules();
        sanitize_fds();
    }
}

void ZygiskContext::post_app() {
    if (pid == 0) {
        run_post_modules();
    }
    signal_block(false);
}

void ZygiskContext::pre_server() {
    signal_block(true);
    if (!g_old_fork) return;
    pid = g_old_fork();
    if (pid == 0) {
        capture_baseline_fds();
        load_modules();
        run_pre_modules();
        sanitize_fds();
    }
}

void ZygiskContext::post_server() {
    if (pid == 0) {
        run_post_modules();
    }
    signal_block(false);
}

// ---------------------------------------------------------------------------
// Module API implementations
// ---------------------------------------------------------------------------
static bool api_exempt_fd(int fd) {
    if (fd < 0) return false;
    if (g_ctx_ptr) {
        g_ctx_ptr->add_exempt_fd(fd);
    }
    return true;
}

static int api_connect_companion(void *impl) {
    ZygiskModule *m = (ZygiskModule *)impl;
    if (!m || !m->companion) return -1;
    if (getuid() != 0) {
        if (m->companion_client_fd >= 0 &&
            fcntl(m->companion_client_fd, F_GETFD) < 0) {
            m->companion_client_fd = -1;  // 模块已关闭缓存 fd，号码可能被复用
        }
        if (m->companion_client_fd >= 0) {
            int fd = dup(m->companion_client_fd);
            return fd;
        }
        return -1;
    }
    int sv[2];
    if (socketpair(AF_UNIX, SOCK_STREAM, 0, sv) != 0) return -1;
    pid_t pid = fork();
    if (pid == 0) {
        close(sv[0]);
        g_ctx_ptr = nullptr;
        prctl(PR_SET_NAME, "zygisk-comp", 0, 0, 0);
        m->companion(sv[1]);
        close(sv[1]);
        _exit(0);
    }
    if (pid < 0) {
        close(sv[0]);
        close(sv[1]);
        return -1;
    }
    close(sv[1]);
    if (m->companion_client_fd < 0) m->companion_client_fd = sv[0];
    if (g_ctx_ptr) g_ctx_ptr->add_exempt_fd(sv[0]);
    return sv[0];
}

static int api_get_module_dir(void *impl) {
    ZygiskModule *m = (ZygiskModule *)impl;
    if (!m || m->dirfd < 0) return -1;
    int fd = dup(m->dirfd);
    if (fd >= 0 && g_ctx_ptr) g_ctx_ptr->add_exempt_fd(fd);
    return fd;
}

static uint32_t api_get_flags(void *impl) {
    (void)impl;
    return 0;
}

static void api_set_option(void *impl, int opt) {
    ZygiskModule *m = (ZygiskModule *)impl;
    if (!m) return;
    if (opt == 1) m->unload = true;  // DLCLOSE_MODULE_LIBRARY
}

struct FoundMethods {
    JNINativeMethod *old_methods;
    uint32_t count;
};

static uint32_t fetch_native_methods(JNIEnv *env, jclass clazz, JNINativeMethod **out) {
    *out = nullptr;
    if (!g_callbacks) return 0;
    uint32_t count = g_callbacks->getNativeMethodCount(env, clazz);
    if (count == 0 || count > 256) return 0;
    JNINativeMethod *arr = (JNINativeMethod *)calloc(count, sizeof(JNINativeMethod));
    if (!arr) return 0;
    uint32_t got = g_callbacks->getNativeMethods(env, clazz, arr, count);
    if (got == 0) {
        free(arr);
        return 0;
    }
    *out = arr;
    return got;
}

static void api_hook_jni_native_methods(JNIEnv *env, const char *className,
                                        JNINativeMethod *methods, int numMethods) {
    if (!env || !className || !methods || numMethods <= 0) return;
    jclass clazz = env->FindClass(className);
    if (!clazz) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        for (int i = 0; i < numMethods; i++) methods[i].fnPtr = nullptr;
        return;
    }
    JNINativeMethod *old_methods = nullptr;
    uint32_t old_count = fetch_native_methods(env, clazz, &old_methods);

    bool *registered = (bool *)calloc((size_t)numMethods, sizeof(bool));
    void **new_ptrs = (void **)calloc((size_t)numMethods, sizeof(void *));
    for (int i = 0; i < numMethods; i++) {
        if (!methods[i].name || !methods[i].signature || !methods[i].fnPtr) {
            methods[i].fnPtr = nullptr;
            continue;
        }
        new_ptrs[i] = methods[i].fnPtr;
        JNINativeMethod m = methods[i];
        if (env->RegisterNatives(clazz, &m, 1) == JNI_OK && !env->ExceptionCheck()) {
            registered[i] = true;
        } else {
            if (env->ExceptionCheck()) env->ExceptionClear();
            methods[i].fnPtr = nullptr;
        }
    }
    JNINativeMethod *new_methods = nullptr;
    uint32_t new_count = fetch_native_methods(env, clazz, &new_methods);
    for (int i = 0; i < numMethods; i++) {
        if (!registered[i] || !methods[i].fnPtr) continue;
        void *orig = nullptr;
        bool found = false;
        for (uint32_t j = 0; j < new_count; j++) {
            if (new_methods[j].fnPtr == new_ptrs[i]) {
                for (uint32_t k = 0; k < old_count; k++) {
                    if (old_methods[k].name && new_methods[j].name &&
                        old_methods[k].signature && new_methods[j].signature &&
                        strcmp(old_methods[k].name, new_methods[j].name) == 0 &&
                        strcmp(old_methods[k].signature, new_methods[j].signature) == 0) {
                        orig = old_methods[k].fnPtr;
                        found = true;
                        break;
                    }
                }
                break;
            }
        }
        methods[i].fnPtr = found ? orig : nullptr;
        if (!found) {
            LOGW("hookJniNativeMethods: original for %s not found", methods[i].name ? methods[i].name : "?");
        }
    }
    if (new_methods) free(new_methods);
    if (old_methods) free(old_methods);
    free(registered);
    free(new_ptrs);
}

static bool register_module_impl(ApiTable *table, long *module) {
    if (!table || !table->impl || !module) return false;
    ZygiskModule *m = (ZygiskModule *)table->impl;
    long ver = *module;
    if (ver < 1 || ver > ZYGISK_API_VERSION) return false;
    m->mod_api_version = (long *)module;
    m->abi = (module_abi_v1 *)module;
    if (ver >= 4) {
        table->u.v4.hookJniNativeMethods = api_hook_jni_native_methods;
        table->u.v4.pltHookRegister = api_plt_hook_register_v4;
        table->u.v4.exemptFd = api_exempt_fd;
        table->u.v4.pltHookCommit = api_plt_hook_commit;
        table->u.v4.connectCompanion = api_connect_companion;
        table->u.v4.setOption = api_set_option;
        table->u.v4.getModuleDir = api_get_module_dir;
        table->u.v4.getFlags = api_get_flags;
    } else {
        table->u.v2.hookJniNativeMethods = api_hook_jni_native_methods;
        table->u.v2.pltHookRegister = api_plt_hook_register_v1;
        table->u.v2.pltHookExclude = api_plt_hook_exclude;
        table->u.v2.pltHookCommit = api_plt_hook_commit;
        table->u.v2.connectCompanion = api_connect_companion;
        table->u.v2.setOption = api_set_option;
        if (ver >= 2) {
            table->u.v2.getModuleDir = api_get_module_dir;
            table->u.v2.getFlags = api_get_flags;
        }
    }
    return true;
}

// ---------------------------------------------------------------------------
// Zygote JNI hooks (Android 8.1 API 27)
// ---------------------------------------------------------------------------
typedef jint (*fork_app_fn_t)(JNIEnv *, jclass, jint, jint, jintArray, jint, jobjectArray, jint,
                              jstring, jstring, jintArray, jintArray, jstring, jstring);
typedef jint (*fork_server_fn_t)(JNIEnv *, jclass, jint, jint, jintArray, jint, jobjectArray,
                                 jlong, jlong);

static fork_app_fn_t g_old_fork_app;
static fork_server_fn_t g_old_fork_server;

static jint zygisk_fork_and_specialize(JNIEnv *env, jclass clazz, jint uid, jint gid,
                                       jintArray gids, jint debug_flags, jobjectArray rlimits,
                                       jint mount_external, jstring se_info, jstring se_name,
                                       jintArray fdsToClose, jintArray fdsToIgnore,
                                       jstring instructionSet, jstring appDataDir) {
    AppSpecializeArgs_v5 args(uid, gid, gids, debug_flags, rlimits, mount_external, se_info,
                              se_name, instructionSet, appDataDir);
    args.fds_to_ignore = &fdsToIgnore;
    ZygiskContext ctx(env, &args);
    ctx.pre_app();
    jint ret = -1;
    if (g_old_fork_app) {
        ret = g_old_fork_app(env, clazz, uid, gid, gids, debug_flags, rlimits, mount_external,
                             se_info, se_name, fdsToClose, fdsToIgnore, instructionSet,
                             appDataDir);
    }
    ctx.post_app();
    return ret;
}

static jint zygisk_fork_system_server(JNIEnv *env, jclass clazz, jint uid, jint gid,
                                      jintArray gids, jint debug_flags, jobjectArray rlimits,
                                      jlong permittedCapabilities, jlong effectiveCapabilities) {
    ServerSpecializeArgs_v1 args(uid, gid, gids, debug_flags, permittedCapabilities,
                                 effectiveCapabilities);
    ZygiskContext ctx(env, &args);
    ctx.pre_server();
    jint ret = -1;
    if (g_old_fork_server) {
        ret = g_old_fork_server(env, clazz, uid, gid, gids, debug_flags, rlimits,
                                permittedCapabilities, effectiveCapabilities);
    }
    ctx.post_server();
    return ret;
}

typedef jint (*get_vms_fn)(JavaVM **, jsize, jsize *);

static get_vms_fn resolve_get_vms() {
    get_vms_fn fn = (get_vms_fn)dlsym(RTLD_DEFAULT, "JNI_GetCreatedJavaVMs");
    if (fn) return fn;
    void *h = dlopen("libnativehelper.so", RTLD_LAZY);
    if (h) {
        fn = (get_vms_fn)dlsym(h, "JNI_GetCreatedJavaVMs");
        if (fn) return fn;
    }
    struct FindArt {
        char path[256];
        int found;
    } a = {"", 0};
    struct Cb {
        static int cb(struct dl_phdr_info *info, size_t, void *data) {
            FindArt *fa = (FindArt *)data;
            const char *n = info->dlpi_name;
            if (!n) return 0;
            size_t ln = strlen(n);
            if (ln >= 10 && strcmp(n + ln - 10, "/libart.so") == 0) {
                strncpy(fa->path, n, sizeof(fa->path) - 1);
                fa->found = 1;
                return 1;
            }
            return 0;
        }
    };
    dl_iterate_phdr(Cb::cb, &a);
    if (a.found) {
        h = dlopen(a.path, RTLD_LAZY);
        if (h) fn = (get_vms_fn)dlsym(h, "JNI_GetCreatedJavaVMs");
    }
    return fn;
}

static bool g_jni_hooks_installed;

static void install_zygote_jni_hooks() {
    if (g_jni_hooks_installed) return;
    if (!g_callbacks) {
        LOGE("no NativeBridgeRuntimeCallbacks, cannot hook Zygote");
        return;
    }
    get_vms_fn get_vms = resolve_get_vms();
    if (!get_vms) {
        LOGE("JNI_GetCreatedJavaVMs not found");
        return;
    }
    JavaVM *vm = nullptr;
    jsize num = 0;
    if (get_vms(&vm, 1, &num) != JNI_OK || !vm) return;
    JNIEnv *env = nullptr;
    if (vm->GetEnv((void **)&env, JNI_VERSION_1_6) != JNI_OK || !env) return;
    bool frame = env->PushLocalFrame(64) == JNI_OK;
    jclass clazz = env->FindClass("com/android/internal/os/Zygote");
    if (!clazz) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (frame) env->PopLocalFrame(nullptr);
        return;
    }
    JNINativeMethod *methods = nullptr;
    uint32_t count = fetch_native_methods(env, clazz, &methods);
    for (uint32_t i = 0; i < count; i++) {
        if (methods[i].name && strcmp(methods[i].name, "nativeForkAndSpecialize") == 0) {
            g_old_fork_app = (fork_app_fn_t)methods[i].fnPtr;
        } else if (methods[i].name && strcmp(methods[i].name, "nativeForkSystemServer") == 0) {
            g_old_fork_server = (fork_server_fn_t)methods[i].fnPtr;
        }
    }
    if (methods) free(methods);
    if (!g_old_fork_app || !g_old_fork_server) {
        LOGE("Zygote native methods not found app=%p server=%p", (void *)g_old_fork_app,
             (void *)g_old_fork_server);
        if (frame) env->PopLocalFrame(nullptr);
        return;
    }
    jint r1 = JNI_ERR, r2 = JNI_ERR;
    {
        JNINativeMethod m = {
            (char *)"nativeForkAndSpecialize",
            (char *)"(II[II[[IILjava/lang/String;Ljava/lang/String;[I[ILjava/lang/String;Ljava/lang/String;)I",
            (void *)zygisk_fork_and_specialize,
        };
        r1 = env->RegisterNatives(clazz, &m, 1);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }
    {
        JNINativeMethod m = {
            (char *)"nativeForkSystemServer",
            (char *)"(II[II[[IJJ)I",
            (void *)zygisk_fork_system_server,
        };
        r2 = env->RegisterNatives(clazz, &m, 1);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }
    if (r1 == JNI_OK && r2 == JNI_OK) {
        g_jni_hooks_installed = true;
        LOGI("Zygote JNI hooks installed");
    } else {
        LOGE("RegisterNatives failed r1=%d r2=%d", r1, r2);
    }
    if (frame) env->PopLocalFrame(nullptr);
}

// ---------------------------------------------------------------------------
// Bootstrap hooks
// ---------------------------------------------------------------------------
static int g_dlclose_seen;

static int hook_dlclose(void *handle) {
    (void)handle;
    if (!g_dlclose_seen) {
        g_dlclose_seen = 1;
        capture_callbacks();
        LOGI("native bridge loaded, callbacks=%p", (void *)g_callbacks);
        return 0;  // keep ourselves mapped
    }
    return 0;
}

static bool g_in_strdup_hook;

static char *hook_strdup(const char *s) {
    if (s && !g_in_strdup_hook && !g_jni_hooks_installed &&
        strstr(s, "com.android.internal.os.ZygoteInit")) {
        g_in_strdup_hook = true;
        install_zygote_jni_hooks();
        g_in_strdup_hook = false;
    }
    return g_old_strdup ? g_old_strdup(s) : nullptr;
}

static void install_bootstrap_hooks() {
    static bool installed;
    if (installed) return;
    installed = true;
    void *p_dlclose = nullptr;
    void *p_fork = nullptr;
    void *p_strdup = nullptr;
    int n1 = patch_symbol_by_libname("libnativebridge.so", "dlclose", (void *)hook_dlclose, &p_dlclose);
    int n2 = patch_symbol_by_libname("libandroid_runtime.so", "fork", (void *)fork_hook, &p_fork);
    int n3 = patch_symbol_by_libname("libandroid_runtime.so", "strdup", (void *)hook_strdup, &p_strdup);
    if (p_dlclose) g_old_dlclose = (int (*)(void *))p_dlclose;
    if (p_fork) g_old_fork = (int (*)(void))p_fork;
    if (p_strdup) g_old_strdup = (char *(*)(const char *))p_strdup;
    LOGI("hooks: dlclose=%d fork=%d strdup=%d", n1, n2, n3);
}

// ---------------------------------------------------------------------------
// NativeBridgeItf
// ---------------------------------------------------------------------------
struct NativeBridgeCallbacks {
    uint32_t version;
    void *padding[5];
    bool (*isCompatibleWith)(uint32_t);
};

static bool nb_is_compatible(uint32_t version) {
    (void)version;
    install_bootstrap_hooks();
    return false;
}

__attribute__((visibility("default"))) NativeBridgeCallbacks NativeBridgeItf = {
    2, {nullptr, nullptr, nullptr, nullptr, nullptr}, nb_is_compatible,
};
