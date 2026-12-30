# LTED · Minecraft 1.20.1 Forge

在 `forge` 目录下用 PowerShell 运行以下命令。开发机使用 JDK 17、ForgeGradle 6.0.24、Gradle 8.1.1 和 Node.js 24。Loom 子进程单独使用 Gradle 8.14 和 JDK 21。

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:LTED_LOOM_JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.10'
.\gradlew.bat --offline build
```

成品为 `build/libs/MTR-LTED-1.20.1-forge-3.0.2.jar`。客户端与服务端都要安装 Forge 版 MTR 和它的依赖。测试组合为 Forge 47.4.0、YMTR Forge 3.6.7.4 和 Architectury 9.2.14。YMTR 3.6.7.4 提供紧急停车所需的调度接口。旧版本缺少接口时，按钮仅提示和报警。高清包可在客户端资源包列表单独开启。

## 构建输入

- 需要原有 `v1.20.1` 工程能编译，且 `forge/libs/MTR-forge-1.20.1-3.6.7.4.jar` 与 `libs/MTR-fabric-1.20.1-3.6.7.4-named.jar` 存在。构建只读取已安装的编译依赖。游戏运行时不需要 Fabric API 或 Connector。
- 开发机的 Gradle 缓存中已有 Yarn 1.20.1+build.10 和 1.20.1 官方映射。其他环境可用 `-PloomGradle=...` 指定 Gradle 8.14 可执行文件，`-PmojangMappings=...` 指定三列命名空间依次为 official、intermediary、named 的 Mojang 映射 Tiny v2 文件。保留原工程的本地依赖路径要求。
- `tools/export.gradle` 让 Loom 输出编译类路径、Mixin refmap、默认贴图和高清资源。Forge 构建不依赖已打包的 Fabric JAR。
- `tools/SourceBridge.java` 用 javac 解析源码中的类、方法、字段和继承关系。临时结果位于 `build/bridge/raw`。解析出错会中止构建。
- `tools/adapt.cjs` 把现有加载器 API 调用转接到 Forge 平台层，输出至 `build/generated/ltedForge`。新增 Fabric API 用法时检查转换规则和 Forge 事件时序。原 `src/main/java-gen` 仅有 Commands、ModMenuIntegration、RegistrySelfCheck、XiamenEsbDispatch 四个类参与构建。保留旧目录供回溯，请勿用旧反编译脚本覆盖。
- Forge 原生平台注册、交互、物品渲染、站台地贴和高清包入口位于 `src/main/java/dev/js/mtrheadlight/forge`。地贴样式与 `XiamenPlatformModel` 需要同步维护。中键复制通过 Forge 事件处理。
- `tools/refmap.cjs` 将原版 Mixin 注入点映射到 Forge 运行时名称。最终由 ForgeGradle 的 `reobfJar` 重映射 Java 字节码。
- 配置新平台功能后需同时验证专用服务器和客户端。检查注册失败、资源包、混入错误、渲染器、区块重载及联机操作。仅通过 Gradle 构建不能证明客户端显示正确。

## 历史记录

下文保留早期移植记录，构建方法、资源来源和版本以以上说明为准。

### LTE — Forge 1.20.1 模块（M4b-5：可用产物）

独立 root project，与 `../v1.20.1`（Fabric + Loom）互不引用。

```bash
# 在仓库根执行；ForgeGradle 6 需要 JDK 17，Gradle 用本目录自带的 8.1.1 wrapper
JAVA_HOME="C:/Program Files/Java/jdk-17" ./forge/gradlew -p forge clean build --offline
# → forge/build/libs/lted-forge-3.0.0.jar（1841 条目 / 19 MB）
```

- 映射：`official`（mojmap），`reobfJar` 把成员名改写成 SRG（生产环境格式）
- **资源**：`sourceSets.main.resources` 直接并入 `../v1.20.1/src/main/resources`
  → `assets/` 1248、`data/` 199，与 Fabric jar 逐文件对齐
  （唯一差异是 Forge 独有的 `assets/mtrlte/models/item/lte_tool.json`）。
  本目录 `src/main/resources` 只放 Forge 独有文件：`META-INF/mods.toml`、`pack.mcmeta`、
  `mtrlte.forge.mixins.json`、`lted.refmap.json`、`lte_tool.json`
- **语言合并**：`src/forge-lang/*.json` 里的 Forge 独有键在 `processResources` 时并进
  Fabric 的全量 `en_us/zh_cn`（不覆盖已有键）
- **入口**：`src/main/java/…/forge/LtedForge.java`（`@Mod("mtrlte")`）
  → `Reg`（DeferredRegister）→ `LteServerDecor` → 页签/BER/频道/命令事件；
  客户端部分在 `ClientBootstrap`（`Dist.CLIENT` 才加载）
- **mixin**：`mtrlte.forge.mixins.json`（1 通用 + 7 client）+ `lted.refmap.json`
  + jar 清单 `MixinConfigs`。8 个类里 7 个已在 MTR Forge 3.6.6.1 上核对过目标
  （`javap -p`）；天津 PIDS 那个附属模组的 mixin 无法本地核实，见文档里的 TODO
- 已迁移并注册：`LogoBlock`、`ClockBlock` + `ClockBlockEntity`、`LtedTooltipItem`
- 机器迁移基线：`src/main/java-gen/`（200 个 .java，由 `../tools/remap-to-mojmap.sh` 生成，
  重跑会整目录覆盖 —— 不要在里面手改；手改请同时加到 `../tools/fix-java-gen.js`）
- 编译期 MTR：`libs/MTR-forge-1.20.1-3.6.6.1.jar`（gitignored，需要时从附件拷进来）

## 第 2 批整包移植：`region/hk` + `region/fuzhou`（+ 前置 `machine` 包）

Fabric 侧的三个包原本在 java-gen 里完全缺失，本批按 Fabric 源逐类搬（包名 / 类名 / 字段名不变）：

| 包 | 类数 | 内容 |
|---|---|---|
| `dev.js.mtrheadlight.region.hk` | 13 | 马赛克瓷砖（`HkMosaicTiles` / `MosaicTileBlock*` / `MosaicNet` / `MosaicScreen` / `MosaicClient` / `MosaicClipboard`）、到站指示灯（`HkDestinationLights` / `HkDestinationLightBlock*` / `HkDestinationLightRenderer` / `DestinationColors`） |
| `dev.js.mtrheadlight.region.fuzhou` | 7 | 售票机（`FuzhouMachines` / `FuzhouMachineBlock` / `FuzhouMachineBlockEntity` / `FuzhouMachineRenderer` / `FuzhouLedTextures` / `FuzhouMachineCopy` / `FuzhouMachinesClient`） |
| `dev.js.mtrheadlight.machine` | 7 | 福州售票机的配置面板前置件（`MachineConfig` / `MachineConfigurable` / `MachineConfigNet` / `MachineConfigClient` / `MachineConfigScreen` / `RouteChoice` / `RouteSelectScreen`） |

Fabric → Forge 的替换点（其余逐行照搬）：

- 注册：`Registry.register` / `FabricBlockEntityTypeBuilder` → `Reg.block` / `Reg.item` / `Reg.blockEntityType`；
  `ItemGroupEvents.modifyEntriesEvent` → `Reg.tabEntries`（页签顺序由 `RegionalLogos.pinRegionalTabOrder` 统一压）
- 网络：`ServerPlayNetworking` / `ClientPlayNetworking` / `PacketByteBufs` → `Net.registerServer` / `Net.registerClient` /
  `Net.send` / `Net.sendToServer` / `Net.buf`
- 屏幕：这两个模块没有容器 GUI，染色面板 / 售票机设置面板是普通 `Screen`（`DrawContext` → `GuiGraphics`，
  `ButtonWidget` → `Button`，`TextFieldWidget` → `EditBox`，`close()` → `onClose()`，`shouldPause` → `isPauseScreen`）
- 渲染：`BlockEntityRendererRegistry` → `Renderers.ber`（排队 + `RegisterRenderers` 回放，`LtedClient` 里注册）；
  逐格 tint 需要 `RegisterColorHandlersEvent.Block`，挂在 `forge/client/RegionForgeClient`
- ctrl+中键复制属性：Fabric 的 `MinecraftClientPickMixin` → `InputEvent.InteractionKeyMappingTriggered`
  （同样在 `RegionForgeClient`；`PoleForgeClient` 之后跑，只有真接管时才 `setCanceled`）
- 动态贴图生命周期：`ClientPlayConnectionEvents.DISCONNECT` → `Net.onDisconnect`，
  `ClientTickEvents.END_CLIENT_TICK` → `TickEvent.ClientTickEvent`（均在 `RegionForgeClient`）
- 顺带补齐的依赖：`PoleColors.resolveLine` / `PoleColorsClient.resolveLine`（售票机「线路色」数据源）、
  `XiamenTicketMachineBlock.uiOf`（厦门 / 港铁售票机的模式读取）、`RawModelRenderer` 的 alpha / inflate 重载

资源：不复制。两个模块的 blockstates / models / textures / rawmodels / lang 都已在
`../v1.20.1/src/main/resources` 里，构建时整目录并入（本批额外用到 `mtr_corp_logo` / `kcr_logo` /
`shenzhen_new_logo` 及三条 `wall_sign_*`，同样是 Fabric 树里的现成文件）。

**重跑管线的注意**：`../tools/remap-to-mojmap.sh` 会整目录覆盖 java-gen，上面 27 个新类与
`RegionalLogos` / `WallSignObjects` / `RegionalLogosClient` / `PoleColors(Client)` /
`XiamenTicketMachineBlock` / `RawModelRenderer` / `LtedClient` / `LteServerDecor` 的手改都会丢 ——
Fabric 侧对应文件已在 2026-11 更新（六组 logo / 九面贴墙标），届时重跑管线应能重新生成等价源码，
本表用于核对差异。

文档：
- `../docs/forge-m4a-toolchain.md` —— 工具链与 yarn→mojmap 对照
- `../docs/forge-m4b2-mojmap-baseline.md` —— 反编译/重映射管线
- `../docs/forge-m4b5-resources-entrypoint-mixins.md` —— 资源、入口事件、mixin 目标核实表

版本组合（实测可用）：Gradle 8.1.1 + ForgeGradle 6.0.24 + Forge 1.20.1-47.4.0 + JDK 17。
