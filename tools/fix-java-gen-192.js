#!/usr/bin/env node
/**
 * 1.19.2 平台层机械修复器（可重跑、幂等）。
 *
 * 1.19.2 的 Fabric 树没有 fabric-itemgroup-v1（那是 1.19.3+），页签走自带的
 * `dev.js.mtrheadlight.compat.FabricItemGroup` + `compat.ItemGroupEvents`
 * （内部落在 fabric-item-groups-v0 的 FabricItemGroupBuilder 上）。反编译后：
 *
 *   1. 页签：FabricItemGroup.builder(id).displayName(t).icon(i).build() → Reg.tab(id, t, i)
 *   2. 条目：ItemGroupEvents.modifyEntriesEvent(id).register(entries -> …) → Reg.tabEntries(id, entries -> …)
 *      （compat 版 register 是「立刻执行」，Forge 侧改成创造菜单构建时回放；语义等价）
 *   3. compat 两个类的整文件改写：原版引用 FabricItemGroupBuilder（Forge 没有），
 *      改成委托 Reg.tab / Reg.tabEntries，类名与内部类结构保持不变（类集对得上 Fabric jar）。
 *   4. import 清理：删掉 net.fabricmc.*；补 platform import。
 *
 * 用法：
 *   JAVA_GEN=<dir> node tools/fix-java-gen-192.js [--dry-run]
 */
'use strict';

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const GEN = process.env.JAVA_GEN
  ? path.resolve(process.env.JAVA_GEN)
  : path.join(ROOT, 'forge-v1.19.2/src/main/java-gen');
const DRY = process.argv.includes('--dry-run');
const changed = [];

function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else if (entry.name.endsWith('.java')) out.push(full);
  }
  return out;
}

function findClose(s, openIdx) {
  let depth = 0;
  let quote = null;
  for (let i = openIdx; i < s.length; i++) {
    const c = s[i];
    if (quote) {
      if (c === '\\') { i++; continue; }
      if (c === quote) quote = null;
      continue;
    }
    if (c === '"' || c === "'") { quote = c; continue; }
    if (c === '(') depth++;
    else if (c === ')') { depth--; if (depth === 0) return i; }
  }
  return -1;
}

/* 1) FabricItemGroup.builder(id).displayName(t).icon(i).build() → Reg.tab(id, t, i) */
function rewriteTabBuilder(src) {
  const NEEDLE = 'FabricItemGroup.builder(';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 200) {
    const open = i + 'FabricItemGroup.builder'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const id = src.slice(open + 1, close).trim();
    const rest = src.slice(close + 1);

    const tm = /^\s*\.(displayName|title)\(/.exec(rest);
    if (!tm) { i = close + 1; continue; }
    const tOpen = close + 1 + rest.indexOf('.') + 1 + tm[1].length;
    const tClose = findClose(src, tOpen);
    if (tClose < 0) break;
    const title = src.slice(tOpen + 1, tClose).trim();

    const afterTitle = src.slice(tClose + 1);
    if (!/^\s*\.icon\(/.test(afterTitle)) { i = close + 1; continue; }
    const iOpen = tClose + 1 + afterTitle.indexOf('.') + 1 + 'icon'.length;
    const iClose = findClose(src, iOpen);
    if (iClose < 0) break;
    const icon = src.slice(iOpen + 1, iClose).trim();

    const afterIcon = src.slice(iClose + 1);
    if (!/^\s*\.build\(\)/.test(afterIcon)) { i = close + 1; continue; }
    const end = iClose + 1 + afterIcon.indexOf('.build()') + '.build()'.length;

    const repl = `Reg.tab(${id}, ${title}, ${icon})`;
    src = src.slice(0, i) + repl + src.slice(end);
    i += repl.length;
  }
  return src;
}

/* 1b) 1.19.2 的旧注册 API：Registry.register(Registry.X, id, value) → Reg.* */
const OLD_REG = 'Registry.register(';
const OLD_REGISTRIES = {
  'Registry.BLOCK': 'Reg.block',
  'Registry.ITEM': 'Reg.item',
  'Registry.SOUND_EVENT': 'Reg.sound',
  'Registry.BLOCK_ENTITY_TYPE': 'Reg.blockEntityType',
  'Registry.ENTITY_TYPE': 'Reg.entityType',
};

function splitArgs(s) {
  const out = [];
  let depth = 0;
  let quote = null;
  let last = 0;
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    if (quote) {
      if (c === '\\') { i++; continue; }
      if (c === quote) quote = null;
      continue;
    }
    if (c === '"' || c === "'") { quote = c; continue; }
    if ('([{'.includes(c)) depth++;
    else if (')]}'.includes(c)) depth--;
    else if (c === ',' && depth === 0) {
      out.push(s.slice(last, i));
      last = i + 1;
    }
  }
  out.push(s.slice(last));
  return out.map((x) => x.trim());
}

