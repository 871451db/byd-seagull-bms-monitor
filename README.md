# 三电监视器 · 比亚迪海鸥车机 BMS Monitor

面向 **比亚迪海鸥**（DiLink `Di2.1H_4.0UI` / Android 9 / CANFD / MT6765）车机的三电数据 **只读** Android App：
**免 root、免电脑常驻、免 BYD 签名证书**，安装到车机上即可实时查看电池单体电压、温度、压差、SOC、SoH、总压总流、电耗、时速，并内置「充电助手」记录充电曲线与直冷温控状态。

> 全部实现只读（`get` / `getDouble` 与 `autoservice` tx5/tx7），不含任何写车辆参数、解锁、CAN 注入或改装功能。
> 本项目与比亚迪（BYD）官方无关，仅供个人车辆数据读取与技术研究使用。

![主界面（横屏）](docs/images/ui_v19_home_land.png)

| 首页（竖屏） | 更多信息（横屏） | 应用图标 |
|---|---|---|
| ![](docs/images/ui_v19_home_port.png) | ![](docs/images/ui_v18_more_land.png) | ![](docs/images/icon_preview.png) |

| 充电助手（横屏） | 充电助手（竖屏） | 历史充电记录（可删除） |
|---|---|---|
| ![](docs/images/ui_v20_charge_land.png) | ![](docs/images/ui_v20_charge_port.png) | ![](docs/images/ui_v20_history_land.png) |

| 历史记录详情（横屏） | 趋势图触摸查看数值 | 删除确认 |
|---|---|---|
| ![](docs/images/ui_v20_detail_land.png) | ![](docs/images/ui_v20_touch_land.png) | ![](docs/images/ui_v20_del_dialog.png) |

| 历史记录详情（竖屏） |
|---|
| ![](docs/images/ui_v20_detail_port.png) |

---

## 一、功能特性（v2.0）

### 1. 主界面 · 扁平 Material 风格（横竖屏自适应）
- **电耗主卡片**：大号显示百公里电耗（kWh/100km）与累计电耗；**电流、电压、电池温度以小字排在电耗下方**，并附瞬时电流、单体最高/最低电压、最低/平均温度一行小字明细；
- **时速卡片**：大号显示实时车速；下方小字新增 **本次行程里程 / 本次行程电耗（估算） / 估算续航**，明细行显示剩余可用电量、参考百公里电耗与 BMS 续航；
  - 行程判定：车速 ≥ 3 km/h 开始新行程，驻车超过 10 分钟结束（数据持久化，重启保留）；行程电耗 = `∫ 总压 × |电流| dt`（行驶与短时停车耗电都计入，充电时不计）；行程里程取总里程差（0.1 km 精度）；
  - 估算续航 = 剩余可用电量 ÷ 参考电耗 × 100，剩余可用电量 = `SOC × 38.88 kWh × SoH`，参考电耗优先用本次行程均耗，不足 1 km 时退回累计百公里电耗；
- 扁平化无边框卡片 + 柔和主题色 + 原生 Material 触感反馈（Ripple），每秒刷新；
- **长按卡片进入拖拽**，两张卡片可上下互换位置，松手保存布局（重启保持）；
- **横竖屏自适应**：横屏卡片按 1.15 : 0.85 分配高度，竖屏卡片按内容紧凑排布、按钮固定底部；
- 底部两个入口：**更多信息**、**充电助手**。

### 2. 更多信息页（含设置菜单）
- 顶部为**设置菜单**：**开机自动打开充电助手** 开关。开启后（`BOOT_COMPLETED` / `QUICKBOOT_POWERON` 广播触发）每次车机启动完成自动进入**充电助手**（任务栈：首页在下、充电助手在上，按返回回到首页），直接开始监测充电状态；
  - 注意：本车机「极速模式」（Turbo Mode）会强杀白名单外的后台应用，并在系统层面对其跳过 manifest 广播接收器（logcat `ssc_skip receiver`）。请打开车机「极速模式 → 白名单」勾选 **三电监视器**，否则自启会被系统拦截；
- 下方列出其余读数（横屏双列 / 竖屏单列）：SOC、续航、SoH、单体最高/最低电压、压差、平均单体电压、电芯串联数、温度探针数、绝缘电阻、前电机/逆变器温度与电流、后电机占位提示、12V 电压、总里程、挡位、充电枪状态、BMS 状态、电池/充电类型。空调状态因系统权限限制无法读取，页面底部有说明。

