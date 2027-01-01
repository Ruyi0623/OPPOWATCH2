// Test Zygisk module for OW20W2 loader validation (v2: fd exemption + companion across specialization)
#include <stdio.h>
#include <android/log.h>
#include <fcntl.h>
#include <jni.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>
#include "zygisk.hpp"

#define LTAG "ZygiskSample"
#define SLOG(...) __android_log_print(ANDROID_LOG_INFO, LTAG, __VA_ARGS__)

static void companion_handler(int sock) {
    char c;
    while (read(sock, &c, 1) == 1) {
        const char reply[] = "pong\n";
        if (write(sock, reply, sizeof(reply) - 1) != (ssize_t)(sizeof(reply) - 1)) break;
    }
}

static int g_keep_sock = -1;
static int g_keep_dirfd = -1;
static int g_keep_filefd = -1;
static bool g_test_active = false;
static char g_proc_name[128];

class TestModule : public zygisk::ModuleBase {
public:
    void onLoad(zygisk::Api *api, JNIEnv *env) override {
        this->api = api;
        this->env = env;
        SLOG("onLoad pid=%d uid=%d", getpid(), getuid());
    }
    void preAppSpecialize(zygisk::AppSpecializeArgs *args) override {
        const char *name = args->nice_name ? env->GetStringUTFChars(args->nice_name, nullptr) : "(null)";
        SLOG("preApp uid=%d gid=%d name=%s", args->uid, args->gid, name ? name : "(null)");
        if (name && strcmp(name, "com.heytap.wearable.clock") == 0) {
            g_test_active = true;
            strncpy(g_proc_name, name, sizeof(g_proc_name) - 1);
            g_keep_dirfd = api->getModuleDir();
            g_keep_sock = api->connectCompanion();
            g_keep_filefd = open("/data/local/tmp/zygisk_fdtest", O_RDONLY | O_CLOEXEC);
            if (g_keep_filefd >= 0) api->exemptFd(g_keep_filefd);
            char buf[128];
            int n = snprintf(buf, sizeof(buf), "preApp test: dirfd=%d sock=%d filefd=%d\n",
                             g_keep_dirfd, g_keep_sock, g_keep_filefd);
            int fd = open("/data/local/tmp/zygisk_sample.log", O_WRONLY | O_CREAT | O_APPEND | O_CLOEXEC, 0666);
            if (fd >= 0) { ssize_t r = write(fd, buf, (size_t)n); (void)r; close(fd); }
        }
        if (name) env->ReleaseStringUTFChars(args->nice_name, name);
    }
    void postAppSpecialize(const zygisk::AppSpecializeArgs *args) override {
        SLOG("postApp uid=%d pid=%d", args->uid, getpid());
        if (!g_test_active) return;
        g_test_active = false;
        int ok_dir = -1, ok_sock = -1, ok_file = -1;
        if (g_keep_dirfd >= 0) {
            int fd = openat(g_keep_dirfd, "module.prop", O_RDONLY | O_CLOEXEC);
            if (fd >= 0) {
                char b[32] = {0};
                ssize_t r = read(fd, b, sizeof(b) - 1);
                if (r > 0 && strstr(b, "zygisk-test")) ok_dir = 1;
                close(fd);
            }
        }
        if (g_keep_sock >= 0) {
            char c = 'x', b[16] = {0};
            if (write(g_keep_sock, &c, 1) == 1) {
                ssize_t r = read(g_keep_sock, b, sizeof(b) - 1);
                if (r > 0 && strstr(b, "pong")) ok_sock = 1;
            }
            close(g_keep_sock);
        }
        if (g_keep_filefd >= 0) {
            char b[32] = {0};
            lseek(g_keep_filefd, 0, SEEK_SET);
            ssize_t r = read(g_keep_filefd, b, sizeof(b) - 1);
            if (r > 0 && strstr(b, "fdtest-ok")) ok_file = 1;
            close(g_keep_filefd);
        }
        SLOG("POST CHECK name=%s uid=%d dirfd=%d sock=%d filefd=%d (1=ok)",
             g_proc_name, getuid(), ok_dir, ok_sock, ok_file);
        char buf[256];
        int n = snprintf(buf, sizeof(buf), "POST CHECK name=%s uid=%d dirfd=%d sock=%d filefd=%d\n",
                         g_proc_name, getuid(), ok_dir, ok_sock, ok_file);
        int fd = open("/data/local/tmp/zygisk_post.log", O_WRONLY | O_CREAT | O_APPEND | O_CLOEXEC, 0666);
        if (fd >= 0) { ssize_t r = write(fd, buf, (size_t)n); (void)r; close(fd); }
    }
    void preServerSpecialize(zygisk::ServerSpecializeArgs *args) override {
        SLOG("preServer uid=%d gid=%d", args->uid, args->gid);
    }
    void postServerSpecialize(const zygisk::ServerSpecializeArgs *args) override {
        SLOG("postServer uid=%d pid=%d", args->uid, getpid());
    }
private:
    zygisk::Api *api;
    JNIEnv *env;
};

REGISTER_ZYGISK_MODULE(TestModule)
REGISTER_ZYGISK_COMPANION(companion_handler)
