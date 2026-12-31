# 比亚迪车机间接读取 BMS / 三电信息：GitHub 方案调研（2026-12-31）

目标车辆：比亚迪海鸥，DiLink `Di2.1H_4.0UI`，Android 9（SDK 28），MT6765，1280×720，USB ADB 已授权、无 root（`ro.debuggable=0`，无 `su`）。

## 结论摘要

| 优先级 | 方案 | 代表项目 | 能拿到的数据 | 对本车（Android 9 / DiLink 2.1）的适配判断 |
|---|---|---|---|---|
| ★★★ | `adb shell service call autoservice <tx> i32 <dev> i32 <fid>` | shihabal3amri/DiPlay；AndyShaman/BYDMate | SOC、续航、SoH、剩余电量 kWh、BMS 状态、充电枪状态、母线电压/电流、最高/最低单体电压（压差）、最高/最低电池温度、BMS 允许充/放电功率、绝缘电阻、前后电机/逆变器温度、电机转速/电流、累计电耗、总里程、12V 电压 | 机制可行（纯 shell 只读调用，绕过 App 签名校验）；但 DiLink 2.1 的 `autoservice` 与 fid 编号需实车探测，见 `probe_autoservice.ps1` |
| ★★☆ | `app_process`（shell 身份）反射 `android.hardware.bydauto.*` + `BydPermissionContext` 绕过客户端权限 | wheregoes/byd-dolphin-hacking；JErazo7/byd-apps；BYDMate helper | 与上表相同，且可转储固件自带的 `BYDAutoFeatureIds`/`BYDAutoConstants` 全量 fid 目录，解决“fid 按平台不同”的问题 | 已在海豚 DiLink 3 / Android 10 验证；本车 APK 已引用 `BYDAutoFeatureIds`、`BYDAutoVehicleDataDevice`、`BYDAutoPowerDevice`、`BYDAutoBodyworkDevice`，说明 SDK 存在；Android 9 待验证 |
| ★★☆ | `/sdcard/energydata/EC_database.db`（SQLite） | BYDMate `EnergyDataReader.kt` | 行程级能耗表 `EnergyConsumption`（起止时间、时长、里程、电耗 kWh），不是电芯级数据 | 只要文件可读即可 `adb pull`，无权限门槛；需先确认本车是否存在该目录 |
| ★★☆ | 直接安装 BYDMate / DiKa | AndyShaman/BYDMate；Harrison-Yuan/DiKa | 含 SoH、电芯电压、电芯温度、绝缘、电机/逆变器温度、BMS 限值等完整界面 | 要求 Android 10+、DiLink 3.0–5.1，未列出海鸥/DiLink 2.1，直接安装大概率不兼容；但代码是最佳参考 |
| ★☆☆ | OBD 诊断口 + 第三方适配器 | loryanstrant/BYD-PID-list；ABRP PID 配置 | 真正 BMS 级数据的最可靠来源（SOC/电压/电流/温度，部分车型支持单体电压） | 需要硬件；社区 PID 主要来自海豚/Atto 3，海鸥需逐条试 |

## 1. `service call autoservice`（首推，先验证）

- 来源：DiPlay `docs/BYD_NAVIGATION.md` 明确写明电池数据“由 adb shell 读取，因为 App 需要 BYD 签名”；BYDMate 的 `AutoserviceClient.kt` 同样用该方式。
- 事务码：`5` = 读整数（int），`7` = 读浮点（float，返回值为 IEEE754 位模式）；`6` 是写，**不要用**。
- 返回格式：`Result: Parcel(00000000 0000005b '...')`，第二个 8 位十六进制数即返回值；`-10013`、`65535` 等为哨兵值（字段在该固件不存在）。
- 协议选择：先 `getprop ro.car.protocol`，`CAN` 与 `CANFD` 的 fid 不同（DiPlay 文档）。
- 已验证机型：DiLink 3.0（Android 10）、DiLink 5.x（Android 12/13）；`CAN` 协议实测返回 SOC 51%、续航 36 km、充电状态 1。

常用地址（来自 BYDMate `FidMap.kt`，DiLink 5/Leopard 3 基准，其他固件需按其自带 fid 目录重解析）：

