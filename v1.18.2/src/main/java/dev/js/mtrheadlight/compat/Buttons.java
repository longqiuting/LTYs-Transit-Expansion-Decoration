// 1.18.2 兼容层：1.19.3+ 的 ButtonWidget.builder(text, onPress).dimensions(x,y,w,h).tooltip(t).build()
// 在 1.18.2 只有构造器 new ButtonWidget(x, y, w, h, text, onPress[, tooltipSupplier])。
// 这里保持同一个链式形状，调用点只换一个类名。
//
// 1.18.2 没有 net.minecraft.client.gui.tooltip.Tooltip（1.19.3 才有），tooltip 走的是
// ButtonWidget.TooltipSupplier —— 它自己负责把提示画出来。这里把文本包成一个 supplier，
// 渲染时交给当前界面的 renderTooltip(...)，效果与 1.19.4 的 Tooltip.of(text) 一致。
package dev.js.mtrheadlight.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ButtonWidget.PressAction;
import net.minecraft.client.gui.widget.ButtonWidget.TooltipSupplier;
import net.minecraft.text.Text;

public final class Buttons {

    private Buttons() {
    }

    public static Builder builder(final Text message, final PressAction onPress) {
        return new Builder(message, onPress);
    }

    public static final class Builder {

        private final Text message;
        private final PressAction onPress;
        private Text tooltip;
        private int x;
        private int y;
        private int width = 200;
        private int height = 20;

        private Builder(final Text message, final PressAction onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder dimensions(final int x, final int y, final int width, final int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        /** 与 1.19.4 的 {@code ButtonWidget.Builder#tooltip(Text)} 同名同义。 */
        public Builder tooltip(final Text text) {
            this.tooltip = text;
            return this;
        }

        public ButtonWidget build() {
            if (this.tooltip == null) {
                // 1.18.2 的 renderTooltip() 会直接解引用 supplier：null 会 NPE，必须给 EMPTY。
                return new ButtonWidget(this.x, this.y, this.width, this.height,
                        this.message, this.onPress, ButtonWidget.EMPTY);
            }
            final Text tip = this.tooltip;
            final TooltipSupplier supplier = (button, matrices, mouseX, mouseY) -> {
                final Screen screen = MinecraftClient.getInstance().currentScreen;
                if (screen != null) {
                    screen.renderTooltip(matrices, tip, mouseX, mouseY);
                }
            };
            return new ButtonWidget(this.x, this.y, this.width, this.height,
                    this.message, this.onPress, supplier);
        }
    }
}
