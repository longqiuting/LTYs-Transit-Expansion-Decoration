package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;
import mtr.block.BlockPlatform;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import static dev.js.mtrheadlight.xiamen.CornerRenderer.*;

/** Stationary housings in the local model frame. The lens alone is emissive. */
final class DoorIndicator {
    private DoorIndicator() {}
    private static final Identifier LENS=new Identifier("mtrlte","textures/entity/psd/door_lens.png");

    // Fixed sill, independent of the flashing fascia. One texture, three quads per lower leaf.
    private static final Identifier SILL=new Identifier("mtrlte","textures/entity/psd/xm_sill.png");
    private static final PsdQuads.Uv DARK=new PsdQuads.Uv(0,1,0,.125f);
    private static final PsdQuads.Uv BLUE=new PsdQuads.Uv(0,1,.125f,.25f);
    private static final PsdQuads.Uv TREAD=new PsdQuads.Uv(0,1,.25f,.875f);
    private static final PsdQuads.Uv LIP=new PsdQuads.Uv(0,1,.875f,1);

    private static void sill(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase door, BlockState state,
                             MatrixStack m, VertexConsumerProvider out, int light) {
        var support=door.getWorld().getBlockState(door.getPos().down());
        if (!(support.getBlock() instanceof BlockPlatform)) return;
        // getOpenValue also includes PSL commands. getOpen would advance the leaf a second time.
        boolean on=door.getOpenValue()>0;
        var v=out.getBuffer(RenderLayer.getEntityCutout(SILL));
        m.push();
        try {
            orient(m,state.get(Properties.HORIZONTAL_FACING));
            if (RailHeight.bottom(support)) m.translate(0,-8,0);
            m.scale(16,16,16); // PsdQuads converts model units to blocks itself.
            int overlay=OverlayTexture.DEFAULT_UV;
            PsdQuads.quadY(m,v,.065f,0,16,-.54f,-.04f,on?BLUE:DARK,true,
                    on?LightmapTextureManager.MAX_LIGHT_COORDINATE:light,overlay);
            PsdQuads.quadY(m,v,.065f,0,16,-.04f,2.46f,TREAD,true,light,overlay);
            PsdQuads.quadZ(m,v,0,16,-.12f,.065f,-.54f,LIP,false,light,overlay);
        } finally { m.pop(); }
    }

    static void sliding(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase e,BlockState state,XiamenLine line,
                        String color,MatrixStack m,VertexConsumerProvider out,int light,boolean low) {
        var world=e.getWorld();
        if(world==null) return;
        if(state.get(IBlock.HALF)==DoubleBlockHalf.LOWER) {
            if (line.brand.equals("xiamen")) sill(e,state,m,out,light);
            return;
        }
        var pos=e.getPos();
        var facing=state.get(Properties.HORIZONTAL_FACING);
        var right=facing.rotateYClockwise();
        boolean left=state.get(IBlock.SIDE)==IBlock.EnumSide.LEFT;
        int value=e.getOpenValue();
        boolean flankFlat=false;
        if(low) {
            var flank=world.getBlockState(pos.offset(right,left?-1:1));
            if(!(flank.getBlock() instanceof mtr.block.BlockAPGGlass || flank.getBlock() instanceof mtr.block.BlockAPGGlassEnd)
                    || flank.get(Properties.HORIZONTAL_FACING)!=facing || flank.get(IBlock.HALF)!=DoubleBlockHalf.UPPER) return;
            flankFlat=flank.getBlock() instanceof XiamenPsdBlocks.LineAware profile && profile.line()==XiamenLine.FZ;
        } else {
            var otherPos=pos.offset(right,left?1:-1);
            var other=world.getBlockState(otherPos);
            if(other.isOf(state.getBlock()) && other.get(Properties.HORIZONTAL_FACING)==facing
                    && other.get(IBlock.HALF)==DoubleBlockHalf.UPPER && other.get(IBlock.SIDE)!=state.get(IBlock.SIDE)) {
                if(!left) return;
                if(world.getBlockEntity(otherPos) instanceof BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase pair)
                    value=Math.max(value,pair.getOpenValue());
            }
        }
        boolean on=value>=32 || value>0 && (System.currentTimeMillis()/500L&1)==0;
        m.push();
        try {
            orient(m,facing);
            if(low) {
                cap(m,out,light,line,color,on,left,flankFlat);
            } else {
                var top=world.getBlockState(pos.up());
                float y=top.contains(BlockPSDTop.PERSISTENT) && top.get(BlockPSDTop.PERSISTENT)!=BlockPSDTop.EnumPersistent.NONE?23.5f:16;
                m.translate(left?16:0,y,6);
                fascia(m,out,light,line,color,on,state.isOf(XiamenObjects.shenzhenLcd));
            }
        } finally { m.pop(); }
    }

