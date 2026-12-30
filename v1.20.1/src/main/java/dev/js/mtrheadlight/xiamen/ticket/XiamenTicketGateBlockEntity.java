package dev.js.mtrheadlight.xiamen.ticket;

import dev.js.mtrheadlight.dashboard.DashboardRules;
import dev.js.mtrheadlight.dashboard.DashboardState;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.MachineConfigNet;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;
import dev.js.mtrheadlight.machine.MachineConfigurable;
import mtr.block.BlockTicketBarrier;
import mtr.data.TicketSystem;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;

/** The local policy is stored separately from transient paid openings and the dashboard override. */
public class XiamenTicketGateBlockEntity extends BlockEntity implements MachineConfigurable {
    private static final String ITEM_CONFIG="LtedGateConfig";
    private boolean localOpen,heldOpen;
    private DashboardState dashboard;

    static ActionResult configure(World w,BlockPos p,PlayerEntity player) {
        if (!player.canModifyBlocks()) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity server) MachineConfigNet.open(server,p);
        return ActionResult.success(w.isClient);
    }

    private boolean mainGate() { return getCachedState().getBlock() instanceof XiamenTicketGate; }

    @Override public MachineConfig machineConfig() {
        MachineConfig c=this instanceof ModernGateEntity modern ? modern.colorConfig() : null;
        int caps=(mainGate()?MachineConfig.CAP_GATE:0) | (c==null?0:MachineConfig.CAP_COLOR);
        var result=new MachineConfig(localOpen?1:0,0,0,0,0,"",0,0,0,caps);
        return c==null ? result : result.withAppearance(c.colorSource(),c.custom(),c.line(),c.stationId(),c.stationColor(),c.lineId());
    }
    @Override public void applyMachineConfig(MachineConfig config) {
        if (this instanceof ModernGateEntity modern) modern.saveColor(config);
    }
    public void saveGate(ServerPlayerEntity player,MachineConfig config) {
        if (world==null || world.isClient || player.getWorld()!=world || isRemoved()) return;
        if (mainGate() && (config.mode()==0 || config.mode()==1) && localOpen!=(config.mode()==1)) {
            if (DashboardRules.canEdit(player.getServer(),player)) {
                localOpen=config.mode()==1;
                markDirty();
                syncPassage();
            } else player.sendMessage(Text.translatable("message.mtrlte.dashboard.denied"),true);
        }
        applyMachineConfig(config);
    }

    // Server thread only. Reading a field on the live world state avoids copying the dashboard each tick.
    boolean syncPassage() {
        if (world==null || world.isClient || !mainGate() || isRemoved()) return false;
        if (dashboard==null) dashboard=DashboardState.get(world.getServer());
        boolean free=localOpen || dashboard.gatesAlwaysOpen();
        var state=getCachedState();
        if (heldOpen!=free || free && !state.get(BlockTicketBarrier.OPEN).isOpen()) {
            heldOpen=free;
            markDirty();
            var target=free?TicketSystem.EnumTicketBarrierOpen.OPEN:TicketSystem.EnumTicketBarrierOpen.CLOSED;
            if (state.get(BlockTicketBarrier.OPEN)!=target) world.setBlockState(pos,state.with(BlockTicketBarrier.OPEN,target),3);
        }
        return free;
    }

    public void copySettings(ServerPlayerEntity player) {
        if (!mainGate() && !(this instanceof ModernGateEntity)) return;
        ItemStack stack=player.getMainHandStack();
        boolean pick=!stack.isOf(getCachedState().getBlock().asItem());
        if (pick) {
            if (!player.isCreative()) return;
            stack=new ItemStack(getCachedState().getBlock());
        }
        stack.getOrCreateNbt().put(ITEM_CONFIG,machineConfig().toNbt());
        if (pick) {
            player.getInventory().addPickBlock(stack);
            player.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket(player.getInventory().selectedSlot));
        }
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
        player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"),true);
    }

    static void restore(World w,BlockPos p,net.minecraft.entity.LivingEntity placer,ItemStack stack) {
        if (w.isClient || !(w.getBlockEntity(p) instanceof XiamenTicketGateBlockEntity gate)) return;
        // BlockItem may have applied vanilla BlockEntityTag. Only the checked copy path can set policy.
        gate.localOpen=false;
        gate.heldOpen=gate.mainGate() && gate.getCachedState().get(BlockTicketBarrier.OPEN).isOpen();
        var tag=stack.getNbt();
        if (placer instanceof ServerPlayerEntity player && tag!=null && tag.contains(ITEM_CONFIG,net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
            gate.saveGate(player,MachineConfig.fromNbt(tag.getCompound(ITEM_CONFIG),0));
        }
        gate.syncPassage();
    }
    @Override public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        localOpen=nbt.getBoolean("GateAlwaysOpen");
        heldOpen=nbt.getBoolean("GateHeldOpen");
    }
    @Override public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        if (localOpen) nbt.putBoolean("GateAlwaysOpen",true);
        if (heldOpen) nbt.putBoolean("GateHeldOpen",true);
    }
    @Override public Packet<ClientPlayPacketListener> toUpdatePacket() { return BlockEntityUpdateS2CPacket.create(this); }
    @Override public NbtCompound toInitialChunkDataNbt() { return createNbt(); }


    public static XiamenTicketGateBlockEntity create(BlockPos pos,BlockState state) {
        return ModernGateEntity.matches(state) ? new ModernGateEntity(pos,state) : new XiamenTicketGateBlockEntity(pos,state);
    }

    // Client interpolation only. The collision and ticket state always come from OPEN.
    private final TripodMotion tripod;
    float tripodAngle(boolean open, double time) {
        return tripod == null ? 0 : tripod.angle(open, time);
    }

    private FanMotion fan;
    float fanExtension(boolean open,double time) {
        if (fan==null) fan=new FanMotion();
        return fan.extension(open,time);
    }

    private float swing=-1;
    private double lastTime;
    float swingAngle(boolean open,double time) {
        float target=open?1:0;
        float maxStep=(float)Math.max(0,(time-lastTime)/5);
        swing=swing<0?target:swing+Math.max(-maxStep,Math.min(maxStep,target-swing));
        lastTime=time;
        return 90*swing*swing*(3-2*swing);
    }

    public XiamenTicketGateBlockEntity(final BlockPos pos, final BlockState state) {
        super(XiamenTicketGates.entityType(), pos, state == null ? Blocks.AIR.getDefaultState() : state);
        tripod = state != null && state.getBlock() instanceof XiamenTicketGate gate
                && "brt_barrier".equals(gate.rawModel()) ? new TripodMotion() : null;
    }
}
