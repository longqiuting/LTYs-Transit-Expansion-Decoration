package dev.js.mtrheadlight.xiamen;

public enum XiamenLine {
   L1("", "1", "orange", "xiamen", (String)null),
   L2("_l2", "2", "orange", "xiamen", "_l2"),
   L3("_l3", "3", "orange", "xiamen", "_l3"),
   L4("_l4", "4", "green", "xiamen", "_l4"),
   L6("_l6", "6", "green", "xiamen", "_l6"),
   SZ("", "SZ", "red", "shenzhen", "_sz");

   public final String suffix;
   public final String number;
   private final String doorLight;
   public final String brand;
   private final String textureSuffix;

   private XiamenLine(final String suffix, final String number, final String doorLight, final String brand, final String textureSuffix) {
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
      return "xiamen".equals(this.brand) ? "xiamen L" + this.number : this.brand;
   }
}
