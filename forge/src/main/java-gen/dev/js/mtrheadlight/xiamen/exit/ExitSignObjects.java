// 安全出口标志的注册（厦门页签）+ 客户端 cutout。
package dev.js.mtrheadlight.xiamen.exit;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Layers;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

/**
 * 注册（{@code mtrlte:xiamen_exit_sign}）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code ExitSignObjects.java} 一一对应）：
 * {@code Registry.register} → {@link Reg#block} / {@link Reg#item}，
 * {@code luminance(6)} → {@code lightLevel(6)}，{@code nonOpaque} → {@code noOcclusion}，
 * cutout 渲染层 → {@link Layers#put}。
 *
 * <p>方块实例在 {@link #register()} 里才 new —— Forge 1.20.1 的 Block 构造器会往冻结的
 * 注册表建 intrusive holder，所以必须在 RegisterEvent 期间构造（LtedForge 的注释里说明了原因）。
 */
public final class ExitSignObjects {

    public static final String ID_NAME = "xiamen_exit_sign";
    public static final ResourceLocation ID = new ResourceLocation("mtrlte", ID_NAME);

    private static ExitSignBlock block;
    private static Item item;

    private ExitSignObjects() {
    }

    public static ExitSignBlock block() {
        return block;
    }

    public static void registerClient() {
        try {
            Layers.put(block, RenderType.cutout());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] exit sign cutout layer unavailable", t);
        }
    }

    public static void register() {
        if (block != null) {
            return;
        }
        block = Reg.block(ID, new ExitSignBlock(Properties.of()
                .strength(1.0f)
                .noOcclusion()
                .lightLevel(state -> 6)));
        item = Reg.item(ID, new BlockItem(block, new Item.Properties()));
        try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, entries -> entries.method_45421(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] exit sign not added to the Xiamen tab", t);
        }
        LteLog.LOGGER.info("[lte] xiamen exit sign: {}", ID);
    }
}
