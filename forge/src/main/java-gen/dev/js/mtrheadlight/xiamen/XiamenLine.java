package dev.js.mtrheadlight.xiamen;

public enum XiamenLine {
   L1("", "1", "orange", "xiamen", null),
   L2("_l2", "2", "orange", "xiamen", "_l2"),
   L3("_l3", "3", "orange", "xiamen", "_l3"),
   L4("_l4", "4", "green", "xiamen", "_l4"),
   L6("_l6", "6", "green", "xiamen", "_l6"),
   /** 深圳地铁（一套门，没有线路变体；贴图用 _sz 后缀）。 */
   SZ("", "SZ", "red", "shenzhen", "_sz");

   public final String suffix;
   public final String number;
   private final String doorLight;
   /**
    * 线路品牌：{@code xiamen} / {@code shenzhen}。
    *
    * <p>渲染器靠它决定「这一格走 MTR 的线路图还是走 {@code ShenzhenRouteCache} 自己的贴图」
    * （白名单式判定，不做方块 id 字符串猜测）。{@code xiamen} 的线路上屏走 MTR 线路图；
    * {@code shenzhen} 只有一套门（{@link #SZ}），贴图走 {@code _sz} 后缀。</p>
    */
   public final String brand;

   /** 贴图后缀（L1 为 {@code null}）：{@code _l2} / {@code _sz} 等，插在 {@code .png} 前面。 */
   private final String textureSuffix;

   private XiamenLine(final String suffix, final String number, final String doorLight, final String brand,
                      final String textureSuffix) {
      this.suffix = suffix;
      this.number = number;
      this.doorLight = doorLight;
      this.brand = brand;
      this.textureSuffix = textureSuffix;
   }

   public String id(String base) {
      return base + this.brand + this.suffix;
   }

   public String textureVariant() {
      return this.textureSuffix;
   }

   public String doorLight() {
      return this.doorLight;
   }

   public String toString() {
      return "xiamen L" + this.number;
   }
}
