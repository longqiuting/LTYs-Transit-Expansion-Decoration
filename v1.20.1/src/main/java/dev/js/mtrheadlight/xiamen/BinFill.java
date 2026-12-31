package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Share MTR's 0..15 block property without retaining the discarded item or its NBT. */
public interface BinFill {
    IntProperty FILLED=mtr.block.BlockRubbishBin.FILLED;
    static ActionResult deposit(BlockState state,World world,BlockPos pos,PlayerEntity player,Hand hand){
        if(hand!=Hand.MAIN_HAND || player.isSpectator() || !player.canModifyBlocks() || !world.canPlayerModifyAt(player,pos))return ActionResult.PASS;
        var stack=player.getStackInHand(hand);
        if(stack.isEmpty())return ActionResult.PASS;
        int level=state.get(FILLED);
        boolean clear=stack.isOf(mtr.Items.BRUSH.get());
        if(!world.isClient && (clear || level<15) && world.setBlockState(pos,state.with(FILLED,clear?0:level+1)) && !clear && !player.isCreative())stack.decrement(1);
        return ActionResult.success(world.isClient);
    }
    static void decay(BlockState state,World world,BlockPos pos){
        int n=state.get(FILLED);if(n>0)world.setBlockState(pos,state.with(FILLED,n-1));
    }
}
