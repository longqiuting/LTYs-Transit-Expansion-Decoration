#!/usr/bin/env node
/**
 * M4b-4 平台层机械修复器（可重跑、幂等）。
 *
 * java-gen 是 tools/remap-to-mojmap.sh 的生成物，所以「Fabric API → Forge 平台 shim」
 * 的调用点改写全部放在这里，重跑反编译管线后再跑一次本脚本即可复原。
 *
 * 只改「调用平台 API 的那几行」：
 *   1. 注册：Registry.register(BuiltInRegistries.X, id, v) → Reg.block/item/tab/sound/entityType
 *      FabricBlockEntityTypeBuilder.create(...).build() → Reg.blockEntityType(id, factory, blocks)
 *   2. 页签：ItemGroupEvents.modifyEntriesEvent(...).register(...) → Reg.tabEntries(...)
 *   3. 渲染：BlockEntityRendererRegistry/EntityRendererRegistry → Renderers；
 *      BlockRenderLayerMap.INSTANCE.putBlock → Layers.put
 *   4. 网络：ServerPlayNetworking/ClientPlayNetworking/PacketByteBufs/PlayerLookup/
 *      ServerPlayConnectionEvents/ClientPlayConnectionEvents → Net
 *   5. 环境：FabricLoader → Env；SimpleResourceReloadListener/ResourceManagerHelper → Resources
 *   6. 命令：ClientCommandManager/FabricClientCommandSource → Cmds + CommandSourceStack
 *   7. 入口：ClientModInitializer/ModInitializer → ClientInit/CommonInit
 *   8. 反编译残留：server.l() → isDedicatedServer()、completedFuture((Object)null) → (Void)null
 *      以及 XiamenClient 两处被丢掉的 raw provider cast。
 *
 * 类名 / 包名 / 业务逻辑一律不动。
 *
 * 用法：
 *   node tools/fix-java-gen-platform.js             # 应用
 *   node tools/fix-java-gen-platform.js --dry-run   # 只报改动
 */
'use strict';

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
// JAVA_GEN 环境变量可指向别的 java-gen（如 forge-v1.19.4/src/main/java-gen），默认仍是 forge/。
const GEN = process.env.JAVA_GEN
  ? path.resolve(process.env.JAVA_GEN)
  : path.join(ROOT, 'forge/src/main/java-gen');
const DRY = process.argv.includes('--dry-run');
const changed = [];

/* ---------------- 文件遍历 ---------------- */
function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else if (entry.name.endsWith('.java')) out.push(full);
  }
  return out;
}

/* ---------------- 括号配平 ---------------- */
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

/* ---------------- 注册调用改写 ---------------- */
const REG_CALL = 'Registry.register(';
const BET_CREATE = 'FabricBlockEntityTypeBuilder.create';
const TAB_BUILDER = 'FabricItemGroup.builder()';

