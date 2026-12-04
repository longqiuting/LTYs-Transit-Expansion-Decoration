# 1.19.4 → 1.19.2 移植记录

内容来源：`v1.19.4`（提交 `17993de`，四批：厦门/深圳屏蔽门、PSL/紧急按钮/出口标志/方速、PIDS/机器/时钟/港铁/logo/贴墙标）。
本文件记的是「同一份源码在 1.19.2 上要改哪几处」，下次再同步时照着做即可。

## 1. 同步

```bash
# 只换 src，构建三件套（build.gradle / gradle.properties / settings.gradle）保留 1.19.2 的
rsync -a --delete --exclude main/java/dev/js/mtrheadlight/compat \
      v1.19.4/src/ v1.19.2/src/
mv v1.19.2/src/main/java/dev/js/mtrheadlight/Lted1194.java \
   v1.19.2/src/main/java/dev/js/mtrheadlight/Lted1192.java
# 类名同样重命名，并把类注释里的 1.19.4 改成 1.19.2
sed -i 's/Lted1194/Lted1192/g' v1.19.2/src/main/java/dev/js/mtrheadlight/Lted1192.java
```

`src/main/resources/fabric.mod.json` 用 1.19.2 那一份（`minecraft: ~1.19.2`、入口 `Lted1192`、
描述里带上四批内容），不要照抄 1.19.4 的。

## 2. 机械替换（可直接照跑）

| 1.19.3+ / 1.19.4 写法 | 1.19.2 写法 |
| --- | --- |
| `import net.minecraft.registry.Registries;` + `Registries.X` | 删掉该 import；`Registry.X`（`import net.minecraft.util.registry.Registry;`） |
| `import net.minecraft.registry.{Registry,RegistryKey}` | `net.minecraft.util.registry.{Registry,RegistryKey}` |
| `import net.minecraft.registry.RegistryKeys;` | 删掉（本模组只是误引，没有实际用到） |
| `FabricItemGroup.builder(id)`（`fabric.api.itemgroup.v1`） | `compat/FabricItemGroup.builder(id)`（转 v0 的 `FabricItemGroupBuilder`） |
| `ItemGroupEvents.modifyEntriesEvent(id).register(...)` | `compat/ItemGroupEvents.modifyEntriesEvent(id).register(...)` |
| `ItemGroup.Entries` | `compat/ItemGroupEvents.Entries` |
| `ItemUsageContext.getHorizontalPlayerFacing()` | `getPlayerFacing()` |
| `BlockState.isReplaceable()` | `BlockState.getMaterial().isReplaceable()` |
| `import net.minecraft.network.packet.Packet;` | `import net.minecraft.network.Packet;` |
| `import org.joml.{Matrix4f,Matrix3f,Vector4f};` | `import net.minecraft.util.math.{Matrix4f,Matrix3f,Vector4f};` |
| `net.minecraft.util.math.RotationAxis` | `compat/RotationAxis`（1.19.3 才有） |
| `TextRenderer.draw(..., TextRenderer.TextLayerType.NORMAL, ...)` | `TextRenderer.draw(..., false, ...)`（1.19.2 是 `boolean seeThrough`） |
| `SoundEvents.X.value()` | `SoundEvents.X`（1.19.2 没有 RegistryEntry） |
| `SoundEvent.of(id)` | `new SoundEvent(id)` |
| `ItemStack#copyWithCount(n)` | `copy()` + `setCount(n)` |
| `BlockPos.ofFloored(x,y,z)` | `new BlockPos(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z))` |
| `world.getDamageSources().thrown(src, owner)` | `DamageSource.thrownProjectile(src, owner)` |
| `world.scheduleBlockTick(pos, block, n)` | `world.createAndScheduleBlockTick(pos, block, n)` |
| `ButtonWidget.builder(text, press).dimensions(x,y,w,h).build()` | `compat/ButtonWidgetBuilder.create(text, press).dimensions(...).build()` |
| `isTransparent(BlockState, BlockView, BlockPos)` | `isTranslucent(BlockState, BlockView, BlockPos)`（`Block#isTranslucent`） |

## 3. 手改（机械替换覆盖不到的 4 处）

1. `clock/ClockRenderer.java#numeral` —— 1.19.2 的 `Matrix4f` 没有 16 个 float 的构造器、
   没有 `translation()/mul()/scale()` 链：改成 `readColumnMajor(FloatBuffer.wrap(columns))`
   + `Matrix4f.translate(...)` → `multiply(rot)` → `multiply(Matrix4f.scale(...))`。
   （需要 `import java.nio.FloatBuffer;`）
2. `xiamen/pids/PidsXiamenText.java#ClippingConsumer#vertex(Matrix4f,...)` ——
   `matrix.transform(vec)` → `vec.transform(matrix)`，`vec.x()` → `vec.getX()`。
3. `xiamen/exit/ExitSignBlock.java` —— `isTransparent(...)` 改签名为 `isTranslucent(BlockState, BlockView, BlockPos)`。
4. `clock/ClockBlockEntity.java`、`xiamen/esb/XiamenEmergencyButton.java` —— 补
   `import net.minecraft.util.registry.Registry;`（这两处原来写的是全限定名）。

## 4. 兼容层（`dev/js/mtrheadlight/compat/`，1.19.2 独有）

