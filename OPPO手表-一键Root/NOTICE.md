# 来源与署名

本目录整体并入自开源项目 [lokkl-LZY/oppowatch2-root](https://github.com/lokkl-LZY/oppowatch2-root)（Apache License 2.0，LICENSE 见本目录），于 2027-01-01 并入本仓库，补齐 ShellRoot 的前置步骤：从原厂固件获取 adb root。

- 原项目面向 **OW20W1**（46mm，固件 A.89 / A.92）；本仓库其余子项目在 **OW20W2** 上开发。两型号内核链路是否完全一致未经本仓库验证，刷写前请自行确认固件版本与镜像匹配，风险自负。
- 原理：PC 端驱动载体 App 的 fastrpc 漏洞链反复触发，命中 uid=0 后自动刷入 v7 boot（永久 adb root + 无线 adb + 开机 Permissive）与 TWRP v8 recovery。
- 拿到 adb root 后，后续常驻 su 见 `../OPPO手表-系统维护/su-daemon/`（ShellRoot）。
- 镜像与二进制文件（boot/TWRP/recovery 镜像、ea0.apk、magiskpolicy_arm32、zzq1）发布在 Release：https://github.com/Ruyi0623/OPPOWATCH2/releases/tag/onekey-root-v8 ，下载后放回本目录即可按 README 使用。原厂 recovery 附件名中中文被 GitHub 替换为 `.`。
