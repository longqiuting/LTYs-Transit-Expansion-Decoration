// 终点站指示灯的注册：方块 + 物品 + 方块实体类型（进香港页签）。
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
 * 港铁终点站指示灯（{@code mtrlte:hk_destination_light}）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code HkDestinationLights.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item} / {@link Reg#blockEntityType}，
 * {@code ItemGroupEvents} → {@link Reg#tabEntries}，{@code luminance} → {@code lightLevel}，
 * {@code nonOpaque} → {@code noOcclusion}。
 */
public final class HkDestinationLights {

    public static final String NAMESPACE = "mtrlte";
    public static final ResourceLocation ID = new ResourceLocation(NAMESPACE, "hk_destination_light");
    public static final ResourceLocation FULL_ID = new ResourceLocation(NAMESPACE, "hk_destination_light_full");

    private static boolean registered;

    private static HkDestinationLightBlock block;
    private static HkDestinationLightFullBlock fullBlock;
    private static Item item;
    private static BlockEntityType<HkDestinationLightBlockEntity> entityType;

    private HkDestinationLights() {
    }

    public static HkDestinationLightBlock block() {
        return block;
    }

    public static HkDestinationLightFullBlock fullBlock() {
        return fullBlock;
    }

    public static BlockEntityType<HkDestinationLightBlockEntity> entityType() {
        return entityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Reg.block(ID, new HkDestinationLightBlock(settings()));
        item = Reg.item(ID, new BlockItem(block, new Item.Properties()));
        fullBlock = Reg.block(FULL_ID, new HkDestinationLightFullBlock(settings()));
        final Item fullItem = Reg.item(FULL_ID, new BlockItem(fullBlock, new Item.Properties()));

        // 两种外形共用一个方块实体类型（渲染逻辑完全一样，只是模型不同）
        entityType = Reg.blockEntityType(ID, HkDestinationLightBlockEntity::new, block, fullBlock);

        try {
            Reg.tabEntries(RegionalTabs.MTR_HK_TAB_ID, entries -> entries.method_45421(item));
            Reg.tabEntries(RegionalTabs.MTR_HK_TAB_ID, entries -> entries.method_45421(fullItem));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] destination light could not be added to the MTR HK tab", t);
        }

        LteLog.LOGGER.info("[lte] hk destination light: {} + {} (strip / full block)", ID, FULL_ID);
    }

    private static Properties settings() {
        return Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(1.0F, 3.0F)
                .noOcclusion()
                // 微光：方块光由服务端烘焙，而「有没有车」只有客户端知道，所以这里给一个恒定的
                // 低亮度（9 级）—— 灯带自己照亮一小圈；颜色 / 亮灭仍由 BER 的发光层决定。
                .lightLevel(state -> 9)
                .sound(SoundType.METAL);
    }
}
