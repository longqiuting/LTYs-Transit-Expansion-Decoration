package dev.js.mtrheadlight.xiamen;

import mtr.block.BlockAPGGlass;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class XiamenRouteScope {
   private static final ThreadLocal<int[]> STATE = ThreadLocal.withInitial(() -> new int[3]);
   private static final ThreadLocal<String> BRAND = new ThreadLocal();
   private static volatile String lastBrand;
   private static volatile String lastKind;
   private static final ThreadLocal<String> KIND = new ThreadLocal();

   private XiamenRouteScope() {
   }

   public static void push(boolean ours) {
      int[] state = (int[])STATE.get();
      int var10002 = state[0]++;
      if (ours) {
         var10002 = state[1]++;
      }

   }

   public static void pop() {
      BRAND.remove();
      KIND.remove();
      int[] state = (int[])STATE.get();
      if (state[0] > 0) {
         int var10002 = state[0]--;
      }

      if (state[1] > state[0]) {
         state[1] = state[0];
      }

      if (state[0] == 0) {
         state[1] = 0;
         state[2] = 0;
      }

   }

   public static void brand(String brand) {
      BRAND.set(brand);
      lastBrand = brand;
   }

   public static void kind(String kind) {
      KIND.set(kind);
   }

   public static String kind() {
      String value = (String)KIND.get();
      return value == null ? lastKind : value;
   }

   public static String brand() {
      String value = (String)BRAND.get();
      return value == null ? lastBrand : value;
   }

   public static void arrow(int direction) {
      ((int[])STATE.get())[2] = direction & 3;
   }

   public static int arrowDirection() {
      return ((int[])STATE.get())[2];
   }

   public static int arrowOf(BlockState state) {
      return state == null ? 0 : Math.max(IBlock.getStatePropertySafe(state, BlockPSDTop.ARROW_DIRECTION), IBlock.getStatePropertySafe(state, BlockAPGGlass.ARROW_DIRECTION));
   }

   public static boolean active() {
      return ((int[])STATE.get())[1] > 0;
   }

   public static int depth() {
      return ((int[])STATE.get())[0];
   }

   public static String cacheKeySuffix() {
      return !active() ? "" : "_lte" + ((int[])STATE.get())[2] + "_" + (brand() == null ? "" : brand()) + "_" + (kind() == null ? "" : kind());
   }
}
