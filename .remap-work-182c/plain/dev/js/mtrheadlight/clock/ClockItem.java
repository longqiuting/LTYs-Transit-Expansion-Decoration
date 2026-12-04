package dev.js.mtrheadlight.clock;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class ClockItem extends BlockItem {
   public ClockItem(ClockBlock block, Properties settings) {
      super(block, settings);
   }

   public void appendHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag context) {
      super.appendHoverText(stack, world, tooltip, context);
      tooltip.add((new TranslatableComponent("tooltip.mtrlte.clock")).withStyle(ChatFormatting.GRAY));
   }
}
