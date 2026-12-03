// 1.19.2 兼容层：1.19.4 的 Screen/DrawableHelper 上有、1.19.2 上没有（或签名不同）的两个画字 / 画框入口。
//
//   · {@code drawCenteredTextWithShadow(matrices, textRenderer, Text, ...)}
//     —— 1.19.2 的 DrawableHelper 只有 OrderedText 版（1.19.3 才加了 Text 版），
//        这里补一个 Text 版，内部调 asOrderedText()。
//   · {@code Screen#drawBorder(matrices, x, y, w, h, color)}
//     —— 1.19.2 没有，用四根 fill 画同样的一像素边框。
package dev.js.mtrheadlight.compat;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

public final class GuiText {

    private GuiText() {
    }

    /** 1.19.4 的 {@code drawCenteredTextWithShadow(..., Text, ...)}（1.19.2 只收 OrderedText）。 */
    public static void drawCenteredWithShadow(final MatrixStack matrices, final TextRenderer textRenderer,
                                              final Text text, final int centerX, final int y,
                                              final int color) {
        DrawableHelper.drawCenteredTextWithShadow(matrices, textRenderer, text.asOrderedText(),
                centerX, y, color);
    }

    /** 1.19.4 的 {@code Screen#drawBorder}（1.19.2 没有）：一像素空心框。 */
    public static void drawBorder(final MatrixStack matrices, final int x, final int y,
                                  final int width, final int height, final int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        DrawableHelper.fill(matrices, x, y, x + width, y + 1, color);
        DrawableHelper.fill(matrices, x, y + height - 1, x + width, y + height, color);
        DrawableHelper.fill(matrices, x, y + 1, x + 1, y + height - 1, color);
        DrawableHelper.fill(matrices, x + width - 1, y + 1, x + width, y + height - 1, color);
    }
}
