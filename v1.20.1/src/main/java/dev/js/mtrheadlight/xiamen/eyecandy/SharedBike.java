package dev.js.mtrheadlight.xiamen.eyecandy;

import dev.js.mtrheadlight.bind.MtrBalance;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.BlockState;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.UUID;
import dev.js.mtrheadlight.dashboard.DashboardSettings.BikeRates;
import dev.js.mtrheadlight.dashboard.DashboardState;

/** One placed bicycle becomes one server-owned vehicle on first rental. */
public final class SharedBike extends Entity {
    static EntityType<SharedBike> type;
    private static final TrackedData<String> STYLE=DataTracker.registerData(SharedBike.class,TrackedDataHandlerRegistry.STRING);
    // Blocks per server tick at 20 TPS, with a block treated as one metre.
    static final double MAX_SPEED=27.0/72.0;
    private UUID owner;
    private final dev.js.mtrheadlight.xiamen.VehicleTow tow=new dev.js.mtrheadlight.xiamen.VehicleTow(this);
    private static final TrackedData<Integer> HOLDER=DataTracker.registerData(SharedBike.class,TrackedDataHandlerRegistry.INTEGER);
    int holderId(){return dataTracker.get(HOLDER);}
    private BikeRates rates=BikeRates.DEFAULT;
    private record Quote(UUID bike,BlockPos pos,net.minecraft.registry.RegistryKey<World> world,int price,long expiry) {}
    private static final java.util.Map<PlayerEntity,Quote> quotes=new java.util.WeakHashMap<>();
    private UUID renter;
    private long started;
    private double speed;
    private boolean wrecked;
    private double targetX,targetY,targetZ;
    private float targetYaw;
    private int steps;
    private float oldRoll,roll,oldSteer,steer;
    private int nextBell;
    public static final Identifier BELL=new Identifier("mtrlte","bike_bell");
    private static final TrackedData<Float> STEER=DataTracker.registerData(SharedBike.class,TrackedDataHandlerRegistry.FLOAT);
    float steerAt(float fraction){return MathHelper.lerp(fraction,oldSteer,steer);}
    static float steerToward(float angle,float error){return angle+MathHelper.clamp(MathHelper.clamp(error,-32f,32f)-angle,-8f,8f);}
    static float turnBy(float angle,float error){
        return angle*error<=0?0:Math.copySign(Math.min(Math.abs(error),Math.abs(angle)*.31f),error);
    }

