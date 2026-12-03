// 1.19.2 兼容层：1.19.4 的 ButtonWidgetBuilder.create(text, press).dimensions(x,y,w,h).build()
// 在 1.19.2 没有 builder（ButtonWidget 只有构造器 new ButtonWidget(x,y,w,h,text,press)）。
// 这里给同形状的链式入口，调用点只换一个类名。
package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class ButtonWidgetBuilder {

    private ButtonWidgetBuilder() {
    }

    public static Builder create(final Text message, final ButtonWidget.PressAction onPress) {
        return new Builder(message, onPress);
    }

    public static final class Builder {

        private final Text message;
        private final ButtonWidget.PressAction onPress;
        private int x;
        private int y;
        private int width = 150;
        private int height = 20;

        private Builder(final Text message, final ButtonWidget.PressAction onPress) {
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

        /** 1.19.4 的 {@code position(x,y)}（不传宽高）。 */
        public Builder position(final int x, final int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public ButtonWidget build() {
            return new ButtonWidget(this.x, this.y, this.width, this.height, this.message, this.onPress);
        }
    }
}
