package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tab}，类形状与 Fabric 树一致。 */
public final class FabricItemGroup {

    private FabricItemGroup() {
    }

    public static Builder builder(final ResourceLocation id) {
        return new Builder(id);
    }

    public static final class Builder {

        private final ResourceLocation id;
        private Component displayName;
        private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;

        private Builder(final ResourceLocation id) {
            this.id = id;
        }

        public Builder displayName(final Component name) {
            this.displayName = name;
            return this;
        }

        public Builder icon(final Supplier<ItemStack> icon) {
            this.icon = icon;
            return this;
        }

        public CreativeModeTab build() {
            return Reg.tab(this.id, this.displayName, this.icon);
        }
    }
}