function rewriteOldRegistrations(src) {
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(OLD_REG, i)) !== -1 && guard++ < 2000) {
    const open = i + OLD_REG.length - 1;
    const close = findClose(src, open);
    if (close < 0) break;
    const args = splitArgs(src.slice(open + 1, close));
    if (args.length !== 3) { i = close + 1; continue; }
    const target = OLD_REGISTRIES[args[0]];
    if (!target) { i = close + 1; continue; }

    let repl = null;
    const value = args[2];
    if (args[0] === 'Registry.BLOCK_ENTITY_TYPE') {
      const m = /^FabricBlockEntityTypeBuilder\.create\(([\s\S]+?)\)\.build\(\)$/.exec(value);
      if (!m) { i = close + 1; continue; }
      const inner = splitArgs(m[1]);
      repl = `${target}(${args[1]}, ${inner[0]}${inner.length > 1 ? ', ' + inner.slice(1).join(', ') : ''})`;
    } else if (args[0] === 'Registry.ENTITY_TYPE') {
      const m = /^FabricEntityTypeBuilder\.create\(([^,]+),\s*([\s\S]+?)\)\.dimensions\(EntityDimensions\.fixed\(([^,]+),\s*([^)]+)\)\)\.trackRangeBlocks\((\d+)\)\.trackedUpdateRate\((\d+)\)\.build\(\)$/.exec(value);
      if (!m) { i = close + 1; continue; }
      repl = `${target}(${args[1]}, ${m[2].trim()}, ${m[1].trim()}, ${m[3].trim()}, ${m[4].trim()}, ${m[5]}, ${m[6]})`;
    } else if (args[0] === 'Registry.SOUND_EVENT') {
      repl = `Reg.sound(${args[1]})`;
    } else {
      repl = `${target}(${args[1]}, ${value})`;
    }

    // 去掉紧贴在前面的强转：(BlockEntityType)Reg.xxx / (ClockBlock)Reg.xxx
    let start = i;
    const before = src.slice(0, start);
    const cast = /\([A-Za-z_$][\w$]*(?:\.[A-Za-z_$][\w$]*)*\)$/.exec(before);
    if (cast) start -= cast[0].length;

    src = src.slice(0, start) + repl + src.slice(close + 1);
    i = start + repl.length;
  }
  return src;
}

/* 1c) 1.19.2 的 5 参接收器 / tick / 生命周期 / 染色 / mixin 强转 / protected 嵌套类型
   （与 1.19.4 同一套 Fabric API，规则对应 fix-java-gen-194.js 的 CALL_RULES；
   反编译可能给出短名 (Disconnect)/(EndTick) 或全名 (ClientPlayConnectionEvents.Disconnect)，
   两样都收） */
