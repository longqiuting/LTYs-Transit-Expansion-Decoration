#!/usr/bin/env node
/**
 * 1.18.2 平台层机械修复器（可重跑、幂等）。
 *
 * 1.18.2 的反编译产物与 1.19.4 有几处结构性差异，1.19.4 那版 fixer 的表格匹配不到：
 *
 *   1. 注册：1.18.2 的 Fabric 树用的是 vanilla 的
 *        Registry.register(Registry.BLOCK|ITEM|BLOCK_ENTITY_TYPE|ENTITY_TYPE|SOUND_EVENT, id, v)
 *      而 1.19.4 是 BuiltInRegistries + Registry.register(Registry<T>, id, v)（已被
 *      fix-java-gen-platform.js 改写）。这里按 1.18.2 的写法逐个改到 Reg.*（DeferredRegister）：
 *        Reg.block / Reg.item / Reg.blockEntityType(id, factory, blocks…) / Reg.entityType(...) / Reg.sound
 *   2. 页签：1.18.2 的 compat/FabricItemGroup 内部走 FabricItemGroupBuilder + ItemGroupEvents 静态缓冲，
 *      业务代码只调 compat 类，所以只改 compat/FabricItemGroup.build() 一行 → Reg.tab(id, title, icon, buffer)。
 *      1.18.2 Forge 没有页签注册表/事件，Reg 侧改为「把条目挂到原版装饰栏」。
 *   3. tick / 生命周期 / 染色 / 网络：与 1.19.4 同样的 Fabric API，沿用同一套替换表。
 *
 * 用法：
 *   JAVA_GEN=<dir> node tools/fix-java-gen-182.js [--dry-run]
 */
'use strict';

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const GEN = process.env.JAVA_GEN
  ? path.resolve(process.env.JAVA_GEN)
  : path.join(ROOT, 'forge-v1.18.2/src/main/java-gen');
const DRY = process.argv.includes('--dry-run');
const changed = [];
const stats = { block: 0, item: 0, bet: 0, entity: 0, sound: 0, tab: 0 };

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

/** 按顶层逗号切参数。 */
function splitArgs(s) {
  const out = [];
  let depth = 0;
  let quote = null;
  let start = 0;
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    if (quote) {
      if (c === '\\') { i++; continue; }
      if (c === quote) quote = null;
      continue;
    }
    if (c === '"' || c === "'") { quote = c; continue; }
    if (c === '(' || c === '{' || c === '[' || c === '<') depth++;
    else if (c === ')' || c === '}' || c === ']' || c === '>') depth--;
    else if (c === ',' && depth === 0) {
      out.push(s.slice(start, i).trim());
      start = i + 1;
    }
  }
  const last = s.slice(start).trim();
  if (last) out.push(last);
  return out;
}

/* ---- 1) Registry.register(Registry.KIND, id, value) → Reg.* ---- */
function rewriteRegistrations(src) {
  const NEEDLE = 'Registry.register(Registry.';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 500) {
    const kindStart = i + NEEDLE.length;
    const kindEnd = src.indexOf(',', kindStart);
    if (kindEnd < 0) break;
    const kind = src.slice(kindStart, kindEnd).trim();
    const open = i + 'Registry.register'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const args = splitArgs(src.slice(open + 1, close));
    // 1.18.2 的签名是 (registry, id, value)，registry 已经在 kind 里
    if (args.length < 3) { i = close + 1; continue; }

    const id = args[1];
    const value = args.slice(2).join(', ').trim();
    let repl = null;

    if (kind === 'BLOCK') {
      repl = `Reg.block(${id}, ${value})`;
      stats.block++;
    } else if (kind === 'ITEM') {
      repl = `Reg.item(${id}, ${value})`;
      stats.item++;
    } else if (kind === 'SOUND_EVENT') {
      repl = `Reg.sound(${id})`;
      stats.sound++;
    } else if (kind === 'BLOCK_ENTITY_TYPE') {
      // FabricBlockEntityTypeBuilder.create(factory, blocks…).build()
      const m = /^FabricBlockEntityTypeBuilder\.create\(([\s\S]*)\)\.build\(\)$/.exec(value);
      if (m) {
        const inner = splitArgs(m[1]);
        const factory = inner[0];
        const blocks = inner.slice(1).join(', ');
        repl = `Reg.blockEntityType(${id}, ${factory}, ${blocks})`;
        stats.bet++;
      }
    } else if (kind === 'ENTITY_TYPE') {
      // FabricEntityTypeBuilder.create(cat, factory).dimensions(EntityDimensions.fixed(w, h))
      //   .trackRangeBlocks(r).trackedUpdateRate(u).build()
      const m = /^FabricEntityTypeBuilder\.create\(([\s\S]*?)\)\s*\.dimensions\(EntityDimensions\.fixed\(([^)]*)\)\)\s*\.trackRangeBlocks\(([^)]*)\)\s*\.trackedUpdateRate\(([^)]*)\)\s*\.build\(\)$/.exec(value);
      if (m) {
        const head = splitArgs(m[1]);
        const cat = head[0];
        const factory = head.slice(1).join(', ');
        const wh = splitArgs(m[2]);
        repl = `Reg.entityType(${id}, ${factory}, ${cat}, ${wh[0]}, ${wh[1]}, ${m[3]}, ${m[4]})`;
        stats.entity++;
      }
    }

    if (!repl) { i = close + 1; continue; }
    src = src.slice(0, i) + repl + src.slice(close + 1);
    i += repl.length;
  }
  return src;
}

