package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class GenericDecorOrder {
   private static final int BUCKET_DASHBOARD = 0;
   private static final int BUCKET_EYECANDY = 1;
   private static final int BUCKET_WALL_RAILING = 2;
   private static final int BUCKET_CORNER_RAILING = 3;
   private static final int BUCKET_GLASS_RAILING = 4;
   private static final int BUCKET_ROPE_FENCE = 5;
   private static final int BUCKET_OTHER = 6;

   private GenericDecorOrder() {
   }

   public static void pin() {
      try {
         Reg.tabEntries(XiamenObjects.GENERIC_DECOR_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> {
            List<ItemStack> stacks = entries.getDisplayStacks();
            stacks.sort(Comparator.comparingInt(GenericDecorOrder::bucketOf));
         });
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] generic decor order: could not reorder the tab", var1);
      }

   }

   private static int bucketOf(ItemStack stack) {
      ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
      if (!"mtrlte".equals(id.getNamespace())) {
         return 6;
      } else {
         String path = id.getPath();
         if ("lted_dashboard".equals(path)) {
            return 0;
         } else if (path.startsWith("eyecandy_msd_corner_")) {
            return 3;
         } else if (path.startsWith("railing_wall_")) {
            return 2;
         } else if (path.startsWith("railing_glass_")) {
            return 4;
         } else if ("rope_fence".equals(path)) {
            return 5;
         } else {
            return path.startsWith("eyecandy_") ? 1 : 6;
         }
      }
   }
}