function rewriteRegistrations(src) {
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(REG_CALL, i)) !== -1 && guard++ < 5000) {
    const open = i + REG_CALL.length - 1;
    const close = findClose(src, open);
    if (close < 0) break;
    const args = splitArgs(src.slice(open + 1, close));
    const registry = args[0];
    let repl = null;

    if (args.length === 3 && (registry === 'BuiltInRegistries.BLOCK' || registry === 'BuiltInRegistries.ITEM')) {
      repl = `${registry.endsWith('BLOCK') ? 'Reg.block' : 'Reg.item'}(${args[1]}, ${args[2]})`;
    } else if (args.length === 3 && registry === 'BuiltInRegistries.BLOCK_ENTITY_TYPE' && args[2].startsWith(BET_CREATE)) {
      const createOpen = args[2].indexOf(BET_CREATE) + BET_CREATE.length;
      const createClose = findClose(args[2], createOpen);
      if (createClose > 0) {
        const inner = splitArgs(args[2].slice(createOpen + 1, createClose));
        const factory = inner[0];
        const blocks = inner.slice(1).join(', ');
        repl = `Reg.blockEntityType(${args[1]}, ${factory}${blocks ? ', ' + blocks : ''})`;
      }
    } else if (args.length === 3 && registry === 'BuiltInRegistries.SOUND_EVENT' && args[2].startsWith('SoundEvent.createVariableRangeEvent(')) {
      repl = `Reg.sound(${args[1]})`;
    } else if (args.length === 3 && registry === 'BuiltInRegistries.ENTITY_TYPE' && args[2].startsWith('FabricEntityTypeBuilder.create(')) {
      const m = /^FabricEntityTypeBuilder\.create\(([^,]+),\s*([\s\S]+?)\)\.dimensions\(EntityDimensions\.fixed\(([^,]+),\s*([^)]+)\)\)\.trackRangeBlocks\((\d+)\)\.trackedUpdateRate\((\d+)\)\.build\(\)$/.exec(args[2]);
      if (m) {
        repl = `Reg.entityType(${args[1]}, ${m[2].trim()}, ${m[1].trim()}, ${m[3].trim()}, ${m[4].trim()}, ${m[5]}, ${m[6]})`;
      }
    } else if (args.length === 3 && registry === 'BuiltInRegistries.CREATIVE_MODE_TAB' && args[2].startsWith(TAB_BUILDER)) {
      let rest = args[2].slice(TAB_BUILDER.length);
      if (rest.startsWith('.title(')) {
        const titleOpen = TAB_BUILDER.length + '.title'.length;
        const titleClose = findClose(args[2], titleOpen);
        if (titleClose > 0) {
          const title = args[2].slice(titleOpen + 1, titleClose);
          rest = args[2].slice(titleClose + 1);
          if (rest.startsWith('.icon(')) {
            const iconOpen = args[2].indexOf('.icon(', titleClose) + '.icon'.length;
            const iconClose = findClose(args[2], iconOpen);
            if (iconClose > 0) {
              const icon = args[2].slice(iconOpen + 1, iconClose);
              repl = `Reg.tab(${args[1]}, ${title}, ${icon})`;
            }
          }
        }
      }
    }

    if (!repl) { i = close + 1; continue; }
    src = src.slice(0, i) + repl + src.slice(close + 1);
    i += repl.length;
  }
  return src;
}

/* ---------------- 页签条目 ---------------- */
const TAB_ENTRIES = 'ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ';
const TAB_ENTRIES_END = ')).register(';

function rewriteTabEntries(src) {
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(TAB_ENTRIES, i)) !== -1 && guard++ < 500) {
    const idStart = i + TAB_ENTRIES.length;
    const end = src.indexOf(TAB_ENTRIES_END, idStart);
    if (end < 0) break;
    const id = src.slice(idStart, end);
    const repl = `Reg.tabEntries(${id}, `;
    src = src.slice(0, i) + repl + src.slice(end + TAB_ENTRIES_END.length);
    i += repl.length;
  }
  return src;
}

/* ---------------- Fabric import 处置 ---------------- */
const PLATFORM = 'dev.js.mtrheadlight.forge.platform.';
const IMPORT_RULES = [
  ['import net.fabricmc.api.ClientModInitializer;', `import ${PLATFORM}ClientInit;`],
  ['import net.fabricmc.api.ModInitializer;', `import ${PLATFORM}CommonInit;`],
  ['import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;', `import ${PLATFORM}Renderers;`],
  ['import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;', `import ${PLATFORM}Layers;`],
  ['import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;', `import ${PLATFORM}Net;`],
  ['import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;', `import ${PLATFORM}Net;`],
  ['import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;', `import ${PLATFORM}Net;`],
  ['import net.fabricmc.fabric.api.networking.v1.PlayerLookup;', `import ${PLATFORM}Net;`],
  ['import net.fabricmc.loader.api.FabricLoader;', `import ${PLATFORM}Env;`],
  ['import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;', `import ${PLATFORM}Resources;`],
  ['import dev.js.mtrheadlight.platform.BuiltinPacks;', `import ${PLATFORM}BuiltinPacks;`],
  ['import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;', 'import net.minecraft.commands.CommandSourceStack;'],
  // 纯 Fabric 事件的 import：直接去掉（调用点已改写）
  ['import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;', null],
  ['import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;', null],
  ['import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;', null],
  ['import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;', null],
  ['import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;', null],
  ['import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;', null],
  ['import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;', `import ${PLATFORM}Colors;`],
  ['import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;', null],
  ['import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;', null],
  ['import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;', null],
  ['import net.fabricmc.fabric.api.resource.ResourceManagerHelper;', null],
  ['import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;', null],
  ['import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;', null],
  // 新功能用到的 Fabric 事件（Forge 侧 shim：Ticks / ServerEvents / Hud）
  ['import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;', null],
  ['import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;', null],
  ['import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;', null],
  ['import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;', null],
  ['import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;', null],
  ['import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;', null],
  ['import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;', null],
  ['import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;', null],
  // MTR 3.6.7 的 mtr.dispatch（Forge 3.6.6.1 没有）：改用平台反射兼容层
  ['import mtr.dispatch.TrainDispatchAction;', null],
  ['import mtr.dispatch.TrainDispatchResult;', null],
  ['import mtr.dispatch.TrainDispatchService;', null],
  ['import mtr.dispatch.TrainDispatchStatus;', null],
];

