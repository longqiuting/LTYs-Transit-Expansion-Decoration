package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import net.minecraft.util.math.Direction;
import mtr.block.IBlock;
import mtr.client.ClientData;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;

import static dev.js.mtrheadlight.xiamen.CornerRenderer.*;

/** Draw on the two glass surfaces in the local Fabric pose. Only the upper half owns a panel. */
final class XiamenApgGlassRenderer implements BlockEntityRenderer<XiamenPsdBlocks.TileEntityXiamenAPGGlass> {

    private static final Identifier DIGITS = new Identifier("mtrlte","textures/entity/psd/fz_apg_digits.png");
    private record NumberPlate(long expires,int number) {}
    private final java.util.WeakHashMap<XiamenPsdBlocks.TileEntityXiamenAPGGlass,NumberPlate> numbers = new java.util.WeakHashMap<>();

    // Count from the platform's left along the continuous, loaded run, once per
    // second per door. A missing leaf never gets a number of its own.
    private int doorNumber(XiamenPsdBlocks.TileEntityXiamenAPGGlass e,Direction left) {
        var world=e.getWorld();
        var pos=e.getPos();
        long now=world.getTime();
        var cached=numbers.get(e);
        if(cached!=null && now<cached.expires) return cached.number;
        int number=countDoors(world,pos,left);
        numbers.put(e,new NumberPlate(now+20+(pos.asLong()&7),number));
        return number;
    }

    private static int countDoors(net.minecraft.world.World world,net.minecraft.util.math.BlockPos pos,Direction left) {
        var family=XiamenObjects.set(XiamenLine.FZ);
        var facing=left.rotateYClockwise();
        var a=world.getBlockState(pos.offset(left.getOpposite()));
        if(!a.isOf(family.apgDoor) || a.get(IBlock.SIDE)!=IBlock.EnumSide.LEFT
                || a.get(IBlock.HALF)!=DoubleBlockHalf.UPPER || a.get(Properties.HORIZONTAL_FACING)!=facing) return 0;
        var b=world.getBlockState(pos.offset(left.getOpposite(),2));
        if(!b.isOf(family.apgDoor) || b.get(IBlock.SIDE)!=IBlock.EnumSide.RIGHT
                || b.get(IBlock.HALF)!=DoubleBlockHalf.UPPER || b.get(Properties.HORIZONTAL_FACING)!=facing) return 0;
        int n=1;
        var cursor=pos.mutableCopy();
        boolean right=false;
        for(int k=0;k<512;k++) {
            cursor.move(left);
            var state=world.getBlockState(cursor);
            if((!state.isOf(family.apgDoor) && !state.isOf(family.apgGlass))
                    || state.get(IBlock.HALF)!=DoubleBlockHalf.UPPER || state.get(Properties.HORIZONTAL_FACING)!=facing) break;
            if(right && state.isOf(family.apgDoor) && state.get(IBlock.SIDE)==IBlock.EnumSide.LEFT) n++;
            right=state.isOf(family.apgDoor) && state.get(IBlock.SIDE)==IBlock.EnumSide.RIGHT;
        }
        return n;
    }

    private static void plate(MatrixStack m,VertexConsumerProvider out,int light,int number) {
        if(number==0) return;
        int count=number<100?2:3;
        float width=2.58f/count;
        for(int i=0;i<count;i++) {
            int d=number%10;
            float right=15.38f-i*width;
            frontPrint(m,out,DIGITS,0xffffff,right-width,right,2.17f,4.75f,4.08f,d/10f,(d+1)/10f,light);
            number/=10;
        }
    }

    static void enamel(MatrixStack m,VertexConsumerProvider out,int light,int rgb) {
        face(m,out,WHITE,rgb,0,16,4.75f,4.96f,4.06f,0,1,light);
        face(m,out,WHITE,rgb,0,16,4.75f,4.96f,1.94f,0,1,light);
    }

    static void map(MatrixStack m,VertexConsumerProvider out,int light,FuzhouService.Line line,int count,int index,boolean reverse) {
        panel(m,out,light,line,count,index,reverse,SegmentPlanner.Segment.ROUTE);
    }

