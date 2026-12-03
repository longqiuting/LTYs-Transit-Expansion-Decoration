// 时钟方块的物品形态 —— 只为了在物品栏里给一条操作提示。
package dev.js.mtrheadlight.clock;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

/**
 * 时钟方块（{@code mtrlte:clock}）的物品形态。
 *
 * <p>「拿刷子右键打开配置界面」这件事在物品图标上完全看不出来，方块本身的行为全在
 * {@link ClockBlock} / {@link ClockConfigScreen}，这里不参与逻辑，只多一条 tooltip。
 */
public final class ClockItem extends BlockItem {

    public ClockItem(final ClockBlock block, final Settings settings) {
        super(block, settings);
    }

    @Override
    public void appendTooltip(final ItemStack stack, final World world, final List<Text> tooltip,
                              final TooltipContext context) {
        super.appendTooltip(stack, world, tooltip, context);
        tooltip.add(new net.minecraft.text.TranslatableText("tooltip.mtrlte.clock").formatted(Formatting.GRAY));
    }
}
