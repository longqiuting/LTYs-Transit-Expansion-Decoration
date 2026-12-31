package dev.js.mtrheadlight.xiamen;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.*;

public final class TowRenderer {
    public static boolean visible(Entity cart,int id,Frustum view){
        return id < -1 && id!=Integer.MIN_VALUE && cart.getWorld().getEntityById(-id-2) instanceof PlayerEntity rider
                && view.isVisible(rider.getBoundingBox().expand(2));
    }
    // Use the local rider's interpolated position between server updates, including on fast trains.
    public static float align(Entity cart,int id,float yaw,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        if(id==Integer.MIN_VALUE)return yaw;
        Vec3d shift=Vec3d.ZERO;
        if(id < -1 && cart.getWorld().getEntityById(-id-2) instanceof PlayerEntity rider){
            yaw=MathHelper.lerpAngleDegrees(delta,rider.prevYaw,rider.getYaw());
            shift=rider.getLerpedPos(delta).add(VehicleTow.offset(yaw)).subtract(cart.getLerpedPos(delta));
            m.translate(shift.x,shift.y,shift.z);
        }
        if(id!=-1 && cart.getWorld().getEntityById(id>=0?id:-id-2) instanceof PlayerEntity p){
            var from=new Vec3d(0,1.16,.61).rotateY((float)Math.toRadians(-yaw));
            var to=p.getLeashPos(delta).subtract(cart.getLerpedPos(delta)).subtract(shift);
            var vc=out.getBuffer(RenderLayer.getLeash());var pose=m.peek().getPositionMatrix();
            for(int i=0;i<=16;i++){
                double t=i/16d;var v=from.lerp(to,t).add(0,-.44*t*(1-t),0);
                for(int j=-1;j<=1;j+=2)vc.vertex(pose,(float)v.x+j*.014f,(float)v.y+j*.016f,(float)v.z)
                        .color(135,96,57,255).light(light).next();
            }
        }
        return yaw;
    }
}
