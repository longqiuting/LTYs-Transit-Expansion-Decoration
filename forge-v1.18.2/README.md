# forge-v1.18.2 — LTED 的 Forge 1.18.2 模块

独立 root project，不引用 `forge/`（1.20.1）或 `v1.18.2/`（Fabric）。
结构照搬 `forge-v1.19.4/`（已跑通的同一条流水线），只替换版本相关的部分。

## 构建

```bash
JAVA_HOME="C:/Program Files/Java/jdk-17" ./forge-v1.18.2/gradlew -p forge-v1.18.2 clean build --offline
```

产物：`forge-v1.18.2/build/libs/lted-forge-1.18.2-3.0.0.jar`
（7,689,761 B ≈ 7.33 MiB，372 个 class；其中 346 个模组类与 Fabric 1.18.2 的 346 个**逐个对齐**，
另 26 个是本模块的平台层/入口/probe；assets 978 = 978，data 7 = 7）

校验：`bash tools/verify-forge-182-jar.sh`（类集比对 / 资源数 / reobf 后是否真的落到 `m_xxxxx_`）

## 来源：v1.18.2 Fabric jar → mojmap → Forge 源码

`src/main/java-gen` 是**生成物**（210 个 `.java`，来自 346 个 class），不要手工改——改了会被重跑覆盖。

```bash
export JAVA_GEN="D:/MC-MTR-JS/mtr-headlight/forge-v1.18.2/src/main/java-gen"
MC_VERSION=1.18.2 ./tools/remap-to-mojmap.sh \
  --jar "D:/MC-MTR-JS/mtr-headlight/v1.18.2/build/libs/LTYs-Transit-Expansion-Decoration-1.18.2-3.0.0.jar" \
  --out "$JAVA_GEN" --work "D:/MC-MTR-JS/mtr-headlight/.remap-work-182"

node tools/fix-java-gen-platform.js   # Fabric API 调用点 → forge/platform 的 Forge shim（1.20.1 那套表格，1.18.2 同样适用）
node tools/fix-java-gen-182.js        # 1.18.2 独有写法（Registry.register(Registry.X) / compat 页签 / RenderType / 反编译残留）
JAVAC_LOG=<编译日志> node tools/fix-java-gen.js   # 重复局部变量改名 + 擦除类型表格（按 javac 日志迭代）
```

反编译统计：346 类 → 210 个 `.java`，0 个 fernflower ERROR，0 个残留 `class_`。

## 1.18.2 与 1.19.4 的实际差别（本项目踩到的）

| 主题 | 1.19.4 | 1.18.2 | 本模块的处理 |
|---|---|---|---|
| ForgeGradle | FG 6.0.24（官方组合） | 官方推荐 FG 5.1 | **先用 FG 6.0.24，实测可跑通**（Gradle 8.1.1 + JDK 17），没有降级 |
| Forge | 45.4.5 | 40.2.21（40.x 最新） | `gradle.properties` |
| 注册表入口 | `RegisterEvent`（1.19 起） | **没有 `RegisterEvent`** | 在 mod 构造器里跑 `Lted1182#onInitialize`，由 `DeferredRegister` 在各自的 `RegistryEvent.Register` 落地 |
| 注册调用 | `Registry.register(BuiltInRegistries.X, …)` | `Registry.register(Registry.X, …)`（95 处：35 BLOCK / 37 ITEM / 19 BET / 1 ENTITY / 2 SOUND） | `fix-java-gen-182.js` 的 `rewriteRegistrations` → `Reg.block/item/blockEntityType/entityType/sound` |
| 创造页签 | `CreativeModeTabEvent.Register/BuildContents` | 无页签注册表/事件，`TABS` 写死 12 个 | `Reg.tab(...)` 只记（标题/图标/条目），`FMLCommonSetupEvent` 里把这些物品的 `Item#category` 反射指到原版「装饰方块」页签；`compat/FabricItemGroup.build()` 改一行接上 `ItemGroupEvents` 的活缓冲 |
| 网络 | `SimpleChannel#messageBuilder(...).consumerMainThread(...)` | 只有 `registerMessage(...)` | `Net` 改用 `registerMessage` + `NetworkEvent.Context#enqueueWork` |
| 客户端断开 | `ClientPlayerNetworkEvent.LoggingOut` | `ClientPlayerNetworkEvent.LoggedOutEvent` | `Net` 改名 |
| 点击事件 | `InputEvent.InteractionKeyMappingTriggered` | `InputEvent.ClickInputEvent` | `ForgeClient` |
| 颜色 | `RegisterColorHandlersEvent.Block` | `ColorHandlerEvent.Block` | `Colors` |
| 注册表字段 | `ForgeRegistries.BLOCK_ENTITY_TYPES/ENTITY_TYPES` | `BLOCK_ENTITIES/ENTITIES` | `Reg` |
| 声音 | `SoundEvent.createVariableRangeEvent` | `new SoundEvent(id)` | `Reg.sound` |
| 命令反馈 | `CommandSourceStack#sendSystemMessage` | `#sendSuccess(Component, boolean)` | `Cmds` |
| 文本 | `Component.translatable(...)` | `new TranslatableComponent(...)` | 反编译产物本来就是 1.18.2 写法，无需处理 |
| MTR 渲染层 | `RenderRouteBase.RenderType` protected | 同 | 去掉 import，限定名 `RenderRouteBase.RenderType.NONE` |
| javac 严格度 | 1.19.4 能过 | 1.18.2 更严（方法引用泛型推断、raw Set/Map、`<U>` lambda 返回） | 逐条 raw cast / 补类型参数（`fix-java-gen-182.js` + `fix-java-gen.js`） |

