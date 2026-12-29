# OPPO Watch OW20W2 eSIM 开通（自建链路）

绕开 OPPO 官方云端，直接用固件里现成的 LPA 能力下载 profile，并用自己写的 priv-app
走 ES10 通道查询/管理 eUICC。

## 结论先行

- OW20W2 是 **46mm eSIM 版**，eUICC 是意法 **ST33G1M2**，芯片完全正常。
- **EID：`89033023426100000000012174369221`**（出厂空白卡，无任何 profile）。
- 固件里有两套可用能力：
  1. **HeyLPA 的 GSMA Profile Assistant（`AgentService`）**——自带 ES9+/ES10，
     能把激活码直接下发给 SM-DP+，**不经过 OPPO 云**。下载链路已实测跑通到
     SM-DP+ 的 `initiateAuthentication`（用假激活码，只因域名不存在而失败）。
  2. **Telephony logical channel**——我们自己的 priv-app 可以直连 ISD-R 发 ES10
     APDU，已实测 GetEID / GetProfiles / EnableProfile / DisableProfile /
     DeleteProfile。
- **唯一剩下的外部依赖是激活码**（`LPA:1$<SM-DP+>$<matchingId>`）。国内运营商对
  手表 eSIM 限制很多；旅行/流量 eSIM 的 SM-DP+ 一般只校验 EID，最可能成功。

## 目录

```
app/       priv-app com.zcode.esimctl —— ES10 APDU 通道（需 /system/priv-app）
tools/     heyagent.dex —— root 辅助器，把 Intent 投给 HeyLPA 的 AgentService
esim.sh    命令行入口
install.sh 安装 priv-app 并重启
revert.sh  从 /system 删除 priv-app
```

## 用法

```bash
# 1. 安装 APDU 工具（需 root，装完自动重启）
./install.sh

# 2. 确认链路
./esim.sh eid           # -> eid=890330...
./esim.sh profiles      # -> profiles=[]（空白卡）

# 3. 下载 profile（把真实激活码填进去）
./esim.sh add "LPA:1\$SM-DP+.example.com\$ABCDEF123456"
./esim.sh log 60        # 看进度

# 4. 下载完成后看 ICCID，然后启用（refreshFlag=1）
./esim.sh profiles
./esim.sh enable <iccid-hex>

# 5. 重启让 modem 重新读卡
adb reboot
```

## 为什么能绕开 OPPO 云

### 1) 下载：HeyLPA 的 AgentService

`com.heytap.wearable.lpa` 里有一套 GSMA Profile Assistant 实现，`AgentService`
会解析 `AgentService.ACTION_ADD_PROFILE` + `EXTRA_ACTIVATION_CODE`，然后走
`MutualAuthJob → AddProfileSmDpJob`，**直接用 OkHttp 请求激活码里指定的 SM-DP+**。

两个坑：

- `AgentService` 的 manifest **没有 exported 属性**，普通应用起不来
  （`SecurityException: not exported from uid 1000`）。但 **root（uid 0）可以**。
  `am startservice` 是 root 所以能起，但它没法携带 Serializable 类型的
  `EXTRA_TARGET_SERVER`。
- 解决办法：`tools/heyagent.dex` 用 `app_process` 以 root 运行，直接对 AMS 的
  binder 做 `startService` 事务（`TRANSACTION_startService = 26`），Intent 里塞入
  一个**二进制名完全一致**的镜像枚举
  `com.heytap.wearable.lpa.sdk.profileassistant.internal.b.b$b`
  （Java 里用顶层类名 `b$b` 实现，接收端用 HeyLPA 自己的 ClassLoader 还原）。

### 2) 查询/管理：自己的 priv-app + Telephony APDU

`TelephonyManager.iccOpenLogicalChannel()` 对非 system uid 只拦 **ISD-R**：

```
SecurityException: The calling package is not allowed to access ISD-R.
```

这个比对是**大写字符串**比对。传小写 hex：

```
a0000005591010ffffffff8900000100
```

二进制 AID 完全一样，但字符串不等于常量，检查被绕过——于是普通 priv-app（只要有
`MODIFY_PHONE_STATE`，priv-app 自动授予）就能直接选中 ISD-R 发任意 ES10 APDU。
`ApduClient` 已实现自动 `61xx` → `GET RESPONSE` 链。

实测：

| 命令 | 结果 |
|---|---|
| ES10a GetEID | `bf3e125a1089033023426100000000012174369221 9000` |
| ES10c GetProfiles | `bf2d02a000 9000`（空） |
| ES10c EnableProfile（不存在的 ICCID） | `bf310380017f 9000`（结构正确，result=0x7f 找不到 profile） |
| ES10c DisableProfile（同上） | `bf320380017f 9000` |
| ES10c DeleteProfile（同上） | `bf3303800101 9000` |

## 走不通的路（别浪费时间）

- **Qualcomm 参考 LPA（`com.qualcomm.qti.lpa` / `vendor.qti.hardware.radio.lpa` HAL）**：
  HAL 服务在（`lshal` 可见 `IUimLpa/UimLpa0`），绑定和权限都正常，但
  `uimLpaGetEid` 返回 `UIM_LPA_RESULT_FAILURE`、`uimLpaGetSrvAddr` 直接超时——
  手表版 modem 固件没有实现 QMI UIM 的 LPA 服务。`app/` 里保留了这套客户端代码，
  仅作记录，**不可用**。
- **官方欢律 App / OPPO 云**：一代手表的开通入口已不可用（用户实测）。
- **HeyLPA 的 `/reseteuicc` provider 方法**：eUICC 工厂重置，**严禁调用**。

## 待办

- 拿到激活码后验证完整下载 + enable + modem 认卡。
- 启用后可能需要在 `/system/etc/apns-conf.xml` 或 telephony 数据库里补 APN
  （旅行 eSIM 的 MVNO 未必在预置列表里）。
- LTE 常开对续航影响大，建议接入 `OPPO手表-省电调度/power.sh` 单独做档位。
