package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.xiamen.StationStair;
import net.minecraft.block.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.math.Direction;
import java.util.List;
import static dev.js.mtrheadlight.railing.RailingWallBlock.FACING;

/** Only the fixed wall or glass section selected at placement enters the world. */
final class AutoRailing {
    private final List<RailingWallBlock> parts;
    AutoRailing(List<RailingWallBlock> parts){this.parts=List.copyOf(parts);}
    BlockState choose(ItemPlacementContext ctx){
        var flight=StationStair.flight(ctx,-1);
        var flat=parts.get(0).getPlacementState(ctx);
        var up=flight.up();
        if(up==null){
            var bend=StationStair.bend(ctx,s->s.isOf(parts.get(0)),false);
            if(bend==null)return flat;
            return parts.get(bend.inner()?7:9).getPlacementState(ctx).with(FACING,bend.inner()?bend.b():bend.a().getOpposite());
        }
        var edge=StationStair.edge(ctx,up,flat.get(FACING));
        var pos=ctx.getBlockPos();
        for(var near:new net.minecraft.util.math.BlockPos[]{pos.offset(up,-1).down(flight.mounted()?1:0),pos.offset(up).up(),pos.offset(up)}){
            var state=ctx.getWorld().getBlockState(near);
            int n=parts.indexOf(state.getBlock());
            if(n<0 || n>6)continue;
            var side=state.get(FACING);
            if(side.getAxis()!=up.getAxis() && (n==0 || (n%2==1?side.rotateYClockwise():side.rotateYCounterclockwise())==up)){
                edge=side;break;
            }
        }
        int index=2*flight.segment()-(up==edge.rotateYClockwise()?1:0);
        return parts.get(index).getPlacementState(ctx).with(FACING,edge);
    }
}
