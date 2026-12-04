// 1.19.2 兼容层：1.19.4 的 fabric itemgroup-v1 API 在这里有个最小实现。
//
// 1.19.2 只有 fabric-item-groups-v0：
//   · 没有 ItemGroupEvents / ItemGroupEvents.Entries（条目要自己塞进页签）；
//   · 页签用 FabricItemGroupBuilder.create(id).icon(...).appendItems(List<ItemStack>) 建。
//
// 本类保持与 1.19.4 同名同形状的入口，让各功能模块的「往页签里加条目」代码一行都不用改：
//   ItemGroupEvents.modifyEntriesEvent(id).register(entries -> entries.add(item));
// register() 立刻按注册顺序把条目写进该页签的缓冲表，页签在创造菜单里收集条目时再一次写进去。
// （与 v1.18.2 模块的 compat/ItemGroupEvents 同一份实现。）
package dev.js.mtrheadlight.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

public final class ItemGroupEvents {

    /** 每个页签一份已经排好序的条目缓冲（按 register 的先后顺序）。 */
    private static final Map<Identifier, List<ItemStack>> BUFFERS = new HashMap<>();

    private ItemGroupEvents() {
    }

    public static ModifyEntries modifyEntriesEvent(final Identifier id) {
        return new ModifyEntries(id);
    }

    static List<ItemStack> buffer(final Identifier id) {
        List<ItemStack> list = BUFFERS.get(id);
        if (list == null) {
            list = new ArrayList<>();
            BUFFERS.put(id, list);
        }
        return list;
    }

    /** {@code ItemGroupEvents.modifyEntriesEvent(id)} 的返回值：{@code .register(entries -> ...)}。 */
    public static final class ModifyEntries {

        private final Identifier id;

        private ModifyEntries(final Identifier id) {
            this.id = id;
        }

        public void register(final Consumer<Entries> appender) {
            appender.accept(new Entries(buffer(this.id)));
        }
    }

    /** {@code ItemGroupEvents.Entries} 的替身：{@code add(Item)} / {@code add(Block)} / {@code add(ItemStack)}。 */
    public static final class Entries {

        private final List<ItemStack> stacks;

        private Entries(final List<ItemStack> stacks) {
            this.stacks = stacks;
        }

        public void add(final Item item) {
            if (item != null) {
                this.stacks.add(new ItemStack(item));
            }
        }

        public void add(final Block block) {
            if (block != null) {
                add(block.asItem());
            }
        }

        public void add(final ItemStack stack) {
            if (stack != null && !stack.isEmpty()) {
                this.stacks.add(stack);
            }
        }

        /** 与 1.19.4 同名：页签重排（把某几件提到最前）要用它拿实时列表。 */
        public List<ItemStack> getDisplayStacks() {
            return this.stacks;
        }
    }
}
