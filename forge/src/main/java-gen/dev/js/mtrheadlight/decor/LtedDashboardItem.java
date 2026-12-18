package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class LtedDashboardItem extends Item {
   private static final String SCREEN_CLASS = "dev.js.mtrheadlight.decor.LtedDashboardScreen";

   public LtedDashboardItem(Properties settings) {
      super(settings);
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      ItemStack stack = user.getItemInHand(hand);
      if (!world.isClientSide) {
         if (user instanceof ServerPlayer) {
            ServerPlayer serverPlayer = (ServerPlayer)user;
            if (world.getServer() != null && !DashboardRules.canEdit(world.getServer(), serverPlayer)) {
               serverPlayer.displayClientMessage(Component.translatable("message.mtrlte.dashboard.denied"), false);
               return InteractionResultHolder.fail(stack);
            }
         }

         return InteractionResultHolder.pass(stack);
      } else {
         boolean allowed = true;

         try {
            allowed = Boolean.TRUE.equals(Class.forName("dev.js.mtrheadlight.dashboard.DashboardClientGate").getMethod("canOpen").invoke((Object)null));
         } catch (Throwable var7) {
         }

         if (!allowed) {
            user.displayClientMessage(Component.translatable("message.mtrlte.dashboard.denied"), false);
            return InteractionResultHolder.fail(stack);
         } else {
            open();
            return InteractionResultHolder.success(stack);
         }
      }
   }

   public static boolean open() {
      try {
         Class.forName("dev.js.mtrheadlight.decor.LtedDashboardScreen").getMethod("open").invoke((Object)null);
         return true;
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] lted dashboard item: could not open the dashboard", var1);
         return false;
      }
   }

   public void appendHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add(Component.translatable("tooltip.mtrlte.lted_dashboard.hint").withStyle(ChatFormatting.GRAY));
   }
}