/* ---------------- 调用点表格 ---------------- */
const TEXT_RULES = [
  // 渲染
  ['BlockEntityRendererRegistry.register(', 'Renderers.ber('],
  ['EntityRendererRegistry.register(', 'Renderers.entity('],
  ['BlockRenderLayerMap.INSTANCE.putBlock(', 'Layers.put('],
  // 网络
  ['ServerPlayNetworking.canSend(', 'Net.canSend('],
  ['ServerPlayNetworking.send(', 'Net.send('],
  ['ClientPlayNetworking.canSend(', 'Net.canSend('],
  ['ClientPlayNetworking.send(', 'Net.sendToServer('],
  ['PacketByteBufs.create()', 'Net.buf()'],
  ['PlayerLookup.tracking(', 'Net.tracking('],
  ['PlayerLookup.all(', 'Net.allPlayers('],
  // 环境 / 资源
  ['FabricLoader.getInstance().getConfigDir()', 'Env.configDir()'],
  ['FabricLoader.getInstance().isModLoaded(', 'Env.isModLoaded('],
  ['(String)FabricLoader.getInstance().getModContainer("mtrlte").map((c) -> c.getMetadata().getVersion().getFriendlyString()).orElse("?")', 'Env.modVersion("mtrlte")'],
  ['FabricLoader.getInstance().getModContainer("minecraft").map((c) -> c.getMetadata().getVersion().getFriendlyString()).orElse("?")', 'Env.modVersion("minecraft")'],
  ['ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(', 'Resources.registerClient('],
  ['implements SimpleResourceReloadListener<Void>', 'implements Resources.ReloadListener'],
  ['CompletableFuture.completedFuture((Object)null)', 'CompletableFuture.completedFuture((Void)null)'],
  // 构造器形参是 EntityType<? extends X>，方法引用无法推断，换成显式 lambda
  ['Reg.entityType(PROJECTILE_ID, PowerBankProjectileEntity::new,', 'Reg.<PowerBankProjectileEntity>entityType(PROJECTILE_ID, (type, level) -> new PowerBankProjectileEntity(type, level),'],
  ['Reg.entityType(PROJECTILE_ID, (type, level) ->', 'Reg.<PowerBankProjectileEntity>entityType(PROJECTILE_ID, (type, level) ->'],
  // 命令
  ['ClientCommandManager.literal(', 'Cmds.literal('],
  ['ClientCommandManager.argument(', 'Cmds.argument('],
  ['ClientCommandRegistrationCallback.EVENT.register((ClientCommandRegistrationCallback)(dispatcher, registryAccess) -> {', 'Cmds.register((dispatcher) -> {'],
  ['source.sendFeedback(', 'Cmds.feedback(source, '],
  ['client.tell(', 'client.execute('],
  // 入口接口
  ['implements ClientModInitializer', 'implements ClientInit'],
  ['implements ModInitializer', 'implements CommonInit'],
  // 反编译残留
  ['server.l()', 'server.isDedicatedServer()'],
  // 页签监听器的函数式类型
  ['(ItemGroupEvents.ModifyEntries)', '(Reg.TabEntriesConsumer)'],
  // 新 jar 反编译把内层类型单独 import（ItemGroupEvents.ModifyEntries），cast 只剩短名
  ['(ModifyEntries)', '(Reg.TabEntriesConsumer)'],
  // ---- 新功能（dashboard / railing / esb）用到的 Fabric 事件 → 平台 shim ----
  ['ClientTickEvents.END_CLIENT_TICK.register((ClientTickEvents.EndTick)(client) ->', 'Ticks.client((client) ->'],
  ['KeyBindingHelper.registerKeyBinding(', 'Keys.register('],
  ['ClientLifecycleEvents.CLIENT_STOPPING.register((ClientLifecycleEvents.ClientStopping)(client) ->', 'Ticks.clientStopping(() ->'],
  ['ServerTickEvents.END_SERVER_TICK.register((ServerTickEvents.EndTick)(server) ->', 'ServerEvents.serverTick((server) ->'],
  ['ServerTickEvents.END_SERVER_TICK.register(', 'ServerEvents.serverTick('],
  ['ServerTickEvents.END_WORLD_TICK.register((ServerTickEvents.EndWorldTick)(world) ->', 'ServerEvents.worldTick((world) ->'],
  ['ServerTickEvents.END_WORLD_TICK.register(', 'ServerEvents.worldTick('],
  ['ServerChunkEvents.CHUNK_LOAD.register(', 'ServerEvents.chunkLoad('],
  ['ServerLifecycleEvents.SERVER_STOPPED.register((ServerLifecycleEvents.ServerStopped)(server) ->', 'ServerEvents.serverStopped((server) ->'],
  ['PlayerBlockBreakEvents.BEFORE.register((PlayerBlockBreakEvents.Before)(world, player, pos, state, entity) ->', 'ServerEvents.blockBreak((world, player, pos, state, entity) ->'],
  ['ServerPlayConnectionEvents.DISCONNECT.register((ServerPlayConnectionEvents.Disconnect)(handler, server) -> PLAYER_DIMENSION.remove(player.getUUID()));', 'Net.onPlayerLogout((player, server) -> PLAYER_DIMENSION.remove(player.getUUID()));'],
  ['ColorProviderRegistry.BLOCK.register(', 'Colors.block('],
  ['HudRenderCallback.EVENT.register(', 'Hud.register('],
  // 新版反编译把 BlockRenderLayerMap.INSTANCE 存进局部变量 layers，再调 layers.putBlock(...)
  ['layers.putBlock(', 'Layers.put('],
  ['BlockRenderLayerMap layers = BlockRenderLayerMap.INSTANCE;', ''],
  // 反编译把 MinecraftServer#isHost(GameProfile) 认成了 getLevel(...)
  ['server.getLevel(player.getGameProfile())', 'server.isSingleplayerOwner(player.getGameProfile())'],
  ['PlayerLookup.world(world)', 'world.players()'],
  ['FabricItemGroupEntries', 'Reg.TabEntries'],
  // ---- MTR 3.6.7 dispatch → EsbCompat 反射兼容层 ----
  ['TrainDispatchAction', 'EsbCompat.Action'],
  ['TrainDispatchResult', 'EsbCompat.Result'],
  ['TrainDispatchStatus', 'EsbCompat.Status'],
  ['TrainDispatchService.execute(', 'EsbCompat.execute('],
  ['siding.getTrains()', 'EsbCompat.trainsOf(siding)'],
  ['train.getRouteId()', 'EsbCompat.routeIdOf(train)'],
  ['} else if (dispatchMissing) {', '} else if (dispatchMissing || !EsbCompat.available()) {'],
  // ---- 反编译丢掉的 obfuscated/intermediary 名（MinecraftServer / Minecraft) ----
  ['server.D()', 'server.overworld()'],
  ['server.a(', 'server.getLevel('],
  ['server.ac()', 'server.getPlayerList()'],
  ['srv.ab()', 'srv.isRunning()'],
  // ---- 反编译类型/变量错误 ----
  ['(Minecraft)this', '(Minecraft)(Object)this'],
  ['(BlockEntity)this', '(BlockEntity)(Object)this'],
  ['(Player)this', '(Player)(Object)this'],
  ['return loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);', 'return (Boolean)loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);'],
  ['this.onPick.accept((Object)null);', 'this.onPick.accept((ResourceLocation)null);'],
  ['for(BlockPos node : new ArrayList(st.nodes))', 'for(BlockPos node : new ArrayList<BlockPos>(st.nodes))'],
  ['for(BlockPos node : new ArrayList(st.pendingNodes))', 'for(BlockPos node : new ArrayList<BlockPos>(st.pendingNodes))'],
  ['for(RopeSegmentBlockEntity.PairKey key : new ArrayList(st.pairCells.keySet()))', 'for(RopeSegmentBlockEntity.PairKey key : new ArrayList<RopeSegmentBlockEntity.PairKey>(st.pairCells.keySet()))'],
  ['for(BlockPos cell : new ArrayList(old))', 'for(BlockPos cell : new ArrayList<BlockPos>(old))'],
  ['BlockEntity rotationA = world.getBlockEntity(node);', 'BlockEntity rotationABe = world.getBlockEntity(node);'],
  ['if (rotationA instanceof RopeFenceBlockEntity) {', 'if (rotationABe instanceof RopeFenceBlockEntity) {'],
  ['RopeFenceBlockEntity be = (RopeFenceBlockEntity)rotationA;', 'RopeFenceBlockEntity be = (RopeFenceBlockEntity)rotationABe;'],
  ['for(ResourceLocation id : (List)tab.getValue())', 'for(ResourceLocation id : tab.getValue())'],
  ['Object count;', 'int count;'],
  ['return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap(m));', 'return m == null ? Map.of() : new HashMap<>(m);'],
  ['new ArrayList(state.all())', 'new ArrayList<XiamenEsbState.Engagement>(state.all())'],
  ['new ArrayList(XiamenEsbState.get(server).all())', 'new ArrayList<XiamenEsbState.Engagement>(XiamenEsbState.get(server).all())'],
  ['ServerPlayer playerLted = playerLted;', 'ServerPlayer playerLted = player;'],
  ['      for(int i = 0; i < 6; ++i) {\n         Button button = Button.builder(Component.literal(FACE_NAMES[i]), (b) -> {\n            this.face = i;', '      for(int i = 0; i < 6; ++i) {\n         int faceIndex = i;\n         Button button = Button.builder(Component.literal(FACE_NAMES[i]), (b) -> {\n            this.face = faceIndex;'],
  ['      for(int i = 0; i < 3; ++i) {\n         Button button = Button.builder(Component.literal(toolNames[i]), (b) -> {\n            this.tool = i;', '      for(int i = 0; i < 3; ++i) {\n         int toolIndex = i;\n         Button button = Button.builder(Component.literal(toolNames[i]), (b) -> {\n            this.tool = toolIndex;'],
  ['         for(int i = 0; i < 3; ++i) {\n            Button button = Button.builder(Component.literal(modeNames[i]), (b) -> {\n               this.config = this.config.with(i, ', '         for(int i = 0; i < 3; ++i) {\n            int modeIndex = i;\n            Button button = Button.builder(Component.literal(modeNames[i]), (b) -> {\n               this.config = this.config.with(modeIndex, '],
  ['         for(int i = 0; i < 3; ++i) {\n            Button button = Button.builder(Component.literal(displayNames[i]), (b) -> {\n               this.config = this.config.withDisplayMode(i);', '         for(int i = 0; i < 3; ++i) {\n            int displayIndex = i;\n            Button button = Button.builder(Component.literal(displayNames[i]), (b) -> {\n               this.config = this.config.withDisplayMode(displayIndex);'],
  ['Set<Long> live = pids.getPlatformIds();', 'Set<Long> liveIds = pids.getPlatformIds();'],
  ['if (live != null) {\n                  this.platformIds.addAll(live);\n                  this.initialPlatforms.addAll(live);', 'if (liveIds != null) {\n                  this.platformIds.addAll(liveIds);\n                  this.initialPlatforms.addAll(liveIds);'],
];

