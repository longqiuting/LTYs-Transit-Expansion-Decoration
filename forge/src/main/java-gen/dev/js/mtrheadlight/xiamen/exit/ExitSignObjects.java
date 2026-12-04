package dev.js.mtrheadlight.xiamen.exit;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.forge.platform.Layers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class ExitSignObjects {
   public static final String ID = "xiamen_exit_sign";
   public static final ExitSignBlock BLOCK = new ExitSignBlock(Properties.of().strength(1.0F).noOcclusion().lightLevel((state) -> 6));

   private ExitSignObjects() {
   }

   public static void registerClient() {
      try {
         Layers.put(BLOCK, RenderType.cutout());
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] exit sign cutout layer unavailable", var1);
      }

   }

   public static void register() {
      ResourceLocation id = new ResourceLocation("mtrlte", "xiamen_exit_sign");
      Reg.block(id, BLOCK);
      BlockItem item = new BlockItem(BLOCK, new net.minecraft.world.item.Item.Properties());
      Reg.item(id, item);

      try {
         Reg.tabEntries(XiamenObjects.GENERIC_DECOR_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] exit sign not added to the Xiamen tab", var3);
      }

   }
}
