// 厦门地铁线路：同一套屏蔽门几何，五种线路配色（外加每种线路自己的门灯颜色）。
package dev.js.mtrheadlight.xiamen;

/**
 * 厦门地铁 1 / 2 / 3 / 4 / 6 号线 + 深圳地铁 —— <b>屏蔽门几何完全一样，只有贴图（线路色 / 站名横幅）不同</b>。
 *
 * <p>这个枚举就是「一条线路」的全部差异：{@link #suffix} 拼进方块 id 与贴图文件名，
 * {@link #doorLight()} 是这条线路门灯的内置颜色（1/2/3 橙、4/6 绿、深圳红）。
 * {@link #brand} 决定方块 id 的中段（{@code xiamen} / {@code shenzhen}）。
 */
public enum XiamenLine {

    /** 1 号线（也是最原始的那一套，贴图用不带后缀的文件名）。 */
    L1("", "1", "orange", "xiamen", null),
    /** 2 号线。 */
    L2("_l2", "2", "orange", "xiamen", "_l2"),
    /** 3 号线。 */
    L3("_l3", "3", "orange", "xiamen", "_l3"),
    /** 4 号线（门灯绿）。 */
    L4("_l4", "4", "green", "xiamen", "_l4"),
    /** 6 号线（门灯绿）。 */
    L6("_l6", "6", "green", "xiamen", "_l6"),
    /**
     * 深圳地铁（一套门，没有线路变体；贴图用 {@code _sz} 后缀，门灯红）。
     *
     * <p>id 是 {@code psd_door_shenzhen} / {@code apg_glass_shenzhen} 这种（{@link #suffix} 为空、
     * 品牌是 {@code shenzhen}）；贴图变体 {@code _sz} 让 {@code psd_door_top_left_1.png} 换成
     * {@code psd_door_top_left_1_sz.png}，门灯换成 {@code light_on_sz.png} /
     * {@code apg_door_light_on_red.png}（降级链见 {@code XiamenTextures}）。</p>
     */
    SZ("", "SZ", "red", "shenzhen", "_sz");

    /** id / 贴图文件名共用的后缀（1 号线为空串）。 */
    public final String suffix;

    /** 线路号（日志 / 语言键 / 门灯配置键用）。 */
    public final String number;

    /** 这条线路门灯的内置颜色：{@code orange} / {@code green}。 */
    private final String doorLight;

    /** 品牌（id 中间那一段）：{@code xiamen}。 */
    public final String brand;

    /** 贴图后缀（L1 为 {@code null}）。 */
    private final String textureSuffix;

    XiamenLine(final String suffix, final String number, final String doorLight,
               final String brand, final String textureSuffix) {
        this.suffix = suffix;
        this.number = number;
        this.doorLight = doorLight;
        this.brand = brand;
        this.textureSuffix = textureSuffix;
    }

    /** 把品牌与后缀拼到基础 id 后面：{@code psd_door_} → {@code psd_door_xiamen_l4}。 */
    public String id(final String base) {
        return base + this.brand + this.suffix;
    }

    /**
     * 贴图变体后缀，给 {@link XiamenTextures#withVariant} 用。
     *
     * <p>1 号线返回 {@code null}（= 用不带后缀的原始文件名）。
     */
    public String textureVariant() {
        return this.textureSuffix;
    }

    /** 这条线路门灯的内置颜色（{@code orange} / {@code green}）。 */
    public String doorLight() {
        return this.doorLight;
    }

    @Override
    public String toString() {
        // 日志 / 渲染层名字：厦门带线路号，深圳只有一套（不带 L 号）。
        return "xiamen".equals(this.brand) ? "xiamen L" + this.number : this.brand;
    }
}
