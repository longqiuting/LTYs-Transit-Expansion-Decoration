// 马赛克瓷砖的注册：方块 + 物品 + 方块实体（进香港页签）。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.RegionalTabs;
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

/** 港铁彩虹马赛克瓷砖（{@code mtrlte:hk_mosaic_tile}）。 */
public final class HkMosaicTiles {

    public static final String NAMESPACE = "mtrlte";
    public static final Identifier ID = new Identifier(NAMESPACE, "hk_mosaic_tile");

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

        block = Registry.register(Registries.BLOCK, ID, new MosaicTileBlock(settings()));
        final Item item = Registry.register(Registries.ITEM, ID, new BlockItem(block, new Item.Settings()));
        entityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, ID,
                FabricBlockEntityTypeBuilder.create(MosaicTileBlockEntity::new, block).build());

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            RegionalTabs.MTR_HK_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic tile could not be added to the MTR HK tab", t);
        }

        MosaicNet.register();
        LteLog.LOGGER.info("[lte] hk mosaic tile: {} (384 tintable tiles)", ID);
    }

    private static AbstractBlock.Settings settings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.LIGHT_GRAY)
                .strength(1.5F, 6.0F)
                .sounds(BlockSoundGroup.STONE);
    }
}
