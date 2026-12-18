package dev.js.mtrheadlight.xiamen.esb;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.BlockHitResult;
import dev.js.mtrheadlight.forge.platform.Reg;

public class XiamenEmergencyHotlineBlock extends XiamenEmergencyButton {
   public static final ResourceLocation DIAL_ID = new ResourceLocation("mtrlte", "hotline_dial");
   public static SoundEvent DIAL;
   private static boolean soundRegistered;

   public static void registerSound() {
      if (!soundRegistered) {
         soundRegistered = true;
         DIAL = (SoundEvent)Reg.sound(DIAL_ID);
      }
   }

   public static SoundEvent dial() {
      return DIAL != null ? DIAL : (SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value();
   }

   public XiamenEmergencyHotlineBlock(Properties settings) {
      super(settings);
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else if (world.isClientSide) {
         return InteractionResult.SUCCESS;
      } else {
         if (world instanceof ServerLevel) {
            ServerLevel serverWorld = (ServerLevel)world;
            serverWorld.playSound((Player)null, pos, dial(), SoundSource.BLOCKS, 1.0F, 1.0F);
         }

         return InteractionResult.SUCCESS;
      }
   }

   public void playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
   }
}
