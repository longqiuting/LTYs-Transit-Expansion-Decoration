package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Shenzhen and Fuzhou own tabs. Hong Kong objects join MTR railway facilities. */
public final class RegionalTabs {

    /** 模组命名空间（与 {@link XiamenObjects#NAMESPACE} 一致）。 */
    public static final String NAMESPACE = XiamenObjects.NAMESPACE;

    /** 页签 id：{@code mtrlte:fuzhou}（「福州地铁风格物件」）。 */
    public static final Identifier FUZHOU_TAB_ID = new Identifier(NAMESPACE, "fuzhou");

    /** 页签 id：{@code mtrlte:shenzhen}（「深圳地铁风格物件」）。 */
    public static final Identifier SHENZHEN_TAB_ID = new Identifier(NAMESPACE, "shenzhen");

    public static final Identifier MTR_HK_TAB_ID = new Identifier("mtr", "mtr_railway_facilities");

    private static boolean registered;

    private RegionalTabs() {
    }

    /** 注册两个页签（{@code main} 入口调一次，在 {@code XiamenObjects.register()} 之后）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 图标物品先注册：页签的 icon supplier 是延迟求值的，但物品必须是已注册的条目。
        TabIcons.register();

        register(SHENZHEN_TAB_ID, "itemGroup.mtrlte.shenzhen", TabIcons.shenzhen());
        register(FUZHOU_TAB_ID, "itemGroup.mtrlte.fuzhou", TabIcons.fuzhou());

    }

    private static void register(final Identifier id, final String titleKey,
                                 final net.minecraft.item.Item icon) {
        Registry.register(Registries.ITEM_GROUP, id,
                FabricItemGroup.builder()
                        .displayName(Text.translatable(titleKey))
                        .icon(() -> new ItemStack(icon))
                        .build());
    }
}
