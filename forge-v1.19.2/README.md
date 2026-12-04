# forge-v1.19.2 — LTED 的 Forge 1.19.2 模块

独立 root project，不引用 `forge/`（1.20.1）、`forge-v1.19.4/` 或 `v1.19.2/`（Fabric）。

## 构建

```bash
JAVA_HOME="C:/Program Files/Java/jdk-17" ./forge-v1.19.2/gradlew -p forge-v1.19.2 build --offline
```

产物：`forge-v1.19.2/build/libs/lted-forge-1.19.2-3.0.0.jar`（7.33 MiB，与 Fabric 版 7.32 MiB 同量级；
348 个模组类 + 29 个 forge 平台类，978 条 assets、7 条 data）。
校验：`bash tools/verify-forge-192-jar.sh`、`bash tools/diff-forge-192-classes.sh`。

> 首次构建（缓存里没有 1.19.2 的 Forge/MC 产物）不能加 `--offline`：ForgeGradle 要生成
> `forge-1.19.2-43.4.0_mapped_official_1.19.2` 并下载 MC 1.19.2 的 client/server。
> 生成成功后后续可离线。

## 来源：v1.19.2 Fabric jar → mojmap → Forge 源码

`src/main/java-gen` 是**生成物**（211 个 `.java`，来自 348 个 class），不要手工改——改了会被重跑覆盖。

```bash
export JAVA_GEN="D:/MC-MTR-JS/mtr-headlight/forge-v1.19.2/src/main/java-gen"
MC_VERSION=1.19.2 ./tools/remap-to-mojmap.sh \
  --jar "D:/MC-MTR-JS/mtr-headlight/v1.19.2/build/libs/LTYs-Transit-Expansion-Decoration-1.19.2-3.0.0.jar" \
  --out "$JAVA_GEN" --work "D:/MC-MTR-JS/mtr-headlight/.remap-work-192"
export JAVA_GEN JAVAC_LOG="D:/MC-MTR-JS/mtr-headlight/.remap-work-192/javac.log"
node tools/fix-java-gen-platform.js   # Fabric API 调用点 → forge/platform
node tools/fix-java-gen-194.js        # 与 1.19.4 共用的结构修复（RenderType/mixin cast/泛型）
node tools/fix-java-gen-192.js        # 1.19.2 独有（见下）
bash   tools/fix-java-gen-192.sh      # 编译 → 重复局部变量改名，循环到通过
```

本次转换结果：348 类 → 211 个 `.java`，fernflower 修正 0 个文件，剩余 `class_` 0 处。

### 1.19.2 与 1.19.4 的 API 差异（都在 `tools/fix-java-gen-192.js` 里）

| 位置 | 1.19.4 写法 | 1.19.2 写法 / 处理 |
|---|---|---|
| 注册 | `Registry.register(BuiltInRegistries.BLOCK, …)` | `Registry.register(Registry.BLOCK, …)`（旧 API）→ 同样改写成 `Reg.block/item/sound/blockEntityType/entityType`，顺带去掉前置强转 |
| 创造页签 | `FabricItemGroup.builder(id).title(...)` + `CreativeModeTabEvent` | 自带的 `compat.FabricItemGroup.builder(id).displayName(...)` + `compat.ItemGroupEvents`（立即注册）→ `Reg.tab` / `Reg.tabEntries` |
| 页签实例 | `CreativeModeTabEvent.Register` 创建（1.19.3+） | **没有这个事件**：`Reg.tab` 构造匿名 `CreativeModeTab` 子类（Forge 补的 `CreativeModeTab(String)` 构造器），标题覆写 `getDisplayName()`，条目在 `fillItemList(NonNullList)` 里回放 |
| 声音 | `SoundEvent.createVariableRangeEvent(id)` | 1.19.2 没有该方法 → `new SoundEvent(id)` |
| 主世界 | `server.overworld()` | `server.getLevel(Level.OVERWORLD)`（反编译残留 `server.C()`） |
| 网络接收器 | `(…, responseSender)` | `(client, handler, buf, sender)` / `(server, player, handler, buf, sender)` → `Net.registerClient/registerServer` |
| tick | `(ClientTickEvents.EndTick)(mc)` | `(EndTick)(mc)` → `Ticks.client(...)` |
| 断线 | `ClientPlayConnectionEvents.DISCONNECT` | 同事件、短类名 `(Disconnect)` → `Net.onDisconnect(...)` |

`compat/FabricItemGroup` 与 `compat/ItemGroupEvents` 这两个类**保留在 java-gen 里**（整文件改写成委托
`Reg` 的 Forge 版），这样类集与 Fabric jar 一致（348 = 348）；否则会少 2 个类。

## Fabric API → Forge 的替换点

`dev/js/mtrheadlight/forge/platform/`（与 1.19.4 / 1.20.1 同一套思路）：

