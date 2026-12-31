package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A single lower anchor serves both halves of each concourse display. */
final class ConcourseBlock extends XiamenMachineBlock implements BlockEntityProvider {
    final boolean exit;
    ConcourseBlock(AbstractBlock.Settings settings,boolean exit) {
        super(screenGlow(settings),exit?new double[]{0,16,0,1.65}:new double[]{1.87,14.13,3,14.34},
                exit?new double[]{0,16,0,1.65}:new double[]{1.87,14.13,3,10.01},
                exit?"tooltip.mtrlte.xiamen_exit_information":null);
        this.exit=exit;
        if(!exit)setCabinetProfile(false,1.87,14.13,3,10.78,10.78,10.78,11.38,9.97,14.34,14.34,10.2);
    }
    @Override public BlockEntity createBlockEntity(BlockPos pos,BlockState state) {
        return state.get(HALF)==DoubleBlockHalf.LOWER?new ConcourseEntity(pos,state):null;
    }
    @Override public ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if(hand!=Hand.MAIN_HAND)return ActionResult.PASS;
        if(player instanceof ServerPlayerEntity serverPlayer)ConcourseNet.open(serverPlayer,lowerPos(state,pos));
        return ActionResult.SUCCESS;
    }
}
