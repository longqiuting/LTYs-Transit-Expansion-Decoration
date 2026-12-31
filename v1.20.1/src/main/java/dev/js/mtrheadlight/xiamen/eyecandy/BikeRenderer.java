package dev.js.mtrheadlight.xiamen.eyecandy;

import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import java.util.*;

public final class BikeRenderer extends EntityRenderer<SharedBike> {
    public BikeRenderer(EntityRendererFactory.Context context){super(context);shadowRadius=.49F;}
    @Override public Identifier getTexture(SharedBike bike){return EyecandyBlocks.block(bike.style()).entry().texture();}
    private static final Map<String,Parts> CACHE=new HashMap<>();
    record Parts(RawMesh source,RawMesh[] meshes){}
    // OBJ paragraphs are one-based. Wheel 1 is the front. Its guard, fork, basket and bars steer without spinning.
    static Parts split(RawMesh source){
        List<List<RawMesh.Quad>> pieces=new ArrayList<>();
        for(int i=0;i<7;i++)pieces.add(new ArrayList<>());
        for(RawMesh.Quad q:source.quads()){
            int id=q.paragraph()-1;
            int group=id<0?0:id<39?1:id<78?2:switch(id){case 231,232,233,235,236 -> 3;case 234 -> 4;case 237 -> 5;default -> 0;};
            if(id>=78 && id<=134 || id==217 || id==218 || id==223 || id>=239 && id<=245
                    || id>=247 && id<=248 || id>=256 && id<=273 || id>=283 && id<=317 || id==319 || id==320)group=6;
            // Widen the rims and spokes together. Thicken the two main frame tubes.
            float width=group==1 || group==2?2.05F:id==227?1.38F:id==238?2.3F:1;
            if(width!=1){
                float[][] pos=new float[4][];
                for(int i=0;i<4;i++){
                    float[] v=q.pos()[i];pos[i]=new float[]{8+(v[0]-8)*width,v[1],v[2]};
                }
                q=new RawMesh.Quad(pos,q.uv(),q.normal(),q.shade(),q.fullBright(),q.group(),q.paragraph());
            }
            pieces.get(group).add(q);
        }
        RawMesh[] parts=new RawMesh[pieces.size()];
        for(int i=0;i<parts.length;i++)parts[i]=new RawMesh(source.texture(),pieces.get(i).toArray(RawMesh.Quad[]::new));
        return new Parts(source,parts);
    }
    static void draw(EyecandyEntry entry,RawMesh source,MatrixStack m,VertexConsumerProvider out,int light,int overlay,float roll){
        draw(entry,source,m,out,light,overlay,roll,0);
    }
    private static void draw(EyecandyEntry entry,RawMesh source,MatrixStack m,VertexConsumerProvider out,int light,int overlay,float roll,float steering){
        if(source==null)return;
        Parts model=CACHE.get(entry.key());
        if(model==null || model.source!=source){model=split(source);CACHE.put(entry.key(),model);}
        VertexConsumer buffer=out.getBuffer(RawModelRenderer.cutoutLayer(source));
        for(int part=0;part<model.meshes.length;part++){
            m.push();
            if((part==1 || part==6) && steering!=0){
                // Tilt the steering axis through the headset and front hub, then spin in fork space.
                m.translate(.5,.34375,.5-.6758);
                m.multiply(RotationAxis.POSITIVE_X.rotation(.41f));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-steering));
                m.multiply(RotationAxis.POSITIVE_X.rotation(-.41f));
                m.translate(-.5,-.34375,.6758-.5);
            }
            if(part>0 && part<6 && roll!=0){
                float z=part==1?-.6758F:part==2?.6367F:0;
                float turn=part<=2?-roll:-roll*.5F;
                m.translate(.5,.34375,.5+z);
                m.multiply(RotationAxis.POSITIVE_X.rotation(turn));
                m.translate(-.5,-.34375,-.5-z);
                if(part>=4){
                    double y=part==4?.275:.40,pz=part==4?.4:.5875;
                    m.translate(0,y,pz);m.multiply(RotationAxis.POSITIVE_X.rotation(-turn));m.translate(0,-y,-pz);
                }
            }
            RawModelRenderer.render(m,buffer,model.meshes[part],light,overlay);
            m.pop();
        }
    }
    @Override public boolean shouldRender(SharedBike entity,net.minecraft.client.render.Frustum view,double x,double y,double z){
        // A fast train can move beyond the stale server bounding box between updates.
        return dev.js.mtrheadlight.xiamen.TowRenderer.visible(entity,entity.holderId(),view) || super.shouldRender(entity,view,x,y,z);
    }
    @Override public void render(SharedBike bike,float yaw,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        m.push();yaw=dev.js.mtrheadlight.xiamen.TowRenderer.align(bike,bike.holderId(),yaw,delta,m,out,light);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-(bike.holderId() < -1?yaw:MathHelper.lerpAngleDegrees(delta,bike.prevYaw,bike.getYaw()))));
        m.translate(-.5,0,-.5);
        var entry=EyecandyBlocks.block(bike.style()).entry();
        draw(entry,EyecandyBlocks.mesh(entry),m,out,light,OverlayTexture.DEFAULT_UV,bike.rotationAt(delta),bike.steerAt(delta));
        m.pop();super.render(bike,yaw,delta,m,out,light);
    }
}
