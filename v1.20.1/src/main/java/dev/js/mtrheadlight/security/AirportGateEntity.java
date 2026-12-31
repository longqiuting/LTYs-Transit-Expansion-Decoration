package dev.js.mtrheadlight.security;

import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.dashboard.DashboardState;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import java.util.UUID;
import static dev.js.mtrheadlight.security.AirportGate.*;

public final class AirportGateEntity extends BlockEntity {
    private AirportRules local=AirportRules.DEFAULT;
    private UUID passenger;
    private long started;
    static final int INSPECTION_TICKS=100;
    private ItemStack flagged=ItemStack.EMPTY;
    private double lastFrame=Double.NaN;
    private final float[] opening=new float[2];

    public AirportGateEntity(BlockPos pos,BlockState state) { super(SecurityObjects.airportType,pos,state); }
    AirportRules local() { return local; }
    void setLocal(AirportRules rules) {
        local=rules;
        markDirty();
        if(world!=null)world.updateListeners(pos,getCachedState(),getCachedState(),Block.NOTIFY_LISTENERS);
    }
    ItemStack detect(PlayerEntity player) {
        AirportRules effective=world instanceof ServerWorld serverWorld
                ? DashboardState.get(serverWorld.getServer()).effectiveAirportRules(local)
                : DashboardCache.live().effectiveAirportRules(local);
        return effective.firstMatch(player);
    }
    // Depth in sixteenths, measured from the entrance edge of the controller block.
    static double depth(Direction f,double x,double z) { return 8-16*(x*f.getOffsetX()+z*f.getOffsetZ()); }
    private double depth(PlayerEntity p) {
        return depth(getCachedState().get(FACING),p.getX()-pos.getX()-.5,p.getZ()-pos.getZ()-.5);
    }
    private static double radius(PlayerEntity p) { return 8*p.getWidth()+.15; }
    boolean permits(PlayerEntity p) {
        return passenger!=null && passenger.equals(p.getUuid()) && getCachedState().get(SIGNAL)==OPEN
                && (depth(p)>EXIT+radius(p) || detect(p).isEmpty());
    }
    void enter(ServerWorld level,ServerPlayerEntity player) {
        if(passenger!=null || player.getY()>=pos.getY()+1 || player.hasVehicle())return;
        double d=depth(player);
        if(d<ENTRANCE+radius(player) || d>EXIT-radius(player)+.15)return;
        var state=getCachedState();
        var rear=pos.offset(state.get(FACING).getOpposite());
        if(!level.isChunkLoaded(rear) || !pair(state,level.getBlockState(rear)))return;
        if(state.getBlock() instanceof WideAirportGate)for(int i=2;i<4;i++){
            var q=WideAirportGate.cell(pos,state.get(FACING),i);
            if(!level.isChunkLoaded(q)||!WideAirportGate.matches(state,level.getBlockState(q),i))return;
        }
        passenger=player.getUuid();
        started=level.getTime();
        flagged=detect(player).copy();
        signal(level,SCAN);
        level.scheduleBlockTick(pos,state.getBlock(),1);
        player.sendMessage(Text.translatable("message.mtrlte.airport.scan",5),true);
    }
    private void signal(ServerWorld level,int value) {
        var state=getCachedState();
        var rear=pos.offset(state.get(FACING).getOpposite());
        if(value==IDLE) { passenger=null; flagged=ItemStack.EMPTY; }
        // Close the previous opening before changing the opposite leaf.
        if(value!=IDLE && value!=ALERT)level.setBlockState(pos,state.with(SIGNAL,value),Block.NOTIFY_LISTENERS);
        if(level.isChunkLoaded(rear)) {
            var other=level.getBlockState(rear);
            if(pair(state,other))level.setBlockState(rear,other.with(SIGNAL,value),Block.NOTIFY_LISTENERS);
        }
        if(state.getBlock() instanceof WideAirportGate)for(int i=2;i<4;i++){
            var q=WideAirportGate.cell(pos,state.get(FACING),i);
            if(level.isChunkLoaded(q) && WideAirportGate.matches(state,level.getBlockState(q),i))
                level.setBlockState(q,WideAirportGate.part(state,i).with(SIGNAL,value),Block.NOTIFY_LISTENERS);
        }
        if(value==IDLE || value==ALERT)level.setBlockState(pos,state.with(SIGNAL,value),Block.NOTIFY_LISTENERS);
    }
    static int decision(int stage,long elapsed,boolean danger) {
        if(stage==ALERT)return ALERT;
        if(danger)return elapsed<6?SCAN:ALERT;
        return elapsed>=INSPECTION_TICKS?OPEN:SCAN;
    }
    // Scheduled only while occupied. A detected item remains flagged even if dropped during closing.
    void advance(ServerWorld level) {
        var player=passenger==null?null:level.getPlayerByUuid(passenger);
        var s=getCachedState();
        var f=s.get(FACING);
        boolean wide=s.getBlock() instanceof WideAirportGate;
        if(player==null || !player.isAlive() || player.isSpectator() || player.hasVehicle()
                || player.getY()<pos.getY()-.6 || player.getY()>pos.getY()+2
                || Math.abs(depth(f.rotateYClockwise(),player.getX()-pos.getX()-.5,player.getZ()-pos.getZ()-.5)-(wide?0:8))>=(wide?16:8)
                || depth(player)<ENTRANCE-radius(player) || depth(player)>EXIT+radius(player)) {
            signal(level,IDLE);
            return;
        }
        int stage=s.get(SIGNAL);
        long elapsed=level.getTime()-started;
        if(stage!=ALERT && flagged.isEmpty())flagged=detect(player).copy();
        int next=decision(stage,elapsed,!flagged.isEmpty());
        if(stage!=next) {
            signal(level,next);
            player.sendMessage(next==ALERT?Text.translatable("message.mtrlte.airport.blocked",flagged.getName())
                    :Text.translatable("message.mtrlte.airport.pass"),true);
        } else if(next==SCAN && elapsed%20==0) {
            player.sendMessage(Text.translatable("message.mtrlte.airport.scan",(INSPECTION_TICKS-elapsed)/20),true);
        }
        level.scheduleBlockTick(pos,s.getBlock(),1);
    }
    // Both sets of leaves share a clock. Never animate both open in the same frame.
    void animate(int stage,double now) {
        boolean snap=Double.isNaN(lastFrame) || now<lastFrame || now-lastFrame>12;
        float step=(float)(now-lastFrame)/6;
        lastFrame=now;
        for(int i=0;i<2;i++) {
            boolean want=raised(i==1,stage);
            if(snap)opening[i]=want?1:0;
            else if(!want)opening[i]=Math.max(0,opening[i]-step);
            else if(opening[1-i]==0)opening[i]=Math.min(1,opening[i]+step);
        }
    }
    float angle(int i) {float u=opening[i];return 90*u*u*(3-2*u);}
    @Override protected void writeNbt(NbtCompound tag) {super.writeNbt(tag);local.writeNbt(tag);}
    @Override public void readNbt(NbtCompound tag) {
        super.readNbt(tag);
        local=AirportRules.readNbt(tag);
        passenger=tag.containsUuid("Inspecting")?tag.getUuid("Inspecting"):null;
    }
    // The active passenger is only synced to tracking clients. Reload never restores a clearance.
    @Override public NbtCompound toInitialChunkDataNbt() {
        var tag=createNbt();
        if(passenger!=null)tag.putUuid("Inspecting",passenger);
        return tag;
    }
    @Override public BlockEntityUpdateS2CPacket toUpdatePacket() {return BlockEntityUpdateS2CPacket.create(this);}
}
