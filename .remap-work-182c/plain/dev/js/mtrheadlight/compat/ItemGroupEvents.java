package dev.js.mtrheadlight.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class ItemGroupEvents {
   private static final Map<ResourceLocation, List<ItemStack>> BUFFERS = new HashMap();

   private ItemGroupEvents() {
   }

   public static ItemGroupEvents.ModifyEntries modifyEntriesEvent(ResourceLocation id) {
      return new ItemGroupEvents.ModifyEntries(id);
   }

   static List<ItemStack> buffer(ResourceLocation id) {
      List<ItemStack> list = (List)BUFFERS.get(id);
      if (list == null) {
         list = new ArrayList();
         BUFFERS.put(id, list);
      }

      return list;
   }

   public static final class Entries {
      private final List<ItemStack> stacks;

      private Entries(List<ItemStack> stacks) {
         this.stacks = stacks;
      }

      public void add(Item item) {
         if (item != null) {
            this.stacks.add(new ItemStack(item));
         }

      }

      public void add(Block block) {
         if (block != null) {
            this.add(block.asItem());
         }

      }

      public void add(ItemStack stack) {
         if (stack != null && !stack.isEmpty()) {
            this.stacks.add(stack);
         }

      }

      public List<ItemStack> getDisplayStacks() {
         return this.stacks;
      }
   }

   public static final class ModifyEntries {
      private final ResourceLocation id;

      private ModifyEntries(ResourceLocation id) {
         this.id = id;
      }

      public void register(Consumer<ItemGroupEvents.Entries> appender) {
         appender.accept(new ItemGroupEvents.Entries(ItemGroupEvents.buffer(this.id)));
      }
   }
}
