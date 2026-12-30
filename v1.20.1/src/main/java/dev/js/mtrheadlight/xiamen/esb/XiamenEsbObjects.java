// 紧急停车按钮（二号线 / 一号线）与装饰用的召援专线面板：注册 + 模型/语言（进「厦门风格物件」页签）。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** 厦门地铁紧急停车按钮（二号线 {@code mtrlte:xiamen_emergency_button} / 一号线 {@code mtrlte:xiamen_line1_emergency_button}）。 */
public final class XiamenEsbObjects {

    public static final String NAMESPACE = "mtrlte";
    public static final Identifier ID = new Identifier(NAMESPACE, "xiamen_emergency_button");
    public static final Identifier LINE1_ID = new Identifier(NAMESPACE, "xiamen_line1_emergency_button");
    public static final Identifier HOTLINE_ID = new Identifier(NAMESPACE, "xiamen_emergency_hotline");

    private static boolean registered;
    private static XiamenEmergencyButton block;
    private static XiamenEmergencyButton line1Block;
    private static XiamenEmergencyHotlineBlock hotlineBlock;

    private XiamenEsbObjects() {
    }

    /** 二号线条纹款（原版）。 */
    public static XiamenEmergencyButton block() {
        return block;
    }

    /** 一号线新款。 */
    public static XiamenEmergencyButton line1Block() {
        return line1Block;
    }

    /** 装饰用的召援专线面板（无功能）。 */
    public static XiamenEmergencyHotlineBlock hotlineBlock() {
        return hotlineBlock;
    }

    /** 只有两种紧急停车按钮会触发 ESB；召援专线只是装饰。 */
    public static boolean isButton(final Block candidate) {
        return candidate != null && (candidate == block || candidate == line1Block);
    }

    /** 客户端：切到 cutout 渲染层 + 红色提示 HUD（mtrlte:esb_alert 接收器）。 */
    public static void registerClient() {
        XiamenEsbClient.register();
        try {
            final var layers = net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE;
            final var cutout = net.minecraft.client.render.RenderLayer.getCutout();
            if (block != null) {
                layers.putBlock(block, cutout);
            }
            if (line1Block != null) {
                layers.putBlock(line1Block, cutout);
            }
            if (hotlineBlock != null) {
                layers.putBlock(hotlineBlock, cutout);
            }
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
        XiamenEmergencyHotlineBlock.registerSound();

        // 提示通道（mtrlte:esb_alert）：进服补发当前激活中的紧急停车提示。
        XiamenEsbNet.register();

        // 报警音由服务端 tick 驱动（XiamenEsbDispatch#tick，每 60 tick 播一次）。
        try {
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                    .register(XiamenEsbDispatch::tick);
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED
                    .register(server -> XiamenEsbDispatch.reset());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] emergency button alarm ticker unavailable", t);
        }

        block = registerButton(ID, "xiamen emergency button (line 2)");
        line1Block = registerButton(LINE1_ID, "xiamen emergency button (line 1)");
        hotlineBlock = (XiamenEmergencyHotlineBlock) registerBlock(HOTLINE_ID,
                new XiamenEmergencyHotlineBlock(AbstractBlock.Settings
                        .create()
                        .mapColor(MapColor.IRON_GRAY)
                        .strength(1.0F, 3.0F)
                        .nonOpaque()
                        .sounds(BlockSoundGroup.METAL)));
    }

    private static XiamenEmergencyButton registerButton(final Identifier id, final String label) {
        return (XiamenEmergencyButton) registerBlock(id, new XiamenEmergencyButton(AbstractBlock.Settings
                .create()
                .mapColor(MapColor.IRON_GRAY)
                .strength(1.0F, 3.0F)
                .nonOpaque()
                .sounds(BlockSoundGroup.METAL)));
    }

    private static Block registerBlock(final Identifier id, final Block newBlock) {
        final Block registeredBlock = Registry.register(Registries.BLOCK, id, newBlock);
        final Item item = Registry.register(Registries.ITEM, id, new BlockItem(registeredBlock, new Item.Settings()));
        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.CORE_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] {} could not be added to the Xiamen tab", id, t);
        }
        LteLog.LOGGER.info("[lte] {}: {}", id, registeredBlock);
        return registeredBlock;
    }
}
