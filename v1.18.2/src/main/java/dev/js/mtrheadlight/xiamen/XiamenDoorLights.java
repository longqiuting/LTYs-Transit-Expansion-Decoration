// 屏蔽门门灯颜色：按「门方块属于哪条线路」决定（1/2/3 橙，4/6 绿），配置可逐线覆盖。
package dev.js.mtrheadlight.xiamen;

import java.util.Map;

import dev.js.mtrheadlight.decor.DecorConfig;
import net.minecraft.block.Block;

/**
 * 门灯颜色解析。
 *
 * <p>门方块本身没有线路字段，但<b>方块实例</b>有：每条线路的 7 个方块是分别 {@code new}
 * 出来的（{@link XiamenPsdBlocks.LineAware#line()}），渲染器每帧都能从
 * {@code entity.getCachedState().getBlock()} 反查线路，所以主入口按方块实例决定颜色。
 *
 * <h2>优先级</h2>
 * <ol>
 *   <li>{@link DecorConfig#doorLightByLine}（键 = {@code 4} / {@code 4号线}）—— 逐线手工覆盖；</li>
 *   <li>{@link DecorConfig#doorLightColor} <b>不是默认的 {@code orange} 时</b> —— 全局手工覆盖；</li>
 *   <li>{@link XiamenLine#doorLight()} —— 内置线路色（1/2/3 橙、4/6 绿）。</li>
 * </ol>
 */
public final class XiamenDoorLights {

    private XiamenDoorLights() {
    }

    /**
     * 这道门该用哪个颜色的门灯贴图：{@code orange} / {@code green} / {@code blue}。
     *
     * <p>线路从方块实例读，所以同一条站台上混放 3 号线和 4 号线的门也会各画各的颜色。
     */
    public static String colorFor(final Block block) {
        final XiamenLine line = XiamenObjects.lineOf(block);
        try {
            final DecorConfig cfg = DecorConfig.get();
            if (cfg == null) {
                return line.doorLight();
            }
            // ① 逐线手工覆盖（最具体）。
            final String byLine = lookup(cfg.doorLightByLine, line.number);
            if (byLine != null) {
                return DecorConfig.normalizeDoorLightColor(byLine);
            }
            // ② 全局手工覆盖：只有“不是默认橙”才算数（默认值不算手工设置，
            //    否则 4/6 号线永远被默认值压回橙色）。
            final String global = DecorConfig.normalizeDoorLightColor(cfg.doorLightColor);
            if (!DecorConfig.DOOR_LIGHT_ORANGE.equals(global)) {
                return global;
            }
            // ③ 内置线路色。
            return line.doorLight();
        } catch (Throwable t) {
            return line.doorLight();
        }
    }

    /** 配置里这个线路号的覆盖值（键允许写成 {@code 4} / {@code 4号线} / 大小写混写）。 */
    private static String lookup(final Map<String, String> map, final String number) {
        if (map == null || map.isEmpty() || number == null || number.isEmpty()) {
            return null;
        }
        String value = map.get(number);
        if (value == null) {
            value = map.get(number + "号线");
        }
        if (value == null) {
            final String lower = number.toLowerCase(java.util.Locale.ROOT);
            for (final Map.Entry<String, String> entry : map.entrySet()) {
                final String key = entry.getKey() == null ? ""
                        : entry.getKey().trim().toLowerCase(java.util.Locale.ROOT);
                if (key.equals(lower) || key.equals(lower + "号线")) {
                    value = entry.getValue();
                    break;
                }
            }
        }
        return value;
    }
}