### 3. 充电助手（v2.0）
- **顶部主卡片「充电功率」**：大字号（横屏 56sp / 竖屏 60sp）显示实时充电功率（kW），下方一行显示 SOC、电流、总压；卡片底部两枚速率指标：**每分钟充入电量（kWh/min）**与**每分钟充入续航（km/min）**；
- 操作按钮：开始/停止充电记录、历史记录（显示条数）；
- 本次统计：已记录时长、SOC 变化、**续航变化**、最高温度变化、充入电量（估算）、平均功率、曲线采样点；
- 充电状态：充电枪状态、BMS 状态、电池/充电类型、电池温度（高/低/均）、直冷温控状态、温控在线信号；
- 自动记录：驻车（时速 < 2 km/h）且 `|电流| ≥ 3 A` 持续 2 秒自动开始，电流 < 1 A 持续 15 秒自动结束；也支持手动开始/停止（手动停止后需电流回落 < 1 A 保持 5 秒才重新允许自动开始）；
- 每约 2 秒采样一点（上限 3600 点，超出自动抽稀），采样新增 `range`（BMS 续航）列，旧 8 列记录文件保持兼容；当前记录保存到 `charge_last.csv`，重启可恢复曲线；
- **历史充电记录**：每次充电结束（自动/手动），以及下次启动发现上次记录未归档时，自动归档到 `charge_history/hist_<startMs>.csv`（最多保留 100 条）；列表显示日期时段、时长、SOC 变化、充入电量、**每分钟充入电量/续航**、峰值/平均功率、最高温、采样点、结束原因；点按查看摘要与完整曲线；
- **删除记录**：历史列表每条记录右上角有「删除」按钮（长按整张卡片同样触发），详情页右上角也有「删除」按钮；点击后弹出二次确认（取消 / 删除），确认后删除该条 CSV 文件并刷新列表/返回列表；
- **历史自动过滤**：SOC 增长不足 **5%** 的碎片充电记录自动屏蔽（不显示、不计数，也不随默认详情选中）；
- **布局**：横屏左栏主卡片/操作/统计/状态（可滚动）+ 右栏两幅曲线；竖屏上下滚动（主卡片 → 统计 → 状态 → 趋势图）。

### 4. 趋势图（v2.0 重做）
- **图区重新划分**：上图「SOC · 电池温度 · 充电功率」——SOC（左轴固定 0–100 %）与最高/最低温度（共用左轴 0–100 ℃）画在一起，充电功率走右轴（kW，自动量程）；下图只保留「充电电流（A）」；历史记录详情页同步采用同样划分；
- **曲线平滑过滤**：每条曲线先做**居中滑动平均**（居中窗口，SOC 默认 31 点 ≈ 62 s、温度 25 点 ≈ 50 s、功率/电流 9 点 ≈ 18 s，可按曲线指定；点数少时自动缩小窗口），再用**单调三次 Hermite 插值（Fritsch–Carlson）**连接成曲线，既消除整数台阶/毛刺（1℃、1% 跳变不再呈现直角台阶），又不会在峰谷处过冲鼓包；
- **刻度规整**：左右 Y 轴自动量程按 1 / 2 / 2.5 / 5 × 10ⁿ 取步长并严格 4 等分，左右轴共用同一组横向网格；刻度标签按步长最小有效小数位输出（如 0.25 步长显示 15.25 / 15.5 / 15.75）；
- **图例实时数值**：顶部图例直接显示每条曲线的最新值（单位并入数值），触摸时同步为该点数值；
- **触摸查看**：点按/拖动出现十字光标与时间标签，松手恢复；电流取绝对值（充电中为正）；
- 时间轴 4 个等距刻度、横向网格、虚线纵向网格、圆点末值标记；最小值/最大值仍按原始采样计算，图例与光标显示的是原始采样值（非平滑值）。

### 5. 应用图标与竖屏
- **自适应图标（Adaptive Icon）**：纯矢量 XML，扁平青绿底 `#0E857C` + 白色电池外框与三格电量（代表三电），无位图资源，任意分辨率清晰；
- **全页面支持竖屏**：Manifest 移除 `screenOrientation` 锁定，首页 / 更多信息 / 充电助手 / 充电历史 / 记录详情均按屏幕方向自动切换布局。

---

## 二、安装与使用

