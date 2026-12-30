// 通用装饰：镜子方块注册
package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

public final class MirrorObjects {
    public static final Identifier MIRROR_ID = new Identifier("mtrlte", "mirror");
    public static final Identifier MIRROR_FULL_ID = new Identifier("mtrlte", "mirror_full");
    private static MirrorBlock mirror;
    private static Item mirrorItem;
    private static MirrorFullBlock mirrorFull;
    private static Item mirrorFullItem;
    private static boolean registered;

    private MirrorObjects() {
    }

    public static MirrorBlock mirror() {
        return mirror;
    }

    public static Item mirrorItem() {
        return mirrorItem;
    }

    public static MirrorFullBlock mirrorFull() {
        return mirrorFull;
    }

    public static Item mirrorFullItem() {
        return mirrorFullItem;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        mirror = Registry.register(Registries.BLOCK, MIRROR_ID,
                new MirrorBlock(AbstractBlock.Settings.create()
                        .mapColor(MapColor.STONE_GRAY)
                        .requiresTool()
                        .strength(2.0F, 6.0F)
                        .sounds(BlockSoundGroup.STONE)
                        .nonOpaque()));
        mirrorItem = Registry.register(Registries.ITEM, MIRROR_ID, new BlockItem(mirror, new Item.Settings()));
        // 满方块六面镜（mtrlte:mirror_full）：无框、不贴墙，六面全反射。
        mirrorFull = Registry.register(Registries.BLOCK, MIRROR_FULL_ID,
                new MirrorFullBlock(AbstractBlock.Settings.create()
                        .mapColor(MapColor.STONE_GRAY)
                        .requiresTool()
                        .strength(2.0F, 6.0F)
                        .sounds(BlockSoundGroup.GLASS)
                        .nonOpaque()));
        mirrorFullItem = Registry.register(Registries.ITEM, MIRROR_FULL_ID, new BlockItem(mirrorFull, new Item.Settings()));
        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> {
                        entries.add(mirrorItem);
                        entries.add(mirrorFullItem);
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mirror block could not be added to the generic decor tab", t);
        }
        LteLog.LOGGER.info("[lte] mirror blocks: {}, {}", MIRROR_ID, MIRROR_FULL_ID);
    }
}
