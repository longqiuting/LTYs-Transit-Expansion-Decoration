package dev.js.mtrheadlight.compat;

import java.io.IOException;
import java.io.InputStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;

public final class Stacks {
   private Stacks() {
   }

   public static ItemStack copyWithCount(ItemStack stack, int count) {
      ItemStack copy = stack.copy();
      copy.setCount(count);
      return copy;
   }

   public static boolean exists(ResourceManager manager, ResourceLocation id) {
      return manager != null && id != null && manager.hasResource(id);
   }

   public static InputStream open(ResourceManager manager, ResourceLocation id) throws IOException {
      Resource resource = manager.getResource(id);
      return resource.getInputStream();
   }
}
