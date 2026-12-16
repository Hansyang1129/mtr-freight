# MTR Freight

Minecraft Transit Railway 4（MTR 4）的 Fabric / Forge 货运附属模组：为指定交路增加货运能力，包含打包台、货柜、后台随车运输、换乘、运费结算和异常恢复。

支持环境：**Minecraft 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 · Fabric / Forge · MTR 4.0.4 · MTRFares 1.2.2 · Java 17**。

## 功能

- 在 MTR 路线编辑界面勾选“承担货运”，并可为每条交路单独设置基础价、每公里价、最低价和最高价。
- 打包台 + 货柜：包裹占 9 格，货柜 27 格，每节车厢默认可装 9 件包裹。
- 目的地列表只显示“有货柜且可搜索到货运方案”的车站，最多展示 3 条最便宜方案。
- 支持不限次数换乘；同一车站的多个站台、以及 MTR 中相交的连通车站区域都视为同一换乘站。
- 按段计费，打包时一次扣清；支持 MTRFares 1.2.2 钱包/账单和按交路独立定价。
- 后台随车运输：列车进库、重启、货柜满/被拆、区块未加载等情况都有对应的恢复规则。
- `/mtrcargo` 状态面板：OP（权限等级 2）可查看全量包裹，普通玩家只看到自己发包的包裹。
- 0.2.3 修复：列车进库等待不再被误判为“消失”；终点站进入车厂时立即产生终到事件并完成卸货；装货会校验计划上车站台。
- 0.3.0：支持 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 五个 Fabric 目标，构建流程参数化并接入 MTRFares 1.2.2。
- 0.3.1：新增 5 个 Forge 目标（共 10 个目标）；公共代码位于 `src/main/java`，Fabric / Forge 平台代码分别位于 `src/platform/fabric/java` 与 `src/platform/forge/java`。Forge 监听器、注册表、网络包、菜单、创造页均按 1.18.2–1.20.4 版本差异适配；1.18.2 使用 access widener / access transformer 直接调用 `BlockEntityType.Builder.of`，修复 0.3.0 1.18.2 Fabric 生产环境反射混淆问题。1.20.1 保持原有玩法、协议与数据包 ID 不变。

## 发布状态

- **0.3.1**：十目标版本（Fabric + Forge × 5 MC），位于 `dist/0.3.1/`，包含 10 个 jar、`SHA256SUMS.txt` 和 `README-0.3.1.txt`。
- **0.3.0**：Fabric 五目标历史版本，位于 `dist/0.3.0/`。
- Forge 目标需要 **MTRFares 1.2.2 的 2026-12-16 重新构建版**（Forge 包内包含 `@Mod("mtrfares")` 入口类）；更早的官方 1.2.2 Forge 包缺少入口类，Forge 会报 `constructed 0 mods: [], but had 1 mods specified: [mtrfares]`。

## 截图

![货运状态面板](cargo-panel.png)

完整设计与测试记录见 [PROJECT.md](PROJECT.md)。

## 安装

### Fabric

1. 安装 Fabric Loader（>= 0.16.13）和对应版本的 Fabric API。
2. 安装对应 Minecraft 版本的 **MTR 4.0.4** 与 **MTRFares 1.2.2 Fabric**。
3. 把对应版本的 `mtr-freight-<version>-<mc>-fabric.jar` 放进 `mods` 文件夹。
4. 客户端和服务端都需要安装本模组；服务端同时需要 MTR 和 MTRFares。

### Forge

1. 安装对应 Minecraft 版本的 Forge（1.18.2 `40.x`、1.19.2 `43.x`、1.19.4 `45.x`、1.20.1 `47.x`、1.20.4 `49.x`）。
2. 安装对应 Minecraft 版本的 **MTR 4.0.4 Forge** 与 **MTRFares 1.2.2 Forge**（需使用 2026-12-16 之后重新构建、带 Forge `@Mod` 入口的包）。
3. 把对应版本的 `mtr-freight-<version>-<mc>-forge.jar` 放进 `mods` 文件夹。
4. 客户端和服务端都需要安装本模组；服务端同时需要 MTR 和 MTRFares。Forge 模组 ID 为 `mtrfreight`，注册表命名空间与资源路径仍为 `mtr-freight`。

0.3.1 发布包位于 `dist/0.3.1/`，完整校验和见 `dist/0.3.1/SHA256SUMS.txt`。0.3.0 的 Fabric 五目标包仍保留在 `dist/0.3.0/`。

| 文件 | SHA256 |
|---|---|
| `mtr-freight-0.3.1-1.18.2-fabric.jar` | `bed506ab8b4a9188a45a08acd55914f07d1ad69337960e863730df8972cee001` |
| `mtr-freight-0.3.1-1.18.2-forge.jar` | `0d9b00124ecc6a6c6510f6a103017224f3649b9784b70eaab3be16ccb65d964e` |
| `mtr-freight-0.3.1-1.19.2-fabric.jar` | `d251dfcc6804e75a6d3a70c770108b0052c25a5d9d71359adbc046b434767b27` |
| `mtr-freight-0.3.1-1.19.2-forge.jar` | `9521af0421afd4538b6798c82bf842eb1c608e4a8b40a10d30baf2fd576edec4` |
| `mtr-freight-0.3.1-1.19.4-fabric.jar` | `d72cfb7891eb400a1978565213132b48d3fdc1e9b092802241e003811b45cd16` |
| `mtr-freight-0.3.1-1.19.4-forge.jar` | `9596e95b9faa5e0003d96c6f36a42928ed6c9fbc863e8945d2722cf75eb26a50` |
| `mtr-freight-0.3.1-1.20.1-fabric.jar` | `3d103a1272f5db252e55fb8326f30b113a8c0c56e52d0eb40b8042f3bbd29e24` |
| `mtr-freight-0.3.1-1.20.1-forge.jar` | `c11b9179cfdef5ed9b8e789ee47ee562f803d6bc8838a19966df8500fb45b74b` |
| `mtr-freight-0.3.1-1.20.4-fabric.jar` | `fdc911a51bf7fe6faf5e11e6ee00d4b936e13e99824c8bd3e2c69aaa681b72d7` |
| `mtr-freight-0.3.1-1.20.4-forge.jar` | `4b5a5f87877a7491b2362736f6c63c9774d14685fba02b78d429c52482a47830` |