const JOIN_OLD = 'ServerPlayConnectionEvents.JOIN.register((ServerPlayConnectionEvents.Join)(handler, sender, server) -> {';
const JOIN_NEW = 'Net.onJoin((player, server) -> {';

const RAW_PROVIDER_OLD = [
  'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> doorRendererFactory = RenderPsdDoor::new;',
  'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> apgDoorRendererFactory = RenderPsdApgDoor::new;',
];
const RAW_PROVIDER_NEW = [
  'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> doorRendererFactory = (BlockEntityRendererProvider) RenderPsdDoor::new;',
  'BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> apgDoorRendererFactory = (BlockEntityRendererProvider) RenderPsdApgDoor::new;',
];

/* ---------------- import 补全 ---------------- */
const NEEDED_IMPORTS = [
  [/\bReg\./, `import ${PLATFORM}Reg;`],
  [/\bLayers\./, `import ${PLATFORM}Layers;`],
  [/\bRenderers\./, `import ${PLATFORM}Renderers;`],
  [/\bNet\./, `import ${PLATFORM}Net;`],
  [/\bEnv\./, `import ${PLATFORM}Env;`],
  [/\bResources\./, `import ${PLATFORM}Resources;`],
  [/\bBuiltinPacks\./, `import ${PLATFORM}BuiltinPacks;`],
  [/\bCmds\./, `import ${PLATFORM}Cmds;`],
  [/\bTicks\./, `import ${PLATFORM}Ticks;`],
  [/\bHud\./, `import ${PLATFORM}Hud;`],
  [/\bServerEvents\./, `import ${PLATFORM}ServerEvents;`],
  [/\bEsbCompat\./, `import ${PLATFORM}EsbCompat;`],
  [/\bKeys\./, `import ${PLATFORM}Keys;`],
  [/\bimplements ClientInit\b/, `import ${PLATFORM}ClientInit;`],
  [/\bimplements CommonInit\b/, `import ${PLATFORM}CommonInit;`],
];

