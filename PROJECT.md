# MTR Freight 项目设计文档

> Minecraft Transit Railway 4 货运附属模组
>
> 状态：0.3.2 线路里程修复版发布
> 最后更新：2026-12-29
> 当前构建：0.3.2
> 目标版本：Minecraft 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 · Fabric / Forge · MTR 4.0.4 · MTRFares 1.2.2
> 工程目录：`D:\wrkspce\mtr-freight`  
> 模组 ID：Fabric `mtr-freight`；Forge `mtrfreight`（注册表命名空间与资源仍为 `mtr-freight`）
> Java 包名：`cn.nansai.mtrfreight`

---

## 目录

1. [项目概述](#1-项目概述)
2. [目标与非目标](#2-目标与非目标)
3. [运行环境与依赖](#3-运行环境与依赖)
4. [术语表](#4-术语表)
5. [总体架构](#5-总体架构)
6. [工程结构](#6-工程结构)
7. [数据模型](#7-数据模型)
8. [交路货运开关](#8-交路货运开关)
9. [打包台](#9-打包台)
10. [货柜](#10-货柜)
11. [目的地与运输方案](#11-目的地与运输方案)
12. [运费与 MTRFares 接入](#12-运费与-mtrfares-接入)
13. [到站与装卸](#13-到站与装卸)
14. [异常恢复与对账](#14-异常恢复与对账)
15. [网络协议](#15-网络协议)
16. [GUI 与文案](#16-gui-与文案)
17. [配置](#17-配置)
18. [命令与权限](#18-命令与权限)
19. [测试计划](#19-测试计划)
20. [实现里程碑](#20-实现里程碑)
21. [风险与开放问题](#21-风险与开放问题)
22. [附录](#22-附录)

---

## 1. 项目概述

MTR Freight 是 Minecraft Transit Railway 4（MTR 4）的 Fabric 附属模组，为指定**交路（Route）**增加货运能力。

玩家在车站的**打包台**把物品打成包裹，选择目的站和运输方案，支付运费；包裹放入本站**货柜**。货运列车到站后，包裹自动装车，之后只作为后台运单记录随车移动，不生成实体、不渲染。列车到达中转站或目的站后，包裹自动卸下，进入对应车站的货柜。

核心设计原则：

1. **不丢不复制**：包裹 UUID 全局唯一，所有状态变更先写目标、再删源；重启和崩溃有对账流程。
2. **不生成实体**：在途包裹只存在于 `FreightState`，不占用区块、不参与渲染。
3. **与 MTR 数据一致**：站点、站台、交路、线路顺序全部来自 MTR 核心数据。
4. **与 MTRFares 费用一致**：直接调用 MTRFares 的 `FareEngine`，按实际分段计费。
5. **服务端权威**：客户端只负责展示和输入，所有校验、扣费、库存变更在服务端完成。

### 1.1 玩家流程

```mermaid
flowchart LR
    A[在打包台放入物品] --> B[选择目的站]
    B --> C[选择运输方案]
    C --> D[支付运费]
    D --> E[生成包裹]
    E --> F[放入本站货柜]
    F --> G[列车到站自动装车]
    G --> H{是否直达}
    H -- 是 --> I[目的站货柜]
    H -- 否 --> J[中转站货柜]
    J --> K[等待下一段列车]
    K --> G
    I --> L[玩家取走/拆包]
```

### 1.2 关键流程时序

```mermaid
sequenceDiagram
    participant P as 玩家
    participant PT as 打包台
    participant S as FreightService
    participant F as MTRFares
    participant C as 货柜
    participant V as 列车

    P->>PT: 放入 9 组物品
    P->>PT: 选择目的站
    PT->>S: RequestPlansC2S
    S->>F: 分段报价
    F-->>S: 每段票价
    S-->>PT: 最多 3 条最低价方案
    P->>PT: 选择方案并点击打包
    PT->>S: PackC2S
    S->>F: 扣余额 + 写账单
    S->>C: 包裹写入货柜（STORED）
    S-->>PT: 打包成功
    V->>S: StopEvent（到站）
    S->>C: 卸下/装入包裹
    S->>S: 更新运单状态
```

---

## 2. 目标与非目标

### 2.1 v1 目标

| 编号 | 目标 | 验收标准 |
|---|---|---|
| G1 | 交路货运开关 | 在 MTR 路线编辑界面可切换；所有玩家可见、可操作 |
| G2 | 打包台 | 9 组输入、目的站选择、方案选择、运费显示、打包/拆包 |
| G3 | 货柜 | 27 个包裹槽；按车站绑定；只能 GUI 访问 |
| G4 | 包裹 | 保存物品、始发站、目的站、分段行程、运费；UUID 唯一 |
| G5 | 直达与中转 | 支持不限次数换乘；只展示总价最低的最多 3 条方案 |
| G6 | 自动装卸 | 列车到站自动卸货、装货；容量 = 车厢数 × 每车包裹数 |
| G7 | 重启恢复 | 在途包裹安全返回始发站，不丢失、不复制、不重复扣费 |
| G8 | 列车消失 | 运行中列车被删除时，包裹返回当前上车站，保留已完成中转 |
| G9 | 异常缓冲 | 货柜满/被拆/区块未加载时进入本站待处理队列，条件满足自动回填 |
| G10 | 拆包 | 打包台支持拆包，物品回到输入格/玩家背包 |
| G11 | 费用 | 与 MTRFares 分段计费一致；打包时一次扣清 |
| G12 | 调试 | 提供状态、恢复、重载、测试命令 |

### 2.2 非目标

- 不做货运车厢模型、货物实体、粒子或渲染。
- 不做漏斗、管道、机械臂等自动化输入输出；第一版仅 GUI。
- 不做跨维度运输。所有方案限定在包裹始发站所在维度。
- 不做自动调度或列车编组调整；只使用现有 MTR 列车。
- 不做货损、保险、时效赔偿、玩家间托运。
- 不做包裹追踪地图、Web 后台、手机推送。
- 不做货柜锁/权限系统；v1 所有玩家可打开货柜。
- 不做 ME/RS 等存储网络集成。

---

## 3. 运行环境与依赖

### 3.1 版本矩阵

| 组件 | 版本 | 说明 |
|---|---|---|
| Minecraft | 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 | 每个目标生成独立 jar，`minecraft` 精确匹配 |
| Fabric Loader | ≥ 0.16.13 | 五个 Fabric 目标统一；Forge 目标不需要 |
| Fabric API | 按目标选择 | 1.18.2 `0.77.0+1.18.2`；1.19.2 `0.77.0+1.19.2`；1.19.4 `0.87.2+1.19.4`；1.20.1 `0.92.5+1.20.1`；1.20.4 `0.97.3+1.20.4` |
| Forge | 按目标选择 | 1.18.2 `40.3.12`；1.19.2 `43.5.2`；1.19.4 `45.4.5`；1.20.1 `47.4.29`；1.20.4 `49.2.13`（Forge `loaderVersion` 分别为 `[40,)` / `[43,)` / `[45,)` / `[47,)` / `[49,)`） |
| Java | 17 | 编译与运行（class major 61） |
| Gradle | 8.8 | Gradle Wrapper |
| Fabric Loom / Architectury Loom | 1.7-SNAPSHOT / 1.11-SNAPSHOT | Fabric 根工程 / Forge 嵌套工程 `forge/` |
| MTR | 4.0.4（`>=4.0.4 <4.1`） | 硬依赖；Fabric 1.20.1 可用 `libs/`，其余 Fabric 与全部 Forge 从 `../_mtrbuild/_mtr_jars` 读取（`MTR-fabric-...` / `MTR-forge-...`） |
| MTRFares | 1.2.2（`>=1.2.2`） | 硬依赖；Fabric 使用 `libs/mtrfares/MTRFares-1.2.2-<mc>Fabric.jar`，Forge 使用 `libs/mtrfares/MTRFares-1.2.2-<mc>Forge.jar`；钱包、账单与路线规则 |

### 3.2 依赖策略与多版本构建

```groovy
// build.gradle（节选）
def targetMc = providers.gradleProperty("mc_version").getOrElse("1.20.1")
dependencies {
    minecraft "com.mojang:minecraft:${targetMc}"
    mappings loom.officialMojangMappings()
    modImplementation "net.fabricmc:fabric-loader:${project.loader_version}"
    modImplementation "net.fabricmc.fabric-api:fabric-api:${targetFabricVersion}"
    modImplementation files(mtrJar)          // MTR-fabric-4.0.4+<mc>.jar
    modImplementation files(mtrfaresJar)     // MTRFares-1.2.2-<mc>Fabric.jar
}
```

`fabric.mod.json` 按目标展开：

```json
{
  "depends": {
    "fabricloader": ">=0.16.13",
    "fabric-api": "*",
    "minecraft": "${minecraft_version}",
    "java": ">=17",
    "mtr": ">=4.0.4 <4.1",
    "mtrfares": ">=1.2.2"
  }
}
```

MTRFares 1.2.2 已支持全部五个 Fabric 目标；0.3.1 起 Forge 目标同样硬依赖 MTRFares。`FareService` 直接实例化 `MtrFaresFareProvider`。适配器已更新到 1.2.2 API：`JourneyManager` 的玩家参数使用 MTR 映射类 `ServerPlayerEntity`，账单明细使用 `BillSnapshot.BreakdownLine`。

多版本源码仍只有一套：公共代码位于 `src/main/java`，Fabric 平台代码位于 `src/platform/fabric/java`，Forge 平台代码位于 `src/platform/forge/java`。两边都通过 `build_process.gradle` 的 `//#if MC_VERSION >= ...` 条件编译；版本差异由平台实现与 `GuiCompat`、`BlockCompat`、`ServerCompat`、`ComponentCompat`、`BlockEntityCompat`、`RegistryEntry` 等兼容层处理。

Forge 构建使用独立的嵌套 Gradle 工程 `forge/`（Architectury Loom `1.11-SNAPSHOT`，`loom.platform=forge`，官方 Mojang mappings，不依赖 Architectury API 运行时）。Forge 的方块/物品/方块实体/菜单/创造页使用 `Platform` 的延迟 `RegistryEntry` 注册：对象在 Forge 注册事件中创建，避免 Forge 模块构造阶段触发 “Registry is already frozen”；Fabric 平台在模组初始化时立即解析并注册同一套 `RegistryEntry`。Forge 1.18.2 额外附带 `META-INF/accesstransformer.cfg`，Fabric 1.18.2 附带 access widener，均用于公开 `BlockEntityType$BlockEntitySupplier`，从而直接调用 `BlockEntityType.Builder.of`（修复 0.3.0 1.18.2 Fabric 依赖反射字符串在生产环境失效的问题）。

完整构建命令为 `python build_release.py`（默认 10 个目标）；单目标为 `gradlew.bat clean build -Pmc_version=1.19.4`（Fabric）或 `gradlew.bat -p forge clean build -Pmc_version=1.19.4`（Forge）。

> **MTRFares Forge 入口**：官方 MTRFares 1.2.2 的 Forge 包在 2026-12-16 重新构建后已包含 `@Mod("mtrfares")` 入口类（`com.mtrfares.forge.MtrFaresForgeMod`）。更早的 Forge 包缺少入口类，Forge 会报 `constructed 0 mods: [], but had 1 mods specified: [mtrfares]`；使用 2026-12-16 之后重新构建的 MTRFares 1.2.2 Forge jar 即可正常加载。

### 3.3 版本差异矩阵（0.3.0）

| 目标 | 渲染 | 注册表/创造页 | 其他差异 |
|---|---|---|---|
| 1.18.2 | `PoseStack` + `GuiComponent`；渐变用条带填充 | `Registry.BLOCK/ITEM/...`；`FabricItemGroupBuilder` | 旧版 `Button` 构造器；`CommandRegistrationCallback` v1；`Player.getLevel()`；`Properties.of(Material.STONE)` |
| 1.19.2 | 同 1.18.2 | 同 1.18.2 | 旧版 `Button` 构造器；命令 v2；`Player.getLevel()`；`Properties.of(Material.STONE)` |
| 1.19.4 | `PoseStack` + `GuiComponent`；渐变用条带填充 | `BuiltInRegistries`；`FabricItemGroup.builder(id)`（无创造页注册表） | `Button.builder`；`Player.getLevel()`；`Properties.of(Material.STONE)` |
| 1.20.1 | `GuiGraphics` 基线（两参背景） | `BuiltInRegistries` 含 `CREATIVE_MODE_TAB`；`CreativeModeTab.builder` | `player.level()` / `serverLevel()`；`SavedData` 三参 `computeIfAbsent`；`Properties.of()` |
| 1.20.4 | `GuiGraphics`；三参 `renderBackground` | 同 1.20.1 | `BaseEntityBlock.codec()` + `simpleCodec`；`SavedData.Factory` + `DataFixTypes`；新版 `ObjectSelectionList`（5 参构造、`setX`、无 `setRenderTopAndBottom`） |

### 3.4 Forge 版本差异（0.3.1）

| 目标 | 网络 | 菜单打开 | 创造页 | 注册/访问 |
|---|---|---|---|---|
| 1.18.2 | `NetworkRegistry.newSimpleChannel` / `SimpleChannel.registerMessage` | `NetworkHooks.openGui` | Forge 补丁构造 `CreativeModeTab(String)` + `fillItemList` | `DeferredRegister`；`META-INF/accesstransformer.cfg` 开放 `BlockEntityType$BlockEntitySupplier` |
| 1.19.2 | 同 1.18.2 | `NetworkHooks.openScreen` | 同 1.18.2 | `DeferredRegister` |
| 1.19.4 | 同 1.18.2 | `NetworkHooks.openScreen` | `CreativeModeTabEvent.Register` | `DeferredRegister` |
| 1.20.1 | 同 1.18.2 | `NetworkHooks.openScreen` | `DeferredRegister<CreativeModeTab>` | `DeferredRegister`；官方 Mojang mappings |
| 1.20.4 | `ChannelBuilder` / `SimpleChannel.messageBuilder` / `PacketDistributor` | `player.openMenu(provider, consumer)` | `DeferredRegister<CreativeModeTab>` | `DeferredRegister`；Forge 49.2 启动引导 |

Forge 模组入口为 `cn.nansai.mtrfreight.forge.MtrFreightForge`（`@Mod("mtrfreight")`），客户端钩子通过 `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)` 延迟加载 `ForgeClientHooks`，服务端不会加载客户端屏幕类。

### 3.5 线路里程计算（0.3.2）

0.3.2 起，`MtrDataAccess.RouteInfo` 的每个 `RouteStop` 额外携带 `routeDistanceMeters`（从交路首个站台停靠点到该站台停靠点的累计轨道长度，无法计算时为 `NaN`），由 `cn.nansai.mtrfreight.mtr.RailRouteDistance` 从 MTR 运行时数据计算：

1. 遍历 `Route.depots` 找到服务该交路的车厂 `Depot`。
2. 按 MTR `Depot.writeRouteCache()` 的相同规则重建 `platformsInRoute`：按 `Depot.routes` 顺序依次展开每条交路的 `Route.getRoutePlatforms()`，跳过空站台以及与前一个站台 ID 相同的连续重复项（含跨交路共用的衔接站台）。
3. 顺序校验 `Depot.getPath()`：首段固定为第一个站台的轨道（其末端即第 0 个停靠点位置，累计长度取首段长度）；其余每个非 0 `PathData.getSavedRailBaseId()` 的停靠段必须按顺序匹配 `platformsInRoute[1..n-1]` 的平台 ID，且停靠段总数必须等于 `n-1`。
4. 对 `PathData.getRailLength()`（MTR 弯轨/直轨的真实模型长度）逐段累加，得到各站台停靠点的累计里程；任何一个长度非有限数、为负或路径/站台序列不匹配都判定该车厂路径不可用。
5. 将交路各货运停站映射到其 `routePlatformIndex` 对应的累计里程；`FreightPlanner.distanceAlong` 用两站累计里程之差作为段里程，只有路径缺失、尚未生成或校验失败时才回退到现有的站心直线距离逐段求和（并输出 debug 日志）。

该实现覆盖环线（首末站台相同）、同一车厂内多条交路、共用衔接站台以及同一车站连续站台合并等情形；每段里程同时用于独立定价、MTRFares `Journey.distanceMeters`、费用明细和预计时间，协议字段没有变化。

---

## 4. 术语表

| 术语 | 英文 | 含义 |
|---|---|---|
| 交路 | Route | MTR 的一条线路/运行交路，按 `routeId` 标识 |
| 车站 | Station | MTR 车站，按 `stationId` 标识 |
| 站台 | Platform | 车站内的停靠站台，按 `platformId` 标识 |
| 货运交路 | Freight Route | 被标记为可运货的交路，按 `(dimension, routeId)` 保存 |
| 打包台 | Packing Table | 生成包裹的方块 |
| 货柜 | Freight Container | 存储包裹的方块，27 槽 |
| 放置包裹 | Package Block | 完整包裹放置后的方块；空手潜行右键散落内容 |
| 包裹 | Package | 一个不可堆叠的物品，携带运单 NBT |
| 运单 | Order | 服务端 `FreightState` 中的包裹记录 |
| 方案 | Plan | 从始发站到目的站的一组有序运输段 |
| 段 | Segment | 方案中的一段：一条交路 + 上车站 + 下车站 |
| 中转 | Transfer | 在中间站从一条交路换到另一条交路 |
| 在途 | In Transit | 包裹已装车，只存在于后台记录 |
| 待处理 | Pending | 包裹在车站缓冲队列，等待货柜空位或下一段列车 |
| 已送达 | Delivered | 包裹已进入目的站货柜 |

---

## 5. 总体架构

### 5.1 线程模型

MTR 4 的核心模拟可能运行在独立线程（`useThreadedSimulation` 可配置）。**核心线程绝不能直接操作 Minecraft 世界、方块实体、玩家背包或 `SavedData`。**

```mermaid
flowchart TB
    subgraph Core["MTR 核心线程"]
        A[Vehicle.simulateStopped] --> B[VehicleMixin]
        A2[Vehicle.simulateMoving] --> B
        A3[Simulator.tick] --> B2[VehicleSnapshotMixin]
        B --> C[(ConcurrentLinkedQueue&lt;StopEvent&gt;)]
        B2 --> C2[(ConcurrentLinkedQueue&lt;VehicleSnapshot&gt;)]
    end

    subgraph Server["Minecraft 服务端线程"]
        C --> D[FreightService]
        C2 --> D
        D --> E[(FreightState SavedData)]
        D --> F[装卸 / 中转 / 缓冲]
        D --> G[PlanSearch]
        G --> H[FareProvider]
        H --> I[MTRFares]
        D --> J[Network S2C]
    end

    subgraph Client["客户端"]
        K[打包台 / 货柜 GUI] <--> L[Network C2S/S2C]
    end

    L <--> J
```

线程规则：

| 位置 | 允许做 | 禁止做 |
|---|---|---|
| MTR 核心线程（Mixin） | 读取 `Vehicle`/`PathData`/`Simulator` 的纯数据；构造 `StopEvent`；写入并发队列 | 访问世界、方块实体、玩家、`SavedData`、发网络包 |
| 服务端线程 | 消费队列；读写 `FreightState`；操作货柜/玩家；发网络包；调用 MTRFares | 直接调用 MTR 核心的修改方法 |
| 客户端线程 | 渲染 GUI；发送请求；缓存只读数据 | 修改库存/运单/余额 |

### 5.2 模块职责

| 模块 | 职责 |
|---|---|
| `MtrFreight` | 主入口：注册方块、物品、BlockEntity、菜单、网络包、命令、事件 |
| `MtrFreightClient` | 客户端入口：注册 Screen、缓存、客户端网络接收 |
| `FreightState` | 全局持久化状态：货运交路、货柜、包裹、缓冲队列、车辆心跳 |
| `FreightService` | 服务端 tick 调度：消费停站事件、装卸、缓冲重试、孤儿回收 |
| `MtrNetwork` | 服务端 MTR 数据快照：车站/站台/交路/车厂路径 |
| `PlanSearch` | 图搜索：直达/中转方案，最多 3 条最低价 |
| `FareProvider` | 运费抽象；`MtrFaresFareProvider` 为真实实现 |
| `PackageItem` | 包裹物品与 NBT 读写 |
| `PackingTableBlockEntity` | 9 组输入、输出、拆包槽、目的地/方案选择状态 |
| `FreightContainerBlockEntity` | 货柜方块实体；只存 `containerId` + `stationId` |
| `FreightContainerInventory` | 虚拟 `Inventory` 视图，直接读写 `FreightState` |
| `VehicleMixin` | 注入 `simulateStopped` / `simulateMoving`，产生停站事件 |
| `SimulatorMixin` | 注入 `Simulator.tick` 尾部，产生车辆 ID 快照 |
| `EditRouteScreenMixin` | 在 MTR 路线编辑界面添加“货运交路”复选框 |

---

## 6. 工程结构

```text
mtr-freight/
├─ build.gradle
├─ settings.gradle
├─ gradle.properties
├─ gradlew / gradlew.bat / gradle/
├─ libs/
│  ├─ MTR-fabric-4.0.4+1.20.1.jar
│  └─ mtrfares-1.2.0.jar                  # modCompileOnly
├─ src/main/java/cn/nansai/mtrfreight/
│  ├─ MtrFreight.java                     # 主入口
│  ├─ MtrFreightClient.java               # 客户端入口
│  ├─ FreightConfig.java
│  ├─ block/
│  │  ├─ PackingTableBlock.java
│  │  ├─ FreightContainerBlock.java
│  │  ├─ PackingTableBlockEntity.java
│  │  └─ FreightContainerBlockEntity.java
│  ├─ item/
│  │  └─ PackageItem.java
│  ├─ data/
│  │  ├─ FreightState.java
│  │  ├─ FreightRoute.java
│  │  ├─ ContainerRecord.java
│  │  ├─ PackageOrder.java
│  │  ├─ PlanSegment.java
│  │  ├─ PendingEntry.java
│  │  └─ PackageStatus.java
│  ├─ logic/
│  │  ├─ FreightService.java
│  │  ├─ StopEvent.java
│  │  ├─ StopEventQueue.java
│  │  ├─ LoadingService.java
│  │  ├─ DeliveryService.java
│  │  ├─ TransferService.java
│  │  ├─ RecoveryService.java
│  │  └─ ReconciliationService.java
│  ├─ plan/
│  │  ├─ MtrNetwork.java
│  │  ├─ NetworkSnapshot.java
│  │  ├─ StationNode.java
│  │  ├─ RouteEdge.java
│  │  ├─ PlanSearch.java
│  │  ├─ PlanQuote.java
│  │  ├─ PlanCache.java
│  │  └─ StationCatalog.java
│  ├─ fare/
│  │  ├─ FareProvider.java
│  │  ├─ MtrFaresFareProvider.java
│  │  ├─ FareService.java
│  │  └─ FreightPricing.java
│  ├─ menu/
│  │  ├─ PackingTableMenu.java
│  │  ├─ FreightContainerMenu.java
│  │  └─ FreightContainerInventory.java
│  ├─ screen/
│  │  ├─ PackingTableScreen.java
│  │  ├─ FreightContainerScreen.java
│  │  ├─ DestinationScreen.java
│  │  └─ PlanScreen.java
│  ├─ net/
│  │  ├─ MtrFreightNetworking.java
│  │  ├─ ToggleFreightRouteC2S.java
│  │  ├─ FreightRoutesS2C.java
│  │  ├─ RequestCatalogC2S.java
│  │  ├─ CatalogS2C.java
│  │  ├─ RequestPlansC2S.java
│  │  ├─ PlansS2C.java
│  │  ├─ PackC2S.java
│  │  ├─ PackResultS2C.java
│  │  └─ UnpackC2S.java
│  ├─ mixin/
│  │  ├─ VehicleMixin.java
│  │  ├─ SimulatorMixin.java
│  │  ├─ EditRouteScreenMixin.java
│  │  ├─ DataResponseAccessor.java
│  │  └─ ListDataResponseAccessor.java
│  ├─ command/
│  │  └─ FreightCommand.java
│  └─ client/
│     ├─ FreightClientState.java
│     └─ ClientPacketHandlers.java
├─ src/main/resources/
│  ├─ fabric.mod.json
│  ├─ mtrfreight.mixins.json
│  ├─ mtrfreight.client.mixins.json
│  ├─ assets/mtr-freight/
│  │  ├─ blockstates/
│  │  ├─ models/
│  │  ├─ textures/
│  │  └─ lang/en_us.json / zh_cn.json
│  └─ data/mtr-freight/
│     ├─ recipes/
│     └─ loot_tables/
└─ docs/
   └─ PROJECT.md
```

> 说明：`docs/PROJECT.md` 即本文档。实现时可将根目录 `README.md` 作为简短入口，详细设计放 `docs/`。

---

## 7. 数据模型

### 7.1 总览

- 一份 `FreightState extends PersistentState`，保存在主世界 `data/mtr_freight.dat`。
- 货柜方块实体只保存 `containerId` 和 `stationId`，不保存物品。
- 包裹在货柜内时，`FreightState` 是唯一权威；包裹在货柜外（玩家背包、打包台输出）时，物品 NBT 是权威。
- 所有状态变更在服务端线程完成；使用 UUID 作为幂等键。
- 所有 ID 使用 MTR 的 `long`；维度使用 `ResourceKey<Level>` 的字符串形式（如 `minecraft:overworld`）。

### 7.2 `FreightState` 结构

```json
{
  "version": 1,
  "routes": {
    "minecraft:overworld": [123, 456]
  },
  "containers": {
    "0f8fad5b-d9cb-469f-a165-70867728950e": {
      "dimension": "minecraft:overworld",
      "x": 128,
      "y": 64,
      "z": -32,
      "stationId": 12,
      "stationName": "中央车站",
      "slots": [
        "6fa459ea-ee8a-4ca4-894e-db77e160355e",
        null, null, null, null, null, null, null, null,
        null, null, null, null, null, null, null, null,
        null, null, null, null, null, null, null, null
      ],
      "createdAt": 1733100000000
    }
  },
  "packages": {
    "6fa459ea-ee8a-4ca4-894e-db77e160355e": {
      "id": "6fa459ea-ee8a-4ca4-894e-db77e160355e",
      "dimension": "minecraft:overworld",
      "originStationId": 12,
      "originStationName": "中央车站",
      "destStationId": 34,
      "destStationName": "北港站",
      "plan": [
        {
          "routeId": 123,
          "routeName": "1 号线",
          "routeNumber": "1",
          "boardStationId": 12,
          "boardStationName": "中央车站",
          "alightStationId": 56,
          "alightStationName": "东门站",
          "fareCents": 300,
          "distanceMeters": 4200.0,
          "durationMillis": 480000
        },
        {
          "routeId": 456,
          "routeName": "2 号线",
          "routeNumber": "2",
          "boardStationId": 56,
          "boardStationName": "东门站",
          "alightStationId": 34,
          "alightStationName": "北港站",
          "fareCents": 400,
          "distanceMeters": 6100.0,
          "durationMillis": 600000
        }
      ],
      "segmentIndex": 0,
      "status": "STORED",
      "containerId": "0f8fad5b-d9cb-469f-a165-70867728950e",
      "vehicleId": 0,
      "createdAt": 1733100000000,
      "loadedAt": 0,
      "farePaidCents": 700,
      "fareCurrency": "元",
      "fareBreakdown": [
        "1 号线：中央车站 → 东门站 3.00 元",
        "2 号线：东门站 → 北港站 4.00 元"
      ],
      "items": [
        { "id": "minecraft:iron_ingot", "Count": 64 },
        { "id": "minecraft:gold_ingot", "Count": 32 }
      ],
      "sealed": true
    }
  },
  "pending": {
    "12": [
      {
        "packageId": "6fa459ea-ee8a-4ca4-894e-db77e160355e",
        "reason": "CONTAINER_FULL",
        "since": 1733100000000
      }
    ]
  },
  "vehicles": {
    "987654321": {
      "lastSeen": 1733100000000,
      "routeId": 123
    }
  }
}
```

### 7.3 `FreightRoute`

| 字段 | 类型 | 说明 |
|---|---|---|
| `dimension` | `String` | 维度 ID |
| `routeId` | `long` | MTR 交路 ID |

存储为 `Map<String, Set<Long>>`。标记/取消标记都写日志：玩家 UUID、维度、交路 ID、新状态。

### 7.4 `ContainerRecord`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | `UUID` | 货柜唯一 ID，方块实体保存 |
| `dimension` | `String` | 维度 |
| `pos` | `BlockPos` | 方块坐标 |
| `stationId` | `long` | 绑定的 MTR 车站 |
| `stationName` | `String` | 缓存名称，便于 GUI/日志 |
| `slots` | `List<UUID>` | 长度 27，`null` 表示空槽 |
| `createdAt` | `long` | 创建时间 |

### 7.5 `PackageOrder`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | `UUID` | 全局唯一，幂等键 |
| `dimension` | `String` | 始发维度；v1 不支持跨维度 |
| `originStationId` | `long` | 始发站 |
| `originStationName` | `String` | 缓存名称 |
| `destStationId` | `long` | 目的站 |
| `destStationName` | `String` | 缓存名称 |
| `plan` | `List<PlanSegment>` | 有序运输段 |
| `segmentIndex` | `int` | 当前段下标；`== plan.size()` 表示已送达 |
| `status` | `PackageStatus` | 见 7.7 |
| `containerId` | `UUID?` | 所在货柜；`null` 表示在缓冲或在途 |
| `vehicleId` | `long` | 在途车辆；0 表示不在车上 |
| `createdAt` | `long` | 创建时间，用于 FIFO |
| `loadedAt` | `long` | 最近装车时间 |
| `farePaidCents` | `int` | 已付总运费 |
| `fareCurrency` | `String` | 货币符号/名称 |
| `fareBreakdown` | `List<String>` | 分段明细，用于 tooltip |
| `items` | `List<ItemStack>` | 9 组物品；服务端保存完整 NBT |
| `sealed` | `boolean` | 是否已封包；拆包后删除记录 |

### 7.6 `PlanSegment`

| 字段 | 类型 | 说明 |
|---|---|---|
| `routeId` | `long` | 本段交路 |
| `routeName` | `String` | 交路名称 |
| `routeNumber` | `String` | 交路编号 |
| `boardStationId` | `long` | 上车站 |
| `boardStationName` | `String` | 上车站名称 |
| `alightStationId` | `long` | 下车站 |
| `alightStationName` | `String` | 下车站名称 |
| `fareCents` | `int` | 本段票价 |
| `distanceMeters` | `double` | 本段估算里程 |
| `durationMillis` | `long` | 本段预计时间 |

段与段之间必须满足：`plan[i].alightStationId == plan[i+1].boardStationId`。最后一段的 `alightStationId == destStationId`。

### 7.7 状态机

```mermaid
stateDiagram-v2
    [*] --> STORED: 打包完成 / 放入货柜
    STORED --> IN_TRANSIT: 列车到站装车
    IN_TRANSIT --> STORED: 到达中转站，且货柜有空位
    IN_TRANSIT --> PENDING: 到达中转站，货柜满/缺失
    IN_TRANSIT --> DELIVERED: 到达目的站，且货柜有空位
    IN_TRANSIT --> PENDING: 到达目的站，货柜满/缺失
    PENDING --> STORED: 货柜空位出现（中转站）
    PENDING --> DELIVERED: 货柜空位出现（目的站）
    IN_TRANSIT --> PENDING: 重启 / 列车消失
    PENDING --> STORED: 返还始发站/当前上车站
    DELIVERED --> [*]: 玩家取出
    STORED --> [*]: 玩家取出/拆包
```

| 状态 | 含义 | 是否在货柜 | 是否在车上 |
|---|---|---|---|
| `STORED` | 在某个货柜中，等待下一段或已在中转站 | 是 | 否 |
| `PENDING` | 在车站缓冲队列，等待货柜空位或下一段列车 | 否 | 否 |
| `IN_TRANSIT` | 已装车，后台随车 | 否 | 是 |
| `DELIVERED` | 已进入目的站货柜 | 是 | 否 |

补充规则：

- `DELIVERED` 仍占用货柜槽位，直到玩家取走或拆包。
- `PENDING` 的包裹不在任何货柜里，但玩家可在货柜界面的“本站待处理”看到数量。
- 重启后 `IN_TRANSIT` 一律转 `PENDING`，目标站改为始发站，`segmentIndex = 0`。
- 运行中列车消失时 `IN_TRANSIT` 转 `PENDING`，目标站改为**当前段的上车站**，`segmentIndex` 不变。

### 7.8 持久化与对账

- `FreightState` 使用 `PersistentState` + `NbtCompound` 手写序列化，避免 Gson 与 `ItemStack` 的兼容问题。
- 包裹 UUID 是唯一键；插入货柜前先查 `packages` 是否已有同 UUID。
- 货柜槽位只存 UUID，不重复存物品。
- 所有“移动”遵循：**先写目标状态，再删源状态**；同一 tick 内完成。
- 服务端启动后执行一次 `ReconciliationService`：
  - 清理 `slots` 中指向不存在包裹的 UUID。
  - 清理 `packages` 中 `containerId` 指向不存在货柜的记录（转 `PENDING`）。
  - 修正 `segmentIndex` 越界。
  - 若玩家背包中存在 UUID 已在 `FreightState` 的包裹物品，以状态为准，删除物品并提示（防复制）。
  - 若 `FreightState` 中有 `STORED` 但货柜方块不存在，转 `PENDING`。

---

## 8. 交路货运开关

### 8.1 界面位置

MTR 4 的路线编辑界面是 `org.mtr.mod.screen.EditRouteScreen`（Dashboard → Routes）。它不是侧线界面 `SidingScreen`。

`EditRouteScreen` 继承 `EditNameColorScreenBase<Route>`，父类持有 `protected final T data`。`init2()` 负责布局，现有内容到第 9 行，第 10 行可放新控件。

### 8.2 Mixin 注入

```java
@Mixin(EditRouteScreen.class)
public abstract class EditRouteScreenMixin extends EditNameColorScreenBase<Route> {

    @Inject(method = "init2", at = @At("TAIL"))
    private void mtrfreight$addFreightCheckbox(CallbackInfo ci) {
        // 读取当前 routeId 的货运状态
        // 创建 CheckboxWidgetExtension，位置在第 10 行
        // 点击时：客户端乐观更新 + 发送 ToggleFreightRouteC2S
    }
}
```

要点：

- Mixin 配置放在 `mtrfreight.client.mixins.json`，标记 `"client"`。
- `data.getId()` 获取 `routeId`。
- 客户端从 `FreightClientState` 读取当前维度的货运交路集合。
- 控件文案使用翻译键 `screen.mtr-freight.freight_route` 和 `screen.mtr-freight.custom_pricing`。
- `CheckboxWidgetExtension(x, y, w, h, boolean showMessage, callback)` 的布尔参数是“显示文案”，不是初始勾选状态；必须传 `true`，再用 `setMessage2(...)` 设置文字。传 `false` 会出现“只有框没有文字”。
- 复选框状态变化后立即重绘，不等待服务端回包；服务端回包用于纠正。

### 8.3 服务端处理

`ToggleFreightRouteC2S(routeId, enabled)`：

1. 校验玩家在线、维度有效。
2. 通过 `MtrNetwork` 快照确认该维度存在 `routeId`。
3. 更新 `FreightState.routes`。
4. `setDirty(true)`。
5. 广播 `FreightRoutesS2C(dimension, routeIds, revision)` 给所有玩家。
6. 记录日志：`player=..., dimension=..., route=..., enabled=...`。
7. 使 `PlanCache` 和 `StationCatalog` 失效。

权限：所有玩家可切换。服务端仍校验交路存在；不存在则拒绝并回滚客户端状态。

### 8.4 客户端同步

- 玩家登录：服务端发送当前维度 + 所有维度的货运交路（或按需发送）。
- 玩家切换维度：发送该维度集合。
- 收到 `FreightRoutesS2C`：替换本地集合，刷新已打开的 `EditRouteScreen` 复选框。
- 交路被删除：`MtrNetwork` 刷新时清理不存在的 ID；已在途包裹由孤儿回收处理。

---

## 9. 打包台

### 9.1 方块与车站绑定

放置时：

1. 服务端读取方块坐标，转换为 MTR `Position`（`Init.blockPosToPosition`）。
2. 调用 `Init.sendMessageC2S(GET_DATA, server, world, new DataRequest(uuid, pos, SEARCH_RADIUS), callback, DataResponse.class)`。
3. 回调已在服务端线程（`Init.sendMessageC2S` 内部用 `minecraftServer.execute` 包装）。
4. 将 `DataResponse` 转为 `ClientData`：

```java
ClientData clientData = new ClientData();
new DataResponse(new JsonReader(Utilities.getJsonObjectFromData(response)), clientData).write();
Station station = clientData.stations.stream()
        .filter(s -> s.inArea(position))
        .findFirst().orElse(null);
```

5. 找到车站：写入 `stationId`、`stationName`，登记到 `FreightState`（打包台本身不登记为货运站点）。
6. 未找到：破坏方块并退回物品，提示“此位置不在 MTR 车站范围内”。

绑定超时 5 秒；超时按未找到处理。绑定期间方块实体处于 `BINDING` 状态，拒绝打开 GUI。

### 9.2 GUI 布局

```text
┌──────────────────────────────────────────────┐
│ 打包台 · 中央车站                    [X]     │
├──────────────────────────────────────────────┤
│  ┌───┬───┬───┐   目的地：北港站              │
│  │ 1 │ 2 │ 3 │   方案：1 号线 → 2 号线       │
│  ├───┼───┼───┤   换乘：1 次                  │
│  │ 4 │ 5 │ 6 │   运费：7.00 元                │
│  ├───┼───┼───┤   余额：23.50 元              │
│  │ 7 │ 8 │ 9 │                               │
│  └───┴───┴───┘   [选择目的地] [选择方案]     │
│                                              │
│  输出： [ ]       [打包]                     │
│  拆包： [ ]       [拆包]                     │
├──────────────────────────────────────────────┤
│  玩家背包                                    │
└──────────────────────────────────────────────┘
```

- 输入：9 个槽（3×3），只接受普通物品，不接受包裹物品。
- 输出：1 个槽，只能由“打包”按钮写入。
- 拆包槽：1 个槽，只能放包裹物品。
- 目的地/方案按钮：打开独立 Screen。
- 运费/余额：服务端下发，客户端只读。
- 打包按钮：服务端校验全部条件后才执行。

### 9.3 打包流程

1. 玩家放入物品（至少 1 格非空）。
2. 点击“选择目的地” → 服务端返回车站目录（含状态、最低价、换乘次数）。
3. 选择可送达站 → 请求方案 → 服务端返回最多 3 条最低价方案。
4. 选择方案 → 客户端显示总价、分段明细、预计时间。
5. 点击“打包” → 发送 `PackC2S(pos, destStationId, planId, catalogRevision)`。
6. 服务端校验：
   - 打包台存在、已绑定车站、玩家在交互距离内。
   - 输出槽为空。
   - 输入槽至少 1 格非空；物品总 NBT 不超过配置上限。
   - 目的站存在、有货柜、方案仍有效（revision 匹配）。
   - 方案起点 == 打包台车站；终点 == 目的站；每段交路仍标记货运。
   - 运费可扣（见第 12 章）。
7. 扣费成功后：
   - 生成 `PackageOrder`，`status = STORED`，但先不写货柜。
   - 创建包裹 `ItemStack`，写入输出槽。
   - 清空输入槽。
   - 若创建/写入失败，立即退款并保留输入。
8. 玩家从输出槽取走包裹，放入本站货柜（或任意合法货柜）。

> 设计选择：打包台输出的是**真实包裹物品**，不是直接写入货柜。这样玩家可以检查、搬运、交易；放入货柜时才登记到 `FreightState`。如果服务器在输出槽阶段崩溃，包裹仍在方块实体 NBT 中，不会丢失。

### 9.4 包裹物品 NBT

根标签 `mtrfreight:package`：

| 键 | 类型 | 说明 |
|---|---|---|
| `id` | UUID | 包裹唯一 ID |
| `origin` | long | 始发站 ID |
| `originName` | String | 始发站名 |
| `dest` | long | 目的站 ID |
| `destName` | String | 目的站名 |
| `plan` | List | 分段行程 |
| `segment` | int | 当前段 |
| `farePaid` | int | 已付总运费（分） |
| `currency` | String | 货币 |
| `breakdown` | List<String> | 分段明细 |
| `createdAt` | long | 创建时间 |
| `items` | List<ItemStack> | 9 组物品（完整模式） |
| `display` | boolean | 兼容旧版展示物品；新物品始终为 `false` |

**货柜槽位也使用完整模式**。原因是原计划的轻量展示物品会在 shift-click、数字键交换、拾取交换或拖拽时被原版菜单逻辑复制进玩家背包，导致包裹内容丢失。货柜槽位由 `FreightState` 权威记账，`FreightContainerInventory#getItem` 每次从 `PackageOrder` 构建完整物品；服务端菜单在交换/取出时同步删除状态记录，放入时重新导入。

旧版 `display=true` 的物品不会再生成；如果世界里仍有，只作为不可运输的遗留物品显示提示。放入货柜时 `PackageNbt.readFull` 会拒绝它们。

从货柜取出时返回完整物品；放入货柜时读取完整物品并写入状态。

### 9.5 拆包

- 打包台增加“拆包”槽和按钮。
- 放入包裹（完整模式），点击拆包：
  1. 校验输出槽/输入槽/玩家背包空间。
  2. 把 `items` 先放回 9 个输入格，剩余放入玩家背包。
  3. 空间不足则拒绝，不删除包裹。
  4. 成功后删除包裹记录（如果它在 `FreightState` 中）并消耗物品。
- 已付运费不退。
- 在途包裹不是物品，不能拆。
- 拆包不要求目的站；任意打包台均可。

### 9.5.1 地面放置与拆包

- 完整包裹物品是 `BlockItem`，右键方块表面会放置 `mtr-freight:package_block`；方块实体保存完整包裹物品 NBT。
- 空手潜行右键（shift + 右键）已放置的包裹：读取包裹内容，把每个非空 `ItemStack` 作为 `ItemEntity` 以随机小速度散落在方块附近；随后移除包裹方块，包裹物品被消耗。
- 地面拆包同样**不退运费**；在途包裹（`IN_TRANSIT`）拒绝拆包；如果 `FreightState` 里还有同 UUID 的记录（复制物品场景），先删除状态记录再散落，避免复制。
- 普通破坏包裹方块会把完整包裹物品掉回地面，不散落内容；空白/旧版展示包裹不可放置。
- 该功能不替代打包台拆包：打包台仍可把物品放回输入格/玩家背包，地面拆包只散落到地面。

### 9.6 打包校验清单

| 检查 | 失败提示 |
|---|---|
| 打包台已绑定车站 | `gui.mtr-freight.error.not_in_station` |
| 玩家在交互距离内 | `gui.mtr-freight.error.too_far` |
| 输出槽为空 | `gui.mtr-freight.error.output_occupied` |
| 输入非空 | `gui.mtr-freight.error.empty_input` |
| 物品 NBT 未超限 | `gui.mtr-freight.error.package_too_large` |
| 目的站有货柜 | `gui.mtr-freight.error.no_container` |
| 方案仍有效 | `gui.mtr-freight.error.plan_expired` |
| 目的地可达 | `gui.mtr-freight.error.unreachable` |
| 运费可扣 | `gui.mtr-freight.error.insufficient_balance` |
| 本站有货柜 | `gui.mtr-freight.error.origin_no_container` |

> 本站没有货柜时，打包台仍可打开，但“打包”按钮禁用，并提示先放置货柜。

---

## 10. 货柜

### 10.1 方块与绑定

- 放置时与打包台相同的车站查询流程。
- 成功后：
  - 生成 `containerId`（UUID）。
  - 写入 `FreightState.containers`。
  - 方块实体保存 `containerId`、`stationId`、`stationName`。
  - 触发一次 `PendingQueue` 重试（本站可能有等待中的包裹）。
- 失败：破坏方块并退回物品，提示不在车站内。
- 同一车站可以有多个货柜；包裹按“目的站”选择任意有空位的货柜，优先最近/最早创建的货柜。

### 10.2 虚拟库存

`FreightContainerInventory implements Inventory`：

| 方法 | 行为 |
|---|---|
| `size()` | 27 |
| `getItem(slot)` | 读取 `slots[slot]` → `PackageOrder` → 构建完整模式 `ItemStack` |
| `removeItem(slot, count)` | 只允许 `count == 1`；从状态删除包裹，返回完整模式物品 |
| `setItem(slot, stack)` | 空物品 = 取出并删除状态；完整包裹 = 校验后导入/替换状态 |
| `setChanged()` | 标记 `FreightState` dirty |
| `isEmpty()` | 所有槽为 null |
| `canPlaceItem(slot, stack)` | 是完整包裹，且满足当前位置/行程规则 |

关键点：

- `getItem` 必须**无副作用**，不能因为 GUI 刷新而生成新包裹。
- 槽位里始终是完整包裹物品；货柜槽位不再使用轻量展示物品。原版菜单的 shift-click、数字键交换、拾取交换和拖拽会复制/替换槽位堆，轻量物品会在这些路径中丢失内容。
- 交换/替换时，原版菜单已经把旧包裹移到玩家光标或快捷栏；`setItem` 先 `takePackage` 删除旧状态（不进入缓冲队列），再 `importPackage` 写入新包裹。重复 UUID 会被拒绝。
- 取出时先删状态再返回物品；物品离开货柜后以 NBT 为权威。玩家丢弃、死亡掉落等行为由原版物品机制处理。
- 货柜不实现 `InventoryProvider` / `SidedInventory`，漏斗和管道无法访问。
- `FreightContainerMenu#clicked` 拦截货柜槽位的创造模式 `CLONE`，并拒绝把非包裹/位置不符的包裹交换进货柜槽位，避免状态与物品复制。

### 10.3 包裹放入规则

包裹只能放入“它当前应该在的车站”的货柜：

| 包裹状态 | 允许放入的车站 |
|---|---|
| 未开始第一段 | 始发站 |
| 中转等待 | 当前段的上车站（即中转站） |
| 已送达 | 目的站 |
| 在途 | 不能放入任何货柜 |

这样可以防止玩家把包裹搬到另一个站，绕过已付费方案或伪造中转。玩家可以把包裹作为物品携带，但不能随意塞进货柜。

### 10.4 破坏货柜

- 破坏时：
  1. 读取 `ContainerRecord`。
  2. 槽内所有包裹转 `PENDING`，`reason = CONTAINER_REMOVED`，车站 = 货柜绑定站。
  3. 从 `FreightState.containers` 删除记录。
  4. 方块正常掉落自身。
- 包裹不掉落为物品，避免被复制或丢失；它们进入缓冲队列，放下新货柜后自动回填。
- 若货柜在区块卸载时被外部手段移除（如 WorldEdit），区块加载时校验并执行同样逻辑。

### 10.5 待处理队列

`FreightState.pending` 按 `stationId` 保存 `List<PendingEntry>`：

| 字段 | 说明 |
|---|---|
| `packageId` | 包裹 UUID |
| `reason` | `CONTAINER_FULL` / `CONTAINER_REMOVED` / `NO_CONTAINER` / `RESTART` / `VEHICLE_LOST` |
| `since` | 进入队列时间 |

重试时机：

- 服务端每 5 秒一次。
- 货柜放置时立即一次。
- 货柜取出包裹后立即一次。
- 区块加载时一次。

重试逻辑：

1. 取本站所有 `PENDING` 包裹，按 `since` 升序。
2. 找本站有空位的货柜。
3. 对每个包裹：
   - 若 `segmentIndex == plan.size()` → 目标状态 `DELIVERED`。
   - 否则 → 目标状态 `STORED`（在中转站等待下一段）。
   - 写入货柜槽位，删除 `pending` 项。
4. 没有空位则保留。

### 10.6 货柜 GUI

```text
┌──────────────────────────────────────────────┐
│ 货柜 · 中央车站                    [X]       │
│ 本站待处理：2 个包裹                          │
├──────────────────────────────────────────────┤
│  ┌───┬───┬───┬───┬───┬───┬───┬───┬───┐      │
│  │   │   │   │   │   │   │   │   │   │      │
│  ├───┼───┼───┼───┼───┼───┼───┼───┼───┤      │
│  │   │   │   │   │   │   │   │   │   │      │
│  ├───┼───┼───┼───┼───┼───┼───┼───┼───┤      │
│  │   │   │   │   │   │   │   │   │   │      │
│  └───┴───┴───┴───┴───┴───┴───┴───┴───┘      │
├──────────────────────────────────────────────┤
│  玩家背包                                    │
└──────────────────────────────────────────────┘
```

- 标题：`block.mtr-freight.freight_container.title` + 车站名。
- 副标题：本站待处理数量。
- 包裹 tooltip：
  - 始发 → 目的
  - 当前段：`等待 1 号线 往 东门站`
  - 或 `已到达`
  - 运费
  - 物品组数
- 货柜界面不提供“远程取件”；必须到现场。

### 10.7 不支持自动化

- 货柜和打包台都不暴露 `InventoryProvider`。
- 漏斗、漏斗矿车、Create 传送带、Pipez 等无法抽取/插入。
- 这是第一版的明确限制；后续如需自动化，可增加“货运接口”方块，单独设计权限和过滤。

---

## 11. 目的地与运输方案

### 11.1 车站目录

打包台请求目录时，服务端返回**当前维度所有 MTR 车站**，每个站一个状态：

| 状态 | 条件 | 可选 | 文案 |
|---|---|---|---|
| `DIRECT` | 有货柜，存在直达货运方案 | 是 | 货运直达 |
| `TRANSFER` | 有货柜，存在换乘方案 | 是 | 需换乘 N 次 |
| `NO_CONTAINER` | 没有登记货柜 | 否 | 此站未设货运站点 |
| `NO_FREIGHT_ROUTE` | 没有任何货运交路经过 | 否 | 此站未有货运线路经过，有可能要换乘 |
| `UNREACHABLE` | 有货柜且有货运线经过，但搜不到方案 | 否 | 此站无可用货运方案 |

排序：

1. `DIRECT`（按最低价升序）
2. `TRANSFER`（按最低价升序）
3. `UNREACHABLE`
4. `NO_CONTAINER`
5. `NO_FREIGHT_ROUTE`

同组按站名排序。客户端提供搜索框，按站名/拼音首字母过滤（v1 只做包含匹配）。

### 11.2 图模型

- **换乘组**：MTR 的 `Station.connectedStations` 会把包围盒相交的车站区域连成一组。货运把整个连通组视为同一个换乘站：图节点使用组内 canonical ID（并查集最小根），组内任意车站有货柜，整组都算有货柜。
- **节点**：有货柜的换乘组。始发站必须在有货柜的组内，否则不能打包。
- **边**：一条已标记货运的交路，从 `A` 组到 `B` 组，且停站在交路顺序中位于其前。边上仍保存实际的上/下车站 ID（`boardStationId`/`alightStationId`），运行时按连通组匹配。
- **边权**：该段经 MTRFares 计算出的票价（分）。无 MTRFares 时用里程作为权重。
- **约束**：
  - 同一条方案中不重复经过同一交路。
  - 同一条方案中不重复经过同一换乘组（起点/终点除外）。
  - 默认不限段数（`maxSegments = 0`）；可通过配置设置上限，防止异常长链。
  - 换乘组必须有货柜。
  - 只使用当前维度、已标记货运的交路。

> 同一车站的不同站台天然共享车站 ID；相交的多个车站区域（例如 3 号站与 4 号站包围盒相交）由 `connectedStations` 合并为一组，因此 Y 线停在 3 号站台、X 线停在 4 号站台时，仍可识别为同一次换乘。

> “不限换乘”指默认不设固定段数上限；通过“不重复交路/车站”、节点数和时间预算保证搜索收敛。绕圈只会增加费用，不会进入最低价前 3。

### 11.3 搜索算法

使用优先队列按累计票价扩展：

```text
Input: origin, destination, graph, limit=3
Output: up to 3 cheapest plans

pq.push(PartialPlan(station=origin, cost=0, segments=[], usedRoutes={}, usedStations={origin}))
best = []

while pq not empty:
    if expanded > nodeLimit or elapsed > timeLimit: break
    p = pq.pop()
    if p.station == destination:
        best.add(p)
        if best.size() == limit: break
        continue
    if maxSegments > 0 and p.segments.size() >= maxSegments: continue
    for edge in graph.edgesFrom(p.station):
        if edge.route in p.usedRoutes: continue
        if edge.to in p.usedStations: continue
        if best.size() == limit and p.cost + edge.fare >= worst(best): continue
        pq.push(p + edge)
```

细节：

- 优先队列按 `cost` 升序；同价按 `segments.size()` 升序，再按 `duration` 升序。
- 每个 `PartialPlan` 保存不可变的 `usedRoutes`/`usedStations`（小集合，复制成本可接受）。
- 节点上限默认 50,000；时间上限默认 100 ms。达到上限返回当前最优结果。
- 结果去重：按 `(routeId, boardStationId, alightStationId)` 序列去重。
- 最多返回 3 条；不足 3 条返回实际数量。
- 每条方案分配稳定 `planId`：`SHA-256(origin|dest|segments|revision)` 的前 16 字节，或 64 位哈希。客户端回传 `planId`，服务端从缓存取。

### 11.4 费用计算

每个交路有一个 `customPricing` 标志（默认 `true`），决定该段使用哪套运价：

- **独立货运定价（`customPricing = true`，默认）**：
  - 每条交路有自己的基础价、每公里价、最低价、最高价；默认值取 `config/mtr-freight.json` 的 `freight*` 字段。
  - 在 MTR 路线编辑界面点击“费用设置...”打开 `FreightPricingScreen`，按交路修改这四个值。
  - 费用设置支持“复制票价/粘贴票价”：剪贴板格式为 `基础价,每公里,最低价,最高价`（单位分），可把一条交路的票价快速粘贴到另一条。
  - 结果夹在该交路的最低价与最高价之间（最高价 0 表示不限）。
  - 适合客货混运交路，避免直接套用客运票价。
- **MTRFares 路线规则（`customPricing = false`）**：
  - 用 `dimension + "/" + routeHexId` 作为 `routeKey`。
  - 构造 `Journey`，把本段经过的车站、里程写入。
  - 调用 `FareEngine.compute(config, config.findRuleForKey(routeKey), routeKey, routeName, journey)`。
  - MTRFares 的路线组/站点加价/车型倍率全部生效。

两套模式都会在最后乘以**物品数量倍率**：

```text
multiplier = max(1, units × freightMultiplierPercent / 100)
units = 物品总数（ITEM，默认）或占用输入格数（STACK）
```

例如默认 `ITEM` + 100%：1 个物品 1×，2 个物品 2×，64 个物品 64×。倍率同时用于目录报价、方案总价、打包扣费和方案缓存键；输入数量变化后客户端会清空旧方案并重新请求目录。

- 每段总价 = `applyMultiplier(段票价, multiplier)`，方案总价 = 所有段之和。
- 显示用 `FareEngine.format(config, cents)`，货币符号取 `config.currency`。
- 若某段报价失败（`fareKnown=false`），该段按 0 计并在方案中标记“运费未知”；MTRFares 未配置的路线按 MTRFares 的 `chargeUnconfigured` 规则处理。

### 11.5 里程来源（0.3.2 实现）

1. `MtrDataAccess.routeInfo` 读取 `Route.getRoutePlatforms()` 构造货运停站时记录每个停站对应的 `routePlatformIndex`，再调用 `RailRouteDistance.stopDistances(route, indices)`。
2. 从 `Route.depots` 遍历服务该交路的 `Depot`（跳过 `null`）：按 `Depot.writeRouteCache()` 规则由 `Depot.routes` 与各交路站台顺序重建 `platformsInRoute`，并把目标交路的每个 `routePlatformIndex` 映射到车厂站台序列下标。
3. 读取 `Depot.getPath()` 的 `PathData` 列表，按顺序累加 `PathData.getRailLength()`；首段为第一个站台轨道，其末端为序列第 0 个停靠点；之后每个 `getSavedRailBaseId() != 0` 的停靠段按顺序校验平台 ID 与数量，记录其累计末端里程。只有整套路径与当前车厂站台序列一致时才采用。
4. 每个货运停站取对应平台序列下标的累计里程；`FreightPlanner.distanceAlong(stops, from, to)` 返回 `to.routeDistanceMeters - from.routeDistanceMeters`。
5. 若交路未分配车厂、车厂路径为空/尚未生成、长度含非有限数或序列校验失败，则回退为站心坐标直线距离逐段求和（保持旧行为）。
6. 不在 `MtrDataAccess` 层额外缓存里程：每次从实时 MTR 数据计算，车厂路径重新生成或交路编辑后立即生效；`FreightPlanner` 已有的 5 分钟方案缓存与 30 秒目录缓存保持不变，缓存键/失效逻辑不变。

> 0.3.1 及更早版本的 `FreightPlanner.distanceAlong` 实际只按站心坐标计算直线距离，`Depot.getPath()` 未被使用；0.3.2 修复了该问题。

### 11.6 方案缓存

- `PlanCache` 保存 `planId -> PlanQuote`，TTL 2 分钟。
- `catalogRevision` 在以下情况自增：
  - 货运交路标记变化。
  - 货柜新增/删除。
  - MTR 网络快照刷新后交路/车站变化。
  - MTRFares 配置重载。
- `PackC2S` 携带 `catalogRevision`；不匹配则拒绝，要求重新选方案。
- 方案过期但包裹已生成：包裹内的 `plan` 是快照，仍按快照执行；不会因为后续路网变化而失效。

### 11.7 预计时间

- 当前实现（与代码一致）：`PlanQuote.durationMinutes = 方案总里程 / 720.0`，即按 720 米/分钟（约 43.2 km/h）换算；`PlanSegment` 本身不单独保存时长。
- 里程改为实际线路里程后，预计时间随线路长度同步变化；尚未叠加 `Route.durations`、停站时间或换乘等待。

---

## 12. 运费与 MTRFares 接入

### 12.1 适配层

```java
public interface FareProvider {
    boolean available();
    String currency();
    int balance(ServerPlayer player);
    Quote quoteSegment(ServerLevel level, MtrDataAccess.RouteInfo route,
                       int boardIndex, int alightIndex, double distanceMeters,
                       boolean customPricing, double itemMultiplier);
    ChargeResult charge(ServerPlayer player, int totalCents, String reason,
                        int legs, List<String> breakdown);
    void refund(ServerPlayer player, int totalCents, String reason);
}
```

- `MtrFaresFareProvider` 是唯一实现，`FareService` 直接实例化，不再有 `NoopFareProvider`。
- `available()` 只检查 `MtrFaresMod.getConfig() != null`；正常情况下硬依赖保证非空。
- 所有 MTRFares 调用都在服务端线程。
- `Quote` 同时携带金额、是否已知和明细；`ChargeResult` 携带是否成功、是否实际扣费、错误键和扣后余额。

### 12.2 计费

- 每段按 `customPricing` 选择独立货运公式或 MTRFares 路线规则，再把结果乘以物品数量倍率。
- 独立货运：`FreightPricing.customBaseCents(distance, route.pricing())` → `applyMultiplier`；四条价格参数来自该交路的 `FreightRoute`。
- MTRFares 规则：`FareEngine.compute` → `applyMultiplier`；路线组、站点加价、车型倍率由 MTRFares 处理。
- 使用 `FareEngine.format(config, cents)` 生成显示文本，货币符号取 `config.currency`。
- 若 `chargeEnabled == false`：显示总价但不扣费，`charged=false`。
- 若 `allowNegative == true`：余额不足也允许扣成负数。
- 若 `allowNegative == false` 且余额不足：拒绝打包。
- 数量倍率默认 `ITEM` + 100%：1 个物品 1×，2 个物品 2×；`STACK` 模式按占用输入格数计。

### 12.3 扣费

打包时一次扣清：

```java
final FareConfig config = MtrFaresMod.getConfig();
if (!config.chargeEnabled) {
    return ChargeResult.ok(false, balance(player));
}
final int balance = balance(player);
if (!config.allowNegative && balance < totalCents) {
    return ChargeResult.fail("gui.mtr-freight.error.insufficient_balance");
}
JourneyManager.setBalance(player, balance - totalCents);
JourneyManager.recordPayment(
        player.getUUID(),
        "Freight " + originName + " -> " + destinationName,
        totalCents,
        plan.size(),          // legs
        breakdown             // 每段交路摘要
);
```

- `recordPayment` 的第 4 个参数是**段数（legs）**，不是余额。
- 每次打包写一条账单；账单 `reason` 使用英文 `Freight origin -> destination`，`breakdown` 写入每段交路摘要。
- 扣费成功后立即创建包裹；若创建失败，调用 `refund` 恢复余额。
- 已付费包裹再次装车不重复扣费。

### 12.4 退款

- 仅用于“扣费后打包失败”的补偿。
- MTRFares 的 `recordPayment` 忽略 `amount <= 0`，无法写负数退款记录；退款只恢复余额并写模组日志。
- 重启返还、列车消失、拆包、取消运输均**不退款**。
- 已付费包裹再次装车不重复扣费。

### 12.5 MTRFares 硬依赖与定价模式

- MTRFares 1.2.2 必须安装；未安装时 Fabric 在启动阶段拒绝加载，不提供“免费打包”回退。五个 Fabric 目标全部接入同一钱包/账单后端。
- 每个交路在 MTR 路线编辑界面有两个复选框：
  - “货运交路”：是否允许该交路承运包裹。
  - “独立货运定价”：`true` 用 mtr-freight 的货运公式（默认，客货混运必须使用）；`false` 用 MTRFares 的路线规则/路线组。
- 旧存档没有 `customPricing` 字段时默认 `true`，避免升级后客货混运交路突然套用客运票价。
- 切换复选框会立即失效方案缓存并广播给同维度所有玩家。

### 12.6 版本兼容

- 以 `MTRFares-1.2.2-<mc>Fabric.jar` 为准：
  - `MtrFaresMod.getConfig()`
  - `FareConfig.findRuleForKey(String routeKey)`
  - `FareConfig.findGroupForKey(String routeKey)`
  - `FareEngine.compute(FareConfig, RouteRule, String routeKey, String ruleName, Journey)`
  - `FareEngine.format(FareConfig, int cents)`
  - `JourneyManager.getBalance(org.mtr.mapping.holder.ServerPlayerEntity)`（用 MTR 映射包装类）
  - `JourneyManager.setBalance(org.mtr.mapping.holder.ServerPlayerEntity, int)`
  - `JourneyManager.recordPayment(UUID, String reason, int cents, int legs, List<BillSnapshot.BreakdownLine>)`
  - `FareEngine.FareResult.breakdown` 为 `List<BillSnapshot.BreakdownLine>`
- 1.1.x 的余额接口是 UUID 版本，不做兼容；1.2.0 的 `List<String>` 明细在 1.2.2 已改为 `BreakdownLine`，适配器负责转换。
- `fabric.mod.json` 要求 `mtrfares >=1.2.2`（硬依赖）。
- 若未来 MTRFares 改接口，只需改 `MtrFaresFareProvider`，不影响核心逻辑。

---

## 13. 到站与装卸

### 13.1 Mixin 注入

目标类：`org.mtr.core.data.Vehicle`。

```java
@Mixin(Vehicle.class)
public abstract class VehicleMixin {

    @Inject(method = "simulateStopped", at = @At("HEAD"))
    private void mtrfreight$onStopped(long millisElapsed, ObjectArrayList<?> positions,
                                       int currentIndex, CallbackInfo ci) {
        VehicleExtraData data = ((Vehicle) (Object) this).vehicleExtraData;
        if (currentIndex < 0 || currentIndex >= data.immutablePath.size()) return;
        if (data.immutablePath.get(currentIndex).getStopIndex() < 0) return;
        mtrfreight$stoppedAtPlatform = true;
        mtrfreight$stoppedPathIndex = currentIndex;
    }

    @Inject(method = "simulate", at = @At("RETURN"))
    private void mtrfreight$afterSimulate(long millisElapsed, ObjectArrayList<?> positions,
                                          Long2LongAVLTreeMap times, CallbackInfo ci) {
        if (!mtrfreight$stoppedAtPlatform) return;
        mtrfreight$stoppedAtPlatform = false;
        Vehicle self = (Vehicle) (Object) this;
        VehicleExtraData data = self.vehicleExtraData;
        if (!self.getIsOnRoute()) return;
        long routeId = data.getThisRouteId();
        if (routeId == 0) return;
        PathData path = data.immutablePath.get(mtrfreight$stoppedPathIndex);
        long platformId = data.getThisPlatformId() != 0
                ? data.getThisPlatformId() : path.getSavedRailBaseId();
        StopEventQueue.offer(new StopEvent(
                self.getId(), SimulatorContext.getDimension(), routeId,
                data.getThisStationId(), platformId, mtrfreight$stoppedPathIndex,
                self.getDepartureIndex(), data.immutableVehicleCars.size(),
                data.getIsTerminating(), ""));
    }

    @Inject(method = "simulateMoving", at = @At("HEAD"))
    private void mtrfreight$onMoving(long millisElapsed, ObjectArrayList<?> positions,
                                      int currentIndex, CallbackInfo ci) {
        mtrfreight$stoppedAtPlatform = false;
        StopEventQueue.onMoving(((Vehicle) (Object) this).getId());
    }
}
```

要点：

- `Vehicle` 不继承 `VehicleExtraData`；通过 `vehicle.vehicleExtraData` 访问。
- MTR 在 `simulate()` 内先调用 `simulateStopped`，随后在 `writeVehiclePositions` 里刷新 `VehicleExtraData.thisRouteId/thisStationId/thisPlatformId`。因此**不能在 `simulateStopped` 的 HEAD 读取这些字段**，否则会拿到上一站的路线/车站，晚一 tick 才正确。实际实现是在 `simulateStopped` HEAD 记录 `pathIndex`，在 `simulate` RETURN 读取刷新后的字段并投递事件。
- 停站路径的 `path.getSavedRailBaseId()` 在真实站台停靠时也可能是 0；不要用它判断是否站台。用 `path.getStopIndex() >= 0` 判断停站，用 `VehicleExtraData.getThisPlatformId()` 取站台；为 0 时再回退到 path 的 `savedRailBaseId`。
- `simulateStopped` 在停站期间**每 tick 调用**，必须去重。
- `currentIndex` 是当前 `PathData` 在 `immutablePath` 中的下标；`pathIndex` 只用于去重和日志，不参与车站/路线解析。
- 只捕获 `long`/`int`/`String`，不持有 `Vehicle` 引用。
- 维度从 `SimulatorContext` 的 `ThreadLocal` 读取；它由 `Simulator.tick()` HEAD 设置、RETURN 清除。
- MTR 单线路车辆到达终点后常常直接进入车厂，不产生终点站台事件。`simulateInDepot` HEAD 在 `getIsOnRoute()` 仍为 `true` 的首帧置 `terminalPending`，并投递一次 `pathIndex = -1` 的终到事件。路线与发车索引无法在该帧从车辆读取（MTR 下一 tick 才刷新），因此在最近一次真实站台停站时记住 `lastPlatformRouteId` / `lastPlatformDepartureIndex`；对象重建后才回退到 `previousRouteId`。

### 13.2 `StopEvent` 字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `vehicleId` | `long` | 车辆 ID |
| `dimension` | `String` | 维度 |
| `routeId` | `long` | 当前交路 |
| `stationId` | `long` | 当前车站（可能为 0，由服务端用站台回退解析） |
| `platformId` | `long` | 当前站台 |
| `pathIndex` | `int` | `immutablePath` 下标 |
| `routeStopIndex` | `int` | 车辆当前在交路站序中的位置（`VehicleExtraData.getStopIndex()`） |
| `departureIndex` | `long` | 本次发车索引；同一停站的终到/站台事件共享该值，去重按它分组 |
| `carCount` | `int` | 车厢数 |
| `terminating` | `boolean` | 是否终到 |
| `routeName` | `String` | 预留，当前为空 |

### 13.3 去重

- 队列层按 `departureIndex` 分组：同一辆车在同一次发车内，以 `(stationId, platformId, routeStopIndex)` 为键，只投递一次；下一次发车自动换新分组。停站速度抖动产生的重复 `simulateStopped` 会被同一键抑制，不需要时间窗口。
- 服务端层在终到事件解析出真实车站后，再以 `(stationId, routeStopIndex)` 在同一 `departureIndex` 内合并终到/站台事件。MTR 模拟追赶时两者会交替出现，这个二次去重避免大量重复 `handleStop`。
- 终到事件用 `pathIndex = -1` 标记，服务端按交路最后一个站台解析。MTR 的路线数据在末尾重复一次首站（例如 X 线站序为 `2 → 4 → 2`、Y 线为 `1 → 2 → 3 → 1`），所以 `stops().get(size - 1)` 就是实际终点。
- 终到事件与站台停站事件共享 `departureIndex`，但去重标记分开：`HandledDeparture.terminalHandled` 单独记录终到，避免终到被同一次发车的站台事件吞掉；`departureIndex` 取最近一次站台停站记住的值，而不是车厂里的 `-1`。
- 停站路径（车厂/信号）若 `routeId == 0` 或 `stationId == 0`，在投递前跳过。
- 装/卸货匹配只看 `(routeId, stationId)`，不比较运行时的 `routeStopIndex` 与计划里的 `boardIndex/alightIndex`；MTR 的环形路线会把回到起点的那次停站归一为 `stop=0`，强行比较序号会漏卸货。

### 13.4 卸货

服务端消费 `StopEvent` 时，先卸货：

```text
for each package in state.packages where status == IN_TRANSIT
        and vehicleId == event.vehicleId
        and plan[segmentIndex].routeId == event.routeId
        and sameStationGroup(plan[segmentIndex].alightStationId, event.stationId):

    if event.terminating and !sameStationGroup(alight, event.stationId): continue

    if segmentIndex + 1 == plan.size():
        targetStatus = DELIVERED
        targetStation = destStationId
        nextSegment = plan.size()
    else:
        targetStatus = STORED
        targetStation = event.stationId
        nextSegment = segmentIndex + 1

    tryInsertIntoContainer(targetStation, package, targetStatus, nextSegment)
    else addPending(targetStation, package, CONTAINER_FULL)
```

- 卸货**不看交路是否仍标记货运**；已经装上的包裹继续送完。
- 如果列车当前交路与包裹当前段不匹配（车辆被改派），在下一次停站时卸下，转 `PENDING`，目标为当前段上车站，`segmentIndex` 不变。
- 卸货顺序按 `loadedAt` 升序，先装先卸。
- 中转匹配按连通组进行：包裹在 3 号站台卸下后，可以放入同组 4 号站的货柜；`currentStationId` 记录实际落货站，下一段仍可按组从任一成员站台装车。

### 13.5 装货

卸货完成后装货：

```text
if !state.isFreightRoute(dimension, event.routeId): return
capacity = event.carCount * config.packagesPerCar
used = count(packages where status == IN_TRANSIT and vehicleId == event.vehicleId)
free = capacity - used
if free <= 0: return

candidates = packages where:
    status == PENDING
    dimension == event.dimension
    segmentIndex < plan.size()
    plan[segmentIndex].routeId == event.routeId
    sameStationGroup(plan[segmentIndex].boardStationId, event.stationId)
    package is at any station of the same group (container or pending)

sort candidates by createdAt asc
for each candidate until free == 0:
    remove from container/pending
    status = IN_TRANSIT
    vehicleId = event.vehicleId
    loadedAt = now
    write state
```

要点：

- 只装“当前段 routeId == 到站事件 routeId，且当前段上车站与到站同属一个连通组”的包裹。
- 还要匹配计划上车站在当前交路中的站台：`boardIndex` 对应的 `RouteStop.platformId` 必须等于本次停靠站台。这样同一车站被同一条交路多次经过时，包裹不会在错误班次提前装车。路线编辑后站台对不上时放行，避免旧计划卡死。
- 扫描范围覆盖连通组内所有成员车站的货柜/缓冲；同一组内任一货柜有包裹都能被本站台列车装走。
- 容量 = 车厢数 × `packagesPerCar`（默认 9）。
- 先装先出（FIFO），避免老包裹饿死。
- 同一 tick 多列车到同一站：按事件顺序处理，先到先装。
- 终到列车：`terminating == true` 时不装货；已在车上的包裹回到当前段上车站。
- 环线：同一车辆再次到站属于新的 `departureIndex`，队列会重新投递；是否可装取决于计划段的 `boardStationId`/`alightStationId`。当前方案搜索只按交路顺序生成前向段，绕回段尚未生成。

### 13.6 中转

- 包裹在中转站卸下后，`segmentIndex++`，`status = STORED` 或 `PENDING`。
- 下一段的上车站就是当前站；下一段的交路是 `plan[segmentIndex].routeId`。
- 同一连通组内换乘时，下一段的上车站可能是组内另一个车站区域（例如在 3 号站台卸货、到 4 号站台上车）；装/卸货与货柜查找都按组匹配。
- 中转站货柜满时进入 `PENDING`，列车到站仍可从缓冲装车（装货候选包含 `PENDING`）。
- 玩家可以从中转站货柜取出包裹；取出后包裹变成物品，`segmentIndex` 保留。放回同一中转站货柜可以继续；放到其他站会被拒绝。

### 13.7 环线与重复到站

- `nextStationIds` 按 `immutablePath` 顺序生成；环线会包含当前站之后的所有站，包括绕回起点后的站。
- 去重按 `departureIndex` 分组；同一发车内按 `(stationId, platformId, routeStopIndex)` 去重。环线每圈到站会产生新的 `departureIndex`，因此不会把下一圈的到站当成重复事件。
- 如果目的站在当前圈已经过去、下一圈才到，`nextStationIds` 仍包含它（因为路径是完整一圈），可以装车；但预计时间按下一圈计算。

### 13.8 多列车与容量

- 每个包裹同一时间只能属于一个 `vehicleId`。
- 装货前再次检查 `status`，避免同一 tick 被两列车重复装。
- 容量按车辆实时计算；列车缩短/加长时，已装包裹不强制卸下，只影响后续装货。
- 若 `carCount == 0`（异常），不装货。

---

## 14. 异常恢复与对账

### 14.1 服务器重启

**要求：在途货物必须在下次开机时安全返还始发站，不能丢失或复制。**

流程：

1. 世界加载，`FreightState` 从 `mtr_freight.dat` 读取。
2. 服务端 `SERVER_STARTED` 后，`RecoveryService` 扫描所有 `IN_TRANSIT` 包裹：
   - `status = PENDING`
   - `reason = RESTART`
   - `containerId = null`
   - `vehicleId = 0`
   - `segmentIndex = 0`
   - 目标车站 = `originStationId`
3. 放入始发站货柜：
   - 有空位 → `STORED`。
   - 无空位/无货柜/区块未加载 → 留在 `PENDING`，每 5 秒重试。
4. 已付运费保留，不退款、不重复扣费。
5. 已经在中转站货柜/缓冲中的包裹**不返还**，留在原地等下一段。

边界：

- 始发站货柜被拆：包裹在始发站 `PENDING`，等新货柜。
- 始发站被删除：包裹仍保留在 `PENDING`，管理员可用命令导出/返还；不会自动删除。
- 重启时区块未加载：`FreightState` 不依赖区块，包裹先入 `PENDING`；区块加载后重试入柜。
- 同组目的地：已送达包裹可能放在与目的站同组的另一个站台货柜；世界加载时 MTR 分组数据尚未就绪，`stateForStation` 对最后一段已 `DELIVERED` 的包裹保持已送达，避免重载后被误标为 `PENDING`。

### 14.2 列车运行中被删除

- `SimulatorMixin` 每秒遍历所有 `Siding.vehicles`，把 `(vehicleId, dimension, onRoute, thisRouteId, timestamp)` 写入并发快照表。**进库等待的车辆仍保留在 `siding.vehicles` 中**，所以快照会持续刷新。
- 服务端只在以下情况判定车辆丢失：
  - 快照表中从未出现过该 `vehicleId`（刚装车、尚未到下一次快照），或
  - 该车辆的快照超过 **45 秒**没有刷新。
- 只有在快照存在且 `seen.onRoute() == true && routeId != 0` 时，才额外校验路线/维度不匹配；车辆进库、等待发车、交路切换期间 `onRoute == false` 或 `routeId == 0` **不判丢失**。
- 确认丢失后，该车所有 `IN_TRANSIT` 包裹转 `PENDING`，目标 = 当前段 `boardStationId`，`segmentIndex` 不变，`reason = VEHICLE_LOST`。
- 保留已完成的中转，不回到始发站。
- 车辆重新出现（如被重新部署）不会自动恢复；包裹已在缓冲队列，按正常流程重新装车。
- 45 秒阈值覆盖模拟线程短暂卡顿和区块加载；真正的删除/改派会在超时后回退，不会把库内等待误判为消失。

### 14.3 货柜被拆/满

- 拆：见 10.4；包裹转 `PENDING`，不丢失。
- 满：卸货/投递时找不到空位，转 `PENDING`；有空位后自动回填。
- 目的站没有货柜：包裹留在 `PENDING`，等货柜；不会掉在地上。

### 14.4 区块加载校验

区块加载时：

1. 找到所有 `FreightContainerBlockEntity`。
2. 若 `containerId` 不在 `FreightState.containers`：重新登记（空货柜）或标记无效。
3. 若 `FreightState` 有记录但方块不是货柜：把槽内包裹转 `PENDING`，删除记录。
4. 触发一次本站 `PendingQueue` 重试。

### 14.5 对账规则

| 场景 | 处理 |
|---|---|
| 状态有包裹，货柜槽没有 | 以状态为准，补回第一个空槽；无空位则转 `PENDING` |
| 货柜槽有 UUID，状态没有 | 清空槽位（幽灵槽） |
| 玩家背包有包裹物品，状态同 UUID 存在 | 以状态为准，删除物品，提示玩家 |
| 状态有 `IN_TRANSIT`，车辆不存在 | 快照缺失或超过 45 秒未刷新后转 `PENDING`；库内等待不转 |
| `segmentIndex` 越界 | 修正为 `plan.size()`；若已在目的站则 `DELIVERED`，否则转 `PENDING` |
| `plan` 为空 | 删除包裹并记录错误日志（不应发生） |
| 运费为负/异常 | 修正为 0 并记录日志 |

### 14.6 崩溃窗口

- 包裹从货柜取出：先删状态，再给物品；同一 tick 内完成。
- 包裹放入货柜：先写状态，再消耗物品；同一 tick 内完成。
- 极端情况下（tick 内崩溃）可能产生“状态已删但物品未发出”或“物品已消耗但状态未写”。通过登录对账和 `FreightState` 的 `journal` 字段降低风险：
  - 每次移动写一条 `lastMutation`（packageId、from、to、tick）。
  - 启动时若发现 `lastMutation` 未完成，按“目标优先”修复。
- v1 先实现 UUID 对账；`journal` 作为增强项，若实现成本高可后置。

---

## 15. 网络协议

使用 Fabric Networking API v1（`ServerPlayNetworking` / `ClientPlayNetworking`），所有包实现 `FabricPacket` 或自定义 `PacketByteBuf` 编解码。

| 包 | 方向 | 字段 | 说明 |
|---|---|---|---|
| `ToggleFreightRouteC2S` | C→S | `routeId: long`, `enabled: boolean` | 切换货运交路 |
| `FreightRoutesS2C` | S→C | `dimension: String`, `routeIds: long[]`, `revision: int` | 同步货运交路集合 |
| `RequestCatalogC2S` | C→S | `pos: BlockPos` | 请求打包台目的地目录 |
| `CatalogS2C` | S→C | `originStationId`, `revision`, `entries[]` | 车站目录 + 状态 + 最低价 |
| `RequestPlansC2S` | C→S | `pos`, `destStationId`, `revision` | 请求具体方案 |
| `PlansS2C` | S→C | `origin`, `dest`, `revision`, `plans[]` | 最多 3 条方案 |
| `PackC2S` | C→S | `pos`, `destStationId`, `planId`, `revision` | 打包 |
| `PackResultS2C` | S→C | `status`, `messageKey`, `fareCents`, `balanceCents` | 打包结果 |
| `UnpackC2S` | C→S | `pos` | 拆包 |
| `RequestCargoC2S` | C→S | 无 | 请求货运状态面板数据 |
| `CargoS2C` | S→C | `entries[]` | 所有包裹的发包人/路线/状态/位置/段数/运费 |
| `SyncBalanceS2C` | S→C | `balanceCents`, `currency` | 余额同步（打开 GUI 时） |

编码要点：

- `CatalogS2C.entries` 每项：`stationId(long)`, `name(String)`, `status(byte)`, `minFare(int)`, `transfers(byte)`。
- `PlansS2C.plans` 每项：`planId(long)`, `totalFare(int)`, `transfers(byte)`, `durationMillis(long)`, `segments[]`。
- 目录超过 24 KB 时按 8 KB 分片，客户端按 `revision + chunkIndex` 重组；或使用压缩 NBT。v1 先按分片实现。
- 所有 S2C 包携带 `revision`；客户端丢弃旧 revision。
- 服务端对每个 C2S 包校验：玩家在线、距离、方块实体存在、`revision` 匹配。
- 包大小限制：单个自定义 payload 不超过 1 MiB；实际控制在 32 KB 以内。

---

## 16. GUI 与文案

### 16.1 Screen 列表

| Screen | 父类 | 用途 |
|---|---|---|
| `PackingTableScreen` | `HandledScreen<PackingTableMenu>` | 打包台主界面 |
| `FreightContainerScreen` | `HandledScreen<FreightContainerMenu>` | 货柜 27 槽 |
| `DestinationScreen` | `Screen` | 目的地列表 + 搜索 |
| `PlanScreen` | `Screen` | 方案列表 + 费用明细 |
| `FreightPricingScreen` | `Screen` | 按交路设置独立货运基础价/每公里/最低/最高价，支持复制/粘贴票价 |

### 16.2 目的地列表

```text
┌──────────────────────────────────────────────┐
│ 选择目的地 · 从 中央车站            [X]      │
│ [搜索：________]                             │
├──────────────────────────────────────────────┤
│ ● 北港站        货运直达      3.00 元        │
│ ● 东门站        需换乘 1 次   7.00 元        │
│ ○ 西站          此站无可用货运方案           │
│ ○ 南站          此站未设货运站点             │
│ ○ 旧城站        此站未有货运线路经过，有可能要换乘 │
├──────────────────────────────────────────────┤
│ 仅显示可送达站；灰色站点不可选择              │
└──────────────────────────────────────────────┘
```

### 16.3 方案列表

```text
┌──────────────────────────────────────────────┐
│ 运输方案 · 中央车站 → 北港站        [X]      │
├──────────────────────────────────────────────┤
│ ┌──────────────────────────────────────────┐ │
│ │ 方案 1  总价 7.00 元  换乘 1 次  约 18 分 │ │
│ │ 1 号线 中央车站 → 东门站  3.00 元        │ │
│ │ 2 号线 东门站 → 北港站    4.00 元        │ │
│ │                              [选择]      │ │
│ └──────────────────────────────────────────┘ │
│ ┌──────────────────────────────────────────┐ │
│ │ 方案 2 ...                               │ │
│ └──────────────────────────────────────────┘ │
│ 仅显示运费最低的 3 条方案                    │
└──────────────────────────────────────────────┘
```

### 16.4 语言键

| 键 | 中文 | 英文 |
|---|---|---|
| `block.mtr-freight.packing_table` | 打包台 | Packing Table |
| `block.mtr-freight.freight_container` | 货运货柜 | Freight Container |
| `block.mtr-freight.package_block` | 货运包裹 | Freight Package |
| `item.mtr-freight.package` | 货运包裹 | Freight Package |
| `screen.mtr-freight.freight_route` | 承担货运 | Carries freight |
| `screen.mtr-freight.custom_pricing` | 独立货运定价 | Custom freight pricing |
| `gui.mtr-freight.destination_title` | 选择目的地 | Choose a destination |
| `gui.mtr-freight.plan_title` | 前往 %s 的货运方案 | Freight plans to %s |
| `gui.mtr-freight.pack` | 打包 | Pack |
| `gui.mtr-freight.unpack` | 拆包 | Unpack |
| `gui.mtr-freight.balance` | 余额：%s | Balance: %s |
| `gui.mtr-freight.fares_missing` | 余额不可用 | Balance unavailable |
| `gui.mtr-freight.plan_summary` | %s 段，总价 %s | %s leg(s), total %s |
| `gui.mtr-freight.status.direct` | 直达 | Direct |
| `gui.mtr-freight.status.transfer` | 换乘 %s 次 | Transfer x%s |
| `gui.mtr-freight.status.no_container` | 无货运货柜 | No freight container |
| `gui.mtr-freight.status.no_freight_route` | 无货运交路 | No freight route |
| `gui.mtr-freight.status.unreachable` | 不可达 | Unreachable |
| `gui.mtr-freight.error.not_in_station` | 该方块不在 MTR 车站范围内 | This block is not inside an MTR station |
| `gui.mtr-freight.error.insufficient_balance` | 余额不足以支付运费 | Not enough balance to pay the freight fare |
| `gui.mtr-freight.error.charge_failed` | 运费扣款失败 | The freight fare could not be charged |
| `gui.mtr-freight.error.plan_expired` | 货运方案已过期，请重新选择目的地 | The freight plan expired; choose a destination again |
| `gui.mtr-freight.cargo_title` | 货运状态 | Cargo Status |
| `gui.mtr-freight.cargo.sender` | 发包人：%s | Sender: %s |
| `gui.mtr-freight.cargo.location` | 位于 %s | At %s |
| `gui.mtr-freight.cargo.leg` | 第 %s/%s 段 | Leg %s/%s |
| `gui.mtr-freight.cargo.fare` | 运费 %s | Fare %s |
| `gui.mtr-freight.cargo.state.pending` | 待运输 | Waiting |
| `gui.mtr-freight.cargo.state.in_transit` | 运输中 | In transit |
| `gui.mtr-freight.cargo.state.delivered` | 已送达 | Delivered |

### 16.5 创造模式物品栏

- 注册独立 `mtr-freight:freight` 页，标题键 `itemGroup.mtr-freight`。
- 图标：打包台。
- 内容：货运货柜、打包台、货运包裹（空白包裹物品；完整包裹从打包台/货柜获得）。
- 不再把这些物品塞进原版“功能性方块”页。

### 16.6 货运状态面板

- `/mtrcargo` 命令，或 **Ctrl+F / C+F** 快捷组合键。
- 客户端发送 `C2S_REQUEST_CARGO`，服务端遍历 `FreightState.packages` 回 `S2C_CARGO`，客户端打开 `CargoScreen`。
- 每行显示：发包人（`ownerName`）、始发站 → 目的站、状态、当前位置（车站名 / 运输中）、第几段、已付运费。
- 只读列表，不提供操作。服务端按权限过滤：OP（权限等级 2）可查看全部包裹，普通玩家只看到自己发包的包裹。
- 样式对齐 MTRFares：`render()` 用 `fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010)` 画半透明底，不调用 `renderBackground`；列表 `setRenderBackground(false)` + `setRenderTopAndBottom(false)`，去掉原版 `ObjectSelectionList` 上下两条泥土纹理。
- 行背景 `0x33000000`，悬停 `0x44FFFFFF`；状态颜色：在途 `0x55FFFF`、已送达 `0x55FF55`、待运输 `0xFFFF55`。
- `KeyMappingMixin` 在组合键按下时拦截原版 F（换手）和 C（保存快捷栏），避免误触。

### 16.7 美术

- 方块纹理：16×16 自绘，木箱/工作台风格。
- 物品纹理：包裹用纸箱 + 封条。
- GUI 背景：先用纯色/简单九宫格，后续替换。
- 所有纹理放 `assets/mtr-freight/textures/`，模型用 `cube_all` 或自定义。

---

## 17. 配置

文件：`config/mtr-freight.json`。

```json
{
  "packagesPerCar": 9,
  "containerSlots": 27,
  "maxSegments": 0,
  "maxPlans": 3,
  "maxSearchNodes": 20000,
  "searchTimeMs": 100,
  "debug": false,
  "freightBaseFareCents": 200,
  "freightPerKmCents": 60,
  "freightMinFareCents": 200,
  "freightMaxFareCents": 1500,
  "freightMultiplierMode": "ITEM",
  "freightMultiplierPercent": 100
}
```

| 字段 | 默认 | 说明 |
|---|---|---|
| `packagesPerCar` | 9 | 每节车厢可装包裹数（1–27） |
| `containerSlots` | 27 | 货柜槽数；v1 固定 27，GUI 为 3×9 |
| `maxSegments` | 0 | 单方案最大段数；0 表示不限，最大可配置 512 |
| `maxPlans` | 3 | 最多展示方案数（1–3） |
| `maxSearchNodes` | 20000 | 单次搜索节点上限（100–200000） |
| `searchTimeMs` | 100 | 单次搜索时间上限（5–2000 ms） |
| `debug` | false | 调试日志 |
| `freightBaseFareCents` | 200 | 新建交路/旧存档缺失字段时的独立货运基础价默认值（分） |
| `freightPerKmCents` | 60 | 新建交路/旧存档默认的每公里价（分） |
| `freightMinFareCents` | 200 | 新建交路/旧存档默认的最低价（分） |
| `freightMaxFareCents` | 1500 | 新建交路/旧存档默认的最高价（分）；0 表示不限 |
| `freightMultiplierMode` | `ITEM` | `ITEM` 按物品总数计倍率；`STACK` 按占用输入格数计 |
| `freightMultiplierPercent` | 100 | 每个计费单位的百分比；100 = 1×，200 = 2×，最低 1× |

注意：

- `containerSlots` 在 v1 固定为 27（3×9 GUI），配置中的其他值会被 `fixup()` 强制改回 27。
- `packagesPerCar` 只影响装车容量，不影响包裹内物品组数（固定 9 组）。
- 四个 `freight*` 价格字段是**默认值**；每条交路保存自己的四个值，可在路线编辑界面的“费用设置...”中修改。
- 独立货运价只对 `customPricing=true` 的交路生效；`customPricing=false` 的交路走 MTRFares 路线规则。
- 数量倍率 = `max(1, 计费单位 × freightMultiplierPercent / 100)`；默认 `ITEM` + 100% 时，1 个物品 1×、2 个物品 2×。
- 配置在服务器启动时读取；v1 未实现 `/mtrfreight reload`，修改后需重启服务器。

---

## 18. 命令与权限

v1 已注册 `/mtrcargo`（所有玩家可用，打开货运状态面板）。其余操作通过 GUI 完成（路线编辑界面的两个复选框、打包台、货柜）。下表中的 `/mtrfreight` 命令仅作为后续版本的设计草案，当前不可用：

| 命令 | 权限 | 说明 |
|---|---|---|
| `/mtrfreight status` | 所有玩家 | 显示当前维度包裹统计、货柜数、货运交路数 |
| `/mtrfreight routes` | 所有玩家 | 列出当前维度货运交路 |
| `/mtrfreight containers` | 所有玩家 | 列出当前维度货柜（坐标、车站、占用） |
| `/mtrfreight packages` | 所有玩家 | 列出自己的包裹（状态、当前位置） |
| `/mtrfreight recover` | OP（level 2） | 强制执行一次恢复/对账 |
| `/mtrfreight reload` | OP（level 2） | 重载配置 |
| `/mtrfreight debug dump` | OP（level 2） | 导出 `FreightState` 摘要到日志 |
| `/mtrfreight debug stop <stationId>` | OP（level 2） | 模拟一次停站事件（测试用） |
| `/mtrfreight debug package <origin> <dest>` | OP（level 2） | 生成测试包裹到玩家背包 |

实现时需要 Brigadier 的 `literal`/`argument`，并在 `ServerLifecycleEvents` 或 `CommandRegistrationCallback` 中注册。

---

## 19. 测试计划

### 19.1 单元测试

| 模块 | 用例 |
|---|---|
| `PlanSearch` | 直达、1 次换乘、2 次换乘、无方案、环线、重复站、重复交路、节点上限、时间上限 |
| `FareProvider` | 分段求和、规则禁用、自定义运价/路线规则切换、余额不足、allowNegative、数量倍率 |
| `PackageOrder` | NBT 往返、UUID 去重、items 数量、超限拒绝 |
| `FreightState` | 序列化/反序列化、槽位清理、pending 重试、segmentIndex 修正 |
| `ContainerInventory` | getItem 无副作用、setItem 校验/替换、removeItem 完整物品、创造模式克隆拦截 |

### 19.2 手动测试清单

| 编号 | 场景 | 预期 |
|---|---|---|
| T1 | 在车站外放货柜 | 方块被破坏并退回物品 |
| T2 | 在车站内放货柜 | 绑定车站，GUI 显示站名 |
| T3 | 切换货运交路 | 所有客户端复选框同步 |
| T4 | 打包直达 | 扣费、包裹入货柜、列车装车、目的站卸货 |
| T5 | 打包 1 次换乘 | 中转站卸货、等下一段、最终送达 |
| T6 | 货柜满 | 包裹进 pending，取出一个后自动回填 |
| T7 | 拆货柜 | 包裹进 pending，新货柜自动回填 |
| T8 | 重启时在途 | 包裹回始发站，不重复扣费 |
| T9 | 运行中删列车 | 包裹回当前上车站，保留中转 |
| T10 | 拆包 | 物品回输入格/背包，包裹删除，不退款 |
| T11 | 未装 MTRFares | Fabric 启动阶段拒绝加载并提示缺少 `mtrfares` |
| T12 | 余额不足 | `allowNegative=false` 时拒绝打包，提示余额不足；`true` 时允许扣成负数 |
| T13 | 环线重复到站 | 每圈只处理一次，不重复装卸 |
| T14 | 两列车同站 | 包裹只被一列车装走 |
| T15 | 区块卸载 | 货柜/包裹状态不丢失 |
| T16 | 强制杀进程 | 重启后状态一致，无复制 |
| T17 | 交路取消货运 | 在途继续送，新车不装 |
| T18 | 交路删除 | 车辆消失后包裹回当前上车站 |
| T19 | 跨维度 | 目的地列表不显示其他维度 |
| T20 | 大包裹 NBT | 超过上限拒绝打包 |
| T21 | 数量倍率 | 1 件 1×、2 件 2×；目录、方案、扣费金额一致 |
| T22 | 定价模式切换 | `customPricing=true` 用货运公式；`false` 用 MTRFares 路线规则；切换后旧方案失效 |
| T23 | 状态面板样式 | `/mtrcargo` 半透明底，列表上下无泥土纹理 |

### 19.3 调试日志

关键日志前缀：`MTRF`（`MtrFreight.LOGGER`），仅在 `config/mtr-freight.json` 的 `debug=true` 时输出繁琐的停站/装货扫描日志。

- `MTRF stop: vehicle=..., route=..., station=..., platform=..., path=...`
- `MTRF terminal: vehicle=..., route=..., departure=...`（车辆首次进库时投递终到）
- `MTRF depot enter: ...`（仅 `onRoute` 状态转换时打印，最多两次/次进库）
- `MTRF handleStop: vehicle=..., route=..., station=...`
- `MTRF load scan: station=..., route=..., space=..., atStation=...`
- `MTRF load package ... onto vehicle ...`
- `MTRF unload package ... at station ...`
- `MTRF skip package ...`（包含计划路线/上车站/站台不匹配原因）
- `MTRF recover package ...`
- `MTRF ... disappeared`（仅在快照缺失/超 45 秒后出现）
- `MTRF snapshot dim=..., vehicles=..., onRoute=...`
- `MTRF stopped RAW`/`stop HEAD`/`stop RETURN` 是排障时临时加的，最终版本已移除。

### 19.4 实测记录（2026-12-02 至 2026-12-03）

在 `freighttest` 复制世界上用专用服务器 + RCON 做了端到端测试：

- 包件在 2 站货柜，计划为 Y 线 2 → 3。
- `mtr instantDeploy depot B` 后，Y 线列车停靠 2 站。
- 日志确认 `MTRF load package ... at station 221743...`，随后 `MTRF unload package ... at station -550371...`。
- 包件最终状态 `DELIVERED`，位于 3 站货柜槽位 0。
- 根因修复：真实站台停靠时 `PathData.getSavedRailBaseId()` 可能为 0，原实现用它过滤会漏掉整个停站；改为 `path.getStopIndex() >= 0`，站台 ID 从 `VehicleExtraData.getThisPlatformId()` 读取。
- 第二个问题：`VehicleExtraData` 的路线/车站字段在 `simulateStopped` HEAD 还是上一站的值，必须改到 `simulate` RETURN 读取。
- 去重键最初改为 `(vehicleId, stationId, platformId)`，并用 15 秒窗口抑制停站时的速度抖动；最终版本改为按 `departureIndex` 分组（见下方环线重复站修复）。
- 换乘测试（2026-12-03）：复制当前存档到 `transfertest`，包件计划 X 线 4 → 2，再 Y 线 2 → 3。加载后包件回到 4 站，部署 A/B 车厂，最终状态 `DELIVERED`，位于 3 站货柜第 2/2 段。
- 换乘修复：MTR 可能直接从路线终点进入 `simulateInDepot`，不调用终点站台的 `simulateStopped`。在 `simulateInDepot` HEAD 投递 `pathIndex=-1` 的终到事件，服务端按交路最后一个站台解析，完成终点卸货/换乘；未到终点就消失的车辆仍按“回上车站”处理。
- 状态面板已实测：`/mtrcargo` 打开“货运状态”，显示发包人、4 → 3、已送达、位于 3、第 2/2 段；客户端无异常。
- 2026-12-03 定价接入：MTRFares 1.2.0 以 `modImplementation` + `fabric.mod.json` 的 `depends` 硬依赖加载成功，`run/config/mtrfares/` 正常生成，客户端没有 DuplicateModId 或 Mixin 错误。
- 2026-12-03 独立货运定价实测：2 → 3 段按 `freightBaseFareCents=200` + 里程费 2 分 = 202 分；MTRFares 账单记录 `Freight 2 -> 3`、`legs=1`、`amountCents=202`，扣费与包裹创建一致。
- 2026-12-03 路线组：MTRFares 路线组“00”包含两条货运交路，用于验证 `customPricing=false` 时按 MTRFares 规则/路线组计价。
- 2026-12-03 状态面板样式：`CargoScreen` 改为 `fillGradient` 半透明底，并关闭列表的 `renderTopAndBottom`，移除原版泥土纹理；`/mtrcargo` 与 Ctrl+F / C+F 仍可打开。
- 2026-12-03 数量倍率实测：同一 4 → 3 两段方案，1 件扣 404 分、2 件扣 808 分、3 件扣 1212 分；MTRFares 账单与包裹 `totalFareCents` 一致，确认倍率贯穿目录、方案和扣费。
- 2026-12-03 状态面板数据实测：`/mtrcargo` 列出 4 个包裹，显示发包人、4 → 3、待运输/已送达、位于 4/位于 3、第 1/2 段与第 2/2 段、运费 4.04/8.08/12.12。
- 2026-12-03 环线重复站修复：X 线实际为 `2 → 4 → 2` 环线（站序 0/1/2，站台 0 与 2 相同）。列车先停 2 站、再到 4 站装货、随后回到 2 站；MTR 模拟追赶时这些停站会在同一 tick 内连续处理，旧去重键 `(车辆, 车站, 站台)` + 15 秒窗口把第二次到 2 站当成同一次停站丢弃，导致 4 → 2 段永远不卸货，最后按“车辆消失”退回 4 站。
- 修复内容：`StopEvent` 增加 `routeStopIndex`（来自 `VehicleExtraData.getStopIndex()`）；停站去重改为按 `departureIndex` 分组，同一次发车内的重复停站事件只处理一次，下一次发车重新计数。装/卸货按 `(路线, 车站)` 匹配，不再要求运行时的 `stopIndex` 等于计划里的 `boardIndex/alightIndex`：MTR 的环形路线会把回到起点的那次停站归一为 `stop=0`，强行比较序号会让 4 → 2 永远卸不了货。
- 2026-12-03 最终实车复测（按车站匹配 + `departureIndex` 去重）：22:00:56 启动恢复后，3 个包裹在 4 站装上 X 线列车，并同一秒在 2 站卸下（`segment 2/2`）；22:02:46 在 2 站装上 Y 线列车；22:03:09 在 3 站卸下并送达。全程无 `disappeared` 警告，也没有停站事件风暴。
- 2026-12-03 去重风暴修复：MTR 模拟追赶时终到事件（`station=0, stop=2`）与站台事件（`station=3, stop=2`）会交替出现。原来的“每车只记住最后一个停站键”会被两者互相覆盖，导致大量重复 `handleStop`。现在按 `departureIndex` 分组保存本次发车已处理的停站键，终到与站台事件共享同一次发车而合并，真实的下一次发车仍会处理。
- 2026-12-03 每交路独立货运定价：`FreightRoute` 新增基础价/每公里/最低价/最高价四个字段，旧存档缺失时继承全局 `freight*` 默认值；`FreightPricingScreen` 可编辑并保存，`FreightPlanner` 报价时使用该交路的 `pricing()`。
- 2026-12-03 费用设置界面：路线编辑界面“独立货运定价”勾选后出现“费用设置...”按钮；界面内提供“复制票价/粘贴票价/保存/取消”，剪贴板格式为 `基础价,每公里,最低价,最高价`（单位分）。两个复选框的文字已修复为 `showMessage=true`。
- 2026-12-12 站台连通组修复：`MtrDataAccess` 读取 MTR `Station.connectedStations`，用并查集把相交车站区域合并为连通组；`FreightPlanner` 以组为图节点、去重和换乘判断，`FreightState` 的货柜、缓冲、装/卸货扫描全部按组匹配。`PlanSegment` 仍保存实际上/下车站 ID，运行时用组匹配。
- 2026-12-12 实测：测试存档车站 3（`-5503710877446982673`）与 4（`1261499498737494615`）包围盒在 z=18 相交，canonical 组为站 3；站 1、2 独立成组。`1 → 2` 生成两段方案 `Y 1→3` + `X 4→2`（10142 分）。运行时在 3 号站台卸货后放入组内 4 号站货柜 `(3,-60,6)`，再从 4 号站台装 X 线，最终在 2 号站货柜 `(-5,-60,27)` 变为 `DELIVERED`。`clean build` 通过，0.2.1 已打包。
- 2026-12-12 注意：MTR 的 `connectedStations` 也会把仅在角点相接的区域算作连通（测试中站 1 与 3 仅共享 `(0,18)`，即被视为同组）；这是 MTR 的换乘语义，货运保持一致。测试时已将站 1 的 z 上限缩小 1 格，以构造“需要换乘”的场景。
- 2026-12-12 重启保护：`FreightState.stateForStation` 在最后一段保留已 `DELIVERED` 状态，避免世界加载时 MTR 分组尚未就绪、目的站与落货站只是同组不同站台时被重新标成 `PENDING`。
- 2026-12-14 状态面板权限：`/mtrcargo` 的 `requestCargo` 按权限过滤，OP（`hasPermissions(2)`）返回全量，普通玩家只返回 `order.owner == player.getUUID()` 的包裹；0.2.2 构建。
- 2026-12-15 中途回退根因：旧 `checkOrphanVehicles` 只要快照里 `onRoute == false` 就累计 missing。MTR 车辆进库后仍保留在 `siding.vehicles`，但 `onRoute` 会变 false；约 2 秒后包裹就被当成“车辆消失”退回上车站。修复为只在 `seen == null` 或 `now - lastSeen > 45_000L` 时判丢失，且只在 `onRoute && routeId != 0` 时校验路线/维度；库内等待、发车切换不再误判。
- 2026-12-15 终到跨 tick 捕获：`simulateInDepot` HEAD 在 `onRoute` 仍为 true 的首帧置 `terminalPending`，用最近一次站台停站记住的 `lastPlatformRouteId` / `lastPlatformDepartureIndex` 投递一次终到事件；`previousRouteId` 仅作对象重建后的后备。终到去重使用独立的 `terminalHandled`，且 `departureIndex` 不再是 `-1`。
- 2026-12-15 终点站解析核实：MTR 路线 JSON（MessagePack）本身在末尾重复首站，X 线站台序列为 `站2, 站4, 站2`，Y 线为 `站1, 站2, 站3, 站1`；因此 `RouteInfo.stops()` 的最后一站就是实际终点（X=站2，Y=站1），终到卸货按该站解析。
- 2026-12-15 装车站台匹配：装货新增 `matchesPlannedBoardPlatform`，要求本次停靠站台等于计划 `boardIndex` 对应站台，防止同一车站多次到站时包裹在错误班次提前装车；路线编辑导致站台不一致时放行。
- 2026-12-15 实车复测（干净母本 + 注入 A/B）：A 为 X 线 `站4 → 站2`，B 为 Y 线 `站2 → 站1`。00:55:45 模拟追赶中，A 在站4 装车、B 在站2 装车；B 在站3（与站1 同组）卸货，A 在 `handleStop ... terminal=true departure=478` 后立即于站2 卸货，早于下一次 departure 479 的站台停站。全程 `disappeared=0`，`MTRF terminal` 44 次、`depot enter` 88 次（仅状态转换日志），无停站事件风暴。
- 2026-12-15 测试注意：测试地图连通组为 `{站1, 站3, 站4}`，站2 独立。单段计划若起点和终点同组（如站3→站1），加载时 `stateForStation` 会直接判 `DELIVERED`，不能用来测终到；需改用跨组计划（如站2→站1，但 Y 线会先在站3 落入同组而提前卸货）。X 线 `站4→站2` 是当前地图上唯一能覆盖终到事件的组合。
- 待补测：`customPricing=false` 时按 MTRFares 路线规则计价；`allowNegative=false` 时余额不足拒绝打包（两者都需要客户端 GUI 操作，专用服务器无法覆盖）。
- 2026-12-16 多版本改造（0.3.0）：引入 `-Pmc_version` 目标矩阵、`build_process.gradle` 条件编译与 `build_release.py` 全量脚本；MTRFares 升级到 1.2.2，五个 Fabric 目标统一接入钱包/账单。兼容层覆盖 `PoseStack/GuiGraphics`、旧版 `Button`、`Registry`/`BuiltInRegistries`、`FabricItemGroupBuilder`/`FabricItemGroup`/`CreativeModeTab`、命令 v1/v2、`Component` 静态工厂、`Player.getLevel()`/`serverLevel()`、`BlockBehaviour.Properties.of(Material)`、1.20.4 `BaseEntityBlock.codec`/`SavedData.Factory`/新版列表控件，以及 1.18.2 私有 `BlockEntitySupplier` 的反射桥接。
- 2026-12-16 全量构建：`python build_release.py` 五个目标全部通过元数据、Java 17 major 61、mixins/入口类/`MtrFaresFareProvider` 校验，输出 `dist/0.3.0/` 五个 jar 与 `SHA256SUMS.txt`。
- 2026-12-16 服务端冒烟：1.18.2、1.19.2、1.19.4、1.20.1、1.20.4 均通过 `runServer` 启动至世界完成（MTR Freight 初始化、MTR bridge active、MTRFares 1.2.2 加载，无 Mixin 或致命异常）；1.18.2 反射创建 BlockEntityType 已在真实服务端验证。
- 待补测：各版本客户端 GUI 打开、路线编辑复选框、打包/拆包/运输/扣费全流程（需要客户端操作；编译与专用服务器冒烟已覆盖公共注册、Mixin 应用目标和 MTRFares 加载）。
- 2026-12-16 多加载器改造（0.3.1）：公共代码移至 `src/main/java`，Fabric/Forge 平台实现分别在 `src/platform/fabric/java`、`src/platform/forge/java`，Forge 独立嵌套 Gradle 工程位于 `forge/`（Architectury Loom 1.11-SNAPSHOT，官方 Mojang mappings）。`Platform` + `RegistryEntry` 将注册对象延迟到 Forge 注册事件中创建，解决 Forge 方块构造阶段 `Registry is already frozen`；1.18.2 Fabric 使用 access widener、1.18.2 Forge 使用 `META-INF/accesstransformer.cfg` 直接调用 `BlockEntityType.Builder.of`，修复 0.3.0 1.18.2 Fabric 生产环境反射字符串失效问题。
- 2026-12-16 0.3.1 构建校验：`python build_release.py` 完整 10 目标全部通过元数据、Java 17 major 61、mixins/入口类/`MtrFaresFareProvider`/Forge refmap 校验，输出 `dist/0.3.1/` 十个 jar、`SHA256SUMS.txt` 与 `README-0.3.1.txt`。
- 2026-12-16 0.3.1 服务端冒烟：Fabric 五目标与 Forge 五目标开发 `runServer` 全部启动至 `Done`，MTR bridge active、MTRFares 1.2.2 加载、无 Mixin/致命异常；Forge 五目标还通过官方 Forge installer 安装后的独立生产服务端冒烟（SRG 环境，1.18.2–1.20.4 全部通过）。
- 2026-12-16 MTRFares Forge 入口修复：上游/邻居项目为 Forge 构建加入 `com.mtrfares.forge.MtrFaresForgeMod`（`@Mod("mtrfares")`）并重新构建 5 个 Forge jar；`libs/mtrfares/` 已同步该官方重建版，并据此重新完成 Forge 生产服务端冒烟。
- 2026-12-29 里程修复（0.3.2）：问题为 `FreightPlanner.distanceAlong` 一直按站心坐标计算直线距离，`Depot.getPath()` 的轨道里程从未使用。新增 `RailRouteDistance`，按 `Depot.writeRouteCache` 相同规则重建 `platformsInRoute`，映射并校验 `Depot.getPath()` 停靠段（`getSavedRailBaseId() == platformId`、数量 `n-1`），逐段累加 `PathData.getRailLength()` 得到各停靠点累计里程；`RouteStop` 增加 `routeDistanceMeters`，`distanceAlong` 改为累计里程之差，无可用路径时才回退直线距离。
- 2026-12-29 线路里程校验：用测试存档（`run/world/mtr`）直接加载 MTR 4.0.4 `Simulator` 运行 `RailRouteDistance`：X 线（`2→4→2`，3 个站台）累计里程 `[10.0, 53.1416, 96.2832]` 米，两跳均为 `43.1416` 米；Y 线（`1→2→3→1`，4 个站台）累计里程 `[10.0, 30.0, 53.1416, 96.2832]` 米，三段分别为 `20.0 / 23.1416 / 43.1416` 米，验证环线首末同站台、多站台轨道与停靠段映射正确。
- 2026-12-29 服务端集成验证（1.20.1 Fabric dev `runServer` + 测试存档，临时启动日志已还原）：MTR 4.0.4 数据加载后 `MtrDataAccess.getRoutes` 输出 X 线 `2@10.0 4@53.1416 2@96.2832`、Y 线 `1@10.0 2@30.0 3@53.1416 1@96.2832`；`FreightPlanner.findPlans` 在已启用货运与货柜的测试存档中给出的方案里程为 `1→2`/`3→2`/`4→2` 两条路径分别 `20.0` 米与 `43.1416` 米，`2→1`/`2→3`/`2→4` 分别为 `23.1416` 米与 `43.1416` 米，`durationMinutes = distance / 720` 与票价同步按新里程计算；服务端正常启动并停止。
- 2026-12-29 0.3.2 构建校验：`python build_release.py` 完整 10 目标全部通过元数据、Java 17 major 61、mixins/入口类/`MtrFaresFareProvider`/Forge refmap 校验，输出 `dist/0.3.2/` 十个 jar、`SHA256SUMS.txt` 与 `README-0.3.2.txt`。本次仅修改公共距离计算代码，未改加载器/注册/网络代码。
- 待补测：Forge 客户端 GUI / 网络包收发全流程（服务端注册、Mixin 应用、生产 SRG 环境已验证；客户端屏幕与 GUI 需客户端操作）。

---

## 20. 实现里程碑

### M0：工程骨架（0.5 天）

- 新建 `D:\wrkspce\mtr-freight`。
- 复用 `realticketing` 的 `build.gradle` / `gradle.properties` / `settings.gradle`。
- 放入 `libs/MTR-fabric-4.0.4+1.20.1.jar`、`libs/mtrfares-1.2.0.jar`。
- 主/客户端入口、`fabric.mod.json`、mixin 配置。
- 注册一个测试方块/物品，`runClient` 能进游戏。

**验收**：游戏启动无崩溃，模组列表显示 MTR Freight。

### M1：状态与交路开关（1 天）

- `FreightState` + 序列化。
- `MtrNetwork` 的 `LIST_DATA` 快照与 accessor。
- `EditRouteScreenMixin` + `ToggleFreightRouteC2S` + `FreightRoutesS2C`。
- 客户端缓存与复选框同步。

**验收**：路线编辑界面可切换，重进游戏状态保留。

### M2：方块与货柜（1.5 天）

- 打包台/货柜方块、BlockEntity、菜单、Screen。
- 车站绑定。
- `FreightContainerInventory` 虚拟库存。
- 包裹物品与 NBT（完整模式；旧版 `display=true` 物品只读且不可运输）。

**验收**：可放置、打开、放入/取出包裹，重启不丢。

### M3：目录、方案与运费（2 天）

- `StationCatalog`、`PlanSearch`、`PlanCache`。
- `FareProvider` + `MtrFaresFareProvider`。
- 目的地/方案 Screen。
- 打包流程与扣费。

**验收**：能列出直达/换乘方案和价格，打包扣费正确。

### M4：到站装卸（2 天）

- `VehicleMixin`、`StopEventQueue`。
- 卸货、装货、容量、FIFO、环线。
- 中转逻辑。

**验收**：包裹能自动上车、下车、换乘、送达。

### M5：恢复与对账（1.5 天）

- 重启返还。
- 车辆快照与孤儿回收。
- 货柜拆/满/区块加载。
- 对账、命令。

**验收**：T8、T9、T16 通过。

### M6：打磨与文档（1 天）

- 语言文件、配方、掉落表、纹理。
- README、调试命令、测试记录。
- 性能检查（搜索耗时、tick 开销）。

**验收**：完整流程可玩，无已知复制/丢失。

---

## 21. 风险与开放问题

### 21.1 风险

| 风险 | 影响 | 缓解 |
|---|---|---|
| MTR 核心线程与服务器线程竞争 | 数据损坏/崩溃 | Mixin 只读纯数据，事件队列传递；服务端不直接改 MTR 核心 |
| MTR 4.0.x 小版本改动 Mixin 目标 | 注入失败 | 固定 4.0.4 测试；Mixin 失败时降级并记录日志；不硬崩溃 |
| 运费里程估算与实际车辆里程不一致 | 报价与实收有偏差 | 0.3.2 起优先用 `Depot.getPath()` 轨道长度并校验车厂站台序列；车厂路径缺失/尚未生成时才回退直线距离并输出 debug 日志；与 MTRFares 使用同一 `FareEngine` |
| 包裹 NBT 过大 | 网络包超限/卡顿 | 货柜槽位使用完整物品；单包裹 NBT 上限尚未单独限制 |
| SavedData 过大 | 存档膨胀 | 已送达包裹仍占槽；提供取出/拆包；后续可加“自动清理已送达 N 天” |
| 复制窗口 | 经济漏洞 | UUID 幂等、先写后删、登录对账、journal（增强） |
| 方案搜索卡服 | TPS 下降 | 节点/时间上限；缓存；异步？v1 同步但限时 |
| 货柜/方块实体与状态不同步 | 幽灵槽/丢失 | 区块加载校验、对账、拆柜转 pending |
| MTRFares 接口变化 | 编译/运行失败 | 硬依赖锁定 `>=1.2.0`；适配层隔离在 `MtrFaresFareProvider`；升级前先反编译核对签名 |
| 跨维度需求 | 功能不完整 | v1 明确不支持；后续可加“跨维度转运站” |

### 21.2 开放问题（默认值，可调整）

1. **跨维度**：v1 不支持；是否需要在未来支持玩家手动搬运包裹到另一维度后继续运输？
2. **货柜公开**：v1 所有玩家可打开；是否需要锁/权限/公司系统？
3. **方案搜索约束**：当前“不重复交路/车站 + 默认不限段数”；是否允许重复走同一线路（只按价格取前 3）？
4. **已送达包裹清理**：v1 永久占用货柜；是否需要 7 天自动退回/删除？
5. **运费退款**：v1 拆包/返还/取消均不退款；是否需要按未完成段退款？
6. **列车车型倍率**：报价按标准车型；若 MTRFares 配置了 `sidingClassAssignments`，实际扣费可能不同。是否需要按实际列车车型报价？
7. **多货柜选择**：同站多货柜时，v1 选最早创建的空位；是否需要按距离/玩家偏好？
8. **包裹物品堆叠**：包裹不可堆叠；是否需要允许空包裹堆叠？

---

## 22. 附录

### 附录 A：MTR 4.0.4 关键类与方法

| 类 | 方法/字段 | 用途 |
|---|---|---|
| `org.mtr.core.data.Vehicle` | `simulateStopped(long, ..., int)`, `simulateMoving(long, ..., int)` | 停站/移动注入点 |
| `Vehicle` | `vehicleExtraData`, `getId()`, `getDepartureIndex()` | 车辆数据 |
| `VehicleExtraData` | `immutablePath`, `immutableVehicleCars`, `getThisRouteId()`, `getThisPlatformId()`, `getThisStationId()`, `getStopIndex()`, `getIsTerminating()` | 当前站/交路/编组 |
| `PathData` | `getSavedRailBaseId()`, `getStopIndex()`, `getRailLength()`, `getDwellTime()` | 站台/路径/里程 |
| `Data` | `stationIdMap`, `platformIdMap`, `routeIdMap`, `sidingIdMap`, `depotIdMap` | ID 映射 |
| `Simulator` | `dimension`, `tick()`, `save()` | 维度与 tick |
| `Route` | `getRoutePlatforms()`, `getRouteType()`, `getRouteNumber()`, `getCircularState()`, `durations`, `depots` | 交路顺序/类型/时间 |
| `RoutePlatformData` | `platform` | 交路站台 |
| `Platform` | `area`, `routes` | 站台所属车站 |
| `SavedRailBase` | `area` | 车站区域 |
| `AreaBase` | `inArea(Position)` | 判断方块是否在站内 |
| `Station` | `getZone1()`, `getName()` | 分区/名称 |
| `Depot` | `getPath()`, `routes` | 车厂路径/里程、车厂内交路顺序（重建 `platformsInRoute`） |
| `Siding` | `vehicles`（private） | 车辆快照；需 accessor |
| `DataResponse` | `stations`（protected） | 附近车站查询结果 |
| `ListDataResponse` | `stations`, `platforms`, `routes`, `depots`（protected） | 全量网络快照 |
| `Init` | `sendMessageC2S(...)`, `blockPosToPosition(...)` | 服务端 MTR 查询 |
| `OperationProcessor` | `GET_DATA`, `LIST_DATA` | 操作键 |
| `EditRouteScreen` | `init2()` | 货运复选框注入 |
| `EditNameColorScreenBase` | `protected T data` | 当前编辑的 Route |

### 附录 B：MTRFares 1.2.2 关键类与方法

| 类 | 方法/字段 | 用途 |
|---|---|---|
| `com.mtrfares.MtrFaresMod` | `getConfig()` | 当前票价配置 |
| `FareConfig` | `currency`, `chargeEnabled`, `allowNegative`, `chargeUnconfigured`, `showFareDetails`, `defaultRouteRule`, `groups`, `findRuleForKey()`, `findGroupForKey()` | 计费配置 |
| `RouteRule` | `enabled`, `baseFareCents`, `pricing`, `perKmCents`, `zoneStepCents`, `minFareCents`, `maxFareCents`, `multNormal/LightRail/HighSpeed`, `stationSurcharges`, `segmentSurcharges`, `multiplierFor()` | 规则 |
| `FareEngine` | `compute(FareConfig, RouteRule, String routeKey, String ruleName, Journey)`, `format(FareConfig, int)`, `typeName(String)` | 计费/格式化 |
| `FareEngine.FareResult` | `totalCents`, `List<BillSnapshot.BreakdownLine> breakdown`, `ruleName`, `charged`, `note` | 结果 |
| `BillSnapshot.BreakdownLine` | `literal(String)`, `of(key, args...)`, `toText()` | 账单明细 |
| `Journey` | `(dimension, routeId, routeHexId, routeTypeName, sidingHexId)`, `addStation(id, name, zone)`, `distanceMeters`, `minZone`, `maxZone` | 行程 |
| `JourneyManager` | `getBalance(ServerPlayerEntity)`, `setBalance(ServerPlayerEntity, int)`, `recordPayment(UUID, String, int cents, int legs, List<BillSnapshot.BreakdownLine>)` | 余额/账单（玩家参数为 MTR 映射包装类） |

### 附录 C：本地参考路径

| 内容 | 路径 |
|---|---|
| MTR 核心源码 | `D:\wrkspce\mtr4.4-fix\Transport-Simulation-Core\src\main\java\org\mtr\core` |
| MTR Fabric 源码 | `D:\wrkspce\mtr4.4-fix\MTR\fabric\src\main\java\org\mtr\mod` |
| 路线编辑界面 | `...\org\mtr\mod\screen\EditRouteScreen.java` |
| 复选框参考 | `...\org\mtr\mod\screen\SidingScreen.java` |
| 核心 Mixin 示例 | `D:\wrkspce\mtr4fix\src\main\java\cn\nansai\mtr4fix\mixin\VehicleStopMixin.java` |
| Fabric 构建模板 | `D:\wrkspce\realticketing\build.gradle` |
| MTR 本地 jar | `D:\wrkspce\_mtrbuild\_mtr_jars\MTR-fabric-4.0.4+1.20.1.jar` |
| MTRFares 本地 jar | `D:\wrkspce\mtr-freight\libs\mtrfares\MTRFares-1.2.2-<mc>Fabric.jar`；原始发布目录 `D:\wrkspce\_mtrfares-releases\1.2.2\` |
| MTRFares 多版本源码 | `D:\wrkspce\mtrfares-adapted\src\main\java\com\mtrfares` |
| MTRFares 运行时配置 | `D:\wrkspce\mtr-freight\run\config\mtrfares\` |

### 附录 D：决策记录

| 决策 | 选择 | 说明 |
|---|---|---|
| 目标版本 | MC 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4 × Fabric / Forge（0.3.0 Fabric；0.3.1 十目标） | 用户确认 |
| 开关位置 | `EditRouteScreen` | 用户确认，按 routeId 绑定 |
| 开关权限 | 所有玩家 | 用户确认；服务端校验并记录日志 |
| 打包方式 | 独立打包台 + 货柜 | 用户确认 |
| 包裹容量 | 9 组 / 货柜 27 包 / 每车 9 包 | 用户确认，可配置 |
| 自动化 | 仅 GUI，不支持漏斗 | 用户确认 |
| 目的地范围 | 只允许可送达站，全部列出并置灰不可达 | 用户确认 |
| 换乘 | 不限固定次数，只显示最低价 ≤3 条 | 用户确认 |
| 中转站货柜 | 必须有 | 用户确认 |
| 运费 | 分段计费 + 打包扣余额 | 用户确认 |
| 列车消失 | 回当前上车站，保留中转 | 用户确认 |
| 重启 | 回始发站，重置第一段 | 用户要求 |
| 拆包 | 支持 | 用户确认 |
| 费用来源 | MTRFares `FareEngine` | 用户指定，不用 RealTicketing |
| 工程名 | `mtr-freight` | 默认 |
| 包名 | `cn.nansai.mtrfreight` | 默认 |

---

## 结语

本文档是 MTR Freight 的实现蓝图。核心难点不在方块或 GUI，而在三件事：

1. **跨线程安全**：MTR 核心线程只产生事件，服务端线程处理一切。
2. **状态一致性**：UUID + 先写后删 + 对账，保证不丢不复制。
3. **费用一致性**：直接复用 MTRFares 的 `FareEngine`，不自己造计费规则。

按第 20 章的里程碑推进，先跑通“直达 + 重启恢复”，再补中转、费用、异常和打磨。
