// Translate the limited set of loader API calls used by LTED. Run from forge/.
const fs = require('node:fs'), path = require('node:path');
const raw = 'build/bridge/raw', dest = 'build/generated/ltedForge';
const platform = 'dev.js.mtrheadlight.forge.platform';
// Hand-ported integrations retained from the first Forge version.
const native = new Set([
  'Commands', 'ModMenuIntegration', 'RegistrySelfCheck'
]);
function adapt(src, name) {
  // Share ESB restore/queue logic with Fabric. Keep the optional dispatch API
  // behind the Forge bridge for installations still on MTR 3.6.6.1.
  if(name==='XiamenEsbDispatch') src=src
    .replace(/^import mtr\.dispatch\..*;$/gm,'')
    .replaceAll('TrainDispatchAction','EsbCompat.Action')
    .replaceAll('TrainDispatchResult','EsbCompat.Result')
    .replaceAll('TrainDispatchStatus','EsbCompat.Status')
    .replaceAll('TrainDispatchService.execute(', 'EsbCompat.execute(')
    .replaceAll('siding.getTrains()', 'EsbCompat.trainsOf(siding)')
    .replaceAll('train.getRouteId()', 'EsbCompat.routeIdOf(train)');
  if (['XiamenMachineBlock','ChargerBlock','DrinksMachineBlock'].includes(name))
    src=src.replace(/(?<!\.)\bbox\(/g,'ltedBox(');
  if (name==='PowerBankItem') src=src.replace(/(?<!\.)\bisDamaged\(/g,'isBankDamaged(');
  src=src.replaceAll('PowerBankItem.isDamaged(', 'PowerBankItem.isBankDamaged(');
  // Forge MTR calls createBlockEntity even for classes that override vanilla newBlockEntity.
  src=src.replace(/(public BlockEntityMapper )newBlockEntity(\([^)]*\))\s*\{/g,
    '$1newBlockEntity$2 { return createBlockEntity(pos, state); }\n        $1createBlockEntity$2 {');
  if(name==='RenderPsdDoorTextureMixin') src=src
    .replaceAll('import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;','')
    .replaceAll('@WrapWithCondition(', '@Redirect(')
    .replaceAll('private boolean lte$showDefaultLamp','private void lte$showDefaultLamp')
    .replaceAll('return !XiamenTextures.hasCustomLamp();','if (!XiamenTextures.hasCustomLamp()) RenderTrains.scheduleRender(id, flag, layer, draw);')
    .replaceAll('private boolean lte$showDefaultNotice','private void lte$showDefaultNotice')
    .replaceAll('BiConsumer<?, ?> draw','BiConsumer<com.mojang.blaze3d.vertex.PoseStack, com.mojang.blaze3d.vertex.VertexConsumer> draw')
    .replaceAll('return !XiamenTextures.hasLockedPsdPrint();','if (!XiamenTextures.hasLockedPsdPrint()) RenderTrains.scheduleRender(id, flag, layer, draw);');
  if(name==='DecorClient') src=src.replace('XiamenPlatformModel.register();','');
  // @Shadow names are string-level Mixin contracts, not vanilla Java overrides.
  if(name==='RopeFenceUnbindClientMixin') src=src.replace('Minecraft client;', 'Minecraft f_105189_;').replaceAll('this.client','this.f_105189_');
  if(name==='RopeFenceUnbindServerMixin') src=src.replace('ServerLevel world;', 'ServerLevel f_9244_;').replace('ServerPlayer player;', 'ServerPlayer f_9245_;')
    .replaceAll('this.world','this.f_9244_').replaceAll('this.player','this.f_9245_');
  if(name==='HostProbe') src=src.replace(/try \{\s*final Class<\?> loaderClass[\s\S]*?\n        \}\n    \}/,
    'return Env.isModLoaded(modId);\n    }');
  if(name==='FangsuTicketPacketsMixin') src=src.replace(
    'open(Lnet/minecraft/class_3222;Lnet/minecraft/class_2338;Z)V',
    'open(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Z)V').replace(
    'Lnet/minecraft/class_1937;method_8321(Lnet/minecraft/class_2338;)Lnet/minecraft/class_2586;',
    'Lnet/minecraft/world/level/Level;m_7702_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;');
  if(name==='TrainDoorLockMixin') src=src.replace('Lnet/minecraft/class_1937;Lnet/minecraft/class_2248;Lnet/minecraft/class_2338;',
    'Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;');
  return src
    .replace(/^import net\.fabricmc\..*;\s*$/gm,'')
    .replace(/^(package [^;]+;)/m,'$1\nimport '+platform+'.*;')
    .replace(/net\.fabricmc\.(?:fabric\.api\.|api\.)(?:[a-z0-9_]+\.)*/g,'')
    .replace(/\bClientModInitializer\b/g,'ClientInit').replace(/\bModInitializer\b/g,'CommonInit')
    .replace(/if \(!ResourceManagerHelper\.registerBuiltinResourcePack\([\s\S]*?\n        }/,'')
    .replaceAll('FabricLoader.getInstance().getConfigDir()', 'Env.configDir()')
    .replaceAll('FabricLoader.getInstance().isModLoaded(', 'Env.isModLoaded(')
    .replace(/ItemGroupEvents\.modifyEntriesEvent\(\s*net\.minecraft\.resources\.ResourceKey\.create\(\s*net\.minecraft\.core\.registries\.Registries\.CREATIVE_MODE_TAB,\s*([^;]*?)\)\)\s*\.register\(/g, 'Reg.tabEntries($1, ')
    .replaceAll('FabricItemGroupEntries','Reg.TabEntries')
    .replace(/net\.minecraft\.core\.Registry\.register\(\s*net\.minecraft\.core\.registries\.BuiltInRegistries\.(\w+),\s*/g,(_,kind)=>{
        const fn = {BLOCK:'block', ITEM:'item', BLOCK_ENTITY_TYPE:'deferBlockEntity', SOUND_EVENT:'deferSound', CREATIVE_MODE_TAB:'deferTab',ENTITY_TYPE:'entityType'}[kind];
        if(!fn) throw Error(kind);
        return 'Reg.'+fn+'(';
    })
    .replace(/FabricBlockEntityTypeBuilder\s*\.create\(([\s\S]*?)\)\s*\.build\(\)/g,'net.minecraft.world.level.block.entity.BlockEntityType.Builder.of($1).build(null)')
    .replace(/FabricEntityTypeBuilder\.<FreightCart>create\([\s\S]*?\.build\(\)/,'FreightCart::new, net.minecraft.world.entity.MobCategory.MISC, 0.84F, 1.19F, 4, 2')
    .replace(/FabricEntityTypeBuilder\.<Seat>create\([\s\S]*?\.build\(\)/,'Seat::new, net.minecraft.world.entity.MobCategory.MISC, 0.12F, 0.12F, 3, 10')
    .replace(/FabricEntityTypeBuilder\.<SharedBike>create\([\s\S]*?\.build\(\)/,'SharedBike::new, net.minecraft.world.entity.MobCategory.MISC, 0.84F, 1.25F, 4, 2')
    .replace(/FabricEntityTypeBuilder\.<PowerBankProjectileEntity>create\([\s\S]*?\.build\(\)/,'PowerBankProjectileEntity::new, net.minecraft.world.entity.MobCategory.MISC, 0.25F, 0.25F, 4, 10')
    .replaceAll('FabricItemGroup.builder()', 'net.minecraft.world.item.CreativeModeTab.builder()')
    .replaceAll('KeyBindingHelper.registerKeyBinding(', 'Keys.register(')
    .replaceAll('BlockEntityRendererRegistry.register(', 'Renderers.ber(')
    .replaceAll('EntityRendererRegistry.register(', 'Renderers.entity(')
    .replaceAll('ColorProviderRegistry.BLOCK.register(', 'Colors.block(')
    .replaceAll('BlockRenderLayerMap.INSTANCE.putBlock(', 'Layers.put(')
    .replace('final var layers = BlockRenderLayerMap.INSTANCE;', '')
    .replaceAll('layers.putBlock(', 'Layers.put(')
    .replaceAll('HudRenderCallback.EVENT.register(', 'Hud.register(')
    .replaceAll('PlayerLookup.all(', 'Net.allPlayers(')
    .replaceAll('PlayerLookup.tracking(', 'Net.tracking(')
    .replaceAll('PlayerLookup.world(world)', 'world.players()')
    .replaceAll('PacketByteBufs.create()', 'Net.buf()')
    .replaceAll('ClientPlayNetworking.send(', 'Net.sendToServer(')
    .replaceAll('ClientPlayNetworking.registerGlobalReceiver(', 'Net.registerClient(')
    .replaceAll('ServerPlayNetworking.registerGlobalReceiver(', 'Net.registerServer(')
    .replace(/(?:Client|Server)PlayNetworking\./g,'Net.')
    .replace(/\((client|server,\s*player),\s*handler,\s*buf,\s*\w+\)\s*->/g, '($1, buf) ->')
    .replace(/ClientPlayConnectionEvents\.DISCONNECT\s*\.register\(\(handler,\s*client\)/g,'Net.onDisconnect(()')
    .replace(/ServerPlayConnectionEvents\.JOIN\.register\(\(handler, sender, server\)/g,'Net.onJoin((joinedPlayer, server)')
    .replace(/ServerPlayConnectionEvents\.DISCONNECT\.register\(\(handler, server\)/g,'Net.onPlayerLogout((joinedPlayer, server)')
    .replaceAll('handler.player','joinedPlayer')
    .replace(/ClientTickEvents\.END_CLIENT_TICK\s*\.register/g,'Ticks.client')
    .replaceAll('ClientLifecycleEvents.CLIENT_STOPPING.register(client ->','Ticks.clientStopping(() ->')
    .replace(/ServerTickEvents\.END_SERVER_TICK\s*\.register/g,'ServerEvents.serverTick')
    .replace(/ServerTickEvents\.END_WORLD_TICK\s*\.register/g,'ServerEvents.worldTick')
    .replace(/ServerLifecycleEvents\.SERVER_STOPPED\s*\.register/g,'ServerEvents.serverStopped')
    .replaceAll('ServerChunkEvents.CHUNK_LOAD.register','ServerEvents.chunkLoad')
    .replaceAll('PlayerBlockBreakEvents.BEFORE.register','ServerEvents.blockBreak')
    .replaceAll('UseBlockCallback.EVENT.register','DoorEvents.use')
    .replaceAll('ClientChunkEvents.CHUNK_LOAD.register','ClientDoors.chunkLoad')
    .replaceAll('SimpleResourceReloadListener<Void>','Resources.ReloadListener')
    .replace(/ResourceManagerHelper\.get\([^)]+\)\s*\.registerReloadListener/g,'Resources.registerClient')
    .replaceAll('BuiltinItemRendererRegistry.INSTANCE.register','CustomItems.register')
    .replaceAll('BuiltinItemRendererRegistry.DynamicItemRenderer','CustomItems.Renderer')
    .replace(/new net\.minecraft\.world\.item\.BlockItem\((shenzhen|block),/g,(s,b)=>['RegionalMachines','InformationAccessObjects'].includes(name)?'new RenderedBlockItem('+b+',':s)
    .replaceAll('Lnet/minecraft/util/Identifier;', 'Lnet/minecraft/resources/ResourceLocation;')
    .replace(/\n{3,}/g,'\n\n');
}
for (const rel of fs.readdirSync(raw,{recursive:true})) {
  if(!rel.endsWith('.java')) continue;
  const name=path.basename(rel,'.java');
  if(name==='MinecraftClientPickMixin'||name==='XiamenPlatformModel') continue;
  const out=path.join(dest,rel);
  const text=native.has(name)?fs.readFileSync(path.join('src/main/java-gen',rel),'utf8'):adapt(fs.readFileSync(path.join(raw,rel),'utf8').replaceAll('\r\n','\n'),name);
  if(/^\s*import (?:net\.fabricmc|com\.terraformersmc)\./m.test(text) || /Class\.forName\("net\.fabricmc\./.test(text))
    throw Error('Untranslated loader dependency in '+rel);
  fs.mkdirSync(path.dirname(out),{recursive:true});
  fs.writeFileSync(out,text);
}