| 文件 | 作用 |
| --- | --- |
| `FabricItemGroup.java` | 把 1.19.4 的 `FabricItemGroup.builder(id).displayName(...).icon(...).build()` 落到 v0 的 `FabricItemGroupBuilder`；页签标题键仍由 id 推出（`itemGroup.<ns>.<path>`），与 1.19.4 的 `displayName(Text.translatable(...))` 同键。 |
| `ItemGroupEvents.java` | `modifyEntriesEvent(id).register(entries -> ...)` 的替身：按登记顺序把条目写进该页签的缓冲，页签 `appendItems` 时整批塞进去（`getDisplayStacks()` 返回实时列表，页签重排照样生效）。 |
| `RotationAxis.java` | `POSITIVE_Y.rotationDegrees(deg)` / `.rotation(rad)` → `Quaternion(Vec3f, angle, degrees)`。 |
| `ButtonWidgetBuilder.java` | `builder(...).dimensions(x,y,w,h).build()` → `new ButtonWidget(x,y,w,h,text,press)`。 |

与 `v1.18.2` 模块的 `compat/` 同一份实现（1.18.2 与 1.19.2 的 pre-JOML 矩阵 / v0 item group 是同一套）。

## 5. 验收

```bash
JAVA_HOME="C:/Program Files/Java/jdk-21.0.10" \
  /d/MC-MTR-JS/temp/gradle/gradle-8.14/bin/gradle -p v1.19.2 clean build --no-daemon -q

node v1.19.2/tools/check-ported-decor.js     # 第三批：class / blockstate / 模型 / 方速 / lang
node v1.19.2/tools/check-ported-machines.js  # 第四批：class / 方块 / 模型 / 贴图 / 广告 / lang
```

两个脚本与 1.19.4 的同一份脚本等价，唯一差别是把 `Lted1194.class` 换成 `Lted1192.class`。
jar 体积应与 1.19.4 的相差不到 1%（多出来的只有 4 个 compat 类）。

## 6. 第五批同步（1.19.4 `79291a6`：eyecandy / 扶手 / 栏杆 / 柱子 / 大理石 / DEP / RCC / 闸机 / 标志块）

这一轮整批新模块（页签 194 件：core 106 / generic 61 / 深圳 11 / 福州 3 / 香港 10 / RCC 3）
全部由脚本搬运，不再手改：

```bash
node v1.19.2/tools/sync-src-1192.js          # v1.19.4/src → v1.19.2/src（保留 compat/，入口改名，fabric.mod.json 换 1.19.2 版）
node v1.19.2/tools/port-src-192.js v1.19.2/src   # 第 2 节那张表的机械替换（幂等）
```

`port-src-192.js` 把第 2 节的对照表实现成了规则，另外补了这几条（这轮才出现的写法）：

| 1.19.4 写法 | 1.19.2 写法 |
| --- | --- |
| `new Matrix4f(16 个 float)` | `new Matrix4f(); readColumnMajor(FloatBuffer.wrap(new float[]{...}))` |
| `Matrix4f.translation(...)` / `.mul(x)` / `.scale(s)` | `Matrix4f.translate(...)` / `.multiply(x)` / `.multiply(Matrix4f.scale(s,s,s))` |
| `Matrix3f#mul(Matrix3f)` | `Matrix3f#multiply(Matrix3f)` |
| `cell.getX()` / `cell.getY()`（控件 getter） | `cell.x` / `cell.y`（1.19.2 是 public 字段） |
| `Settings.of(Material.X).mapColor(MapColor.Y)` | `Settings.of(Material.X, MapColor.Y)` |
| `ItemStack#copyWithCount(n)` | `copy()` + `setCount(n)`（两行） |
| `TextFieldWidget#setPlaceholder(t)` | `setSuggestion(t.getString())` |
| `BlockState#isReplaceable()` | `BlockState#getMaterial().isReplaceable()` |
| `world.getDamageSources().thrown(a,b)` | `DamageSource.thrownProjectile(a,b)` |
| `world.scheduleBlockTick(...)` | `world.createAndScheduleBlockTick(...)`（**只**改 `world.`，MTR 的 `Utilities.scheduleBlockTick` 不动） |
| `drawCenteredTextWithShadow(...)` / `drawBorder(...)` | `GuiText.drawCenteredWithShadow(...)` / `GuiText.drawBorder(...)` |
| `PackScreen(manager, applier, dir, title)` | `PackScreen(parent, manager, applier, dir, title)` + `client.reloadResources()`（没有 `options.refreshResourcePacks`） |
| `WidgetBetterCheckbox#setTooltip(...)` | 删掉（1.19.2 没有控件级悬浮提示） |

`build.gradle` 与 1.19.4 对齐了一处：`resources { exclude 'hd/**' }`（hd 是原图备份源，游戏用不到；
不排除的话 jar 会多出 15 MB，1.19.2 的 jar 就会从 22.6 MB 涨到 37 MB）。

验收：

```bash
node v1.19.2/tools/check-tab-split.js          # 页签 106/61/11/3/10/3 = 194 件 + jar 内资产/字节码
node v1.19.2/tools/check-new-decor-assets.js   # 新模块资源闭包（blockstate → 模型 → parent → 贴图 / obj）
```