function ensureImports(src) {
  const present = new Set(
    src.split(/\r?\n/).filter((l) => l.startsWith('import ')).map((l) => l.trim())
  );
  const missing = [];
  for (const [re, imp] of NEEDED_IMPORTS) {
    if (present.has(imp)) continue;
    if (!re.test(src)) continue;
    // 只在类体之前匹配（避免注释里的同名 token 触发）
    missing.push(imp);
    present.add(imp);
  }
  if (!missing.length) return src;
  const lines = src.split(/\r?\n/);
  let lastImport = -1;
  for (let i = 0; i < lines.length; i++) {
    if (lines[i].startsWith('import ')) lastImport = i;
  }
  if (lastImport < 0) return src;
  lines.splice(lastImport + 1, 0, ...missing);
  return lines.join('\n');
}

/* ---------------- 整文件替换（Fabric 专属桥接 → Forge 等价物） ---------------- */
const FILE_OVERRIDES = {
  'dev/js/mtrheadlight/ModMenuIntegration.java': `package dev.js.mtrheadlight;

import dev.js.mtrheadlight.decor.LtedDashboardScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Fabric 的 ModMenu 集成在 Forge 侧的等价物（M4b-4）。
 *
 * <p>Fabric 侧由 ModMenu 扫描 {@code ModMenuApi} 实现类；Forge 侧改由
 * {@code ClientBootstrap} 注册 {@code ConfigScreenHandler.ConfigScreenFactory}
 * 扩展点 —— 效果相同：模组列表里的「配置」按钮直接打开 LTED 仪表板。
 */
public final class ModMenuIntegration {

   private ModMenuIntegration() {
   }

   public static Screen configScreen(Screen parent) {
      return new LtedDashboardScreen(parent);
   }
}
`,
};

