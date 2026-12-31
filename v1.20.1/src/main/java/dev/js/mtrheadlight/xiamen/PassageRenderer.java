package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import mtr.client.IDrawing;
import mtr.client.ClientData;
import mtr.client.ClientCache;
import mtr.block.BlockRailwaySign.SignType;
import mtr.data.IGui.HorizontalAlignment;
import mtr.render.RenderRailwaySign;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** The ceiling version keeps MTR's original text origin. A beam-mounted panel is flush with the block above. */
final class PassageRenderer extends RenderRailwaySign<HangingSign.Face> {
    PassageRenderer(BlockEntityRendererFactory.Context context){super(context.getRenderDispatcher());}
    @Override public void render(HangingSign.Face face,float tick,MatrixStack m,VertexConsumerProvider out,int light,int overlay){
        var state=face.getCachedState();var world=face.getWorld();
        if(world==null || !(state.getBlock() instanceof HangingSign sign))return;
        var dir=state.get(HorizontalFacingBlock.FACING);var pos=face.getPos();var ids=face.getSignIds();
        if(sign.passage && world.getBlockState(pos.offset(dir.rotateYCounterclockwise())).getBlock()
                instanceof StationFixtures.Single post && post.kind==StationFixtures.Kind.POST){
            var link=RawModelJson.get(RawModelJson.id("xm_pid_link"));
            if(link!=null){
                m.push();m.translate(.5,0,.5);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-dir.getOpposite().asRotation()));m.translate(-.5,0,-.5);
                RawModelRenderer.render(m,out.getBuffer(RawModelRenderer.cutoutLayer(link)),link,light,overlay);
                m.pop();
            }
        }
        boolean empty=true;for(var id:ids)if(id!=null && !id.isBlank()){empty=false;break;}
        if(empty)return;
        // Both immediate and queued MTR layers must use the same local origin.
        var transforms=new StoredMatrixTransformations();
        java.util.function.Consumer<MatrixStack> orient=stack->{
            stack.translate(.5,(sign.passage?15.55:8.5)/16,.5);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-dir.asRotation()));
            stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180));
            stack.translate(sign.getXStart()/16d-.5,0,-.069);
        };
        transforms.add(stack->{stack.translate(pos.getX(),pos.getY(),pos.getZ());orient.accept(stack);});
        m.push();orient.accept(m);
        for(int i=0;i<ids.length;i++)if(ids[i]!=null && !ids[i].isBlank()){
            boolean flipLine=ids[i].equals(SignType.LINE_FLIPPED.toString());
            if(flipLine || ids[i].equals(SignType.LINE.toString())){
                drawLines(face,transforms,dir,i,flipLine);continue;
            }
            RenderRailwaySign.drawSign(m,out,transforms,MinecraftClient.getInstance().textRenderer,pos,ids[i],.5f*i,0,.5f,
                    getMaxWidth(ids,i,false),getMaxWidth(ids,i,true),face.getSelectedIds(),dir,0xff41474f,
                    (texture,x,y,size,flip)->RenderTrains.scheduleRender(texture,true,RenderTrains.QueuedRenderLayer.LIGHT_TRANSLUCENT,(stack,vertices)->{
                        transforms.transform(stack);
                        IDrawing.drawTexture(stack,vertices,x,y,size,size,flip?1:0,0,flip?0:1,1,dir,-1,15728880);
                        stack.pop();
                    }));
        }
        m.pop();
    }
    // MTR stores line selections as colours. A long sign's end may sit outside the station.
    private void drawLines(HangingSign.Face face,StoredMatrixTransformations transform,net.minecraft.util.math.Direction dir,int index,boolean flip){
        var selected=face.getSelectedIds();if(selected.isEmpty())return;
        var routes=new java.util.TreeMap<Integer,String>();
        var station=mtr.data.RailwayData.getStation(ClientData.STATIONS,ClientData.DATA_CACHE,face.getPos());
        if(station!=null)for(var line:ClientData.DATA_CACHE.getAllRoutesIncludingConnectingStations(station).values()){
            if(selected.contains((long)line.color) || selected.contains((long)(line.color&0xffffff)))routes.put(line.color&0xffffff,line.name);
        }
        for(var route:ClientData.ROUTES){
            int rgb=route.color&0xffffff;
            if(!route.isHidden && route.name!=null && (selected.contains(route.id) || selected.contains((long)route.color)
                    || selected.contains((long)rgb) || selected.contains((long)(rgb|0xff000000))))routes.putIfAbsent(rgb,route.name);
        }
        var icons=new java.util.ArrayList<ClientCache.DynamicResource>();float width=0;
        for(var route:routes.entrySet()){
            var icon=ClientData.DATA_CACHE.getRouteSquare(route.getKey(),route.getValue(),flip?HorizontalAlignment.RIGHT:HorizontalAlignment.LEFT);
            if(icon==null || icon.height<=0 || icon.width<=0)continue;
            icons.add(icon);width+=.435f*icon.width/icon.height+.018f;
        }
        if(icons.isEmpty())return;
        float room=.5f*(1+getMaxWidth(face.getSignIds(),index,!flip))-.04f;
        float scale=Math.min(1,room/width),h=.435f*scale,y=(.5f-h)/2;
        float cursor=.5f*index+(flip?.48f-width*scale:.02f);
        for(var icon:icons){
            float left=cursor,w=h*icon.width/icon.height;cursor+=w+.018f*scale;
            RenderTrains.scheduleRender(icon.resourceLocation,true,RenderTrains.QueuedRenderLayer.LIGHT_TRANSLUCENT,(stack,vertices)->{
                transform.transform(stack);
                IDrawing.drawTexture(stack,vertices,left,y,w,h,0,0,1,1,dir,-1,15728880);stack.pop();
            });
        }
    }
}
