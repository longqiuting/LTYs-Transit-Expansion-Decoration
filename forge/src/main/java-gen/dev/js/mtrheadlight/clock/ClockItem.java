// 时钟方块的物品形态 —— 只为了在物品栏里给一条操作提示。
//
// yarn → mojmap：
//   appendTooltip            → appendHoverText（签名同样带 TooltipFlag，不是 Fabric 的 TooltipContext）
//   Text / Formatting        → Component / ChatFormatting
//   World                    → Level
//   Item.Settings            → Item.Properties
package dev.js.mtrheadlight.clock;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 时钟方块（{@code mtrlte:clock}）的物品形态。
 *
 * <p>「拿刷子右键打开配置界面」这件事在物品图标上完全看不出来，方块本身的行为全在
 * {@link ClockBlock} / {@link ClockConfigScreen}，这里不参与逻辑，只多一条 tooltip。
 */
public final class ClockItem extends BlockItem {

    public ClockItem(final ClockBlock block, final Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.mtrlte.clock").withStyle(ChatFormatting.GRAY));
    }
}
