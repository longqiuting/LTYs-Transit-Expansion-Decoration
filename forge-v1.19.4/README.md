# forge-v1.19.4 — LTED 的 Forge 1.19.4 模块（骨架）

独立 root project，不引用 `forge/`（1.20.1）或 `v1.19.4/`（Fabric）。

## 构建

```bash
JAVA_HOME="C:/Program Files/Java/jdk-17" ./forge-v1.19.4/gradlew -p forge-v1.19.4 build
# 依赖已缓存后可 --offline
```

产物：`forge-v1.19.4/build/libs/lted-forge-1.19.4-3.0.0.jar`

## 工具链

| 项 | 值 |
|---|---|
| Minecraft | 1.19.4 |
| Forge | 1.19.4-45.4.5（45.x 最新） |
| ForgeGradle | 6.0.24 |
| Mappings | `channel: 'official'` (mojmap) |
| Gradle | 8.1.1 wrapper（与 forge/ 同一份） |
| JDK | 17 |

## MTR 编译期依赖

`libs/MTR-forge-1.19.4-3.2.2-hotfix-1.jar`（Modrinth `FORGE-1.19.4-3.2.2-hotfix-1`），
路径由 `gradle.properties` 的 `mtr_jar` 指定。

**命名空间结论：类名 official + 继承来的 MC 方法 SRG（`m_5940_` 等）。** 这是 Forge 发布物的
正常生产命名（reobf 结果），不是 Fabric 的 intermediary（`class_`），也不是 yarn 的
`method_3563`。因此**不需要重映射**：源码里写 official 方法名 + `@Override` 即可编译，
reobf 之后本模组的覆写与 MTR 里的 `m_xxxxx_` 落在同一个方法上。

`tools/remap-mtr-forge-named.sh 1.19.4` 会做这个判定；若哪天拿到的是 intermediary 包，
它会自动转交 `tools/remap-mtr-named.sh`。`src/main/java/.../probe/MtrCompileProbe.java`
就是「能 extends、能覆写、能实现接口」的编译期证据（不注册、不进注册表）。

## 已知坑

- **Gradle daemon 复用会让 MCP 初始化炸掉**：在同一个 daemon 里跑第二次构建时，
  ForgeGradle 生成 `_mapped_official_` 会抛
  `ProjectScopeServices has been closed`。先 `./gradlew --stop` 再用新 daemon 即正常
  （1.19.4 的 MCP 首次初始化必须在新 daemon 里做）。
- MTR Forge 1.19.4 的 mods.toml 依赖 `architectury [1.26.37,)`；骨架阶段没用到它的类型，
  所以没有引入。后续搬内容若碰到 `dev.architectury.*` 需要补 `libs/architectury-forge-*.jar`。
