package dev.js.mtrheadlight.xiamen;

import mtr.MTRClient;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.block.IBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import static dev.js.mtrheadlight.xiamen.PsdQuads.*;

/** Telescopic leaves use two full-depth tracks ahead of the recessed end glass.
 * Use MTR's opening fraction and the original UV islands at independent physical depths. */
final class SlidingLeaf {
    private SlidingLeaf() {}
    private static final UvSet SPLIT=UvSet.box(8,16,2);
    private static final UvSet TOP=UvSet.box(16,8,1);
    private static final UvSet BOTTOM=new UvSet(
            new Uv(18/34f,1,1/27f,17/27f), new Uv(1/34f,17/34f,1/27f,17/27f),
            new Uv(0,1/34f,1/27f,17/27f), new Uv(17/34f,18/34f,1/27f,17/27f),
            new Uv(1/34f,17/34f,0,1/27f),new Uv(18/34f,1,26/27f,1));

    static void draw(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase e,BlockState state,
                     MatrixStack m,VertexConsumerProvider out,int light,int overlay,boolean low) {
        boolean left=state.get(IBlock.SIDE)==IBlock.EnumSide.LEFT;
        boolean upper=state.get(IBlock.HALF)==DoubleBlockHalf.UPPER;
        // getOpen advances interpolation. Only sample once for both sections.
        float travel=Math.min(1,Math.max(0,e.getOpen(MTRClient.getLastFrameDuration())))*(left?-16:16);
        String side=left?"left":"right",half=upper?"top_":"bottom_";
        m.push();
        try {
            CornerRenderer.orient(m,state.get(Properties.HORIZONTAL_FACING));
            m.scale(16,16,16); // PsdQuads accepts model pixels and divides by 16.
            if(low) {
                // Overlap the fixed stile only at the trailing edge. Keep the meeting edge
                // at the centre and clear the back print at z=1.92.
                leaf(m,out,light,overlay,"apg_door_"+half+side,travel-(left?.56f:0),16.56f,upper?7.98f:16,.82f,1.84f,upper?TOP:BOTTOM);
            } else {
                String stem="psd_door_end_"+half+side;
                leaf(m,out,light,overlay,stem+"_1_1",(left?8:0)+travel,8,16,0,2,SPLIT);
                leaf(m,out,light,overlay,stem+"_2_1",(left?0:8)+travel*.5f,8,16,2.025f,4.025f,SPLIT);
            }
        } finally { m.pop(); }
    }

    private static void leaf(MatrixStack m,VertexConsumerProvider out,int light,int overlay,String stem,
                             float x,float width,float height,float z,float end,UvSet uv) {
        var id=new Identifier(XiamenTextures.resolveActive("mtr:textures/block/"+stem+".png"));
        var consumer=out.getBuffer(RenderLayer.getEntityCutout(id));
        plate(m,consumer,consumer,x,x+width,0,height,z,end,uv,light,overlay);
    }
}