    public static void register(){
        type=Registry.register(Registries.ENTITY_TYPE,new Identifier("mtrlte","shared_bike"),
                FabricEntityTypeBuilder.<SharedBike>create(SpawnGroup.MISC,SharedBike::new)
                        .dimensions(EntityDimensions.fixed(.84F,1.25F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
        ServerPlayNetworking.registerGlobalReceiver(BELL,(server,player,handler,buf,responseSender)->{
            server.execute(()->{
                if(player.getVehicle() instanceof SharedBike bike && bike.getFirstPassenger()==player && player.isAlive()
                        && player.getUuid().equals(bike.renter) && bike.age>=bike.nextBell){
                    bike.nextBell=bike.age+9;
                    bike.getWorld().playSound(null,bike.getBlockPos(),net.minecraft.sound.SoundEvents.BLOCK_BELL_USE,
                            net.minecraft.sound.SoundCategory.PLAYERS,.68f,1.95f);
                }
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if(handler.player.getVehicle() instanceof SharedBike)handler.player.stopRiding();
        });
    }
    public SharedBike(EntityType<? extends SharedBike> kind,World world){
        super(kind,world);
        setStepHeight(1.01F);
    }
    @Override protected void initDataTracker(){dataTracker.startTracking(STYLE,"shared_bike");dataTracker.startTracking(HOLDER,-1);dataTracker.startTracking(STEER,0f);}
    String style(){return dataTracker.get(STYLE);}
    static boolean isBike(String key){return key.equals("shared_bike") || key.startsWith("shared_bike_");}
    @Override protected void writeCustomDataToNbt(NbtCompound nbt){
        tow.write(nbt);nbt.putString("Style",style());
        if(owner!=null)nbt.putUuid("Owner",owner);
        if(renter!=null){rates.write(nbt);nbt.putUuid("Renter",renter);nbt.putLong("Started",started);}
    }
    @Override protected void readCustomDataFromNbt(NbtCompound nbt){
        tow.read(nbt);String key=nbt.getString("Style");
        if(isBike(key) && EyecandyBlocks.block(key)!=null)dataTracker.set(STYLE,key);
        owner=nbt.containsUuid("Owner")?nbt.getUuid("Owner"):null;
        rates=BikeRates.read(nbt);
        renter=nbt.containsUuid("Renter")?nbt.getUuid("Renter"):null;
        started=nbt.getLong("Started");
    }
    static ActionResult take(World world,BlockPos pos,BlockState source,PlayerEntity player,String key){
        if(world.isClient)return ActionResult.SUCCESS;
        if(player.hasVehicle() || player.isSpectator() || !world.canPlayerModifyAt(player,pos)
                || !player.getAbilities().allowModifyWorld || world.getBlockState(pos)!=source)return ActionResult.FAIL;
        SharedBike bike=new SharedBike(type,world);
        bike.dataTracker.set(STYLE,key);
        bike.refreshPositionAndAngles(pos.getX()+.5,pos.getY(),pos.getZ()+.5,source.get(EyecandyBlock.FACING).asRotation(),0);
        boolean lead=player.getMainHandStack().isOf(net.minecraft.item.Items.LEAD);
        if((lead?player.squaredDistanceTo(bike)>36 || bike.hazardous():!bike.ready(player,true)) || !world.removeBlock(pos,false))return ActionResult.FAIL;
        // Validate the freed space after removing the decorative block's solid collision shape.
        if(world.getBlockCollisions(bike,bike.getBoundingBox().stretch(0,.71,0)).iterator().hasNext()){
            if(world.getBlockState(pos).isAir())world.setBlockState(pos,source);
            player.sendMessage(Text.translatable("bike.mtrlte.blocked"),true);return ActionResult.FAIL;
        }
        if(world.spawnEntity(bike) && !bike.isRemoved() && (lead?bike.tow.interact(player,Hand.MAIN_HAND):bike.begin(player)))return ActionResult.CONSUME;
        bike.discard();
        if(world.getBlockState(pos).isAir())world.setBlockState(pos,source);
        return ActionResult.FAIL;
    }
    private boolean ready(PlayerEntity p,boolean placedBlock){
        if(isRemoved() || wrecked || hasPassengers() || p.hasVehicle() || !p.isAlive() || p.isSpectator() || p.squaredDistanceTo(this)>36)return false;
        if(owner!=null && !owner.equals(p.getUuid())){p.sendMessage(Text.translatable("bike.mtrlte.private"),true);return false;}
        rates=owner==null?DashboardState.get(getWorld().getServer()).bikeRates():new BikeRates(0,0,0,0);
        boolean buying=owner==null && p.isSneaking();
        int price=buying?rates.buyout():rates.base();
        if(price>0 && MtrBalance.get(getWorld(),p)<price){p.sendMessage(Text.translatable("bike.mtrlte.poor",price),true);return false;}
        var last=quotes.remove(p);
        if(buying){
            var id=placedBlock?null:getUuid();var w=getWorld();
            if(last==null || !java.util.Objects.equals(last.bike(),id) || !last.pos().equals(getBlockPos())
                    || last.world()!=w.getRegistryKey() || last.price()!=price || w.getTime()>last.expiry()){
                quotes.put(p,new Quote(id,getBlockPos(),w.getRegistryKey(),price,w.getTime()+100));
                p.sendMessage(Text.translatable("bike.mtrlte.confirm",price),false);return false;
            }
        }
        // The original block includes the handlebars up to y=1.285. Test the full
        // vehicle volume only once that block is out of the world.
        if(hazardous() || (!placedBlock && !getWorld().isSpaceEmpty(this,
                new Box(getX()-.31,getY()+1,getZ()-.31,getX()+.31,getY()+1.96,getZ()+.31)))){
            p.sendMessage(Text.translatable("bike.mtrlte.blocked"),true);return false;
        }
        return true;
    }
    @Override public ActionResult interact(PlayerEntity p,Hand hand){
        if(hand!=Hand.MAIN_HAND)return ActionResult.PASS;
        if(getWorld().isClient)return ActionResult.SUCCESS;
        if(!tow.controls(p) || hasPassengers() || owner!=null && !owner.equals(p.getUuid()) && !p.isCreative())return ActionResult.FAIL;
        if(tow.interact(p,hand))return ActionResult.CONSUME;
        if(!ready(p,false) || !begin(p))return ActionResult.FAIL;
        tow.release();dataTracker.set(HOLDER,-1);return ActionResult.CONSUME;
    }
    private boolean begin(PlayerEntity p){
        boolean buying=owner==null && p.isSneaking();
        int price=buying?rates.buyout():rates.base();
        int before=MtrBalance.get(getWorld(),p);
        if((price>0 && before<price) || !p.startRiding(this))return false;
        if(price>0 && !MtrBalance.set(getWorld(),p,before-price)){p.stopRiding();return false;}
        renter=p.getUuid();started=getWorld().getTime();
        if(buying)owner=renter;
        if(owner==null)p.sendMessage(Text.translatable("bike.mtrlte.start",rates.base(),rates.extra(),rates.damage()),true);
        else if(buying)p.sendMessage(Text.translatable("bike.mtrlte.bought",price),false);
        return true;
    }
    static int fare(long ticks,BikeRates rates){
        long periods=ticks<=18000?0:Math.min(Integer.MAX_VALUE,1+(ticks-18001)/6000);
        return (int)Math.min(Integer.MAX_VALUE-rates.damage(),rates.base()+periods*rates.extra());
    }
    @Override protected void removePassenger(Entity passenger){
        super.removePassenger(passenger);
        if(getWorld().isClient || !(passenger instanceof PlayerEntity p) || !p.getUuid().equals(renter))return;
        renter=null;speed=0;dataTracker.set(STEER,0f);
        if(owner!=null)return;
        int cost=fare(getWorld().getTime()-started,rates),extra=cost-rates.base()+(wrecked?rates.damage():0);
        if(extra>0){
            long after=(long)MtrBalance.get(getWorld(),p)-extra;
            if(!MtrBalance.set(getWorld(),p,(int)Math.max(Integer.MIN_VALUE,after))){
                p.sendMessage(Text.translatable("bike.mtrlte.error"),false);return;
            }
        }
        p.sendMessage(Text.translatable(wrecked?"bike.mtrlte.damage":"bike.mtrlte.end",cost,rates.damage()),false);
    }
    @Override public boolean canHit(){return !isRemoved();}
    @Override public boolean canUsePortals(){return false;}
    @Override protected boolean canAddPassenger(Entity p){return p instanceof PlayerEntity && !hasPassengers() && !wrecked;}
    @Override public double getMountedHeightOffset(){return .46;}
    @Override protected void updatePassengerPosition(Entity passenger,Entity.PositionUpdater updater){
        if(!hasPassenger(passenger))return;
        double a=Math.toRadians(getYaw());
        updater.accept(passenger,getX()+.18*Math.sin(a),getY()+getMountedHeightOffset()+passenger.getHeightOffset(),getZ()-.18*Math.cos(a));
        passenger.setBodyYaw(getYaw());
    }
    @Override public ItemStack getPickBlockStack(){return new ItemStack(EyecandyBlocks.item(style()));}
    private boolean hazardous(){
        return isTouchingWater() || isInLava() || isOnFire() || !getWorld().getFluidState(getBlockPos()).isEmpty();
    }
    private void wreck(){
        if(wrecked || isRemoved() || getWorld().isClient)return;
        wrecked=true;
        tow.release();removeAllPassengers();discard();
    }
    @Override protected void tickInVoid(){wreck();}
    @Override public boolean damage(DamageSource source,float amount){
        if(isRemoved() || getWorld().isClient || amount<=0 || isInvulnerableTo(source))return false;
        if(source.getAttacker() instanceof PlayerEntity p){
            if(owner!=null && !owner.equals(p.getUuid()) && !p.isCreative())return false;
            if(!tow.controls(p) || hasPassengers() || !p.getAbilities().allowModifyWorld || !getWorld().canPlayerModifyAt(p,getBlockPos()))return false;
            if(!p.isCreative() && owner==null)dropStack(getPickBlockStack());
            tow.release();discard();return true;
        }
        if(hazardous() || amount>=4){wreck();return true;}
        return false;
    }
    @Override public void updateTrackedPositionAndAngles(double x,double y,double z,float yaw,float pitch,int ticks,boolean teleport){
        if(squaredDistanceTo(x,y,z)>9){steps=0;super.updateTrackedPositionAndAngles(x,y,z,yaw,pitch,ticks,teleport);return;}
        targetX=x;targetY=y;targetZ=z;targetYaw=yaw;steps=MathHelper.clamp(ticks,1,3);
    }
    public float rotationAt(float fraction){return MathHelper.lerp(fraction,oldRoll,roll);}
    private void animate(){
        oldSteer=steer;steer=steerToward(steer,dataTracker.get(STEER));
        oldRoll=roll;
        if(steps<=0)return;
        double x=(targetX-getX())/steps,y=(targetY-getY())/steps,z=(targetZ-getZ())/steps;
        setYaw(getYaw()+MathHelper.wrapDegrees(targetYaw-getYaw())/steps--);
        setPosition(getX()+x,getY()+y,getZ()+z);
        if(holderId() < -1)return;
        double a=Math.toRadians(getYaw());
        roll+=(float)((z*Math.cos(a)-x*Math.sin(a))/.34375);
        if(Math.abs(roll)>1000){float diff=roll%((float)Math.PI*4)-roll;roll+=diff;oldRoll+=diff;}
    }
    @Override public void tick(){
        super.tick();
        if(isRemoved())return;
        if(getWorld().isClient){animate();return;}
        if(!tow.anchored() && hazardous()){wreck();return;}
        if(tow.active() && !hasPassengers()){
            int id=tow.tick();dataTracker.set(HOLDER,id);if(id!=-1)return;
        }else if(holderId()!=-1)dataTracker.set(HOLDER,-1);
        // Keep the server authoritative. Vanilla sends the rider's input without a custom packet.
        if(getFirstPassenger() instanceof PlayerEntity p){
            if(!p.getUuid().equals(renter)){p.stopRiding();return;}
            float steering=MathHelper.wrapDegrees(p.getYaw()-getYaw()-p.sidewaysSpeed*32);
            // Apply last tick's wheel angle first. Reversing steering has to pass through centre.
            float angle=dataTracker.get(STEER);
            float turn=Math.abs(speed)>.001?turnBy(angle,steering):0;
            setYaw(getYaw()+turn);
            dataTracker.set(STEER,steerToward(angle,steering-turn));
            double goal=p.forwardSpeed>0?MAX_SPEED:p.forwardSpeed<0?-.105:0;
            speed+=MathHelper.clamp(goal-speed,-.045,.034);
            // Don't drive the rider's head under a low overhang that clears the bike itself.
            if(speed!=0){
                double heading=Math.toRadians(getYaw());
                Box head=new Box(getX()-.31,getY()+1.24,getZ()-.31,getX()+.31,getY()+1.94,getZ()+.31);
                if(getWorld().getBlockCollisions(this,head.offset(-Math.sin(heading)*speed,0,Math.cos(heading)*speed)).iterator().hasNext())speed=0;
            }
        }else{
            renter=null;speed=0;
            if(isOnGround() && !getWorld().isSpaceEmpty(this,getBoundingBox().offset(0,-.02,0)))return;
        }
        double a=Math.toRadians(getYaw());
        double dy=Math.max(-1.1,getVelocity().y-.08);
        setVelocity(-Math.sin(a)*speed,dy,Math.cos(a)*speed);
        double oldX=getX(),oldZ=getZ();
        if(speed!=0 && hasPassengers()){
            var v=getVelocity();
            var ahead=getBoundingBox().offset(v.x,0,v.z);
            // Allow the vanilla step-up solver only when there is clearance for the rider above the step.
            if(getWorld().getBlockCollisions(this,ahead).iterator().hasNext() &&
                    getWorld().getBlockCollisions(this,ahead.stretch(0,.73,0).offset(0,1,0)).iterator().hasNext())setStepHeight(0);
        }
        move(MovementType.SELF,getVelocity());
        setStepHeight(1.01F);
        if(getFirstPassenger() instanceof PlayerEntity p && !p.isCreative() && !p.isSpectator()){
            double distance=Math.hypot(getX()-oldX,getZ()-oldZ);
            if(distance>0)p.addExhaustion((float)(distance*.025));
        }
        if(horizontalCollision)speed=0;
        if(isOnGround())setVelocity(0,0,0);
        if(hazardous())wreck();
    }
}
