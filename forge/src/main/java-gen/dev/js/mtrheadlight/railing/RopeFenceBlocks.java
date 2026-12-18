package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.forge.platform.ServerEvents;

public final class RopeFenceBlocks {
   public static final String NAMESPACE = "mtrlte";
   public static final String ID = "rope_fence";
   public static final String SEGMENT_ID = "rope_segment";
   public static final ResourceLocation IDENTIFIER = new ResourceLocation("mtrlte", "rope_fence");
   public static final ResourceLocation SEGMENT_IDENTIFIER = new ResourceLocation("mtrlte", "rope_segment");
   private static RopeFenceBlock block;
   private static Item item;
   private static BlockEntityType<RopeFenceBlockEntity> entityType;
   private static RopeSegmentBlock segmentBlock;
   private static BlockEntityType<RopeSegmentBlockEntity> segmentEntityType;
   private static boolean registered;

   private RopeFenceBlocks() {
   }

   public static RopeFenceBlock block() {
      return block;
   }

   public static Item item() {
      return item;
   }

   public static BlockEntityType<RopeFenceBlockEntity> entityType() {
      return entityType;
   }

   public static RopeSegmentBlock segmentBlock() {
      return segmentBlock;
   }

   public static BlockEntityType<RopeSegmentBlockEntity> segmentEntityType() {
      return segmentEntityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            ServerEvents.serverTick((server) -> RopeSegmentManager.tick());
         } catch (Throwable var5) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the segment tick hook", var5);
         }

         try {
            ServerEvents.chunkLoad(RopeSegmentManager::onChunkLoad);
            ServerEvents.serverStopped((server) -> RopeSegmentManager.clearAll());
         } catch (Throwable var4) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the chunk load hook", var4);
         }

         try {
            ServerEvents.blockBreak((world, player, pos, state, entity) -> !(state.getBlock() instanceof RopeSegmentBlock));
         } catch (Throwable var3) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the segment break guard", var3);
         }

         block = (RopeFenceBlock)Reg.block(IDENTIFIER, new RopeFenceBlock());
         item = (Item)Reg.item(IDENTIFIER, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(IDENTIFIER, RopeFenceBlockEntity::new, new Block[]{block});
         segmentBlock = (RopeSegmentBlock)Reg.block(SEGMENT_IDENTIFIER, new RopeSegmentBlock());
         segmentEntityType = (BlockEntityType)Reg.blockEntityType(SEGMENT_IDENTIFIER, RopeSegmentBlockEntity::new, new Block[]{segmentBlock});

         try {
            Reg.tabEntries(XiamenObjects.GENERIC_DECOR_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] rope fence: could not add the creative tab entry", var2);
         }

         try {
            RopeFenceNet.register();
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the config channel", var1);
         }

         LteLog.LOGGER.info("[lte] rope fence: block={} be={} segment={} (8 rotations, 45\u00b0 steps)", new Object[]{IDENTIFIER, IDENTIFIER, SEGMENT_IDENTIFIER});
      }
   }
}
