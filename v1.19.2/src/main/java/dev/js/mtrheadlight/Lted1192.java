package dev.js.mtrheadlight;

import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.api.ModInitializer;

/**
 * 1.19.2 模块的入口。首批内容：厦门线路的屏蔽门一套
 * （全高 PSD 门 / 玻璃 / 端头 / 吊板 + 半高 APG 门 / 玻璃 / 端头，五种线路配色）。
 *
 * <p>纯 Java 的绘制类（{@code xiamen/ChevronArrow}、{@code ShenzhenRouteMap}、
 * {@code XiamenStripPainter} 等）已经在共同源码 {@code ../common/src/main/java} 里，
 * 由本模块的 {@code sourceSets} 一并编译。
 */
public final class Lted1192 implements ModInitializer {
    public static final String MOD_ID = "mtrlte";

    @Override
    public void onInitialize() {
        XiamenObjects.register();
        LteLog.LOGGER.info("[lte] 1.19.2 xiamen psd content initialised");
    }
}