| 字段 | dev | fid (int) | tx | 处理 |
|---|---|---|---|---|
| SOC（CANFD） | 1014 | 1246777400 | 7 | float % |
| SOC（CAN） | 1014 | 1033543720 | 7 | float % |
| 续航（CANFD） | 1014 | 1246765118 | 5 | km |
| 续航（CAN） | 1014 | 1033203771 | 5 | km |
| SoH | 1014 | 1145045032 | 5 | % |
| 剩余电量 | 1005 | 882901008 | 7 | kWh（tx5 会返回 -10013） |
| BMS 状态 | 1009 | 876609560 | 5 | 1 充电 / 2 完成 / 13 暂停 |
| 充电枪状态 | 1009 | 876609586 | 5 | enum |
| 母线电压 | 1009 | 1145045000 | 5 | 原始整数 |
| 母线电流 | 1009 | 1145045016 | 7 | A，负值为充电 |
| 最高单体电压 | 1014 | 1147142192 | 5 | ×0.001 V |
| 最低单体电压 | 1014 | 1147142160 | 5 | ×0.001 V |
| 最高电池温度 | 1014 | 1148190752 | 5 | raw − 40 ℃ |
| 最低电池温度 | 1014 | 1148190736 | 5 | raw − 40 ℃ |
| BMS 允许充电功率 | 1014 | 877658136 | 5 | ×0.1 kW |
| BMS 允许放电功率 | 1014 | 877658120 | 5 | ×0.1 kW |
| 绝缘电阻 | 1039 | 1134559256 | 5 | kΩ |
| 前/后电机温度 | 1039 | 1154482192 / 1155530768 | 5 | ℃ |
| 前/后逆变器温度 | 1039 | 1154482184 / 1155530760 | 5 | ℃ |
| 前/后电机转速 | 1012 | 1141899272 / 621805576 | 5 | rpm |
| 前/后电机电流 | 1009 | 1186988040 / 1186988056 | 7 | A |
| 累计电耗 | 1014 | 1032871984 | 7 | kWh |
| 总里程 | 1014 | 1246765072 | 5 | ×0.1 km |
| 12V 电压 | 1001 | 1128267816 | 7 | V |

执行方式：车机连上 USB 后运行 `tools/probe_autoservice.ps1`（只读，逐项输出并保存 CSV）。

## 2. `app_process` + BYD SDK 反射

- wheregoes/byd-dolphin-hacking：在 ADB shell 下用 `app_process` 加载 BYD framework 类，`BydPermissionContext` 覆盖 `enforceCallingOrSelfPermission()` 自动放行 `BYDAUTO_*` 签名权限；已实测空调、车门等读取。全景权限在服务端校验，客户端绕过无效。
- BYDMate 的 helper 守护进程就是“shell 身份的长驻 `app_process`”，通过反射 `android.hardware.bydauto.BYDAutoFeatureIds` 与 `BYDAutoConstants` 生成 fid 目录（`TX_DUMP_FIDS`），从而适配不同平台。
- 本车证据（此前拉取的 APK）：`CarDataCollect`/`CarSettingsProvider`/`DataMapping` 引用 `android.hardware.bydauto.BYDAutoFeatureIds`、`vehicledata.BYDAutoVehicleDataDevice`、`power.BYDAutoPowerDevice`、`bodywork.BYDAutoBodyworkDevice`、`bigdata.BYDAutoBigDataDevice`、`BYDAutoEventValue`、`version.BYDAutoVersionDevice`，说明 Android 9 车机同样带 BYD SDK，可进一步反射转储 fid 目录。

## 3. 用户存储中的能耗数据库

- 路径：`/storage/emulated/0/energydata/`，主库通常为 `EC_database.db`（候选名还有 `energydata.db`、`energy.db`、`EnergyConsumption.db`），含 `-wal`/`-shm` 伴生文件。
- 表 `EnergyConsumption`：`_id, start_timestamp, end_timestamp, duration, trip, electricity, is_deleted`。
- 读取：`adb shell ls -la /sdcard/energydata`，可读则 `adb pull` 后用 SQLite 查看。仅行程级电耗，不含电芯数据。

## 4. 现成 App

- BYDMate（GPL-3.0）：DiLink 3.0/4.0/5.0/5.1、Android 10+；5.1.0 起有逐串电芯电压与温度传感器界面（DiLink 3.0/4.0/5.0）；SoH 在 DiLink 3.0（元 UP）确认。需要无线 ADB 激活并常驻 shell 守护进程。本车 Android 9 不在支持列表。
- DiKa（MIT，BYDMate 的中文分支）：同为 autoservice + 无线 ADB 路线。

## 5. OBD 路线

- loryanstrant/BYD-PID-list：社区整理的 BYD OBD PID，例如海豚在 ECU 7E7 上 `221FFC`=SOC、`220008`=电池电压、`220009`=电流、`220032`=电池温度（ABRP 格式）。海鸥需逐条验证。

## 风险与边界

- 全程只读：只用 tx 5/7 与内容读取，不发送 tx 6（写）、不发 CAN 注入广播、不改任何系统设置。
- 不要碰 `com.byd.cluster.spi` CAN 注入与 `upgrade_server`（写操作/高危）。
- 若需写操作（解锁、空调等），不在本调研范围。
