package dev.js.mtrheadlight.ui;

import net.minecraft.client.gui.DrawContext;

public final class LtedUi {

    public static final int ARGB_OVERLAY = 0xC0071019;
    public static final int FIELD = 0xFF071C30;
    public static final int FOCUS = 0xFF74D4FF;
    public static final int CONTROL = 0xFF156082;

    public static final int ARGB_BACKGROUND = 0xFF0E2841;

    /** 分隔线 / 次要边框。 */
    public static final int ARGB_GRAY = 0xFF39617A;

    /** 次要文字。 */
    public static final int ARGB_LIGHT_GRAY = 0xFFBDD2E0;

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
