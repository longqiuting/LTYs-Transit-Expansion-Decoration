package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tabEntries}，类形状与 Fabric 树一致。 */
public final class ItemGroupEvents {

    private ItemGroupEvents() {
    }

    public static ModifyEntries modifyEntriesEvent(final ResourceLocation id) {
        return new ModifyEntries(id);
    }

    public static final class ModifyEntries {

        private final ResourceLocation id;

        private ModifyEntries(final ResourceLocation id) {
            this.id = id;
        }

        public void register(final Consumer<Entries> appender) {
            Reg.tabEntries(this.id, entries -> appender.accept(new Entries(entries)));
        }
    }

    public static final class Entries {

        private final Reg.TabEntries entries;

        private Entries(final Reg.TabEntries entries) {
            this.entries = entries;
        }

        public void add(final Item item) {
            if (item != null) {
                this.entries.add(item);
            }
        }

        public void add(final Block block) {
            if (block != null) {
                add(block.asItem());
            }
        }

        public void add(final ItemStack stack) {
            this.entries.add(stack);
        }

        public List<ItemStack> getDisplayStacks() {
            return this.entries.getDisplayStacks();
        }
    }
}
