// 运行时动态纹理高度：跟随 MTR 自己的「动态纹理分辨率」设置，不再写死像素尺寸。
//
// MTR 3.6.x 的 client Config 里 dynamicTextureResolution() 返回 0..7（DYNAMIC_RESOLUTION_COUNT = 8，
// 默认 2）；它自己的 RouteMapGenerator 用 scale = 2^(resolution + 5)（默认 2 → 128px）。
// 这里用同一套换算，再夹到各版式原本的高度上限：
//   resolution=2 → 128      （MTR 默认，省显存）
//   resolution=4 → 512 → 夹到 320 / 256（高分辨率玩家仍得到原来的尺寸）
// 这样玩家改 MTR 设置后，我们生成的线路图 / 面板跟着变，不必在模组里再造一个分辨率开关。
//
// 离线预览：-Dlte.dyntex.resolution=N 优先于 MTR 设置（不加载 MC / MTR 类）。
package dev.js.mtrheadlight.xiamen;

/** 动态纹理高度换算（MTR {@code Config.dynamicTextureResolution()} → 像素）。 */
public final class DynamicTexScale {

    /** MTR 默认档位：2 → 128px。Config 读不到时也用它。 */
    public static final int DEFAULT_RESOLUTION = 2;

    /** MTR 的最小 / 最大档位（0..7）。 */
    private static final int MIN_RESOLUTION = 0;
    private static final int MAX_RESOLUTION = 7;

    /** 预览 / 调试用的系统属性：覆盖 MTR 设置。 */
    private static final String OVERRIDE_PROPERTY = "lte.dyntex.resolution";

    private DynamicTexScale() {
    }

    /** 当前生效的档位（0..7）：系统属性 → MTR 设置 → 默认 2。 */
    public static int resolution() {
        final Integer override = parse(System.getProperty(OVERRIDE_PROPERTY));
        if (override != null) {
            return override.intValue();
        }
        try {
            return clamp(mtr.client.Config.dynamicTextureResolution());
        } catch (final Throwable ignored) {
            // 离线预览 / MTR 未加载：退回 MTR 默认档位（128px）。
            return DEFAULT_RESOLUTION;
        }
    }

    /**
     * 实际纹理高度 = {@code min(cap, 2^(resolution + 5))}。
     *
     * @param cap 该版式原本的高度上限（线路图 320，面板 / 方向段 256）
     */
    public static int height(final int cap) {
        final int scale = 1 << (resolution() + 5);
        return Math.max(16, Math.min(cap, scale));
    }

    private static int clamp(final int resolution) {
        return Math.max(MIN_RESOLUTION, Math.min(MAX_RESOLUTION, resolution));
    }

    private static Integer parse(final String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(clamp(Integer.parseInt(raw.trim())));
        } catch (final NumberFormatException ignored) {
            return null;
        }
    }
}
