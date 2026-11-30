// 马赛克瓷砖的注册：方块 + 物品 + 方块实体（进香港页签）。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.region.RegionalTabs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

/**
 * 港铁彩虹马赛克瓷砖（{@code mtrlte:hk_mosaic_tile}）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code region/hk/HkMosaicTiles.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item} / {@link Reg#blockEntityType}，
 * {@code ItemGroupEvents} → {@link Reg#tabEntries}，{@code AbstractBlock.Settings} → {@link Properties}。
 */
public final class HkMosaicTiles {

    public static final String NAMESPACE = "mtrlte";
    public static final ResourceLocation ID = new ResourceLocation(NAMESPACE, "hk_mosaic_tile");

    private static boolean registered;

    private static MosaicTileBlock block;
    private static BlockEntityType<MosaicTileBlockEntity> entityType;

    private HkMosaicTiles() {
    }

    public static MosaicTileBlock block() {
        return block;
    }

    public static BlockEntityType<MosaicTileBlockEntity> entityType() {
        return entityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Reg.block(ID, new MosaicTileBlock(settings()));
        final Item item = Reg.item(ID, new BlockItem(block, new Item.Properties()));
        entityType = Reg.blockEntityType(ID, MosaicTileBlockEntity::new, block);

        try {
            Reg.tabEntries(RegionalTabs.MTR_HK_TAB_ID, entries -> entries.method_45421(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic tile could not be added to the MTR HK tab", t);
        }

        MosaicNet.register();
        LteLog.LOGGER.info("[lte] hk mosaic tile: {} (384 tintable tiles)", ID);
    }

    private static Properties settings() {
        return Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_GRAY)
                .strength(1.5F, 6.0F)
                .sound(SoundType.STONE);
    }
}