    private static void panel(MatrixStack m,VertexConsumerProvider out,int light,FuzhouService.Line line,int count,
                              int index,boolean reverse,SegmentPlanner.Segment segment) {
        panel(m,out,light,line,count,index,reverse,segment,0,16);
    }

    private static void panel(MatrixStack m,VertexConsumerProvider out,int light,FuzhouService.Line line,int count,
                              int index,boolean reverse,SegmentPlanner.Segment segment,float min,float max) {
        float u=(index+min/16)/count, v=(index+max/16)/count;
        if(line.stops().size()>=2) {
            var front=switch(segment) {
                case ROUTE -> FuzhouPanels.apgMap(line,count,reverse);
                case STATION -> FuzhouPanels.map(line,count,reverse,true);
                case DIRECTION -> FuzhouPanels.direction(line,count,reverse,true);
            };
            face(m,out,front,0xffffff,min,max,4.96f,7.93f,4.08f,u,v,light);
        }
        if(!line.stop(0).isBlank())
            face(m,out,FuzhouPanels.apgStation(line,count),0xffffff,min,max,4.96f,7.93f,1.92f,1-u,1-v,light);
    }

    @Override public void render(XiamenPsdBlocks.TileEntityXiamenAPGGlass e, float delta, MatrixStack m,
                                 VertexConsumerProvider out, int light, int overlay) {
        var world = e.getWorld();
        if (world == null || e.isRemoved()) return;
        var pos = e.getPos();
        var s = world.getBlockState(pos);
        if (!(s.getBlock() instanceof XiamenPsdBlocks.ApgGlass glass) || glass.isPlain()
                || s.get(IBlock.HALF) != DoubleBlockHalf.UPPER
                || (glass.line()!=XiamenLine.FZ && s.get(IBlock.SIDE_EXTENDED) == IBlock.EnumSide.SINGLE)) return;
        var f = s.get(Properties.HORIZONTAL_FACING);
        var left = f.rotateYCounterclockwise();
        var span=PanelLayout.span(world,pos,s);
        int l=span.left(),r=span.right();
        var section=PanelLayout.at(pos,f,l,r,false);
        var anchor=section==null?pos:section.anchor();
        var choice=PanelSelection.at(world,anchor);
        int arrow=s.get(mtr.block.BlockAPGGlass.ARROW_DIRECTION);
        if (glass.line()==XiamenLine.FZ) {
            m.push();
            try {
                orient(m,f);
                var line=FuzhouService.fixed(world,anchor,choice);
                fuzhouGlass(m,out,light,line.rgb(),l,r,true);
                enamel(m,out,light,line.rgb());
                plate(m,out,light,doorNumber(e,left));
                if(s.get(IBlock.SIDE_EXTENDED)==IBlock.EnumSide.SINGLE) {
                    if (s.get(XiamenPsdBlocks.SINGLE_MAP)) map(m,out,light,line,1,0,false);
                } else if(section!=null) {
                    panel(m,out,light,line,section.width(),section.index(),(arrow&1)!=0,choice.mode(section.segment()));
                }
            } finally { m.pop(); }
            return;
        }
        if (section==null) return;
        l=section.index();
        r=section.width()-l-1;
        var owner = l == 0 ? e : world.getBlockEntity(anchor);
        long platform = choice.route()!=0?choice.platform():(owner instanceof XiamenPsdBlocks.TileEntityXiamenAPGGlass a ? a : e)
                .getPlatformId(ClientData.PLATFORMS, ClientData.DATA_CACHE);
        if (platform == 0) return;
        m.push();
        try {
            orient(m,f);
            drawRoute(world,m,out,light,glass.line()==XiamenLine.SZ,section,platform,arrow,0,16,false);
        } finally { m.pop(); }
    }

