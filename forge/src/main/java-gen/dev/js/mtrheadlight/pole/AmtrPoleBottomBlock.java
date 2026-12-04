package dev.js.mtrheadlight.pole;

import mtr.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class AmtrPoleBottomBlock extends BaseEntityBlock {
   public AmtrPoleBottomBlock(Properties settings) {
      super(settings);
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new AmtrPoleBottomBlockEntity(pos, state);
   }

   public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
      return type != PoleBlocks.bottomEntityType() ? null : (BlockEntityTicker<T>)(BlockEntityTicker<AmtrPoleBottomBlockEntity>)AmtrPoleBottomBlockEntity::tick;
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (!player.getItemInHand(hand).is((Item)Items.BRUSH.get())) {
         return InteractionResult.PASS;
      } else if (world.isClientSide) {
         return InteractionResult.SUCCESS;
      } else {
         BlockEntity serverPlayer = world.getBlockEntity(pos);
         if (serverPlayer instanceof AmtrPoleBottomBlockEntity) {
            AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)serverPlayer;
            if (player.isShiftKeyDown()) {
               pole.resetToStationColor();
            } else if (player instanceof ServerPlayer) {
               ServerPlayer serverPlayerLted = (ServerPlayer)player;
               PoleNet.sendOpen(serverPlayerLted, pos, pole);
            }

            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.SUCCESS;
         }
      }
   }

   public static int effectiveTint(@Nullable BlockGetter world, @Nullable BlockPos pos) {
      if (world != null && pos != null) {
         BlockEntity var3 = world.getBlockEntity(pos);
         if (var3 instanceof AmtrPoleBottomBlockEntity) {
            AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)var3;
            return pole.cacheOnlyColor();
         } else {
            return -1;
         }
      } else {
         return -1;
      }
   }

   public void playerDestroy(Level world, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
      if (!world.isClientSide && !player.isCreative() && blockEntity instanceof AmtrPoleBottomBlockEntity) {
         AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)blockEntity;
         ItemStack drop = new ItemStack(PoleBlocks.bottomItem());
         if (pole.isCustomMode()) {
            PoleItemData.write(drop, true, pole.customColor());
         }

         ItemEntity entity = new ItemEntity(world, (double)pos.getX() + 0.5D, (double)pos.getY() + 0.5D, (double)pos.getZ() + 0.5D, drop);
         entity.setDefaultPickUpDelay();
         world.addFreshEntity(entity);
      } else {
         super.playerDestroy(world, player, pos, state, blockEntity, tool);
      }
   }
}