## 构建

需要 JDK 17 与 Python 3。MTRFares 1.2.2 的 Fabric 与 Forge jar 已放在 `libs/mtrfares/`；MTR 4.0.4 的 jar 默认从 `../_mtrbuild/_mtr_jars` 读取（1.20.1 Fabric 仍可使用 `libs/` 中已有的 jar）。

```bash
# 一次构建全部 10 个目标（5 MC × Fabric/Forge）并校验元数据/字节码/校验和
python build_release.py

# 只构建一个 MC 版本的两个加载器
python build_release.py --only 1.20.1

# 只构建一个加载器/目标
python build_release.py --only forge
python build_release.py --only 1.20.1:fabric

# 单目标开发构建
gradlew.bat clean build -Pmc_version=1.20.1
gradlew.bat -p forge clean build -Pmc_version=1.20.1

# 指定 MTR jar 目录
python build_release.py --mtr-jars D:/path/to/mtr_jars
```

Fabric 单目标构建输出位于 `build/libs/`，Forge 单目标输出位于 `forge/build/libs/`，发布构建输出位于 `dist/<version>/`（当前为 `dist/0.3.1/`）。

### Fabric 目标

| 目标 | Fabric API | 渲染/注册差异 |
|---|---|---|
| 1.18.2 | `0.77.0+1.18.2` | `PoseStack`、`Registry`、旧版创造页、命令 v1；access widener 开放 `BlockEntityType$BlockEntitySupplier` |
| 1.19.2 | `0.77.0+1.19.2` | `PoseStack`、`Registry`、旧版创造页、命令 v2 |
| 1.19.4 | `0.87.2+1.19.4` | `PoseStack`、`BuiltInRegistries`、现代创造页 |
| 1.20.1 | `0.92.5+1.20.1` | `GuiGraphics` 基线 |
| 1.20.4 | `0.97.3+1.20.4` | `GuiGraphics`、三参 `renderBackground`、`SavedData.Factory`、新版列表控件 |

### Forge 目标

| 目标 | Forge 版本 | 主要差异 |
|---|---|---|
| 1.18.2 | `1.18.2-40.3.12` | 旧版 `NetworkRegistry`/`SimpleChannel`、`NetworkHooks.openGui`、`CreativeModeTab(String)`、`META-INF/accesstransformer.cfg` |
| 1.19.2 | `1.19.2-43.5.2` | 旧版网络、`NetworkHooks.openScreen`、`CreativeModeTab(String)` |
| 1.19.4 | `1.19.4-45.4.5` | 旧版网络、`NetworkHooks.openScreen`、`CreativeModeTabEvent.Register` |
| 1.20.1 | `1.20.1-47.4.29` | 旧版网络、`NetworkHooks.openScreen`、`DeferredRegister<CreativeModeTab>` |
| 1.20.4 | `1.20.4-49.2.13` | 新版 `ChannelBuilder`/`SimpleChannel.messageBuilder`、`player.openMenu`、`DeferredRegister<CreativeModeTab>` |

源码只有一套：版本差异通过 `build_process.gradle` 的 `//#if MC_VERSION >= ...` 条件编译与平台兼容层处理。Forge 使用独立嵌套工程 `forge/`（Architectury Loom，`loom.platform=forge`，官方 Mojang mappings），注册对象延迟到 Forge 注册事件中创建。

## 使用简述

1. 打开 MTR 路线编辑界面，勾选“承担货运”；需要单独计价时再勾选“独立货运定价”，点击“费用设置...”编辑票价。
2. 在车站放置打包台，放入要运输的物品并选择目的地，支付运费后生成包裹。
3. 包裹放入货柜，或留在打包台/货柜的待处理队列中；货运列车到站后会自动装车。
4. 列车到达中转站或终点站后自动卸货；中转包裹会等待下一段货运列车。
5. 使用 `/mtrcargo` 查看货运状态。

## 目录

- `src/main/java`：公共源码
- `src/platform/fabric`：Fabric 平台实现、入口点与 1.18.2 access widener
- `src/platform/forge`：Forge 平台实现、入口点、`mods.toml` 与 1.18.2 access transformer
- `forge/`：Forge Architectury Loom 构建工程
- `libs/`：构建依赖（MTR 1.20.1、MTRFares 1.2.2 Fabric/Forge 各版本）
- `dist/`：已发布产物与说明
- `build_process.gradle`：`//#if MC_VERSION` 条件编译
- `build_release.py`：10 目标构建、校验与校验和汇总脚本
- `PROJECT.md`：设计、数据模型、异常恢复与实测记录

## 许可

MIT，见 [LICENSE](LICENSE)。
