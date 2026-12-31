package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.railing.RopeIconCache;
import dev.js.mtrheadlight.railing.RopeIconPickScreen;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlockEntity;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDef;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdGlassBlock;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDoorBlock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;
import java.util.List;

public final class BrtRenderer implements BlockEntityRenderer<BrtFitting.Part> {
    private static final Identifier NO_CROSSING=new Identifier("mtrlte","textures/block/brt_no_crossing.png");
    public static void register() {
        BlockEntityRendererRegistry.register(BrtFitting.type,context -> new BrtRenderer());
        ClientPlayNetworking.registerGlobalReceiver(BrtFitting.ROUTE_OPEN,(client,handler,buf,responseSender)->{
            var pos=buf.readBlockPos();long route=buf.readLong(),platform=buf.readLong();int page=buf.readInt();int mode=buf.readByte();
            client.execute(()->client.setScreen(new PanelRouteScreen(pos,route,platform,page,mode)));
        });
        ClientPlayNetworking.registerGlobalReceiver(BrtFitting.OPEN,(client, handler, buf, responseSender) -> {
            BlockPos pos=buf.readBlockPos();String current=buf.readString(256);boolean logo=buf.readBoolean();
            client.execute(() -> client.setScreen(new RopeIconPickScreen(null,selected -> {
                String value=selected==null?"":selected.toString();
                if(!BrtFitting.validAd(value)) {
                    if(client.player!=null) client.player.sendMessage(Text.translatable("screen.mtrlte.brt_invalid_ad"),false);
                    return;
                }
                var packet=PacketByteBufs.create();packet.writeBlockPos(pos);packet.writeString(value,256);
                ClientPlayNetworking.send(BrtFitting.SAVE,packet);
                client.setScreen(null);
            },Text.translatable(logo?"screen.mtrlte.barrier_logo":"screen.mtrlte.brt_ad"),current.isEmpty()?null:Identifier.tryParse(current))));
        });
    }
    @Override public boolean rendersOutsideBoundingBox(BrtFitting.Part part) { return true; }
    @Override public int getRenderDistance() { return RenderDistance.blocks(); }
    @Override public boolean isInRenderDistance(BrtFitting.Part part,net.minecraft.util.math.Vec3d camera) {
        return RenderDistance.inRange(part,camera);
    }
    private record Draw(MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        void begin(Direction facing) {
            m.push();m.translate(.5,0,.5);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-facing.getOpposite().asRotation()));
            m.translate(-.5,0,-.5);
        }
        void mesh(String name) { mesh(name,false,false); }
        void mesh(String name,boolean glass,boolean lit) {
            var model=RawModelJson.get(RawModelJson.id("brt_"+name));
            if(model==null)return;
            if(glass)RawModelRenderer.render(m,out.getBuffer(RenderLayer.getEntityTranslucentCull(model.texture())),model,light,overlay,false,1,1,1,.14f);
            else RawModelRenderer.render(m,out.getBuffer(RawModelRenderer.cutoutLayer(model)),model,light,overlay,lit);
        }
        void image(Identifier id,float x,float end,float y,float top,float z,float u,float u1) {
            m.push();m.scale(1/16f,1/16f,1/16f);
            CornerRenderer.face(m,out,id,0xffffff,x,end,y,top,z,u,u1,light);m.pop();
        }
    }
    public static void door(FangsuPsdDef def,float progress,Direction facing,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        Draw draw=new Draw(m,out,light,overlay);draw.begin(facing);
        var motion=def.motions().get(0);
        String name=def.id().substring("fangsu_psd_".length());
        if(motion.pivot()!=null && motion.angle()!=0) {
            float[] p=motion.pivot();
            m.translate(p[0]/16,0,p[2]/16);m.multiply(RotationAxis.POSITIVE_Y.rotation(motion.angle()*progress));
            m.translate(-p[0]/16,0,-p[2]/16);
        } else m.translate(motion.step()*progress,0,0);
        draw.mesh(name);draw.mesh(name+"_pane",true,false);m.pop();
    }
    static void end(World world,BlockPos pos,BrtEnd gate,Direction facing,float angle,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        Draw draw=new Draw(m,out,light,overlay);draw.begin(facing);
        String side=gate.left?"left":"right";
        for(int sign=-1;sign<=1;sign+=2){
            if(gate.corner() && gate.left==(sign<0))continue;
            var n=world.getBlockState(pos.offset(facing.rotateYClockwise(),sign));
            if(n.getBlock() instanceof FangsuPsdDoorBlock && dev.js.mtrheadlight.xiamen.fangsu.BrtUpper.high(n.getBlock())
                    && n.get(BrtFitting.FACING)==facing)draw.mesh(sign<0?"jamb_left":"jamb_right");
        }
        if(gate.kind!=BrtEnd.Kind.GATE){
            String front=gate.corner()?"corner_front_"+side:"end_wall";
            draw.mesh(front);draw.mesh(front+"_pane",true,false);
            if(gate.corner()){
                draw.mesh("return_post_"+side);
                if(gate.moving()){
                    double x=(gate.left?BrtEnd.DEPTH:16-BrtEnd.DEPTH)/16,z=BrtEnd.CORNER_PIN/16;
                    m.translate(x,0,z);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(gate.left?angle:-angle));m.translate(-x,0,-z);
                }
                String panel=(gate.moving()?"return_gate_":"return_wall_")+side;
                draw.mesh(panel);draw.mesh(panel+"_pane",true,false);
            }
            m.pop();return;
        }
        draw.mesh("end_frame_"+side);
        double x=(gate.left?BrtEnd.PIN:16-BrtEnd.PIN)/16,z=BrtEnd.DEPTH/16;
        m.translate(x,0,z);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(gate.left?-angle:angle));m.translate(-x,0,-z);
        draw.mesh("end_"+side);draw.mesh("end_"+side+"_pane",true,false);m.pop();
    }
    public static void glass(String left,String right,Direction facing,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        Draw draw=new Draw(m,out,light,overlay);draw.begin(facing);
        draw.mesh("glass_left_"+left);draw.mesh("glass_right_"+right);
        draw.mesh("glass_inner_left",true,false);
        draw.mesh("glass_inner_right",true,false);
        m.pop();
    }
    public static void fixture(EyecandyBlockEntity entity,String key,Direction facing,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        Draw draw=new Draw(m,out,light,overlay);draw.begin(facing);
        if(RailHeight.low(entity.getCachedState()))m.translate(0,-.5,0);
        String name=key.substring("xiamen_brt_".length());
        if(name.equals("railing_corner") && entity.getCachedState().get(RailHeight.INNER))name="railing_inner_corner";
        draw.mesh(name);
        if(name.startsWith("railing")) {
            if(name.equals("railing_middle"))draw.image(NO_CROSSING,1.35f,14.65f,8.48f,11.84f,4.14f,0,1);
            draw.mesh(name.equals("railing_inner_corner")?"rail_inner_corner_pane":name.endsWith("corner")?"rail_corner_pane":"rail_pane",true,false);
        } else {
            boolean led=entity.isLit();
            draw.mesh(name+(led?"_on":"_off"),false,led);
            String source=entity.advert();
            if(!source.isEmpty()) {
                Identifier image=RopeIconCache.frameOf(source,System.currentTimeMillis());
                if(image!=null) {
                    float aspect=(float)RopeIconCache.pixelAspect(source);
                    if(!Float.isFinite(aspect)||aspect<=0)aspect=1;
                    boolean hqu=name.startsWith("hqu");
                    float base=hqu?1.35f:7.64f,top=hqu?19.45f:20.21f,c=(top+base)/2;
                    float width=Math.min(hqu?13.7f:13.36f,(top-base)*aspect),height=width/aspect;
                    // One no-cull plane at the platform lip. The same UVs read mirrored from the road.
                    draw.image(image,8-width/2,8+width/2,c-height/2,c+height/2,5.83f,0,1);
                }
            }
        }
        m.pop();
    }
    @Override public void render(BrtFitting.Part part,float tick,MatrixStack m,VertexConsumerProvider out,int light,int overlay) {
        World world=part.getWorld();BlockState state=part.getCachedState();
        if(world==null || !(state.getBlock() instanceof BrtFitting b))return;
        Draw draw=new Draw(m,out,light,overlay);Direction facing=state.get(BrtFitting.FACING);
        draw.begin(facing);
        boolean tall=b.kind.equals("fascia") && BrtFitting.extended(world,part.getPos());
        if(tall || RailHeight.low(state))m.translate(0,-.5,0);
        if(b.sign)m.translate(0,0,-3.05/16);
        if(b.kind.startsWith("barrier_") && !b.right) {
            Identifier logo=part.logo.isEmpty()?XiamenLogo.plaque():RopeIconCache.frameOf(part.logo,System.currentTimeMillis());
            if(logo!=null) {
                float a=part.logo.isEmpty()?1:(float)RopeIconCache.pixelAspect(part.logo);
                if(!(a>0)||!Float.isFinite(a))a=1;
                float w=Math.min(3.15f,3.08f*a),h=w/a;
                draw.image(logo,16-w,16+w,9.6f-h,9.6f+h,8.19f,0,1);
                draw.image(logo,16-w,16+w,9.6f-h,9.6f+h,7.81f,1,0);
            }
        }
        if(b instanceof PerforatedRail rail) {
            if(state.get(PerforatedRail.ON_STAIR))m.translate(0,-1,0);
            draw.mesh(rail.mesh(state,world,part.getPos()));
        } else draw.mesh(tall?"fascia_tall":b.sign?"sign":b.kind);
        if(b.sign || b.kind.equals("fascia"))panel(draw,world,part,b,facing,state.get(BrtFitting.REVERSE));
        m.pop();
    }
    private static boolean doorLamp(World world,BlockPos pos) {
        return world.getBlockEntity(pos) instanceof FangsuPsdDoorBlock.FangsuPsdDoorEntity e && e.lampOn(world.getTime());
    }
    private static void lamp(Draw draw,World world,BlockPos pos,Direction facing,boolean left,boolean end) {
        BlockPos other=pos.offset(facing.rotateYClockwise(),left?1:-1);
        BlockState header=world.getBlockState(other),adjacent=world.getBlockState(other.down(3));
        boolean pair=header.isOf(world.getBlockState(pos).getBlock()) && header.get(BrtFitting.FACING)==facing
                && (end ? adjacent.getBlock() instanceof BrtEnd gate && gate.kind==BrtEnd.Kind.GATE && gate.left!=left
                        : adjacent.getBlock() instanceof FangsuPsdDoorBlock door && door.def().id().endsWith(left?"high_right":"high_left"))
                && adjacent.get(BrtFitting.FACING)==facing;
        if(pair&&!left)return;
        boolean on=end ? world.getBlockState(pos.down(3)).get(CornerGlass.OPEN) || pair && adjacent.get(CornerGlass.OPEN)
                : doorLamp(world,pos.down(3)) || pair && doorLamp(world,other.down(3));
        draw.m.push();
        if(pair)draw.m.translate(.5,0,0);
        draw.mesh(on?"lamp_on":"lamp_off",false,on);
        draw.m.pop();
    }
    private static void panel(Draw draw,World world,BrtFitting.Part part,BrtFitting b,Direction f,boolean reverse) {
        BlockPos pos=part.getPos();
        Direction east=f.rotateYClockwise();
        int span=1,slice=0;
        String kind;
        if(b.sign) {
            kind=b.kind.substring(0,b.kind.indexOf('_'));span=2;slice=b.right?1:0;
        } else if(world.getBlockState(pos.down(3)).getBlock() instanceof BrtEnd end) {
            if(end.corner()){
                draw.mesh(end.left?"fascia_return_left":"fascia_return_right");
                if(end.moving()){
                    boolean on=world.getBlockState(pos.down(3)).get(CornerGlass.OPEN);
                    draw.m.push();
                    draw.m.translate(.5,0,.5);
                    draw.m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(end.left?90:-90));
                    draw.m.translate(-.5+(end.left?-.175:.175),0,-.5);
                    draw.mesh(on?"lamp_on":"lamp_off",false,on);
                    draw.image(CornerRenderer.LABELS[part.getCachedState().get(StandaloneEnd.LABEL)],3.2f,12.8f,6.1f,8.5f,5.624f,0,1);
                    draw.m.pop();
                }
                return;
            }
            if(!end.moving())return;
            lamp(draw,world,pos,f,end.left,true);
            draw.image(CornerRenderer.LABELS[part.getCachedState().get(StandaloneEnd.LABEL)],2,14,5.8f,8.8f,5.624f,0,1);
            return;
        } else if(world.getBlockState(pos.down(3)).getBlock() instanceof FangsuPsdDoorBlock door) {
            kind=door.def().id().endsWith("left")?"destination":"next";
            lamp(draw,world,pos,f,kind.equals("destination"),false);
        } else {
            kind="paper";
            // Only split exceptionally long runs, keeping a single bounded texture per group.
            long time=world.getTime();
            if(time>=part.checkAt || part.checkAt>time+10) {
                var run=b.run(world,pos,f);
                part.slice=run.slice();part.span=run.width();
                part.checkAt=time+10;
            }
            slice=part.slice;span=part.span;
            if(span==1 && world.getBlockState(pos.down(3)).getBlock() instanceof FangsuPsdGlassBlock)return;
        }
        BlockPos origin=pos.offset(east,kind.equals("next")?-1:-slice);
        FuzhouService.ensureWorld(world);
        if(kind.equals("next") && (!world.isChunkLoaded(origin) || !world.getBlockState(origin).isOf(b)
                || world.getBlockState(origin).get(BrtFitting.FACING)!=f
                || !(world.getBlockState(origin.down(3)).getBlock() instanceof FangsuPsdDoorBlock left)
                || !left.def().id().endsWith("high_left")))origin=pos;
        var config=world.isChunkLoaded(origin)?PanelSelection.at(world,origin):part.selection();
        long now=world.getTime();
        long platform=config.route()!=0?config.platform():FuzhouService.platformAt(world,origin.down(b.sign?0:3));
        var candidates=config.route()==0?FuzhouService.linesForPlatform(platform,now):List.<FuzhouService.Line>of();
        var line=config.route()!=0?PanelRouteScreen.resolve(config.route(),platform,now):candidates.isEmpty()?null:candidates.get(0);
        var network=line!=null && kind.equals("map")?BrtNetwork.at(platform,line,now,config.page()):null;
        int page=line==null?0:config.page()%line.transferPages();
        int width=span*640,height=b.sign?360:540;
        String key="brt/"+kind+"_"+width+"_"+reverse+"_"+(line==null?"empty":line.key())+"_"+(network!=null?network.key():page);
        Identifier image=FuzhouService.sign(key,()->{
            List<BrtSigns.Route> routes=network!=null?network.routes():line==null?List.of():List.of(new BrtSigns.Route(line.name(),line.rgb(),line.stops(),line.current(),line.transfers(page)));
            return BrtSigns.paint(kind,routes,reverse,width,height);
        });
        draw.image(image,0,16,b.sign?3.45f:.88f,b.sign?12.55f:13.82f,b.sign?4.924f:5.624f,(float)slice/span,(float)(slice+1)/span);
    }
}
