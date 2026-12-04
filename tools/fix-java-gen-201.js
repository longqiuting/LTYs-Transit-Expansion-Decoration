#!/usr/bin/env node
/**
 * 1.19.4 平台层机械修复器（可重跑、幂等）。
 *
 * 1.19.4 的反编译产物与 1.20.1 有几处「写法不同」的 Fabric API 调用，1.20.1 那版
 * fix-java-gen-platform.js 的表格匹配不到，这里补上：
 *
 *   1. 页签：FabricItemGroup.builder(id).title(t).icon(i).build() → Reg.tab(id, t, i)
 *             ItemGroupEvents.modifyEntriesEvent(id).register((Reg.TabEntriesConsumer)(e) -> ...)
 *             → Reg.tabEntries(id, e -> ...)
 *   2. 网络：ClientPlayNetworking/ServerPlayNetworking.registerGlobalReceiver(id, (…, responseSender) -> …)
 *            → Net.registerClient / Net.registerServer（形参名与 1.20.1 不同）
 *   3. tick：ClientTickEvents.END_CLIENT_TICK.register((ClientTickEvents.EndTick)(mc) -> …)
 *            → Ticks.client(mc -> …)（由 ClientBootstrap 挂 TickEvent.ClientTickEvent）
 *   4. 生命周期：ClientLifecycleEvents.CLIENT_STOPPING.register(...) → 删掉
 *            （Forge 没有等价事件；退出时进程回收）
 *   5. 染色：ColorProviderRegistry.BLOCK.register(color, new Block[]{…}) → Colors.block(color, …)
 *            （Colors 排队，由 ClientBootstrap 在 RegisterColorHandlersEvent.Block 回放）
 *   6. import 清理：删掉所有 net.fabricmc.* import，补 platform import；
 *            入口接口 ModInitializer/ClientModInitializer → CommonInit/ClientInit
 *
 * 用法：
 *   JAVA_GEN=<dir> node tools/fix-java-gen-194.js [--dry-run]
 */
'use strict';

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const GEN = process.env.JAVA_GEN
  ? path.resolve(process.env.JAVA_GEN)
  : path.join(ROOT, 'forge/src/main/java-gen');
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

/* 1) FabricItemGroup.builder(id).title(t).icon(i).build() → Reg.tab(id, t, i) */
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
    const m = /^\.title\(/.exec(rest);
    if (!m) { i = close + 1; continue; }
    const tOpen = close + 1 + '.title'.length;
    const tClose = findClose(src, tOpen);
    if (tClose < 0) break;
    const title = src.slice(tOpen + 1, tClose).trim();
    const afterTitle = src.slice(tClose + 1);
    const im = /^\.icon\(/.exec(afterTitle);
    if (!im) { i = close + 1; continue; }
    const iOpen = tClose + 1 + '.icon'.length;
    const iClose = findClose(src, iOpen);
    if (iClose < 0) break;
    const icon = src.slice(iOpen + 1, iClose).trim();
    const afterIcon = src.slice(iClose + 1);
    const bm = /^\.build\(\)/.exec(afterIcon);
    if (!bm) { i = close + 1; continue; }
    const end = iClose + 1 + '.build()'.length;
    const repl = `Reg.tab(${id}, ${title}, ${icon})`;
    src = src.slice(0, i) + repl + src.slice(end);
    i += repl.length;
  }
  return src;
}

/* 2) ItemGroupEvents.modifyEntriesEvent(id).register((Reg.TabEntriesConsumer)(e) -> … → Reg.tabEntries(id, e -> … */
function rewriteTabEntries(src) {
  const NEEDLE = 'ItemGroupEvents.modifyEntriesEvent(';
  const REG = '.register((Reg.TabEntriesConsumer)(entries) -> ';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 500) {
    const open = i + 'ItemGroupEvents.modifyEntriesEvent'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const id = src.slice(open + 1, close).trim();
    const after = src.slice(close + 1);
    if (!after.startsWith(REG)) { i = close + 1; continue; }
    const repl = `Reg.tabEntries(${id}, entries -> `;
    src = src.slice(0, i) + repl + src.slice(close + 1 + REG.length);
    i += repl.length;
  }
  return src;
}

