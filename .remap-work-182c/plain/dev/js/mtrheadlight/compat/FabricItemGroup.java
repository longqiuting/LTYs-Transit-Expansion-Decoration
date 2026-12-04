package dev.js.mtrheadlight.compat;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.itemgroup.FabricItemGroupBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class FabricItemGroup {
   private FabricItemGroup() {
   }

   public static FabricItemGroup.Builder builder(ResourceLocation id) {
      return new FabricItemGroup.Builder(id);
   }

   public static final class Builder {
      private final ResourceLocation id;
      private Component displayName;
      private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;

      private Builder(ResourceLocation id) {
         this.id = id;
      }

      public FabricItemGroup.Builder displayName(Component name) {
         this.displayName = name;
         return this;
      }

      public FabricItemGroup.Builder icon(Supplier<ItemStack> icon) {
         this.icon = icon;
         return this;
      }

      public CreativeModeTab build() {
         return FabricItemGroupBuilder.create(this.id).icon(this.icon).appendItems((stacks) -> stacks.addAll(ItemGroupEvents.buffer(this.id))).build();
      }
   }
}
