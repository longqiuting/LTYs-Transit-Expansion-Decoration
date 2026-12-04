package dev.js.mtrheadlight.pole;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.world.item.ItemStack;

public final class PoleItemData {
   private static final String TAG_ROOT = "LtedPole";
   private static final String TAG_MODE = "mode";
   private static final String TAG_COLOR = "color";

   private PoleItemData() {
   }

   public static void write(ItemStack stack, boolean custom, int rgb) {
      if (stack != null && !stack.isEmpty()) {
         CompoundTag root = stack.getTag();
         if (!custom) {
            if (root != null && root.contains("LtedPole")) {
               root.remove("LtedPole");
            }

         } else {
            CompoundTag tag = stack.getOrCreateTagElement("LtedPole");
            tag.putInt("mode", 1);
            tag.putInt("color", rgb & 16777215);
         }
      }
   }

   public static boolean isCustom(ItemStack stack) {
      CompoundTag tag = tag(stack);
      return tag != null && tag.getInt("mode") == 1;
   }

   public static int color(ItemStack stack) {
      CompoundTag tag = tag(stack);
      if (tag == null) {
         return -1;
      } else {
         int rgb = tag.getInt("color");
         return rgb == 0 ? -1 : rgb & 16777215;
      }
   }

   public static void appendTooltip(ItemStack stack, List<Component> lines) {
      if (isCustom(stack)) {
         int rgb = color(stack);
         lines.add((new TranslatableComponent("tooltip.mtrlte.amtr_pole.custom", new Object[]{String.format("#%06X", rgb)})).withStyle(ChatFormatting.GRAY));
      }
   }

   private static CompoundTag tag(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         CompoundTag root = stack.getTag();
         return root == null ? null : root.getCompound("LtedPole");
      } else {
         return null;
      }
   }
}
