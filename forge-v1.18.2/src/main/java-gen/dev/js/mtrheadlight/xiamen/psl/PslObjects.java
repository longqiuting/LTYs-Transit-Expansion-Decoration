package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.forge.platform.Reg;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;

/**
 * PSL 方块/物品/方块实体类型注册（<b>双端</b>）。
 *
 * <p>客户端逻辑在 {@link PslClient}。本类<b>不允许</b>出现任何 {@code net.minecraft.client.*}
 * 的局部变量/字段访问：Forge 专用服务端加载本类时（{@code PslObjects::register} 方法引用），
 * {@code RuntimeDistCleaner} 会校验全部方法，命中客户端类就崩服
 * （{@code Attempted to load class net/minecraft/client/multiplayer/ClientLevel
 * for invalid dist DEDICATED_SERVER}）。
 */
public final class PslObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "xiamen_psl");
   private static boolean registered;
   private static PslBlock block;
   private static BlockEntityType<PslBlockEntity> entityType;

   private PslObjects() {
   }

   public static PslBlock block() {
      return block;
   }

   public static BlockEntityType<PslBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (PslBlock)Reg.block(ID, new PslBlock(Properties.of(Material.METAL, MaterialColor.METAL).strength(2.0F, 6.0F).noOcclusion().sound(SoundType.METAL)));
         Item item = (Item)Reg.item(ID, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(ID, PslBlockEntity::new, block);

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.CORE_TAB_ID).register((entries) -> entries.add(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] psl could not be added to the Xiamen tab", var2);
         }

         PslNet.register();
         LteLog.LOGGER.info("[lte] xiamen psl: {}", ID);
      }
   }

   /** 客户端注册：实现在 {@link PslClient}（{@code invokestatic} 目标类惰性解析，服务端不会加载）。 */
   public static void registerClient() {
      PslClient.registerClient();
   }
}
