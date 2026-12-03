// 1.18.2 兼容层：1.19.3+ 的 ButtonWidget.builder(text, onPress).dimensions(x,y,w,h).build()
// 在 1.18.2 只有构造器 new ButtonWidget(x, y, w, h, text, onPress)。
// 这里保持同一个链式形状，调用点只换一个类名。
package dev.js.mtrheadlight.compat;

import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ButtonWidget.PressAction;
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

        public ButtonWidget build() {
            return new ButtonWidget(this.x, this.y, this.width, this.height,
                    this.message, this.onPress);
        }
    }
}
