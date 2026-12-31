// 厦门售票机 / 自助票务处理机的注册入口（两端都要跑）。
package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** Ticket machines and the self-service terminal. Keep the former reader IDs for existing saves. */
public final class XiamenMachines {

    /** 模组命名空间（与 {@link XiamenObjects#NAMESPACE} 一致）。 */
    public static final String NAMESPACE = XiamenObjects.NAMESPACE;

    /** 售票机（两格高）。 */
    public static final Identifier TICKET_ID = new Identifier(NAMESPACE, "ticket_machine_xiamen");

    /** 自助票务处理机（两格高）。 */
    public static final Identifier BALANCE_ID = new Identifier(NAMESPACE, "balance_machine_xiamen");

    /** 自助票务处理机的方块实体类型（上下两段共用，渲染器按 HALF 选模型）。 */
    public static final Identifier BALANCE_ENTITY_ID = new Identifier(NAMESPACE, "balance_machine");

    /** 厦门售票机的方块实体类型（保存屏幕配置；港铁新售票机也共用这个类型）。 */
    public static final Identifier TICKET_ENTITY_ID = new Identifier(NAMESPACE, "ticket_machine_xiamen");

    static XiamenTicketMachineBlock brtTicket;
    static XiamenBalanceMachineBlock metroProcessor;
    static ConcourseBlock exitInfo;
    static BlockEntityType<ConcourseEntity> concourseType;

    private static Item machineItem(Identifier id,Block block) {
        return Registry.register(Registries.ITEM,id,new BlockItem(block,new Item.Settings()));
    }

    private static XiamenTicketMachineBlock ticket;
    private static XiamenBalanceMachineBlock balance;
    private static BlockEntityType<XiamenTicketMachineBlockEntity> ticketEntityType;
    private static BlockEntityType<XiamenBalanceMachineBlockEntity> balanceEntityType;
    private static Item ticketItem;
    private static Item balanceItem;
    private static boolean registered;

    private XiamenMachines() {
    }

    public static XiamenTicketMachineBlock ticket() {
        return ticket;
    }

    public static XiamenBalanceMachineBlock balance() {
        return balance;
    }

    /** 自助票务处理机的方块实体类型（{@link XiamenBalanceMachineBlockEntity} 构造器要用）。 */
    public static BlockEntityType<XiamenBalanceMachineBlockEntity> balanceEntityType() {
        return balanceEntityType;
    }

    public static BlockEntityType<XiamenTicketMachineBlockEntity> ticketEntityType() {
        return ticketEntityType;
    }