| Fabric | Forge（本模块） |
|---|---|
| `ModInitializer` / `ClientModInitializer` | `platform/CommonInit` / `ClientInit` + `LtedForge` / `ClientBootstrap` |
| `Registry.register(...)` | `Reg.block/item/sound/blockEntityType/entityType` → `DeferredRegister` |
| `FabricItemGroup` / `ItemGroupEvents` | `Reg.tab` / `Reg.tabEntries`（1.19.2：匿名 `CreativeModeTab` 子类 + `fillItemList`） |
| `BlockEntityRendererRegistry` / `EntityRendererRegistry` | `Renderers.ber/entity` → `EntityRenderersEvent.RegisterRenderers` |
| `BlockRenderLayerMap` | `Layers.put` → `ItemBlockRenderTypes.setRenderLayer` |
| `ColorProviderRegistry.BLOCK` | `Colors.block` → `RegisterColorHandlersEvent.Block` |
| `ServerPlayNetworking` / `ClientPlayNetworking` / `PacketByteBufs` / `PlayerLookup` | `Net.*`（每频道一个 `SimpleChannel`，原始字节透传） |
| `ServerPlayConnectionEvents.JOIN` / `ClientPlayConnectionEvents.DISCONNECT` | `Net.onJoin` / `Net.onDisconnect` |
| `ClientTickEvents.END_CLIENT_TICK` | `Ticks.client` → `TickEvent.ClientTickEvent(END)` |
| `ResourceManagerHelper` + `SimpleResourceReloadListener` | `Resources.registerClient` → `RegisterClientReloadListenersEvent` |
| `ClientCommandRegistrationCallback` | `Cmds.register` → `RegisterClientCommandsEvent` |
| `FabricLoader` | `Env.configDir()/isModLoaded()/modVersion()` |
| `MinecraftClientPickMixin`（ctrl+中键） | `client/ForgeClient` → `InputEvent.InteractionKeyMappingTriggered`（该 mixin 不进 mixin 配置） |

## 工具链

| 项 | 值 |
|---|---|
| Minecraft | 1.19.2 |
| Forge | 1.19.2-43.4.0（43.x 最新线） |
| ForgeGradle | 6.0.24 |
| Mappings | `channel: 'official'` (mojmap) |
| Gradle | 8.1.1 wrapper |
| JDK | 17 |
| MTR 编译期依赖 | `libs/MTR-forge-1.19.2-3.2.2-hotfix-1.jar`（62,229,168 B，sha1 `771598ae…`） |

**命名空间结论：类名 official + 继承来的 MC 方法 SRG（`m_5940_` 等）。** MTR Forge jar 就是这种命名，
所以**不需要重映射**，直接 `compileOnly`；reobf 后与 MTR 的 `m_xxxxx_` 落在同一方法上。
`tools/verify-forge-192-jar.sh` 打印 `m_7926_ / m_5940_ / m_5573_` 作证据。

## 资源

`sourceSets.main.resources` 直接并 `../v1.19.2/src/main/resources`（Fabric 树是资源真身，**必须排前面**），
排除 `fabric.mod.json` / `mtrlte.mtrdecor.mixins.json` / `hd/**`；本模块自己的 `META-INF/mods.toml`、
`pack.mcmeta`（pack_format 9）、`mtrlte.forge.mixins.json` 留在 `src/main/resources`。
产物核对：`assets/` 978 条（Fabric 也是 978）、`data/` 7 条。

## 已知坑

- **并发构建会互相杀 daemon**：Gradle 的 `--stop` 是全局的（同一 `~/.gradle`）。如果同时有
  1.18.2 / 1.19.4 的构建在跑，`--stop` 会把本模块的 daemon 一起停掉（报
  `Gradle build daemon has been stopped: stop command received`）。要么串行，要么 `--no-daemon`。
- **`_mapped_official_` 只生成 pom、jar 是 22 字节**：上一次被 kill 时会留下坏产物，删掉
  `~/.gradle/caches/forge_gradle/minecraft_user_repo/net/minecraftforge/forge/1.19.2-43.4.0_mapped_official_1.19.2/`
  再构建即可重新生成（本次第二次生成是 17.9 MB，正常）。
- **Mojang 单连接很慢**：MC 的 client/server/mappings 可以直接从 loom 缓存
  （`~/.gradle/caches/fabric-loom/1.19.2/minecraft-client.jar`、`minecraft-server.jar`）拷到
  `~/.gradle/caches/forge_gradle/minecraft_repo/versions/1.19.2/{client,server}.jar`，sha1 与
  Mojang manifest 一致；MCP 步骤自己的 `.../mcp_config/1.19.2-*/joined/downloadServer/server.jar` 同理。
- **运行期未验证**：只做到编译 + 完整 jar。`mtrlte.forge.mixins.json` 是 `required:false` +
  `injectors.defaultRequire:0`、无 refmap，注入失败会被静默跳过而不是崩服。
