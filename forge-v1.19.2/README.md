# forge-v1.19.4 — LTED 的 Forge 1.19.4 模块

独立 root project，不引用 `forge/`（1.20.1）或 `v1.19.4/`（Fabric）。

## 构建

```bash
JAVA_HOME="C:/Program Files/Java/jdk-17" ./forge-v1.19.4/gradlew -p forge-v1.19.4 build --offline
```

产物：`forge-v1.19.4/build/libs/lted-forge-1.19.4-3.0.0.jar`（7.33 MiB，与 Fabric 版 7.28 MiB 同量级；337 个模组类 + 978 条 assets）
校验：`bash tools/verify-forge-194-jar.sh`（类数 / 资源数 / reobf 后是否真的落到 `m_xxxxx_`）

## 来源：v1.19.4 Fabric jar → mojmap → Forge 源码

`src/main/java-gen` 是**生成物**（205 个 `.java`，来自 337 个 class），不要手工改——改了会被重跑覆盖。
管线（全部离线，脚本可重跑）：

```bash
export JAVA_GEN="D:/MC-MTR-JS/mtr-headlight/forge-v1.19.4/src/main/java-gen"
MC_VERSION=1.19.4 ./tools/remap-to-mojmap.sh \
  --jar "D:/MC-MTR-JS/mtr-headlight/v1.19.4/build/libs/LTYs-Transit-Expansion-Decoration-1.19.4-3.0.0.jar" \
  --out "$JAVA_GEN" --work "D:/MC-MTR-JS/mtr-headlight/.remap-work-194c"
node tools/fix-java-gen-platform.js   # Fabric API 调用点 → forge/platform 的 Forge shim（1.20.1 那套表格）
node tools/fix-java-gen-194.js        # 1.19.4 独有写法（页签 builder / ClientTickEvents / 颜色 provider / 结构性反编译残留）
bash   tools/fix-java-gen-194.sh      # 编译 → 重复局部变量改名（最多 N 轮），直到 javac 通过
```

- `fix-java-gen.js` / `fix-java-gen-platform.js` 默认仍指向 `forge/src/main/java-gen`，
  用 `JAVA_GEN`（以及 `JAVAC_LOG`）环境变量指到本模块；不设就是原行为。
- `fix-java-gen.js` 里 `read()` 现在对「本树没有的文件」返回空串（1.20.1 独有模块在 1.19.4 树里不存在）。
- **Windows 路径坑**：git-bash 的 `pwd` 给 `/d/...`，node/gradle 会当成 `D:\d\...`。
  脚本里统一 `cygpath -m` 转 `D:/...`；命令行参数也请写 `D:/MC-MTR-JS/...` 这种正斜杠原生路径。
- **反编译产物是 CRLF**：结构性替换表先做 `\r\n → \n` 归一化再比对，否则整段匹配永远不中。

### 结构性（非正则）修复都在 `tools/fix-java-gen-194.js` 的 `STRUCTURAL` 表里

fernflower 在 1.19.4 这个 jar 上会把这几类写法压成非法 Java，按整段原文精确替换：

| 文件 | 症状 |
|---|---|
| `psl/PslAdapters` | 空 `catch (NoSuchFieldException)` 被丢掉 → `try` 没有 catch |
| `hk/MosaicNet`、`fuzhou/FuzhouMachineCopy`、`pids/PidsCopy` | `label16:/label24:` 标签块 + 重复声明的模式变量 |
| `machine/MachineConfigScreen`、`hk/MosaicScreen` | lambda 里直接捕获循环变量 `i`（非 effectively final） |
| `psl/PslDoorOverride` | `new HashMap(m)` 丢泛型 |

## Fabric API → Forge 的替换点

`dev/js/mtrheadlight/forge/platform/`（各端与 1.20.1 共用同一套思路）：

