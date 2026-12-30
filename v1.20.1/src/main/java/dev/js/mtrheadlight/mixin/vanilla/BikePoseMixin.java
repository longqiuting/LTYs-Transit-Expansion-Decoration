package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.xiamen.eyecandy.SharedBike;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla biped fallback only. Custom renderers keep their own mount animations. */
@Mixin(BipedEntityModel.class)
abstract class BikePoseMixin {
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("TAIL"),require=0)
    private void lted$ride(LivingEntity who,float stride,float speed,float age,float yaw,float pitch,CallbackInfo ci){
        if(!(who instanceof PlayerEntity) || !(who.getVehicle() instanceof SharedBike bike))return;
        BipedEntityModel<?> model=(BipedEntityModel<?>)(Object)this;
        float phase=bike.rotationAt(MathHelper.clamp(age-who.age,0F,1F))*.5F;
        float lift=.18F*MathHelper.sin(phase+.6F);
        model.rightLeg.pitch=-.77F+lift;model.leftLeg.pitch=-.77F-lift;
        model.rightLeg.yaw=.16F;model.leftLeg.yaw=-.16F;
        model.rightLeg.roll=model.leftLeg.roll=0;
        if(!who.isUsingItem() && !who.handSwinging){
            model.leftArm.pitch=model.rightArm.pitch=-1.06F;
            model.leftArm.yaw=.10F;model.rightArm.yaw=-.10F;
            model.leftArm.roll=model.rightArm.roll=0;
        }
    }
}
