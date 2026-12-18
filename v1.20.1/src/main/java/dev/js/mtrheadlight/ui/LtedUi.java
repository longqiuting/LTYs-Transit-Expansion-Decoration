// LTED 统一扁平化 UI 基元（与 YMTR 同风格：无泥土贴图，纯色 + 半透明遮罩）。
package dev.js.mtrheadlight.ui;

import net.minecraft.client.gui.DrawContext;

/** 扁平化 UI 的绘制基元。颜色取自 MTR 的 {@code mtr.data.IGui}（见 docs/ui-ymtr-style-research.md）。 */
public final class LtedUi {

    /** 屏幕遮罩：半透明黑，替代原版泥土背景。 */
    public static final int ARGB_OVERLAY = 0xC0101010;

    /** 面板底色（YMTR 的 ARGB_BACKGROUND）。 */
    public static final int ARGB_BACKGROUND = 0xFF121212;

    /** 分隔线 / 次要边框。 */
    public static final int ARGB_GRAY = 0xFF666666;

    /** 次要文字。 */
    public static final int ARGB_LIGHT_GRAY = 0xFFAAAAAA;

    /** YMTR 版式常量。 */
    public static final int PANEL_WIDTH = 144;
    public static final int LINE_HEIGHT = 10;
    public static final int SQUARE_SIZE = 20;

    private LtedUi() {
    }

    /** 半透明遮罩铺满整屏，取代原版 {@code renderBackground} 的泥土。 */
    public static void overlay(final DrawContext context, final int width, final int height) {
        context.fill(0, 0, width, height, ARGB_OVERLAY);
    }

    /** 扁平面板：纯色底 + 顶部 1px 分隔线。 */
    public static void panel(final DrawContext context, final int x, final int y, final int w, final int h) {
        context.fill(x, y, x + w, y + h, ARGB_BACKGROUND);
        context.fill(x, y, x + w, y + 1, ARGB_GRAY);
    }

    /** 1px 分隔线。 */
    public static void divider(final DrawContext context, final int x, final int y, final int w) {
        context.fill(x, y, x + w, y + 1, ARGB_GRAY);
    }
}
