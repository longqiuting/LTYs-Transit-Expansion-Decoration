package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.pids.FuzhouDisplay;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;


import static dev.js.mtrheadlight.xiamen.CornerRenderer.*;

final class FuzhouPanels {
    private FuzhouPanels() {}

    static net.minecraft.util.Identifier map(FuzhouService.Line line,int count,boolean reverse,boolean station) {
        return FuzhouService.sign((station?"station/":"map/")+count+"_"+reverse+"_"+
                line.key(), () -> FuzhouDisplay.painter().panel(FuzhouDisplay.route(line),count,station,reverse,line.platform(),line.changes()));
    }

    static net.minecraft.util.Identifier apgMap(FuzhouService.Line line,int count,boolean reverse) {
        return FuzhouService.sign("apg/"+count+"_"+reverse+"_"+line.key(),
                () -> FuzhouDisplay.painter().apgPanel(FuzhouDisplay.route(line),count,reverse,line.platform(),line.changes()));
    }

    static net.minecraft.util.Identifier direction(FuzhouService.Line line,int count,boolean reverse,boolean low) {
        return FuzhouService.sign("direction/"+low+"_"+count+"_"+reverse+"_"+line.key(),
                () -> FuzhouDisplay.painter().direction(FuzhouDisplay.route(line),count,reverse,line.platform(),low));
    }

    static net.minecraft.util.Identifier apgStation(FuzhouService.Line line,int count) {
        String station=line.stop(0);
        return FuzhouService.sign("apg/station_"+count+"_"+Integer.toHexString(station.hashCode()),
                () -> FuzhouDisplay.painter().apgStation(station,count));
    }

    static void render(XiamenPsdBlocks.TileEntityXiamenPSDTop e, BlockState state,
                       MatrixStack m, VertexConsumerProvider out, int light) {
        var world=e.getWorld();
        if (world==null) return;
        BlockPos pos=e.getPos().down();
        var below=world.getBlockState(pos);
        var line=FuzhouService.at(world,pos);
        Direction f=state.get(Properties.HORIZONTAL_FACING);
        m.push();
        try {
            orient(m,f);
            float offset=state.get(BlockPSDTop.PERSISTENT)==BlockPSDTop.EnumPersistent.NONE?0:7.5f;
            boolean reverse=(XiamenRouteScope.arrowOf(state)&1)!=0;
            fasciaStripe(m,out,light,line.fasciaColor(),0,16,offset+1,6.08f,true,reverse);
            if (state.get(BlockPSDTop.PERSISTENT)==BlockPSDTop.EnumPersistent.BLANK || line.stops().size()<2) return;
            var family=XiamenObjects.set(XiamenLine.FZ);
            if (!below.isOf(family.door)) return;
            int l=below.get(IBlock.SIDE)==IBlock.EnumSide.LEFT?0:1;
            int count=2;
            var id=map(line,count,reverse,true);
            face(m,out,id,0xffffff,0,16,offset+2,offset+8.5f,6.125f,l/(float)count,(l+1f)/count,light);
        } finally { m.pop(); }
    }
}
