// 「厦门地铁资料取阅栏」的注册入口（两端都要跑）：方块 + 方块物品 + 方块实体类型 + 厦门风格物件页签条目。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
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

/**
 * 「厦门地铁资料取阅栏」的注册入口（两端都跑，<b>不引用任何客户端类</b>，专用服务端可运行）。
 *
 * <table border="1">
 *   <caption>id 一览</caption>
 *   <tr><th>id</th><th>类型</th><th>说明</th></tr>
 *   <tr><td>{@code mtrlte:information_access}</td><td>方块 + 方块物品（同一个 id）</td>
 *       <td>两格高（{@code half=lower|upper}），下段是物品形态；物品图标是整机 3D</td></tr>
 *   <tr><td>{@code mtrlte:information_access}</td><td>方块实体类型</td>
 *       <td>上下两半共用（各自位置的实例），几何由 BER 画</td></tr>
 * </table>
 *
 * <p>物品进「厦门风格物件」页签（{@link XiamenObjects#CORE_TAB_ID}，就是厦门地铁那一页，
 * 和厦门售票机 / 余额查询机同一页）；战利品表是空池
 * （{@code data/mtrlte/loot_tables/blocks/information_access.json}），拆半时由
 * {@code XiamenMachineBlock#onBreak} 手动掉 1 个整机、被爆炸摧毁时由
 * {@code XiamenMachineBlock#onDestroyedByExplosion} 补掉 1 个整机（都恰好 1 个，不双掉）。
 *
 * <p>由 {@code LteServerDecor} 在充电宝租借机之后调用。
 */
public final class InformationAccessObjects {

    /** 模组命名空间（与 {@link XiamenObjects#NAMESPACE} 一致）。 */
    public static final String NAMESPACE = XiamenObjects.NAMESPACE;

    /** 方块 / 物品 / 方块实体类型共用的 id：{@code mtrlte:information_access}。 */
    public static final Identifier ID = new Identifier(NAMESPACE, "information_access");

    /** 方块实体类型 id（与方块同 id，表示「这块方块的实体」）。 */
    public static final Identifier BE_ID = new Identifier(NAMESPACE, "information_access");

    private static InformationAccessBlock block;
    private static Item item;
    private static BlockEntityType<InformationAccessBlockEntity> blockEntityType;
    private static boolean registered;

    private InformationAccessObjects() {
    }

    public static InformationAccessBlock block() {
        return block;
    }

    public static Item item() {
        return item;
    }

    public static BlockEntityType<InformationAccessBlockEntity> blockEntityType() {
        return blockEntityType;
    }

    /** 方块 + 物品 + 方块实体类型 + 创造页签条目。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Registry.register(Registries.BLOCK, ID, new InformationAccessBlock(settings()));
        item = Registry.register(Registries.ITEM, ID, new BlockItem(block, new Item.Settings()));
        blockEntityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, BE_ID,
                FabricBlockEntityTypeBuilder.create(InformationAccessBlockEntity::new, block).build());

        // 刷子单块配置通道（服务端接收保存包；客户端接收器在 InformationAccessClient）。
        InformationAccessNet.register();

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.CORE_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] information access stand: could not add the creative tab entry", t);
        }

        LteLog.LOGGER.info("[lte] information access stand: {} (BE {})", ID, BE_ID);
    }

    /** 机器类方块的设置（照售票机 / 充电宝：铁壳、镐可挖、非满方块不挡邻居面）。 */
    private static AbstractBlock.Settings settings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.IRON_GRAY)
                .requiresTool()
                .strength(2.0F)
                .sounds(BlockSoundGroup.METAL)
                .nonOpaque();
    }
}
