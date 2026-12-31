package dev.js.mtrheadlight.xiamen;

import mtr.block.IBlock;
import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.BlockPSDTop;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;

/** Local coordinates are sixteenths of a block, facing north, platform at +Z. */
final class CornerRenderer implements BlockEntityRenderer<CornerGlass> {
    private static final Identifier XM_LEAN=art("xm_lean"), SZ_LEAN=art("sz_lean");
    static final Identifier WHITE = new Identifier("mtrlte","textures/block/white.png");
    private static final Identifier BRUSHED = new Identifier("mtrlte","textures/block/psd_brushed.png");
    private static final Identifier BAND=art("band"), LOGO=art("logo"), STRIPE=art("stripe"),
            APG_BAND=art("apg_band"), APG_LOGO=art("apg_logo"), SZ=art("sz");
    // Use the very same keyed glass sprite, including line 2's paired diagonal markings.
    private static final java.util.EnumMap<XiamenLine,Identifier> GLASS = new java.util.EnumMap<>(XiamenLine.class);
    static {
        for (var line : XiamenLine.values()) if (line.brand.equals("xiamen"))
            GLASS.put(line,new Identifier("mtrlte","textures/block/psd_glass_top_1"+line.suffix+".png"));
    }
    static final Identifier[] LABELS={art("up_tail"), art("ends"), art("heads"), art("down_head")};
    // Upper half, centred 2.875 units above the mid-rail (DoorPrints y=242).
    private static final float BAND_BOTTOM=.275f, BAND_TOP=5.475f;
    private static final int FRAME=0x212529, METAL=0xbfc4c6;
    private static Identifier art(String name) {
        return new Identifier("mtrlte","textures/entity/psd/corner_"+name+".png");
    }

    @Override public boolean rendersOutsideBoundingBox(CornerGlass e) { return true; }

    @Override public void render(CornerGlass e,float delta,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        var world=e.getWorld();
        if(world==null || e.isRemoved()) return;
        BlockState s=world.getBlockState(e.getPos());
        if (s.getBlock() instanceof BrtEnd gate) {
            if(s.get(ReturnWall.PART)==0) BrtRenderer.end(world,e.getPos(),gate,s.get(Properties.HORIZONTAL_FACING),
                    90-e.swingAngle(s.get(CornerGlass.OPEN),world.getTime()+(double)delta),m,out,light,overlay);
            return;
        }
        if (s.getBlock() instanceof ReturnWall wall) {
            int part=s.get(ReturnWall.PART);
            if(s.getBlock() instanceof ManualGate gate && part!=2) {
                if (part==1 || gate instanceof EscapeDoor d && d.center(s)) return;
                var upper=e.getPos().up();
                if(!gate.sameColumn(s,world.getBlockState(upper),1)) return;
                m.push();
                try {
                    orient(m,s.get(Properties.HORIZONTAL_FACING));
                    float angle=90-e.swingAngle(s.get(CornerGlass.OPEN),world.getTime()+(double)delta);
                    straightLeaf(m,out,light,WorldRenderer.getLightmapCoordinates(world,upper),gate.line,
                            gate.low && gate instanceof StandaloneEnd ? FuzhouService.at(world,upper).fasciaColor()
                                    : colour(gate.line,world,upper),gate,angle,e);
                } finally { m.pop(); }
                return;
            }
            if(part==0 || (part==1 && wall.low)) return;
            if (s.getBlock() instanceof EscapeDoor) {
                panelHeader(e,s,m,out,light);
                return;
            }
            var line=wall.line;
            int tint=part==1 ? colour(line,world,e.getPos()) : FuzhouService.at(world,e.getPos().down()).fasciaColor();
            m.push();
            try {
                orient(m,s.get(Properties.HORIZONTAL_FACING));
                if (part==1) band(m,out,light,line,tint,.82f,15.18f,1);
                else {
                    float y=s.get(ReturnWall.RAISED)?8.5f:1;
                    fasciaStripe(m,out,light,tint,0,16,y,4.04f,line==XiamenLine.FZ,false);
                    if (s.getBlock() instanceof StandaloneEnd) {
                        boolean open=s.get(CornerGlass.OPEN);
                        face(m,out,LABELS[s.get(StandaloneEnd.LABEL)],0xffffff,2,14,y+2.5f,y+5.5f,4.04f,0,1,light);
                        m.translate(8,y-1,4);
                        DoorIndicator.fascia(m,out,light,line,XiamenDoorLights.colorFor(s.getBlock(),e.getPos()),open,false);
                    }
                }
            } finally { m.pop(); }
            return;
        }
        boolean low=s.getBlock() instanceof XiamenPsdBlocks.ApgEnd;
        boolean end=low || s.getBlock() instanceof XiamenPsdBlocks.GlassEnd;
        if(!end && !(s.getBlock() instanceof CornerGlass.Fixed)) return;
        boolean upper=s.get(IBlock.HALF)==DoubleBlockHalf.UPPER;
        if(!end && !upper) return;
        XiamenLine line=XiamenObjects.lineOf(s.getBlock());
        if (upper && line!=XiamenLine.FZ) {
            if(!end) warning(e,s,line,m,out,light);
            return;
        }
        var upperPos=upper?e.getPos():e.getPos().up();
        int color=colour(line,world,upperPos);
        m.push();
        try {
            orient(m,s.get(Properties.HORIZONTAL_FACING));
            boolean recessed=CornerGlass.recessed(s);
            if(upper && low) {
                fuzhouGlass(m,out,light,color,-1,-1,true);
                XiamenApgGlassRenderer.enamel(m,out,light,color);
                if(s.get(XiamenPsdBlocks.SINGLE_MAP))
                    XiamenApgGlassRenderer.map(m,out,light,FuzhouService.at(world,e.getPos()),1,0,false);
                return;
            }
            if(upper && line==XiamenLine.FZ) {
                if(recessed) m.translate(0,0,1.25f);
                var span=end?null:PanelLayout.span(world,e.getPos(),s);
                fuzhouGlass(m,out,light,color,end?-1:span.left(),end?-1:span.right(),false);
            }
            if(upper) return;
            var above=world.getBlockState(upperPos);
            boolean complete=above.isOf(s.getBlock()) && above.get(IBlock.HALF)==DoubleBlockHalf.UPPER;
            int upperLight=complete ? WorldRenderer.getLightmapCoordinates(world,upperPos) : -1;
            // Set the hinge and return back by the same amount as the glass.
            // Keep the free end at z=16 so it still meets a standalone gate.
            float inset=recessed?1.25f:0;
            if (StandaloneEnd.fixed(s.getBlock())) {
                if(CornerGlass.left(s)) fixedReturn(m,out,light,upperLight,line,color,low,true,inset);
                if(CornerGlass.right(s)) fixedReturn(m,out,light,upperLight,line,color,low,false,inset);
                return;
            }
            if(low) color=FuzhouService.at(world,upperPos).fasciaColor();
            float angle=e.swingAngle(s.get(CornerGlass.OPEN),world.getTime()+(double)delta);
            if(CornerGlass.left(s)) leaf(m,out,light,upperLight,line,color,low,true,angle,inset,e.caption(true));
            if(CornerGlass.right(s)) leaf(m,out,light,upperLight,line,color,low,false,angle,inset,e.caption(false));
        } finally { m.pop(); }
    }

