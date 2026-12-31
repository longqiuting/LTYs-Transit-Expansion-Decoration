package dev.js.mtrheadlight.xiamen;

import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import java.util.*;

/** Server-owned lead. MTR floors move without being collision blocks. */
public final class VehicleTow {
    private final Entity vehicle;
    private UUID holder;
    private boolean returnLead;
    private Vec3d lastHolder;
    private int grace,missing;
    private boolean riding;
    public boolean anchored(){return riding && active();}
    private static final Map<PlayerEntity,Sample> samples=new WeakHashMap<>();
    private record Sample(long time,boolean aboard) {}
    public VehicleTow(Entity vehicle){this.vehicle=vehicle;}
    public boolean active(){return holder!=null;}
    public void write(NbtCompound tag){
        if(active()){tag.putUuid("Tow",holder);tag.putBoolean("Lead",returnLead);tag.putBoolean("TrainTow",riding);}
    }
    public void read(NbtCompound tag){
        holder=tag.containsUuid("Tow")?tag.getUuid("Tow"):null;
        returnLead=active() && tag.getBoolean("Lead");lastHolder=null;missing=0;
        riding=active() && tag.getBoolean("TrainTow");grace=riding?40:0;
    }
    public boolean controls(PlayerEntity p){return !active() || holder.equals(p.getUuid()) || p.isCreative();}
    public boolean interact(PlayerEntity p,Hand hand){
        var stack=p.getStackInHand(hand);
        if(!stack.isOf(Items.LEAD) && !(active() && p.isSneaking() && stack.isEmpty()))return false;
        if(!controls(p) || vehicle.hasPassengers() || p.isSpectator() || !p.isAlive() || p.squaredDistanceTo(vehicle)>36
                || !vehicle.getWorld().canPlayerModifyAt(p,vehicle.getBlockPos()))return true;
        if(!vehicle.getWorld().isClient){
            if(active())release();
            else {holder=p.getUuid();returnLead=!p.isCreative();if(returnLead)stack.decrement(1);}
        }
        return true;
    }
    public void release(){
        holder=null;lastHolder=null;grace=missing=0;riding=false;
        if(returnLead)vehicle.dropItem(Items.LEAD);returnLead=false;
    }
    private static boolean aboard(PlayerEntity p,boolean urgent){
        var world=p.getWorld();long time=world.getTime();var last=samples.get(p);
        if(last!=null && time>=last.time && time-last.time<(urgent && !last.aboard?1:6))return last.aboard;
        var data=mtr.data.RailwayData.getInstance(world);
        boolean riding=data!=null && data.isPlayerRidingAnyVehicle(p);
        samples.put(p,new Sample(time,riding));return riding;
    }
    static Vec3d offset(float yaw){return new Vec3d(0,0,-1.16).rotateY((float)Math.toRadians(-yaw));}
    /** Positive holder on foot, negative -(id+2) aboard. Zero id is valid. */
    public int tick(){
        var w=vehicle.getWorld();var p=w.getPlayerByUuid(holder);
        // A temporarily absent holder must not drop the cargo through an MTR floor.
        if(p==null){
            if(++missing<=60){vehicle.setVelocity(0,0,0);vehicle.fallDistance=0;return Integer.MIN_VALUE;}
            release();return -1;
        }
        missing=0;
        if(!p.isAlive() || p.isSpectator()){release();return -1;}
        Vec3d pos=p.getPos(),delta=vehicle.getPos().subtract(pos);
        double gap=delta.length(),step=lastHolder==null?0:lastHolder.squaredDistanceTo(pos);
        lastHolder=pos;
        boolean confirmed=aboard(p,!riding && (gap>2 || Math.abs(delta.y)>.5 || step>.36));
        // Keep the train anchor through brief gaps in MTR's passenger list
        // and during rapid motion before the first positive sample.
        if(confirmed)grace=40;
        else if(step>.49 && step<1024 && !p.hasVehicle() && (riding || !p.isOnGround()))grace=Math.max(grace,10);
        else if(grace>0)grace--;
        if(!confirmed && gap>(riding?64:12) && grace==0){release();return -1;}
        riding=grace>0;
        if(riding){
            float yaw=p.getYaw();var target=pos.add(offset(yaw));
            var cell=BlockPos.ofFloored(target);
            if(!w.getWorldBorder().contains(cell) || !w.isChunkLoaded(cell))target=pos;
            vehicle.setVelocity(0,0,0);vehicle.fallDistance=0;
            vehicle.setPosition(target);vehicle.setYaw(yaw);
            return -p.getId()-2;
        }
        double len=delta.horizontalLength(),speed=len>1.32?Math.min(p.hasVehicle()?2.3:.55,(len-1.32)*.55)/len:0;
        var move=new Vec3d(-delta.x*speed,p.hasVehicle()?MathHelper.clamp(-delta.y*.65,-1.2,1.2):Math.max(-2,vehicle.getVelocity().y-.08),-delta.z*speed);
        if(speed>0)vehicle.setYaw((float)Math.toDegrees(Math.atan2(-move.x,move.z)));
        if(w.isChunkLoaded(BlockPos.ofFloored(vehicle.getPos().add(move)))){
            vehicle.setVelocity(move);vehicle.move(MovementType.SELF,move);
            if(vehicle.isOnGround())vehicle.setVelocity(0,0,0);
        }
        return p.getId();
    }
}
