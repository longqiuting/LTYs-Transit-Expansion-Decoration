// 紧急停车按钮的注册 + 客户端 cutout（进「厦门风格物件」页签）。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Layers;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

/**
 * 厦门地铁紧急停车按钮（{@code mtrlte:xiamen_emergency_button}）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code XiamenEsbObjects.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item}，
 * {@code ItemGroupEvents} → {@link Reg#tabEntries}，
 * {@code BlockRenderLayerMap.putBlock(.., RenderLayer.getCutout())} → {@link Layers#put}。
 *
 * <p><b>渲染层必须是 cutout</b>：贴图 {@code textures/block/xiamen_emergency_button.png}
 * 是 RGBA（619×2164，透明像素 82802 / 半透明 16383），只有正面有内容、其余全透明；
 * 落在 solid 层上 alpha 会被丢弃 → 薄片的空白处画成黑块。
 */
public final class XiamenEsbObjects {

    public static final String NAMESPACE = "mtrlte";
    public static final ResourceLocation ID = new ResourceLocation(NAMESPACE, "xiamen_emergency_button");

    private static boolean registered;
    private static XiamenEmergencyButton block;
    private static Item item;

    private XiamenEsbObjects() {
    }

    public static XiamenEmergencyButton block() {
        return block;
    }

    public static Item item() {
        return item;
    }

    /** 客户端：切到 cutout 渲染层，贴图的透明像素才是透明的。 */
    public static void registerClient() {
        try {
            Layers.put(block, RenderType.cutout());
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

        block = Reg.block(ID, new XiamenEmergencyButton(Properties.of()
                .mapColor(MapColor.METAL)
                .strength(1.0F, 3.0F)
                .noOcclusion()
                .sound(SoundType.METAL)));
        item = Reg.item(ID, new BlockItem(block, new Item.Properties()));

        try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, entries -> entries.method_45421(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] emergency button could not be added to the Xiamen tab", t);
        }

        LteLog.LOGGER.info("[lte] xiamen emergency button: {}", ID);
    }
}
