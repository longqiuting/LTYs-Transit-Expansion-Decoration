package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import java.util.ArrayList;
import java.util.List;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.forge.platform.Ticks;

public final class PslObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "xiamen_psl");
   private static boolean registered;
   private static boolean clientRegistered;
   private static PslBlock block;
   private static BlockEntityType<PslBlockEntity> entityType;
   private static int clientReapply;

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

   public static void registerClient() {
      try {
         Ticks.client((client) -> {
            if (client.level != null && ++clientReapply % 10 == 0) {
               PslDoorOverride.entries(client.level).forEach((key, open) -> {
                  BlockPos pos = BlockPos.of(key);
                  PslAdapters.apply(client.level, pos, open);
                  PslAdapters.applyMetropolis(client.level, pos, open);
               });
            }
         });
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] psl client reapply unavailable", var3);
      }

      try {
         Net.registerClient(PslNet.CHANNEL_DOORS, (client, buf) -> {
            int count = buf.readVarInt();
            List<BlockPos> positions = new ArrayList();
            List<Boolean> states = new ArrayList();

            for(int i = 0; i < count; ++i) {
               positions.add(buf.readBlockPos());
               states.add(buf.readBoolean());
            }

            client.execute(() -> {
               ClientLevel world = Minecraft.getInstance().level;
               if (world != null) {
                  PslDoorOverride.clearOverrides(world);

                  for(int i = 0; i < positions.size(); ++i) {
                     PslDoorOverride.put(world, (BlockPos)positions.get(i), states.get(i));
                     PslAdapters.apply(world, (BlockPos)positions.get(i), states.get(i));
                  }

               }
            });
         });
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] psl door override channel unavailable", var2);
      }

      if (!clientRegistered) {
         clientRegistered = true;

         try {
            Net.registerClient(PslNet.CHANNEL_OPEN, (client, buf) -> {
               BlockPos pos = buf.readBlockPos();
               boolean isolated = buf.readBoolean();
               long platformId = buf.readLong();
               boolean desiredOpen = buf.readBoolean();
               int count = buf.readVarInt();
               long[] ids = new long[count];
               String[] names = new String[count];

               for(int i = 0; i < count; ++i) {
                  ids[i] = buf.readLong();
                  names[i] = buf.readUtf(96);
               }

               client.execute(() -> Minecraft.getInstance().setScreen(new PslScreen(pos, isolated, platformId, desiredOpen, ids, names)));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] psl panel unavailable on the client", var1);
         }

      }
   }
}