| Fabric | Forge（本模块） |
|---|---|
| `ModInitializer` / `ClientModInitializer` | `platform/CommonInit` / `ClientInit` + `LtedForge` / `ClientBootstrap` |
| `Registry.register(BuiltInRegistries.X, id, v)` | `Reg.block/item/sound` → `DeferredRegister` |
| `FabricBlockEntityTypeBuilder.create(...).build()` | `Reg.blockEntityType(id, factory, blocks...)` |
| `FabricEntityTypeBuilder` | `Reg.entityType(...)` |
| `FabricItemGroup.builder(id)…build()` | `Reg.tab(id, title, icon)` → **`CreativeModeTabEvent.Register`**（1.19.4 没有 `Registries.CREATIVE_MODE_TAB`） |
| `ItemGroupEvents.modifyEntriesEvent(id).register(...)` | `Reg.tabEntries(id, ...)` → **`CreativeModeTabEvent.BuildContents`**（按实例身份认领页签） |
| `BlockEntityRendererRegistry.register` | `Renderers.ber(...)` → `EntityRenderersEvent.RegisterRenderers` 回放 |
| `EntityRendererRegistry.register` | `Renderers.entity(...)` |
| `BlockRenderLayerMap.INSTANCE.putBlock` | `Layers.put(...)` → `ItemBlockRenderTypes.setRenderLayer` |
| `ColorProviderRegistry.BLOCK.register(p, blocks...)` | `Colors.block(p, blocks...)` → `RegisterColorHandlersEvent.Block` |
| `ServerPlayNetworking` / `ClientPlayNetworking` / `PacketByteBufs` / `PlayerLookup` | `Net.*` → 每个频道一个 `SimpleChannel`（原始字节透传） |
| `ServerPlayConnectionEvents.JOIN` / `ClientPlayConnectionEvents.DISCONNECT` | `Net.onJoin` / `Net.onDisconnect`（`PlayerLoggedInEvent` / `ClientPlayerNetworkEvent.LoggingOut`） |
| `ClientTickEvents.END_CLIENT_TICK` | `Ticks.client(...)` → `TickEvent.ClientTickEvent(END)` |
| `ResourceManagerHelper` + `SimpleResourceReloadListener` | `Resources.registerClient(...)` → `RegisterClientReloadListenersEvent` |
| `ClientCommandRegistrationCallback` / `FabricClientCommandSource` | `Cmds.register(...)` / `Cmds.feedback(...)` → `RegisterClientCommandsEvent` |
| `FabricLoader` | `Env.configDir()/isModLoaded()/modVersion()` → `FMLPaths` / `ModList` |
| `MinecraftClientPickMixin`（ctrl+中键） | `client/ForgeClient` → `InputEvent.InteractionKeyMappingTriggered`（**该 mixin 不进 mixin 配置**） |

## 工具链

| 项 | 值 |
|---|---|
| Minecraft | 1.19.4 |
| Forge | 1.19.4-45.4.5（45.x 最新） |
| ForgeGradle | 6.0.24 |
| Mappings | `channel: 'official'` (mojmap) |
| Gradle | 8.1.1 wrapper（与 forge/ 同一份） |
| JDK | 17 |
| MTR 编译期依赖 | `libs/MTR-forge-1.19.4-3.2.2-hotfix-1.jar` |

**命名空间结论：类名 official + 继承来的 MC 方法 SRG（`m_5940_` 等）。** Forge 发布物的正常生产命名，
不是 intermediary，也不是 yarn。所以**不需要重映射**：源码写 official 方法名 + `@Override` 即可编译，
reobf 后与 MTR 的 `m_xxxxx_` 落在同一方法上（`tools/verify-forge-194-jar.sh` 会打印证据）。

## 资源

`sourceSets.main.resources` 直接并 `../v1.19.4/src/main/resources`（Fabric 树是资源真身，**必须排在前面**），
排除 `fabric.mod.json` / `mtrlte.mtrdecor.mixins.json` / `hd/**`；本模块自己的
`META-INF/mods.toml`、`pack.mcmeta`（pack_format 12）、`mtrlte.forge.mixins.json` 留在 `src/main/resources`。

本模块的 `src/main/resources` **不再放 `assets/`**：骨架时代那份
`assets/mtrlte/lang/en_us.json`（46 字节，只有 `test_block`）会把 Fabric 树里 27 KB 的真语言文件顶掉
（`duplicatesStrategy = EXCLUDE` 取先出现的），整个模组的翻译会全部变成未翻译。

产物核对（与 Fabric jar 逐项对齐）：`assets/` 978 条（Fabric 也是 978）、`data/` 7 条、
`dev/js/mtrheadlight` 类集合 337 = 337（`bash tools/diff-forge-194-classes.sh`）。

## 已知坑

- **Gradle daemon 复用会让 MCP 初始化炸掉**：同一个 daemon 里第二次构建时，ForgeGradle 生成
  `_mapped_official_` 会抛 `ProjectScopeServices has been closed`。先 `./gradlew --stop` 再构建。
- **tinyremapper 关 zip 时的 `FileSystemException`（Windows 文件锁）**：Gradle/IDE 还开着
  上一次的 work 产物时会这样。重跑前 `--stop`、删 `.remap-work-194*`，或换一个新的 `--work` 目录。
- **不要拿 `forge/src/main/java-gen` 当 1.19.4 的基线**：那份 1.20.1 生成物比 Fabric 源码**旧**
  （例如 `XiamenRouteScope` 缺 `brand()/kind()`），整文件拷过来会注入一批假错误。只用它当**参考**。
- MTR Forge 1.19.4 的 mods.toml 依赖 `architectury [1.26.37,)`；本模块生成物里**没有**
  `dev.architectury.*` 引用（`grep -r architectury src` 为空），所以没有引入。以后碰到再加。
- **运行期未验证**：本次只做到编译 + 完整 jar。`mtrlte.forge.mixins.json` 里 `required: false` +
  `injectors.defaultRequire: 0`，且没有 refmap（1.19.4 的 mojmap→SRG refmap 需要 mixin AP，
  本模块尚未接入），所以注入失败会被静默跳过而不是崩服。截图/进服验证是下一步。
- `mixin/HostProbe` 里还有一条 `Class.forName("net.fabricmc.loader.api.FabricLoader")` 的兜底探测
  （仅当 classloader 探不到类时才走，异常被捕获返回 false）；Forge 上应改成 `Env.isModLoaded`。
