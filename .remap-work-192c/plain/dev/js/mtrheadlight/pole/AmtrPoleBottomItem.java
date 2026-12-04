package dev.js.mtrheadlight.pole;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class AmtrPoleBottomItem extends BlockItem {
   public AmtrPoleBottomItem(Block block, Properties settings) {
      super(block, settings);
   }

   public InteractionResult place(BlockPlaceContext context) {
      InteractionResult result = super.place(context);
      if (result.consumesAction() && !context.getLevel().isClientSide) {
         BlockEntity var4 = context.getLevel().getBlockEntity(context.getClickedPos());
         if (var4 instanceof AmtrPoleBottomBlockEntity) {
            AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)var4;
            pole.applyFromItem(context.getItemInHand());
         }

         return result;
      } else {
         return result;
      }
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      super.appendHoverText(stack, world, tooltip, context);
      PoleItemData.appendTooltip(stack, tooltip);
   }
}
