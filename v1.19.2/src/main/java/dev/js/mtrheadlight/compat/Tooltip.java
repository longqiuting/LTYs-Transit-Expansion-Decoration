// 1.19.2 兼容层：1.19.4 的 net.minecraft.client.gui.tooltip.Tooltip（按键悬浮提示）。
//
// 1.19.2 既没有 gui.tooltip.Tooltip 类，ClickableWidget 也没有 setTooltip ——
// 原版要到 1.19.3 才给控件加悬浮提示 API。这里保留与 1.19.4 同名同形状的入口
// （{@code Tooltip.of(text)}），让调用点的代码一行不用改；实际是否画出来由
// compat/ButtonWidgetBuilder 的 Builder.tooltip(...) 决定（1.19.2 下是空操作，
// 这些按钮的文字本身就是「↺ / 重置」，没有提示也不影响使用）。
package dev.js.mtrheadlight.compat;

import net.minecraft.text.Text;

public final class Tooltip {

    private final Text text;

    private Tooltip(final Text text) {
        this.text = text;
    }

    public static Tooltip of(final Text text) {
        return new Tooltip(text);
    }

    /** 提示文字（1.19.2 下没有控件级悬浮提示，只留着自己取用）。 */
    public Text text() {
        return this.text;
    }
}