/* ---- 2) compat/FabricItemGroup.build() → Reg.tab(..., buffer) ---- */

/* 反编译把空 catch 丢了 → try 没有 catch（与本 javac 的确定性输出逐字匹配） */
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
    // label16 + 重复声明的模式变量：整段改成等价的无标签写法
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
            player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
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
         player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
         return;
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
    // 反编译把 lambda 的返回局部量擦成 Object，1.18.2 的 javac 不再接受
    rel: 'dev/js/mtrheadlight/mixin/mtr/RouteAsyncScopeMixin.java',
    from: `            Object var4;`,
    to: `            U var4;`,
  },
  {
    // 循环变量被 lambda 捕获（非 effectively final）
    rel: 'dev/js/mtrheadlight/machine/MachineConfigScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = Buttons.builder(new TextComponent(modeNames[i]), (b) -> {
            this.config = this.config.with(i, this.config.colorSource(),`,
    to: `      for(int i = 0; i < 3; ++i) {
         int value = i;
         Button button = Buttons.builder(new TextComponent(modeNames[i]), (b) -> {
            this.config = this.config.with(value, this.config.colorSource(),`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 6; ++i) {
         Button button = Buttons.builder(new TextComponent(FACE_NAMES[i]), (b) -> {
            this.face = i;`,
    to: `      for(int i = 0; i < 6; ++i) {
         int faceIndex = i;
         Button button = Buttons.builder(new TextComponent(FACE_NAMES[i]), (b) -> {
            this.face = faceIndex;`,
  },
  {
    rel: 'dev/js/mtrheadlight/region/hk/MosaicScreen.java',
    from: `      for(int i = 0; i < 3; ++i) {
         Button button = Buttons.builder(new TextComponent(toolNames[i]), (b) -> {
            this.tool = i;`,
    to: `      for(int i = 0; i < 3; ++i) {
         int toolIndex = i;
         Button button = Buttons.builder(new TextComponent(toolNames[i]), (b) -> {
            this.tool = toolIndex;`,
  },
  {
    // label16：模式变量重复声明 + stack 声明被吞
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
];

const TAB_BUILD_RE = /return FabricItemGroupBuilder\.create\(this\.id\)\.icon\(this\.icon\)\.appendItems\(\(stacks\) -> stacks\.addAll\(ItemGroupEvents\.buffer\(this\.id\)\)\)\.build\(\);/;

function rewriteTabBuild(src) {
  if (!TAB_BUILD_RE.test(src)) return src;
  stats.tab++;
  return src.replace(
      TAB_BUILD_RE,
      'return Reg.tab(this.id, this.displayName, this.icon, ItemGroupEvents.buffer(this.id));');
}

/* ---- 3) Fabric API 调用点（与 1.19.4 同一套写法） ---- */
const NET_RULES = [
  [/ClientPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerClient('],
  [/ServerPlayNetworking\.registerGlobalReceiver\(/g, 'Net.registerServer('],
  [/\(client, handler, buf, responseSender\) ->/g, '(client, buf) ->'],
  [/\(server, player, handler, buf, responseSender\) ->/g, '(server, player, buf) ->'],
  [/\(client, handler, buf, sender\) ->/g, '(client, buf) ->'],
  [/\(server, player, handler, buf, sender\) ->/g, '(server, player, buf) ->'],
];

const CALL_RULES = [
  [/ClientTickEvents\.END_CLIENT_TICK\.register\(\(ClientTickEvents\.EndTick\)\((\w+)\) ->/g, 'Ticks.client(($1) ->'],
  [/ClientTickEvents\.END_CLIENT_TICK\.register\((\w+)::(\w+)\);/g, 'Ticks.client($1::$2);'],
  [/ClientLifecycleEvents\.CLIENT_STOPPING\.register\([^;]*\);/g,
    '/* CLIENT_STOPPING：Forge 无等价事件（进程退出时回收） */'],
  [/ClientPlayConnectionEvents\.DISCONNECT\.register\(\(ClientPlayConnectionEvents\.Disconnect\)\(handler, (\w+)\) ->/g,
    'Net.onDisconnect(() ->'],
  [/ColorProviderRegistry\.BLOCK\.register\(/g, 'Colors.block('],
  [/,\s*new Block\[\]\{([^}]*)\}\)/g, ', $1)'],
  // MTR 的 RenderRouteBase.RenderType 是 protected 嵌套类：1.18.2 的 javac 拒绝 import，只能限定名访问
  [/^import mtr\.render\.RenderRouteBase\.RenderType;\r?\n/gm, ''],
  [/(?<![\w.])RenderType\.NONE/g, 'RenderRouteBase.RenderType.NONE'],
  // mixin 里被反编译丢掉的 (Object) 中转
  [/\(Minecraft\)this/g, '(Minecraft)(Object)this'],
  [/\(BlockEntity\)this/g, '(BlockEntity)(Object)this'],
  // 反射 getMethod().invoke 的返回被擦成 Object
  [/return loaderClass\.getMethod\("isModLoaded", String\.class\)\.invoke\(loader, modId\);/g,
    'return (Boolean)loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);'],
  // 1.18.2 的 MinecraftServer 没有 1.19 的 overWorld()/D() 简写（反编译残留的混淆名）
  [/ServerLevel overworld = server\.D\(\);/g, 'ServerLevel overworld = server.overworld();'],
  // Optional<SoundEvent>.orElse 的 null 需要目标类型
  [/orElse\(\(Object\)null\)/g, 'orElse((SoundEvent)null)'],
  // Raw Set 的三元表达式在 1.18.2 推断成 Set<Object>
  [/return \(Set<Long>\)\(value instanceof Set \? new LinkedHashSet\(\(Set\)value\) : Collections\.emptySet\(\)\);/g,
    'return (Set<Long>)(Set) (value instanceof Set ? new LinkedHashSet((Set)value) : Collections.emptySet());'],
  // 方法引用进泛型函数式接口：1.18.2 需要显式 raw 中转
  [/\? null : ClockBlockEntity::tick;/g, '? null : (BlockEntityTicker<T>)(BlockEntityTicker) ClockBlockEntity::tick;'],
  // 反编译擦除：裸 List / Map
  [/for\(ResourceLocation id : \(List\)tab\.getValue\(\)\)/g,
    'for(ResourceLocation id : (List<ResourceLocation>)tab.getValue())'],
  [/return \(Map<Long, Boolean>\)\(m == null \? Map\.of\(\) : new HashMap\(m\)\);/g,
    'return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap<Long, Boolean>(m));'],
  // 反编译残留的混淆名：MinecraftServer#k() = isDedicatedServer()
  [/!server\.k\(\)/g, '!server.isDedicatedServer()'],
  // MTR 渲染器的 T 是基类实体，泛型不变型 → raw cast（1.18.2 的 javac 比 1.19.4 更严）
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenPSDDoor> factory = RenderPsdDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> factory = (BlockEntityRendererProvider) RenderPsdDoor::new;'],
  [/BlockEntityRendererProvider<XiamenPsdBlocks\.TileEntityXiamenAPGDoor> factory = RenderPsdApgDoor::new;/g,
    'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> factory = (BlockEntityRendererProvider) RenderPsdApgDoor::new;'],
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

function transform(src, rel) {
  let out = src;
  // 结构性修复：反编译产物是 CRLF，模板是 LF —— 先归一化再比。
  for (const entry of STRUCTURAL) {
    if (entry.rel !== rel) continue;
    const normalized = out.replace(/\r\n/g, '\n');
    if (normalized.includes(entry.from)) {
      out = normalized.split(entry.from).join(entry.to);
    }
  }
  out = rewriteRegistrations(out);
  out = rewriteTabBuild(out);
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
console.log(`  registrations: block=${stats.block} item=${stats.item} bet=${stats.bet} ` +
    `entity=${stats.entity} sound=${stats.sound} tab=${stats.tab}`);
for (const rel of changed) console.log(`  ${rel}`);

/* 2026-12 三批同步（深圳徽标 / BRT「站」开关 / 半高玻璃正反面）：见 tools/sync-batch-3.js */
try {
  const r = require('./sync-batch-3.js')(GEN, { dryRun: DRY });
  for (const c of r.changed) console.log(`  ★ ${c}`);
  for (const s of r.skipped) console.log(`  ★ skipped: ${s}`);
} catch (e) {
  console.error('[sync-batch-3] ' + (e && e.message ? e.message : e));
}
