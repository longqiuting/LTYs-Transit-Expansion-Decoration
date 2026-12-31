// 各款闸机方块（厦门地铁 / 厦门BRT × 进站 / 出站 的本体，加两款共用侧壳）的注册点：方块 + 物品 + 方块实体类型 + 创造页签。
package dev.js.mtrheadlight.xiamen.ticket;

import java.util.List;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.RegionalTabs;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/** All fare gates share the same ticket checks, renderer and block entity type. */
public final class XiamenTicketGates {

    /** 一款侧壳：一只柜体，四台本体按素材（地铁 / BRT）共用。 */
    public static final class Side {

        /** 方块 / 物品共用的 registry id。 */
        public final Identifier id;
        /** 侧壳原始模型名：{@code ticket_barrier_side} / {@code brt_barrier_side}。 */
        public final String rawModel;

        private XiamenTicketGateSide block;
        private Item item;

        private Side(final String path, final String rawModel) {
            this.id = new Identifier(XiamenObjects.NAMESPACE, path);
            this.rawModel = rawModel;
        }

        /** 注册好的侧壳方块（{@link XiamenTicketGates#register()} 之后非 null）。 */
        public XiamenTicketGateSide block() {
            return this.block;
        }

        /** 侧壳物品（侧壳是独立方块，能单独拿、单独摆）。 */
        public Item item() {
            return this.item;
        }
    }

    /** 厦门地铁的侧壳。 */
    public static final Side XIAMEN_SIDE = new Side("ticket_gate_xiamen_side", "ticket_barrier_side");

    /** 厦门BRT 的侧壳。 */
    public static final Side BRT_SIDE = new Side("ticket_gate_brt_side", "brt_barrier_side");

    /** 配套侧壳（注册 + 客户端的遍历顺序）。 */
    static final String BRT_FAN="brt_fan_barrier";
    private static final Side BRT_FAN_SIDE = new Side("ticket_gate_brt_fan_side", BRT_FAN+"_side");
    private static final Side FUZHOU_SIDE = new Side("ticket_gate_fuzhou_side","fuzhou_barrier_side");
    private static final Side FUZHOU_GLASS_SIDE = new Side("ticket_gate_fuzhou_glass_side","fuzhou_glass_barrier_side");
    private static final Side SHENZHEN_SIDE = new Side("ticket_gate_shenzhen_side","shenzhen_barrier_side");
    static final String MODERN="xiamen_l46_barrier";
    private static final Side MODERN_SIDE = new Side("ticket_gate_xiamen_l46_side",MODERN+"_side");
    private static final List<Side> SIDES = List.of(XIAMEN_SIDE,MODERN_SIDE,BRT_SIDE,BRT_FAN_SIDE,FUZHOU_SIDE,FUZHOU_GLASS_SIDE,SHENZHEN_SIDE);

    /** 一台闸机本体：id + 进 / 出 + 用哪一套素材 + 用哪款侧壳。 */
    public static final class Gate {

        /** 本体方块 / 物品共用的 registry id。 */
        public final Identifier id;
        /** {@code true} = 进站（{@code BlockTicketBarrier(true)}）。 */
        public final boolean entrance;
        /** 物品模型前缀：{@code ticket_gate_xiamen} / {@code ticket_gate_brt}（item 模型名由它拼）。 */
        public final String model;
        /** 本体原始模型前缀：{@code ticket_barrier} / {@code brt_barrier}（渲染器再拼 {@code _open / _closed}）。 */
        public final String rawModel;
        /** 配套侧壳（按素材共用，与进 / 出无关）。 */
        public final Side side;

        private XiamenTicketGate block;
        private Item item;

        private Gate(final String path, final boolean entrance, final String model, final String rawModel,
                     final Side side) {
            this.id = new Identifier(XiamenObjects.NAMESPACE, path);
            this.entrance = entrance;
            this.model = model;
            this.rawModel = rawModel;
            this.side = side;
        }

        /** 注册好的本体方块（{@link XiamenTicketGates#register()} 之后非 null）。 */
        public XiamenTicketGate block() {
            return this.block;
        }

        /** 方块物品。 */
        public Item item() {
            return this.item;
        }
    }

