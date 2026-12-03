// 1.19.2 兼容层：1.19.4 的 FabricItemGroup.builder(id).displayName(...).icon(...).build()
// 在 1.19.2 落到 fabric-item-groups-v0 的 FabricItemGroupBuilder 上。
// （与 v1.18.2 模块的 compat/FabricItemGroup 同一份实现。）
package dev.js.mtrheadlight.compat;

import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.itemgroup.FabricItemGroupBuilder;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class FabricItemGroup {

    private FabricItemGroup() {
    }

    public static Builder builder(final Identifier id) {
        return new Builder(id);
    }

    public static final class Builder {

        private final Identifier id;
        private Text displayName;
        private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;

        private Builder(final Identifier id) {
            this.id = id;
        }

        public Builder displayName(final Text name) {
            this.displayName = name;
            return this;
        }

        public Builder icon(final Supplier<ItemStack> icon) {
            this.icon = icon;
            return this;
        }

        /**
         * 建页签。名称不用单独塞：1.19.2 的 {@link ItemGroup} 构造器自己拼
         * {@code "itemGroup." + namespace + "." + path}，与 1.19.4 里
         * {@code displayName(Text.translatable("itemGroup.mtrlte.xxx"))} 是同一个翻译键。
         *
         * <p>页签顺序 = 这里的 build() 顺序（v0 的 builder 会把新页签追加进
         * {@code ItemGroup.GROUPS}）。
         */
        public ItemGroup build() {
            return FabricItemGroupBuilder.create(this.id)
                    .icon(this.icon)
                    .appendItems(stacks -> stacks.addAll(ItemGroupEvents.buffer(this.id)))
                    .build();
        }
    }
}
