package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.machine.FareService;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** The slot and the bilingual wall plaque are placed and removed as one assembly. */
public final class XiamenRecyclingBlock extends XiamenMachineBlock {
    private static final double[] BODY = {3, 13, 1, 11};
    private static final double[] SIGN = {.5, 15.5, 0, .48};

    public XiamenRecyclingBlock(AbstractBlock.Settings settings) {
        super(settings, BODY, SIGN, "fare.mtrlte.reject");
        setLowerChamfer(BODY, 2);
        setUpperBounds(SIGN, 3, 12);
    }
    /** The standalone bin occupies only the bottom cell and uses the same server-side ticket check. */
    public static final class Plain extends net.minecraft.block.HorizontalFacingBlock {
        Plain(AbstractBlock.Settings settings,XiamenRecyclingBlock source){super(settings.nonOpaque());shapeSource=source;}
        @Override protected void appendProperties(net.minecraft.state.StateManager.Builder<net.minecraft.block.Block,BlockState> b){b.add(FACING);}
        @Override public BlockState getPlacementState(net.minecraft.item.ItemPlacementContext ctx){return getDefaultState().with(FACING,ctx.getHorizontalPlayerFacing().getOpposite());}
        @Override public net.minecraft.util.shape.VoxelShape getOutlineShape(BlockState s,net.minecraft.world.BlockView w,BlockPos p,net.minecraft.block.ShapeContext ctx){
            return shapeSource.getOutlineShape(shapeSource.getDefaultState().with(FACING,s.get(FACING)).with(XiamenMachineBlock.HALF,net.minecraft.block.enums.DoubleBlockHalf.LOWER),w,p,ctx);
        }
        private final XiamenRecyclingBlock shapeSource;
        @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
            if(hand!=Hand.MAIN_HAND)return ActionResult.PASS;
            if(player instanceof ServerPlayerEntity server)FareService.open(server,p);
            return ActionResult.SUCCESS;
        }
    }
    @Override public ActionResult onUse(BlockState state, World world, BlockPos pos,
                                         PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity serverPlayer) FareService.open(serverPlayer, lowerPos(state, pos));
        return ActionResult.SUCCESS;
    }
}
