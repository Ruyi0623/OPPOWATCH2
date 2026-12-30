# OPPO Watch 网页认证 WiFi 修复

设备：OPPO OW20W2（Android 8.1 / Wear OS 2），已 root（`adb root`），/system 可 remount 读写。

## 目录结构

```
OPPO手表-WiFi认证修复/
├── README.md              本说明
├── install.sh             一键安装（装进 /system/priv-app 并重启手表）
├── revert.sh              一键卸载并恢复系统设置
├── app/                   手表端应用（包名 com.zcode.captivebridge）
│   ├── AndroidManifest.xml
│   ├── build.sh           重新构建 APK
│   ├── debug.keystore     本地调试签名（不进仓库；重装必须用同一个）
│   ├── captive-bridge.apk 已构建、已安装到手表 /system
│   └── src/com/zcode/captivebridge/
└── tools/
    └── fake-portal/server.py   局域网假认证页，仅用于测试
```

## 问题根因

1. 手表连接需要网页认证的 WiFi 后，系统的 `NetworkMonitor` 探测到 HTTP 302/非 204，进入 OPPO 定制的 `NetworkMonitor$CheckThread`：
   - `WifiManager.disableNetwork()` + `disconnect()`，直接把网络永久禁用并断开；
   - 弹出的只是 `com.android.settings/.heytap.network.wifi.WifiErrorDialog`，不是认证页面。
   日志原话：`disconnect "478" beacuse this net need user vertify`。
2. 系统本应发送隐式 Intent `android.net.conn.CAPTIVE_PORTAL` 启动认证页，但：
   - 手表上没有任何应用处理该 Intent；
   - OPPO 浏览器里的 `com.wearable.browser/.module.web.ui.WifiLoginActivity` 只监听私有 action `com.wearable.browser.action.WIFI_LOGIN`，且必须由系统传入 `CaptivePortal` binder 才会显示。
3. **2026-11-22 补充：重启后失效的根因**。第一版靠 `BOOT_COMPLETED` 广播开机自启，但 OPPO 的电源管理会：
   - 把后台应用 `force-stop`（`dumpsys package` 里 `stopped=true`）；
   - stopped 状态的应用收不到任何广播（包括 BOOT_COMPLETED 和 CONNECTIVITY_CHANGE），
     events 日志里连我们包的 `am_broadcast_discard_app` 都没有，说明广播解析阶段就被过滤了。
   - 应用自身有 OPPO 定制的 appop `AUTO_START`（值 allow 也没用，广播照样不送达）。

## 解决方案

1. **关闭系统自带的 captive portal 检查**，避免它断网：

   ```
   adb shell settings put global captive_portal_mode 0
   ```

   该设置重启后仍保留。副作用：系统不会再自己判断"无网络"，由下面的应用负责探测。

2. **安装 `com.zcode.captivebridge` 为 persistent 系统应用**（`/system/priv-app/CaptiveBridge/`）：
   - manifest 加 `android:persistent="true"`；AMS 在开机 systemReady 时主动拉起
     persistent 系统应用的进程，进程死亡也会自动重启，不依赖任何广播；
   - `MainApplication.onCreate()` 直接拉起前台服务 `PortalService`（开机即生效）；
   - 前台服务监听 WiFi 网络变化；网络连上后用自己的 HTTP 探测判断是否是认证页：
     `http://conn1.oppomobile.com/generate_204`（及 gstatic/google.cn/114.114.114.114 兜底），
     返回非 204 即认为需要网页认证；
   - 打开全屏 WebView（`LoginActivity`，绑定该 WiFi 网络），加载探测 URL，
     门户会 302 到自己的登录页，用户直接在手表上登录；
   - 登录成功后探测返回 204，登录页自动关闭；
   - 同时保留 `BOOT_COMPLETED` / `CONNECTIVITY_CHANGE` 接收器和
     `android.net.conn.CAPTIVE_PORTAL` 桥接作为多一层保险（转为系统应用后广播也能送达了）。

   persistent 系统应用还有两个附带好处：ColorOS 的后台清理不碰系统应用；
   就算真被杀，AMS 也会自动重启 persistent 进程。

## 安装 / 更新

手表通过 USB 连接电脑后直接运行：

```
./install.sh
```

脚本会自动找 `adb`（也支持 `ADB=/path/to/adb ./install.sh`），需要 root（会自动 `adb root`），
然后：关闭系统门户检查 → 卸载 /data 旧版 → 拷贝 APK 到
`/system/priv-app/CaptiveBridge/`（权限/SELinux 上下文对齐其他 priv-app）→ 重启手表生效。

手动操作（如果脚本不可用）：

```
cd app && ./build.sh
adb uninstall com.zcode.captivebridge          # 移除旧的 /data 安装
adb shell mount -o remount,rw /system
adb shell mkdir -p /system/priv-app/CaptiveBridge
adb push captive-bridge.apk /system/priv-app/CaptiveBridge/CaptiveBridge.apk
adb shell chmod 644 /system/priv-app/CaptiveBridge/CaptiveBridge.apk
adb shell chown root:root /system/priv-app/CaptiveBridge /system/priv-app/CaptiveBridge/CaptiveBridge.apk
adb shell chcon u:object_r:system_file:s0 /system/priv-app/CaptiveBridge/CaptiveBridge.apk
adb reboot
```

APK 使用本地 keystore 签名（`KEYSTORE` 环境变量或 `app/debug.keystore`，不进仓库；缺失时 build.sh 生成新的并警告）。换签名需要先删掉
`/system/priv-app/CaptiveBridge/` 再重启，然后重新按上面步骤安装。

## 已验证（2026-11-22 重启测试）

- 重启后 AMS 自动拉起 persistent 进程（开机 ~24s，无广播参与）：
  `CaptiveBridge: app process created, starting portal service`；
- `PortalService` 前台运行（`isForeground=true`），`stopped=false`；
- `BOOT_COMPLETED` 这次也送达（系统应用不再被过滤），作为第二层保险；
- 开 WiFi 连上已保存的网络后探测链路工作：
  `probe http://conn1.oppomobile.com/generate_204 -> 204` / `network looks normal`；
- 弹登录页、提交后自动关闭此前已用假门户（`tools/fake-portal/server.py`）验证过。

## 注意事项

- 应用会保留一个低优先级前台通知（`WiFi 登录 / 自动检测需要网页认证的网络`）；
  现在是 persistent 系统应用，即使通知被清理、进程被杀也会自动重启。
- 手表正在充电时，OPPO 的充电动画是全屏系统窗口，可能盖住登录页；上滑即可看到。
- 认证页是在手表上直接输入的，需要该门户支持触屏/键盘操作（常规酒店、机场、公共 WiFi 都可以）。
- 固件 OTA 或恢复出厂会清掉 /system 里的应用，重新运行 `install.sh` 即可。
- 如果恢复原状，运行 `./revert.sh`，或手动：

  ```
  adb shell mount -o remount,rw /system
  adb shell rm -rf /system/priv-app/CaptiveBridge
  adb shell settings put global captive_portal_mode 1
  adb reboot
  ```

- `tools/fake-portal/` 仅用于模拟测试，可以删除。
