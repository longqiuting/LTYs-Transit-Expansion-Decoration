package dev.js.mtrheadlight.xiamen;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.*;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.*;
import net.minecraft.screen.*;
import net.minecraft.util.*;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.UUID;

/** Storage never leaves the cart. A tow is local to the current world and never loads chunks. */
final class FreightCart extends Entity {
    static EntityType<FreightCart> type;
    static Item item;
    private static final TrackedData<Integer> HOLDER=DataTracker.registerData(FreightCart.class,TrackedDataHandlerRegistry.INTEGER);
    private final VehicleTow tow=new VehicleTow(this);
    private int steps;
    private Vec3d target;
    private float heading;
    final SimpleInventory cargo=new SimpleInventory(27){
        @Override public boolean canPlayerUse(PlayerEntity p){return isAlive() && p.isAlive() && p.getWorld()==getWorld() && p.squaredDistanceTo(FreightCart.this)<=36;}
    };
    static Item register(){
        var id=new Identifier("mtrlte","xiamen_freight_cart");
        type=Registry.register(Registries.ENTITY_TYPE,id,FabricEntityTypeBuilder.<FreightCart>create(SpawnGroup.MISC,FreightCart::new)
                .dimensions(EntityDimensions.fixed(.84f,1.19f)).trackRangeBlocks(64).trackedUpdateRate(2).build());
        item=Registry.register(Registries.ITEM,id,new Item(new Item.Settings().maxCount(1)){
            @Override public ActionResult useOnBlock(ItemUsageContext c){
                var w=c.getWorld();var p=c.getPlayer();var at=c.getBlockPos().offset(c.getSide());
                if(p==null || !p.canModifyBlocks() || !w.canPlayerModifyAt(p,at) || !w.getWorldBorder().contains(at))return ActionResult.FAIL;
                var cart=new FreightCart(type,w);
                cart.refreshPositionAndAngles(at.getX()+.5,at.getY(),at.getZ()+.5,c.getHorizontalPlayerFacing().asRotation(),0);
                var bounds=cart.getBoundingBox().expand(.17,0,.17);
                if(!w.isSpaceEmpty(cart,bounds) || !w.getOtherEntities(cart,bounds,e->e instanceof FreightCart).isEmpty())return ActionResult.FAIL;
                if(!w.isClient){
                    if(!w.spawnEntity(cart))return ActionResult.FAIL;
                    if(!p.isCreative())c.getStack().decrement(1);
                }
                return ActionResult.success(w.isClient);
            }
        });
        return item;
    }
    FreightCart(EntityType<? extends FreightCart> kind,World world){super(kind,world);setStepHeight(1.01f);}
    @Override protected void initDataTracker(){dataTracker.startTracking(HOLDER,-1);}
    int holderId(){return dataTracker.get(HOLDER);}
    @Override public boolean canHit(){return isAlive();}
    @Override public ItemStack getPickBlockStack(){return new ItemStack(item);}
    @Override protected void writeCustomDataToNbt(NbtCompound tag){
        var stacks=DefaultedList.ofSize(27,ItemStack.EMPTY);
        for(int i=0;i<cargo.size();i++)stacks.set(i,cargo.getStack(i));
        Inventories.writeNbt(tag,stacks);
        tow.write(tag);
    }
    @Override protected void readCustomDataFromNbt(NbtCompound tag){
        var stacks=DefaultedList.ofSize(27,ItemStack.EMPTY);
        Inventories.readNbt(tag,stacks);
        for(int i=0;i<cargo.size();i++)cargo.setStack(i,stacks.get(i));
        tow.read(tag);
    }
    @Override public ActionResult interact(PlayerEntity p,Hand hand){
        if(!cargo.canPlayerUse(p)||p.isSpectator()||!getWorld().canPlayerModifyAt(p,getBlockPos()))return ActionResult.FAIL;
        if(getWorld().isClient)return ActionResult.SUCCESS;
        if(!tow.interact(p,hand))p.openHandledScreen(new SimpleNamedScreenHandlerFactory((sync,inv,user)->
                GenericContainerScreenHandler.createGeneric9x3(sync,inv,cargo),getDisplayName()));
        return ActionResult.CONSUME;
    }
    @Override public boolean damage(DamageSource source,float amount){
        if(getWorld().isClient || !isAlive() || amount<=0 || isInvulnerableTo(source))return false;
        if(source.getAttacker() instanceof PlayerEntity p){
            if(!p.canModifyBlocks() || !getWorld().canPlayerModifyAt(p,getBlockPos()) || !tow.controls(p))return false;
            if(!p.isCreative())dropItem(item);
        }else if(amount<4)return false;
        tow.release();ItemScatterer.spawn(getWorld(),getBlockPos(),cargo);cargo.clear();discard();return true;
    }
    @Override public void updateTrackedPositionAndAngles(double x,double y,double z,float yaw,float pitch,int ticks,boolean teleport){
        target=new Vec3d(x,y,z);heading=yaw;steps=squaredDistanceTo(target)>9?1:MathHelper.clamp(ticks,1,3);
    }
    @Override public void tick(){
        super.tick();var w=getWorld();
        if(w.isClient){
            if(steps>0){setPosition(getPos().lerp(target,1d/steps));setYaw(getYaw()+MathHelper.wrapDegrees(heading-getYaw())/steps--);}
            return;
        }
        if(tow.active()){
            int id=tow.tick();dataTracker.set(HOLDER,id);if(id!=-1)return;
        }else if(holderId()!=-1)dataTracker.set(HOLDER,-1);
        setVelocity(0,Math.max(-2,getVelocity().y-.08),0);move(MovementType.SELF,getVelocity());
        if(isOnGround())setVelocity(0,0,0);
    }
}
