package dev.js.mtrheadlight.railing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RopeFenceBlock extends Block implements EntityBlock {
   public static final IntegerProperty ROTATION = IntegerProperty.create("rotation", 0, 7);
   public static final double CONNECTOR_Y = 17.3D;
   private static final double[][] CONNECTOR_CENTERS = new double[][]{{6.8D, 8.0D}, {8.0D, 6.8D}, {8.0D, 9.2D}, {9.2D, 8.0D}};
   private static final VoxelShape SHAPE = Block.box(6.5D, 0.0D, 6.5D, 9.5D, 16.0D, 9.5D);
   private static final VoxelShape COLLISION_SHAPE = Block.box(6.5D, 0.0D, 6.5D, 9.5D, 24.0D, 9.5D);
   private static final Map<UUID, RopeFenceBlock.Selection> SELECTED = new HashMap();
   private static final Map<UUID, RopeFenceBlock.Selection> UNBIND_SELECTED = new HashMap();

   public RopeFenceBlock() {
      super(Properties.of().mapColor(MapColor.METAL).strength(1.0F).sound(SoundType.METAL).noOcclusion());
      this.registerDefaultState((BlockState)this.defaultBlockState().setValue(ROTATION, 0));
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{ROTATION});
   }

   public BlockState getStateForPlacement(BlockPlaceContext ctx) {
      int rotation = Math.floorMod(Math.round(ctx.getRotation() / 45.0F), 8);
      return (BlockState)this.defaultBlockState().setValue(ROTATION, rotation);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return SHAPE;
   }

   public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return COLLISION_SHAPE;
   }

   public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
      return Shapes.empty();
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new RopeFenceBlockEntity(pos, state == null ? this.defaultBlockState() : state);
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else if (world.isClientSide) {
         return InteractionResult.SUCCESS;
      } else if (player.isShiftKeyDown()) {
         if (player instanceof ServerPlayer) {
            ServerPlayer serverPlayer = (ServerPlayer)player;
            RopeFenceNet.open(serverPlayer);
         }

         return InteractionResult.SUCCESS;
      } else {
         UUID id = player.getUUID();
         ResourceKey<Level> dimension = world.dimension();
         RopeFenceBlock.Selection selected = (RopeFenceBlock.Selection)SELECTED.get(id);
         if (selected != null && selected.dimension().equals(dimension) && selected.pos().equals(pos)) {
            SELECTED.remove(id);
            player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.cancelled"), true);
            return InteractionResult.SUCCESS;
         } else {
            if (selected != null && selected.dimension().equals(dimension) && world.getBlockState(selected.pos()).is(this)) {
               BlockEntity snapshot = world.getBlockEntity(selected.pos());
               if (snapshot instanceof RopeFenceBlockEntity) {
                  RopeFenceBlockEntity peer = (RopeFenceBlockEntity)snapshot;
                  snapshot = world.getBlockEntity(pos);
                  if (snapshot instanceof RopeFenceBlockEntity) {
                     RopeFenceBlockEntity self = (RopeFenceBlockEntity)snapshot;
                     SELECTED.remove(id);
                     if (self.hasLink(selected.pos())) {
                        self.removeLink(selected.pos());
                        peer.removeLink(pos);
                     }

                     RopeConfig var10000;
                     if (player instanceof ServerPlayer) {
                        ServerPlayer serverPlayer = (ServerPlayer)player;
                        var10000 = RopeConfigState.get(serverPlayer.getServer()).get(serverPlayer.getUUID());
                     } else {
                        var10000 = new RopeConfig();
                     }

                     RopeConfig snapshotLted = var10000;
                     self.addLink(selected.pos(), snapshotLted);
                     peer.addLink(pos, snapshotLted);
                     self.markLinksChanged();
                     peer.markLinksChanged();
                     player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.linked"), true);
                     return InteractionResult.SUCCESS;
                  }
               }
            }

            SELECTED.put(id, new RopeFenceBlock.Selection(dimension, pos.immutable()));
            player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.selected"), true);
            return InteractionResult.SUCCESS;
         }
      }
   }

   public static void handleUnbindClick(ServerPlayer player, Level world, BlockPos pos) {
      if (player != null && world != null && pos != null) {
         UUID id = player.getUUID();
         ResourceKey<Level> dimension = world.dimension();
         RopeFenceBlock.Selection selected = (RopeFenceBlock.Selection)UNBIND_SELECTED.get(id);
         if (selected != null && selected.dimension().equals(dimension) && selected.pos().equals(pos)) {
            UNBIND_SELECTED.remove(id);
            player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.unbind_cancelled"), true);
         } else {
            if (selected != null && selected.dimension().equals(dimension) && world.getBlockState(selected.pos()).getBlock() instanceof RopeFenceBlock) {
               BlockEntity var8 = world.getBlockEntity(pos);
               if (var8 instanceof RopeFenceBlockEntity) {
                  RopeFenceBlockEntity self = (RopeFenceBlockEntity)var8;
                  var8 = world.getBlockEntity(selected.pos());
                  if (var8 instanceof RopeFenceBlockEntity) {
                     RopeFenceBlockEntity peer = (RopeFenceBlockEntity)var8;
                     UNBIND_SELECTED.remove(id);
                     if (self.hasLink(selected.pos()) && peer.hasLink(pos)) {
                        self.removeLink(selected.pos());
                        peer.removeLink(pos);
                        self.markLinksChanged();
                        peer.markLinksChanged();
                        player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.unbind_done"), true);
                        return;
                     }

                     player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.unbind_not_linked"), true);
                     return;
                  }
               }
            }

            UNBIND_SELECTED.put(id, new RopeFenceBlock.Selection(dimension, pos.immutable()));
            player.displayClientMessage(Component.translatable("message.mtrlte.rope_fence.unbind_selected"), true);
         }
      }
   }

   public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean moved) {
      if (!state.is(newState.getBlock()) && !world.isClientSide) {
         RopeSegmentManager.onNodeRemoved(world, pos);
         BlockEntity var7 = world.getBlockEntity(pos);
         if (var7 instanceof RopeFenceBlockEntity) {
            RopeFenceBlockEntity self = (RopeFenceBlockEntity)var7;
            self.unlinkAll(world);
         }
      }

      super.onRemove(state, world, pos, newState, moved);
   }

   public static int rotationOf(BlockState state) {
      return state.hasProperty(ROTATION) ? state.getValue(ROTATION) : 0;
   }

   public static Vec3 connectorPoint(BlockPos pos, int rotation, int index) {
      double[] center = CONNECTOR_CENTERS[index & 3];
      double dx = center[0] - 8.0D;
      double dz = center[1] - 8.0D;
      double angle = Math.toRadians((double)(rotation & 7) * 45.0D);
      double cos = Math.cos(angle);
      double sin = Math.sin(angle);
      double rx = dx * cos - dz * sin;
      double rz = dx * sin + dz * cos;
      return new Vec3((double)pos.getX() + (8.0D + rx) / 16.0D, (double)pos.getY() + 1.08125D, (double)pos.getZ() + (8.0D + rz) / 16.0D);
   }

   public static int[] shortestPair(BlockPos a, int rotationA, BlockPos b, int rotationB) {
      int bestA = 0;
      int bestB = 0;
      double best = Double.MAX_VALUE;

      for(int i = 0; i < 4; ++i) {
         Vec3 pa = connectorPoint(a, rotationA, i);

         for(int j = 0; j < 4; ++j) {
            double distance = pa.distanceToSqr(connectorPoint(b, rotationB, j));
            if (distance < best) {
               best = distance;
               bestA = i;
               bestB = j;
            }
         }
      }

      return new int[]{bestA, bestB};
   }

   private static record Selection(ResourceKey<Level> dimension, BlockPos pos) {
   }
}