    static void escape(net.minecraft.world.World world,net.minecraft.util.math.BlockPos pos,XiamenLine line,
                       MatrixStack m,VertexConsumerProvider out,int light,float min,float max) {
        var s=world.getBlockState(pos);
        if (!(s.getBlock() instanceof EscapeDoor)) return;
        var span=PanelLayout.span(world,pos,s);
        var section=PanelLayout.at(pos,s.get(Properties.HORIZONTAL_FACING),span.left(),span.right(),false);
        if (section==null) return;
        int arrow=s.get(mtr.block.BlockPSDTop.ARROW_DIRECTION);
        var choice=PanelSelection.at(world,section.anchor());
        if (line==XiamenLine.FZ) {
            panel(m,out,light,FuzhouService.fixed(world,section.anchor(),choice),section.width(),section.index(),
                    (arrow&1)!=0,choice.mode(escapeSegment(world,section)),min,max);
        } else {
            long id=choice.route()!=0?choice.platform():FuzhouService.platformAt(world,section.anchor());
            if (id!=0) drawRoute(world,m,out,light,line==XiamenLine.SZ,section,id,arrow,min,max,true);
        }
    }

    private static SegmentPlanner.Segment escapeSegment(net.minecraft.world.World world,PanelLayout layout) {
        var first=world.getBlockState(layout.anchor());
        if(first.getBlock() instanceof EscapeDoor && layout.width()<=3 && world.getBlockState(layout.anchor().offset(
                first.get(Properties.HORIZONTAL_FACING).rotateYClockwise(),layout.width()-1)).getBlock() instanceof EscapeDoor)
            return SegmentPlanner.Segment.ROUTE;
        return layout.segment();
    }

    private static void drawRoute(net.minecraft.world.World world,MatrixStack m,VertexConsumerProvider out,int light,boolean sz,PanelLayout section,
                                  long platform,int arrow,float min,float max,boolean moving) {
        int l=section.index(),r=section.width()-l-1;
        // A connected pair of escape doors has a solid board all the way to the hinges.
        // Keep the half-cell margin only at ends occupied by ordinary APG glass.
        float left=8,right=8;
        {
            var first=world.getBlockState(section.anchor());
            if(!first.contains(Properties.HORIZONTAL_FACING)) return;
            var last=world.getBlockState(section.anchor().offset(first.get(Properties.HORIZONTAL_FACING).rotateYClockwise(),l+r));
            if(first.getBlock() instanceof EscapeDoor)left=EscapeDoor.PIVOT+.45f;
            if(last.getBlock() instanceof EscapeDoor)right=EscapeDoor.PIVOT+.45f;
        }
        float width=section.width()*16-left-right,aspect=width/4;
        float x0=Math.max(min,l==0?left:0),x1=Math.min(max,r==0?16-right:16);
        if(x1<=x0)return;
        float u0=(16*l+x0-left)/width,u1=(16*l+x1-left)/width;
        var choice=PanelSelection.at(world,section.anchor());
        var segment=choice.mode(moving ? escapeSegment(world,section) : section.segment());
        Identifier back = ShenzhenRouteCache.xiamenStationPanel(platform, 0, aspect, false);
        Identifier front = choice.route()!=0?ShenzhenRouteCache.selected(FuzhouService.fixed(world,section.anchor(),choice),sz,
                segment==SegmentPlanner.Segment.DIRECTION,arrow,aspect,false):switch (segment) {
            case DIRECTION -> sz ? ShenzhenRouteCache.directionArrow(platform, arrow, aspect, false)
                    : ShenzhenRouteCache.xiamenDirectionArrow(platform, arrow, aspect, false);
            case STATION -> sz ? ShenzhenRouteCache.stationPanel(platform, arrow, aspect, false)
                    : back != null ? back : ShenzhenRouteCache.xiamenStationName(platform, aspect, false);
            default -> ShenzhenRouteCache.panelRoute(sz, platform, arrow, aspect, false);
        };
        var strip = ClientData.DATA_CACHE.getColorStrip(platform);
        if (front != null) face(m,out,front,0xffffff,x0,x1,4,8,4.08f,u0,u1,light);
        if (back != null) face(m,out,back,0xffffff,x0,x1,4,8,1.92f,1-u0,1-u1,light);
        if (strip != null && strip.resourceLocation != null) {
            face(m,out,strip.resourceLocation,0xffffff,x0,x1,3.5f,4,4.08f,0,1,light);
            face(m,out,strip.resourceLocation,0xffffff,x0,x1,3.5f,4,1.92f,1,0,light);
        }
    }
}