- **安装包**：下载 [`apk/bms-monitor-v2.0.apk`](apk/bms-monitor-v2.0.apk)（约 57 KB，minSdk 26 / targetSdk 28）；
- **USB 安装**：`adb install -r apk/bms-monitor-v2.0.apk`
- **或 U 盘拷贝**到车机后点击安装（需允许未知来源应用）；
- 打开即用，**不申请任何网络权限**，所有数据只在本机读取与展示，充电记录存在应用私有目录。

---

## 三、工作原理

```
autoservice (CAN/CANFD 信号)  ──┐
BYD SDK (android.hardware.bydauto.*) ──► 只读字段 (dev, fid) ──► BmsData（每秒采集） ──► 主界面 / 更多信息 / 充电助手
系统服务 airconditioning / charging 温控字段 ──┘
```

1. **权限闸门**：`BYDAUTO_*` 权限为 `signature|privileged`，普通 APK 直接调用会被拒绝，`pm grant` 也无效。
   App 内实现 `BydPermissionContext`（`ContextWrapper`），把所有 `android.permission.BYDAUTO_*` 前缀的权限检查一律放行；
2. **反射 SDK**：通过包装后的 Context 调用 `BYDAutoStatisticDevice.getInstance(ctx)` 等设备类，再反射
   `AbsBYDAutoDevice.get(int dev, int fid)` / `getDouble(int dev, int fid)` 读取字段（只读）；
   本固件实测服务端不做二次签名校验，因此**普通自签名 APK 即可读取**，不需要 BYD 测试证书、root 或 ADB 常驻；
3. **fid 换算**：本固件常量表里的 fid 需要 **−2048** 才是 `autoservice`/SDK 实际接受的编号；
   特例：时速 `SPEED_AUTO_SPEED = 303038472` 直接使用原始常量（`tx7, dev 1013`）；
4. **空调状态（不可读）**：车机空调状态由系统服务 `electric_airconditioning` 提供，SELinux 拒绝普通应用（`avc denied find ... untrusted_app`），`AirConditioningManager` 内部服务引用为 null，getter 只返回内存默认值 0 / 17℃，因此不展示；
5. **直冷/充电温控**：`CHARGING_CHARGE_TEMPERATURE_CTL_STATE = 1132462112`、`CHARGING_CHARGE_TEMPERATURE_CTL_ONLINE = 1132462114`（`tx5`）；
6. **充电积分**：功率 `P = |总压 × 总电流|`，按 2 秒间隔积分估算充入电量 kWh；每分钟充入电量 = 充入电量 ÷ 分钟数，每分钟充入续航 = 充入电量速率 × 标称 km/kWh（405 km / 38.88 kWh ≈ 10.42），行程 ≥2 分钟时改用 BMS 续航变化计算。
7. **行程电耗**：车速 ≥3 km/h 开始行程，按 1 秒周期积分 `总压 × |电流|`（充电时不计），里程取总里程差；估算续航 = `SOC × 38.88 kWh × SoH ÷ 参考百公里电耗 × 100`。

> 早期尝试过 `ServiceManager → IBinder.transact` 直连 autoservice，会被服务端 `SecurityException` 拒绝，已放弃。

---

## 四、主要字段（本固件实测，2026-12-31）