## 工具链

| 项 | 值 |
|---|---|
| Minecraft | 1.18.2 |
| Forge | 1.18.2-40.2.21（40.x 最新） |
| ForgeGradle | 6.0.24（**实测可用**） |
| Mappings | `channel: 'official'`（mojmap） |
| Gradle | 8.1.1 wrapper（与 forge/、forge-v1.19.4 同一份） |
| JDK | 17 |
| MTR 编译期依赖 | `libs/MTR-forge-1.18.2-3.2.2-hotfix-1.jar`（62,228,978 B，sha1 `d837ac56…a501`，Modrinth `aF2FI7ui`） |

**命名空间结论与 1.19.4 相同**：类名 official + 继承来的 MC 方法 SRG（`m_5940_` 等），
MTR Forge jar 不需要重映射；reobf 后与 MTR 的 `m_xxxxx_` 落在同一方法上（`tools/verify-forge-182-jar.sh` 打印证据）。

## 资源

`sourceSets.main.resources` 并 `../v1.18.2/src/main/resources`（Fabric 树是资源真身，排在前面），
排除 `fabric.mod.json` / `mtrlte.mtrdecor.mixins.json` / `hd/**`；本模块自己的
`META-INF/mods.toml`（loaderVersion `[40,)`、minecraft `[1.18.2,1.18.3)`、mtr `[1.18.2-3.2.2,)`）、
`pack.mcmeta`（pack_format 8）、`mtrlte.forge.mixins.json` 留在 `src/main/resources`。

## 已知坑

- **Gradle daemon 复用**：同一 daemon 里连跑两次构建，ForgeGradle 生成 `_mapped_official_` 会抛
  `ProjectScopeServices has been closed`。构建前 `./gradlew -p forge-v1.18.2 --stop`。
- **1.18.2 的 MCP 初始化要下 server.jar**：`piston-data.mojang.com` 在本机很慢，可先用
  `bmclapi2.bangbang93.com/version/1.18.2/server`（8 路 Range）填到
  `~/.gradle/caches/forge_gradle/minecraft_repo/versions/1.18.2/server.jar`（配 `.sha1`），FG 会跳过下载。
- **Modrinth CDN 偶发 ~2 KB/s**：8 路并发 + 每段短超时重试（`--speed-time 12 --speed-limit 2000`），
  比单连接 `curl` 稳定得多；下完务必校验总长 + sha1。
- 反编译产物是 CRLF，结构性替换先 `\r\n → \n` 归一化再比对。
- **运行期未验证**：只做到编译 + 完整 jar + reobf 抽查。页签在 1.18.2 上折进原版「装饰方块」栏，
  不是自建页签；进服/截图验证是下一步。