/* 3) 网络接收器（1.19.4 的形参名是 responseSender） */
const NET_RULES = [
  [/ClientPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerClient('],
  [/ServerPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerServer('],
  [/\(client, handler, buf, responseSender\) ->/g, '(client, buf) ->'],
  [/\(server, player, handler, buf, responseSender\) ->/g, '(server, player, buf) ->'],
];

/* 4) tick / 生命周期 / 染色 */
const CALL_RULES = [
  [/ClientTickEvents\.END_CLIENT_TICK\.register\(\(ClientTickEvents\.EndTick\)\((\w+)\) ->/g, 'Ticks.client(($1) ->'],
  [/ClientLifecycleEvents\.CLIENT_STOPPING\.register\([^;]*\);/g, '/* CLIENT_STOPPING：Forge 无等价事件（进程退出时回收） */'],
  [/ClientPlayConnectionEvents\.DISCONNECT\.register\(\(ClientPlayConnectionEvents\.Disconnect\)\(handler, (\w+)\) ->/g,
    'Net.onDisconnect(() ->'],
  [/ColorProviderRegistry\.BLOCK\.register\(/g, 'Colors.block('],
  // 1.20.1 的 tick 注册还有「方法引用」写法（PoleProbe）
  [/ClientTickEvents\.END_CLIENT_TICK\.register\((\w+)::(\w+)\)/g, 'Ticks.client($1::$2)'],
  // getTicker 三元式丢泛型（与 1.20.1 ClockBlock 同一类）
  [/\? null : AmtrPoleBottomBlockEntity::tick;/g,
    '? null : (BlockEntityTicker<T>)(BlockEntityTicker<AmtrPoleBottomBlockEntity>)AmtrPoleBottomBlockEntity::tick;'],
  // 页签条目工具方法的形参类型（Fabric 的 FabricItemGroupEntries → Reg.TabEntries）
  [/\bFabricItemGroupEntries\b/g, 'Reg.TabEntries'],
  // 1.19.4 的 ColorProviderRegistry 是「一个 provider + Block 数组」，Forge 侧可变参数
  [/,\s*new Block\[\]\{([^}]*)\}\)/g, ', $1)'],
  // mixin 里被反编译丢掉的 (Object) 中转（1.19.4 的 setter 目标类没有共同父类）
  [/\(Minecraft\)this/g, '(Minecraft)(Object)this'],
  [/\(BlockEntity\)this/g, '(BlockEntity)(Object)this'],
  // 1.19.4 的 RenderRouteBase#RenderType 是 protected 嵌套类：不能 import，只能从子类里限定名访问
  [/^import mtr\.render\.RenderRouteBase\.RenderType;\r?\n/gm, ''],
  [/(?<![\w.])RenderType\.NONE/g, 'RenderRouteBase.RenderType.NONE'],
  // BlockEntityRendererProvider<T> 不变型：MTR 渲染器的 T 是基类实体，只能 raw cast
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenPSDDoor> factory = RenderPsdDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> factory = (BlockEntityRendererProvider) RenderPsdDoor::new;'],
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenAPGDoor> factory = RenderPsdApgDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> factory = (BlockEntityRendererProvider) RenderPsdApgDoor::new;'],
  // 反编译擦除：反射 getMethod().invoke 返回 Object
  [/return loaderClass\.getMethod\("isModLoaded", String\.class\)\.invoke\(loader, modId\);/g,
    'return (Boolean)loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);'],
  // 反编译擦除：裸 Map / List 不能再带类型
  [/Map<Long, Boolean> m = \(Map\)OVERRIDES\.get\(world\.dimension\(\)\);/g,
    'Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());'],
  [/for\(ResourceLocation id : \(List\)tab\.getValue\(\)\)/g,
    'for(ResourceLocation id : (List<ResourceLocation>)tab.getValue())'],
];

/*
 * 结构性修复表：反编译把 try/catch、标签块（label16/label24）、循环捕获的局部变量
 * 压成了非法 Java，这些没法用正则安全地表达，按「整段原文」精确替换（对本 jar 是确定性输出）。
 * 每项：rel, from, to
 */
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
    from: `                  if (patt0$temp instanceof MosaicTileBlockEntity mosaic) {
                     MosaicTileBlockEntity mosaic;
                     label24: {
                        stack = player.getMainHandItem();
                        Item patt1$temp = stack.getItem();
                        if (patt1$temp instanceof BlockItem item) {
                           if (item.getBlock() == HkMosaicTiles.block()) {
                              break label24;
                           }
                        }

                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                     }`,
    to: `                  if (patt0$temp instanceof MosaicTileBlockEntity mosaic) {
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
         if (stack instanceof XiamenTicketMachineBlock block) {
            XiamenTicketMachineBlock block;
            label16: {
               stack = player.getMainHandItem();
               Item var8 = stack.getItem();
               if (var8 instanceof BlockItem item) {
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
    rel: 'dev/js/mtrheadlight/xiamen/pids/PidsCopy.java',
    from: `            PidsXiamenBlockEntity pids;
            ItemStack stack;
            label16: {
               BlockState state = player.getLevel().getBlockState(candidate);
               stack = player.getMainHandItem();
               Item var9 = stack.getItem();
               if (var9 instanceof BlockItem item) {
                  if (item.getBlock() == state.getBlock()) {
                     break label16;
                  }
               }

               stack = new ItemStack(state.getBlock());
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }`,
    to: `            BlockState state = player.getLevel().getBlockState(candidate);
            ItemStack stack = player.getMainHandItem();
            Item heldItem = stack.getItem();
            if (!(heldItem instanceof BlockItem item) || item.getBlock() != state.getBlock()) {
               stack = new ItemStack(state.getBlock());
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }`,
  },
  {
    rel: 'dev/js/mtrheadlight/machine/MachineConfigScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = Button.builder(Component.literal(modeNames[i]), (b) -> {
            this.config = this.config.with(i, this.config.colorSource(),`,
    to: `      for(int i = 0; i < 3; ++i) {
         int value = i;
         Button button = Button.builder(Component.literal(modeNames[i]), (b) -> {
            this.config = this.config.with(value, this.config.colorSource(),`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 6; ++i) {
         Button button = Button.builder(Component.literal(FACE_NAMES[i]), (b) -> {
            this.face = i;`,
    to: `      for(int i = 0; i < 6; ++i) {
         int faceIndex = i;
         Button button = Button.builder(Component.literal(FACE_NAMES[i]), (b) -> {
            this.face = faceIndex;`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = Button.builder(Component.literal(toolNames[i]), (b) -> {
            this.tool = i;`,
    to: `      for(int i = 0; i < 3; ++i) {
         int toolIndex = i;
         Button button = Button.builder(Component.literal(toolNames[i]), (b) -> {
            this.tool = toolIndex;`,
  },
  {
    rel: 'dev/js/mtrheadlight/xiamen/psl/PslDoorOverride.java',
    from: 'return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap(m));',
    to: 'return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap<Long, Boolean>(m));',
  },
  // 1.20.1 的这两处反编译形态是「显式 cast 版」的 label 块（1.19.4 是 instanceof 模式版），文本不同，另列一条。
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
            }`,
    to: `         XiamenTicketMachineBlock block = state.getBlock() instanceof XiamenTicketMachineBlock b ? b : null;
         ItemStack stack;
         if (block != null) {
            stack = player.getMainHandItem();
            Item var8 = stack.getItem();
            if (!(var8 instanceof BlockItem) || ((BlockItem)var8).getBlock() != block) {
               stack = new ItemStack(block);
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicNet.java',
    from: `                  if (patt0$temp instanceof MosaicTileBlockEntity) {
                     MosaicTileBlockEntity mosaic;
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
    to: `                  if (patt0$temp instanceof MosaicTileBlockEntity) {
                     MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)patt0$temp;
                     ItemStack stack = player.getMainHandItem();
                     Item patt1$temp = stack.getItem();
                     if (!(patt1$temp instanceof BlockItem item) || item.getBlock() != HkMosaicTiles.block()) {
                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                     }`,
  },
];

const PLATFORM = 'dev.js.mtrheadlight.forge.platform.';
const NEEDED_IMPORTS = [
  [/\bReg\./, `import ${PLATFORM}Reg;`],
  [/\bLayers\./, `import ${PLATFORM}Layers;`],
  [/\bRenderers\./, `import ${PLATFORM}Renderers;`],
  [/\bNet\./, `import ${PLATFORM}Net;`],
  [/\bEnv\./, `import ${PLATFORM}Env;`],
  [/\bResources\./, `import ${PLATFORM}Resources;`],
  [/\bCmds\./, `import ${PLATFORM}Cmds;`],
  [/\bTicks\./, `import ${PLATFORM}Ticks;`],
  [/\bColors\./, `import ${PLATFORM}Colors;`],
  [/RenderRouteBase\.RenderType/, 'import mtr.render.RenderRouteBase;'],
  [/\bimplements ClientInit\b/, `import ${PLATFORM}ClientInit;`],
  [/\bimplements CommonInit\b/, `import ${PLATFORM}CommonInit;`],
];

function ensureImports(src) {
  const lines = src.split(/\r?\n/);
  const present = new Set(lines.filter((l) => l.startsWith('import ')).map((l) => l.trim()));
  const missing = [];
  const body = lines.filter((l) => !l.startsWith('import ')).join('\n');
  for (const [re, imp] of NEEDED_IMPORTS) {
    if (present.has(imp)) continue;
    if (!re.test(body)) continue;
    missing.push(imp);
    present.add(imp);
  }
  if (!missing.length) return src;
  let lastImport = -1;
  for (let i = 0; i < lines.length; i++) {
    if (lines[i].startsWith('import ')) lastImport = i;
  }
  if (lastImport < 0) return src;
  lines.splice(lastImport + 1, 0, ...missing);
  return lines.join('\n');
}

function inflateNestedFabricImports(src) {
  const re = /^import (net\.fabricmc\.[\w.$]+)\.([A-Z][\w$]*)\.([A-Z][\w$]*);\s*$/;
  const nested = [];
  for (const l of src.split(/\n/)) {
    const m = l.trim().match(re);
    if (m) nested.push({ outer: m[2], inner: m[3] });
  }
  if (!nested.length) return src;
  let out = src.split(/\n/).filter((l) => !re.test(l.trim().replace(/\r$/, ''))).join('\n');
  for (const { outer, inner } of nested) {
    out = out.replace(new RegExp(`(?<![\\w.$])${inner}(?![\\w$])`, 'g'), `${outer}.${inner}`);
  }
  return out;
}

function transform(src, rel) {
  let out = inflateNestedFabricImports(src);
  // 结构性修复（整段精确替换，见 STRUCTURAL）。反编译产物是 CRLF，模板用 LF —— 先归一化再比。
  for (const entry of STRUCTURAL) {
    if (entry.rel !== rel) continue;
    const normalized = out.replace(/\r\n/g, '\n');
    if (normalized.includes(entry.from)) {
      out = normalized.split(entry.from).join(entry.to);
    }
  }

  out = rewriteTabBuilder(out);
  out = rewriteTabEntries(out);

  for (const [re, to] of NET_RULES) out = out.replace(re, to);
  for (const [re, to] of CALL_RULES) out = out.replace(re, to);

  out = out.replace(/^import net\.fabricmc\..*\r?\n/gm, '');
  out = out.replace(/\bimplements ModInitializer\b/, 'implements CommonInit');
  out = out.replace(/\bimplements ClientModInitializer\b/, 'implements ClientInit');
  return ensureImports(out);
}

for (const file of walk(GEN)) {
  const rel = path.relative(GEN, file).replace(/\\/g, '/');
  const before = fs.readFileSync(file, 'utf8');
  const after = transform(before, rel);
  if (after === before) continue;
  if (!DRY) fs.writeFileSync(file, after, 'utf8');
  changed.push(rel);
}

console.log(`${DRY ? '[dry-run] ' : ''}${changed.length} file(s) rewritten`);
for (const rel of changed) console.log(`  ${rel}`);