| 项目 | 显示位置 | dev | fid | tx | 单位/换算 | 备注 |
|---|---|---|---|---|---|---|
| SOC | 更多信息 / 充电助手 | 1014 | 1246777400 | 7 | % | float |
| 续航 | 更多信息 | 1014 | 1246765118 | 5 | km | |
| SoH | 更多信息 | 1014 | 1145045032 | 5 | % | `GB_BATTERY_HEALTH_INDEX` |
| 总电压 | 主界面·电压 | 1009 | 1145045000 | 5 | V | |
| 总电流 | 主界面·电流 | 1009 | 1145045016 | 7 | A | 负值为充电 |
| 瞬时电流 | 更多信息 | 1039 | 1151336480 | 7 | A | |
| 实时功率 | 充电助手 | 1001 | 1146095624 | 5 | 0.01 kW | `BODYWORK_BATTERY_POWER` |
| 最高单体电压 | 主界面·电压副行 | 1039 | 1147142192 | 7 | 0.001 V | 必须 tx7，tx5 返回哨兵 |
| 最低单体电压 | 主界面·电压副行 | 1039 | 1147142160 | 7 | 0.001 V | 同上 |
| 单体最高温度 | 主界面·电池温度 | 1039 | 1148190752 | 5 | ℃ | 无 −40 偏移 |
| 单体最低温度 | 主界面·电池温度副行 | 1039 | 1148190736 | 5 | ℃ | |
| 电池平均温度 | 更多信息 | 1039 | 1148190776 | 5 | ℃ | |
| 电芯串联数 | 更多信息 | 1001 | 1134559240 | 5 | 串 | 90 串 |
| 温度探针数 | 更多信息 | 1039 | 1134559248 | 5 | 个 | 7 |
| 绝缘电阻（BMC） | 更多信息 | 1039 | 1134559256 | 5 | kΩ | |
| 前电机 / 逆变器温度 | 更多信息 | 1039 | 1154482192 / 1154482184 | 5 | ℃ | |
| 后电机 / 逆变器温度 | 更多信息 | 1039 | 1155530768 / 1155530760 | 5 | ℃ | 前驱车占位 −40 |
| 前电机电流 | 更多信息 | 1009 | 1186988040 | 7 | A | 后电机 1186988056 占位 |
| 12V 电压 | 更多信息 | 1001 | 1128267816 | 7 | V | |
| 总里程 | 更多信息 | 1014 | 1246765072 | 5 | 0.1 km | 界面除以 10 |
| 累计电耗 | 主界面·电耗副行 | 1014 | 1032871984 | 7 | kWh | 含空调与附件 |
| 百公里电耗 | 主界面·电耗 | 计算 | — | — | kWh/100km | 累计电耗 ÷ 里程 |
| 挡位 | 更多信息 | 1011 | 555745336 | 5 | 1=P 2=R 3=N 4=D | |
| 时速 | 主界面·时速 | 1013 | 303038472 | 7 | km/h | 原始常量，非 −2048 |
| 充电枪状态 | 更多信息 / 充电助手 | 1009 | 876609586 | 5 | 枚举 | 原始值 |
| BMS 状态 | 更多信息 / 充电助手 | 1009 | 876609560 | 5 | 枚举 | 本固件驻车 = 15 |
| 电池/充电类型 | 更多信息 / 充电助手 | 1009 | 876609592 | 5 | 枚举 | 实测 1（疑 LFP） |
| 直冷状态（充电温控） | 充电助手 | 1009 | 1132462112 | 5 | 枚举 | `getChargeTempCtlState`，驻车 = 2 |
| 温控在线信号 | 充电助手 | 1009 | 1132462114 | 5 | 0/1 | 驻车 = 0 |

详细实测报告见 [`docs/bms_full_report.md`](docs/bms_full_report.md)；首轮/能耗/全量探测结果见 `docs/*.csv`。

---

## 五、已知限制（如实说明）

| 项目 | 状态 | 说明 |
|---|---|---|
| 电机转速 | ❌ 读不到 | 前/后电机转速、`getMotorSpeed` 等均返回 `-1.0` / `-10011`，本固件未在 SDK 暴露；v1.4 起已移除该卡片 |
| 空调状态 / 压缩机运行状态 | ❌ 读不到 | `AC_COMPRESSOR_MODE`、`AC_POWER_STATE`、`PTC` 等空调设备字段全部 `-10011`；系统服务 `electric_airconditioning` 仅系统应用可访问（SELinux 拒绝第三方 App），`AirConditioningManager` getter 只返回默认值 0 / 17℃，v1.6 起已从界面移除 |
| 逐串单体电压数组 | ❌ 读不到 | 本固件只有最高/最低单体电压与串数，没有逐串字段 |
| 空调 / 行驶能耗拆分 | ⚠️ 无法直接读 | 车机只给累计总电耗与实时整车功率；可按「驻车基线差分 + 功率积分」估算空调能耗（见 `docs/` 思路），行驶中空调部分需借助最近驻车标定，属近似值 |
| 直冷状态枚举含义 | ⚠️ 待实车校准 | 0/1/2 按 SDK 常量 `OFF/ON/INVALID` 保守映射：0 关闭、1 温控（直冷/加热）工作中、2 待机/未触发；插枪快充时应观察是否变为 1 |
| 剩余电量 kWh、最大充/放电功率 | ❌ 读不到 | 本固件探测均为哨兵值 |
| 历史累计电耗拆分 | ❌ | 只能从开启 App 记录起做分项统计 |
| fid 兼容性 | ⚠️ | 字段编号绑定本车固件 `Di2.1H_4.0UI`；换车型/固件需用 `tools/` 解析对应 `boot-framework.vdex` 重新核对 |

---

## 六、目录结构