/* ---------------- 内层类型 import 还原 ---------------- */
/* 新版反编译会把 Fabric 事件的内层类型单独 import（如 ClientPlayConnectionEvents.Disconnect、
   ClientTickEvents.EndTick），调用点的强转因此只剩短名；下面的规则全按「Outer.Inner」全名写的。
   这里先把这类 import 去掉、把短名展开回 Outer.Inner，让规则照常命中。 */
function inflateNestedFabricImports(src) {
  const re = /^import (net\.fabricmc\.[\w.$]+)\.([A-Z][\w$]*)\.([A-Z][\w$]*);\s*$/;
  const nested = [];
  for (const l of src.split('\n')) {
    const m = l.trim().match(re);
    if (m) nested.push({ outer: m[2], inner: m[3] });
  }
  if (!nested.length) return src;
  let out = src.split(/\n/).filter((l) => !re.test(l.trim())).join('\n');
  for (const { outer, inner } of nested) {
    out = out.replace(new RegExp(`(?<![\\w.$])${inner}(?![\\w$])`, 'g'), `${outer}.${inner}`);
  }
  return out;
}

/* ---------------- 单文件处理 ---------------- */
function transform(src) {
  src = src.replace(/\r\n/g, '\n');
  let out = inflateNestedFabricImports(src);
  out = rewriteRegistrations(out);
  out = rewriteTabEntries(out);

  for (const [from, to] of IMPORT_RULES) {
    if (!out.includes(from)) continue;
    out = to === null
      ? out.split('\n').filter((l) => l.trim() !== from).join('\n')
      : out.split(from).join(to);
  }

  // JOIN 事件（放在 TEXT_RULES 之前：其它规则按新形参名 player 匹配）
  if (out.includes(JOIN_OLD)) {
    out = out.split(JOIN_OLD).join(JOIN_NEW);
    out = out.split('handler.player').join('player');
  }

  for (const [from, to] of TEXT_RULES) {
    if (out.includes(from)) out = out.split(from).join(to);
  }

  // FabricClientCommandSource 的类型/强转
  out = out.split('FabricClientCommandSource').join('CommandSourceStack');
  out = out.replace(
    /ClientPlayConnectionEvents\.DISCONNECT\.register\(\(ClientPlayConnectionEvents\.Disconnect\)\(handler, client\) -> ([^;]+)\);/g,
    'Net.onDisconnect(() -> $1);'
  );

  // 渲染器注册：lambda 形参
  out = out.replace(
    /ServerPlayNetworking\.registerGlobalReceiver\(([^,]+),\s*\(\s*server\s*,\s*player\s*,\s*handler\s*,\s*buf\s*,\s*\w+\s*\)\s*->/g,
    'Net.registerServer($1, (server, player, buf) ->'
  );
  out = out.replace(
    /ClientPlayNetworking\.registerGlobalReceiver\(([^,]+),\s*\(\s*client\s*,\s*handler\s*,\s*buf\s*,\s*\w+\s*\)\s*->/g,
    'Net.registerClient($1, (client, buf) ->'
  );

  // XiamenClient 被反编译丢掉的 raw cast
  for (let i = 0; i < RAW_PROVIDER_OLD.length; i++) {
    if (out.includes(RAW_PROVIDER_OLD[i])) out = out.split(RAW_PROVIDER_OLD[i]).join(RAW_PROVIDER_NEW[i]);
  }

  // AdAnimations / RopeIconCache 反编译把 int 帧计数和返回值合并到同一个局部变量 count
  if (out.includes('private static AdAnimations.Decoded decode(byte[] data)')) {
    out = out.replace(/count = null;(\s*)\} finally \{/, 'return null;$1} finally {');
    out = out.replace(/\r?\n\s*return \(AdAnimations\.Decoded\)count;\r?\n/, '\n');
  }
  if (out.includes('private static RopeIconCache.Decoded decodeGif(byte[] data)')) {
    out = out.replace(/count = null;(\s*)\} finally \{\s*\r?\n\s*closeQuietly\(iis, reader\);\s*\r?\n\s*\}\s*\r?\n\s*\r?\n\s*return \(RopeIconCache\.Decoded\)count;/, 'return null;$1} finally {\n         closeQuietly(iis, reader);\n      }');
  }
  // 内层局部变量与 BlockEntity live 重名（javac 不允许遮蔽）
  out = out.replace(/if \(live != null\) \{(\s*)this\.platformIds\.addAll\(live\);(\s*)this\.initialPlatforms\.addAll\(live\);/g,
    'if (liveIds != null) {$1this.platformIds.addAll(liveIds);$2this.initialPlatforms.addAll(liveIds);');
  // 断线回调签名 (player, server)
  out = out.replace(/Net\.onPlayerLogout\(\(player\) ->/g, 'Net.onPlayerLogout((player, server) ->');

  return ensureImports(out);
}

/* ---------------- 主流程 ---------------- */
for (const file of walk(GEN)) {
  const rel = path.relative(GEN, file).replace(/\\/g, '/');
  // Forge 侧手写版 PslClient 在 src/main/java（比反编译产物新），java-gen 这一份必须移除，
  // 否则同名类重复编译；PslObjects#registerClient() 已由手写版提供同名静态入口。
  if (rel === 'dev/js/mtrheadlight/xiamen/psl/PslClient.java') {
    if (!DRY) fs.unlinkSync(file);
    changed.push(rel + ' (removed: kept Forge-side src/main/java PslClient)');
    continue;
  }
  const before = fs.readFileSync(file, 'utf8');
  const after = FILE_OVERRIDES[rel] !== undefined ? FILE_OVERRIDES[rel] : transform(before);
  if (after === before) continue;
  if (!DRY) fs.writeFileSync(file, after, 'utf8');
  changed.push(rel);
}

console.log(`${DRY ? '[dry-run] ' : ''}${changed.length} file(s) rewritten`);
for (const rel of changed) console.log(`  ${rel}`);
