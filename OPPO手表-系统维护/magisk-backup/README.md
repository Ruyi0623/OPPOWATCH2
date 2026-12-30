# 分区镜像备份说明

分区镜像体积大且属于设备私有备份，**不再存放在本仓库中**
（`.gitignore` 已忽略 `OPPO手表-系统维护/*.img` 与本目录下的 `*.img`）。
镜像本体应放在私有备份或 GitHub Releases，仓库只保留校验值，
取回使用前先核对 SHA-256。

| 文件 | 大小 | SHA-256 | 说明 |
| --- | --- | --- | --- |
| `boot-orig.img` | 32MiB（33554432 字节） | `12fe2a3ea6d969cbfb081c7dd1a0d8a9779ed3f8ef80bb33c0a5d2e622dc25cb` | 原厂 boot 分区备份，仅作留档；这台表没有 fastboot，不要刷 Magisk/APatch/KernelSU |
| `../twrp-recovery-backup-20261209.img` | 64MiB（67108864 字节） | `f45fe4b1225b1f2d0f62cae6fe44d66d84db746b2696dd00625ddd74a52104b4` | 刷回官方 recovery 前从 recovery 分区 dd 出的 TWRP 镜像 |

注意：从当前仓库树删除不等于从 Git 历史删除，历史提交里仍有旧镜像
（以及旧的 debug.keystore）。是否用 `git filter-repo` 清理历史
（会改写提交历史、需通知协作者重新克隆）由维护者决定。