```
.
├── app/                            Android 工程（无 Gradle，脚本直编）
│   ├── AndroidManifest.xml
│   ├── build.ps1                   一键构建脚本（javac → d8 → aapt2 → zipalign → apksigner）
│   ├── bms.keystore                调试签名（alias: bms / 密码: android，仅供自用）
│   ├── res/
│   │   ├── values/strings.xml · colors.xml
│   │   ├── drawable/ic_launcher_foreground.xml   自适应图标前景（矢量电池+三格电量）
│   │   └── mipmap-anydpi-v26/ic_launcher(_round).xml
│   └── src/com/bms/monitor/
│       ├── BmsReader.java          BydPermissionContext + 反射 BYD SDK 读取字段
│       ├── BmsData.java            字段表、1 秒采集、派生值、行程统计与估算续航、充电采样
│       ├── Ui.java                 扁平 Material 配色 / 圆角 / Ripple / 控件工厂
│       ├── MainActivity.java       主界面（电耗卡片+时速卡片含行程/估算续航、长按拖拽、横竖屏自适应）
│       ├── MoreActivity.java       更多信息页（设置菜单 + 横竖屏三电明细）
│       ├── AppSettings.java        设置持久化（bms_settings：boot_autostart）
│       ├── BootReceiver.java       开机广播接收器，自动打开充电助手
│       ├── ChargeStore.java        充电记录采样、积分统计、每分钟充入速率、当前记录 + 历史归档（<5% 过滤）
│       ├── LineChartView.java      自绘扁平双 Y 轴多曲线图（滑动平均+单调三次平滑、规整刻度、图例实时数值、触摸十字光标）
│       ├── ChargeActivity.java     充电助手页面（大字号功率主卡片 + 速率指标 + SOC/温度/功率趋势图 + 电流图）
│       ├── HistoryActivity.java    历史充电记录列表（点按看详情，「删除」按钮 / 长按删除）
│       └── HistoryDetailActivity.java  单条历史记录摘要 + 两幅曲线
├── apk/bms-monitor-v2.0.apk        已构建安装包
├── docs/                           实测报告、调研笔记、探测 CSV、界面截图
├── firmware/                       本固件 BYD 常量表（纯文本派生数据，无固件二进制）
└── tools/                          ADB 只读探针 + vdex/cdex 解析与反汇编脚本
```

### 源码模块速览

| 文件 | 职责 |
|---|---|
| `BmsReader.java` | `BydPermissionContext` 放行 `BYDAUTO_*` 权限检查；反射 `BYDAutoStatisticDevice` 等设备类；按 `(tx, dev, fid)` 读取 `int`/`float`（IEEE754 位模式） |
| `BmsData.java` | 全局单例数据仓库：字段表（`F[]`）、每秒刷新、`ok/val/txt/derivedTxt`、直冷状态、充电采样；行程统计（`∫U×I dt`、总里程差、`bms_trip` 持久化）与估算续航 |
| `Ui.java` | 扁平 Material 深色配色、圆角/Ripple 背景、文本/按钮/卡片控件工厂 |
| `MainActivity.java` | 扁平首页：电耗主卡片（下方小字：电流/电压/电池温度 + 明细行）+ 时速卡片（下方小字：行程里程/行程电耗/估算续航 + 可用电量/参考电耗/BMS 续航明细行），长按拖拽交换 + `bms_layout` 持久化，横竖屏自适应 |
| `MoreActivity.java` | 设置菜单（开机自动打开充电助手开关）+ 三电明细（横屏双列 / 竖屏单列） |
| `AppSettings.java` | 设置持久化（`bms_settings` / `boot_autostart`） |
| `BootReceiver.java` | 开机广播触发，按设置启动首页 + 充电助手（返回可回首页） |
| `ChargeStore.java` | 自动/手动起止判定、2 秒一点采样（含 BMS 续航）、电量积分、峰值/平均功率、每分钟充入电量/续航（短时段按标称 km/kWh 平滑）；写 `charge_last.csv` 并归档到 `charge_history/`（最多 100 条，列表自动屏蔽 SOC 增长 <5% 的碎片记录） |
| `LineChartView.java` | 多曲线、左右双 Y 轴、居中滑动平均（可指定窗口）+ 单调三次 Hermite 平滑、固定纵轴范围、1/2/2.5/5 规整刻度（严格 4 等分）、按步长自适应小数位、最小可视跨度、图例实时数值、触摸十字光标与时间标签 |
| `ChargeActivity.java` | 大字号「充电功率」主卡片 + 每分钟充入电量/续航指标；横屏左栏（主卡片/操作/统计/状态）+ 右栏上图 SOC·温度·功率、下图 电流；竖屏纵向滚动；历史记录入口 |
| `HistoryActivity.java` | 历史充电记录列表（自动屏蔽 SOC 增长 <5% 的记录），点按进入详情；每条记录「删除」按钮或长按整卡触发确认弹窗（`AlertDialog`），确认后删除文件并刷新 |
| `HistoryDetailActivity.java` | 单条历史记录摘要（含每分钟充入电量/续航、续航增加；横屏 3 列 / 竖屏 2 列）+ 右上角「删除」按钮（确认后删除并返回）+ 两幅历史曲线（SOC·温度·功率 / 电流，可触摸查看） |

