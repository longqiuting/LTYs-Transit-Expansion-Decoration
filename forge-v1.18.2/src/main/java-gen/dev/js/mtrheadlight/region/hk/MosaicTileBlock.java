package dev.js.mtrheadlight.region.hk;

import java.util.List;
import mtr.Items;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class MosaicTileBlock extends Block implements EntityBlock {
   public MosaicTileBlock(BlockBehaviour.Properties settings) {
      super(settings);
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new MosaicTileBlockEntity(pos, state);
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (!player.isHolding((Item)Items.BRUSH.get())) {
         return InteractionResult.PASS;
      } else if (world.isClientSide) {
         return InteractionResult.SUCCESS;
      } else {
         if (player instanceof ServerPlayer) {
            ServerPlayer serverPlayer = (ServerPlayer)player;
            MosaicNet.open(serverPlayer, pos);
         }

         return InteractionResult.SUCCESS;
      }
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
      super.setPlacedBy(world, pos, state, placer, stack);
      if (!world.isClientSide) {
         CompoundTag nbt = stack.getTag();
         if (nbt != null && nbt.contains("MosaicColors")) {
            int[] data = nbt.getIntArray("MosaicColors");
            if (data.length == 384) {
               BlockEntity indices = world.getBlockEntity(pos);
               if (indices instanceof MosaicTileBlockEntity) {
                  MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)indices;
                  int[] indicesLted = new int[data.length];

                  for(int i = 0; i < indicesLted.length; indicesLted[i] = i++) {
                  }

                  mosaic.apply(indicesLted, data);
               }

            }
         }
      }
   }

   public void appendHoverText(ItemStack stack, BlockGetter world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add((new TranslatableComponent("tooltip.mtrlte.hk_mosaic_tile")).withStyle(ChatFormatting.GRAY));
   }
}
