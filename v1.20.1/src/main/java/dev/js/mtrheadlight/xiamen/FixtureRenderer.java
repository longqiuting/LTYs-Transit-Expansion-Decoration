package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.StationFixtures.*;
import mtr.block.IBlock;
import mtr.client.ClientData;
import mtr.data.RailwayData;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.entity.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import java.util.WeakHashMap;

public final class FixtureRenderer implements BlockEntityRenderer<Part> {
    private record Layout(long expires,Panel panel,String label,String key,PanelSelection choice){}
    private final WeakHashMap<Part,Layout> layouts=new WeakHashMap<>();
    public FixtureRenderer(BlockEntityRendererFactory.Context context){}
    public static void register(){
        SignStyleScreen.register();
        BlockEntityRendererRegistry.register(StationFixtures.type,FixtureRenderer::new);
        BlockEntityRendererRegistry.register(StationFixtures.liftType,LiftRenderer::new);
        BlockEntityRendererRegistry.register(HangingSign.type,PassageRenderer::new);
        EntityRendererRegistry.register(FreightCart.type,FreightRenderer::new);
        EntityRendererRegistry.register(StationFixtures.seatType,SeatRenderer::new);
    }
    private static final class SeatRenderer extends EntityRenderer<Seat>{
        SeatRenderer(EntityRendererFactory.Context context){super(context);}
        @Override public Identifier getTexture(Seat seat){return new Identifier("mtrlte","textures/block/xm_hall.png");}
    }
    @Override public boolean rendersOutsideBoundingBox(Part p){return true;}
    @Override public int getRenderDistance(){return RenderDistance.blocks();}
    @Override public boolean isInRenderDistance(Part p,Vec3d camera){return RenderDistance.inRange(p,camera);}
    private record Draw(MatrixStack m,VertexConsumerProvider out,int light,int overlay){
        void orient(Direction facing){
            m.translate(.5,0,.5);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-facing.asRotation()));m.translate(-.5,0,-.5);
        }
        void mesh(String name){paint(name,null,false);}
        void paint(String name,Identifier dynamic,boolean translucent){
            var mesh=RawModelJson.get(RawModelJson.id("xm_"+name));if(mesh==null)return;
            var texture=dynamic==null?mesh.texture():dynamic;
            var layer=translucent?RenderLayer.getEntityTranslucentCull(texture):RenderLayer.getEntityCutout(texture);
            RawModelRenderer.render(m,out.getBuffer(layer),mesh,light,overlay);
        }
    }
    public static void outdoor(Direction d,int fill,MatrixStack m,VertexConsumerProvider out,int light,int overlay){
        m.push();try{var draw=new Draw(m,out,light,overlay);draw.orient(d);draw.mesh("bin_outdoor");contents(draw,fill,true);}finally{m.pop();}
    }
    private static void contents(Draw draw,int fill,boolean outdoor){
        if(fill<=0)return;
        var m=draw.m();m.push();
        try{
            m.translate(0,(outdoor?6.94:1.05)/16,0);
            m.scale(1,fill/15f,1);draw.mesh(outdoor?"bin_outdoor_fill":"bin_fill");
        }finally{m.pop();}
    }
    static final class LiftRenderer implements BlockEntityRenderer<Leaf> {
        LiftRenderer(BlockEntityRendererFactory.Context context){}
        @Override public boolean rendersOutsideBoundingBox(Leaf leaf){return true;}
        @Override public int getRenderDistance(){return RenderDistance.blocks();}
        @Override public void render(Leaf leaf,float tick,MatrixStack m,VertexConsumerProvider out,int light,int overlay){
            var s=leaf.getCachedState();boolean odd=s.getBlock() instanceof OddLift;
            if(odd?s.get(mtr.block.ITripleBlock.ODD):!(s.getBlock() instanceof Lift))return;
            boolean right=s.get(IBlock.SIDE)==IBlock.EnumSide.RIGHT;
            String id=(odd?"lift_odd_":"lift_")+(right?"right":"left")+(s.get(IBlock.HALF)==DoubleBlockHalf.UPPER?"_top":"_bottom");
            m.push();try{
                var draw=new Draw(m,out,light,overlay);draw.orient(s.get(HorizontalFacingBlock.FACING).getOpposite());
                float travel=MathHelper.clamp(leaf.getOpen(mtr.MTRClient.getLastFrameDuration()),0,.75f);
                if(odd)travel*=5f/3;
                m.translate(right?travel:-travel,0,0);
                draw.mesh(id);draw.paint(id+"_glass",null,true);
            }finally{m.pop();}
        }
    }
    private record Sticker(SignStyle style,long expires,Identifier texture){}
    private final WeakHashMap<Part,Sticker> stickers=new WeakHashMap<>();
    private static int color(Part part,int line){
        var style=part.style;int rgb=switch(style.mode()){
            case 0->dev.js.mtrheadlight.pole.PoleColors.resolve(part.getWorld(),part.getPos());
            case 1->line!=0?line:dev.js.mtrheadlight.pole.PoleColors.resolveLine(part.getWorld(),part.getPos());
            default->style.rgb();
        };
        return rgb==0?style.rgb():rgb&0xffffff;
    }
    private Identifier sticker(Part part){
        var w=part.getWorld();long now=w.getTime();var style=part.style;var cached=stickers.get(part);
        if(cached!=null && cached.style.equals(style) && now<cached.expires && now+20>=cached.expires)return cached.texture;
        String name="";int rgb=0;
        if(style.route()==0){
            var line=FuzhouService.fixed(w,part.getPos(),PanelSelection.AUTO);if(!line.stops().isEmpty()){name=line.name();rgb=line.rgb();}
        }else for(var route:ClientData.ROUTES)if(route.id==style.route() && !route.isHidden){name=route.name;rgb=route.color&0xffffff;break;}
        String label=name==null || name.isBlank()?"1号线|Line 1":name;
        int tint=color(part,rgb),angle=style.option();
        String key="xm_floor/"+java.util.UUID.nameUUIDFromBytes(label.getBytes(java.nio.charset.StandardCharsets.UTF_8))+"_"+tint+"_"+angle;
        var texture=FuzhouService.sign(key,()->StationArtwork.transfer(label,tint,angle));
        if(texture!=null)stickers.put(part,new Sticker(style,now+20,texture));return texture;
    }
    @Override public void render(Part e,float tick,MatrixStack m,VertexConsumerProvider out,int light,int overlay){
        var w=e.getWorld();var s=e.getCachedState();if(w==null)return;
        var kind=s.getBlock() instanceof Single a?a.kind:s.getBlock() instanceof Tall b?b.kind:null;
        if(kind==null)return;
        var d=s.get(HorizontalFacingBlock.FACING);var pos=e.getPos();
        m.push();try{
            var draw=new Draw(m,out,light,overlay);draw.orient(d);
            switch(kind){
                case FIRE->draw.mesh("fire_cart");
                case POST->{
                    boolean cap=false;
                    for(var dir:Direction.Type.HORIZONTAL){
                        var side=w.getBlockState(pos.offset(dir));
                        if(side.getBlock() instanceof Single bar && bar.kind==Kind.CROSSBAR && side.get(HorizontalFacingBlock.FACING).getAxis()!=dir.getAxis()){cap=true;break;}
                    }
                    if(cap && !w.getBlockState(pos.up()).isOf(s.getBlock()))m.scale(1,1.22f/16,1);
                    draw.mesh("post");
                }
                case CROSSBAR->{
                    draw.mesh("crossbar");
                    for(int k=0;k<2;k++){
                        var other=w.getBlockState(pos.offset(k==0?d.rotateYClockwise():d.rotateYCounterclockwise()));
                        if(other.getBlock() instanceof Single post && post.kind==Kind.POST){
                            m.push();if(k==1){m.translate(1,0,1);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));}
                            draw.mesh("crossbar_link");m.pop();
                        }
                    }
                }
                case TRANSFER->draw.paint("transfer",sticker(e),false);
                case AED->{draw.mesh("aed");draw.paint("aed_glass",null,true);}
                case SOLID->{draw.mesh("bin_solid");contents(draw,s.get(BinFill.FILLED),false);}
                case WINDOW->{draw.mesh("bin_window");contents(draw,s.get(BinFill.FILLED),false);draw.paint("bin_window_glass",null,true);}
                case BENCH,LEFT,MIDDLE,RIGHT->{
                    draw.mesh("seat");
                    if(kind!=Kind.MIDDLE){
                        m.push();m.translate(kind==Kind.LEFT?.32:kind==Kind.RIGHT?-.32:0,0,0);draw.mesh("leg");m.pop();
                    }
                    if(kind==Kind.LEFT || kind==Kind.MIDDLE)draw.mesh("arm");
                }
                case MAP->{
                    draw.mesh("map");var line=FuzhouService.fixed(w,pos,e.selection());
                    var id=FuzhouService.sign("xm_map/"+line.key(),()->StationArtwork.map(line));
                    if(id!=null)draw.paint("map_face",id,false);
                }
                case NAME->{
                    long now=w.getTime();var layout=layouts.get(e);
                    if(layout==null || layout.choice()!=e.selection() || now>=layout.expires() || layout.expires()>now+8){
                        var panel=StationFixtures.panel(w,pos,s);String name="";
                        var anchor=panel.origin();
                        if(w.getBlockEntity(anchor) instanceof Part root){
                            var station=RailwayData.getStation(ClientData.STATIONS,ClientData.DATA_CACHE,anchor.offset(panel.right(),panel.width()/2).up(panel.height()/2));
                            if(station!=null && station.name!=null)name=station.name;
                            if(root.selection().route()!=0)name=FuzhouService.fixed(w,anchor,root.selection()).stop(0);
                        }
                        String key="xm_name/"+java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8))+"_"+panel.width()+"_"+panel.height();
                        layout=new Layout(now+8,panel,name,key,e.selection());
                        for(var cell:panel.cells())if(w.getBlockEntity(cell) instanceof Part tile)
                            layouts.put(tile,new Layout(now+8,panel,name,key,tile.selection()));
                    }
                    var panel=layout.panel();if(!pos.equals(panel.origin()))return;
                    String label=layout.label();
                    int tint=color(e,0),language=e.style.option();
                    var id=FuzhouService.sign(layout.key()+"_"+tint+"_"+language,()->StationArtwork.name(label,panel.width(),panel.height(),tint,language));
                    if(id!=null){m.scale(panel.width(),panel.height(),1);draw.paint("name_face",id,true);}
                }
            }
        }finally{m.pop();}
    }
}