---

## 七、重新构建

需要：**JDK 17**、Android **build-tools 34**（含 `d8 / aapt2 / zipalign / apksigner`）、**android.jar（API 28+，如 android-13 平台）**。
依赖 ISO 不做依赖管理，按以下方式放好即可：

```
app/toolchain/jdk-17.x/            或设置环境变量 JAVA_HOME
app/toolchain/bt/android-14/       或设置环境变量 ANDROID_BUILD_TOOLS
app/toolchain/plat/android-13/android.jar   或设置环境变量 ANDROID_PLATFORM_JAR
```

```powershell
cd app
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
# 输出: apk\bms-monitor-v2.0.apk
```

修改版本号：编辑 `AndroidManifest.xml` 的 `versionCode/versionName` 与 `build.ps1` 的 `-OutName`。

---

## 八、逆向工具（tools/）

| 脚本 | 用途 |
|---|---|
| `probe_autoservice.ps1` | 通过 `adb shell service call autoservice 5/7` 只读探测 34 个字段，输出 `probe_autoservice_result.csv`（**绝不发送 tx 6 写操作**） |
| `probe_energy.ps1` | 只读探测能耗拆分/空调/电机相关 fid（原始值与 −2048 两个候选） |
| `cdex_scan.py` / `cdex_scan2.py` | 解析 vdex 内嵌 compact-dex（`cdex001`），转储 `android.hardware.bydauto.*` 类静态字段 |
| `cdex_clinit.py` / `cdex_clinit2.py` | 解释 `<clinit>` 字节码（`sget/sput`），还原 `*FeatureIds` 常量真实数值 |
| `sdk_methods.py` | 列出 BYD SDK 类的方法签名与 proto |
| `dump_method.py` | 反汇编指定方法字节码（如定位 `getCurrentSpeed()` 使用的 fid） |
| `ac_scan.py` | 扫描空调/空调管理相关系统类 |
| `vdex_scan.py` | 早期 vdex 字符串/常量扫描 |
| `apk_strings.py` | 从车机预装 BYD APK 中提取字符串与资源（辅助线索） |

> Python 脚本默认读取 `firmware/boot-framework.vdex`（**未随仓库分发**，需自备，见 `firmware/README.md`），输出写入 `out/`。
> `probe_*.ps1` 默认使用 PATH 中的 `adb`，也可传 `-Adb <路径> -Serial <设备序列号>`。

---

## 九、免责声明与安全边界

- 本项目与比亚迪汽车及其关联公司**无任何关系**，未使用其签名证书或闭源库文件；
- 所有读取均为**只读**：仅 `get/getDouble`，`autoservice` 仅 `tx 5`（读 int）与 `tx 7`（读 float），**不包含写接口**，不修改车辆设置、不解锁、不发 CAN 注入广播、不刷机；
- 不同车型 / 车机固件 / DiLink 版本的字段编号与支持情况差异很大，**不保证通用**；因使用本软件造成的任何直接或间接损失，作者不承担责任；
- 请仅在**本人车辆**上使用，遵守当地法律法规与车机使用条款。

---

## 十、参考与致谢

- [ID-VerNe/dilink-auto-android](https://github.com/ID-VerNe/dilink-auto-android)（issue #188：`BydPermissionContext` 绕过客户端权限的思路）
- [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay)（`autoservice` 协议文档）
- [AndyShaman/BYDMate](https://github.com/AndyShaman/BYDMate)（`FidMap` 与字段含义参考）
- [wheregoes/byd-dolphin-hacking](https://github.com/wheregoes/byd-dolphin-hacking)、[JErazo7/byd-apps](https://github.com/JErazo7/byd-apps)（BYD SDK 反射方向）

## License

[MIT](LICENSE) © 2026 871451db