    // End lenses wrap the last part of the fixed rail. Profile coordinates are (depth, height)
    // in sixteenths. A small skin clearance prevents flicker on the brushed-metal surfaces.
    private static final float[][] FLAT={{1.62f,8.205f},{4.27f,8.205f},{4.27f,8.84f},{4.08f,8.99f},{1.8f,8.99f},{1.62f,8.84f}};
    private static final float[][] SLOPE={{.975f,8.015f},{4.025f,8.015f},{4.025f,9.025f},{3,9.025f},{.975f,8.19f}};

    private static void cap(MatrixStack m,VertexConsumerProvider out,int light,XiamenLine line,String color,
                            boolean on,boolean left,boolean flat) {
        float[][] profile=flat?FLAT:SLOPE;
        int rgb=tint(line,color,on), lit=on?LightmapTextureManager.MAX_LIGHT_COORDINATE:light;
        float edge=left?.025f:15.975f;
        float inner=edge+(left?-1:1)*(flat?.93f:.8f);
        // The only part past the glass boundary is the thin end face, above the 8-unit moving leaf.
        var v=out.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
        for(int i=0;i<profile.length;i++) {
            float[] a=profile[i], b=profile[(i+1)%profile.length];
            float dz=b[0]-a[0], dy=b[1]-a[1], len=(float)Math.sqrt(dz*dz+dy*dy);
            // Perimeter, including the slanted track-side surface.
            vertex(m,v,edge,a,rgb,lit,0,-dz/len,dy/len);
            vertex(m,v,inner,a,rgb,lit,0,-dz/len,dy/len);
            vertex(m,v,inner,b,rgb,lit,0,-dz/len,dy/len);
            vertex(m,v,edge,b,rgb,lit,0,-dz/len,dy/len);
        }
        // Triangulate each convex end using degenerate quads for the entity render layer.
        for(int side=0;side<2;side++) {
            float x=side==0?edge:inner, nx=(side==0)==left?1:-1;
            for(int i=1;i<profile.length-1;i++) {
                vertex(m,v,x,profile[0],rgb,lit,nx,0,0);
                vertex(m,v,x,profile[i],rgb,lit,nx,0,0);
                vertex(m,v,x,profile[i+1],rgb,lit,nx,0,0);
                vertex(m,v,x,profile[0],rgb,lit,nx,0,0);
            }
        }
        float z=profile[1][0]+.012f;
        face(m,out,LENS,rgb,Math.min(inner,edge),Math.max(inner,edge),profile[1][1],profile[2][1],z,0,1,lit);
    }

    private static void vertex(MatrixStack m,VertexConsumer v,float x,float[] p,int rgb,int light,float nx,float ny,float nz) {
        v.vertex(m.peek().getPositionMatrix(),x,p[1],p[0]).color(rgb>>16&255,rgb>>8&255,rgb&255,255)
                .texture(.5f,.5f).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(m.peek().getNormalMatrix(),nx,ny,nz).next();
    }

    static void fascia(MatrixStack m,VertexConsumerProvider out,int light,XiamenLine line,String color,boolean on,boolean lcd) {
        boolean fz=line==XiamenLine.FZ,sz=line==XiamenLine.SZ;
        float half=fz?1.78f:sz?1.42f:1.58f;
        float bottom=lcd?.94f:fz?1.29f:sz?1.73f:1.54f;
        float height=lcd?.56f:fz?1.02f:sz?.86f:.72f;
        int lit=on?LightmapTextureManager.MAX_LIGHT_COORDINATE:light;
        int rgb=tint(line,color,on);
        bar(m,out,light,-half,half,bottom,bottom+height,-.025f,.19f,sz?0x545657:0xa6a7a6);
        float span=half-(fz?.32f:.15f), y=bottom+.09f, end=bottom+height-.09f;
        bar(m,out,lit,-span,span,y,end,.19f,.33f,rgb);
        face(m,out,LENS,rgb,-span,span,y,end,.345f,0,1,lit);
    }

    private static int tint(XiamenLine line,String color,boolean on) {
        if (!on && line.brand.equals("xiamen")) return 0xffffff;
        return switch(color) {
            case "green" -> on?0x69ff90:0x78978a;
            case "blue" -> on?0x55beff:0x597593;
            case "red" -> on?0xff5937:0x9a4036;
            default -> on?0xffb52c:0xc46124;
        };
    }
}