const CALL_192 = [
  [/ClientPlayConnectionEvents\.DISCONNECT\.register\(\((?:ClientPlayConnectionEvents\.)?Disconnect\)\(handler, \w+\) ->/g, 'Net.onDisconnect(() ->'],
  [/ServerPlayConnectionEvents\.JOIN\.register\(\((?:ServerPlayConnectionEvents\.)?Join\)\(handler, sender, server\) ->/g, 'Net.onJoin((player, server) ->'],
  [/ClientTickEvents\.END_CLIENT_TICK\.register\(\((?:ClientTickEvents\.)?EndTick\)\((\w+)\) ->/g, 'Ticks.client(($1) ->'],
  [/server\.C\(\)/g, 'server.getLevel(net.minecraft.world.level.Level.OVERWORLD)'],
  [/server\.k\(\)/g, 'server.isDedicatedServer()'],
  // ClientLifecycleEvents / ColorProviderRegistry：Forge 侧分别无等价事件、走 Colors 平台层
  [/ClientLifecycleEvents\.CLIENT_STOPPING\.register\([^;]*\);/g, '/* CLIENT_STOPPING：Forge 无等价事件（进程退出时回收） */'],
  [/ColorProviderRegistry\.BLOCK\.register\(/g, 'Colors.block('],
  [/,\s*new Block\[\]\{([^}]*)\}\)/g, ', $1)'],
  // 5 参网络接收器 → 平台层 3 参形状
  [/\(client, handler, buf, responseSender\) ->/g, '(client, buf) ->'],
  [/\(server, player, handler, buf, responseSender\) ->/g, '(server, player, buf) ->'],
  [/ClientPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerClient('],
  [/ServerPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerServer('],
  // mixin：反编译丢掉的 (Object) 中转（mixin 类与目标类没有共同父类）
  [/\(Minecraft\)this/g, '(Minecraft)(Object)this'],
  [/\(BlockEntity\)this/g, '(BlockEntity)(Object)this'],
  // RenderRouteBase#RenderType 是 protected 嵌套类：不能 import，只能从子类里限定名访问
  [/^import mtr\.render\.RenderRouteBase\.RenderType;\r?\n/gm, ''],
  [/(?<![\w.])RenderType\.NONE/g, 'RenderRouteBase.RenderType.NONE'],
  // BlockEntityRendererProvider<T> 不变型：MTR 渲染器的 T 是基类实体，只能 raw cast
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenPSDDoor> factory = RenderPsdDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> factory = (BlockEntityRendererProvider) RenderPsdDoor::new;'],
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenAPGDoor> factory = RenderPsdApgDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> factory = (BlockEntityRendererProvider) RenderPsdApgDoor::new;'],
  // 反编译擦除：反射 invoke 返回 Object
  [/return loaderClass\.getMethod\("isModLoaded", String\.class\)\.invoke\(loader, modId\);/g,
    'return (Boolean)loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);'],
  // 反编译擦除：裸 Map / List 不能再带类型
  [/Map<Long, Boolean> m = \(Map\)OVERRIDES\.get\(world\.dimension\(\)\);/g,
    'Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());'],
  [/for\(ResourceLocation id : \(List\)tab\.getValue\(\)\)/g,
    'for(ResourceLocation id : (List<ResourceLocation>)tab.getValue())'],
  // 裸 HashMap 副本无法转成 Map<Long, Boolean>
  [/return \(Map<Long, Boolean>\)\(m == null \? Map\.of\(\) : new HashMap\(m\)\);/g,
    'return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap<Long, Boolean>(m));'],
  // compat 的 ItemGroupEvents.Entries 在 Forge 侧就是 Reg.TabEntries（同 API）
  [/\bItemGroupEvents\.Entries\b/g, 'Reg.TabEntries'],
];

/* 2) ItemGroupEvents.modifyEntriesEvent(id).register(arg) → Reg.tabEntries(id, arg) */
function rewriteTabEntries(src) {
  const NEEDLE = 'ItemGroupEvents.modifyEntriesEvent(';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 500) {
    const open = i + 'ItemGroupEvents.modifyEntriesEvent'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const id = src.slice(open + 1, close).trim();
    const rest = src.slice(close + 1);
    if (!/^\s*\.register\(/.test(rest)) { i = close + 1; continue; }
    const rOpen = close + 1 + rest.indexOf('.register(') + '.register'.length;
    const rClose = findClose(src, rOpen);
    if (rClose < 0) break;
    const arg = src.slice(rOpen + 1, rClose).trim();
    const repl = `Reg.tabEntries(${id}, ${arg})`;
    src = src.slice(0, i) + repl + src.slice(rClose + 1);
    i += repl.length;
  }
  return src;
}

/* 3) compat 两个类：整文件改写成委托 Reg 的 Forge 版 */
const COMPAT_FABRIC_ITEM_GROUP = `package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tab}，类形状与 Fabric 树一致。 */
public final class FabricItemGroup {

    private FabricItemGroup() {
    }

    public static Builder builder(final ResourceLocation id) {
        return new Builder(id);
    }

    public static final class Builder {

        private final ResourceLocation id;
        private Component displayName;
        private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;

        private Builder(final ResourceLocation id) {
            this.id = id;
        }

        public Builder displayName(final Component name) {
            this.displayName = name;
            return this;
        }

        public Builder icon(final Supplier<ItemStack> icon) {
            this.icon = icon;
            return this;
        }

        public CreativeModeTab build() {
            return Reg.tab(this.id, this.displayName, this.icon);
        }
    }
}
`;

const COMPAT_ITEM_GROUP_EVENTS = `package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tabEntries}，类形状与 Fabric 树一致。 */
public final class ItemGroupEvents {

    private ItemGroupEvents() {
    }

    public static ModifyEntries modifyEntriesEvent(final ResourceLocation id) {
        return new ModifyEntries(id);
    }

    public static final class ModifyEntries {

        private final ResourceLocation id;

        private ModifyEntries(final ResourceLocation id) {
            this.id = id;
        }

        public void register(final Consumer<Entries> appender) {
            Reg.tabEntries(this.id, entries -> appender.accept(new Entries(entries)));
        }
    }

    public static final class Entries {

        private final Reg.TabEntries entries;

        private Entries(final Reg.TabEntries entries) {
            this.entries = entries;
        }

        public void add(final Item item) {
            if (item != null) {
                this.entries.add(item);
            }
        }

        public void add(final Block block) {
            if (block != null) {
                add(block.asItem());
            }
        }

        public void add(final ItemStack stack) {
            this.entries.add(stack);
        }

        public List<ItemStack> getDisplayStacks() {
            return this.entries.getDisplayStacks();
        }
    }
}
`;

const FILE_OVERRIDES = {
  'dev/js/mtrheadlight/compat/FabricItemGroup.java': COMPAT_FABRIC_ITEM_GROUP,
  'dev/js/mtrheadlight/compat/ItemGroupEvents.java': COMPAT_ITEM_GROUP_EVENTS,
};

const PLATFORM = 'dev.js.mtrheadlight.forge.platform.';

/* 结构性修复：整段精确替换（反编译产物是 CRLF，先归一化再比）。 */
const STRUCTURAL = [
  {
    rel: 'dev/js/mtrheadlight/xiamen/psl/PslAdapters.java',
    from: `      for(Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
         try {
            return c.getDeclaredField(name);
         }
      }`,
    to: `      for(Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
         try {
            return c.getDeclaredField(name);
         } catch (NoSuchFieldException ignored) {
            // 往父类找（反编译把空 catch 丢了）
         }
      }`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicNet.java',
    from: `                     MosaicTileBlockEntity mosaic;
                     label24: {
                        mosaic = (MosaicTileBlockEntity)patt0$temp;
                        stack = player.getMainHandItem();
                        Item patt1$temp = stack.getItem();
                        if (patt1$temp instanceof BlockItem) {
                           BlockItem item = (BlockItem)patt1$temp;
                           if (item.getBlock() == HkMosaicTiles.block()) {
                              break label24;
                           }
                        }

                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                     }`,
    to: `                     MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)patt0$temp;
                     ItemStack stack = player.getMainHandItem();
                     Item patt1$temp = stack.getItem();
                     if (!(patt1$temp instanceof BlockItem item) || item.getBlock() != HkMosaicTiles.block()) {
                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                     }`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/fuzhou/FuzhouMachineCopy.java',
    from: `         Block stack = state.getBlock();
         if (stack instanceof XiamenTicketMachineBlock) {
            XiamenTicketMachineBlock block;
            label16: {
               block = (XiamenTicketMachineBlock)stack;
               stack = player.getMainHandItem();
               Item var8 = stack.getItem();
               if (var8 instanceof BlockItem) {
                  BlockItem item = (BlockItem)var8;
                  if (item.getBlock() == block) {
                     break label16;
                  }
               }

               stack = new ItemStack(block);
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }

            CompoundTag config = new CompoundTag();
            config.putInt("Mode", block.uiOf(state).ordinal());
            stack.getOrCreateTag().put("MachineConfig", config);
            player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
            return;
         }`,
    to: `         if (!(state.getBlock() instanceof XiamenTicketMachineBlock block)) {
            continue;
         }
         ItemStack stack = player.getMainHandItem();
         Item heldItem = stack.getItem();
         if (!(heldItem instanceof BlockItem item) || item.getBlock() != block) {
            stack = new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
         }

         CompoundTag config = new CompoundTag();
         config.putInt("Mode", block.uiOf(state).ordinal());
         stack.getOrCreateTag().put("MachineConfig", config);
         player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
         return;`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 6; ++i) {
         Button button = ButtonWidgetBuilder.create(Component.literal(FACE_NAMES[i]), (b) -> {
            this.face = i;`,
    to: `      for(int i = 0; i < 6; ++i) {
         int faceIndex = i;
         Button button = ButtonWidgetBuilder.create(Component.literal(FACE_NAMES[i]), (b) -> {
            this.face = faceIndex;`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = ButtonWidgetBuilder.create(Component.literal(toolNames[i]), (b) -> {
            this.tool = i;`,
    to: `      for(int i = 0; i < 3; ++i) {
         int toolIndex = i;
         Button button = ButtonWidgetBuilder.create(Component.literal(toolNames[i]), (b) -> {
            this.tool = toolIndex;`,
  },
  {
    rel: 'dev/js/mtrheadlight/machine/MachineConfigScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = ButtonWidgetBuilder.create(Component.literal(modeNames[i]), (b) -> {
            this.config = this.config.with(i, this.config.colorSource(), this.config.custom(), this.config.line(), this.config.text(), this.config.scroll());`,
    to: `      for(int i = 0; i < 3; ++i) {
         int value = i;
         Button button = ButtonWidgetBuilder.create(Component.literal(modeNames[i]), (b) -> {
            this.config = this.config.with(value, this.config.colorSource(), this.config.custom(), this.config.line(), this.config.text(), this.config.scroll());`,
  },
  {
    rel: 'dev/js/mtrheadlight/xiamen/XiamenObjects.java',
    from: 'private static void addSet(ItemGroupEvents.Entries entries, XiamenObjects.LineSet set) {',
    to: 'private static void addSet(Reg.TabEntries entries, XiamenObjects.LineSet set) {',
  },
];

function ensureImports(out) {
  const needed = [];
  if (/\bReg\./.test(out)) needed.push(`import ${PLATFORM}Reg;`);
  if (/\bTicks\./.test(out)) needed.push(`import ${PLATFORM}Ticks;`);
  if (/\bNet\./.test(out)) needed.push(`import ${PLATFORM}Net;`);
  if (/\bColors\./.test(out)) needed.push(`import ${PLATFORM}Colors;`);
  if (/RenderRouteBase\.RenderType/.test(out)) needed.push('import mtr.render.RenderRouteBase;');
  if (/ItemGroupEvents\./.test(out) && !/^package dev\.js\.mtrheadlight\.compat;/m.test(out)) {
    needed.push('import dev.js.mtrheadlight.compat.ItemGroupEvents;');
  }
  for (const imp of needed) {
    if (out.includes(imp + '\n') || out.includes(imp + '\r\n')) continue;
    const nl = out.indexOf('\n');
    out = out.slice(0, nl + 1) + imp + '\n' + out.slice(nl + 1);
  }
  return out;
}

function transform(src, rel) {
  let out = src;
  for (const entry of STRUCTURAL) {
    if (entry.rel !== rel) continue;
    const normalized = out.replace(/\r\n/g, '\n');
    if (normalized.includes(entry.from)) {
      out = normalized.split(entry.from).join(entry.to);
    }
  }
  out = rewriteOldRegistrations(out);
  out = rewriteTabBuilder(out);
  out = rewriteTabEntries(out);
  for (const [re, to] of CALL_192) out = out.replace(re, to);
  out = out.replace(/\bhandler\.player\b/g, 'player');
  // 删掉纯 Fabric 的 import（compat 自己的 import 保留：那是本模块的类）
  out = out.replace(/^import net\.fabricmc\.[^\n]*\r?\n/gm, '');
  return ensureImports(out);
}

for (const file of walk(GEN)) {
  const rel = path.relative(GEN, file).replace(/\\/g, '/');
  const before = fs.readFileSync(file, 'utf8');
  let after;
  if (FILE_OVERRIDES[rel] !== undefined) {
    after = FILE_OVERRIDES[rel];
  } else if (rel.includes('/compat/')) {
    after = before; // compat 下其它类原样
  } else {
    after = transform(before, rel);
  }
  if (after === before) continue;
  if (!DRY) fs.writeFileSync(file, after, 'utf8');
  changed.push(rel);
}

console.log(`${DRY ? '[dry-run] ' : ''}${changed.length} file(s) rewritten`);
for (const rel of changed) console.log(`  ${rel}`);

/* 2026-12 三批同步（深圳徽标 / BRT「站」开关 / 半高玻璃正反面）：见 tools/sync-batch-3.js */
try {
  const r = require('./sync-batch-3.js')(GEN, { dryRun: DRY });
  for (const c of r.changed) console.log(`  ★ ${c}`);
  for (const s of r.skipped) console.log(`  ★ skipped: ${s}`);
} catch (e) {
  console.error('[sync-batch-3] ' + (e && e.message ? e.message : e));
}
