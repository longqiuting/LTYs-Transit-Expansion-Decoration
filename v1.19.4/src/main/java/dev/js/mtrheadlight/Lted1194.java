package dev.js.mtrheadlight;

import net.fabricmc.api.ModInitializer;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * 1.19.4 模块的入口 —— 当前只是骨架：注册一个测试物品，证明模块能独立编译、打包出 jar。
 *
 * <p>纯 Java 的绘制类（{@code xiamen/ChevronArrow}、{@code ShenzhenRouteMap} 等）已经在共同源码
 * {@code ../common/src/main/java} 里，由本模块的 {@code sourceSets} 一并编译，但暂未在这里接线。
 */
public final class Lted1194 implements ModInitializer {
    public static final String MOD_ID = "mtrlte";

    /** 测试物品：仅用于确认注册表接线与 jar 可加载，后续会被真实内容替换。 */
    public static final Item TEST_ITEM = new Item(new Item.Settings());

    @Override
    public void onInitialize() {
        Registry.register(Registries.ITEM, new Identifier(MOD_ID, "test_item"), TEST_ITEM);
        LteLog.LOGGER.info("[lte] 1.19.4 skeleton initialised");
    }
}
