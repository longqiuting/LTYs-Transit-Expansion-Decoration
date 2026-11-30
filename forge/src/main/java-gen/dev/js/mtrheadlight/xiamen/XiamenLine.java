package dev.js.mtrheadlight.xiamen;

public enum XiamenLine {
   L1("", "1", "orange", "xiamen"),
   L2("_l2", "2", "orange", "xiamen"),
   L3("_l3", "3", "orange", "xiamen"),
   L4("_l4", "4", "green", "xiamen"),
   L6("_l6", "6", "green", "xiamen");

   public final String suffix;
   public final String number;
   private final String doorLight;
   /**
    * 线路品牌：{@code xiamen} / {@code shenzhen}。
    *
    * <p>渲染器靠它决定「这一格走 MTR 的线路图还是走 {@code ShenzhenRouteCache} 自己的贴图」
    * （白名单式判定，不做方块 id 字符串猜测）。Fabric 树上还有一条 {@code SZ} 常量；
    * Forge 树目前只注册了厦门五条线路的方块，所以这里五个值都是 {@code xiamen} ——
    * 深圳方块移植过来时只需加一条 {@code SZ(..., "shenzhen")}，渲染器不用改。</p>
    */
   public final String brand;

   private XiamenLine(final String suffix, final String number, final String doorLight, final String brand) {
      this.suffix = suffix;
      this.number = number;
      this.doorLight = doorLight;
      this.brand = brand;
   }

   public String id(String base) {
      return base + this.suffix;
   }

   public String textureVariant() {
      return this.suffix.isEmpty() ? null : this.suffix;
   }

   public String doorLight() {
      return this.doorLight;
   }

   public String toString() {
      return "xiamen L" + this.number;
   }
}
