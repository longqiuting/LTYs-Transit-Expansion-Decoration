// 安全出口标志的注册（厦门页签）+ 客户端 cutout。
package dev.js.mtrheadlight.xiamen.exit;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** 注册。 */
public final class ExitSignObjects {

    public static final String ID = "xiamen_exit_sign";
    public static final ExitSignBlock BLOCK = new ExitSignBlock(AbstractBlock.Settings.create()
            .strength(1.0f).nonOpaque().luminance(state -> 6));

    private ExitSignObjects() {
    }

    public static void registerClient() {
        try {
            net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(
                    BLOCK, net.minecraft.client.render.RenderLayer.getCutout());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] exit sign cutout layer unavailable", t);
        }
    }

    public static void register() {
        final Identifier id = new Identifier("mtrlte", ID);
        Registry.register(Registries.BLOCK, id, BLOCK);
        final BlockItem item = new BlockItem(BLOCK, new Item.Settings());
        Registry.register(Registries.ITEM, id, item);
        try {
            ItemGroupEvents.modifyEntriesEvent(net.minecraft.registry.RegistryKey.of(
                            net.minecraft.registry.RegistryKeys.ITEM_GROUP, XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] exit sign not added to the Xiamen tab", t);
        }
    }
}