    // Use the glass links, not the fascia. Replacing a header with an LCD must not move a decal.
    private static void warning(CornerGlass entity, BlockState state, XiamenLine line, MatrixStack m,
                                VertexConsumerProvider out, int light) {
        var world=entity.getWorld();
        var pos=entity.getPos();
        var facing=state.get(Properties.HORIZONTAL_FACING);
        if(line==XiamenLine.SZ) {
            for(int sign=-1;sign<=1;sign+=2) {
                var near=world.getBlockState(pos.offset(facing.rotateYClockwise(),sign));
                if(!(near.getBlock() instanceof XiamenPsdBlocks.Door door) || door.line()!=line
                        || near.get(IBlock.HALF)!=DoubleBlockHalf.UPPER || near.get(Properties.HORIZONTAL_FACING)!=facing) continue;
                float x=8-sign*4.6f;
                m.push();
                try {
                    orient(m,facing);
                    frontPrint(m,out,SZ_LEAN,0xffffff,x-1.1f,x+1.1f,5.75f,9.05f,4.04f,0,1,light);
                } finally {m.pop();}
            }
            return;
        }
        var span=PanelLayout.span(world,pos,state);
        int l=span.left(),r=span.right();
        if(l<0 || r<0 || l+r==0 || Math.abs(l-r)>1) return;
        // Split the same UV at an even run's centre seam. Odd runs use one complete quad.
        float centre=8*(1+r-l),a=Math.max(0,centre-1.1f),b=Math.min(16,centre+1.1f);
        m.push();
        try {
            orient(m,facing);
            frontPrint(m,out,XM_LEAN,0xffffff,a,b,9.05f,12.35f,4.04f,l>r?.5f:0,l<r?.5f:1,light);
        } finally {m.pop();}
    }

    // Clip the two-pane inscription per block so it can cross chunk boundaries.
    static void fuzhouGlass(MatrixStack m,VertexConsumerProvider out,int light,int color,int l,int r,boolean low) {
        // The APG glass and both halves of the sliding leaf share a 16.5-unit centreline.
        float bottom=low?-2.05f:BAND_BOTTOM, top=low?3.05f:BAND_TOP;
        float span=low?20.3f:32f;
        float start=(r-l+1)*8f-span/2;
        if (l<0 || r<0 || l+r<1 || start>=16 || start<=-span) {
            face(m,out,STRIPE,color,0,16,bottom,top,4.06f,0,1,light);
            return;
        }
        float a=Math.max(0,start), b=Math.min(16,start+span);
        if (a>0) face(m,out,STRIPE,color,0,a,bottom,top,4.06f,0,1,light);
        if (b<16) face(m,out,STRIPE,color,b,16,bottom,top,4.06f,0,1,light);
        float u=(a-start)/span,v=(b-start)/span;
        if(low) {
            // The track side should not show a mirrored slogan through the glass.
            frontPrint(m,out,APG_BAND,color,a,b,bottom,top,4.06f,u,v,light);
            frontPrint(m,out,APG_LOGO,0xffffff,a,b,bottom,top,4.07f,u,v,light);
            var back=out.getBuffer(RenderLayer.getEntityCutout(STRIPE));
            point(m,back,b,bottom,4.06f,0,1,color,light); point(m,back,a,bottom,4.06f,1,1,color,light);
            point(m,back,a,top,4.06f,1,0,color,light); point(m,back,b,top,4.06f,0,0,color,light);
        } else {
            face(m,out,BAND,color,a,b,bottom,top,4.06f,u,v,light);
            face(m,out,LOGO,0xffffff,a,b,bottom,top,4.07f,u,v,light);
        }
    }

