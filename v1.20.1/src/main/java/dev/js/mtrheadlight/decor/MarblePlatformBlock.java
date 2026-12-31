// 大理石站台 —— 直接继承 MTR 的站台方块，四个朝向 / 门型 / 箭头全部沿用 MTR 那一套。
package dev.js.mtrheadlight.decor;

import mtr.block.BlockPlatform;
import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** Keep MTR platform identity, door detection, facing and boarding marks for both finishes. */
public class MarblePlatformBlock extends BlockPlatform {

    // BRT uses its own recessed collision profile. The original marble platform keeps MTR's full shape.
    final boolean brt;
    public MarblePlatformBlock(final AbstractBlock.Settings settings) { this(settings,false); }
    MarblePlatformBlock(AbstractBlock.Settings settings,boolean brt) {
        super(settings,false);
        this.brt=brt;
    }
    private static final VoxelShape[][] CURB=new VoxelShape[SlabType.values().length][4];
    static {
        for(var type:SlabType.values()) {
            double low=type==SlabType.TOP?8:0,top=type==SlabType.BOTTOM?8:16;
            for(int i=0;i<4;i++)CURB[type.ordinal()][i]=VoxelShapes.union(
                    edge(i,low,top,1.5),edge(i,top-2.5,top,1.13),edge(i,top-2.33,top-.06,.42),
                    edge(i,top-2.14,top-1.78,.25),edge(i,top-.61,top-.25,.25));
        }
    }
    private static VoxelShape edge(int i,double y,double h,double gap){
        return switch(i){
            case 0 -> Block.createCuboidShape(0,y,0,16,h,16-gap);
            case 1 -> Block.createCuboidShape(gap,y,0,16,h,16);
            case 2 -> Block.createCuboidShape(0,y,gap,16,h,16);
            default -> Block.createCuboidShape(0,y,0,16-gap,h,16);
        };
    }
    protected static VoxelShape curbShape(BlockState state,SlabType type){
        return CURB[type.ordinal()][state.get(Properties.HORIZONTAL_FACING).getHorizontal()];
    }
    @Override public VoxelShape getOutlineShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context){
        return brt?curbShape(state,SlabType.DOUBLE):super.getOutlineShape(state,world,pos,context);
    }
}
