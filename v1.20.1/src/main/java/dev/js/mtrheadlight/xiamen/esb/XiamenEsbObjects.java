// 紧急停车按钮的注册 + 模型/语言（进「厦门风格物件」页签）。
package dev.js.mtrheadlight.xiamen.esb;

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

/** 厦门地铁紧急停车按钮（{@code mtrlte:xiamen_emergency_button}）。 */
public final class XiamenEsbObjects {

    public static final String NAMESPACE = "mtrlte";
    public static final Identifier ID = new Identifier(NAMESPACE, "xiamen_emergency_button");

    private static boolean registered;
    private static XiamenEmergencyButton block;

    private XiamenEsbObjects() {
    }

    public static XiamenEmergencyButton block() {
        return block;
    }

    /** 客户端：切到 cutout 渲染层，贴图的透明像素才是透明的。 */
    public static void registerClient() {
        try {
            net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(
                    block, net.minecraft.client.render.RenderLayer.getCutout());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] emergency button cutout layer unavailable", t);
        }
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        XiamenEmergencyButton.registerSound();

        block = Registry.register(Registries.BLOCK, ID, new XiamenEmergencyButton(AbstractBlock.Settings
                .create()
                .mapColor(MapColor.IRON_GRAY)
                .strength(1.0F, 3.0F)
                .nonOpaque()
                .sounds(BlockSoundGroup.METAL)));
        final Item item = Registry.register(Registries.ITEM, ID, new BlockItem(block, new Item.Settings()));

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.CORE_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] emergency button could not be added to the Xiamen tab", t);
        }

        LteLog.LOGGER.info("[lte] xiamen emergency button: {}", ID);
    }
}