    private static int colour(XiamenLine line, net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        return switch(line) {
            case L1 -> 0xf08525;
            case L2 -> 0xccd357;
            case L3 -> 0x2ec6d6;
            case L4 -> 0xff0000;
            case L6 -> 0x801aff;
            case L9 -> 0x0325a7;
            case SZ -> {
                var service=FuzhouService.at(world,pos);
                yield service.stops().isEmpty()?0x00974c:service.rgb();
            }
            case FZ -> FuzhouService.at(world,pos).rgb();
        };
    }

    private static final Identifier CHEVRON=art("chevron");

    static void fasciaStripe(MatrixStack m,VertexConsumerProvider out,int light,int tint,float start,float end,
                             float y,float z,boolean fuzhou,boolean reverse) {
        // No platform line: leave the enamel visible, including the area under the chevron.
        if (tint < 0) return;
        if (fuzhou && y==1) {
            // The lip projects .12 past the map. A per-vertex fade keeps the line colour out of the atlas.
            float depth=z+.12f;
            // Fade to the actual lit enamel underneath, including resource-pack finishes.
            var v=out.getBuffer(RenderLayer.getEntityTranslucent(WHITE));
            point(m,v,start,12.5f,depth,0,1,tint,light,0);
            point(m,v,end,12.5f,depth,1,1,tint,light,0);
            point(m,v,end,15.62f,depth,1,0,tint,light);
            point(m,v,start,15.62f,depth,0,0,tint,light);
        }
        face(m,out,WHITE,tint,start,end,y,y+(fuzhou?.94f:.5f),z,0,1,light);
        if(fuzhou) {
            float mid=(start+end)*.5f;
            face(m,out,CHEVRON,0xffffff,mid-.64f,mid+.64f,y,y+.94f,z+.015f,
                    reverse?0:1,reverse?1:0,light);
        }
    }

    static void header(XiamenPsdBlocks.TileEntityXiamenPSDTop e, BlockState state, MatrixStack m,
                       VertexConsumerProvider out, int light) {
        boolean left = state.get(BlockPSDTop.AIR_LEFT), right = state.get(BlockPSDTop.AIR_RIGHT);
        XiamenLine line = XiamenObjects.lineOf(state.getBlock());
        boolean fuzhou=line==XiamenLine.FZ;
        var pos=e.getPos().down();
        var below=e.getWorld().getBlockState(pos);
        boolean end=left || right || below.getBlock() instanceof XiamenPsdBlocks.GlassEnd;
        int tint=end || fuzhou ? FuzhouService.at(e.getWorld(),pos).fasciaColor() : colour(line,e.getWorld(),pos);
        boolean open=below.contains(CornerGlass.OPEN) && below.get(CornerGlass.OPEN);
        String lamp=!(left||right) || StandaloneEnd.fixed(below.getBlock())?null:XiamenDoorLights.colorFor(state.getBlock(),e.getPos());
        m.push();
        try {
            orient(m,state.get(Properties.HORIZONTAL_FACING));
            float y = state.get(BlockPSDTop.PERSISTENT) == BlockPSDTop.EnumPersistent.NONE ? 0 : 7.5f;
            fasciaStripe(m,out,light,tint,left?3.96f:0,right?12.04f:16,y+1,6.04f,fuzhou,false);
            if (left) sideHeader(m,out,light,tint,y,true,e.label(true),lamp,open,line);
            if (right) sideHeader(m,out,light,tint,y,false,e.label(false),lamp,open,line);
        } finally { m.pop(); }
    }

