# firmware/ — 本固件常量表（纯文本派生数据）

这些文件是从测试车辆（比亚迪海鸥，DiLink `Di2.1H_4.0UI`，Android 9，CANFD）车机自带的
`/system/framework/arm/boot-framework.vdex` 中解析出的 **BYD 车辆 SDK 常量表**，仅供复现与查阅，
**不包含任何比亚迪固件二进制文件**（vdex / jar / apk 均未上传）。

| 文件 | 内容 |
|---|---|
| `bydauto_constants.txt` | 179 个 `android.hardware.bydauto.*` 类的静态字段全量转储 |
| `final_feature_ids.txt` | 本固件全部 BYD 功能常量 2677 个（含 `BYDAUTO_DEVICE_*`） |
| `canfd_feature_ids.txt` | `CanFDFeatureIds` 中间常量表 |

如需重新生成或适配其他固件，请自行从自己的车机拉取（只读）：

```bash
adb pull /system/framework/arm/boot-framework.vdex firmware/boot-framework.vdex
python tools/cdex_scan2.py      # -> out/bydauto_constants.txt
python tools/cdex_clinit2.py    # -> out/final_feature_ids.txt
```

> 注意：本仓库 `tools/` 中脚本的 `DATA_BASE = 0x3bd760` 只对这份 vdex 有效。
