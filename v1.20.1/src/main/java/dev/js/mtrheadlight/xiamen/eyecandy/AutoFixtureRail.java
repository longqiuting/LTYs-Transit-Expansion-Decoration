package dev.js.mtrheadlight.xiamen.eyecandy;

import net.minecraft.block.BlockState;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.math.Direction;
import static dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlock.FACING;

final class AutoFixtureRail {
    private final EyecandyBlock[] parts;
    AutoFixtureRail(EyecandyBlock[] parts){this.parts=parts;}
    private boolean glass(BlockState s, Direction.Axis axis) {
        return s.getBlock() instanceof EyecandyBlock b && b.entry().key().startsWith("xiamen_brt_railing_")
                && s.get(FACING).getAxis()==axis;
    }
    BlockState choose(ItemPlacementContext ctx) {
        var w=ctx.getWorld();var pos=ctx.getBlockPos();var s=parts[0].getPlacementState(ctx);
        Direction f=s.get(FACING),left=f.rotateYClockwise();
        boolean l=glass(w.getBlockState(pos.offset(left)),f.getAxis());
        boolean r=glass(w.getBlockState(pos.offset(left.getOpposite())),f.getAxis());
        for(Direction a:Direction.Type.HORIZONTAL){
            Direction b=a.rotateYClockwise();var first=w.getBlockState(pos.offset(a));var second=w.getBlockState(pos.offset(b));
            if(glass(first,b.getAxis()) && glass(second,a.getAxis()) && first.get(FACING)==b && second.get(FACING)==a
                    && dev.js.mtrheadlight.decor.RailHeight.low(first)==dev.js.mtrheadlight.decor.RailHeight.low(s)
                    && dev.js.mtrheadlight.decor.RailHeight.low(second)==dev.js.mtrheadlight.decor.RailHeight.low(s))
                return parts[3].getPlacementState(ctx).with(FACING,a);
        }
        return parts[l==r?0:l?2:1].getPlacementState(ctx);
    }
}