    private static void sideHeader(MatrixStack m,VertexConsumerProvider out,int light,
                                   int tint,float y,boolean left,int mode,String lamp,boolean open,XiamenLine line) {
        m.push();
        try {
            m.translate(left?4:12,0,6);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(left?90:-90));
            float start=left?-10:0;
            fasciaStripe(m,out,light,tint,start,start+10,y+1,.04f,line==XiamenLine.FZ,false);
            m.translate(0,y,0);
            if (lamp==null) return; // Fixed corners carry only the fascia stripe.
            // Both resource packs use a 4:1 image. Keep the sign circular on either return.
            float halfHeight=10f/4/2;
            face(m,out,LABELS[mode],0xffffff,start,start+10,5-halfHeight,5+halfHeight,.04f,0,1,light);
            m.translate(start+5,0,0);
            DoorIndicator.fascia(m,out,light,line,lamp,open,false);
        } finally { m.pop(); }
    }

    static void orient(MatrixStack m,Direction f) {
        m.translate(.5,0,.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(switch(f) {
            case EAST -> -90; case SOUTH -> 180; case WEST -> 90; default -> 0;
        }));
        m.scale(1/16f,1/16f,1/16f);
        m.translate(-8,0,-8);
    }

    // These returns meet the next block at z=16 with the same 1.4-wide profile as a wall.
    private static void fixedReturn(MatrixStack m,VertexConsumerProvider out,int light,int upperLight,
                                    XiamenLine line,int color,boolean low,boolean left,float inset) {
        int h=low?9:16;
        m.push();
        try {
            m.translate(left?1:15,0,left?16:3.98f+inset);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(left?90:-90));
            float inner=left?11.18f-inset:0, outer=left?0:11.20f-inset;
            float x=left?.82f:.84f, x1=(left?11.18f:11.20f)-inset;
            for(int i=0;i<2;i++) {
                if(i==1 && upperLight==-1) return;
                int l=i==0?light:upperLight;
                int height=i==0?16:h;
                frameBar(m,out,l,inner,inner+.84f,0,height,-.7f,.7f,low);
                frameBar(m,out,l,outer,outer+.82f,0,height,-.7f,.7f,low);
                if(i==0) {
                    frameBar(m,out,l,x,x1,0,low?8:1,-.7f,.7f,low);
                    m.translate(0,16,0);
                } else {
                    frameBar(m,out,l,x,x1,h-1,h,-.7f,.7f,low);
                    if (!low) band(m,out,l,line,color,x,x1,0);
                }
            }
        } finally { m.pop(); }
    }

    // A single drawing path lets a map cross both fixed glass and independently moving leaves.
    static void panelHeader(net.minecraft.block.entity.BlockEntity e,BlockState s,MatrixStack m,
                            VertexConsumerProvider out,int light) {
        var world=e.getWorld();
        var pos=e.getPos();
        Direction facing=s.get(Properties.HORIZONTAL_FACING);
        var line=XiamenObjects.lineOf(s.getBlock());
        var span=PanelLayout.span(world,pos,s);
        int l=span.left(),r=span.right();
        var section=PanelLayout.at(pos,facing,l,r,true);
        var anchor=section==null?pos:section.anchor();
        int arrow=s.get(BlockPSDTop.ARROW_DIRECTION);
        var choice=PanelSelection.at(world,anchor);
        long id=choice.route()!=0?choice.platform():FuzhouService.platformAt(world,anchor.down());
        boolean fz=line==XiamenLine.FZ,sz=line==XiamenLine.SZ,reverse=(arrow&1)!=0;
        var service=fz || choice.route()!=0 ? FuzhouService.fixed(world,anchor.down(),choice) : null;
        var persistent=s.getBlock() instanceof EscapeDoor ? BlockPSDTop.EnumPersistent.NONE : s.get(BlockPSDTop.PERSISTENT);
        float y=persistent==BlockPSDTop.EnumPersistent.NONE?0:7.5f;
        m.push();
        try {
            orient(m,facing);
            int tint=fz?service.fasciaColor():colour(line,world,anchor.down());
            if (s.getBlock() instanceof EscapeDoor wide && wide.wide) {
                boolean middle=wide.center(s);
                var a=middle?wide.owner(world,s,pos,true):null;
                var b=middle?wide.owner(world,s,pos,false):null;
                if(middle) {
                    if (a==null && b==null) return;
                    // Render exactly one 8-unit extension per installed leaf.
                    if (a==null) m.translate(8,0,0);
                    if (a==null || b==null) m.scale(.5f,1,1);
                }
                // All three pieces use the same lighting and shading path.
                m.push();
                m.scale(16,16,16);
                var header=StandaloneEnd.headerBlock(line).getDefaultState().with(ReturnWall.PART,2).with(Properties.HORIZONTAL_FACING,Direction.NORTH);
                net.minecraft.client.MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(
                        header,m,out,light,OverlayTexture.DEFAULT_UV);
                m.pop();
                if(middle) {
                    m.push();
                    m.translate(8,0,6);
                    boolean on=a!=null && a.get(CornerGlass.OPEN) || b!=null && b.get(CornerGlass.OPEN);
                    DoorIndicator.fascia(m,out,light,line,XiamenDoorLights.colorFor(wide,pos),on,false);
                    m.pop();
                }
            }
            fasciaStripe(m,out,light,tint,0,16,y+1,6.08f,fz,reverse);
            if (s.getBlock() instanceof EscapeDoor door && !door.wide) {
                var mate=world.getBlockState(pos.offset(door.towardMate(s)));
                boolean pair=PanelPair.linked(PanelPair.side(s),door.left?1:-1)
                        && mate.getBlock() instanceof EscapeDoor other && other.left!=door.left
                        && PanelPair.compatible(s,mate) && PanelPair.linked(PanelPair.side(mate),door.left?-1:1);
                if (!pair || door.left) {
                    m.push();
                    m.translate(pair?16:8,0,6);
                    boolean on=s.get(CornerGlass.OPEN) || pair && mate.get(CornerGlass.OPEN);
                    DoorIndicator.fascia(m,out,light,line,XiamenDoorLights.colorFor(door,pos),on,false);
                    m.pop();
                }
                if (section==null) {
                    float x=door.left?15.8f:0;
                    face(m,out,WHITE,FRAME,x,x+.2f,1,8.5f,6.11f,0,1,light);
                }
            }
            if (section==null || id==0 || persistent==BlockPSDTop.EnumPersistent.BLANK) return;
            int count=section.width();
            var segment=choice.mode(section.segment());
            boolean direction=segment==SegmentPlanner.Segment.DIRECTION;
            float height=fz?6.05f:5.75f;
            float aspect=count*16f/height;
            Identifier texture;
            if (fz) {
                if (service.stops().size()<2) return;
                texture=direction?FuzhouPanels.direction(service,count,reverse,false):FuzhouPanels.map(service,count,reverse,false);
            } else if(choice.route()!=0){
                texture=ShenzhenRouteCache.selected(service,sz,direction,arrow,aspect,true);
            } else if (direction) {
                texture=sz?ShenzhenRouteCache.directionArrow(id,arrow,aspect,true)
                        :ShenzhenRouteCache.xiamenDirectionArrow(id,arrow,aspect,true);
            } else texture=ShenzhenRouteCache.headerRoute(sz,id,arrow,aspect);
            float u=section.index()/(float)count;
            if (texture!=null) face(m,out,texture,0xffffff,0,16,y+8.4f-height,y+8.4f,6.13f,u,u+1f/count,light);
        } finally { m.pop(); }
    }

    private static void straightLeaf(MatrixStack m,VertexConsumerProvider out,int light,int upperLight,
                                     XiamenLine line,int color,ManualGate gate,float angle,CornerGlass e) {
        m.push();
        try {
            boolean low=gate.low, left=gate.left;
            if (gate instanceof EscapeDoor door) {
                escapePanel(m,out,light,upperLight,door,color,angle,e);
                return;
            }
            // Equal pin offsets along both axes keep the open tip on z=16.
            float inset=gate.jamb;
            float pivot=left?inset:16-inset;
            float start=left?0:pivot;
            frameBar(m,out,light,start,start+inset,0,16,inset-1.42f,inset,low);
            frameBar(m,out,upperLight,start,start+inset,16,low?25:32,inset-1.42f,inset,low);
            for(int i=0;i<2;i++) {
                float y=i==0?3:low?20:27;
                bar(m,out,i==0?light:upperLight,pivot-.19f,pivot+.19f,y,y+2,inset-.19f,inset+.19f,low?FRAME:METAL);
            }
            m.translate(pivot,0,inset);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(left?-angle:angle));
            m.translate(left?0:inset-16,0,-.7f);
            movingPanel(m,out,light,upperLight,line,color,low,left,16-inset,true,e.getCachedState().get(StandaloneEnd.LABEL));
        } finally { m.pop(); }
    }

    private static void escapePanel(MatrixStack m,VertexConsumerProvider out,int light,int upperLight,
                                    EscapeDoor door,int color,float angle,CornerGlass e) {
        boolean left=door.left,low=door.low;
        float pin=left?EscapeDoor.PIVOT:16-EscapeDoor.PIVOT;
        float post=left?0:16-EscapeDoor.JAMB;
        float height=low?25:32,length=(door.wide?24:16)-EscapeDoor.PIVOT;
        frameBar(m,out,light,post,post+EscapeDoor.JAMB,0,16,2,4,low);
        frameBar(m,out,upperLight,post,post+EscapeDoor.JAMB,16,height,2,4,low);
        hinge(m,out,light,pin,0,16,.49f,FRAME);
        hinge(m,out,upperLight,pin,16,height,.49f,FRAME);
        hinge(m,out,light,pin,2,3.6f,.55f,METAL);
        hinge(m,out,upperLight,pin,height-3.6f,height-2,.55f,METAL);
        m.translate(pin,0,3);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(left?-angle:angle));
        m.translate(left?0:-length,0,-3);
        var family=XiamenObjects.set(door.line);
        var glass=(low?family.apgGlass:family.glass).getDefaultState().with(Properties.HORIZONTAL_FACING,Direction.NORTH)
                .with(IBlock.SIDE_EXTENDED,IBlock.EnumSide.MIDDLE);
        var blocks=net.minecraft.client.MinecraftClient.getInstance().getBlockRenderManager();
        // The wide pair shares x=24. Leave clearance for the swept corners of
        // the seals, keeping the hinge and the route texture in block coordinates.
        float tip=door.wide?.05f:0, root=door.wide?.44f:0;
        if (door.wide) tip*=Math.min(1,Math.abs(angle)/1.1f);
        float start=left?root:tip, end=length-(left?tip:root);
        float seal=.39f, trim=low || door.wide?seal:0;
        float paneStart=start+trim, paneEnd=end-trim;
        if (low) {
            // Every APG escape leaf owns its glass, plinth and solid sign carrier. No
            // static APG model or fixed-world decal is left behind during rotation.
            float sill=door.line==XiamenLine.FZ?20.75f:19.5f;
            for (float x:new float[]{start,end-seal}) {
                bar(m,out,light,x,x+seal,0,16,1.94f,4.06f,FRAME);
                bar(m,out,upperLight,x,x+seal,16,sill,1.94f,4.06f,FRAME);
            }
            frameBar(m,out,light,paneStart,paneEnd,0,3.25f,1.9f,4.1f,true);
            for(int k=0;k<3;k++) bar(m,out,light,paneStart,paneEnd,.62f+.64f*k,.7f+.64f*k,4.1f,4.14f,0x70787b);
            bar(m,out,light,paneStart,paneEnd,3.25f,3.55f,1.95f,4.05f,FRAME);
            var v=out.getBuffer(RenderLayer.getEntityTranslucent(WHITE));
            point(m,v,paneStart,3.55f,3,0,1,0xc7e1ec,light,38);
            point(m,v,paneEnd,3.55f,3,1,1,0xc7e1ec,light,38);
            point(m,v,paneEnd,sill,3,1,0,0xc7e1ec,upperLight,38);
            point(m,v,paneStart,sill,3,0,0,0xc7e1ec,upperLight,38);
            bar(m,out,upperLight,paneStart,paneEnd,sill-.22f,sill,1.95f,4.05f,FRAME);
            frameBar(m,out,upperLight,start,end,sill,24,1.97f,4.03f,true);
            frameBar(m,out,upperLight,start,end,24,25,1.82f,4.18f,true);
        } else {
            m.push();m.translate(paneStart,0,0);m.scale(paneEnd-paneStart,16,16);
            blocks.renderBlockAsEntity(glass.with(IBlock.HALF,DoubleBlockHalf.LOWER),m,out,light,OverlayTexture.DEFAULT_UV);
            m.translate(0,1,0);
            blocks.renderBlockAsEntity(glass.with(IBlock.HALF,DoubleBlockHalf.UPPER),m,out,upperLight,OverlayTexture.DEFAULT_UV);
            m.pop();
            for(float x:new float[]{start,end-seal}) {
                bar(m,out,light,x,x+seal,0,16,1.94f,4.11f,FRAME);
                bar(m,out,upperLight,x,x+seal,16,32,1.94f,4.11f,FRAME);
            }
        }
        float latch=left?length-1.25f:1.25f;
        bar(m,out,light,latch-.42f,latch+.42f,12.65f,13.55f,3.98f,4.17f,METAL);
        bar(m,out,light,latch-.08f,latch+.08f,12.84f,13.36f,4.16f,4.21f,FRAME);
        bar(m,out,light,1,length-1,14.12f,14.79f,1.05f,1.58f,0x008756);
        for (float dx:new float[]{.92f,length-1.46f})
            bar(m,out,light,dx,dx+.54f,14,14.92f,1.02f,2.06f,METAL);
        m.translate(0,16,0);
        if (door.line==XiamenLine.FZ) {
            m.push();
            m.translate(paneStart,0,0);
            m.scale((paneEnd-paneStart)/16,1,1);
            fuzhouGlass(m,out,upperLight,color,-1,-1,low);
            if (low) XiamenApgGlassRenderer.enamel(m,out,upperLight,color);
            m.pop();
        }
        if (low) {
            // Split the centre graphic between the two moving leaves at its real midpoint.
            m.translate(left?-EscapeDoor.PIVOT:door.wide?8:0,0,0);
            var upper=e.getPos().up();
            var s=e.getWorld().getBlockState(upper);
            float outer=EscapeDoor.PIVOT+root;
            XiamenApgGlassRenderer.escape(e.getWorld(),upper,door.line,m,out,upperLight,left?outer:0,left?16:16-outer);
            if (door.wide) {
                m.translate(left?16:-16,0,0);
                float inner=tip;
                XiamenApgGlassRenderer.escape(e.getWorld(),upper.offset(door.towardMate(s)),door.line,m,out,upperLight,
                        left?0:8+inner,left?8-inner:16);
            }
        }
    }

    private static final float[] HINGE_X=new float[17], HINGE_Z=new float[17];
    static {
        for(int k=0;k<=16;k++) {
            HINGE_X[k]=(float)Math.cos(k*Math.PI/8);
            HINGE_Z[k]=(float)Math.sin(k*Math.PI/8);
        }
    }

    private static void hinge(MatrixStack m,VertexConsumerProvider out,int light,float x,float low,float high,float radius,int color) {
        var buf=out.getBuffer(RenderLayer.getEntitySolid(WHITE));
        var pose=m.peek();
        for(int k=0;k<16;k++) {
            for(int i=0;i<4;i++) {
                int n=i==0 || i==3?k+1:k;
                float dx=HINGE_X[n],dz=HINGE_Z[n];
                buf.vertex(pose.getPositionMatrix(),x+radius*dx,i<2?low:high,3+radius*dz)
                        .color(color>>16&255,color>>8&255,color&255,255).texture(.5f,.5f)
                        .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(pose.getNormalMatrix(),dx,0,dz).next();
            }
        }
    }

    private static void leaf(MatrixStack m,VertexConsumerProvider out,int light,int upperLight,
                             XiamenLine line,int color,boolean low,boolean left,float angle,float inset,int caption) {
        int topHeight=low?9:16;
        m.push();
        try {
            // Offset the pivot inside the stile. The closed leaf still ends at z=16,
            // with the same clearance to the fixed glass on either track layout.
            m.translate(left?1.5f:14.5f,0,5.5f+inset);
            float a=left?-1.36f:.15f, b=left?-.15f:1.36f;
            frameBar(m,out,light,a,b,0,16,-3.54f,0,low);
            if(upperLight!=-1) frameBar(m,out,upperLight,a,b,16,16+topHeight,-3.54f,0,low);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(left?-angle:angle));
            m.translate(left?-.5f:-10.5f+inset,0,.5f);
            movingPanel(m,out,light,upperLight,line,color,low,left,11-inset,false,caption);
        } finally { m.pop(); }
    }

    private static void movingPanel(MatrixStack m,VertexConsumerProvider out,int light,int upperLight,
                                    XiamenLine line,int color,boolean low,boolean left,float width,boolean straight,int caption) {
        leafHalf(m,out,light,low,left,straight,false,16,width);
        pushBar(m,out,light,width,straight);
        if(upperLight==-1) return;
        m.translate(0,16,0);
        leafHalf(m,out,upperLight,low,left,straight,true,low?9:16,width);
        if (!low) band(m,out,upperLight,line,color,.82f,width-.82f,0);
        else {
            float w=width*.76f,a=(width-w)/2,b=a+w,h=w/4,cy=4.5f;
            float side=straight?1:-1;
            face(m,out,WHITE,0xf9faf8,a,b,cy-h*.61f,cy+h*.61f,.21f*side,0,1,upperLight);
            face(m,out,LABELS[caption],0xffffff,a,b,cy-h*.5f,cy+h*.5f,.235f*side,straight?0:1,straight?1:0,upperLight);
            if(color>=0) face(m,out,WHITE,color,a,b,cy-h*.77f,cy-h*.61f,.21f*side,0,1,upperLight);
        }
    }

    private static void leafHalf(MatrixStack m,VertexConsumerProvider out,int light,
                                 boolean low,boolean left,boolean straight,boolean upper,int height,float width) {
        frameBar(m,out,light,straight&&!left?.12f:0,.82f,0,height,-.7f,.7f,low);
        frameBar(m,out,light,width-.82f,straight&&left?width-.12f:width,0,height,-.7f,.7f,low);
        frameBar(m,out,light,.82f,width-.82f,upper?height-1:0,upper?height:low?8:1,-.7f,.7f,low);
        if (straight) {
            // Recessed rubber meeting seal, flush with the neighbouring block.
            float edge=left?width-.12f:0;
            bar(m,out,light,edge,edge+.12f,0,height,-.68f,.68f,0x111518);
            return;
        }
        float hinge=left?.1f:width-.6f;
        bar(m,out,light,hinge,hinge+.5f,upper?height-5:3,upper?height-3:5,-.94f,.94f,low?FRAME:METAL);
    }

    private static void pushBar(MatrixStack m,VertexConsumerProvider out,int light,float width,boolean straight) {
        // 1/16 from the edge on closed doors. Keep the mounts and rail inside it.
        float z0=straight?-.96f:.56f, z1=straight?-.56f:.96f;
        bar(m,out,light,.4f,.83f,14.72f,15.33f,z0,z1,FRAME);
        bar(m,out,light,width-.83f,width-.4f,14.72f,15.33f,z0,z1,FRAME);
        bar(m,out,light,.83f,width-.83f,14.79f,15.26f,straight?-.96f:.74f,straight?-.74f:.96f,METAL);
    }

    // Keep the lettering on the outside of each opaque stripe, readable from either side.
    static void band(MatrixStack m, VertexConsumerProvider out, int light, XiamenLine line, int color,
                     float x, float x1, float centre) {
        if(line==XiamenLine.FZ) {
            face(m,out,STRIPE,color,x,x1,BAND_BOTTOM,BAND_TOP,centre,0,1,light);
        } else {
            if (line != XiamenLine.SZ) {
                // The four complete motifs live in columns 36..255. Three fit on a leaf.
                // A single two-sided cutout keeps the negative space transparent when viewed obliquely.
                boolean two=line==XiamenLine.L2;
                float top=34;
                float u1=x1-x>12 ? 1 : 205/256f;
                float u0=36/256f;
                if(two) { u0=41/256f; u1=(x1-x>12?251:188)/256f; }
                VertexConsumer v=out.getBuffer(RenderLayer.getEntityCutoutNoCull(GLASS.get(line)));
                point(m,v,x,0,centre,u0,1,0xffffff,light);
                point(m,v,x1,0,centre,u1,1,0xffffff,light);
                point(m,v,x1,top/16,centre,u1,1-top/256,0xffffff,light);
                point(m,v,x,top/16,centre,u0,1-top/256,0xffffff,light);
                return;
            }
            face(m,out,WHITE,0xffffff,x,x1,0,4.7f,centre,0,1,light);
            for (int sign=-1;sign<=1;sign+=2) {
                float a=sign<0?1:0,b=1-a,z=centre+.06f*sign;
                face(m,out,SZ,0xffffff,x,x1,1,4.7f,z,a,b,light);
                face(m,out,WHITE,color,x,x1,.55f,1,z,0,1,light);
                face(m,out,WHITE,0xf5d34b,x,x1,0,.48f,z,0,1,light);
            }
        }
    }

    // Match psd_end_wall_low_{upper,lower}: the same brushed finish and [2,2,14,14] UVs.
    // Local face normals follow the hinges as well as the block's facing.
    private static void frameBar(MatrixStack m, VertexConsumerProvider out, int light, float a, float b,
                                 float y0, float y1, float z0, float z1, boolean low) {
        if (!low) {
            bar(m,out,light,a,b,y0,y1,z0,z1,FRAME);
            return;
        }
        var v=out.getBuffer(RenderLayer.getEntitySolid(BRUSHED));
        metalFace(m,v,light,a,y0,z1, b-a,0,0, 0,y1-y0,0, 0,0,1);
        metalFace(m,v,light,b,y0,z0, a-b,0,0, 0,y1-y0,0, 0,0,-1);
        metalFace(m,v,light,b,y0,z1, 0,0,z0-z1, 0,y1-y0,0, 1,0,0);
        metalFace(m,v,light,a,y0,z0, 0,0,z1-z0, 0,y1-y0,0, -1,0,0);
        metalFace(m,v,light,a,y1,z1, b-a,0,0, 0,0,z0-z1, 0,1,0);
        metalFace(m,v,light,a,y0,z0, b-a,0,0, 0,0,z1-z0, 0,-1,0);
    }

    private static void metalFace(MatrixStack m,VertexConsumer v,int light,float x,float y,float z,
                                  float ux,float uy,float uz,float vx,float vy,float vz,float nx,float ny,float nz) {
        var pose=m.peek();
        for (int k=0;k<4;k++) {
            int u=k==1 || k==2 ? 1 : 0, t=k>=2 ? 1 : 0;
            v.vertex(pose.getPositionMatrix(),x+ux*u+vx*t,y+uy*u+vy*t,z+uz*u+vz*t)
                    .color(255,255,255,255).texture(.125f+.75f*u,.875f-.75f*t)
                    .overlay(OverlayTexture.DEFAULT_UV).light(light)
                    .normal(pose.getNormalMatrix(),nx,ny,nz).next();
        }
    }

    static void bar(MatrixStack m,VertexConsumerProvider out,int light,float x,float x1,float y,float y1,
                            float z,float z1,int color) {
        face(m,out,WHITE,color,x,x1,y,y1,z,0,1,light);
        face(m,out,WHITE,color,x,x1,y,y1,z1,0,1,light);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90));
        face(m,out,WHITE,color,-z1,-z,y,y1,x,0,1,light);
        face(m,out,WHITE,color,-z1,-z,y,y1,x1,0,1,light);
        m.pop();
        m.push();
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
        face(m,out,WHITE,color,x,x1,-z1,-z,y,0,1,light);
        face(m,out,WHITE,color,x,x1,-z1,-z,y1,0,1,light);
        m.pop();
    }

    static void frontPrint(MatrixStack m,VertexConsumerProvider out,Identifier id,int c,float a,float b,
                                   float bottom,float top,float z,float u,float v,int light) {
        var buf=out.getBuffer(RenderLayer.getEntityCutout(id));
        point(m,buf,a,bottom,z,u,1,c,light); point(m,buf,b,bottom,z,v,1,c,light);
        point(m,buf,b,top,z,v,0,c,light); point(m,buf,a,top,z,u,0,c,light);
    }

    static void face(MatrixStack m, VertexConsumerProvider out,Identifier id,int c,float x,float end,float y,
                     float top,float z,float u,float u1,int light) {
        VertexConsumer v=out.getBuffer(RenderLayer.getEntityCutoutNoCull(id));
        point(m,v,x,y,z,u,1,c,light); point(m,v,end,y,z,u1,1,c,light);
        point(m,v,end,top,z,u1,0,c,light); point(m,v,x,top,z,u,0,c,light);
    }
    private static void point(MatrixStack m,VertexConsumer v,float x,float y,float z,float u,float t,int c,int light) {
        point(m,v,x,y,z,u,t,c,light,255);
    }
    private static void point(MatrixStack m,VertexConsumer v,float x,float y,float z,float u,float t,int c,int light,int alpha) {
        v.vertex(m.peek().getPositionMatrix(),x,y,z).color(c>>16&255,c>>8&255,c&255,alpha)
                .texture(u,t).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(m.peek().getNormalMatrix(),0,0,1).next();
    }
}