    /** 页签里的顺序：地铁进 → 地铁出 → BRT 进 → BRT 出（侧壳另按材料排在后头）。 */
    private static final List<Gate> GATES = variants();
    private static List<Gate> variants() {
        var gates=new java.util.ArrayList<Gate>();
        for(Gate gate:List.of(
            new Gate("ticket_gate_xiamen_in", true, "ticket_gate_xiamen", "ticket_barrier", XIAMEN_SIDE),
            new Gate("ticket_gate_xiamen_out", false, "ticket_gate_xiamen", "ticket_barrier", XIAMEN_SIDE),
            new Gate("ticket_gate_xiamen_l46_in", true, "ticket_gate_xiamen_l46", MODERN, MODERN_SIDE),
            new Gate("ticket_gate_xiamen_l46_out", false, "ticket_gate_xiamen_l46", MODERN, MODERN_SIDE),
            new Gate("ticket_gate_brt_in", true, "ticket_gate_brt", "brt_barrier", BRT_SIDE),
            new Gate("ticket_gate_brt_out", false, "ticket_gate_brt", "brt_barrier", BRT_SIDE),
            new Gate("ticket_gate_brt_fan_in", true, "ticket_gate_brt_fan", BRT_FAN, BRT_FAN_SIDE),
            new Gate("ticket_gate_brt_fan_out", false, "ticket_gate_brt_fan", BRT_FAN, BRT_FAN_SIDE),
            new Gate("ticket_gate_fuzhou_in", true, "ticket_gate_fuzhou", "fuzhou_barrier", FUZHOU_SIDE),
            new Gate("ticket_gate_fuzhou_out", false, "ticket_gate_fuzhou", "fuzhou_barrier", FUZHOU_SIDE),
            new Gate("ticket_gate_fuzhou_glass_in", true, "ticket_gate_fuzhou_glass", "fuzhou_glass_barrier", FUZHOU_GLASS_SIDE),
            new Gate("ticket_gate_fuzhou_glass_out", false, "ticket_gate_fuzhou_glass", "fuzhou_glass_barrier", FUZHOU_GLASS_SIDE),
            new Gate("ticket_gate_shenzhen_in", true, "ticket_gate_shenzhen", "shenzhen_barrier", SHENZHEN_SIDE),
            new Gate("ticket_gate_shenzhen_out", false, "ticket_gate_shenzhen", "shenzhen_barrier", SHENZHEN_SIDE))) {
            gates.add(gate);
            if(gate.side!=BRT_SIDE)gates.add(new Gate(gate.id.getPath()+"_wide",gate.entrance,gate.model,gate.rawModel,gate.side));
        }
        return List.copyOf(gates);
    }

    /** 各款闸机方块共用的方块实体类型（渲染器按方块实例选模型）。 */
    private static final Identifier ENTITY_ID = new Identifier(XiamenObjects.NAMESPACE, "ticket_gate");

    private static BlockEntityType<XiamenTicketGateBlockEntity> entityType;
    private static boolean registered;

    private static void addTo(Identifier tab, Side... sides) {
        var styles=List.of(sides);
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,tab)).register(entries -> {
            for (Gate gate:GATES) if (styles.contains(gate.side)) entries.add(gate.item);
            for (Side side:styles) entries.add(side.item);
        });
    }

    private XiamenTicketGates() {
    }

    /** 各款闸机本体（客户端挂渲染器时按它遍历）。 */
    public static List<Gate> gates() {
        return GATES;
    }

    /** 配套侧壳。 */
    public static List<Side> sides() {
        return SIDES;
    }

    /** 闸机的方块实体类型（{@link XiamenTicketGateBlockEntity} 构造器要用）。 */
    public static BlockEntityType<XiamenTicketGateBlockEntity> entityType() {
        return entityType;
    }

    /** 音效 + 方块 + 物品 + 方块实体类型 + 创造页签条目，{@code main} 入口（{@code LteServerDecor}）调一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 音效是 registry 条目，服务端也要有（passThrough 在服务端 playSound）。
        XiamenTicketGateSounds.register();

        final Block[] blocks = new Block[GATES.size() + SIDES.size()];
        int cursor = 0;
        for (final Gate gate : GATES) {
            // 方块实例自己记着进 / 出与素材名，几何由 BER 画，所以一款方块只需要一个类。
            gate.block = Registry.register(Registries.BLOCK, gate.id,
                    gate.id.getPath().endsWith("_wide") ? new WideTicketGate(gate.entrance,gate.rawModel)
                            : new XiamenTicketGate(gate.entrance, gate.rawModel));
            blocks[cursor++] = gate.block;
            // 方块与物品同一个 id（本模组厦门物件的一贯做法）。
            gate.item = Registry.register(Registries.ITEM, gate.id, new BlockItem(gate.block, new Item.Settings()));
        }
        for (final Side side : SIDES) {
            // 侧壳：纯装饰柜体。设置与本体对齐（需要工具、非满方块不让邻居面被剔除）。
            side.block = Registry.register(Registries.BLOCK, side.id,
                    new XiamenTicketGateSide(Block.Settings.create().strength(2.0F).requiresTool().nonOpaque(),
                            side.rawModel));
            blocks[cursor++] = side.block;
            side.item = Registry.register(Registries.ITEM, side.id, new BlockItem(side.block, new Item.Settings()));
        }

        // 方块实体类型：各款方块共用一个（服务端也要注册 —— 方块实体的创建/保存走的是它）。
        entityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, ENTITY_ID,
                FabricBlockEntityTypeBuilder.create(XiamenTicketGateBlockEntity::create, blocks).build());

        addTo(XiamenObjects.CORE_TAB_ID, XIAMEN_SIDE, MODERN_SIDE, BRT_SIDE, BRT_FAN_SIDE);
        addTo(RegionalTabs.FUZHOU_TAB_ID, FUZHOU_SIDE, FUZHOU_GLASS_SIDE);
        addTo(RegionalTabs.SHENZHEN_TAB_ID, SHENZHEN_SIDE);

        for (final Gate gate : GATES) {
            LteLog.LOGGER.info("[lte] ticket gate {} (entrance={}, rawmodel={}_*, side={})",
                    gate.id, gate.entrance, gate.rawModel, gate.side.id);
        }
        for (final Side side : SIDES) {
            LteLog.LOGGER.info("[lte] ticket gate side shell {} (rawmodel={})", side.id, side.rawModel);
        }
    }
}
