// PSL 的注册 + 客户端入口（面板接收器 / cutout / 第三方门补推）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

/**
 * 厦门地铁屏蔽门 PSL（{@code mtrlte:xiamen_psl}）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslObjects.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item} / {@link Reg#blockEntityType}，
 * {@code FabricBlockEntityTypeBuilder.create(...).build()} → {@link Reg#blockEntityType}，
 * {@code ItemGroupEvents} → {@link Reg#tabEntries}；客户端的接收器 / 渲染层 / tick 在
 * {@link PslClient} 里（Fabric 侧的 {@code registerClient}）。
 */
public final class PslObjects {

    public static final String NAMESPACE = "mtrlte";
    public static final ResourceLocation ID = new ResourceLocation(NAMESPACE, "xiamen_psl");

    private static boolean registered;

    private static PslBlock block;
    private static Item item;
    private static BlockEntityType<PslBlockEntity> entityType;

    private PslObjects() {
    }

    public static PslBlock block() {
        return block;
    }

    public static BlockEntityType<PslBlockEntity> entityType() {
        return entityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Reg.block(ID, new PslBlock(Properties.of()
                .mapColor(MapColor.METAL)
                .strength(2.0F, 6.0F)
                .noOcclusion()
                .sound(SoundType.METAL)));
        item = Reg.item(ID, new BlockItem(block, new Item.Properties()));
        entityType = Reg.blockEntityType(ID, PslBlockEntity::new, block);

        try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, entries -> entries.method_45421(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl could not be added to the Xiamen tab", t);
        }

        PslNet.register();
        LteLog.LOGGER.info("[lte] xiamen psl: {}", ID);
    }
}
