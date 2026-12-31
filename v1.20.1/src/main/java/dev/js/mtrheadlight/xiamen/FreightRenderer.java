package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.rawmodel.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

final class FreightRenderer extends EntityRenderer<FreightCart> {
    FreightRenderer(EntityRendererFactory.Context ctx){super(ctx);shadowRadius=.48f;}
    @Override public Identifier getTexture(FreightCart e){return new Identifier("mtrlte","textures/block/xm_service.png");}
    @Override public boolean shouldRender(FreightCart entity,net.minecraft.client.render.Frustum view,double x,double y,double z){
        // A fast train can move beyond the stale server bounding box between updates.
        return dev.js.mtrheadlight.xiamen.TowRenderer.visible(entity,entity.holderId(),view) || super.shouldRender(entity,view,x,y,z);
    }
    @Override public void render(FreightCart cart,float yaw,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        var mesh=RawModelJson.get(RawModelJson.id("xm_freight_cart"));if(mesh==null)return;
        m.push();yaw=dev.js.mtrheadlight.xiamen.TowRenderer.align(cart,cart.holderId(),yaw,delta,m,out,light);m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));m.translate(-.5,0,-.5);
        RawModelRenderer.render(m,out.getBuffer(RawModelRenderer.cutoutLayer(mesh)),mesh,light,OverlayTexture.DEFAULT_UV);m.pop();
        super.render(cart,yaw,delta,m,out,light);
    }
}
