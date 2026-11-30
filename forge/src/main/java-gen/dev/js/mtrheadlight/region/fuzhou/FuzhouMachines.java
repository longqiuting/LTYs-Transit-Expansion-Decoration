// 福州地铁售票机的注册：一个方块 id（HALF 双段）+ 一个物品 + 方块实体类型。
package dev.js.mtrheadlight.region.fuzhou;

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
 * 福州地铁售票机：<b>一个</b>方块 id（{@code mtrlte:fuzhou_ticket_machine}）+ 一个物品。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code region/fuzhou/FuzhouMachines.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item}，
 * {@code FabricBlockEntityTypeBuilder} → {@link Reg#blockEntityType}，
 * {@code ItemGroupEvents.modifyEntriesEvent} → {@link Reg#tabEntries}，
 * {@code AbstractBlock.Settings} → {@link Properties}，{@code BlockSoundGroup} → {@link SoundType}。
 *
 * <p>上下两段靠 {@code HALF} 属性区分（和 {@code mtrlte:ticket_machine_xiamen} 完全一致），
 * 所以创造页签里只有一个条目，不会有「(Bottom)」「(Top)」两个。
 */
public final class FuzhouMachines {

    public static final String NAMESPACE = "mtrlte";
    public static final ResourceLocation ID = new ResourceLocation(NAMESPACE, "fuzhou_ticket_machine");

    private static boolean registered;

    private static FuzhouMachineBlock block;
    private static Item item;
    private static BlockEntityType<FuzhouMachineBlockEntity> entityType;

    private FuzhouMachines() {
    }

    public static FuzhouMachineBlock block() {
        return block;
    }

    public static Item item() {
        return item;
    }

    public static BlockEntityType<FuzhouMachineBlockEntity> entityType() {
        return entityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Reg.block(ID, new FuzhouMachineBlock(machineSettings()));
        item = Reg.item(ID, new BlockItem(block, new Item.Properties()));
        entityType = Reg.blockEntityType(ID, FuzhouMachineBlockEntity::new, block);

        try {
            Reg.tabEntries(RegionalTabs.FUZHOU_TAB_ID, entries -> entries.method_45421(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] fuzhou machine could not be added to its tab", t);
        }

        dev.js.mtrheadlight.machine.MachineConfigNet.register();
        FuzhouMachineCopy.register();

        LteLog.LOGGER.info("[lte] fuzhou machine: {} (single block, HALF lower/upper)", ID);
    }

    private static Properties machineSettings() {
        return Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_GRAY)
                .requiresCorrectToolForDrops()
                .strength(2.0F, 6.0F)
                .noOcclusion()
                // 微发光：上段（屏那半）7 级、下段 6 级，和厦门售票机一致；夜里机器自己照亮一小圈
                .lightLevel(state -> FuzhouMachineBlock.isUpper(state) ? 7 : 6)
                .sound(SoundType.METAL);
    }
}
