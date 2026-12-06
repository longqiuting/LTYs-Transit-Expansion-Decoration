package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.forge.platform.Reg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

/**
 * PSL 方块/物品/方块实体类型注册（<b>双端</b>）。
 *
 * <p>客户端逻辑（面板包、覆盖重放）在 {@link PslClient} —— 本类<b>不能</b>出现任何
 * {@code net.minecraft.client.*} 的局部变量/字段访问：Forge 专用服务端加载本类时
 * （{@code PslObjects::register} 方法引用）会因为 distcleaner 拒绝客户端类而崩服。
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
         block = (PslBlock)Reg.block(ID, new PslBlock(Properties.of().mapColor(MapColor.METAL).strength(2.0F, 6.0F).noOcclusion().sound(SoundType.METAL)));
         Item item = (Item)Reg.item(ID, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(ID, PslBlockEntity::new, block);

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] psl could not be added to the Xiamen tab", var2);
         }

         PslNet.register();
         LteLog.LOGGER.info("[lte] xiamen psl: {}", ID);
      }
   }

   /**
    * 客户端注册：真正的实现在平台层的 {@link PslClient}（Forge 树 src/main/java，
    * 实现 {@code ClientInit}）。
    *
    * <p>为什么本类不能自己写这段：{@code PslObjects} 在服务端入口里被
    * {@code LteServerDecor} 的 {@code PslObjects::register} 方法引用，Forge 的
    * {@code RuntimeDistCleaner} 加载本类时会校验全部方法，方法体里只要出现
    * {@code ClientLevel} 的局部变量/字段访问，专用服务端就会抛
    * {@code Attempted to load class net/minecraft/client/multiplayer/ClientLevel
    * for invalid dist DEDICATED_SERVER}。这里只留一行转发，bytecode 里没有客户端类型。
    */
   public static void registerClient() {
      PslClient.install();
   }
}
