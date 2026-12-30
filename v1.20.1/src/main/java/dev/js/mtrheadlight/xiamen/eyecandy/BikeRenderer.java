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
    // OBJ paragraphs are one-based. Keep the basket, mudguards, QR plate and fork fixed.
    static Parts split(RawMesh source){
        List<List<RawMesh.Quad>> pieces=new ArrayList<>();
        for(int i=0;i<6;i++)pieces.add(new ArrayList<>());
        for(RawMesh.Quad q:source.quads()){
            int id=q.paragraph()-1;
            int group=id<0?0:id<39?1:id<78?2:switch(id){case 231,232,233,235,236 -> 3;case 234 -> 4;case 237 -> 5;default -> 0;};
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
        RawMesh[] parts=new RawMesh[6];
        for(int i=0;i<parts.length;i++)parts[i]=new RawMesh(source.texture(),pieces.get(i).toArray(RawMesh.Quad[]::new));
        return new Parts(source,parts);
    }
    static void draw(EyecandyEntry entry,RawMesh source,MatrixStack m,VertexConsumerProvider out,int light,int overlay,float roll){
        if(source==null)return;
        Parts model=CACHE.get(entry.key());
        if(model==null || model.source!=source){model=split(source);CACHE.put(entry.key(),model);}
        VertexConsumer buffer=out.getBuffer(RawModelRenderer.cutoutLayer(source));
        for(int part=0;part<model.meshes.length;part++){
            m.push();
            if(part>0 && roll!=0){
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
    @Override public void render(SharedBike bike,float yaw,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-MathHelper.lerpAngleDegrees(delta,bike.prevYaw,bike.getYaw())));
        m.translate(-.5,0,-.5);
        var entry=EyecandyBlocks.block(bike.style()).entry();
        draw(entry,EyecandyBlocks.mesh(entry),m,out,light,OverlayTexture.DEFAULT_UV,bike.rotationAt(delta));
        m.pop();super.render(bike,yaw,delta,m,out,light);
    }
}
