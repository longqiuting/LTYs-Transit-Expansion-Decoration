package dev.js.mtrheadlight;

import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.api.ModInitializer;

/**
 * 1.19.4 模块的入口。内容：厦门地铁 1/2/3/4/6 号线的屏蔽门一套 + 深圳地铁屏蔽门一套
 * （全高 PSD 门 / 玻璃 / 端头 / 吊板 + 半高 APG 门 / 玻璃 / 端头，含深圳「无线路图」玻璃）。
 *
 * <p>纯 Java 的绘制类（{@code xiamen/ChevronArrow}、{@code ShenzhenRouteMap}、
 * {@code ShenzhenDirectionPanel}、{@code ShenzhenDirectionArrow}、
 * {@code XiamenStripPainter} 等）已经在共同源码 {@code ../common/src/main/java} 里，
 * 由本模块的 {@code sourceSets} 一并编译。深圳的线路图 / 站名 / 方向段走
 * {@code xiamen/sz/ShenzhenRouteCache} 的独立纹理缓存（{@code mtrlte:dynamic/sz_*}），
 * 不复用 MTR 的 route map。
 */
public final class Lted1194 implements ModInitializer {
    public static final String MOD_ID = "mtrlte";

    @Override
    public void onInitialize() {
        XiamenObjects.register();
        LteLog.LOGGER.info("[lte] 1.19.4 xiamen psd content initialised");
    }
}