    /** 方块 + 物品 + 创造页签条目。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        dev.js.mtrheadlight.machine.MachineConfigNet.register();
        dev.js.mtrheadlight.machine.FareService.register();
        final Identifier recyclingId = new Identifier(NAMESPACE, "ticket_recycling_xiamen");
        final XiamenRecyclingBlock recycling = Registry.register(Registries.BLOCK, recyclingId, new XiamenRecyclingBlock(settings()));
        var plainId=new Identifier(NAMESPACE,"ticket_recycling_xiamen_plain");
        var plain=Registry.register(Registries.BLOCK,plainId,new XiamenRecyclingBlock.Plain(settings(),recycling));
        var plainItem=Registry.register(Registries.ITEM,plainId,new BlockItem(plain,new Item.Settings()));
        final Item recyclingItem = Registry.register(Registries.ITEM, recyclingId, new BlockItem(recycling, new Item.Settings()));

        ticket = Registry.register(Registries.BLOCK, TICKET_ID, new XiamenTicketMachineBlock(settings()));
        ticketItem = Registry.register(Registries.ITEM, TICKET_ID, new BlockItem(ticket, new Item.Settings()));

        balance = Registry.register(Registries.BLOCK, BALANCE_ID, new XiamenBalanceMachineBlock(settings()));
        balanceItem = Registry.register(Registries.ITEM, BALANCE_ID, new BlockItem(balance, new Item.Settings()));

        // 自助票务处理机的方块实体类型（服务端也要注册；上下两段是同一个类型的两个实例）。
        Identifier sale=new Identifier(NAMESPACE,"ticket_machine_brt"), service=new Identifier(NAMESPACE,"ticket_processor_brt");
        brtTicket=Registry.register(Registries.BLOCK,sale,new XiamenTicketMachineBlock(settings(),
                new double[]{0,16,0,15},new double[]{0,16,0,12.53},"tooltip.mtrlte.ticket_machine_xiamen"));
        brtTicket.setCabinetProfile(false,0,16,0,12.51,12.51,12.51,15,15,15,12.51,12.51);
        // Load existing BRT terminals and stacks. New terminals use balance_machine_xiamen.
        var previousProcessor = Registry.register(Registries.BLOCK, service, new XiamenBalanceMachineBlock(settings()));
        Item saleItem=Registry.register(Registries.ITEM,sale,new BlockItem(brtTicket,new Item.Settings()));
        Registry.register(Registries.ITEM,service,new BlockItem(previousProcessor,new Item.Settings()));
        var metroId=new Identifier(NAMESPACE,"xiamen_metro_processor");
        metroProcessor=Registry.register(Registries.BLOCK,metroId,new XiamenBalanceMachineBlock(settings(),true));
        var metroItem=machineItem(metroId,metroProcessor);
        var serviceId=new Identifier(NAMESPACE,"xiamen_passenger_terminal");
        var terminal=Registry.register(Registries.BLOCK,serviceId,new ConcourseBlock(settings(),false));
        var serviceItem=machineItem(serviceId,terminal);
        var infoId=new Identifier(NAMESPACE,"xiamen_exit_information");
        exitInfo=Registry.register(Registries.BLOCK,infoId,new ConcourseBlock(settings(),true));
        var infoItem=machineItem(infoId,exitInfo);
        var boards=new LobbyBoard[3];var boardItems=new java.util.ArrayList<Item>();
        for(int i=0;i<3;i++){
            var boardId=new Identifier(NAMESPACE,"xiamen_"+new String[]{"directory","change","notice"}[i]);
            boards[i]=Registry.register(Registries.BLOCK,boardId,new LobbyBoard(settings(),ConcourseNet.DIRECTORY+i));
            boardItems.add(machineItem(boardId,boards[i]));
        }
        concourseType=Registry.register(Registries.BLOCK_ENTITY_TYPE,new Identifier(NAMESPACE,"concourse"),
                FabricBlockEntityTypeBuilder.create(ConcourseEntity::new,terminal,exitInfo,boards[0],boards[1],boards[2]).build());
        ConcourseNet.register();
        dev.js.mtrheadlight.xiamen.StationFixtures.register();
        balanceEntityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, BALANCE_ENTITY_ID,
                FabricBlockEntityTypeBuilder.create(XiamenBalanceMachineBlockEntity::new, balance, previousProcessor, metroProcessor).build());

        // 厦门售票机的方块实体类型（保存屏幕文字 / 对齐；港铁那台也继承这个方块，共用同一类型）。
        ticketEntityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, TICKET_ENTITY_ID,
                FabricBlockEntityTypeBuilder.create(XiamenTicketMachineBlockEntity::new, ticket, brtTicket).build());

        // Migrate legacy machines from the chunk supplied by the load event,
        // before the first chunk packet. Never request chunks around a moving player.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register(XiamenMachines::migrateTickets);

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, XiamenObjects.CORE_TAB_ID))
                    .register(entries -> {
                        entries.add(ticketItem);
                        entries.add(balanceItem);
                        entries.add(saleItem);
                        entries.add(metroItem);
                        entries.add(serviceItem);
                        entries.add(infoItem);
                        for(var board:boardItems)entries.add(board);
                        entries.add(recyclingItem);entries.add(plainItem);
                    });
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] ticket machines: could not add the creative tab entries", t);
        }

        LteLog.LOGGER.info("[lte] ticket machines: {} (default ui={}) / {}",
                TICKET_ID, XiamenTicketMachineBlock.defaultUi(), BALANCE_ID);
    }

    static void migrateTickets(World world, WorldChunk chunk) {
        if (world.isClient) return;
        var sections = chunk.getSectionArray();
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        for (int index = 0; index < sections.length; index++) {
            var section = sections[index];
            if (section.isEmpty() || !section.hasAny(state ->
                    state.getBlock() instanceof XiamenTicketMachineBlock machine && machine.hasLedScreen())) continue;
            int y0 = chunk.sectionIndexToCoord(index) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var state = section.getBlockState(x, y, z);
                if (!(state.getBlock() instanceof XiamenTicketMachineBlock machine) || !machine.hasLedScreen()) continue;
                var pos = new BlockPos(x0 + x, y0 + y, z0 + z);
                if (chunk.getBlockEntity(pos) != null) continue;
                var entity = machine.createBlockEntity(pos, state);
                if (entity != null) {
                    chunk.addBlockEntity(entity);
                    chunk.setNeedsSaving(true);
                }
            }
        }
    }

    /**
     * 每台机器一份设置 —— 不能共用同一个 {@code Settings} 实例：{@code AbstractBlock} 构造时
     * 会把战利品表 id 之类的字段写进这个对象，两个方块共用会被后建的那个覆盖。
     */
    private static AbstractBlock.Settings settings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.IRON_GRAY)
                .requiresTool()
                .strength(2.0F)
                .sounds(BlockSoundGroup.METAL)
                .nonOpaque();
    }
}
