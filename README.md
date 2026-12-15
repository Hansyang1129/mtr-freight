# MTR Freight

Minecraft Transit Railway 4（MTR 4）的 Fabric 货运附属模组：为指定交路增加货运能力，包含打包台、货柜、后台随车运输、换乘、运费结算和异常恢复。

支持环境：**Minecraft 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 · Fabric · MTR 4.0.4 · MTRFares 1.2.2 · Java 17**。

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

## 截图

![货运状态面板](cargo-panel.png)

完整设计与测试记录见 [PROJECT.md](PROJECT.md)。

## 安装

1. 安装 Fabric Loader（>= 0.16.13）和对应版本的 Fabric API。
2. 安装对应 Minecraft 版本的 **MTR 4.0.4** 与 **MTRFares 1.2.2**。
3. 把对应版本的 `mtr-freight-0.3.0-<mc>-fabric.jar` 放进 `mods` 文件夹。
4. 客户端和服务端都需要安装本模组；服务端同时需要 MTR 和 MTRFares。

0.3.0 发布包位于 `dist/0.3.0/`：

| 文件 | SHA256 |
|---|---|
| `mtr-freight-0.3.0-1.18.2-fabric.jar` | `de5099dc26b0444748513b12fd24406aa4baa6e3562a51d374d63df346a2badd` |
| `mtr-freight-0.3.0-1.19.2-fabric.jar` | `052ad8b91fa48c8c4247d89c1bdb9959c0742ade9457e8422cd552c7c28772c1` |
| `mtr-freight-0.3.0-1.19.4-fabric.jar` | `7b86742bfa615bd235d33d59a36e73664636348d10b946e9e8773a8a5e50af93` |
| `mtr-freight-0.3.0-1.20.1-fabric.jar` | `53ecaca270d0fc48fe8a7c7b4d0dc94627d26cff216f6ff27097579cfb4c3f9c` |
| `mtr-freight-0.3.0-1.20.4-fabric.jar` | `11ff4abd45b90d6cc5adf5cb324a9a833eccdf2616729e71acf84f48e4a623ca` |

校验和同时保存在 `dist/0.3.0/SHA256SUMS.txt`。

## 构建

需要 JDK 17 与 Python 3。MTRFares 1.2.2 的五个 Fabric jar 已放在 `libs/mtrfares/`；MTR 4.0.4 的 jar 默认从 `../_mtrbuild/_mtr_jars` 读取（1.20.1 仍可使用 `libs/` 中已有的 jar）。

```bash
# 一次构建全部五个 Fabric 目标并校验元数据/字节码/校验和
python build_release.py

# 只构建其中一个目标
python build_release.py --only 1.20.1

# 单目标开发构建
gradlew.bat clean build -Pmc_version=1.20.1

# 指定 MTR jar 目录
python build_release.py --mtr-jars D:/path/to/mtr_jars
```

单目标构建输出位于 `build/libs/`；发布构建输出位于 `dist/0.3.0/`。

| 目标 | Fabric API | 渲染/注册差异 |
|---|---|---|
| 1.18.2 | `0.77.0+1.18.2` | `PoseStack`、`Registry`、旧版创造页、命令 v1 |
| 1.19.2 | `0.77.0+1.19.2` | `PoseStack`、`Registry`、旧版创造页、命令 v2 |
| 1.19.4 | `0.87.2+1.19.4` | `PoseStack`、`BuiltInRegistries`、现代创造页 |
| 1.20.1 | `0.92.5+1.20.1` | `GuiGraphics` 基线 |
| 1.20.4 | `0.97.3+1.20.4` | `GuiGraphics`、三参 `renderBackground`、`SavedData.Factory`、新版列表控件 |

源码只有一套：版本差异通过 `build_process.gradle` 的 `//#if MC_VERSION >= ...` 条件编译与 `GuiCompat` / `RegistryCompat` / `ScreenUtil` 兼容层处理。

## 使用简述

1. 打开 MTR 路线编辑界面，勾选“承担货运”；需要单独计价时再勾选“独立货运定价”，点击“费用设置...”编辑票价。
2. 在车站放置打包台，放入要运输的物品并选择目的地，支付运费后生成包裹。
3. 包裹放入货柜，或留在打包台/货柜的待处理队列中；货运列车到站后会自动装车。
4. 列车到达中转站或终点站后自动卸货；中转包裹会等待下一段货运列车。
5. 使用 `/mtrcargo` 查看货运状态。

## 目录

- `src/`：模组源码
- `libs/`：构建依赖（MTR 1.20.1、MTRFares 1.2.2 各版本）
- `dist/`：发布产物与说明
- `build_process.gradle`：`//#if MC_VERSION` 条件编译
- `build_release.py`：五目标构建、校验与汇总脚本
- `PROJECT.md`：设计、数据模型、异常恢复与实测记录

## 许可

MIT，见 [LICENSE](LICENSE)。
